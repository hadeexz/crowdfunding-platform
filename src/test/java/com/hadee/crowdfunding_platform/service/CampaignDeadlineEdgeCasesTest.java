package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;

@ExtendWith(MockitoExtension.class)
class CampaignDeadlineEdgeCasesTest {

    @Mock
    private CampaignRepository campaignRepository;
    @Mock
    private CampaignCloser campaignCloser;
    @Mock
    private GiveLivesProperties props;

    @InjectMocks
    private CampaignDeadlineService service;

    @BeforeEach
    void setUp() {
        when(props.getJobBatchSize()).thenReturn(50);
    }

    @Test
    void only_active_and_goal_reached_campaigns_are_ever_looked_at() {
        service.closeExpiredCampaigns();

        // SUSPENDED, FAILED, REFUNDED etc. are never in the search, so the job cannot touch them
        verify(campaignRepository).findExpiredIds(
                eq(List.of(CampaignStatus.ACTIVE, CampaignStatus.GOAL_REACHED)),
                any(LocalDateTime.class),
                eq(PageRequest.of(0, 50)));
    }

    @Test
    void a_campaign_already_closed_by_someone_else_is_not_counted() {
        when(campaignRepository.findExpiredIds(anyCollection(), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(1L));
        when(campaignCloser.closeOne(1L)).thenReturn(null);

        assertEquals(0, service.closeExpiredCampaigns());
    }
}