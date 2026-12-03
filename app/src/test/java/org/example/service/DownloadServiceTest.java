
package org.example.service;

import org.example.database.DatabaseManager;
import org.example.model.Role;
import org.example.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;

class DownloadServiceTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private User kai;
    private Path sourceFile;

    @BeforeEach
    void setUp() throws Exception {
        db = new DatabaseManager(tempDir.resolve("test.db"));
        db.initialize();
        db.dummyAdmin();

        User admin = AccountService.authenticate(
                "admin", "Test123$", db
        ).orElseThrow();

        AccountService.createUser(
                admin, "kai", "Password123!", "Kai Lee",
                "kai@x.com", "0411", Role.USER, db
        );

        kai = AccountService.authenticate(
                "kai", "Password123!", db
        ).orElseThrow();

        sourceFile = tempDir.resolve("scroll.txt");
        Files.writeString(sourceFile, "ancient map");
    }

    private int downloadCount(long scrollId, long userId)
            throws Exception {

        String sql = "SELECT COUNT(*) FROM downloads "
                + "WHERE scroll_id = ? AND user_id = ?";

        try (Connection connection = db.getConnection();
             PreparedStatement statement =
                     connection.prepareStatement(sql)) {

            statement.setLong(1, scrollId);
            statement.setLong(2, userId);

            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                return result.getInt(1);
            }
        }
    }

    /**
     * Downloads a scroll to an explicit file path and
     * records the successful download in the database.
     */
    @Test
    void downloadCopiesFileAndRecordsEvent() throws Exception {
        var scroll = ScrollService.addScroll(
                kai, "S1", "Ancient Map", sourceFile, db);

        Path destination = tempDir.resolve("downloads")
                .resolve("map.txt");

        Path downloaded = DownloadService.downloadScroll(
                kai, "S1", destination, db);

        assertEquals(
                destination.toAbsolutePath().normalize(),
                downloaded
        );
        assertEquals("ancient map", Files.readString(downloaded));
        assertEquals(1, downloadCount(scroll.id(), kai.id()));
    }

    /**
     * Downloads to an existing directory using the
     * original uploaded filename.
     */
    @Test
    void downloadToExistingDirectory() throws Exception {
        var scroll = ScrollService.addScroll(
                kai, "S1", "Ancient Map", sourceFile, db);

        Path directory = tempDir.resolve("downloads");
        Files.createDirectories(directory);

        Path downloaded = DownloadService.downloadScroll(
                kai, "S1", directory, db);

        assertEquals(directory.resolve("scroll.txt"), downloaded);
        assertTrue(Files.isRegularFile(downloaded));
        assertEquals("ancient map", Files.readString(downloaded));
        assertEquals(1, downloadCount(scroll.id(), kai.id()));
    }

    /**
     * Downloads to a directory that does not yet exist
     * when directory intent is explicitly specified.
     */
    @Test
    void downloadToNewDirectory() throws Exception {
        var scroll = ScrollService.addScroll(
                kai, "S1", "Ancient Map", sourceFile, db);

        Path directory = tempDir.resolve("new-downloads");

        assertFalse(Files.exists(directory));

        Path downloaded = DownloadService.downloadScroll(
                kai, "S1", directory, true, db);

        assertTrue(Files.isDirectory(directory));
        assertEquals(directory.resolve("scroll.txt"), downloaded);
        assertEquals("ancient map", Files.readString(downloaded));
        assertEquals(1, downloadCount(scroll.id(), kai.id()));
    }

    /**
     * Allows a custom filename when the destination
     * explicitly points to a file.
     */
    @Test
    void downloadWithCustomFilename() throws Exception {
        var scroll = ScrollService.addScroll(
                kai, "S1", "Ancient Map", sourceFile, db);

        Path destination = tempDir.resolve("downloads")
                .resolve("renamed-map.txt");

        Path downloaded = DownloadService.downloadScroll(
                kai, "S1", destination, db);

        assertEquals(destination, downloaded);
        assertEquals("renamed-map.txt",
                downloaded.getFileName().toString());
        assertEquals("ancient map", Files.readString(downloaded));
        assertEquals(1, downloadCount(scroll.id(), kai.id()));
    }

    /**
     * Creates missing parent directories when downloading
     * to a specific file path.
     */
    @Test
    void downloadCreatesParentDirectories() throws Exception {
        var scroll = ScrollService.addScroll(
                kai, "S1", "Ancient Map", sourceFile, db);

        Path destination = tempDir.resolve("folder1")
                .resolve("folder2")
                .resolve("map.txt");

        Path downloaded = DownloadService.downloadScroll(
                kai, "S1", destination, db);

        assertTrue(Files.isDirectory(destination.getParent()));
        assertTrue(Files.isRegularFile(downloaded));
        assertEquals("ancient map", Files.readString(downloaded));
        assertEquals(1, downloadCount(scroll.id(), kai.id()));
    }

    /**
     * Guests cannot download scrolls.
     */
    @Test
    void guestCannotDownload() throws Exception {
        var scroll = ScrollService.addScroll(
                kai, "S1", "Ancient Map", sourceFile, db);

        Path destination = tempDir.resolve("guest-map.txt");

        assertThrows(SecurityException.class, () ->
                DownloadService.downloadScroll(
                        User.guest(), "S1", destination, db));

        assertFalse(Files.exists(destination));
        assertEquals(0, downloadCount(scroll.id(), kai.id()));
    }

    /**
     * Nonexistent scroll IDs cannot be downloaded.
     */
    @Test
    void missingScrollCannotBeDownloaded() {
        Path destination = tempDir.resolve("missing.txt");

        assertThrows(IllegalArgumentException.class, () ->
                DownloadService.downloadScroll(
                        kai, "missing", destination, db));

        assertFalse(Files.exists(destination));
    }

    /**
     * An existing destination file must not be overwritten,
     * and the failed download must not be recorded.
     */
    @Test
    void existingDestinationIsNotOverwrittenOrRecorded()
            throws Exception {

        var scroll = ScrollService.addScroll(
                kai, "S1", "Ancient Map", sourceFile, db);

        Path destination = tempDir.resolve("existing.txt");
        Files.writeString(destination, "keep this");

        assertThrows(IllegalArgumentException.class, () ->
                DownloadService.downloadScroll(
                        kai, "S1", destination, db));

        assertEquals("keep this", Files.readString(destination));
        assertEquals(0, downloadCount(scroll.id(), kai.id()));
    }

    /**
     * Downloading twice to the same destination should
     * reject the second attempt without overwriting.
     */
    @Test
    void duplicateDownloadDestinationIsRejected()
            throws Exception {

        var scroll = ScrollService.addScroll(
                kai, "S1", "Ancient Map", sourceFile, db);

        Path destination = tempDir.resolve("map.txt");

        DownloadService.downloadScroll(
                kai, "S1", destination, db);

        assertThrows(IllegalArgumentException.class, () ->
                DownloadService.downloadScroll(
                        kai, "S1", destination, db));

        assertEquals("ancient map", Files.readString(destination));
        assertEquals(1, downloadCount(scroll.id(), kai.id()));
    }

    /**
     * Blank scroll IDs should be rejected before
     * attempting a download.
     */
    @Test
    void blankScrollIdIsRejected() {
        Path destination = tempDir.resolve("map.txt");

        assertThrows(IllegalArgumentException.class, () ->
                DownloadService.downloadScroll(
                        kai, "  ", destination, db));

        assertFalse(Files.exists(destination));
    }

    /**
     * A null destination should be rejected.
     */
    @Test
    void nullDestinationIsRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                DownloadService.downloadScroll(
                        kai, "S1", null, db));
    }
}
