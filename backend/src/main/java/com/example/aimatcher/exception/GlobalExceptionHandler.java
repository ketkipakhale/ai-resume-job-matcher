package com.example.aimatcher.exception;

import com.example.aimatcher.dto.response.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.util.List;

/**
 * Turns every exception into the same clean JSON shape.
 *
 * Two rules are enforced here:
 *  1. The client receives a helpful, human-readable message.
 *  2. The client never receives a stack trace, a SQL statement, a file path, or any
 *     configuration value, so an API key can never surface in an error response.
 * Unexpected exceptions are logged in full on the server and reported generically.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidPdfException.class)
    public ResponseEntity<ApiError> handleInvalidPdf(InvalidPdfException e, HttpServletRequest request) {
        log.warn("Invalid PDF upload at {}: {}", request.getRequestURI(), e.getMessage());
        return build(HttpStatus.BAD_REQUEST, e.getMessage(), request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ResourceNotFoundException e, HttpServletRequest request) {
        log.warn("Resource not found at {}: {}", request.getRequestURI(), e.getMessage());
        return build(HttpStatus.NOT_FOUND, e.getMessage(), request);
    }

    /**
     * The AI provider was unreachable, rejected the call, or returned something that could
     * not be bound to the expected structure. Reported as 502 because the failure is
     * upstream rather than a fault in the request.
     */
    @ExceptionHandler(AiServiceException.class)
    public ResponseEntity<ApiError> handleAiFailure(AiServiceException e, HttpServletRequest request) {
        log.error("AI service failure at {}: {}", request.getRequestURI(), e.getMessage());
        return build(HttpStatus.BAD_GATEWAY, e.getMessage(), request);
    }

    /** Bean Validation failures on @Valid request bodies. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException e,
                                                     HttpServletRequest request) {
        List<String> details = e.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .toList();
        log.warn("Validation failed at {}: {}", request.getRequestURI(), details);

        ApiError body = ApiError.of(HttpStatus.BAD_REQUEST.value(),
                HttpStatus.BAD_REQUEST.getReasonPhrase(),
                "The request contains invalid values.",
                details,
                request.getRequestURI());
        return ResponseEntity.badRequest().body(body);
    }

    /** Body was not valid JSON, or a field had the wrong type. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException e,
                                                         HttpServletRequest request) {
        log.warn("Unreadable request body at {}", request.getRequestURI());
        return build(HttpStatus.BAD_REQUEST,
                "The request body could not be read. Send valid JSON.", request);
    }

    /** The "file" part was not sent at all. */
    @ExceptionHandler({MissingServletRequestPartException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<ApiError> handleMissingPart(Exception e, HttpServletRequest request) {
        log.warn("Missing request part at {}: {}", request.getRequestURI(), e.getMessage());
        return build(HttpStatus.BAD_REQUEST,
                "A required part of the request is missing. Send the PDF as a form field named 'file'.",
                request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleTooLarge(MaxUploadSizeExceededException e,
                                                   HttpServletRequest request) {
        log.warn("Upload too large at {}", request.getRequestURI());
        return build(HttpStatus.PAYLOAD_TOO_LARGE,
                "The uploaded file is too large. The maximum size is 5MB.", request);
    }

    /** Anything unforeseen. Full detail goes to the log, never to the client. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception e, HttpServletRequest request) {
        log.error("Unexpected error at {}", request.getRequestURI(), e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred. Please try again.", request);
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, HttpServletRequest request) {
        ApiError body = ApiError.of(status.value(), status.getReasonPhrase(), message,
                request.getRequestURI());
        return ResponseEntity.status(status).body(body);
    }
}
