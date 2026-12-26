package com.rupeewise.service;

import com.rupeewise.domain.TxnType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Turns the plain text of a bank / credit-card statement into transactions.
 *
 * <p>Statement layouts differ between banks, so this works on common structure rather than one bank's template:
 * a transaction line starts with a date, the amounts sit at the end of the line, and the narration may wrap onto
 * following lines. Debit vs credit is decided, in order, by an explicit Dr/Cr marker, by the change in running
 * balance, and finally by keywords such as "CR", "salary" or "refund".
 *
 * <p>Pure text-in / rows-out, so it is easy to unit test without a PDF.
 */
public final class StatementParser {

    public record RawRow(LocalDate date, String description, BigDecimal amount, TxnType type) {}

    private static final String NUM_DATE = "\\d{1,2}[/\\-.]\\d{1,2}[/\\-.]\\d{2,4}";
    private static final String NAMED_DATE = "\\d{1,2}[ \\-/][A-Za-z]{3,9}[ \\-/,]+\\d{2,4}";
    private static final Pattern DATE_START = Pattern.compile("^(" + NUM_DATE + "|" + NAMED_DATE + ")(?!\\d)");
    private static final Pattern DATE_ANY = Pattern.compile("(?<![\\d/.\\-])(" + NUM_DATE + "|" + NAMED_DATE + ")(?![\\d/])");

    /** 1,23,456.78 or 450.00, optionally followed by a Cr / Dr marker. */
    private static final Pattern AMOUNT = Pattern.compile(
            "(?<![\\d,])(?<!\\d\\.)((?:\\d{1,3}(?:,\\d{2,3})+|\\d+)\\.\\d{2})(?!\\d|\\.\\d)(?:\\s?((?i:cr|dr))(?![A-Za-z]))?");

    private static final Pattern WS = Pattern.compile("\\s+");
    private static final Pattern SKIP_ROW = Pattern.compile(
            "(?i)\\b(opening|closing)\\s+balance\\b|\\bbrought forward\\b|\\bcarried forward\\b|\\bb/f\\b|\\bc/f\\b|^total\\b|\\bstatement summary\\b");
    private static final Pattern OPENING = Pattern.compile("(?i)\\bopening\\s+balance\\b|\\bbrought forward\\b|\\bb/f\\b");
    private static final Pattern NOISE = Pattern.compile(
            "(?i)\\bpage\\s*\\d+|\\bpage\\b.*\\bof\\b|statement of account|account\\s*(no|number|statement)|\\bifsc\\b|\\bmicr\\b|customer\\s*(id|name)"
                    + "|registered office|computer generated|\\bgstin\\b|www\\.|toll free|\\bcontinued\\b|closing balance|opening balance");
    private static final Pattern HEADER_WORD = Pattern.compile(
            "(?i)\\b(narration|particulars|description|withdrawal|deposit|balance|debit|credit|chq|cheque|ref|value\\s*d(a)?t(e)?)\\b");
    private static final Pattern CREDIT_WORDS = Pattern.compile(
            "(?i)\\b(cr|credit|credited|salary|refund|interest|received|deposit|cashback|reversal|dividend)\\b");

    private static final BigDecimal TOLERANCE = new BigDecimal("0.01");
    private static final int MAX_CONTINUATION_LINES = 4;
    private static final int MAX_DESCRIPTION = 255;

    private static final List<DateTimeFormatter> FORMATS = Stream.of(
                    "d-M-yyyy", "d-M-yy", "d-MMM-yyyy", "d-MMM-yy", "d-MMMM-yyyy", "d-MMMM-yy")
            .map(p -> new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(p).toFormatter(Locale.ENGLISH))
            .toList();

    private StatementParser() {}

    private static final class Pending {
        LocalDate date;
        final StringBuilder description = new StringBuilder();
        BigDecimal amount;
        BigDecimal balance;
        BigDecimal previousBalance;
        String marker;
        int extraLines;
    }

