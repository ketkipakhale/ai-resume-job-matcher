package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A single interview question")
public record InterviewQuestionDto(

        @Schema(description = "The question",
                example = "Explain dependency injection in Spring Boot.")
        String question,

        @Schema(description = "Difficulty level", example = "MEDIUM",
                allowableValues = {"EASY", "MEDIUM", "HARD"})
        String difficulty
) {
}
