package com.vibematch.model.enums;

import lombok.Getter;

/**
 * Represents the lifecycle states of a Campaign in the VibeMatch system.
 *
 * @author Karabo Motsileng
 * @version 1.0
 * @since 2026-05-05
 */
@Getter
public enum CampaignStatus {

    /** The brief has been submitted and is awaiting review by the Partnership Manager. */
    PENDING_APPROVAL("Pending Approval"),

    /** The brief has been approved and the campaign is ready for creator evaluation. */
    APPROVED("Approved"),

    /** The system is actively scoring creators against this campaign. */
    MATCHING("Matching"),

    /** Scored results are available and the Partnership Manager is reviewing the shortlist. */
    REVIEWING("Reviewing"),

    /** Creators have been recommended to the Brand Manager and the campaign is finalised. */
    FINALISED("Finalised"),

    /** The campaign is closed and retained for historical reporting only. */
    ARCHIVED("Archived");

    private final String displayName;

    CampaignStatus(String displayName) {
        this.displayName = displayName;
    }
}
