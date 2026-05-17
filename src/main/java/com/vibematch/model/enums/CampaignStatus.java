package com.vibematch.model.enums;

import lombok.Getter;

/**
 * Enum representing the lifecycle states of a Campaign in the VibeMatch system.
 * <p>
 * This enum governs the Campaign lifecycle from submission through to archiving.
 * The lifecycle begins at PENDING_APPROVAL, the state immediately after the Brand Manager
 * completes and submits the campaign form. Campaigns transition through these states in a
 * defined order, managed by methods on the Campaign class. State transitions are not set
 * directly on this enum.
 * </p>
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-05
 */
@Getter
public enum CampaignStatus {

    /**
     * The brief has been submitted and is awaiting review by the Partnership Manager.
     * This is the initial state when a campaign enters the backend system.
     */
    PENDING_APPROVAL("Pending Approval"),

    /**
     * The Partnership Manager has verified the brief and triggered the matching engine.
     * The campaign is now ready for creator evaluation.
     */
    APPROVED("Approved"),

    /**
     * The system is actively evaluating and scoring creators against the campaign.
     * Matching algorithms are running to identify suitable creator candidates.
     */
    MATCHING("Matching"),

    /**
     * Scored results have been returned and the Partnership Manager is reviewing the shortlist.
     * The system awaits confirmation of creator recommendations.
     */
    REVIEWING("Reviewing"),

    /**
     * The Partnership Manager has selected and recommended creators to the Brand Manager.
     * The campaign outcomes are finalized and ready for execution.
     */
    FINALISED("Finalised"),

    /**
     * The campaign is closed and retained for historical reporting only.
     * No further changes or actions can be performed on archived campaigns.
     */
    ARCHIVED("Archived");

    private final String displayName;

    CampaignStatus(String displayName) {
        this.displayName = displayName;
    }
}
