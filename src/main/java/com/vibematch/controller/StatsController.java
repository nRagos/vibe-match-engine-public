package com.vibematch.controller;

import com.vibematch.dto.DashboardStatsDTO;
import com.vibematch.service.StatsService;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller backing the React home page's stat tiles.
 * <p>
 * Exposes the single endpoint consumed by
 * {@code react/com/vibematch/src/controllers/statsController.js}:
 * </p>
 * <ul>
 *   <li>{@code GET /api/v1/stats/dashboard} — headline numbers for the home page</li>
 * </ul>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-07-16
 */
@RestController
@RequestMapping("/api/v1/stats")
@CrossOrigin(origins = {"http://localhost:5173", "http://localhost:3000"})
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    /**
     * Returns the headline numbers shown in the home page's stat tiles.
     *
     * @return active campaign count, tracked creator count, and average match score
     */
    @GetMapping("/dashboard")
    public DashboardStatsDTO getDashboardStats() {
        return statsService.getDashboardStats();
    }
}
