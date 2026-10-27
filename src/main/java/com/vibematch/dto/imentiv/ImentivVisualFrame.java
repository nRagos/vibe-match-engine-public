package com.vibematch.dto.imentiv;

import java.util.List;
import java.util.Map;

/** One verified video-relative timestamp with measured per-face emotion maps.
 * Face identities, images and bounding boxes do not cross this boundary.
 * @author Gabriel Chetty
 */
public record ImentivVisualFrame(double timestampSeconds, List<Map<String, Double>> faces) {}
