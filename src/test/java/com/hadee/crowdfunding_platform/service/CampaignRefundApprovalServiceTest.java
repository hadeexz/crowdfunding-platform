package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.dto.RefundApprovalResponse;
import com.hadee.crowdfunding_platform.entity.AdminAction;
import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;
import com.hadee.crowdfunding_platform.entity.enums.AdminTargetType;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.DonationStatus;
import com.hadee.crowdfunding_platform.entity.enums.PaymentStatus;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;
import com.hadee.crowdfunding_platform.entity.enums.Role;
import com.hadee.crowdfunding_platform.exception.ConflictException;
import com.hadee.crowdfunding_platform.exception.ForbiddenActionException;
import com.hadee.crowdfunding_platform.repository.AdminActionRepository;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;
import com.hadee.crowdfunding_platform.repository.PaymentTransactionRepository;
import com.hadee.crowdfunding_platform.repository.PayoutRepository;
import com.hadee.crowdfunding_platform.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class CampaignRefundApprovalServiceTest {

    private static final Long ADMIN_ID = 1L;
    private static final Long CAMPAIGN_ID = 5L;
    private static final Long PAYOUT_ID = 9L;
    private static final String IP = "10.0.0.1";
    private static final List<PaymentStatus> REFUND_STARTED =
            List.of(PaymentStatus.REFUND_INITIATED, PaymentStatus.REFUNDED);

    @Mock
    private CampaignRepository campaignRepo;
    @Mock
    private UserRepository userRepo;
    @Mock
    private PayoutRepository payoutRepo;
    @Mock
    private PaymentTransactionRepository paymentRepo;
    @Mock
    private AdminActionRepository auditRepo;
    @Mock
    private SuspendedRefundCloser closer;
    @Mock
    private GiveLivesProperties props;

    @InjectMocks
    private CampaignRefundApprovalService service;

    // ---------------------------------------------------------------- helpers

    private User admin() {
        User u = new User();
        u.setId(ADMIN_ID);
        u.setRole(Role.ADMIN);
        when(userRepo.findById(ADMIN_ID)).thenReturn(Optional.of(u));
        return u;
    }

    private void campaign(CampaignStatus status) {
        Campaign c = new Campaign();
        c.setId(CAMPAIGN_ID);
        c.setStatus(status);
        when(campaignRepo.findById(CAMPAIGN_ID)).thenReturn(Optional.of(c));
    }

    private void alreadyApproved(boolean value) {
        when(auditRepo.existsByTargetTypeAndTargetIdAndActionType(
                AdminTargetType.CAMPAIGN, CAMPAIGN_ID, AdminActionType.APPROVE_CAMPAIGN_REFUND)).thenReturn(value);
    }

    private void payout(PayoutStatus status) {
        Payout p = new Payout();
        p.setId(PAYOUT_ID);
        p.setStatus(status);
        when(payoutRepo.findByCampaignId(CAMPAIGN_ID)).thenReturn(Optional.of(p));
    }

    private void noPayout() {
        when(payoutRepo.findByCampaignId(CAMPAIGN_ID)).thenReturn(Optional.empty());
    }

    private void paymentsMarked(int count) {
        when(paymentRepo.markCampaignPaymentsForRefund(CAMPAIGN_ID, PaymentStatus.SUCCESS,
                PaymentStatus.REFUND_INITIATED)).thenReturn(count);
    }

    // ---------------------------------------------------------- approveRefund

    @Test
    void a_normal_user_cannot_approve_a_refund() {
        User u = new User();
        u.setId(ADMIN_ID);
        u.setRole(Role.USER);
        when(userRepo.findById(ADMIN_ID)).thenReturn(Optional.of(u));

        assertThrows(ForbiddenActionException.class,
                () -> service.approveRefund(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
        verifyNoInteractions(campaignRepo, paymentRepo, auditRepo);
    }

    @Test
    void only_a_suspended_campaign_can_be_refunded() {
        admin();
        campaign(CampaignStatus.ACTIVE);

        assertThrows(ConflictException.class,
                () -> service.approveRefund(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
        verifyNoInteractions(paymentRepo, auditRepo);
    }

    @Test
    void a_second_approval_is_refused() {
        admin();
        campaign(CampaignStatus.SUSPENDED);
        alreadyApproved(true);

        assertThrows(ConflictException.class,
                () -> service.approveRefund(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
        verifyNoInteractions(paymentRepo);
    }

    @Test
    void a_campaign_whose_payout_was_released_cannot_be_refunded() {
        admin();
        campaign(CampaignStatus.SUSPENDED);
        alreadyApproved(false);
        payout(PayoutStatus.RELEASED);

        assertThrows(ConflictException.class,
                () -> service.approveRefund(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
        verifyNoInteractions(paymentRepo);
    }

    @Test
    void a_campaign_with_nothing_to_refund_is_refused() {
        admin();
        campaign(CampaignStatus.SUSPENDED);
        alreadyApproved(false);
        noPayout();
        paymentsMarked(0);
        when(paymentRepo.existsByDonationCampaignIdAndStatusIn(CAMPAIGN_ID, REFUND_STARTED)).thenReturn(false);

        assertThrows(ConflictException.class,
                () -> service.approveRefund(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
        verify(auditRepo, never()).save(any(AdminAction.class));
    }

    @Test
    void approving_queues_the_payments_rejects_the_payout_and_writes_the_audit_row() {
        User admin = admin();
        campaign(CampaignStatus.SUSPENDED);
        alreadyApproved(false);
        payout(PayoutStatus.UNDER_REVIEW);
        paymentsMarked(3);
        when(payoutRepo.markRejected(eq(PAYOUT_ID), any(), eq(PayoutStatus.REJECTED), eq(admin),
                any(LocalDateTime.class), anyString())).thenReturn(1);

        RefundApprovalResponse response = service.approveRefund(ADMIN_ID, CAMPAIGN_ID, "  scam confirmed  ", IP);

        assertEquals(3, response.paymentsMarkedForRefund());
        ArgumentCaptor<AdminAction> captor = ArgumentCaptor.forClass(AdminAction.class);
        verify(auditRepo).save(captor.capture());
        assertEquals(AdminActionType.APPROVE_CAMPAIGN_REFUND, captor.getValue().getActionType());
        assertEquals(CAMPAIGN_ID, captor.getValue().getTargetId());
        assertEquals("scam confirmed", captor.getValue().getReason());
    }

    @Test
    void a_campaign_without_a_payout_is_refunded_without_touching_payouts() {
        admin();
        campaign(CampaignStatus.SUSPENDED);
        alreadyApproved(false);
        noPayout();
        paymentsMarked(2);

        RefundApprovalResponse response = service.approveRefund(ADMIN_ID, CAMPAIGN_ID, "scam", IP);

        assertEquals(2, response.paymentsMarkedForRefund());
        verify(payoutRepo, never()).markRejected(any(), any(), any(), any(), any(), any());
        verify(auditRepo).save(any(AdminAction.class));
    }

    @Test
    void a_payout_that_changed_at_the_same_moment_stops_the_approval() {
        admin();
        campaign(CampaignStatus.SUSPENDED);
        alreadyApproved(false);
        payout(PayoutStatus.APPROVED);
        paymentsMarked(1);
        when(payoutRepo.markRejected(eq(PAYOUT_ID), any(), eq(PayoutStatus.REJECTED), any(),
                any(LocalDateTime.class), anyString())).thenReturn(0);

        assertThrows(ConflictException.class,
                () -> service.approveRefund(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
                verify(auditRepo, never()).save(any(AdminAction.class));
    }

    // ------------------------------------------------- finishApprovedCampaigns

    private void readyIds(Long... ids) {
        when(props.getJobBatchSize()).thenReturn(50);
        when(campaignRepo.findIdsReadyForSuspendedRefundClose(eq(CampaignStatus.SUSPENDED),
                eq(AdminTargetType.CAMPAIGN), eq(AdminActionType.APPROVE_CAMPAIGN_REFUND),
                eq(DonationStatus.REFUNDED), eq(CampaignRefundCloser.OPEN_PAYMENT_STATUSES),
                any(Pageable.class))).thenReturn(List.of(ids));
    }

    @Test
    void finishing_counts_only_the_campaigns_that_were_really_closed() {
        readyIds(1L, 2L);
        when(closer.markRefundedIfDone(1L)).thenReturn(true);
        when(closer.markRefundedIfDone(2L)).thenReturn(false);

        assertEquals(1, service.finishApprovedCampaigns());
    }

    @Test
    void one_failing_campaign_does_not_stop_the_others() {
        readyIds(1L, 2L);
        when(closer.markRefundedIfDone(1L)).thenThrow(new IllegalStateException("boom"));
        when(closer.markRefundedIfDone(2L)).thenReturn(true);

        assertEquals(1, service.finishApprovedCampaigns());
    }
}