package com.example.aimatcher.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A pasted job description. Bean Validation rejects obviously unusable input before
 * a single token is spent on an AI call.
 */
@Schema(description = "Job description to analyse")
public record JobAnalyzeRequest(

        @Schema(description = "Full text of the job description",
                example = "We are looking for a Java developer with Spring Boot and SQL experience. "
                        + "Docker and AWS are a plus. Selenium and JUnit are desirable.")
        @NotBlank(message = "Job description must not be empty")
        @Size(min = 50, max = 20000,
                message = "Job description must be between 50 and 20000 characters")
        String description
) {
}
