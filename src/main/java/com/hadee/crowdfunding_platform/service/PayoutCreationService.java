package com.hadee.crowdfunding_platform.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.hadee.crowdfunding_platform.config.GiveLivesProperties;
import com.hadee.crowdfunding_platform.entity.Payout;
import com.hadee.crowdfunding_platform.entity.enums.CampaignStatus;
import com.hadee.crowdfunding_platform.repository.CampaignRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PayoutCreationService {

    private final CampaignRepository campaignRepository;
    private final PayoutCreator payoutCreator;
    private final GiveLivesProperties props;

    // NOT @Transactional on purpose: each payout is created in its own small transaction.
    // Returns how many payouts were created in this run.
    public int createMissingPayouts() {
        List<Long> campaignIds = campaignRepository.findIdsWithoutPayout(
                CampaignStatus.SUCCESSFUL, PageRequest.of(0, props.getJobBatchSize()));

        int created = 0;
        for (Long campaignId : campaignIds) {
            try {
                Payout payout = payoutCreator.createFor(campaignId);
                if (payout != null) {
                    created++;
                    log.info("Payout created for campaign {}: gross {}, fee {}, creator gets {}, status {}",
                            campaignId, payout.getGrossAmount(), payout.getPlatformFee(),
                            payout.getPayoutAmount(), payout.getStatus());
                }
            } catch (DataIntegrityViolationException e) {
                // Another run created it at the same moment: the database allows one per campaign
                log.info("Payout for campaign {} already exists", campaignId);
            } catch (RuntimeException e) {
                log.error("Could not create the payout for campaign {}", campaignId, e);
            }
        }
        return created;
    }
}