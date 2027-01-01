package com.vitube.online_learning.entity;

import com.vitube.online_learning.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Entity
@Table(name = "pending_orders")
public class PendingOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "order_code", unique = true, nullable = false)
    private String orderCode;

    @Column(name = "course_id", nullable = false)
    private String courseId;

    @Column(name = "user_email", nullable = false)
    private String userEmail;

    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status;

    @Column(name = "reference_code")
    private String referenceCode;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;
}
