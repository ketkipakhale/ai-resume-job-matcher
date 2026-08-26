package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Shows the working behind the final score.
 *
 * This exists so the number is never something the user has to take on trust. It carries
 * the raw cosine the semantic score came from, the counts each percentage was derived
 * from, the weights applied, and the arithmetic written out in full.
 */
@Schema(description = "How the final score was calculated")
public record ScoreBreakdown(

        @Schema(description = "Raw cosine similarity between the two embeddings, before rescaling",
                example = "0.8734")
        double rawCosineSimilarity,

        @Schema(description = "Cosine value that maps to a semantic score of 0", example = "0.6")
        double cosineFloor,

        @Schema(description = "Required skills found in the resume", example = "3")
        int requiredSkillsMatched,

        @Schema(description = "Required skills the job listed", example = "4")
        int requiredSkillsTotal,

        @Schema(description = "Job keywords found in the resume", example = "2")
        int keywordsMatched,

        @Schema(description = "Job keywords the job listed", example = "3")
        int keywordsTotal,

        @Schema(description = "Weight applied to the semantic score", example = "0.5")
        double semanticWeight,

        @Schema(description = "Weight applied to the required skill score", example = "0.3")
        double skillWeight,

        @Schema(description = "Weight applied to the keyword score", example = "0.2")
        double keywordWeight,

        // The example deliberately does not start with a digit: springdoc parses an
        // example that looks numeric as a number, which truncated the string in the
        // published schema.
        @Schema(description = "The calculation written out",
                example = "score 83.0 = (84.0 x 0.50) + (90.0 x 0.30) + (70.0 x 0.20)")
        String formula
) {
}
