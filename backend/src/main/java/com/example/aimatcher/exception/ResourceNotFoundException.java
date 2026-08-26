package com.example.aimatcher.exception;

/**
 * Raised when a requested resume, job description, or match result does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public static ResourceNotFoundException of(String resourceName, Long id) {
        return new ResourceNotFoundException(resourceName + " with id " + id + " was not found");
    }
}
