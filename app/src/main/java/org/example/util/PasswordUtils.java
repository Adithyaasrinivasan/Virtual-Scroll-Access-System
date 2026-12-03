package org.example.util;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Scanner;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

public class PasswordUtils {

    private static Terminal consoleTerminal;
    private static LineReader consoleReader;

    /**
     * Hashes a password using PBKDF2.
     *
     * @param password the plaintext password
     * @return the salt and password hash
     */
    public static String hashPassword(String password) {
        try {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);

            PBEKeySpec spec = new PBEKeySpec(
                    password.toCharArray(), salt, 600_000, 256);

            byte[] hash;
            try {
                hash = SecretKeyFactory
                        .getInstance("PBKDF2WithHmacSHA256")
                        .generateSecret(spec)
                        .getEncoded();
            } finally {
                spec.clearPassword();
            }

            return Base64.getEncoder().encodeToString(salt)
                    + ":" + Base64.getEncoder().encodeToString(hash);

        } catch (Exception e) {
            throw new IllegalStateException("Password hashing failed", e);
        }
    }

    /**
     * Checks a password against its stored hash.
     *
     * @param password the plaintext password
     * @param storedHash the stored salt and hash
     * @return true if the password matches
     */
    public static boolean verifyPassword(
            String password, String storedHash) {

        try {
            String[] parts = storedHash.split(":");
            if (parts.length != 2) {
                return false;
            }

            byte[] salt = Base64.getDecoder().decode(parts[0]);
            byte[] expected = Base64.getDecoder().decode(parts[1]);

            if (salt.length != 16 || expected.length != 32) {
                return false;
            }

            PBEKeySpec spec = new PBEKeySpec(
                    password.toCharArray(), salt, 600_000, 256);

            byte[] actual;
            try {
                actual = SecretKeyFactory
                        .getInstance("PBKDF2WithHmacSHA256")
                        .generateSecret(spec)
                        .getEncoded();
            } finally {
                spec.clearPassword();
            }

            return MessageDigest.isEqual(expected, actual);

        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Validates password complexity requirements.
     *
     * @param password plaintext password to validate
     * @throws IllegalArgumentException if the password is invalid
     */
    public static void validatePassword(String password) {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException(
                    "Password must be at least 8 characters long");
        }

        if (!password.matches(".*[A-Z].*")) {
            throw new IllegalArgumentException(
                    "Password must contain at least one uppercase letter");
        }

        if (!password.matches(".*[0-9].*")) {
            throw new IllegalArgumentException(
                    "Password must contain at least one number");
        }

        if (!password.matches(
                ".*[!@#$%^&*()_+\\-=\\[\\]{};:'\",.<>/?\\\\|`~].*")) {
            throw new IllegalArgumentException(
                    "Password must contain at least one special character");
        }
    }

    /**
     * Returns whether another input line is available.
     * In a real terminal, input is read through JLine instead of Scanner.
     *
     * @param scanner scanner used by tests
     * @return true if input is available
     */
    public static boolean hasInput(Scanner scanner) {
        return System.console() != null || scanner.hasNextLine();
    }

    /**
     * Reads a normal input line.
     *
     * @param scanner scanner used by tests when no console is available
     * @param prompt prompt to display
     * @return the line entered, or an empty string at scanner end-of-input
     */
    public static String readLine(Scanner scanner, String prompt) {
        if (System.console() == null) {
            if (!scanner.hasNextLine()) {
                return "";
            }

            System.out.print(prompt);
            return scanner.nextLine();
        }

        return getConsoleReader().readLine(prompt);
    }

    /**
     * Reads a password, hiding its characters in a real terminal.
     *
     * @param scanner scanner used by tests when no console is available
     * @param prompt prompt to display
     * @return the password entered
     */
    public static String readPassword(Scanner scanner, String prompt) {
        if (System.console() == null) {
            if (!scanner.hasNextLine()) {
                return "";
            }

            System.out.print(prompt);
            return scanner.nextLine().trim();
        }

        return getConsoleReader().readLine(prompt, '•');
    }

    /**
     * Creates one shared JLine reader for all terminal input.
     *
     * @return the shared console reader
     */
    private static synchronized LineReader getConsoleReader() {
        if (consoleReader == null) {
            try {
                consoleTerminal = TerminalBuilder.builder()
                        .system(true)
                        .build();

                consoleReader = LineReaderBuilder.builder()
                        .terminal(consoleTerminal)
                        .build();

                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try {
                        consoleTerminal.close();
                    } catch (Exception ignored) {
                        // The terminal is being closed as the program exits.
                    }
                }));

            } catch (Exception e) {
                throw new IllegalStateException(
                        "Unable to initialise console input", e);
            }
        }

        return consoleReader;
    }
}