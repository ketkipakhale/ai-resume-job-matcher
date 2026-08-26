package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Returned after a resume PDF is uploaded and parsed.
 * extractedText is exactly what PDFBox read from the file - nothing is inferred or added.
 */
@Schema(description = "Result of a resume upload")
public record ResumeUploadResponse(

        @Schema(description = "Database id of the stored resume", example = "1")
        Long resumeId,

        @Schema(description = "Original file name", example = "resume.pdf")
        String fileName,

        @Schema(description = "Raw text extracted from the PDF by Apache PDFBox")
        String extractedText
) {
}
