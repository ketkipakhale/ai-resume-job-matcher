package com.example.aimatcher.ai;

import java.util.List;

/**
 * What the LLM returns when asked to generate interview questions for a job description.
 *
 * The three categories are separate fields rather than one list with a label, because
 * the required counts differ per category and separate fields make the model far more
 * likely to produce the right number of each.
 */
public record InterviewQuestionSet(
        List<Item> technical,
        List<Item> scenario,
        List<Item> hr
) {

    /**
     * @param question   the question to ask
     * @param difficulty EASY, MEDIUM, or HARD, normalised in Java
     */
    public record Item(
            String question,
            String difficulty
    ) {
    }
}
