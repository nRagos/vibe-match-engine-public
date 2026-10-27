package com.vibematch.dto.imentiv;

import com.vibematch.dto.ProviderEmotionResult;
import java.util.List;

/** Separate observations from one Imentiv video and its linked companion jobs.
 * @author Gabriel Chetty
 */
public record ImentivVideoResult(ProviderEmotionResult visual, ProviderEmotionResult audio,
        ProviderEmotionResult text, List<ImentivVisualFrame> frames, ImentivVideoJob job) {}
