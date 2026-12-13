package com.ishaworld.user.service;

import com.ishaworld.exception.NotFoundException;
import com.ishaworld.storage.ImageStorage;
import com.ishaworld.storage.ProofStorage;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Deletes a member's account and everything they added, as the Privacy Policy promises: their meditator profile,
 * every listing they submitted (centres, teachers, initiatives, stories, resources, shop items), their likes,
 * votes and support, their sign-in codes, and the photos and proof documents they uploaded.
 *
 * Cities a member added stay, because other listings may sit in them; they are only unlinked from the member.
 * Files are removed after the database change commits, so a rollback never leaves rows pointing at missing files.
 */
@Service
public class AccountDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionService.class);

    private final JdbcTemplate jdbc;
    private final ProofStorage proofStorage;
    private final ImageStorage imageStorage;

    public AccountDeletionService(JdbcTemplate jdbc, ProofStorage proofStorage, ImageStorage imageStorage) {
        this.jdbc = jdbc;
        this.proofStorage = proofStorage;
        this.imageStorage = imageStorage;
    }

    @Transactional
    public void deleteAccount(Long userId) {
        List<String> emails = jdbc.queryForList("SELECT email FROM app_user WHERE id = ?", String.class, userId);
        if (emails.isEmpty()) {
            throw new NotFoundException("User not found");
        }
        String email = emails.get(0);

        List<String> proofKeys = new ArrayList<>();
        proofKeys.addAll(keys("SELECT proof_url FROM teacher WHERE submitted_by_user_id = ? AND proof_url IS NOT NULL", userId));
        proofKeys.addAll(keys("SELECT proof_url FROM center WHERE submitted_by_user_id = ? AND proof_url IS NOT NULL", userId));
        List<String> imageKeys = new ArrayList<>();
        for (String table : List.of("initiative", "story", "shop_listing")) {
            imageKeys.addAll(keys("SELECT photo_key FROM " + table + " WHERE submitted_by_user_id = ? AND photo_key IS NOT NULL", userId));
        }

        String teachers = "(SELECT id FROM teacher WHERE submitted_by_user_id = ?)";
        String centres = "(SELECT id FROM center WHERE submitted_by_user_id = ?)";

        jdbc.update("DELETE FROM story_like WHERE app_user_id = ? OR story_id IN (SELECT id FROM story WHERE submitted_by_user_id = ?)", userId, userId);
        jdbc.update("DELETE FROM initiative_supporter WHERE app_user_id = ? OR initiative_id IN (SELECT id FROM initiative WHERE submitted_by_user_id = ?)", userId, userId);
        jdbc.update("DELETE FROM resource_vote WHERE app_user_id = ? OR resource_id IN (SELECT id FROM resource_link WHERE submitted_by_user_id = ?)", userId, userId);
        // Other members' stories may mention one of this member's centres: keep the story, drop the link.
        jdbc.update("UPDATE story SET center_id = NULL WHERE center_id IN " + centres, userId);
        jdbc.update("DELETE FROM story WHERE submitted_by_user_id = ?", userId);
        jdbc.update("DELETE FROM initiative WHERE submitted_by_user_id = ?", userId);
        jdbc.update("DELETE FROM resource_link WHERE submitted_by_user_id = ?", userId);
        jdbc.update("DELETE FROM shop_listing WHERE submitted_by_user_id = ?", userId);
        jdbc.update("DELETE FROM teacher_program WHERE teacher_id IN " + teachers, userId);
        jdbc.update("DELETE FROM social_link WHERE (entity_type = 'TEACHER' AND entity_id IN " + teachers + ") OR (entity_type = 'CENTER' AND entity_id IN " + centres + ")", userId, userId);
        jdbc.update("DELETE FROM media WHERE (entity_type = 'TEACHER' AND entity_id IN " + teachers + ") OR (entity_type = 'CENTER' AND entity_id IN " + centres + ")", userId, userId);
        jdbc.update("DELETE FROM teacher WHERE submitted_by_user_id = ?", userId);
        jdbc.update("DELETE FROM center WHERE submitted_by_user_id = ?", userId);
        jdbc.update("UPDATE city SET submitted_by_user_id = NULL WHERE submitted_by_user_id = ?", userId);
        jdbc.update("DELETE FROM meditator WHERE app_user_id = ?", userId);
        jdbc.update("DELETE FROM email_otp WHERE email = ?", email);
        jdbc.update("DELETE FROM app_user WHERE id = ?", userId);

        Runnable removeFiles = () -> {
            int failed = 0;
            for (String key : proofKeys) failed += proofStorage.delete(key) ? 0 : 1;
            for (String key : imageKeys) failed += imageStorage.delete(key) ? 0 : 1;
            if (failed > 0) {
                log.warn("Account {} deleted, but {} of its files could not be removed from storage", userId, failed);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    removeFiles.run();
                }
            });
        } else {
            removeFiles.run();
        }
        log.info("Account {} deleted at the member's request ({} proofs, {} photos)", userId, proofKeys.size(), imageKeys.size());
    }

    private List<String> keys(String sql, Long userId) {
        return jdbc.queryForList(sql, String.class, userId);
    }
}
