package com.rupeewise.dto;

import com.rupeewise.domain.*;
import jakarta.validation.constraints.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Request / response payloads. Types returned from cached methods are Serializable (Redis JDK serialization). */
public final class Dtos {
    private Dtos() {}

    // ---- auth ----
    public record RegisterRequest(@NotBlank @Size(max = 100) String name,
                                  @NotBlank @Email @Size(max = 160) String email,
                                  @NotBlank @Size(min = 8, max = 72) String password) {}

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

    public record UserDto(Long id, String name, String email) {}

    public record AuthResponse(String token, UserDto user) {}

    // ---- transactions ----
    public record TxnRequest(@NotNull TxnType type,
                             @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
                             Category category,
                             @Size(max = 255) String description,
                             @NotNull LocalDate date,
                             PaymentMode paymentMode) {}

    public record TxnResponse(Long id, TxnType type, BigDecimal amount, Category category, String categoryLabel,
                              String description, LocalDate date, PaymentMode paymentMode) implements Serializable {}

    // ---- budgets ----
    public record BudgetRequest(@NotNull Category category,
                                @NotNull @DecimalMin("1") @Digits(integer = 12, fraction = 2) BigDecimal monthlyLimit) {}

    public record BudgetUsage(Long id, Category category, String categoryLabel, BigDecimal limit, BigDecimal spent,
                              BigDecimal remaining, int percent) implements Serializable {}

    // ---- goals ----
    public record GoalRequest(@NotBlank @Size(max = 100) String name,
                              @NotNull @DecimalMin("1") @Digits(integer = 12, fraction = 2) BigDecimal targetAmount,
                              @DecimalMin("0") @Digits(integer = 12, fraction = 2) BigDecimal savedAmount,
                              LocalDate targetDate) {}

    public record ContributeRequest(@NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount) {}

    public record GoalResponse(Long id, String name, BigDecimal targetAmount, BigDecimal savedAmount,
                               LocalDate targetDate, int percent, BigDecimal monthlyNeeded) {}

    // ---- subscriptions ----
    public record SubscriptionRequest(@NotBlank @Size(max = 100) String name,
                                      @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
                                      @NotNull BillingCycle billingCycle,
                                      @NotNull LocalDate nextBillingDate,
                                      Boolean active) {}

    public record SubscriptionResponse(Long id, String name, BigDecimal amount, BillingCycle billingCycle,
                                       LocalDate nextBillingDate, boolean active, BigDecimal monthlyEquivalent,
                                       long daysUntilRenewal) {}

    // ---- analytics ----
    public record CategoryAmount(Category category, String label, BigDecimal amount) implements Serializable {}

    public record MonthPoint(String month, BigDecimal income, BigDecimal expense) implements Serializable {}

    public record Factor(String name, int points, int max, String tip) implements Serializable {}

    public record HealthScore(int score, String label, List<Factor> factors) implements Serializable {}

    public record DashboardSummary(String month, BigDecimal income, BigDecimal expense, BigDecimal savings,
                                   int savingsRatePercent, BigDecimal monthlySubscriptionCost, HealthScore health,
                                   List<CategoryAmount> categoryBreakdown, List<MonthPoint> trend,
                                   List<BudgetUsage> budgets, List<TxnResponse> recent) implements Serializable {}

    public record Insight(String severity, String title, String message) implements Serializable {}

    public record CategoryMeta(String code, String label, boolean income) {}

    // ---- bank statement import ----
    public record StatementRow(LocalDate date, String description, BigDecimal amount, TxnType type, Category category,
                               String categoryLabel, PaymentMode paymentMode, boolean duplicate) {}

    public record StatementPreview(int rowCount, int duplicateCount, BigDecimal totalIn, BigDecimal totalOut,
                                   List<StatementRow> rows) {}

    public record ImportItem(@NotNull LocalDate date,
                             @Size(max = 255) String description,
                             @NotNull @DecimalMin("0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
                             @NotNull TxnType type,
                             Category category,
                             PaymentMode paymentMode) {}

    public record ImportRequest(@NotNull @Size(min = 1, max = 2000) List<@jakarta.validation.Valid ImportItem> items) {}

    public record ImportResult(int imported) {}
}
