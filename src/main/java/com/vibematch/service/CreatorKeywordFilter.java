package com.vibematch.service;

import com.vibematch.repository.CreatorRepository;
import com.vibematch.repository.YoutubeShortCandidateRepository;
import com.vibematch.service.support.KeywordMatcher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Applies keyword eligibility to creators already passing platform and follower checks.
 * <p>
 * Only lightweight category, tag, title, and description projections are read,
 * in bounded batches. Matching runs once per field in Java so PostgreSQL and the
 * test database use identical Unicode, literal-punctuation, and phrase rules.
 * No analysis result, audience comment, or provider request is required.
 * </p>
 *
 * @author Gabriel Chetty
 */
@Service
@RequiredArgsConstructor
public class CreatorKeywordFilter {
    private static final int BATCH_SIZE = 500;
    private final CreatorRepository creatorRepository;
    private final YoutubeShortCandidateRepository candidateRepository;

    @Transactional(readOnly = true)
    public List<UUID> filter(List<UUID> eligible, Collection<String> keywords) {
        KeywordMatcher matcher = new KeywordMatcher(keywords);
        if (matcher.isEmpty() || eligible.isEmpty()) return eligible;
        Set<UUID> matched = new HashSet<>();
        for (int offset = 0; offset < eligible.size(); offset += BATCH_SIZE) {
            List<UUID> batch = eligible.subList(offset, Math.min(eligible.size(), offset + BATCH_SIZE));
            creatorRepository.findKeywordCategories(batch).forEach(row -> {
                if (matcher.matches(row.text())) matched.add(row.creatorId());
            });
            List<UUID> remaining = batch.stream().filter(id -> !matched.contains(id)).toList();
            if (remaining.isEmpty()) continue;
            candidateRepository.findKeywordTags(remaining).forEach(row -> {
                if (matcher.matches(row.text())) matched.add(row.creatorId());
            });
            remaining = remaining.stream().filter(id -> !matched.contains(id)).toList();
            if (remaining.isEmpty()) continue;
            candidateRepository.findKeywordVideos(remaining).forEach(row -> {
                if (matcher.matches(row.title()) || matcher.matches(row.description())) matched.add(row.creatorId());
            });
        }
        // Preserve the incoming order and return each creator once, even with many matching videos.
        return eligible.stream().filter(matched::contains).distinct().toList();
    }
}
