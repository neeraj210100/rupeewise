package com.rupeewise;

import com.rupeewise.domain.Category;
import com.rupeewise.domain.TxnType;
import com.rupeewise.service.CategorizerService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CategorizerServiceTest {
    private final CategorizerService c = new CategorizerService();

    @Test
    void recognisesIndianMerchants() {
        assertEquals(Category.FOOD, c.suggest("Swiggy order #4821", TxnType.EXPENSE));
        assertEquals(Category.GROCERIES, c.suggest("BigBasket weekly", TxnType.EXPENSE));
        assertEquals(Category.TRANSPORT, c.suggest("Ola cab to airport", TxnType.EXPENSE));
        assertEquals(Category.ENTERTAINMENT, c.suggest("JioHotstar subscription", TxnType.EXPENSE));
        assertEquals(Category.BILLS, c.suggest("Jio recharge", TxnType.EXPENSE));
        assertEquals(Category.INVESTMENT, c.suggest("Zerodha SIP", TxnType.EXPENSE));
        assertEquals(Category.SALARY, c.suggest("Salary credit", TxnType.INCOME));
    }

    @Test
    void usesWordBoundaries() {
        assertEquals(Category.OTHER, c.suggest("Coca cola", TxnType.EXPENSE)); // "ola" inside "cola"
    }

    @Test
    void neverCrossesTransactionKind() {
        assertEquals(Category.OTHER_INCOME, c.suggest("Swiggy refund", TxnType.INCOME));
        assertEquals(Category.OTHER, c.suggest("salary advance repayment", TxnType.EXPENSE));
        assertEquals(Category.OTHER, c.suggest(null, TxnType.EXPENSE));
    }
}
