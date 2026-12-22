package com.dmsBackend.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 01:30  scan  - only FINDS documents whose retention period is over and puts them in the queue.
 * 02:15  purge - deletes disposal-bin copies whose grace period is over (only documents an admin disposed).
 * Optional properties:  disposal.scan.cron   disposal.purge.cron
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DisposalScheduler {

    private final DisposalService disposalService;

    @Scheduled(cron = "${disposal.scan.cron:0 30 1 * * *}")
    public void dailyScan() {
        try {
            int n = disposalService.scan();
            log.info("Daily disposal scan done. New documents in queue: {}", n);
        } catch (Exception ex) {
            log.error("Daily disposal scan failed: {}", ex.getMessage(), ex);
        }
    }

    @Scheduled(cron = "${disposal.purge.cron:0 15 2 * * *}")
    public void dailyPurge() {
        try {
            disposalService.purgeDue();
        } catch (Exception ex) {
            log.error("Daily disposal bin clean-up failed: {}", ex.getMessage(), ex);
        }
    }
}
