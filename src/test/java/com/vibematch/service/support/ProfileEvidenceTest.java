package com.vibematch.service.support;

import com.vibematch.dto.*;
import com.vibematch.dto.youtube.EmotionAnalysisSnapshot;
import com.vibematch.model.*;
import com.vibematch.model.enums.*;
import com.vibematch.service.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProfileEvidenceTest {
    private YoutubeShortCandidate video(String name, String date) {
        var candidate = new YoutubeShortCandidate();
        candidate.setId(UUID.randomUUID()); candidate.setYoutubeVideoId(name);
        candidate.setAnalysisState(YoutubeAnalysisState.ANALYSED);
        candidate.setMappingVersion(EmotionBlend.VERSION);
        candidate.setPublishedAt(Instant.parse(date)); candidate.setAnalysedAt(Instant.parse(date));
        candidate.setSourceSnapshot(new EmotionAnalysisSnapshot(EmotionBlend.VERSION,
                Map.of("gemini", new EmotionAnalysisSnapshot.Source("READY", Map.of("joy",0.0), "model", "VIDEO", List.of()),
                       "imentivAudio", new EmotionAnalysisSnapshot.Source("SKIPPED", Map.of(), null, "VOICE", List.of())),
                Map.of("joy",0.0,"trust",0.0,"fear",0.0,"surprise",0.0,"sadness",0.0,"disgust",0.0,"anger",0.0,"anticipation",0.0), Map.of("joy",Map.of("gemini",1.0))));
        return candidate;
    }
    @Test void countsDistinctCurrentContributorsAndMeasuredZeroButExcludesUnavailableSources() {
        var first=video("first","2026-10-01T00:00:00Z");
        var second=video("second","2026-10-25T12:30:00Z");
        var failed=video("failed","2026-10-26T00:00:00Z"); failed.setAnalysisState(YoutubeAnalysisState.FAILED); failed.setSourceSnapshot(null);
        var pending=video("pending","2026-10-27T00:00:00Z"); pending.setAnalysisState(YoutubeAnalysisState.PENDING);
        var old=video("old","2026-10-28T00:00:00Z"); old.setMappingVersion("OLD");
        var missing=video("missing","2026-10-29T00:00:00Z"); missing.setSourceSnapshot(null);
        var contributors=ProfileEvidence.contributingVideos(List.of(second,first,second,failed,pending,old,missing));
        assertEquals(List.of(first,second), contributors);
        var coverage=ProfileEvidence.coverage(contributors);
        assertEquals(2,coverage.contributingVideoCount());
        assertEquals(second.getAnalysedAt(),coverage.lastAnalysedAt());
        assertEquals(Map.of("gemini",2,"imentivAudio",0,"imentivText",0),coverage.sourceVideoCounts());
    }
    @Test void genericUpdatesClearPreviousVideoProvenance() {
        var creator=Creator.builder().analysedContentCount(1).emotionalProfile(EmotionalProfile.builder()
                .emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(new EmotionVector(.5,.5,0,0,0,0,0,0))
                .evidenceCoverage(ProfileEvidence.coverage(List.of(video("one","2026-10-01T00:00:00Z")))).build()).build();
        var updater=new CreatorEmotionalProfileUpdater(new CreatorEmotionalProfileBuilder());
        updater.updateCreatorEmotionalProfile(creator,List.of(ContentEmotionOutput.defaultImportance("generic",ContentSignalType.VISUAL_ANALYSIS,null,Map.of(ProfileEmotions.JOY,.7))));
        assertNull(creator.getEmotionalProfile().getEvidenceCoverage());
    }
    @Test void retainedCompleteEvidenceUsesItsOriginalScoresAndTimeAfterAPartialRefresh() {
        var clip = video("retained", "2026-10-01T00:00:00Z");
        var original = clip.getSourceSnapshot(); var originalTime = clip.getAnalysedAt();
        clip.setPreviousAnalysis(original); clip.setPreviousAnalysedAt(originalTime);
        clip.setSourceSnapshot(new EmotionAnalysisSnapshot(EmotionBlend.VERSION,Map.of(),Map.of("joy",.9),Map.of()));
        clip.setAnalysedAt(Instant.parse("2026-10-27T00:00:00Z"));
        assertSame(original,ProfileEvidence.snapshotForProfile(clip));
        var contributors = ProfileEvidence.contributingVideos(List.of(clip,clip));
        assertEquals(1,contributors.size());
        assertEquals(originalTime,ProfileEvidence.coverage(contributors).lastAnalysedAt());
        assertEquals(1,ProfileEvidence.coverage(contributors).sourceVideoCounts().get("gemini"));
        clip.setPreviousAnalysedAt(null);
        // Without a retained complete reading, the partial reading counts with its own time.
        assertSame(clip.getSourceSnapshot(),ProfileEvidence.snapshotForProfile(clip));
        assertEquals(clip.getAnalysedAt(),ProfileEvidence.analysisTimeForProfile(clip));
    }
    @Test void aPartialReadingIsUsableButNotComplete() {
        var partial = new EmotionAnalysisSnapshot(EmotionBlend.VERSION,Map.of(),Map.of("joy",.7),Map.of());
        assertTrue(ProfileEvidence.isUsable(partial));
        assertFalse(ProfileEvidence.isComplete(partial));
        assertFalse(ProfileEvidence.isUsable(new EmotionAnalysisSnapshot(EmotionBlend.VERSION,Map.of(),Map.of(),Map.of())));
        assertFalse(ProfileEvidence.isUsable(new EmotionAnalysisSnapshot("OLD",Map.of(),Map.of("joy",.7),Map.of())));
    }
}
