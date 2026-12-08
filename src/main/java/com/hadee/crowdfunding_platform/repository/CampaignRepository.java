package com.hadee.crowdfunding_platform.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;

import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;


import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;
import com.hadee.crowdfunding_platform.entity.enums.AdminTargetType;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;


import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;

public interface CampaignRepository
        extends JpaRepository<Campaign, Long>, JpaSpecificationExecutor<Campaign> {

                // The admin's review list, oldest suspension first, creator loaded in the same query
    @EntityGraph(attributePaths = "creator")
    List<Campaign> findByStatusOrderBySuspendedAtAsc(CampaignStatus status);

    // Suspended campaigns whose refund was approved by an admin and is now fully done:
    // at least one donation refunded, and no payment still open
    @Query("select c.id from Campaign c where c.status = :status "
            + "and exists (select a.id from AdminAction a where a.targetType = :targetType "
            + "and a.targetId = c.id and a.actionType = :actionType) "
            + "and exists (select d.id from Donation d where d.campaign = c and d.status = :refunded) "
            + "and not exists (select p.id from PaymentTransaction p "
            + "where p.donation.campaign = c and p.status in :open) "
            + "order by c.id")
    List<Long> findIdsReadyForSuspendedRefundClose(@Param("status") CampaignStatus status,
                                                   @Param("targetType") AdminTargetType targetType,
                                                   @Param("actionType") AdminActionType actionType,
                                                   @Param("refunded") DonationStatus refunded,
                                                   @Param("open") Collection<PaymentStatus> open,
                                                   Pageable pageable);

    List<Campaign> findByCreatorId(Long creatorId);

        // Ids of campaigns that should be closed. We fetch only ids, then close each one separately.
    @Query("select c.id from Campaign c "
            + "where c.status in :statuses and c.deadline <= :now "
            + "order by c.deadline asc")
    List<Long> findExpiredIds(@Param("statuses") Collection<CampaignStatus> statuses,
                              @Param("now") LocalDateTime now,
                              Pageable pageable);

        // Campaigns in the given status that had donations refunded and have NO refund still open
    @Query("select c.id from Campaign c where c.status = :campaignStatus "
            + "and exists (select d.id from Donation d "
            + "            where d.campaign = c and d.status = :refundedDonation) "
            + "and not exists (select p.id from PaymentTransaction p "
            + "                where p.donation.campaign = c and p.status in :openPayments) "
            + "order by c.id")
    List<Long> findReadyToMarkRefunded(@Param("campaignStatus") CampaignStatus campaignStatus,
                                       @Param("refundedDonation") DonationStatus refundedDonation,
                                       @Param("openPayments") Collection<PaymentStatus> openPayments,
                                       Pageable pageable);

    List<Campaign> findByStatus(CampaignStatus status);

    List<Campaign> findByStatusAndDeadlineBefore(CampaignStatus status, LocalDateTime time);

    @Query("select c from Campaign c join fetch c.creator where c.id = :id")
    Optional<Campaign> findByIdWithCreator(@Param("id") Long id);

    // Same method Spring already provides, but now it loads the creator with each campaign
    @Override
    @EntityGraph(attributePaths = "creator")
    Page<Campaign> findAll(Specification<Campaign> spec, Pageable pageable);

        // Campaigns in the given status that have no payout yet
    @Query("select c.id from Campaign c where c.status = :status "
            + "and not exists (select p.id from Payout p where p.campaign = c) "
            + "order by c.id")
    List<Long> findIdsWithoutPayout(@Param("status") CampaignStatus status, Pageable pageable);
}