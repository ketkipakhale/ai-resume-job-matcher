package com.example.aimatcher.exception;

/**
 * Raised when an uploaded file is missing, is not a PDF, is corrupt, is password
 * protected, or contains no extractable text (e.g. a scanned image).
 */
public class InvalidPdfException extends RuntimeException {

    public InvalidPdfException(String message) {
        super(message);
    }

    public InvalidPdfException(String message, Throwable cause) {
        super(message, cause);
    }
}
