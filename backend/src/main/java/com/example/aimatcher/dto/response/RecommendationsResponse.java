package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "AI generated recommendations for improving a resume for one job")
public record RecommendationsResponse(

        @Schema(description = "Resume the advice relates to", example = "1")
        Long resumeId,

        @Schema(description = "Job description the advice relates to", example = "1")
        Long jobDescriptionId,

        @Schema(description = "Between 3 and 5 typed recommendations")
        List<RecommendationDto> recommendations
) {
}
