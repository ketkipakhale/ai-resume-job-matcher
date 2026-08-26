package com.example.aimatcher.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The weights behind the final match score, bound from application.properties.
 *
 * These live in configuration rather than as constants in the code so that the scoring
 * formula is visible and auditable without reading Java. Nothing about the score is
 * hidden inside a model prompt.
 */
@ConfigurationProperties(prefix = "app.scoring")
public record ScoringProperties(
        double semanticWeight,
        double skillWeight,
        double keywordWeight,
        double cosineFloor
) {

    private static final double WEIGHT_SUM_TOLERANCE = 0.001;

    /**
     * Fails fast at startup on a misconfigured formula. A silently wrong weighting would
     * produce plausible-looking scores that are quietly meaningless, which is worse than
     * refusing to start.
     */
    public ScoringProperties {
        double total = semanticWeight + skillWeight + keywordWeight;
        if (Math.abs(total - 1.0) > WEIGHT_SUM_TOLERANCE) {
            throw new IllegalStateException(
                    "app.scoring weights must add up to 1.0 but add up to " + total
                            + " (semantic=" + semanticWeight
                            + ", skill=" + skillWeight
                            + ", keyword=" + keywordWeight + ")");
        }
        if (cosineFloor < 0.0 || cosineFloor >= 1.0) {
            throw new IllegalStateException(
                    "app.scoring.cosine-floor must be between 0.0 and 1.0 but was " + cosineFloor);
        }
    }
}
