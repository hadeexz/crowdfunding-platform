package com.hadee.crowdfunding_platform.scheduler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.hadee.crowdfunding_platform.service.RefundSweepService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class RefundJob {

    private final RefundSweepService refundSweepService;

    // fixedDelay: the next run starts AFTER the previous one finished, so runs never overlap.
    @Scheduled(fixedDelayString = "${givelives.refund-job-interval-ms}", initialDelay = 45_000)
    public void run() {
        try {
            refundSweepService.run();
        } catch (RuntimeException e) {
            log.error("Refund job failed", e);
        }
    }
}