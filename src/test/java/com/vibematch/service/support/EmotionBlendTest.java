package com.vibematch.service.support;
import com.vibematch.dto.*;
import com.vibematch.dto.gemini.*;
import com.vibematch.dto.imentiv.*;
import com.vibematch.dto.youtube.VideoTimeline;
import com.vibematch.model.enums.*;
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

    @Test void imentivVisualReusesTheVisualWeightAndKeepsTextOnlyAxesIndependent() {
        var visual = reading(ContentSignalType.VISUAL_ANALYSIS, Map.of(ProfileEmotions.JOY,.8), "video-job");
        var voice = reading(ContentSignalType.AUDIO_ANALYSIS, Map.of(ProfileEmotions.JOY,.2), "audio-job");
        var text = reading(ContentSignalType.CAPTION_TEXT, Map.of(ProfileEmotions.JOY,.5, ProfileEmotions.TRUST,.4,ProfileEmotions.ANTICIPATION,.3), "text-job");
        var result = EmotionBlend.snapshot(null,visual,voice,text,"IMENTIV_TRANSCRIPT");
        assertEquals(EmotionBlend.VERSION,result.mappingVersion());
        assertEquals("UNAVAILABLE",result.sources().get("gemini").status());
        assertEquals("FACIAL_EXPRESSIONS",result.sources().get("imentivVisual").inputKind());
        assertEquals(.55,result.contentScores().get("joy"),1e-9);
        assertEquals(.4,result.contentScores().get("trust"),1e-9);
        assertEquals(.3,result.contentScores().get("anticipation"),1e-9);
        assertEquals(1,result.effectiveWeights().get("trust").get("imentivText"),1e-9);
        assertFalse(result.effectiveWeights().get("joy").containsKey("gemini"));
    }

    @Test void simultaneousVisualProvidersCannotDoubleTheVisualSlot() {
        assertThrows(IllegalArgumentException.class, () -> EmotionBlend.blend(
                Map.of("gemini",Map.of("joy",.8),"imentivVisual",Map.of("joy",.2)),EmotionBlend.BASE_WEIGHTS));
        assertThrows(IllegalArgumentException.class, () -> EmotionBlend.timeline(2,
                List.of(new GeminiTimelineInterval(0,2,new PlutchikScores(1,0,0,0,0,0,0,0))),List.of(),
                List.of(frame(0,Map.of("happy",1.0)))));
    }

    @Test void facesAreAveragedBeforeTimeAndDetectionGapsHaveNoVisualReading() {
        var result = EmotionBlend.timeline(6,List.of(),List.of(segment(0,6000,1,.2)),List.of(
                frame(0,Map.of("happy",1.0),Map.of("happy",0.0)),frame(1,Map.of("happy",.8)),
                frame(4,Map.of("happy",0.0))));
        assertEquals("imentivVisual",result.visualProvider());
        var first=result.intervals().getFirst();
        assertEquals(.65,first.visualScores().get("joy"),1e-9);
        assertEquals(.47,first.scores().get("joy"),1e-9);
        assertEquals(1,first.visualCoverage(),1e-9);
        assertTrue(first.geminiScores().isEmpty());
        assertNull(first.visualScores().get("trust"));assertNull(first.visualScores().get("anticipation"));
        var gap=result.intervals().get(1);
        assertEquals(0,gap.visualCoverage(),1e-9);assertNull(gap.visualScores().get("joy"));assertEquals(.2,gap.scores().get("joy"));
        var last=result.intervals().get(2);
        assertEquals(.5,last.visualCoverage(),1e-9);
        assertEquals(.114,last.scores().get("joy"),.0005);
    }

    @Test void duplicateInvalidAndUnsupportedFacesCreateNoSyntheticMeasurement() {
        var result=EmotionBlend.timeline(4,List.of(),List.of(),List.of(
                frame(0,Map.of("happy",1.0)),frame(0,Map.of("happy",0.0)),
                frame(1,Map.of("neutral",1.0,"contempt",.5)),frame(Double.NaN,Map.of("happy",1.0)),
                frame(-1,Map.of("happy",1.0)),frame(4,Map.of("happy",1.0)),frame(2,Map.of("happy",1.1))));
        assertEquals("NOT_GENERATED",result.status());
        assertTrue(result.intervals().stream().allMatch(bin->bin.visualCoverage()==0 && bin.scores().values().stream().allMatch(Objects::isNull)));
    }

    @Test void aMeasuredZeroFaceCountsAndInvalidFacesDoNotDiluteIt() {
        var result=EmotionBlend.timeline(2,List.of(),List.of(),List.of(
                frame(0,Map.of("happy",0.0),Map.of("happy",Double.NaN)),frame(1,Map.of("happy",0.0))));
        assertEquals("READY",result.status());
        assertEquals(1,result.intervals().getFirst().visualCoverage(),1e-9);
        assertEquals(0,result.intervals().getFirst().visualScores().get("joy"),1e-9);
    }

    @Test void legacyTimelinesDeserializeAndKeepTheirVideoSource() throws Exception {
        var json="""
                {"status":"READY","mappingVersion":"legacy","durationSeconds":2,"intervalSeconds":2,
                 "intervals":[{"startSeconds":0,"endSeconds":2,"geminiScores":{"joy":0.7},"audioScores":{},"audioCoverage":0,"scores":{"joy":0.7}}]}
                """;
        var result=new com.fasterxml.jackson.databind.ObjectMapper().readValue(json,VideoTimeline.class);
        assertEquals("gemini",result.visualProvider());
        assertEquals(1,result.intervals().getFirst().visualCoverage(),1e-9);
        assertEquals(.7,result.intervals().getFirst().geminiScores().get("joy"));
        assertEquals("gemini",result.withAnalysisStatus("ANALYSED",null).visualProvider());
    }

    @Test void fullImentivTimelineFitsTheExistingByteBudget() throws Exception {
        var frames=java.util.stream.IntStream.range(0,180).mapToObj(i->frame(i,Map.of("happy",.1234567,"sad",.2345678,
                "fear",.3456789,"surprise",.456789,"angry",.56789,"disgust",.6789))).toList();
        var result=EmotionBlend.timeline(180,List.of(),List.of(segment(0,180000,1,.3456789)),frames);
        assertEquals(90,result.intervals().size());
        assertTrue(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(result).length < 54000);
    }

    private ProviderEmotionResult reading(ContentSignalType signal,Map<ProfileEmotions,Double> scores,String providerId) {
        return new ProviderEmotionResult(new ContentEmotionOutput("fixture",signal,null,scores,1),providerId,List.of(),List.of());
    }
    @SafeVarargs private final ImentivVisualFrame frame(double timestamp,Map<String,Double>... faces) {
        return new ImentivVisualFrame(timestamp,List.of(faces));
    }
    private ImentivAudioSegment segment(double start,double end,int speaker,double joy) {
        return new ImentivAudioSegment(start,end,speaker,null,new ImentivAudioEmotions(joy,0.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0));
    }
}
