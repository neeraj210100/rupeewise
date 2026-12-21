package com.rupeewise.domain;

public enum Category {
    FOOD("Food & Dining", false),
    GROCERIES("Groceries", false),
    TRANSPORT("Transport", false),
    SHOPPING("Shopping", false),
    BILLS("Bills & Utilities", false),
    RENT("Rent & Housing", false),
    ENTERTAINMENT("Entertainment", false),
    HEALTH("Health & Fitness", false),
    EDUCATION("Education", false),
    TRAVEL("Travel", false),
    INVESTMENT("Investments (SIP/MF)", false),
    EMI("EMI & Loans", false),
    OTHER("Other", false),
    SALARY("Salary", true),
    FREELANCE("Freelance", true),
    INTEREST("Interest & Dividends", true),
    OTHER_INCOME("Other Income", true);

    private final String label;
    private final boolean income;

    Category(String label, boolean income) {
        this.label = label;
        this.income = income;
    }

    public String label() { return label; }
    public boolean isIncome() { return income; }
}
