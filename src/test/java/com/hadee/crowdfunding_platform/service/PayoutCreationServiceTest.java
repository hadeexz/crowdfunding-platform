package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;

@ExtendWith(MockitoExtension.class)
class PayoutCreationServiceTest {

    @Mock
    private CampaignRepository campaignRepo;
    @Mock
    private PayoutCreator payoutCreator;
    @Mock
    private GiveLivesProperties props;

    @InjectMocks
    private PayoutCreationService service;

    @BeforeEach
    void setUp() {
        when(props.getJobBatchSize()).thenReturn(50);
    }

    private void missing(Long... ids) {
        when(campaignRepo.findIdsWithoutPayout(any(CampaignStatus.class), any(Pageable.class)))
                .thenReturn(List.of(ids));
    }

    @Test
    void creates_a_payout_for_every_campaign_that_is_missing_one() {
        missing(1L, 2L);
        when(payoutCreator.createFor(1L)).thenReturn(new Payout());
        when(payoutCreator.createFor(2L)).thenReturn(new Payout());

        assertEquals(2, service.createMissingPayouts());
    }

    @Test
    void a_campaign_that_cannot_get_a_payout_is_skipped() {
        missing(1L, 2L);
        when(payoutCreator.createFor(1L)).thenReturn(null);
        when(payoutCreator.createFor(2L)).thenReturn(new Payout());

        assertEquals(1, service.createMissingPayouts());
    }

    @Test
    void one_unexpected_error_does_not_stop_the_other_payouts() {
        missing(1L, 2L);
        when(payoutCreator.createFor(1L)).thenThrow(new IllegalStateException("boom"));
        when(payoutCreator.createFor(2L)).thenReturn(new Payout());

        assertEquals(1, service.createMissingPayouts());
    }

    @Test
    void a_payout_that_already_exists_is_not_an_error() {
        missing(1L, 2L);
        when(payoutCreator.createFor(1L)).thenThrow(new DataIntegrityViolationException("duplicate"));
        when(payoutCreator.createFor(2L)).thenReturn(new Payout());

        assertEquals(1, service.createMissingPayouts());
    }
}