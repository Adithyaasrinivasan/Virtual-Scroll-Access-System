
package org.example.database;

import org.example.util.PasswordUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseManagerTest {

    @TempDir
    Path tempDir;

    /**
     * tests that db initialisation creates the sqlite file.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testDatabaseCreation() throws Exception {
        Path path = tempDir.resolve("test.db");
        DatabaseManager db = new DatabaseManager(path);

        db.initialize();

        assertTrue(Files.exists(path));
    }

    /**
     * tests that initialisation creates the users table.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testUsersTableCreation() throws Exception {
        DatabaseManager db = new DatabaseManager(
                tempDir.resolve("test.db")
        );

        db.initialize();

        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                    "SELECT name FROM sqlite_master " +
                    "WHERE type='table' AND name='users'"
             )) {

            assertTrue(rs.next());
            assertEquals("users", rs.getString("name"));
        }
    }

    /**
     * tests that repeated initialisation preserves existing users.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testRepeatedInitialization() throws Exception {
        DatabaseManager db = new DatabaseManager(
                tempDir.resolve("test.db")
        );

        db.initialize();
        db.dummyAdmin();
        db.initialize();
        db.dummyAdmin();

        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT COUNT(*) FROM users"
             )) {

            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1));
        }
    }

    /**
     * tests that the dummy admin has the correct role
     * and a hashed password.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testAdminCreation() throws Exception {
        DatabaseManager db = new DatabaseManager(
                tempDir.resolve("test.db")
        );

        db.initialize();
        db.dummyAdmin();

        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT * FROM users WHERE username='admin'"
             )) {

            assertTrue(rs.next());
            assertEquals("ADMIN", rs.getString("role"));

            String hash = rs.getString("password_hash");

            assertNotEquals("Test123$", hash);
            assertTrue(PasswordUtils.verifyPassword("Test123$", hash));
        }
    }

    /**
     * tests that initialisation creates the scrolls and downloads tables
     * and that running it twice is harmless.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testScrollTablesCreatedAndInitializeIsRepeatable() throws Exception {
        DatabaseManager db = new DatabaseManager(
                tempDir.resolve("test.db")
        );

        db.initialize();
        db.initialize();

        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT name FROM sqlite_master WHERE type = 'table' "
                             + "AND name IN ('scrolls', 'downloads')")) {
            int tables = 0;
            while (rs.next()) {
                tables++;
            }
            assertEquals(2, tables);
        }
    }

    /**
     * tests that the scroll storage folder sits next to the database.
     */
    @Test
    void testScrollStorageDirIsNextToDatabase() {
        DatabaseManager db = new DatabaseManager(
                tempDir.resolve("test.db")
        );

        assertEquals(tempDir.toAbsolutePath().resolve("scrolls"),
                db.scrollStorageDir());
    }
}
