package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hadee.crowdfunding_platform.dto.CampaignModerationResponse;
import com.hadee.crowdfunding_platform.dto.UserModerationResponse;
import com.hadee.crowdfunding_platform.entity.AdminAction;
import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.AdminActionType;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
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
class ModerationServiceTest {

    private static final Long ADMIN_ID = 1L;
    private static final Long TARGET_ID = 7L;
    private static final Long CAMPAIGN_ID = 5L;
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

    @InjectMocks
    private ModerationService service;

    // ---------------------------------------------------------------- helpers

    private User admin() {
        User u = new User();
        u.setId(ADMIN_ID);
        u.setRole(Role.ADMIN);
        when(userRepo.findById(ADMIN_ID)).thenReturn(Optional.of(u));
        return u;
    }

    private User target(Role role, boolean banned) {
        User u = new User();
        u.setId(TARGET_ID);
        u.setFullName("Target");
        u.setRole(role);
        u.setBanned(banned);
        if (banned) {
            u.setBanReason("old reason");
        }
        when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(u));
        return u;
    }

    private Campaign build(Long id, CampaignStatus status, String current, boolean creatorBanned,
                           LocalDateTime deadline) {
        User creator = new User();
        creator.setId(TARGET_ID);
        creator.setBanned(creatorBanned);

        Campaign c = new Campaign();
        c.setId(id);
        c.setTitle("Test campaign");
        c.setCreator(creator);
        c.setStatus(status);
        c.setGoalAmount(new BigDecimal("1000.00"));
        c.setCurrentAmount(new BigDecimal(current));
        c.setDeadline(deadline);
        return c;
    }

    private Campaign stubCampaign(CampaignStatus status, String current, boolean creatorBanned,
                                  LocalDateTime deadline) {
        Campaign c = build(CAMPAIGN_ID, status, current, creatorBanned, deadline);
        when(campaignRepo.findByIdWithCreator(CAMPAIGN_ID)).thenReturn(Optional.of(c));
        return c;
    }

    private void payoutOf(Long campaignId, PayoutStatus status) {
        Payout p = new Payout();
        p.setStatus(status);
        when(payoutRepo.findByCampaignId(campaignId)).thenReturn(Optional.of(p));
    }

    private void noRefundsStarted() {
        when(paymentRepo.existsByDonationCampaignIdAndStatusIn(CAMPAIGN_ID, REFUND_STARTED)).thenReturn(false);
    }

    private LocalDateTime future() {
        return LocalDateTime.now(ZoneOffset.UTC).plusDays(5);
    }

    private LocalDateTime past() {
        return LocalDateTime.now(ZoneOffset.UTC).minusDays(1);
    }

    // -------------------------------------------------------- suspend campaign

    @Test
    void a_normal_user_cannot_suspend() {
        User u = new User();
        u.setId(ADMIN_ID);
        u.setRole(Role.USER);
        when(userRepo.findById(ADMIN_ID)).thenReturn(Optional.of(u));

        assertThrows(ForbiddenActionException.class,
                () -> service.suspendCampaign(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
        verifyNoInteractions(campaignRepo, auditRepo);
    }

    @Test
    void suspending_an_active_campaign_saves_the_details_and_an_audit_row() {
        User admin = admin();
        Campaign c = stubCampaign(CampaignStatus.ACTIVE, "300.00", false, future());

        CampaignModerationResponse response = service.suspendCampaign(ADMIN_ID, CAMPAIGN_ID, "  fake story  ", IP);

        assertEquals(CampaignStatus.SUSPENDED, c.getStatus());
        assertEquals(admin, c.getSuspendedBy());
        assertNotNull(c.getSuspendedAt());
        assertEquals("fake story", c.getSuspensionReason());
        assertEquals(CampaignStatus.SUSPENDED, response.status());

        ArgumentCaptor<AdminAction> captor = ArgumentCaptor.forClass(AdminAction.class);
        verify(auditRepo).save(captor.capture());
        assertEquals(AdminActionType.SUSPEND_CAMPAIGN, captor.getValue().getActionType());
        assertEquals(CAMPAIGN_ID, captor.getValue().getTargetId());
        assertEquals("fake story", captor.getValue().getReason());
    }

    @Test
    void a_failed_campaign_cannot_be_suspended() {
        admin();
        stubCampaign(CampaignStatus.FAILED, "300.00", false, past());

        assertThrows(ConflictException.class,
                () -> service.suspendCampaign(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
        verifyNoInteractions(auditRepo);
    }

    @Test
    void a_successful_campaign_with_a_released_payout_cannot_be_suspended() {
        admin();
        stubCampaign(CampaignStatus.SUCCESSFUL, "1000.00", false, past());
        payoutOf(CAMPAIGN_ID, PayoutStatus.RELEASED);

        assertThrows(ConflictException.class,
                () -> service.suspendCampaign(ADMIN_ID, CAMPAIGN_ID, "scam", IP));
        verifyNoInteractions(auditRepo);
    }

    @Test
    void a_successful_campaign_with_a_payout_not_yet_released_can_be_suspended() {
        admin();
        Campaign c = stubCampaign(CampaignStatus.SUCCESSFUL, "1000.00", false, past());
        payoutOf(CAMPAIGN_ID, PayoutStatus.UNDER_REVIEW);

        service.suspendCampaign(ADMIN_ID, CAMPAIGN_ID, "scam", IP);

        assertEquals(CampaignStatus.SUSPENDED, c.getStatus());
    }

    // ------------------------------------------------------ unsuspend campaign

    @Test
    void only_a_suspended_campaign_can_be_unsuspended() {
        admin();
        stubCampaign(CampaignStatus.ACTIVE, "300.00", false, future());

        assertThrows(ConflictException.class, () -> service.unsuspendCampaign(ADMIN_ID, CAMPAIGN_ID, IP));
    }

    @Test
    void a_campaign_of_a_banned_creator_cannot_be_unsuspended() {
        admin();
        stubCampaign(CampaignStatus.SUSPENDED, "300.00", true, future());

        assertThrows(ConflictException.class, () -> service.unsuspendCampaign(ADMIN_ID, CAMPAIGN_ID, IP));
        verifyNoInteractions(paymentRepo);
    }

    @Test
    void a_campaign_whose_refunds_have_started_cannot_be_unsuspended() {
        admin();
        stubCampaign(CampaignStatus.SUSPENDED, "300.00", false, future());
        when(paymentRepo.existsByDonationCampaignIdAndStatusIn(CAMPAIGN_ID, REFUND_STARTED)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.unsuspendCampaign(ADMIN_ID, CAMPAIGN_ID, IP));
        verifyNoInteractions(auditRepo);
    }

    @Test
    void before_the_deadline_with_the_goal_not_met_it_becomes_active_and_the_suspension_is_cleared() {
        User admin = admin();
        Campaign c = stubCampaign(CampaignStatus.SUSPENDED, "300.00", false, future());
        c.setSuspendedBy(admin);
        c.setSuspendedAt(LocalDateTime.now(ZoneOffset.UTC));
        c.setSuspensionReason("scam");
        noRefundsStarted();

        service.unsuspendCampaign(ADMIN_ID, CAMPAIGN_ID, IP);

        assertEquals(CampaignStatus.ACTIVE, c.getStatus());
        assertNull(c.getSuspendedBy());
        assertNull(c.getSuspendedAt());
        assertNull(c.getSuspensionReason());

        ArgumentCaptor<AdminAction> captor = ArgumentCaptor.forClass(AdminAction.class);
        verify(auditRepo).save(captor.capture());
        assertEquals(AdminActionType.UNSUSPEND_CAMPAIGN, captor.getValue().getActionType());
    }

    @Test
    void before_the_deadline_with_the_goal_met_it_becomes_goal_reached() {
        admin();
        Campaign c = stubCampaign(CampaignStatus.SUSPENDED, "1000.00", false, future());
        noRefundsStarted();

        service.unsuspendCampaign(ADMIN_ID, CAMPAIGN_ID, IP);

        assertEquals(CampaignStatus.GOAL_REACHED, c.getStatus());
    }

    @Test
    void after_the_deadline_with_the_goal_met_it_becomes_successful() {
        admin();
        Campaign c = stubCampaign(CampaignStatus.SUSPENDED, "1000.00", false, past());
        noRefundsStarted();

        service.unsuspendCampaign(ADMIN_ID, CAMPAIGN_ID, IP);

        assertEquals(CampaignStatus.SUCCESSFUL, c.getStatus());
    }

    @Test
    void after_the_deadline_with_the_goal_not_met_it_becomes_failed() {
        admin();
        Campaign c = stubCampaign(CampaignStatus.SUSPENDED, "300.00", false, past());
        noRefundsStarted();

        service.unsuspendCampaign(ADMIN_ID, CAMPAIGN_ID, IP);

        assertEquals(CampaignStatus.FAILED, c.getStatus());
    }

    // ---------------------------------------------------------------- ban / unban

    @Test
    void banning_a_user_suspends_their_running_campaigns_and_ignores_the_rest() {
        admin();
        User user = target(Role.USER, false);

        Campaign active = build(1L, CampaignStatus.ACTIVE, "300.00", false, future());
        Campaign successful = build(2L, CampaignStatus.SUCCESSFUL, "1000.00", false, past());
        Campaign draft = build(3L, CampaignStatus.DRAFT, "0.00", false, future());
        Campaign failed = build(4L, CampaignStatus.FAILED, "300.00", false, past());
        when(campaignRepo.findByCreatorId(TARGET_ID)).thenReturn(List.of(active, successful, draft, failed));
        when(payoutRepo.findByCampaignId(2L)).thenReturn(Optional.empty());

        UserModerationResponse response = service.banUser(ADMIN_ID, TARGET_ID, "money laundering", IP);

        assertTrue(user.isBanned());
        assertEquals("money laundering", user.getBanReason());
        assertEquals(CampaignStatus.SUSPENDED, active.getStatus());
        assertEquals(CampaignStatus.SUSPENDED, successful.getStatus());
        assertEquals(CampaignStatus.DRAFT, draft.getStatus());
        assertEquals(CampaignStatus.FAILED, failed.getStatus());
        assertEquals("Creator banned: money laundering", active.getSuspensionReason());
        assertEquals(2, response.campaignsSuspended());
        assertEquals(0, response.campaignsSkipped());
        // one BAN_USER row and two SUSPEND_CAMPAIGN rows
        verify(auditRepo, times(3)).save(any(AdminAction.class));
    }

    @Test
    void a_campaign_with_a_released_payout_is_skipped_and_counted_when_banning() {
        admin();
        target(Role.USER, false);
        Campaign paidOut = build(2L, CampaignStatus.SUCCESSFUL, "1000.00", false, past());
        when(campaignRepo.findByCreatorId(TARGET_ID)).thenReturn(List.of(paidOut));
        payoutOf(2L, PayoutStatus.RELEASED);

        UserModerationResponse response = service.banUser(ADMIN_ID, TARGET_ID, "scam", IP);

        assertEquals(CampaignStatus.SUCCESSFUL, paidOut.getStatus());
        assertEquals(0, response.campaignsSuspended());
        assertEquals(1, response.campaignsSkipped());
    }

    @Test
    void an_admin_cannot_be_banned() {
        admin();
        target(Role.ADMIN, false);

        assertThrows(ForbiddenActionException.class, () -> service.banUser(ADMIN_ID, TARGET_ID, "x", IP));
        verifyNoInteractions(campaignRepo, auditRepo);
    }

    @Test
    void banning_a_user_who_is_already_banned_is_a_conflict() {
        admin();
        target(Role.USER, true);

        assertThrows(ConflictException.class, () -> service.banUser(ADMIN_ID, TARGET_ID, "x", IP));
        verifyNoInteractions(campaignRepo, auditRepo);
    }

    @Test
    void unbanning_allows_login_again_and_leaves_the_campaigns_suspended() {
        admin();
        User user = target(Role.USER, true);

        UserModerationResponse response = service.unbanUser(ADMIN_ID, TARGET_ID, IP);

        assertFalse(user.isBanned());
        assertNull(user.getBanReason());
        assertFalse(response.banned());
        verifyNoInteractions(campaignRepo);

        ArgumentCaptor<AdminAction> captor = ArgumentCaptor.forClass(AdminAction.class);
        verify(auditRepo).save(captor.capture());
        assertEquals(AdminActionType.UNBAN_USER, captor.getValue().getActionType());
    }

    @Test
    void unbanning_a_user_who_is_not_banned_is_a_conflict() {
        admin();
        target(Role.USER, false);

        assertThrows(ConflictException.class, () -> service.unbanUser(ADMIN_ID, TARGET_ID, IP));
        verifyNoInteractions(auditRepo);
    }
}