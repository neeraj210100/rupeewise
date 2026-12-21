package com.rupeewise.service;

import com.rupeewise.domain.Category;
import com.rupeewise.domain.Transaction;
import com.rupeewise.domain.TxnType;
import com.rupeewise.dto.Dtos.TxnRequest;
import com.rupeewise.dto.Dtos.TxnResponse;
import com.rupeewise.repo.TransactionRepository;
import com.rupeewise.web.NotFoundException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;
import java.util.Locale;

@Service
public class TransactionService {
    private final TransactionRepository repo;
    private final CategorizerService categorizer;

    public TransactionService(TransactionRepository repo, CategorizerService categorizer) {
        this.repo = repo;
        this.categorizer = categorizer;
    }

    @Transactional(readOnly = true)
    public List<TxnResponse> list(long userId, YearMonth month, TxnType type, Category category, String q) {
        String needle = q == null || q.isBlank() ? null : q.trim().toLowerCase(Locale.ROOT);
        return repo.findByUserIdAndTxnDateBetweenOrderByTxnDateDescIdDesc(userId, month.atDay(1), month.atEndOfMonth())
                .stream()
                .filter(t -> type == null || t.getType() == type)
                .filter(t -> category == null || t.getCategory() == category)
                .filter(t -> needle == null || (t.getDescription() != null && t.getDescription().toLowerCase(Locale.ROOT).contains(needle)))
                .map(TransactionService::toDto)
                .toList();
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public TxnResponse create(long userId, TxnRequest r) {
        Transaction t = new Transaction(userId);
        apply(t, r);
        return toDto(repo.save(t));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public TxnResponse update(long userId, long id, TxnRequest r) {
        Transaction t = repo.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Transaction"));
        apply(t, r);
        return toDto(repo.save(t));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public void delete(long userId, long id) {
        Transaction t = repo.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Transaction"));
        repo.delete(t);
    }

    public Category suggest(String description, TxnType type) {
        return categorizer.suggest(description, type);
    }

    private void apply(Transaction t, TxnRequest r) {
        Category category = r.category();
        if (category == null) {
            category = categorizer.suggest(r.description(), r.type());
        } else if (category.isIncome() != (r.type() == TxnType.INCOME)) {
            throw new IllegalArgumentException("Category does not match transaction type");
        }
        t.setType(r.type());
        t.setAmount(r.amount());
        t.setCategory(category);
        t.setDescription(r.description() == null ? null : r.description().trim());
        t.setTxnDate(r.date());
        t.setPaymentMode(r.paymentMode());
    }

    static TxnResponse toDto(Transaction t) {
        return new TxnResponse(t.getId(), t.getType(), t.getAmount(), t.getCategory(), t.getCategory().label(),
                t.getDescription(), t.getTxnDate(), t.getPaymentMode());
    }
}
