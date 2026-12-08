package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.dto.PayoutResponse;
import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.User;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.entity.enums.PayoutStatus;
import com.hadee.crowdfunding_platform.entity.enums.Role;
import com.hadee.crowdfunding_platform.exception.ConflictException;
import com.hadee.crowdfunding_platform.exception.ForbiddenActionException;
import com.hadee.crowdfunding_platform.exception.ResourceNotFoundException;
import com.hadee.crowdfunding_platform.payment.PayoutGateway;
import com.hadee.crowdfunding_platform.repository.PayoutRepository;
import com.hadee.crowdfunding_platform.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class PayoutAdminServiceTest {

    private static final Long ADMIN_ID = 1L;
    private static final Long CREATOR_ID = 7L;
    private static final Long PAYOUT_ID = 9L;
    private static final String IP = "10.0.0.1";
    private static final BigDecimal AMOUNT = new BigDecimal("900.00");

    @Mock
    private PayoutRepository payoutRepo;
    @Mock
    private UserRepository userRepo;
    @Mock
    private PayoutStateService state;
    @Mock
    private PayoutGateway gateway;
    @Mock
    private GiveLivesProperties props;

    @InjectMocks
    private PayoutAdminService service;

    private void admin(Role role) {
        User u = new User();
        u.setId(ADMIN_ID);
        u.setRole(role);
        when(userRepo.findById(ADMIN_ID)).thenReturn(Optional.of(u));
    }

    private Payout build(Long id, Long creatorId, PayoutStatus status, boolean banned,
                         CampaignStatus campaignStatus) {
        User creator = new User();
        creator.setId(creatorId);
        creator.setBanned(banned);

        Campaign campaign = new Campaign();
        campaign.setId(5L);
        campaign.setTitle("Test campaign");
        campaign.setStatus(campaignStatus);

        Payout p = new Payout();
        p.setId(id);
        p.setCreator(creator);
        p.setCampaign(campaign);
        p.setStatus(status);
        p.setPayoutAmount(AMOUNT);
        p.setGrossAmount(new BigDecimal("1000.00"));
        p.setPlatformFee(new BigDecimal("100.00"));
        return p;
    }

    private Payout stub(PayoutStatus status) {
        Payout p = build(PAYOUT_ID, CREATOR_ID, status, false, CampaignStatus.SUCCESSFUL);
        when(payoutRepo.findWithDetailsById(PAYOUT_ID)).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void a_normal_user_cannot_approve() {
        admin(Role.USER);

        assertThrows(ForbiddenActionException.class, () -> service.approve(ADMIN_ID, PAYOUT_ID, IP));
        verifyNoInteractions(state);
    }

    @Test
    void an_admin_cannot_review_their_own_payout() {
        admin(Role.ADMIN);
        Payout own = build(PAYOUT_ID, ADMIN_ID, PayoutStatus.UNDER_REVIEW, false, CampaignStatus.SUCCESSFUL);
        when(payoutRepo.findWithDetailsById(PAYOUT_ID)).thenReturn(Optional.of(own));

        assertThrows(ForbiddenActionException.class, () -> service.approve(ADMIN_ID, PAYOUT_ID, IP));
        verifyNoInteractions(state);
    }

    @Test
    void a_payout_that_does_not_exist_is_not_found() {
        admin(Role.ADMIN);
        when(payoutRepo.findWithDetailsById(PAYOUT_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.approve(ADMIN_ID, PAYOUT_ID, IP));
    }

    @Test
    void approve_changes_the_state_and_returns_the_payout() {
        admin(Role.ADMIN);
        stub(PayoutStatus.UNDER_REVIEW);

        PayoutResponse response = service.approve(ADMIN_ID, PAYOUT_ID, IP);

        verify(state).approve(PAYOUT_ID, ADMIN_ID, IP);
        assertEquals(PAYOUT_ID, response.id());
    }

    @Test
    void reject_passes_the_trimmed_reason() {
        admin(Role.ADMIN);
        stub(PayoutStatus.UNDER_REVIEW);

        service.reject(ADMIN_ID, PAYOUT_ID, "  suspicious  ", IP);

        verify(state).reject(PAYOUT_ID, ADMIN_ID, "suspicious", IP);
    }

    @Test
    void release_of_an_approved_payout_sends_the_money_and_marks_it_released() {
        admin(Role.ADMIN);
        stub(PayoutStatus.APPROVED);
        when(gateway.send(PAYOUT_ID, AMOUNT)).thenReturn("PAYOUT_MOCK_9");
        when(state.markReleased(PAYOUT_ID, List.of(PayoutStatus.PENDING, PayoutStatus.APPROVED),
                "PAYOUT_MOCK_9", ADMIN_ID, IP)).thenReturn(true);

        PayoutResponse response = service.release(ADMIN_ID, PAYOUT_ID, IP);

        assertEquals(PAYOUT_ID, response.id());
        verify(gateway).send(PAYOUT_ID, AMOUNT);
    }

    @Test
    void a_payout_still_under_review_cannot_be_released() {
        admin(Role.ADMIN);
        stub(PayoutStatus.UNDER_REVIEW);

        assertThrows(ConflictException.class, () -> service.release(ADMIN_ID, PAYOUT_ID, IP));
        verifyNoInteractions(gateway);
        verify(state, never()).markReleased(any(), any(), any(), any(), any());
    }

    @Test
    void a_banned_creator_cannot_be_paid() {
        admin(Role.ADMIN);
        Payout p = build(PAYOUT_ID, CREATOR_ID, PayoutStatus.APPROVED, true, CampaignStatus.SUCCESSFUL);
        when(payoutRepo.findWithDetailsById(PAYOUT_ID)).thenReturn(Optional.of(p));

        assertThrows(ConflictException.class, () -> service.release(ADMIN_ID, PAYOUT_ID, IP));
        verifyNoInteractions(gateway);
    }

    @Test
    void release_fails_cleanly_when_someone_else_changed_the_payout_first() {
        admin(Role.ADMIN);
        stub(PayoutStatus.APPROVED);
        when(gateway.send(PAYOUT_ID, AMOUNT)).thenReturn("PAYOUT_MOCK_9");
        when(state.markReleased(eq(PAYOUT_ID), any(), eq("PAYOUT_MOCK_9"), eq(ADMIN_ID), eq(IP)))
                .thenReturn(false);

        assertThrows(ConflictException.class, () -> service.release(ADMIN_ID, PAYOUT_ID, IP));
    }

    @Test
    void automatic_release_pays_a_small_pending_payout() {
        when(props.getJobBatchSize()).thenReturn(50);
        when(payoutRepo.findIdsReadyForAutoRelease(eq(PayoutStatus.PENDING),
                eq(CampaignStatus.SUCCESSFUL), any(Pageable.class))).thenReturn(List.of(PAYOUT_ID));
        stub(PayoutStatus.PENDING);
        when(gateway.send(PAYOUT_ID, AMOUNT)).thenReturn("PAYOUT_MOCK_9");
        when(state.markReleased(PAYOUT_ID, List.of(PayoutStatus.PENDING), "PAYOUT_MOCK_9", null, null))
                .thenReturn(true);

        assertEquals(1, service.releasePendingPayouts());
    }

    @Test
    void one_failing_payout_does_not_stop_the_automatic_release_of_the_others() {
        when(props.getJobBatchSize()).thenReturn(50);
        when(payoutRepo.findIdsReadyForAutoRelease(eq(PayoutStatus.PENDING),
                eq(CampaignStatus.SUCCESSFUL), any(Pageable.class))).thenReturn(List.of(9L, 10L));
        when(payoutRepo.findWithDetailsById(9L)).thenThrow(new IllegalStateException("boom"));
        Payout second = build(10L, CREATOR_ID, PayoutStatus.PENDING, false, CampaignStatus.SUCCESSFUL);
        when(payoutRepo.findWithDetailsById(10L)).thenReturn(Optional.of(second));
        when(gateway.send(10L, AMOUNT)).thenReturn("PAYOUT_MOCK_10");
        when(state.markReleased(10L, List.of(PayoutStatus.PENDING), "PAYOUT_MOCK_10", null, null))
                .thenReturn(true);

        assertEquals(1, service.releasePendingPayouts());
    }
}