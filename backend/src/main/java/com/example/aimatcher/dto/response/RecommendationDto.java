package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One piece of advice, explicitly typed.
 *
 * The type is what keeps the advice honest. HIGHLIGHT_EXISTING refers to something the
 * resume already evidences; SKILL_TO_LEARN refers to something it does not. Nothing here
 * ever suggests putting an unearned skill on a resume.
 */
@Schema(description = "A single resume recommendation")
public record RecommendationDto(

        @Schema(description = "HIGHLIGHT_EXISTING for skills the resume already shows, "
                + "SKILL_TO_LEARN for skills the candidate would need to acquire",
                example = "HIGHLIGHT_EXISTING",
                allowableValues = {"HIGHLIGHT_EXISTING", "SKILL_TO_LEARN"})
        String type,

        @Schema(description = "The suggested action",
                example = "Highlight your Spring Boot REST API experience in your project summaries.")
        String recommendation,

        @Schema(description = "Why it matters for this job",
                example = "The job description names REST API development as a core responsibility.")
        String rationale
) {
}
