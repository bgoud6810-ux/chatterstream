package com.chatterstream.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * PBKDF2 password hashing with a random per-user salt.
 *
 * <p>Format: Base64(PBKDF2WithHmacSHA256(password, salt, iterations, 256 bits)).
 * Hashes and salts are stored separately in the user repository. Verification
 * uses {@link MessageDigest#isEqual(byte[], byte[])} which is constant-time for
 * equal-length inputs, preventing timing attacks.</p>
 */
public final class PasswordHasher {

    /** Work factor. High enough for a class project, fast enough for tests. */
    public static final int ITERATIONS = 60_000;
    private static final int KEY_LENGTH_BITS = 256;
    private static final int SALT_BYTES = 16;
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * A stored password hash plus its salt, both Base64 encoded.
     *
     * @param hash Base64 hash
     * @param salt Base64 salt
     */
    public record HashedPassword(String hash, String salt) {
    }

    /**
     * Hashes a password with a fresh cryptographically random salt.
     *
     * @param password plain text password (never logged)
     * @return hash and salt
     */
    public HashedPassword hash(String password) {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] derived = derive(password, salt);
        return new HashedPassword(
                Base64.getEncoder().encodeToString(derived),
                Base64.getEncoder().encodeToString(salt));
    }

    /**
     * Verifies a password against a stored hash and salt.
     *
     * @param password plain text candidate
     * @param expectedHash Base64 hash
     * @param salt Base64 salt
     * @return {@code true} when the password matches
     */
    public boolean verify(String password, String expectedHash, String salt) {
        if (password == null || expectedHash == null || salt == null) {
            return false;
        }
        try {
            byte[] actual = derive(password, Base64.getDecoder().decode(salt));
            byte[] expected = Base64.getDecoder().decode(expectedHash);
            return MessageDigest.isEqual(actual, expected);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Derives the raw key bytes.
     *
     * @param password password
     * @param salt salt bytes
     * @return derived key
     */
    private byte[] derive(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return factory.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("PBKDF2WithHmacSHA256 is not available", e);
        } finally {
            spec.clearPassword();
        }
    }
}
