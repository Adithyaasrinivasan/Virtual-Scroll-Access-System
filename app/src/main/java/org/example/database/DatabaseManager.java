
package org.example.database;

import org.example.util.PasswordUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

public class DatabaseManager {
    private final String url;
    private final Path scrollStorageDir;
    /**
     * creates a db manager for the given file.
     *
     * @param path location of the sqlite db
     */
    public DatabaseManager(Path path) {
        this.url = "jdbc:sqlite:" + path.toAbsolutePath();
        this.scrollStorageDir =
                path.toAbsolutePath().getParent().resolve("scrolls");
    }

    /**
     * folder where uploaded scroll files are stored. It sits next to the
     * database file, so tests using a temporary database use a temporary
     * folder too.
     *
     * @return the scroll storage folder
     */
    public Path scrollStorageDir() {
        return scrollStorageDir;
    }

    /**
     * opens a connection to the db.
     *
     * @return an active db connection
     * @throws SQLException if the connection fails
     */
    public Connection getConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(url);

        try (Statement stmt = connection.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON");
        } catch (SQLException e) {
            connection.close();
            throw e;
        }

        return connection;
    }

    /**
     * creates the db and initialises the users table.
     *
     * @throws Exception if db initialisation fails
     */
    public void initialize() throws Exception {
        Path databasePath = Path.of(
                url.substring("jdbc:sqlite:".length())
        );

        Files.createDirectories(databasePath.getParent());

        String sql = """
                CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT NOT NULL UNIQUE,
                    password_hash TEXT NOT NULL,
                    full_name TEXT NOT NULL,
                    email TEXT NOT NULL,
                    phone_number TEXT NOT NULL,
                    role TEXT NOT NULL DEFAULT 'USER'
                        CHECK (role IN ('USER', 'ADMIN')),
                    created_at TEXT NOT NULL
                        DEFAULT CURRENT_TIMESTAMP
                )
                """;

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {

            stmt.execute(sql);
            applySchema(conn);
        }
    }

    /**
     * runs the bundled schema.sql so the scrolls and downloads tables exist.
     * Every statement uses IF NOT EXISTS, so running it again is harmless.
     * The simple semicolon splitter matches the note in the README.
     */
    private void applySchema(Connection conn) throws Exception {
        String schema;
        try (InputStream in =
                     DatabaseManager.class.getResourceAsStream("/db/schema.sql")) {
            if (in == null) {
                throw new IllegalStateException("db/schema.sql not found");
            }
            schema = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }

        boolean autoCommit = conn.getAutoCommit();
        conn.setAutoCommit(false);
        try (Statement stmt = conn.createStatement()) {
            for (String statement : schema.split(";")) {
                if (!statement.isBlank()) {
                    stmt.execute(statement);
                }
            }
            conn.commit();
        } catch (SQLException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(autoCommit);
        }
    }

    /**
     * creates a dev admin if one does not exist.
     *
     * @throws SQLException if the db operation fails
     */
    public void dummyAdmin() throws SQLException {
        String sql = """
                INSERT OR IGNORE INTO users
                    (username, password_hash, full_name,
                     email, phone_number, role)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setString(1, "admin");
            stmt.setString(2, PasswordUtils.hashPassword("Test123$"));
            stmt.setString(3, "Test Administrator");
            stmt.setString(4, "admin@example.com");
            stmt.setString(5, "0000000000");
            stmt.setString(6, "ADMIN");

            stmt.executeUpdate();
        }
    }
}
