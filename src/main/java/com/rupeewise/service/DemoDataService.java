package com.rupeewise.service;

import com.rupeewise.domain.*;
import com.rupeewise.repo.*;
import com.rupeewise.util.Dates;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Random;

/** Fills an empty account with realistic Indian sample data so the dashboard can be explored immediately. */
@Service
public class DemoDataService {
    private final TransactionRepository txns;
    private final BudgetRepository budgets;
    private final GoalRepository goals;
    private final SubscriptionRepository subs;

    public DemoDataService(TransactionRepository txns, BudgetRepository budgets, GoalRepository goals, SubscriptionRepository subs) {
        this.txns = txns;
        this.budgets = budgets;
        this.goals = goals;
        this.subs = subs;
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public void seed(long userId) {
        if (txns.countByUserId(userId) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Sample data can only be loaded into an empty account");
        }
        LocalDate today = Dates.today();
        Random rnd = new Random(userId);

        for (int back = 3; back >= 0; back--) {
            YearMonth m = YearMonth.from(today).minusMonths(back);
            add(userId, m, 1, TxnType.INCOME, Category.SALARY, 85000, "Salary - Acme Technologies", PaymentMode.NET_BANKING, today);
            if (back % 2 == 1) add(userId, m, 15, TxnType.INCOME, Category.FREELANCE, 12000 + rnd.nextInt(8000), "Freelance invoice", PaymentMode.UPI, today);
            add(userId, m, 3, TxnType.EXPENSE, Category.RENT, 22000, "Rent", PaymentMode.NET_BANKING, today);
            add(userId, m, 5, TxnType.EXPENSE, Category.INVESTMENT, 10000, "Mutual fund SIP", PaymentMode.AUTO_DEBIT, today);
            add(userId, m, 7, TxnType.EXPENSE, Category.EMI, 6500, "Bike loan EMI", PaymentMode.AUTO_DEBIT, today);
            add(userId, m, 8, TxnType.EXPENSE, Category.BILLS, 1900 + rnd.nextInt(900), "BESCOM electricity bill", PaymentMode.UPI, today);
            add(userId, m, 9, TxnType.EXPENSE, Category.BILLS, 749, "Jio recharge", PaymentMode.UPI, today);
            add(userId, m, 10, TxnType.EXPENSE, Category.BILLS, 799, "Airtel broadband", PaymentMode.UPI, today);
            String[] food = {"Swiggy order", "Zomato dinner", "Cafe Coffee Day", "Biryani lunch", "Dominos pizza"};
            for (int i = 0; i < 8; i++) {
                add(userId, m, 2 + i * 3, TxnType.EXPENSE, Category.FOOD, 220 + rnd.nextInt(700), food[rnd.nextInt(food.length)], PaymentMode.UPI, today);
            }
            String[] groc = {"BigBasket", "Blinkit", "DMart", "Zepto"};
            for (int i = 0; i < 5; i++) {
                add(userId, m, 4 + i * 5, TxnType.EXPENSE, Category.GROCERIES, 450 + rnd.nextInt(1900), groc[rnd.nextInt(groc.length)], PaymentMode.UPI, today);
            }
            String[] trans = {"Uber ride", "Ola cab", "Metro recharge", "Petrol", "Rapido"};
            for (int i = 0; i < 7; i++) {
                add(userId, m, 1 + i * 4, TxnType.EXPENSE, Category.TRANSPORT, 90 + rnd.nextInt(600), trans[rnd.nextInt(trans.length)], PaymentMode.UPI, today);
            }
            add(userId, m, 12, TxnType.EXPENSE, Category.SHOPPING, 1500 + rnd.nextInt(4000), "Amazon order", PaymentMode.CARD, today);
            add(userId, m, 20, TxnType.EXPENSE, Category.SHOPPING, 900 + rnd.nextInt(3000), "Myntra", PaymentMode.CARD, today);
            add(userId, m, 14, TxnType.EXPENSE, Category.ENTERTAINMENT, 650, "Netflix", PaymentMode.CARD, today);
            add(userId, m, 18, TxnType.EXPENSE, Category.ENTERTAINMENT, 400 + rnd.nextInt(800), "BookMyShow movie", PaymentMode.UPI, today);
            add(userId, m, 22, TxnType.EXPENSE, Category.HEALTH, 500 + rnd.nextInt(1500), "Apollo pharmacy", PaymentMode.UPI, today);
            add(userId, m, 6, TxnType.EXPENSE, Category.HEALTH, 1500, "Cult gym membership", PaymentMode.UPI, today);
        }

        budgets.save(new Budget(userId, Category.FOOD, BigDecimal.valueOf(5000)));
        budgets.save(new Budget(userId, Category.GROCERIES, BigDecimal.valueOf(8000)));
        budgets.save(new Budget(userId, Category.TRANSPORT, BigDecimal.valueOf(3000)));
        budgets.save(new Budget(userId, Category.SHOPPING, BigDecimal.valueOf(5000)));
        budgets.save(new Budget(userId, Category.ENTERTAINMENT, BigDecimal.valueOf(2000)));

        goal(userId, "Emergency fund (6 months)", 300000, 95000, today.plusMonths(14));
        goal(userId, "Goa trip", 60000, 18000, today.plusMonths(6));
        goal(userId, "New laptop", 90000, 40000, today.plusMonths(5));

        sub(userId, "Netflix", 649, BillingCycle.MONTHLY, today.plusDays(4));
        sub(userId, "Spotify", 119, BillingCycle.MONTHLY, today.plusDays(11));
        sub(userId, "Amazon Prime", 1499, BillingCycle.YEARLY, today.plusMonths(5));
        sub(userId, "JioHotstar", 899, BillingCycle.QUARTERLY, today.plusDays(26));
        sub(userId, "Cult gym", 1500, BillingCycle.MONTHLY, today.plusDays(2));
    }

    private void add(long userId, YearMonth m, int day, TxnType type, Category c, int amount, String desc, PaymentMode mode, LocalDate today) {
        LocalDate d = m.atDay(Math.min(day, m.lengthOfMonth()));
        if (d.isAfter(today)) return; // never create future transactions
        Transaction t = new Transaction(userId);
        t.setType(type);
        t.setCategory(c);
        t.setAmount(BigDecimal.valueOf(amount));
        t.setDescription(desc);
        t.setTxnDate(d);
        t.setPaymentMode(mode);
        txns.save(t);
    }

    private void goal(long userId, String name, int target, int saved, LocalDate date) {
        Goal g = new Goal(userId);
        g.setName(name);
        g.setTargetAmount(BigDecimal.valueOf(target));
        g.setSavedAmount(BigDecimal.valueOf(saved));
        g.setTargetDate(date);
        goals.save(g);
    }

    private void sub(long userId, String name, int amount, BillingCycle cycle, LocalDate next) {
        Subscription s = new Subscription(userId);
        s.setName(name);
        s.setAmount(BigDecimal.valueOf(amount));
        s.setBillingCycle(cycle);
        s.setNextBillingDate(next);
        subs.save(s);
    }
}
