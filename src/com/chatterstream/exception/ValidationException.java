package com.chatterstream.exception;

/**
 * Thrown when user supplied data fails server-side validation.
 *
 * <p>The message is safe to show to end users; it is never a stack trace or
 * an internal identifier.</p>
 */
public class ValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates a validation failure with a user-facing message.
     *
     * @param message short, friendly explanation of the problem
     */
    public ValidationException(String message) {
        super(message);
    }
}
