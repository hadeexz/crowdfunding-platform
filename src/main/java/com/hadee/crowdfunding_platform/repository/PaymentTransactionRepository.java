package com.hadee.crowdfunding_platform.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.hadee.crowdfunding_platform.dto.PayoutTotals;

import com.hadee.crowdfunding_platform.entity.PaymentTransaction;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    // One query for a whole page of donations
    List<PaymentTransaction> findByDonationIdIn(Collection<Long> donationIds);

    Optional<PaymentTransaction> findByRazorpayOrderId(String razorpayOrderId);

    Optional<PaymentTransaction> findByRazorpayPaymentId(String razorpayPaymentId);

    Optional<PaymentTransaction> findByDonationId(Long donationId);

    boolean existsByDonationId(Long donationId);

    // Changes the payment of a donation from one status to another ONLY if it is still in the
    // expected status. Returns 1 if changed, 0 if it had already moved on.
    @Modifying
    @Query("update PaymentTransaction p set p.status = :to, p.failureReason = :reason "
            + "where p.donation.id = :donationId and p.status = :from")
    int changeStatusIfCurrent(@Param("donationId") Long donationId,
                              @Param("from") PaymentStatus from,
                              @Param("to") PaymentStatus to,
                              @Param("reason") String reason);

    // Remember why the last refund attempt failed AND count the attempt
    @Modifying
    @Query("update PaymentTransaction p set p.failureReason = :reason, "
            + "p.refundAttempts = p.refundAttempts + 1 "
            + "where p.id = :id and p.status = :status")
    int recordRefundFailure(@Param("id") Long id,
                            @Param("status") PaymentStatus status,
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

    // Payments we already owe a refund for, which we have not given up on yet
    @Query("select p.id from PaymentTransaction p "
            + "where p.status = :status and p.refundAttempts < :maxAttempts "
            + "order by p.id")
    List<Long> findIdsToRefund(@Param("status") PaymentStatus status,
                               @Param("maxAttempts") int maxAttempts,
                               Pageable pageable);

    // Counted payments (SUCCESS) whose campaign is in a given status, for example FAILED
    @Query("select p.id from PaymentTransaction p "
            + "where p.status = :status and p.donation.campaign.status = :campaignStatus "
            + "and p.refundAttempts < :maxAttempts "
            + "order by p.id")
    List<Long> findIdsToRefundByCampaignStatus(@Param("status") PaymentStatus status,
                                               @Param("campaignStatus") CampaignStatus campaignStatus,
                                               @Param("maxAttempts") int maxAttempts,
                                               Pageable pageable);

    // How many refunds are stuck (tried too many times)
    long countByStatusAndRefundAttemptsGreaterThanEqual(PaymentStatus status, int attempts);

    // "Is any payment of this campaign still in one of these statuses?"
    boolean existsByDonationCampaignIdAndStatusIn(Long campaignId, Collection<PaymentStatus> statuses);


        // Adds up a campaign's payments with the given status (null totals if there are none)
    @Query("select new com.hadee.crowdfunding_platform.dto.PayoutTotals("
            + "sum(p.amount), sum(p.platformFee), sum(p.netAmount)) "
            + "from PaymentTransaction p "
            + "where p.donation.campaign.id = :campaignId and p.status = :status")
    PayoutTotals sumForPayout(@Param("campaignId") Long campaignId,
                              @Param("status") PaymentStatus status);



                                  // Moves ALL counted payments of one campaign into "refund owed", and records how much we owe.
    // The refund is the NET amount, so the 10% service fee stays with us. Returns how many changed.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update PaymentTransaction p set p.status = :to, p.refundAmount = p.netAmount, "
            + "p.failureReason = null "
            + "where p.status = :from "
            + "and p.donation.id in (select d.id from Donation d where d.campaign.id = :campaignId)")
    int markCampaignPaymentsForRefund(@Param("campaignId") Long campaignId,
                                      @Param("from") PaymentStatus from,
                                      @Param("to") PaymentStatus to);
}