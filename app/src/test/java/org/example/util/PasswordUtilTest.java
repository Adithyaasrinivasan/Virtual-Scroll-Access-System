
package org.example.util;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PasswordUtilsTest {

    /**
     * tests that a password is hashed.
     */
    @Test
    void testHashPassword() {
        String hash = PasswordUtils.hashPassword("Test123$");

        assertNotNull(hash);
        assertNotEquals("Test123$", hash);
    }

    /**
     * tests that the correct password is accepted.
     */
    @Test
    void testVerifyCorrectPassword() {
        String hash = PasswordUtils.hashPassword("Test123$");

        assertTrue(PasswordUtils.verifyPassword("Test123$", hash));
    }

    /**
     * tests that an incorrect password is rejected.
     */
    @Test
    void testVerifyIncorrectPassword() {
        String hash = PasswordUtils.hashPassword("Test123$");

        assertFalse(PasswordUtils.verifyPassword("wrong", hash));
    }

    /**
     * tests that invalid stored hashes are rejected.
     */
    @Test
    void testInvalidHash() {
        assertFalse(PasswordUtils.verifyPassword("Test123$", "invalid"));
    }

    /**
     * tests that a valid password is accepted.
     */
    @Test
    void testValidPassword() {
        assertDoesNotThrow(() ->
                PasswordUtils.validatePassword("Password123!"));
    }

    /**
     * tests that passwords shorter than 8 characters are rejected.
     */
    @Test
    void testPasswordTooShort() {
        assertThrows(IllegalArgumentException.class, () ->
                PasswordUtils.validatePassword("Pass1!"));
    }

    /**
     * tests that passwords without uppercase letters are rejected.
     */
    @Test
    void testPasswordMissingUppercase() {
        assertThrows(IllegalArgumentException.class, () ->
                PasswordUtils.validatePassword("password123!"));
    }

    /**
     * tests that passwords without numbers are rejected.
     */
    @Test
    void testPasswordMissingNumber() {
        assertThrows(IllegalArgumentException.class, () ->
                PasswordUtils.validatePassword("Password!!!"));
    }

    /**
     * tests that passwords without special characters are rejected.
     */
    @Test
    void testPasswordMissingSpecialCharacter() {
        assertThrows(IllegalArgumentException.class, () ->
                PasswordUtils.validatePassword("Password123"));
    }

    /**
     * tests that null passwords are rejected.
     */
    @Test
    void testNullPassword() {
        assertThrows(IllegalArgumentException.class, () ->
                PasswordUtils.validatePassword(null));
    }

    /**
     * tests that an exactly 8-character valid password is accepted.
     */
    @Test
    void testMinimumLengthPassword() {
        assertDoesNotThrow(() ->
                PasswordUtils.validatePassword("Abcde1!x"));
    }

    /**
     * tests that different supported special characters are accepted.
     */
    @Test
    void testDifferentSpecialCharacters() {
        String[] passwords = {
            "Password123!",
            "Password123@",
            "Password123#",
            "Password123$",
            "Password123?"
        };

        for (String password : passwords) {
            assertDoesNotThrow(() ->
                    PasswordUtils.validatePassword(password));
        }
    }
}
