package com.vibematch.qa;

import com.vibematch.VibeMatchApplication;
import com.vibematch.dto.*;
import com.vibematch.model.*;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.repository.*;
import com.vibematch.service.*;
import com.vibematch.service.youtube.YoutubeDataApiClient;
import com.vibematch.service.youtube.YoutubeCommentPreparationStore;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import static org.mockito.Mockito.mock;

/** Isolated, in-memory visual QA host. Never connects to the user's database or inference providers. */
public class NonAiVisualQaApplication {
    public static void main(String[] args) {
        System.setProperty("spring.devtools.restart.enabled", "false");
        var context = new SpringApplicationBuilder(VibeMatchApplication.class, Guardrails.class).run(
                "--spring.profiles.active=integration", "--server.address=127.0.0.1", "--server.port=8081",
                "--spring.datasource.url=jdbc:h2:mem:visualqa;DB_CLOSE_DELAY=-1", "--spring.datasource.username=sa",
                "--spring.datasource.password=", "--spring.datasource.driver-class-name=org.h2.Driver",
                "--spring.jpa.hibernate.ddl-auto=create-drop", "--spring.flyway.enabled=false",
                "--gemini.api-key=", "--imentiv.api-key=", "--youtube.api-key=");
        new org.springframework.jdbc.datasource.init.ResourceDatabasePopulator(
                new org.springframework.core.io.ClassPathResource("audience-test-schema.sql"))
                .execute(context.getBean(javax.sql.DataSource.class));
        var creators = context.getBean(CreatorRepository.class);
        var service = context.getBean(CampaignService.class);
        var campaigns = context.getBean(CampaignRepository.class);
        var targets = new EmotionalProfileDTO(78.125, 65.0, 5.0, 18.0, 4.0, 2.0, 8.0, 55.0);
        for (int i = 0; i < 23; i++) {
            var creator = Creator.builder().name(i == 0 ? "QA Zoë, The \"Weekend Explorer\"" : "QA Creator " + String.format("%02d", i))
                    .contentCategories(new ArrayList<>(List.of(i % 2 == 0 ? "travel" : "lifestyle")))
                    .emotionalProfile(EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                            .updatedAt(Instant.now()).emotions(new EmotionalProfileDTO(78.125-i, 65.0, 5.0, 18.0, 4.0, 2.0, 8.0, 55.0).toVector()).build()).build();
            creator.addSocialMediaAccount(new YoutubeAccount("@qa_creator_"+i, 12000L+i*1000, BigDecimal.ZERO, false));
            if (i % 3 == 0) creator.addSocialMediaAccount(new InstagramAccount("@qa_creator_"+i, 20000L, BigDecimal.ZERO, false));
            creators.saveAndFlush(creator);
        }
        for (int i = 0; i < 18; i++) {
            var created = service.createCampaign(CreateCampaignDTO.builder().campaignName("QA Campaign " + String.format("%02d",i))
                    .brand("QA Studio").description("A manually configured travel campaign for visual QA.")
                    .launchDate(LocalDate.now().plusDays(14).toString()).vibeThreshold(70)
                    .platformRequirements(List.of(new PlatformFollowerRangeDTO("YouTube",0,1000000)))
                    .keywords(List.of("travel")).emotionalProfile(targets).build());
            if (i < CampaignStatus.values().length) {
                var saved = campaigns.findById(UUID.fromString(created.getId())).orElseThrow();
                saved.setStatus(CampaignStatus.values()[i]); campaigns.saveAndFlush(saved);
            }
        }
        System.out.println("NON_AI_VISUAL_QA_READY http://127.0.0.1:8081 — disposable fixture data only");
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Guardrails {
        @Bean @Primary GeminiGenerateContentClient qaGemini() { return mock(GeminiGenerateContentClient.class); }
        @Bean @Primary ImentivAudioEmotionService qaAudio() { return mock(ImentivAudioEmotionService.class); }
        @Bean @Primary ImentivTextEmotionService qaText() { return mock(ImentivTextEmotionService.class); }
        @Bean @Primary YoutubeDataApiClient qaYoutube() { return mock(YoutubeDataApiClient.class); }
        // Gabriel: comment leases use PostgreSQL locks; this H2 host never prepares comments.
        @Bean @Primary YoutubeCommentPreparationStore qaComments() { return mock(YoutubeCommentPreparationStore.class); }

        @Bean FilterRegistrationBean<jakarta.servlet.Filter> qaRequestGuard() {
            var registration = new FilterRegistrationBean<jakarta.servlet.Filter>();
            registration.setOrder(Integer.MIN_VALUE);
            registration.setFilter((request, response, chain) -> {
                var http = (jakarta.servlet.http.HttpServletRequest) request;
                String path = http.getRequestURI(), method = http.getMethod();
                boolean allowed = method.equals("OPTIONS") || method.equals("GET") && !path.contains("/youtube/")
                        || method.equals("POST") && (path.equals("/api/v1/campaigns") || path.matches("/api/v1/campaigns/[^/]+/(filter-creators|match)"))
                        || method.equals("PATCH") && path.matches("/api/v1/campaigns/[^/]+/emotional-profile")
                        || method.equals("DELETE") && path.matches("/api/v1/(campaigns|creators)/[^/]+");
                if (!allowed) {
                    var reply = (jakarta.servlet.http.HttpServletResponse) response;
                    reply.setStatus(403); reply.setContentType("application/json");
                    reply.getWriter().write("{\"detail\":\"AI and external sync actions are disabled in the visual QA host.\"}");
                    return;
                }
                chain.doFilter(request, response);
            });
            return registration;
        }
    }
}
