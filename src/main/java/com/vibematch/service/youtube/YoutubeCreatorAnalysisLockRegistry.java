package com.vibematch.service.youtube;

import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * Provides bounded, process-local locks for creator-specific analysis work.
 * <p>
 * A striped registry avoids an unbounded lock-per-creator map while ensuring all
 * candidates for the same creator share a fair lock. Hash collisions may
 * serialise unrelated creators, but never compromise correctness.
 * </p>
 *
 * @author Gabriel Chetty
 * @version 2.0
 * @since 2026-08-09
 */
@Service
public class YoutubeCreatorAnalysisLockRegistry {

    /** Fixed stripe count keeps memory usage independent of the creator count. */
    private static final int STRIPE_COUNT = 64;

    private final ReentrantLock[] locks = new ReentrantLock[STRIPE_COUNT];

    /** Initialises the fair lock stripes used by all creator analysis operations. */
    public YoutubeCreatorAnalysisLockRegistry() {
        for (int index = 0; index < STRIPE_COUNT; index++) {
            locks[index] = new ReentrantLock(true);
        }
    }

    /**
     * Executes work while holding the deterministic stripe for a creator.
     *
     * @param creatorId creator whose analysis/profile state must be isolated
     * @param work operation to execute while the lock is held
     * @param <T> operation result type
     * @return the value supplied by {@code work}
     */
    public <T> T withCreatorLock(UUID creatorId, Supplier<T> work) {
        Objects.requireNonNull(creatorId, "creatorId must not be null");
        Objects.requireNonNull(work, "work must not be null");

        ReentrantLock lock = locks[Math.floorMod(creatorId.hashCode(), STRIPE_COUNT)];
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }
}
