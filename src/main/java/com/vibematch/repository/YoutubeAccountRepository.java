package com.vibematch.repository;

import com.vibematch.model.YoutubeAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface YoutubeAccountRepository extends JpaRepository<YoutubeAccount, UUID> {

    Optional<YoutubeAccount> findByChannelId(String channelId);

    @Query("""
            SELECT a
            FROM YoutubeAccount a
            JOIN FETCH a.creator
            WHERE LOWER(a.username) = LOWER(:username)
            """)
    Optional<YoutubeAccount> findByUsernameIgnoreCase(@Param("username") String username);

    @Query("""
            SELECT a
            FROM YoutubeAccount a
            JOIN FETCH a.creator
            WHERE a.id = :id
            """)
    Optional<YoutubeAccount> findByIdWithCreator(@Param("id") UUID id);
}
