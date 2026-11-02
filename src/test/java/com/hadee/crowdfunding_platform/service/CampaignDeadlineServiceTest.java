package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Pageable;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;

@ExtendWith(MockitoExtension.class)
class CampaignDeadlineServiceTest {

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

    private void expired(Long... ids) {
        when(campaignRepository.findExpiredIds(anyCollection(), any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(ids));
    }

    @Test
    void closes_every_expired_campaign() {
        expired(1L, 2L);
        when(campaignCloser.closeOne(1L)).thenReturn(CampaignStatus.SUCCESSFUL);
        when(campaignCloser.closeOne(2L)).thenReturn(CampaignStatus.FAILED);

        assertEquals(2, service.closeExpiredCampaigns());
    }

    @Test
    void one_conflict_does_not_stop_the_other_campaigns() {
        expired(1L, 2L);
        when(campaignCloser.closeOne(1L)).thenThrow(new OptimisticLockingFailureException("changed"));
        when(campaignCloser.closeOne(2L)).thenReturn(CampaignStatus.FAILED);

        assertEquals(1, service.closeExpiredCampaigns());
        verify(campaignCloser).closeOne(2L);
    }

    @Test
    void one_unexpected_error_does_not_stop_the_other_campaigns() {
        expired(1L, 2L);
        when(campaignCloser.closeOne(1L)).thenThrow(new IllegalStateException("boom"));
        when(campaignCloser.closeOne(2L)).thenReturn(CampaignStatus.SUCCESSFUL);

        assertEquals(1, service.closeExpiredCampaigns());
    }

    @Test
    void nothing_expired_means_nothing_closed() {
        expired();

        assertEquals(0, service.closeExpiredCampaigns());
        verifyNoInteractions(campaignCloser);
    }
}