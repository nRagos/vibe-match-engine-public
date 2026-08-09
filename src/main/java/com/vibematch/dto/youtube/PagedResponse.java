package com.vibematch.dto.youtube;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Transport-neutral page shape returned by YouTube candidate endpoints.
 *
 * @param content items in the current page
 * @param page zero-based page index
 * @param size configured page size
 * @param totalElements total matching item count
 * @param totalPages total available page count
 * @param <T> response item type
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
public record PagedResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    /**
     * Converts Spring Data page metadata into the public response contract.
     *
     * @param page source page
     * @param <T> response item type
     * @return copied page content and pagination metadata
     */
    public static <T> PagedResponse<T> from(Page<T> page) {
        return new PagedResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
