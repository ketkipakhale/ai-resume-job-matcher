package com.example.aimatcher.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDateTime;
import java.util.List;

/**
 * The single error shape returned by every failing endpoint.
 *
 * Deliberately carries no stack trace, no SQL, and no configuration values, so an
 * error response can never leak an API key or internal detail to the browser.
 */
@Schema(description = "Standard error response")
public record ApiError(

        @Schema(description = "HTTP status code", example = "400")
        int status,

        @Schema(description = "Short error label", example = "Bad Request")
        String error,

        @Schema(description = "Human readable explanation",
                example = "The uploaded file is not a readable PDF.")
        String message,

        @Schema(description = "Field-level validation errors, when applicable")
        List<String> details,

        @Schema(description = "Request path that produced the error", example = "/api/resume/upload")
        String path,

        @Schema(description = "When the error occurred")
        LocalDateTime timestamp
) {
    public static ApiError of(int status, String error, String message, String path) {
        return new ApiError(status, error, message, List.of(), path, LocalDateTime.now());
    }

    public static ApiError of(int status, String error, String message, List<String> details, String path) {
        return new ApiError(status, error, message, details, path, LocalDateTime.now());
    }
}
