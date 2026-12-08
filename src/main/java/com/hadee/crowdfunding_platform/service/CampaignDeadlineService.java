package com.hadee.crowdfunding_platform.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class CampaignDeadlineService {

    private final CampaignRepository campaignRepository;
    private final CampaignCloser campaignCloser;
    private final GiveLivesProperties props;

    // NOT @Transactional on purpose: every campaign is closed in its own small transaction.
    // Returns how many campaigns were closed in this run.
    public int closeExpiredCampaigns() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        List<Long> expiredIds = campaignRepository.findExpiredIds(
                List.of(CampaignStatus.ACTIVE, CampaignStatus.GOAL_REACHED),
                now,
                PageRequest.of(0, props.getJobBatchSize()));

        int closed = 0;
        for (Long id : expiredIds) {
            try {
                CampaignStatus result = campaignCloser.closeOne(id);
                if (result != null) {
                    closed++;
                    log.info("Campaign {} closed as {}", id, result);
                }
            } catch (ConcurrencyFailureException e) {
                // A payment touched the campaign at the same moment. The next run retries.
                log.warn("Campaign {} changed while closing, will retry on the next run", id);
            } catch (RuntimeException e) {
                // One bad campaign must not stop the others
                log.error("Could not close campaign {}", id, e);
            }
        }
        return closed;
    }
}