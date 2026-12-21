package com.rupeewise.repo;

import com.rupeewise.domain.Transaction;
import com.rupeewise.domain.TxnType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findByUserIdAndTxnDateBetweenOrderByTxnDateDescIdDesc(Long userId, LocalDate from, LocalDate to);

    Optional<Transaction> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);

    /** Returns null when there are no matching rows. */
    @Query("select sum(t.amount) from Transaction t where t.userId = :u and t.type = :type "
            + "and t.txnDate between :from and :to")
    BigDecimal sumAmount(@Param("u") Long userId, @Param("type") TxnType type,
                         @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select t.category, sum(t.amount) from Transaction t where t.userId = :u "
            + "and t.type = com.rupeewise.domain.TxnType.EXPENSE and t.txnDate between :from and :to "
            + "group by t.category order by sum(t.amount) desc")
    List<Object[]> expenseByCategory(@Param("u") Long userId, @Param("from") LocalDate from, @Param("to") LocalDate to);
}
