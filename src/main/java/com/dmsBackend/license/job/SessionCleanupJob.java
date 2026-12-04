package com.dmsBackend.license.job;

import com.dmsBackend.repository.UserSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Date;

@Component
public class SessionCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(SessionCleanupJob.class);
    private final UserSessionRepository userSessionRepository;

    public SessionCleanupJob(UserSessionRepository userSessionRepository) {
        this.userSessionRepository = userSessionRepository;
    }

    // Har 30 minute me chalega
    @Scheduled(fixedRate = 30 * 60 * 1000)
    public void cleanupExpiredSessions() {
        try {
            // 🔥 Agar aapke repo me yeh method nahi hai, toh use add karna padega
            int count = userSessionRepository.deactivateExpiredSessions(new Date());
            if (count > 0) {
                log.info("🧹 Cleaned up {} expired sessions", count);
            }
        } catch (Exception e) {
            log.error("Error cleaning up sessions: {}", e.getMessage());
        }
    }
}