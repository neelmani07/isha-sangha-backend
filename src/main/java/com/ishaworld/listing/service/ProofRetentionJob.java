package com.ishaworld.listing.service;

import com.ishaworld.storage.ProofStorage;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes proof documents (certificates, letters, ID cards) once they are no longer needed, as the Privacy Policy
 * promises: app.proofs.keep-days (default 90) after a volunteer approved or rejected the listing. The listing
 * itself, and its verified badge, stay. A member who edits the listing later uploads a fresh proof.
 *
 * Runs two minutes after start-up and then once a day.
 */
@Component
public class ProofRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(ProofRetentionJob.class);

    private final JdbcTemplate jdbc;
    private final ProofStorage proofStorage;
    private final int keepDays;

    public ProofRetentionJob(JdbcTemplate jdbc, ProofStorage proofStorage, @Value("${app.proofs.keep-days:90}") int keepDays) {
        this.jdbc = jdbc;
        this.proofStorage = proofStorage;
        this.keepDays = keepDays;
    }

    @Scheduled(initialDelay = 2, fixedDelay = 24 * 60, timeUnit = TimeUnit.MINUTES)
    public void daily() {
        run();
    }

    /** Returns how many proofs were deleted. */
    public int run() {
        Timestamp cutoff = Timestamp.from(Instant.now().minus(Duration.ofDays(keepDays)));
        int deleted = 0;
        for (String table : List.of("teacher", "center")) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT id, proof_url FROM " + table + " WHERE proof_url IS NOT NULL"
                            + " AND listing_status IN ('APPROVED', 'REJECTED') AND reviewed_at < ?", cutoff);
            for (Map<String, Object> row : rows) {
                String key = (String) row.get("proof_url");
                if (proofStorage.delete(key)) {
                    jdbc.update("UPDATE " + table + " SET proof_url = NULL WHERE id = ? AND proof_url = ?", row.get("id"), key);
                    deleted++;
                } else {
                    log.warn("Could not delete proof {} for {} {}; will retry tomorrow", key, table, row.get("id"));
                }
            }
        }
        if (deleted > 0) {
            log.info("Deleted {} proof documents reviewed more than {} days ago", deleted, keepDays);
        }
        return deleted;
    }
}
