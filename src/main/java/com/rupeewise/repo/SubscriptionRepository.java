package com.rupeewise.repo;

import com.rupeewise.domain.Subscription;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {
    List<Subscription> findByUserIdOrderByIdAsc(Long userId);
    Optional<Subscription> findByIdAndUserId(Long id, Long userId);
}
