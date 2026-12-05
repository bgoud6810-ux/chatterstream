package com.chatterstream.exception;

/**
 * Thrown when authentication fails or authentication is required.
 *
 * <p>Login failures deliberately use a generic message so that an attacker
 * cannot tell whether a username exists.</p>
 */
public class AuthException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an authentication failure.
     *
     * @param message user-facing message
     */
    public AuthException(String message) {
        super(message);
    }
}
