package com.example.aimatcher.exception;

/**
 * Raised when the AI provider is unreachable, rejects the request, or returns a
 * response that cannot be bound to the expected structure.
 *
 * The message given to this exception is safe to show a user: it never carries the
 * provider's raw error payload, which can contain request headers or key fragments.
 */
public class AiServiceException extends RuntimeException {

    public AiServiceException(String message) {
        super(message);
    }

    public AiServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
