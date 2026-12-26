package com.rupeewise;

import com.rupeewise.domain.TxnType;
import com.rupeewise.service.StatementParser;
import com.rupeewise.service.StatementParser.RawRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StatementParserTest {

    private static final String SAVINGS_ACCOUNT = """
            ACME BANK Statement of Account
            Account No: 50100123456789   IFSC: ACME0001234
            Date Narration Chq./Ref.No. Value Dt Withdrawal Amt. Deposit Amt. Closing Balance
            01/12/26 Opening Balance 50,000.00
            01/12/26 UPI-SWIGGY-SWIGGY@YBL-1234567890 0000123456 01/12/26 450.50 49,549.50
            02/12/26 NEFT CR-ACME TECH-SALARY DEC 0000999 02/12/26 85,000.00 1,34,549.50
            05/12/26 UPI-BIGBASKET-BBSTORE@ICICI- 05/12/26 1,299.00 1,33,250.50
            GROCERIES ORDER 778
            Page 1 of 2
            Date Narration Chq./Ref.No. Value Dt Withdrawal Amt. Deposit Amt. Closing Balance
            07/12/26 ATM WDL MG ROAD BENGALURU 0000555 07/12/26 5,000.00 1,28,250.50
            Closing Balance 1,28,250.50
            This is a computer generated statement.
            """;

    @Test
    void parsesSavingsAccountUsingRunningBalance() {
        List<RawRow> rows = StatementParser.parse(SAVINGS_ACCOUNT);
        assertEquals(4, rows.size());

        RawRow swiggy = rows.get(0);
        assertEquals(LocalDate.of(2026, 12, 1), swiggy.date());
        assertEquals(new BigDecimal("450.50"), swiggy.amount());
        assertEquals(TxnType.EXPENSE, swiggy.type());
        assertTrue(swiggy.description().contains("SWIGGY"));
        assertFalse(swiggy.description().contains("49,549"), "balance must not leak into the description");

        RawRow salary = rows.get(1);
        assertEquals(TxnType.INCOME, salary.type());
        assertEquals(new BigDecimal("85000.00"), salary.amount());

        RawRow groceries = rows.get(2);
        assertEquals(TxnType.EXPENSE, groceries.type());
        assertEquals(new BigDecimal("1299.00"), groceries.amount());
        assertTrue(groceries.description().contains("GROCERIES ORDER 778"), "wrapped narration is joined");

        RawRow atm = rows.get(3);
        assertEquals(LocalDate.of(2026, 12, 7), atm.date());
        assertEquals(TxnType.EXPENSE, atm.type());
        assertFalse(atm.description().toLowerCase().contains("closing balance"));
    }

    @Test
    void parsesCreditCardStatementWithDrCrMarkersAndNamedMonths() {
        String text = """
                Transaction Date Description Amount
                03 Dec 2026 AMAZON PAY INDIA 1,299.00 Dr
                05-Dec-2026 PAYMENT RECEIVED THANK YOU 10,000.00 Cr
                09-Sept-26 ZOMATO ORDER 312.75 Dr
                """;
        List<RawRow> rows = StatementParser.parse(text);
        assertEquals(3, rows.size());
        assertEquals(LocalDate.of(2026, 12, 3), rows.get(0).date());
        assertEquals(TxnType.EXPENSE, rows.get(0).type());
        assertEquals(TxnType.INCOME, rows.get(1).type());
        assertEquals(new BigDecimal("10000.00"), rows.get(1).amount());
        assertEquals(LocalDate.of(2026, 9, 9), rows.get(2).date());
        assertEquals("ZOMATO ORDER", rows.get(2).description());
    }

    @Test
    void fallsBackToKeywordsWhenNoBalanceOrMarker() {
        List<RawRow> rows = StatementParser.parse("""
                10/12/2026 SALARY CREDIT ACME 90,000.00
                11/12/2026 JIO RECHARGE 749.00
                """);
        assertEquals(TxnType.INCOME, rows.get(0).type());
        assertEquals(TxnType.EXPENSE, rows.get(1).type());
    }

    @Test
    void ignoresTextThatIsNotTransactions() {
        assertTrue(StatementParser.parse("Welcome to your statement\nStatement period 01/12/2026 to 31/12/2026\nThank you").isEmpty());
        assertTrue(StatementParser.parse("").isEmpty());
        // date-like noise inside a narration is not a transaction date
        assertEquals(1, StatementParser.parse("12/12/2026 ORDER 12 Zomato 4455 100.00 Dr").size());
    }
}
