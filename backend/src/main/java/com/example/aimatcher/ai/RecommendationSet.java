package com.example.aimatcher.ai;

import java.util.List;

/**
 * What the LLM returns when asked for resume recommendations.
 *
 * Each item is typed so the advice can be presented honestly. The distinction between
 * "you already have this, present it better" and "you do not have this, here is what to
 * learn" is the whole point: advice that blurs the two is advice to lie on a resume.
 */
public record RecommendationSet(
        List<Item> recommendations
) {

    /**
     * @param type           HIGHLIGHT_EXISTING or SKILL_TO_LEARN, normalised in Java
     * @param recommendation the action the candidate should take
     * @param rationale      why it helps for this particular job
     */
    public record Item(
            String type,
            String recommendation,
            String rationale
    ) {
    }
}
