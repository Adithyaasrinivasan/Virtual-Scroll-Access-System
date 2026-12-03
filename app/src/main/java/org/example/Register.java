package org.example;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Scanner;

import org.example.database.DatabaseManager;
import org.example.service.AccountService;
import org.example.util.PasswordUtils;

public class Register {

    /**
     * Checks if the username already exists.
     *
     * @param username the username to check
     * @param db the database manager
     * @return true if the username exists
     * @throws SQLException if the database query fails
     */
    public static boolean usernameExists(
            String username, DatabaseManager db) throws SQLException {

        String sql = "SELECT 1 FROM users WHERE username = ?";

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Registers a new user.
     *
     * @param scanner scanner used by tests when no console is available
     * @param db the database manager
     */
    public static void register(Scanner scanner, DatabaseManager db) {
        System.out.println("\n=== Create Account ===");

        String username;

        while (true) {
            if (!PasswordUtils.hasInput(scanner)) {
                return;
            }

            username = PasswordUtils.readLine(scanner, "Username: ").trim();

            if (username.isEmpty()) {
                System.out.println("Username cannot be empty.");
                continue;
            }

            try {
                if (usernameExists(username, db)) {
                    System.out.println("Username already taken. Try another.");
                    continue;
                }
            } catch (SQLException e) {
                System.out.println(
                        "Unable to check username: " + e.getMessage());
                return;
            }

            System.out.println("Username available!");
            break;
        }

        String password;

        while (true) {
            if (!PasswordUtils.hasInput(scanner)) {
                return;
            }

            password = PasswordUtils.readPassword(scanner, "Password: ");

            try {
                PasswordUtils.validatePassword(password);
            } catch (IllegalArgumentException e) {
                System.out.println("Error: " + e.getMessage());
                continue;
            }

            if (!PasswordUtils.hasInput(scanner)) {
                return;
            }

            String confirmPassword = PasswordUtils.readPassword(
                    scanner, "Confirm password: ");

            if (!password.equals(confirmPassword)) {
                System.out.println(
                        "Error: Passwords do not match. Please try again.");
                continue;
            }

            break;
        }

        if (!PasswordUtils.hasInput(scanner)) {
            return;
        }
        String fullName = PasswordUtils
                .readLine(scanner, "Full name: ").trim();

        if (!PasswordUtils.hasInput(scanner)) {
            return;
        }
        String email = PasswordUtils.readLine(scanner, "Email: ").trim();

        String phone;

        while (true) {
            if (!PasswordUtils.hasInput(scanner)) {
                return;
            }

            phone = PasswordUtils
                    .readLine(scanner, "Phone number: ").trim();

            try {
                AccountService.validatePhone(phone);
                break;
            } catch (IllegalArgumentException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }

        String sql = """
                INSERT INTO users
                    (username, password_hash, full_name,
                    email, phone_number, role)
                VALUES (?, ?, ?, ?, ?, 'USER')
                """;

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);
            stmt.setString(2, PasswordUtils.hashPassword(password));
            stmt.setString(3, fullName);
            stmt.setString(4, email);
            stmt.setString(5, phone);

            stmt.executeUpdate();
            System.out.println("Account created successfully!");

        } catch (SQLException e) {
            if (e.getMessage() != null
                    && e.getMessage().contains("UNIQUE constraint failed")) {
                System.out.println("Username was taken during registration.");
            } else {
                System.out.println(
                        "Registration failed: " + e.getMessage());
            }
        }
    }
}