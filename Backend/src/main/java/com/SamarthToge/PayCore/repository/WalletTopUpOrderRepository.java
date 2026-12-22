package com.SamarthToge.PayCore.repository;

import com.SamarthToge.PayCore.model.WalletTopUpOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface WalletTopUpOrderRepository extends JpaRepository<WalletTopUpOrder, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM WalletTopUpOrder o WHERE o.razorpayOrderId = :orderId AND o.userId = :userId")
    Optional<WalletTopUpOrder> findByRazorpayOrderIdAndUserIdForUpdate(
            @Param("orderId") String orderId,
            @Param("userId") UUID userId
    );
}
