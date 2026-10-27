package com.vibematch.qa;

import com.vibematch.VibeMatchApplication;
import com.vibematch.dto.*;
import com.vibematch.dto.youtube.*;
import com.vibematch.model.enums.YoutubeAnalysisState;
import com.vibematch.repository.*;
import com.vibematch.service.*;
import com.vibematch.service.youtube.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.*;
import java.time.*;
import java.util.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Visual QA of the already-paid public fallback fixture. Discovery returns local
 * data, streams replay saved results, and every provider submission is disabled.
 *
 * @author Gabriel Chetty
 */
public class ImentivFallbackVisualQaApplication {
    public static void main(String[] args) {
        System.setProperty("spring.devtools.restart.enabled","false");
        var context=new SpringApplicationBuilder(VibeMatchApplication.class,SavedFixtureOnly.class).run(
                "--server.address=127.0.0.1","--server.port=8083",
                "--spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/emotion_fallback_live",
                "--spring.datasource.username=postgres","--spring.datasource.password=local-test-only",
                "--spring.jpa.hibernate.ddl-auto=validate","--spring.flyway.enabled=true",
                "--gemini.api-key=","--imentiv.api-key=","--youtube.api-key=","--transcript.base-url=",
                "--imentiv.audience.enabled=false","--logging.level.root=WARN");
        if (context.getBean(CampaignRepository.class).findAll().stream().noneMatch(c->c.getName().equals("Full fallback evidence QA")))
            context.getBean(CampaignService.class).createCampaign(CreateCampaignDTO.builder()
                    .campaignName("Full fallback evidence QA").brand("QA Studio")
                    .description("A manually configured campaign for inspecting saved fallback evidence.")
                    .launchDate(LocalDate.now().plusDays(14).toString()).vibeThreshold(0)
                    .platformRequirements(List.of(new PlatformFollowerRangeDTO("YouTube",0,1000000)))
                    .keywords(List.of()).emotionalProfile(new EmotionalProfileDTO(20.,30.,5.,15.,5.,2.,2.,25.)).build());
        System.out.println("IMENTIV_FALLBACK_VISUAL_QA_READY http://localhost:8083 — saved results only");
    }

    @TestConfiguration(proxyBeanMethods=false)
    public static class SavedFixtureOnly {
        @Bean @Primary GeminiGenerateContentClient qaGemini() { return mock(GeminiGenerateContentClient.class); }
        @Bean @Primary ImentivAudioEmotionService qaAudio() { return mock(ImentivAudioEmotionService.class); }
        @Bean @Primary ImentivTextEmotionService qaText() { return mock(ImentivTextEmotionService.class); }
        @Bean @Primary ImentivVideoEmotionService qaVideo() { return mock(ImentivVideoEmotionService.class); }
        @Bean @Primary YoutubeDataApiClient qaYoutube() { return mock(YoutubeDataApiClient.class); }
        @Bean @Primary YoutubeChannelSyncService qaDiscovery(YoutubeShortCandidateRepository candidates,YoutubeCandidateQueryService query) {
            var service=mock(YoutubeChannelSyncService.class);
            when(service.sync(any())).thenAnswer(call->{
                var candidate=query.get(candidates.findByYoutubeVideoId("jNQXAC9IVRw").orElseThrow().getId());
                var latest=new YoutubeLatestShortCandidateResponse(candidate.id(),candidate.title(),candidate.thumbnailUrl(),
                        candidate.watchUrl(),candidate.confidence(),candidate.analysisState(),candidate.publishedAt());
                return new YoutubeChannelSyncResponse(candidate.creatorId(),candidate.youtubeAccountId(),"local-fixture", "@full-fallback-qa",
                        "Saved public fallback fixture",0,false,1,0,0,1,0,0,Instant.now(),latest,List.of(latest));
            });return service;
        }
        @Bean FilterRegistrationBean<jakarta.servlet.Filter> qaGuard(YoutubeShortCandidateRepository candidates) {
            var registration=new FilterRegistrationBean<jakarta.servlet.Filter>();registration.setOrder(Integer.MIN_VALUE);
            registration.setFilter((request,response,chain)->{
                var http=(jakarta.servlet.http.HttpServletRequest)request;
                String path=http.getRequestURI(),method=http.getMethod();
                boolean stream=path.endsWith("/analyse-stream");
                boolean savedStream=stream && !Boolean.parseBoolean(http.getParameter("refresh"))
                        && candidates.findByYoutubeVideoId("jNQXAC9IVRw").filter(candidate->
                        candidate.getAnalysisState()==YoutubeAnalysisState.ANALYSED
                        && path.equals("/api/v1/youtube/short-candidates/"+candidate.getId()+"/analyse-stream")).isPresent();
                boolean allowed=method.equals("OPTIONS") || method.equals("GET") && !path.contains("/videos/")
                        && !path.contains("/replies") && (!stream || savedStream)
                        || method.equals("POST") && (path.equals("/api/v1/youtube/channels/sync")
                        || path.equals("/api/v1/campaigns") || path.matches("/api/v1/campaigns/[^/]+/(filter-creators|match)"))
                        || method.equals("PATCH") && path.matches("/api/v1/campaigns/[^/]+/emotional-profile");
                if (!allowed) {
                    var reply=(jakarta.servlet.http.HttpServletResponse)response;
                    reply.setStatus(403);reply.setContentType("application/json");
                    reply.getWriter().write("{\"detail\":\"This QA host only replays saved provider results.\"}");return;
                }chain.doFilter(request,response);
            });return registration;
        }
    }
}
