package com.example.aimatcher.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Identifies the resume and job description to compare. Both must already exist,
 * created by the upload and analyse endpoints.
 */
@Schema(description = "The pair to compare")
public record MatchRequest(

        @Schema(description = "Id returned by POST /api/resume/upload", example = "1")
        @NotNull(message = "resumeId is required")
        @Positive(message = "resumeId must be a positive number")
        Long resumeId,

        @Schema(description = "Id returned by POST /api/job/analyze", example = "1")
        @NotNull(message = "jobDescriptionId is required")
        @Positive(message = "jobDescriptionId must be a positive number")
        Long jobDescriptionId
) {
}
