package com.SamarthToge.PayCore.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Tracks Razorpay test-mode wallet top-up orders to enforce amount integrity and single-capture settlement.
 */
@Entity
@Table(
        name = "wallet_topup_orders",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_topup_razorpay_order_id", columnNames = "razorpay_order_id"),
                @UniqueConstraint(name = "uk_topup_razorpay_payment_id", columnNames = "razorpay_payment_id")
        },
        indexes = @Index(name = "idx_topup_user_created", columnList = "user_id, created_at")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WalletTopUpOrder extends BaseAuditEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "wallet_id", nullable = false, updatable = false)
    private UUID walletId;

    @Column(name = "razorpay_order_id", nullable = false, updatable = false, length = 64)
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id", length = 64)
    private String razorpayPaymentId;

    @Column(name = "amount_paise", nullable = false, updatable = false)
    private long amountPaise;

    @Column(nullable = false, updatable = false, length = 3)
    @Builder.Default
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private TopUpOrderStatus status = TopUpOrderStatus.CREATED;
}
