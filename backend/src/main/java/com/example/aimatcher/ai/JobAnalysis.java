package com.example.aimatcher.ai;

import java.util.List;

/**
 * The structure the LLM is asked to return when analysing a job description.
 *
 * Spring AI binds the model's JSON directly onto this record via BeanOutputConverter,
 * so there is no hand-written string parsing anywhere. If the model returns something
 * that cannot be bound, that failure surfaces as an exception rather than as silently
 * empty data.
 */
public record JobAnalysis(
        List<String> requiredSkills,
        List<String> preferredSkills,
        List<String> technologies,
        List<String> tools,
        List<String> testingSkills,
        List<String> keywords
) {
}
