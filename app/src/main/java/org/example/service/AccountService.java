package org.example.service;

import org.example.database.DatabaseManager;
import org.example.model.Role;
import org.example.model.User;
import org.example.util.PasswordUtils;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Login, profile and admin operations (spec 3.1). Validation problems throw
 * IllegalArgumentException, permission problems throw SecurityException,
 * and database problems throw SQLException.
 */
public class AccountService {

    private static final String COLUMNS =
            "id, username, password_hash, full_name, email, phone_number, role";
    /**
     * checks that a phone number contains digits  or a + only.
     *
     * @param phone phone number to validate
     * @throws IllegalArgumentException if the phone number is invalid
     */
    public static void validatePhone(String phone) {
        if (phone == null || !phone.matches("\\+?[0-9]+")) {
            throw new IllegalArgumentException(
                    "Phone number must contain only digits, optionally starting with +");
        }
    }
    /**
     * checks a username and password.
     *
     * @param username the username
     * @param password the plaintext password
     * @param db database manager
     * @return the user if the credentials are correct, otherwise empty
     * @throws SQLException if the query fails
     */
    public static Optional<User> authenticate(
            String username, String password, DatabaseManager db)
            throws SQLException {

        if (username == null || password == null) {
            return Optional.empty();
        }

        String sql = "SELECT " + COLUMNS + " FROM users WHERE username = ?";

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username);

            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                if (!PasswordUtils.verifyPassword(
                        password, rs.getString("password_hash"))) {
                    return Optional.empty();
                }
                return Optional.of(map(rs));
            }
        }
    }

    /**
     * updates the logged-in user's profile. Blank values keep the old value.
     *
     * @param user the logged-in user
     * @param fullName new full name, or blank to keep
     * @param email new email, or blank to keep
     * @param phone new phone number, or blank to keep
     * @param db database manager
     * @return the updated user
     * @throws SQLException if the update fails
     */
    public static User updateProfile(User user, String fullName,
            String email, String phone, DatabaseManager db)
            throws SQLException {

        requireLoggedIn(user);

        String newName = keepOld(fullName, user.fullName());
        String newEmail = keepOld(email, user.email());
        String newPhone = keepOld(phone, user.phone());

        String sql = "UPDATE users SET full_name = ?, email = ?, "
                + "phone_number = ? WHERE id = ?";

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, newName);
            stmt.setString(2, newEmail);
            stmt.setString(3, newPhone);
            stmt.setLong(4, user.id());
            stmt.executeUpdate();
        }

        return new User(user.id(), user.username(), newName,
                newEmail, newPhone, user.role());
    }

    /**
     * changes the logged-in user's password.
     *
     * @param user the logged-in user
     * @param oldPassword the current password
     * @param newPassword the new password
     * @param db database manager
     * @throws SQLException if the update fails
     */
    public static void changePassword(User user, String oldPassword,
            String newPassword, DatabaseManager db) throws SQLException {

        requireLoggedIn(user);

        PasswordUtils.validatePassword(newPassword);
        if (authenticate(user.username(), oldPassword, db).isEmpty()) {
            throw new IllegalArgumentException(
                    "Current password is incorrect");
        }

        String sql = "UPDATE users SET password_hash = ? WHERE id = ?";

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, PasswordUtils.hashPassword(newPassword));
            stmt.setLong(2, user.id());
            stmt.executeUpdate();
        }
    }

    /**
     * admin only: lists every user.
     *
     * @param requester the user making the request
     * @param db database manager
     * @return all users, oldest first
     * @throws SQLException if the query fails
     */
    public static List<User> listUsers(User requester, DatabaseManager db)
            throws SQLException {

        requireAdmin(requester);

        String sql = "SELECT " + COLUMNS + " FROM users ORDER BY id";
        List<User> users = new ArrayList<>();

        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                users.add(map(rs));
            }
        }
        return users;
    }

    /**
     * admin only: creates a new user or admin.
     *
     * @param requester the admin making the request
     * @param username new username (must be unique)
     * @param password new password
     * @param fullName full name
     * @param email email address
     * @param phone phone number
     * @param role USER or ADMIN
     * @param db database manager
     * @throws SQLException if the insert fails
     */
    public static void createUser(User requester, String username,
            String password, String fullName, String email, String phone,
            Role role, DatabaseManager db) throws SQLException {

        requireAdmin(requester);

        if (role != Role.USER && role != Role.ADMIN) {
            throw new IllegalArgumentException("Role must be USER or ADMIN");
        }
        if (isBlank(username) || isBlank(password) || isBlank(fullName)
                || isBlank(email) || isBlank(phone)) {
            throw new IllegalArgumentException("All fields are required");
        }
        PasswordUtils.validatePassword(password);
        validatePhone(phone);
        String sql = """
                INSERT INTO users
                    (username, password_hash, full_name,
                     email, phone_number, role)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, username.trim());
            stmt.setString(2, PasswordUtils.hashPassword(password));
            stmt.setString(3, fullName.trim());
            stmt.setString(4, email.trim());
            stmt.setString(5, phone.trim());
            stmt.setString(6, role.name());
            stmt.executeUpdate();

        } catch (SQLException e) {
            if (isUniqueViolation(e)) {
                throw new IllegalArgumentException("Username already taken");
            }
            throw e;
        }
    }

    /**
     * admin only: deletes a user by username.
     *
     * @param requester the admin making the request
     * @param username username of the user to delete
     * @param db database manager
     * @throws SQLException if the delete fails
     */
    public static void deleteUser(User requester, String username,
            DatabaseManager db) throws SQLException {

        requireAdmin(requester);

        if (requester.username().equals(username)) {
            throw new IllegalArgumentException(
                    "You cannot delete your own account");
        }

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(
                     "DELETE FROM users WHERE username = ?")) {

            stmt.setString(1, username);

            if (stmt.executeUpdate() == 0) {
                throw new IllegalArgumentException("No such user");
            }

        } catch (SQLException e) {
            if (e.getMessage() != null
                    && e.getMessage().contains("FOREIGN KEY")) {
                throw new IllegalArgumentException("That user has uploaded "
                        + "scrolls or download history and cannot be deleted");
            }
            throw e;
        }
    }

    private static User map(ResultSet rs) throws SQLException {
        return new User(rs.getLong("id"), rs.getString("username"),
                rs.getString("full_name"), rs.getString("email"),
                rs.getString("phone_number"),
                Role.valueOf(rs.getString("role")));
    }

    private static String keepOld(String value, String oldValue) {
        return isBlank(value) ? oldValue : value.trim();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static boolean isUniqueViolation(SQLException e) {
        return e.getMessage() != null
                && e.getMessage().contains("UNIQUE constraint failed");
    }

    private static void requireLoggedIn(User user) {
        if (user == null || user.isGuest()) {
            throw new SecurityException("Login required");
        }
    }

    private static void requireAdmin(User user) {
        if (user == null || !user.isAdmin()) {
            throw new SecurityException("Admin access required");
        }
    }
}
