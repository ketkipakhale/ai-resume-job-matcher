package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * The full match report.
 *
 * Every score here was calculated in Java from facts the AI extracted. The model was
 * never asked to rate the candidate. This is an AI Job Match Score, not an ATS score,
 * and it makes no claim to predict what any particular employer's software would do.
 */
@Schema(description = "Explainable match report for one resume and one job description")
public record MatchResponse(

        @Schema(description = "Database id of this match result", example = "1")
        Long matchId,

        @Schema(description = "Resume that was compared", example = "1")
        Long resumeId,

        @Schema(description = "Job description that was compared", example = "1")
        Long jobDescriptionId,

        @Schema(description = "AI Job Match Score, 0-100, weighted from the three components below",
                example = "83.0")
        double finalScore,

        @Schema(description = "Meaning-based similarity of the two documents, 0-100", example = "84.0")
        double semanticScore,

        @Schema(description = "Percentage of required skills found in the resume", example = "90.0")
        double skillScore,

        @Schema(description = "Percentage of job keywords found in the resume", example = "70.0")
        double keywordScore,

        @Schema(description = "The arithmetic behind the final score")
        ScoreBreakdown breakdown,

        @Schema(description = "Skills the job asks for that the resume evidences",
                example = "[\"Java\", \"Spring Boot\", \"SQL\"]")
        List<String> matchingSkills,

        @Schema(description = "Required skills the resume does not show",
                example = "[\"Docker\"]")
        List<String> missingRequiredSkills,

        @Schema(description = "Preferred skills the resume does not show",
                example = "[\"AWS\"]")
        List<String> missingPreferredSkills,

        @Schema(description = "Job keywords found in the resume",
                example = "[\"REST API\"]")
        List<String> matchingKeywords,

        @Schema(description = "Important job keywords absent from the resume",
                example = "[\"Microservices\", \"CI/CD\"]")
        List<String> missingKeywords,

        @Schema(description = "When the match was calculated")
        LocalDateTime createdAt
) {
}