    public static List<RawRow> parse(String text) {
        List<RawRow> rows = new ArrayList<>();
        BigDecimal previousBalance = null;
        Pending cur = null;

        for (String raw : text.split("\\R")) {
            String line = WS.matcher(raw).replaceAll(" ").strip();
            if (line.isEmpty()) continue;

            Matcher dm = DATE_START.matcher(line);
            LocalDate date = dm.find() ? parseDate(dm.group(1)) : null;

            if (date != null) {
                flush(cur, rows);
                cur = null;
                String rest = stripDates(line.substring(dm.end()).strip());
                List<MatchResult> amounts = AMOUNT.matcher(rest).results().toList();
                String description = removeMatches(rest, amounts);

                if (SKIP_ROW.matcher(description).find()) {
                    if (OPENING.matcher(description).find() && !amounts.isEmpty()) {
                        previousBalance = toAmount(amounts.get(amounts.size() - 1));
                    }
                    continue;
                }
                if (amounts.isEmpty()) continue; // a date but no money: not a transaction row

                // "... amount balance" or just "... amount" (e.g. credit card statements)
                MatchResult amt = amounts.size() >= 2 ? amounts.get(amounts.size() - 2) : amounts.get(0);
                cur = new Pending();
                cur.date = date;
                cur.description.append(description);
                cur.amount = toAmount(amt);
                cur.marker = amt.group(2);
                cur.balance = amounts.size() >= 2 ? toAmount(amounts.get(amounts.size() - 1)) : null;
                cur.previousBalance = previousBalance;
                if (cur.balance != null) previousBalance = cur.balance;
            } else if (cur != null) {
                // wrapped narration, unless it looks like page furniture, a header row or contains money
                if (isNoise(line) || AMOUNT.matcher(line).find() || cur.extraLines >= MAX_CONTINUATION_LINES) {
                    flush(cur, rows);
                    cur = null;
                } else {
                    cur.description.append(' ').append(line);
                    cur.extraLines++;
                }
            } else if (OPENING.matcher(line).find()) {
                List<MatchResult> amounts = AMOUNT.matcher(line).results().toList();
                if (!amounts.isEmpty()) previousBalance = toAmount(amounts.get(amounts.size() - 1));
            }
        }
        flush(cur, rows);
        return rows;
    }

    private static boolean isNoise(String line) {
        if (NOISE.matcher(line).find()) return true;
        return HEADER_WORD.matcher(line).results().count() >= 2;
    }

    private static void flush(Pending p, List<RawRow> out) {
        if (p == null || p.amount.signum() <= 0) return;
        String withoutCurrency = p.description.toString().replaceAll("(?i)\\b(?:rs|inr)\\.?(?=\\s|$)", " ");
        String description = WS.matcher(withoutCurrency).replaceAll(" ").strip().replaceAll("^[\\-/:,.\\s]+|[\\-/:,.\\s]+$", "");
        if (description.isEmpty()) description = "Bank transaction";
        if (description.length() > MAX_DESCRIPTION) description = description.substring(0, MAX_DESCRIPTION);
        out.add(new RawRow(p.date, description, p.amount, direction(p, description)));
    }

    private static TxnType direction(Pending p, String description) {
        if (p.marker != null) {
            return p.marker.equalsIgnoreCase("cr") ? TxnType.INCOME : TxnType.EXPENSE;
        }
        if (p.balance != null && p.previousBalance != null) {
            BigDecimal delta = p.balance.subtract(p.previousBalance);
            if (delta.subtract(p.amount).abs().compareTo(TOLERANCE) <= 0) return TxnType.INCOME;
            if (delta.add(p.amount).abs().compareTo(TOLERANCE) <= 0) return TxnType.EXPENSE;
        }
        return CREDIT_WORDS.matcher(description).find() ? TxnType.INCOME : TxnType.EXPENSE;
    }

    private static BigDecimal toAmount(MatchResult m) {
        return new BigDecimal(m.group(1).replace(",", ""));
    }

    private static String removeMatches(String s, List<MatchResult> matches) {
        StringBuilder sb = new StringBuilder();
        int pos = 0;
        for (MatchResult m : matches) {
            sb.append(s, pos, m.start()).append(' ');
            pos = m.end();
        }
        sb.append(s.substring(pos));
        return WS.matcher(sb).replaceAll(" ").strip();
    }

    /** Removes value dates and other date-like tokens from a narration, but only real dates. */
    private static String stripDates(String s) {
        Matcher m = DATE_ANY.matcher(s);
        StringBuilder sb = new StringBuilder();
        int pos = 0;
        while (m.find()) {
            if (parseDate(m.group(1)) != null) {
                sb.append(s, pos, m.start()).append(' ');
                pos = m.end();
            }
        }
        sb.append(s.substring(pos));
        return sb.toString();
    }

    static LocalDate parseDate(String token) {
        String t = token.trim().replaceAll("[\\s/.,\\-]+", "-").replaceAll("(?i)\\bsept\\b", "Sep");
        for (DateTimeFormatter f : FORMATS) {
            try {
                LocalDate d = LocalDate.parse(t, f);
                if (d.getYear() >= 2000 && d.getYear() <= 2100) return d;
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        return null;
    }
}
