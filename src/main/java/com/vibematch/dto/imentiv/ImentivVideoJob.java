package com.vibematch.dto.imentiv;

import java.time.Instant;

/** Resume metadata for one paid video submission; contains no media or transcript.
 * @author Gabriel Chetty
 */
public record ImentivVideoJob(String videoId, String audioId, String textId, String submissionState,
        Instant submittedAt, Instant updatedAt) {}
