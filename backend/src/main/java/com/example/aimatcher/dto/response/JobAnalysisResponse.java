package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Structured information the LLM extracted from a job description.
 * Every list contains only items that appeared in the source text.
 */
@Schema(description = "Structured analysis of a job description")
public record JobAnalysisResponse(

        @Schema(description = "Database id of the stored job description", example = "1")
        Long jobDescriptionId,

        @Schema(description = "Skills stated as required or essential")
        List<String> requiredSkills,

        @Schema(description = "Skills described as preferred or nice to have")
        List<String> preferredSkills,

        @Schema(description = "Languages, frameworks, databases, and platforms mentioned")
        List<String> technologies,

        @Schema(description = "Build, version control, and workflow tools mentioned")
        List<String> tools,

        @Schema(description = "Testing frameworks and QA practices mentioned")
        List<String> testingSkills,

        @Schema(description = "Important domain and process terms a resume should echo")
        List<String> keywords
) {
}
