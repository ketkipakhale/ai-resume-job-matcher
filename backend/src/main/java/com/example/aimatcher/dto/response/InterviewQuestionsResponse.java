package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Interview questions grouped by category.
 *
 * The counts requested are 5 technical, 3 scenario, and 2 HR. If the model returns fewer,
 * fewer are returned here. The list is never padded with invented questions to hit a
 * target number.
 */
@Schema(description = "AI generated interview questions for a job description")
public record InterviewQuestionsResponse(

        @Schema(description = "Job description the questions were generated from", example = "1")
        Long jobDescriptionId,

        @Schema(description = "Technical questions, 5 requested")
        List<InterviewQuestionDto> technical,

        @Schema(description = "Scenario questions, 3 requested")
        List<InterviewQuestionDto> scenario,

        @Schema(description = "HR questions, 2 requested")
        List<InterviewQuestionDto> hr
) {
}
