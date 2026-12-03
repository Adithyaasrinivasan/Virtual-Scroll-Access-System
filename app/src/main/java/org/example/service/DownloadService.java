package org.example.service;

import org.example.database.DatabaseManager;
import org.example.model.Scroll;
import org.example.model.User;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public final class DownloadService {

    private DownloadService() {
    }
    /**
     * Downloads a scroll to a file path or existing directory.
     * Retains compatibility with callers that do not specify
     * whether the destination is a directory.
     */
    public static Path downloadScroll(
            User user,
            String scrollKey,
            Path destination,
            DatabaseManager db) throws SQLException {

        return downloadScroll(
                user, scrollKey, destination, false, db);
    }
    /**
     * Copies an active scroll to the requested destination and records
     * the successful download.
     */
    public static Path downloadScroll(
        User user,
        String scrollKey,
        Path destination,
        boolean isDirectory,
        DatabaseManager db) throws SQLException {

        if (user == null || user.isGuest()) {
            throw new SecurityException("Login required");
        }
        if (scrollKey == null || scrollKey.isBlank()) {
            throw new IllegalArgumentException("Scroll ID is required");
        }
        if (destination == null) {
            throw new IllegalArgumentException("Download destination is required");
        }

        Scroll scroll = ScrollService.findByKey(scrollKey, db)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No scroll with ID " + scrollKey.trim()));

        Path source = Path.of(scroll.filePath())
        .toAbsolutePath()
        .normalize();

        Path target = destination.toAbsolutePath().normalize();

        if (!Files.isRegularFile(source)) {
            throw new IllegalStateException("The stored scroll file is missing");
        }

        // Recover the original filename by removing the UUID prefix.
        String filename = source.getFileName().toString()
                .replaceFirst(
                        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-"
                        + "[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-"
                        + "[0-9a-fA-F]{12}_",
                        ""
                );

        // Resolve directory destinations to a file inside that directory.
        if (isDirectory || Files.isDirectory(target)) {
            target = target.resolve(filename);
        }

        if (source.equals(target)) {
            throw new IllegalArgumentException(
                    "Download destination must differ from the stored file");
        }

        if (Files.exists(target)) {
            throw new IllegalArgumentException(
                    "A file already exists at the download destination: " + target);
        }

        try {
            Files.createDirectories(target.getParent());
            Files.copy(source, target);
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Could not copy the scroll file: " + e.getMessage(), e);
        }



        String sql = "INSERT INTO downloads (scroll_id, user_id) VALUES (?, ?)";
        try (Connection connection = db.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, scroll.id());
            statement.setLong(2, user.id());
            statement.executeUpdate();
        } catch (SQLException e) {
            try {
                Files.deleteIfExists(target);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw e;
        }

        return target;
    }
}