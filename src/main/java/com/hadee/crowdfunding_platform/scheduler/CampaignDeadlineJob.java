package com.hadee.crowdfunding_platform.scheduler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.hadee.crowdfunding_platform.service.CampaignDeadlineService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class CampaignDeadlineJob {

    private final CampaignDeadlineService deadlineService;

    // fixedDelay: the next run starts AFTER the previous one finished, so runs never overlap.
    @Scheduled(fixedDelayString = "${givelives.deadline-job-interval-ms}", initialDelay = 30_000)
    public void run() {
        try {
            deadlineService.closeExpiredCampaigns();
        } catch (RuntimeException e) {
            log.error("Deadline job failed", e);
        }
    }
}