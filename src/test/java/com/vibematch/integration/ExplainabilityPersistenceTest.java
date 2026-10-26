package com.vibematch.integration;

import com.vibematch.dto.*;
import com.vibematch.model.*;
import com.vibematch.model.enums.CampaignStatus;
import com.vibematch.repository.VibeMatchScoreRepository;
import com.vibematch.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Exercises Hibernate's actual JSON mapper, including nested records and UTC timestamps. */
@DataJpaTest
@ActiveProfiles("integration")
class ExplainabilityPersistenceTest {
    @Autowired private TestEntityManager entities;
    @Autowired private VibeMatchScoreRepository scores;

    @Test void reloadsCampaignRationaleProfileEvidenceAndFrozenScoreInputs() {
        var now=Instant.parse("2026-10-25T12:30:00Z");
        var strengths=new EmotionalProfileDTO(76.25,65.0,0.0,0.0,0.0,0.0,0.0,25.0);
        var coverage=new EvidenceCoverage(12,now,Map.of("gemini",12,"imentivAudio",9,"imentivText",12),"test");
        var profile=EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                .emotions(strengths.toVector()).updatedAt(now).evidenceCoverage(coverage).build();
        var creator=entities.persist(Creator.builder().name("Creator").emotionalProfile(profile).build());
        Map<String,EmotionRationale> reasons=new LinkedHashMap<>();
        strengths.values().keySet().forEach(key -> reasons.put(key,new EmotionRationale("Interpretation of the campaign context.","",true)));
        var suggestion=new CampaignSuggestion("AI","A cheerful beach campaign",strengths.values(),"Joyful reassurance",reasons,"model","prompt",now);
        var brand=entities.persist(Brand.builder().name("Brand").industry("Lifestyle").build());
        var campaign=entities.persist(Campaign.builder().name("Campaign").objective("Awareness").proposition("Beach")
                .brand(brand).status(CampaignStatus.APPROVED).vibeMatchThreshold(new BigDecimal(".7"))
                .targetEmotionalProfile(EmotionalProfile.builder().emotionalModel(CreatorEmotionalProfileBuilder.EMOTIONAL_MODEL_VERSION)
                        .emotions(strengths.toVector()).build()).campaignSuggestion(suggestion).build());
        var score=new VibeMatchService(scores).calculateAndSave(creator,campaign);
        entities.flush();entities.clear();
        var reopened=entities.find(VibeMatchScore.class,score.getId());
        assertEquals(76.25,reopened.getExplanationSnapshot().creatorStrengths().get("joy"));
        assertEquals(coverage,reopened.getExplanationSnapshot().evidenceCoverage());
        assertEquals(coverage,reopened.getCreator().getEmotionalProfile().getEvidenceCoverage());
        assertEquals(suggestion,reopened.getCampaign().getCampaignSuggestion());
        assertEquals(now,reopened.getExplanationSnapshot().creatorProfileUpdatedAt());
    }
}
