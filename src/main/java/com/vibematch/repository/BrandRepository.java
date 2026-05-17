package com.vibematch.repository;

import com.vibematch.model.Brand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Data access layer for Brand entities.
 * <p>
 * BrandRepository provides both automatic CRUD operations inherited from JpaRepository
 * (save, findById, findAll, findAllById, delete, deleteById, count, exists, etc.)
 * and custom query methods for Brand-specific searches.
 * </p>
 * <p>
 * This interface uses Spring Data JPA to automatically generate implementation code
 * at runtime, eliminating the need for manual repository implementation.
 * </p>
 */
@Repository
public interface BrandRepository extends JpaRepository<Brand, UUID> {

    /**
     * Finds a Brand by its exact name.
     * <p>
     * This method performs a case-sensitive search for a brand with the given name.
     * It is useful for brand managers searching for their brand's record or validating
     * unique names.
     * </p>
     *
     * @param name the exact name of the brand to search for
     * @return Optional containing the Brand if found, or Optional.empty() if not found
     */
    @Query("SELECT b FROM Brand b WHERE b.name = :name")
    Optional<Brand> findByName(@Param("name") String name);

    /**
     * Finds all Brands that operate in a specific industry sector.
     * <p>
     * This method retrieves all brands in the specified industry, ordered by name
     * in ascending order. It is useful for filtering brands by sector for analytics,
     * dashboard displays, or industry-specific reporting.
     * </p>
     *
     * @param industry the industry sector to filter by
     * @return List of Brand entities in the specified industry, ordered by name.
     *         Returns an empty list if no brands are found in that industry.
     */
    @Query("SELECT b FROM Brand b WHERE b.industry = :industry ORDER BY b.name ASC")
    List<Brand> findByIndustry(@Param("industry") String industry);
}
