package com.ecommerce.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PasswordUtilTest {

    /** MD5("password") */
    private static final String LEGACY_MD5 = "5f4dcc3b5aa765d61d8327deb882cf99";

    @Test
    void hashesAndVerifiesWithBcrypt() {
        String hash = PasswordUtil.hash("s3cret!");

        assertTrue(hash.startsWith("$2"));
        assertFalse(PasswordUtil.needsUpgrade(hash));
        assertTrue(PasswordUtil.matches("s3cret!", hash));
        assertFalse(PasswordUtil.matches("wrong", hash));
    }

    @Test
    void acceptsAndFlagsLegacyMd5Hashes() {
        assertTrue(PasswordUtil.needsUpgrade(LEGACY_MD5));
        assertTrue(PasswordUtil.matches("password", LEGACY_MD5));
        assertTrue(PasswordUtil.matches("password", LEGACY_MD5.toUpperCase()));
        assertFalse(PasswordUtil.matches("wrong", LEGACY_MD5));
    }

    @Test
    void handlesNullAndBlankInputs() {
        assertFalse(PasswordUtil.matches(null, LEGACY_MD5));
        assertFalse(PasswordUtil.matches("password", null));
        assertFalse(PasswordUtil.matches("password", "  "));
        assertFalse(PasswordUtil.needsUpgrade(null));
        assertFalse(PasswordUtil.needsUpgrade("not-a-hash"));
    }
}
