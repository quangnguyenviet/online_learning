package com.vitube.online_learning.repository;

import com.vitube.online_learning.entity.PendingOrder;
import com.vitube.online_learning.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PendingOrderRepository extends JpaRepository<PendingOrder, String> {
    Optional<PendingOrder> findByOrderCode(String orderCode);

    Optional<PendingOrder> findByOrderCodeAndStatus(String orderCode, PaymentStatus status);

    boolean existsByReferenceCode(String referenceCode);
}
