package com.hadee.crowdfunding_platform.repository;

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

import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;

public interface PayoutRepository extends JpaRepository<Payout, Long> {

    Optional<Payout> findByCampaignId(Long campaignId);

    List<Payout> findByStatus(PayoutStatus status);

    boolean existsByCampaignId(Long campaignId);

    // Admin queue: oldest first, with campaign and creator loaded in the same query
    @EntityGraph(attributePaths = {"campaign", "creator"})
    List<Payout> findByStatusOrderByCreatedAtAsc(PayoutStatus status);

    @EntityGraph(attributePaths = {"campaign", "creator"})
    Optional<Payout> findWithDetailsById(Long id);

    // Small payouts that can be paid without a human: no review needed, creator not banned,
    // campaign still successful
    @Query("select p.id from Payout p "
            + "where p.status = :status and p.requiresReview = false "
            + "and p.creator.banned = false and p.campaign.status = :campaignStatus "
            + "order by p.id")
    List<Long> findIdsReadyForAutoRelease(@Param("status") PayoutStatus status,
                                          @Param("campaignStatus") CampaignStatus campaignStatus,
                                          Pageable pageable);

    // Approve: changes the status ONLY if it is still what we expect. Returns 1 if changed, 0 if not.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Payout p set p.status = :to, p.reviewedBy = :admin, p.reviewedAt = :at "
            + "where p.id = :id and p.status = :from")
    int markReviewed(@Param("id") Long id,
                     @Param("from") PayoutStatus from,
                     @Param("to") PayoutStatus to,
                     @Param("admin") User admin,
                     @Param("at") LocalDateTime at);

    // Reject: allowed from several statuses, and the reason is saved as remarks
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Payout p set p.status = :to, p.reviewedBy = :admin, p.reviewedAt = :at, "
            + "p.remarks = :remarks where p.id = :id and p.status in :froms")
    int markRejected(@Param("id") Long id,
                     @Param("froms") Collection<PayoutStatus> froms,
                     @Param("to") PayoutStatus to,
                     @Param("admin") User admin,
                     @Param("at") LocalDateTime at,
                     @Param("remarks") String remarks);

    // Release: saves the transfer reference and the time
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Payout p set p.status = :to, p.payoutReference = :reference, p.releasedAt = :at "
            + "where p.id = :id and p.status in :froms")
    int markReleased(@Param("id") Long id,
                     @Param("froms") Collection<PayoutStatus> froms,
                     @Param("to") PayoutStatus to,
                     @Param("reference") String reference,
                     @Param("at") LocalDateTime at);
}