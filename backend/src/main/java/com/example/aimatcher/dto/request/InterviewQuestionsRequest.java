package com.example.aimatcher.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Schema(description = "The job description to generate interview questions for")
public record InterviewQuestionsRequest(

        @Schema(description = "Id returned by POST /api/job/analyze", example = "1")
        @NotNull(message = "jobDescriptionId is required")
        @Positive(message = "jobDescriptionId must be a positive number")
        Long jobDescriptionId
) {
}
