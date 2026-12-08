package com.hadee.crowdfunding_platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.hadee.crowdfunding_platform.entity.Campaign;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;

@ExtendWith(MockitoExtension.class)
class CampaignCloserTest {

    @Mock
    private CampaignRepository campaignRepository;

    @InjectMocks
    private CampaignCloser closer;

    // daysLeft: negative = deadline already passed
    private Campaign campaign(CampaignStatus status, String goal, String current, int daysLeft) {
        Campaign c = new Campaign();
        c.setStatus(status);
        c.setGoalAmount(new BigDecimal(goal));
        c.setCurrentAmount(new BigDecimal(current));
        c.setDeadline(LocalDateTime.now(ZoneOffset.UTC).plusDays(daysLeft));
        when(campaignRepository.findById(1L)).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void goal_reached_campaign_becomes_successful_at_deadline() {
        Campaign c = campaign(CampaignStatus.GOAL_REACHED, "1000", "1000", -1);

        assertEquals(CampaignStatus.SUCCESSFUL, closer.closeOne(1L));
        assertEquals(CampaignStatus.SUCCESSFUL, c.getStatus());
    }

    @Test
    void active_campaign_below_goal_becomes_failed_at_deadline() {
        Campaign c = campaign(CampaignStatus.ACTIVE, "1000", "300", -1);

        assertEquals(CampaignStatus.FAILED, closer.closeOne(1L));
        assertEquals(CampaignStatus.FAILED, c.getStatus());
    }

    @Test
    void campaign_before_its_deadline_is_left_alone() {
        Campaign c = campaign(CampaignStatus.ACTIVE, "1000", "300", 5);

        assertNull(closer.closeOne(1L));
        assertEquals(CampaignStatus.ACTIVE, c.getStatus());
    }

    @Test
    void suspended_campaign_is_never_closed_by_the_job() {
        Campaign c = campaign(CampaignStatus.SUSPENDED, "1000", "300", -1);

        assertNull(closer.closeOne(1L));
        assertEquals(CampaignStatus.SUSPENDED, c.getStatus());
    }

    @Test
    void already_closed_campaign_is_not_changed_again() {
        Campaign c = campaign(CampaignStatus.FAILED, "1000", "300", -1);

        assertNull(closer.closeOne(1L));
        assertEquals(CampaignStatus.FAILED, c.getStatus());
    }

    @Test
    void unknown_campaign_returns_null() {
        when(campaignRepository.findById(1L)).thenReturn(Optional.empty());

        assertNull(closer.closeOne(1L));
    }
}