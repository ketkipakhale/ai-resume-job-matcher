package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;

/**
 * The stored scores for a past match, as returned by GET /api/match/{id}.
 *
 * Only the four scores are persisted, so this deliberately does not include the skill
 * and keyword lists. Re-deriving those would mean re-running the AI calls, and inventing
 * them from nothing is not an option.
 */
@Schema(description = "Stored scores for a previously calculated match")
public record MatchSummaryResponse(

        @Schema(description = "Database id of this match result", example = "1")
        Long matchId,

        @Schema(description = "Resume that was compared", example = "1")
        Long resumeId,

        @Schema(description = "Job description that was compared", example = "1")
        Long jobDescriptionId,

        @Schema(description = "AI Job Match Score, 0-100", example = "83.0")
        double finalScore,

        @Schema(description = "Meaning-based similarity, 0-100", example = "84.0")
        double semanticScore,

        @Schema(description = "Required skill match, 0-100", example = "90.0")
        double skillScore,

        @Schema(description = "Keyword match, 0-100", example = "70.0")
        double keywordScore,

        @Schema(description = "When the match was calculated")
        LocalDateTime createdAt
) {
}
