package com.vibematch.repository;

import com.vibematch.model.YoutubeAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistence contracts for YouTube account identity and creator association lookups.
 * <p>
 * Synchronisation resolves the stable channel identifier before falling back to a
 * case-insensitive handle. Queries that feed service-layer mapping fetch the owning
 * creator in the same round trip so lazy state does not cross the transaction boundary.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public interface YoutubeAccountRepository extends JpaRepository<YoutubeAccount, UUID> {

    /**
     * Finds an account by YouTube's stable channel identifier.
     *
     * @param channelId provider-assigned channel identifier
     * @return the matching account, or empty when the channel has not been persisted
     */
    Optional<YoutubeAccount> findByChannelId(String channelId);

    /**
     * Finds an account by handle without case sensitivity and fetches its creator.
     * <p>
     * Handles are mutable and therefore serve as the compatibility fallback for legacy
     * accounts whose stable channel identifier is still {@code null}.
     * </p>
     *
     * @param username YouTube handle to resolve
     * @return the matching account with its creator initialised, or empty when absent
     */
    @Query("""
            SELECT a
            FROM YoutubeAccount a
            JOIN FETCH a.creator
            WHERE LOWER(a.username) = LOWER(:username)
            """)
    Optional<YoutubeAccount> findByUsernameIgnoreCase(@Param("username") String username);

    /**
     * Loads an account and its owning creator for channel synchronisation.
     *
     * @param id internal account identifier
     * @return the matching account with its creator initialised, or empty when absent
     */
    @Query("""
            SELECT a
            FROM YoutubeAccount a
            JOIN FETCH a.creator
            WHERE a.id = :id
            """)
    Optional<YoutubeAccount> findByIdWithCreator(@Param("id") UUID id);
}
