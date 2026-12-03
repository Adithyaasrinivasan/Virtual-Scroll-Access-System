package org.example.service;

import org.example.database.DatabaseManager;
import org.example.model.Scroll;
import org.example.model.User;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Digital scroll management (spec 3.2): add, edit and remove scrolls.
 * Validation problems throw IllegalArgumentException, permission problems
 * throw SecurityException, file problems throw IllegalStateException and
 * database problems throw SQLException. Removing a scroll is a soft delete
 * (is_deleted = 1) so download history stays available for later statistics.
 */
public class ScrollService {

    private static final String COLUMNS =
            "id, scroll_key, name, file_path, uploader_id, uploaded_at";

    /**
     * adds a new scroll with an uploaded file.
     *
     * @param user the logged-in uploader
     * @param scrollKey unique scroll ID
     * @param name unique scroll name
     * @param sourceFile the file to upload
     * @param db database manager
     * @return the saved scroll
     * @throws SQLException if the database fails
     */
    public static Scroll addScroll(User user, String scrollKey, String name,
            Path sourceFile, DatabaseManager db) throws SQLException {

        requireAccount(user);
        String key = required(scrollKey, "Scroll ID");
        String title = required(name, "Scroll name");
        requireFile(sourceFile);

        Path stored = storeFile(sourceFile, db);
        String sql = "INSERT INTO scrolls "
                + "(scroll_key, name, file_path, uploader_id) "
                + "VALUES (?, ?, ?, ?)";

        try (Connection conn = db.getConnection()) {
            checkUnique(conn, key, title, -1);
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, key);
                stmt.setString(2, title);
                stmt.setString(3, stored.toString());
                stmt.setLong(4, user.id());
                stmt.executeUpdate();
            }
            return findByKey(key, db).orElseThrow();
        } catch (SQLException | RuntimeException e) {
            deleteQuietly(stored);
            throw e;
        }
    }

    /**
     * finds an active (not removed) scroll by its ID.
     *
     * @param scrollKey the scroll ID
     * @param db database manager
     * @return the scroll, or empty if there is none
     * @throws SQLException if the query fails
     */
    public static Optional<Scroll> findByKey(String scrollKey,
            DatabaseManager db) throws SQLException {

        if (scrollKey == null) {
            return Optional.empty();
        }
        String sql = "SELECT " + COLUMNS
                + " FROM scrolls WHERE scroll_key = ? AND is_deleted = 0";

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, scrollKey.trim());
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /**
     * lists the active scrolls uploaded by this user.
     *
     * @param user the logged-in user
     * @param db database manager
     * @return the user's scrolls, oldest first
     * @throws SQLException if the query fails
     */
    public static List<Scroll> listMine(User user, DatabaseManager db)
            throws SQLException {

        requireAccount(user);
        String sql = "SELECT " + COLUMNS + " FROM scrolls "
                + "WHERE uploader_id = ? AND is_deleted = 0 ORDER BY id";
        List<Scroll> scrolls = new ArrayList<>();

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, user.id());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    scrolls.add(map(rs));
                }
            }
        }
        return scrolls;
    }

    /**
     * lsits all active scrolls available for browsing
     *
     * @param db database manager
     * @return all active scrolls, oldest first
     * @throws SQLException if the query fails
     */
    public static List<Scroll> listAll(DatabaseManager db)
            throws SQLException {

        String sql = "SELECT " + COLUMNS + " FROM scrolls "
                + "WHERE is_deleted = 0 ORDER BY id";

        List<Scroll> scrolls = new ArrayList<>();

        try (Connection conn = db.getConnection();
            PreparedStatement stmt = conn.prepareStatement(sql);
            ResultSet rs = stmt.executeQuery()) {

            while (rs.next()) {
                scrolls.add(map(rs));
            }
        }

        return scrolls;
    }

    /**
     * edits a scroll the user uploaded: rename it, replace its file, or both.
     *
     * @param user the logged-in user
     * @param scrollKey ID of the scroll to edit
     * @param newName new name, or blank to keep the current one
     * @param newFile new file, or null to keep the current one
     * @param db database manager
     * @return the updated scroll
     * @throws SQLException if the database fails
     */
    public static Scroll editScroll(User user, String scrollKey,
            String newName, Path newFile, DatabaseManager db)
            throws SQLException {

        requireAccount(user);
        Scroll scroll = ownedScroll(user, scrollKey, "edit", db);

        String title = (newName == null || newName.isBlank())
                ? scroll.name() : newName.trim();
        if (newFile != null) {
            requireFile(newFile);
        }

        Path stored = newFile == null ? null : storeFile(newFile, db);
        String sql = "UPDATE scrolls SET name = ?, file_path = ? "
                + "WHERE id = ? AND is_deleted = 0";

        try (Connection conn = db.getConnection()) {
            checkUnique(conn, scroll.scrollKey(), title, scroll.id());
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                stmt.setString(1, title);
                stmt.setString(2, stored == null
                        ? scroll.filePath() : stored.toString());
                stmt.setLong(3, scroll.id());
                stmt.executeUpdate();
            }
        } catch (SQLException | RuntimeException e) {
            deleteQuietly(stored);
            throw e;
        }

        if (stored != null) {
            deleteQuietly(Path.of(scroll.filePath()));
        }
        return findByKey(scroll.scrollKey(), db).orElseThrow();
    }

    /**
     * removes a scroll the user uploaded. The row is kept but marked deleted,
     * and the stored file is deleted.
     *
     * @param user the logged-in user
     * @param scrollKey ID of the scroll to remove
     * @param db database manager
     * @throws SQLException if the database fails
     */
    public static void removeScroll(User user, String scrollKey,
            DatabaseManager db) throws SQLException {

        requireAccount(user);
        Scroll scroll = ownedScroll(user, scrollKey, "remove", db);

        String sql = "UPDATE scrolls SET is_deleted = 1 WHERE id = ?";
        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, scroll.id());
            stmt.executeUpdate();
        }
        deleteQuietly(Path.of(scroll.filePath()));
    }

    // ---- helpers ----

    private static Scroll ownedScroll(User user, String scrollKey,
            String action, DatabaseManager db) throws SQLException {

        String key = required(scrollKey, "Scroll ID");
        Scroll scroll = findByKey(key, db).orElseThrow(() ->
                new IllegalArgumentException("No scroll with ID " + key));
        if (scroll.uploaderId() != user.id()) {
            throw new SecurityException(
                    "You can only " + action + " scrolls you uploaded");
        }
        return scroll;
    }

    private static void checkUnique(Connection conn, String key, String name,
            long ignoreId) throws SQLException {

        String sql = "SELECT scroll_key, name FROM scrolls "
                + "WHERE is_deleted = 0 AND id <> ? "
                + "AND (scroll_key = ? OR name = ? COLLATE NOCASE)";

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setLong(1, ignoreId);
            stmt.setString(2, key);
            stmt.setString(3, name);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    if (rs.getString("scroll_key").equals(key)) {
                        throw new IllegalArgumentException(
                                "A scroll with that ID already exists");
                    }
                    throw new IllegalArgumentException(
                            "A scroll with that name already exists");
                }
            }
        }
    }

    private static Path storeFile(Path source, DatabaseManager db) {
        String original = source.getFileName().toString()
                .replaceAll("[^A-Za-z0-9._-]", "_");
        Path target = db.scrollStorageDir()
                .resolve(UUID.randomUUID() + "_" + original);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Could not store the file: " + e.getMessage(), e);
        }
        return target;
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // best effort: a leftover file is harmless
        }
    }

    private static void requireFile(Path file) {
        if (file == null || !Files.isRegularFile(file)) {
            throw new IllegalArgumentException(
                    "File not found: " + file);
        }
    }

    private static void requireAccount(User user) {
        if (user == null || user.isGuest()) {
            throw new SecurityException("Login required");
        }
    }

    private static String required(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(label + " is required");
        }
        return value.trim();
    }

    private static Scroll map(ResultSet rs) throws SQLException {
        return new Scroll(rs.getLong("id"), rs.getString("scroll_key"),
                rs.getString("name"), rs.getString("file_path"),
                rs.getLong("uploader_id"), rs.getString("uploaded_at"));
    }
}
