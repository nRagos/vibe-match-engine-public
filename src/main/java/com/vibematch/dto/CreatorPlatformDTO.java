package com.vibematch.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One social-media presence entry within a {@link CreatorProfileDTO}.
 * <p>
 * Shape matches the {@code { name, handle, followers }} object the React
 * {@code CreatorProfileDTO} ({@code react/com/vibematch/src/dto/CreatorProfileDTO.js})
 * expects in its {@code platforms} array.
 * </p>
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreatorPlatformDTO {

    private String name;
    private String handle;

    // real link to the profile. null for seeded accounts - their handles are made up,
    // so we render plain text instead of a link to nowhere
    private String accountUrl;

    private long followers;
}
