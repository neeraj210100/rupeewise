package com.rupeewise.service;

import com.rupeewise.domain.Category;
import com.rupeewise.domain.PaymentMode;
import com.rupeewise.domain.Transaction;
import com.rupeewise.domain.TxnType;
import com.rupeewise.dto.Dtos.*;
import com.rupeewise.repo.TransactionRepository;
import com.rupeewise.service.StatementParser.RawRow;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Bank statement import in two steps so nothing is saved without the user's review:
 * {@link #parse} reads a PDF into a preview (nothing is stored, the file is only held in memory),
 * {@link #importRows} saves the rows the user confirmed.
 */
@Service
public class StatementService {
    static final int MAX_PAGES = 200;
    static final int MAX_ROWS = 2000;

    private static final Pattern UPI = Pattern.compile("(?i)\\bupi\\b");
    private static final Pattern NET = Pattern.compile("(?i)\\b(neft|imps|rtgs|net\\s?banking|ib)\\b");
    private static final Pattern CASH = Pattern.compile("(?i)\\b(atm|cash|cdm)\\b");
    private static final Pattern CARD = Pattern.compile("(?i)\\b(pos|debit card|credit card|card)\\b");
    private static final Pattern AUTO = Pattern.compile("(?i)\\b(ach|ecs|nach|si|auto\\s?debit|mandate)\\b");

    private final TransactionRepository txns;
    private final CategorizerService categorizer;

    public StatementService(TransactionRepository txns, CategorizerService categorizer) {
        this.txns = txns;
        this.categorizer = categorizer;
    }

    @Transactional(readOnly = true)
    public StatementPreview parse(long userId, byte[] pdf, String password) {
        String text = extractText(pdf, password);
        if (text.isBlank()) {
            throw unprocessable("No text found in this PDF. It may be a scanned image; only text-based statements "
                    + "downloaded from your bank's website or app are supported.");
        }
        List<RawRow> raw = StatementParser.parse(text);
        if (raw.isEmpty()) {
            throw unprocessable("Could not find any transactions in this statement. Please upload the statement PDF "
                    + "downloaded directly from your bank, or add the transactions manually.");
        }
        if (raw.size() > MAX_ROWS) {
            throw unprocessable("This statement has more than " + MAX_ROWS + " transactions. Please upload a shorter period.");
        }

        // Flag rows that already exist (same date, type and amount) so re-importing a statement does not double count.
        LocalDate min = raw.stream().map(RawRow::date).min(Comparator.naturalOrder()).orElseThrow();
        LocalDate max = raw.stream().map(RawRow::date).max(Comparator.naturalOrder()).orElseThrow();
        Set<String> existing = new HashSet<>();
        for (Transaction t : txns.findByUserIdAndTxnDateBetweenOrderByTxnDateDescIdDesc(userId, min, max)) {
            existing.add(key(t.getTxnDate(), t.getType(), t.getAmount()));
        }

        List<StatementRow> rows = new ArrayList<>();
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        int duplicates = 0;
        for (RawRow r : raw) {
            Category c = categorizer.suggest(r.description(), r.type());
            boolean dup = existing.contains(key(r.date(), r.type(), r.amount()));
            if (dup) duplicates++;
            if (r.type() == TxnType.INCOME) in = in.add(r.amount()); else out = out.add(r.amount());
            rows.add(new StatementRow(r.date(), r.description(), r.amount(), r.type(), c, c.label(),
                    detectMode(r.description()), dup));
        }
        return new StatementPreview(rows.size(), duplicates, in, out, rows);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public ImportResult importRows(long userId, ImportRequest request) {
        List<Transaction> batch = new ArrayList<>();
        for (ImportItem item : request.items()) {
            Category category = item.category();
            if (category == null) {
                category = categorizer.suggest(item.description(), item.type());
            } else if (category.isIncome() != (item.type() == TxnType.INCOME)) {
                throw new IllegalArgumentException("Category does not match transaction type");
            }
            Transaction t = new Transaction(userId);
            t.setType(item.type());
            t.setAmount(item.amount());
            t.setCategory(category);
            t.setDescription(item.description() == null ? null : item.description().trim());
            t.setTxnDate(item.date());
            t.setPaymentMode(item.paymentMode());
            batch.add(t);
        }
        txns.saveAll(batch);
        return new ImportResult(batch.size());
    }

    private String extractText(byte[] pdf, String password) {
        if (pdf == null || pdf.length == 0) throw new IllegalArgumentException("Empty file");
        String head = new String(pdf, 0, Math.min(pdf.length, 1024), StandardCharsets.ISO_8859_1);
        if (!head.contains("%PDF-")) throw unprocessable("That file is not a PDF.");

        boolean hasPassword = password != null && !password.isEmpty();
        try (PDDocument doc = Loader.loadPDF(pdf, hasPassword ? password : "")) {
            if (doc.getNumberOfPages() > MAX_PAGES) {
                throw unprocessable("This PDF has more than " + MAX_PAGES + " pages. Please upload a shorter statement.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(doc);
        } catch (InvalidPasswordException e) {
            throw unprocessable(hasPassword ? "Incorrect PDF password." : "This PDF is password protected. Enter its password and try again.");
        } catch (IOException e) {
            throw unprocessable("Could not read this file as a PDF.");
        }
    }

    private static PaymentMode detectMode(String description) {
        if (UPI.matcher(description).find()) return PaymentMode.UPI;
        if (AUTO.matcher(description).find()) return PaymentMode.AUTO_DEBIT;
        if (NET.matcher(description).find()) return PaymentMode.NET_BANKING;
        if (CASH.matcher(description).find()) return PaymentMode.CASH;
        if (CARD.matcher(description).find()) return PaymentMode.CARD;
        return PaymentMode.OTHER;
    }

    private static String key(LocalDate date, TxnType type, BigDecimal amount) {
        return date + "|" + type + "|" + amount.stripTrailingZeros().toPlainString();
    }

    private static ResponseStatusException unprocessable(String message) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, message);
    }
}
