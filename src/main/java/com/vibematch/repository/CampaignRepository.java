package com.vibematch.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.vibematch.model.Campaign;

/**
 * Data access layer for {@link Campaign} entities.
 * <p>
 * Provides the standard CRUD operations inherited from {@link JpaRepository}
 * (save, findById, findAll, existsById, ...). No custom queries are required
 * by the current campaign-builder API surface.
 * </p>
 */
@Repository
public interface CampaignRepository extends JpaRepository<Campaign, UUID> {
}
