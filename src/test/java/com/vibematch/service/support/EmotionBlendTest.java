package com.vibematch.service.support;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.imentiv.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class EmotionBlendTest {
    @Test void exactBlendUsesOnlyAvailableMeasurements() {
        var result = EmotionBlend.blend(Map.of("gemini",Map.of("joy",.8,"trust",.8), "imentivAudio",Map.of("joy",.2), "imentivText",Map.of("joy",.5,"trust",.5)),EmotionBlend.BASE_WEIGHTS);
        assertEquals(.55,result.scores().get("joy"),1e-9); assertEquals(.725,result.scores().get("trust"),1e-9);
        assertFalse(result.weights().get("trust").containsKey("imentivAudio"));
        assertNull(result.scores().get("fear"));
    }
    @Test void zeroMeasurementsCountAndMissingProvidersDoNot() {
        var result = EmotionBlend.blend(Map.of("gemini",Map.of("joy",.8),"imentivAudio",Map.of("joy",0.0)),EmotionBlend.BASE_WEIGHTS);
        assertEquals(.48,result.scores().get("joy"),1e-9);
    }
    @Test void overlapAveragesSpeakersAndCoverageScalesAudioWeight() {
        var gemini = new PlutchikScores(.8,.4,.1,.1,.1,.1,.1,.4);
        var intervals = List.of(new GeminiTimelineInterval(0,2,gemini),new GeminiTimelineInterval(2,4,gemini));
        var timeline = EmotionBlend.timeline(4,intervals,List.of(segment(500,1500,1,.2),segment(1000,2000,2,.6)));
        var bin = timeline.intervals().getFirst();
        assertEquals(.75,bin.audioCoverage(),1e-9); assertEquals(.4,bin.audioScores().get("joy"),1e-9);
        assertEquals(2.0/3,bin.scores().get("joy"),.0005); assertEquals(.4,bin.scores().get("trust"),1e-9);
        assertEquals(.8,timeline.intervals().get(1).scores().get("joy"),1e-9);
    }
    @Test void gapsAndConflictingGeminiIntervalsNeverBecomeWholeVideoAverages() {
        var timeline = EmotionBlend.timeline(4,List.of(),List.of());
        assertEquals("NOT_GENERATED",timeline.status()); assertTrue(timeline.intervals().getFirst().scores().values().stream().allMatch(Objects::isNull));
        assertEquals(90,EmotionBlend.timeline(180,List.of(),List.of()).intervals().size());
    }
    @Test void invalidAudioAndOversizedGeminiIntervalsContributeNoCoverage() {
        var neutral = new ImentivAudioEmotions(null,null,null,null,null,null,1.0,null,null);
        var result = EmotionBlend.timeline(4, List.of(new GeminiTimelineInterval(0,4,new PlutchikScores(1,0,0,0,0,0,0,0))),
                List.of(new ImentivAudioSegment(0.0,4000.0,1,null,neutral)));
        assertEquals("NOT_GENERATED", result.status());
        assertEquals(0,result.intervals().getFirst().audioCoverage());
    }
    @Test void fullLengthTimelineFitsDatabaseByteBudget() throws Exception {
        var values = new PlutchikScores(.1234567,.2345678,.3456789,.456789,.56789,.6789,.789,.891234);
        var samples = java.util.stream.IntStream.range(0,90).mapToObj(i -> new GeminiTimelineInterval(i*2,i*2+2,values)).toList();
        var result = EmotionBlend.timeline(180,samples,List.of(segment(0,180000,1,.3456789)));
        assertEquals(90,result.intervals().size());
        assertTrue(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(result).length < 54000);
    }
    private ImentivAudioSegment segment(double start,double end,int speaker,double joy) {
        return new ImentivAudioSegment(start,end,speaker,null,new ImentivAudioEmotions(joy,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0));
    }
}
