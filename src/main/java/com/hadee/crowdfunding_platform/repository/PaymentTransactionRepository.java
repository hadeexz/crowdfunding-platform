package com.hadee.crowdfunding_platform.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.hadee.crowdfunding_platform.entity.PaymentTransaction;

import org.springframework.data.jpa.repository.EntityGraph;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

        // One query for a whole page of donations
    List<PaymentTransaction> findByDonationIdIn(Collection<Long> donationIds);

    Optional<PaymentTransaction> findByRazorpayOrderId(String razorpayOrderId);

    Optional<PaymentTransaction> findByRazorpayPaymentId(String razorpayPaymentId);

    Optional<PaymentTransaction> findByDonationId(Long donationId);

        boolean existsByDonationId(Long donationId);

    @Modifying
    @Query("update PaymentTransaction p set p.status = :to, p.failureReason = :reason "
            + "where p.donation.id = :donationId and p.status = :from")
    int changeStatusIfCurrent(@Param("donationId") Long donationId,
                              @Param("from") PaymentStatus from,
                              @Param("to") PaymentStatus to,
                              @Param("reason") String reason);

        // Loads donation and donor in the same query (no lazy-loading problems outside a transaction)
    @EntityGraph(attributePaths = {"donation", "donation.donor"})
    Optional<PaymentTransaction> findWithDonationByRazorpayOrderId(String razorpayOrderId);

        // Loads the payment, its donation and that donation's campaign in one query
    @EntityGraph(attributePaths = {"donation", "donation.campaign"})
    Optional<PaymentTransaction> findWithDonationById(Long id);

    // Changes the status and saves how much we owe, ONLY if the status is still what we expect.
    // Returns 1 if changed, 0 if somebody else changed it first.
    @Modifying
    @Query("update PaymentTransaction p set p.status = :to, p.refundAmount = :amount "
            + "where p.id = :id and p.status = :from")
    int changeStatusWithRefundAmount(@Param("id") Long id,
                                     @Param("from") PaymentStatus from,
                                     @Param("to") PaymentStatus to,
                                     @Param("amount") BigDecimal amount);

    // The refund went through: save the gateway's refund id and the time, clear old failure notes
    @Modifying
    @Query("update PaymentTransaction p set p.status = :to, p.razorpayRefundId = :refundId, "
            + "p.refundedAt = :at, p.failureReason = null "
            + "where p.id = :id and p.status = :from")
    int changeStatusWithRefundResult(@Param("id") Long id,
                                     @Param("from") PaymentStatus from,
                                     @Param("to") PaymentStatus to,
                                     @Param("refundId") String refundId,
                                     @Param("at") LocalDateTime at);

    // Remember why the last refund attempt failed
    @Modifying
    @Query("update PaymentTransaction p set p.failureReason = :reason "
            + "where p.id = :id and p.status = :status")
    int updateFailureReason(@Param("id") Long id,
                            @Param("status") PaymentStatus status,
                            @Param("reason") String reason);
}