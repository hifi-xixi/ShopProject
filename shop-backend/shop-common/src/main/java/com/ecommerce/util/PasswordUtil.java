package com.ecommerce.util;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Password hashing helpers.
 *
 * <p>New passwords are stored as BCrypt hashes. MD5 hashes created by older
 * versions of the project are still accepted for verification, and
 * {@link #needsUpgrade(String)} tells the caller to transparently re-hash the
 * password on the next successful login.</p>
 */
public final class PasswordUtil {

    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private PasswordUtil() {
    }

    /**
     * Hash a raw password for storage.
     */
    public static String hash(String rawPassword) {
        if (rawPassword == null) {
            throw new IllegalArgumentException("rawPassword must not be null");
        }
        return ENCODER.encode(rawPassword);
    }

    /**
     * Verify a raw password against a stored BCrypt or legacy MD5 hash.
     */
    public static boolean matches(String rawPassword, String storedPassword) {
        if (rawPassword == null || storedPassword == null || storedPassword.isBlank()) {
            return false;
        }
        if (needsUpgrade(storedPassword)) {
            byte[] expected = md5Hex(rawPassword).getBytes(StandardCharsets.UTF_8);
            byte[] actual = storedPassword.toLowerCase().getBytes(StandardCharsets.UTF_8);
            return MessageDigest.isEqual(expected, actual);
        }
        return ENCODER.matches(rawPassword, storedPassword);
    }

    /**
     * Whether the stored value is a legacy 32-character hex MD5 hash.
     */
    public static boolean needsUpgrade(String storedPassword) {
        if (storedPassword == null || storedPassword.length() != 32) {
            return false;
        }
        for (int i = 0; i < storedPassword.length(); i++) {
            char c = Character.toLowerCase(storedPassword.charAt(i));
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) {
                return false;
            }
        }
        return true;
    }

    private static String md5Hex(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            char[] out = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                int value = digest[i] & 0xFF;
                out[i * 2] = HEX[value >>> 4];
                out[i * 2 + 1] = HEX[value & 0x0F];
            }
            return new String(out);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 algorithm not available", e);
        }
    }
}
