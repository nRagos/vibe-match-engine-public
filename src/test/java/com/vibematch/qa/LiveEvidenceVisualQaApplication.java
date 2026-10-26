package com.vibematch.qa;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vibematch.VibeMatchApplication;
import com.vibematch.dto.*;
import com.vibematch.service.*;
import com.vibematch.service.youtube.YoutubeDataApiClient;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import static org.mockito.Mockito.mock;

/**
 * Displays already-paid provider results from the fixed disposable QA database.
 * Provider and mutation routes are blocked; startup seeds a campaign from the saved public test brief.
 *
 * @author Gabriel Chetty
 */
public class LiveEvidenceVisualQaApplication {
    public static void main(String[] args) throws Exception {
        System.setProperty("spring.devtools.restart.enabled", "false");
        var context = new SpringApplicationBuilder(VibeMatchApplication.class, ReadOnlyGuardrails.class).run(
                "--server.address=127.0.0.1", "--server.port=8082",
                "--spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/emotion_live",
                "--spring.datasource.username=postgres", "--spring.datasource.password=local-test-only",
                "--spring.jpa.hibernate.ddl-auto=validate", "--spring.flyway.enabled=true",
                "--gemini.api-key=", "--imentiv.api-key=", "--youtube.api-key=", "--transcript.base-url=",
                "--imentiv.audience.enabled=false", "--logging.level.root=WARN");
        var mapper = context.getBean(ObjectMapper.class);
        var suggestion = mapper.readValue(Path.of("target/final-qa/live-campaign-suggestion.json").toFile(), VibeSuggestionDTO.class);
        var original = suggestion.getEmotionalProfile();
        var metadata = new CampaignSuggestion("AI", suggestion.getBrief(), original.values(), suggestion.getSummary(),
                suggestion.getRationales(), suggestion.getModel(), suggestion.getPromptVersion(), suggestion.getGeneratedAt());
        var draft = mapper.convertValue(original, EmotionalProfileDTO.class);
        draft.setJoy(Math.min(100, draft.getJoy() + 0.125));
        var service = context.getBean(CampaignService.class);
        service.createCampaign(CreateCampaignDTO.builder().campaignName("Live evidence QA").brand("QA Studio")
                .description(suggestion.getBrief()).launchDate(LocalDate.now().plusDays(14).toString()).vibeThreshold(0)
                .platformRequirements(List.of(new PlatformFollowerRangeDTO("YouTube", 0, 1000000)))
                .keywords(List.of()).emotionalProfile(draft).campaignSuggestion(metadata).build());
        System.out.println("LIVE_EVIDENCE_VISUAL_QA_READY http://localhost:8082 — provider submissions blocked");
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class ReadOnlyGuardrails {
        @Bean @Primary GeminiGenerateContentClient qaGemini() { return mock(GeminiGenerateContentClient.class); }
        @Bean @Primary ImentivAudioEmotionService qaAudio() { return mock(ImentivAudioEmotionService.class); }
        @Bean @Primary ImentivTextEmotionService qaText() { return mock(ImentivTextEmotionService.class); }
        @Bean @Primary YoutubeDataApiClient qaYoutube() { return mock(YoutubeDataApiClient.class); }

        @Bean FilterRegistrationBean<jakarta.servlet.Filter> qaReadGuard() {
            var registration = new FilterRegistrationBean<jakarta.servlet.Filter>();
            registration.setOrder(Integer.MIN_VALUE);
            registration.setFilter((request, response, chain) -> {
                var http = (jakarta.servlet.http.HttpServletRequest) request;
                String path = http.getRequestURI(), method = http.getMethod();
                boolean allowed = method.equals("OPTIONS") || method.equals("GET")
                        && !path.contains("analyse-stream") && !path.contains("/videos/") && !path.contains("/replies")
                        || method.equals("POST") && path.matches("/api/v1/campaigns/[^/]+/(filter-creators|match)");
                if (!allowed) {
                    var reply = (jakarta.servlet.http.HttpServletResponse) response;
                    reply.setStatus(403); reply.setContentType("application/json");
                    reply.getWriter().write("{\"detail\":\"This QA view only reads saved analysis results.\"}");
                    return;
                }
                chain.doFilter(request, response);
            });
            return registration;
        }
    }
}
