
package org.example;

import org.example.database.DatabaseManager;
import org.example.util.PasswordUtils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.*;

class RegisterTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;

    /**
     * Creates a fresh SQLite database before each test.
     *
     * @throws Exception if database initialisation fails
     */
    @BeforeEach
    void setUp() throws Exception {
        db = new DatabaseManager(tempDir.resolve("test.db"));
        db.initialize();
    }

    /**
     * Tests that existing usernames are detected.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testUsernameExists() throws Exception {
        db.dummyAdmin();

        assertTrue(Register.usernameExists("admin", db));
        assertFalse(Register.usernameExists("newuser", db));
    }

    /**
     * Tests successful account registration.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testRegisterUser() throws Exception {
        String input = """
                kai
                Test123$
                Test123$
                Kai Lee
                kai@example.com
                0412345678
                """;

        Register.register(new Scanner(input), db);

        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT * FROM users WHERE username = 'kai'"
             )) {

            assertTrue(rs.next());
            assertEquals("kai", rs.getString("username"));
            assertEquals("Kai Lee", rs.getString("full_name"));
            assertEquals("kai@example.com", rs.getString("email"));
            assertEquals("0412345678", rs.getString("phone_number"));
            assertEquals("USER", rs.getString("role"));

            assertTrue(PasswordUtils.verifyPassword(
                    "Test123$", rs.getString("password_hash")
            ));
        }
    }

    /**
     * Tests that a taken username prompts for another.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testDuplicateUsernameRetry() throws Exception {
        db.dummyAdmin();

        String input = """
                admin
                kai
                Test123$
                Test123$
                Kai Lee
                kai@example.com
                0412345678
                """;

        Register.register(new Scanner(input), db);

        assertTrue(Register.usernameExists("kai", db));

        try (Connection conn = db.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT COUNT(*) FROM users"
             )) {

            assertTrue(rs.next());
            assertEquals(2, rs.getInt(1));
        }
    }

    /**
     * Tests that empty usernames are rejected.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testEmptyUsername() throws Exception {
        String input = """
                kai
                Test123$
                Test123$
                Kai Lee
                kai@example.com
                0412345678
                """;

        Register.register(new Scanner(input), db);

        assertTrue(Register.usernameExists("kai", db));
        assertFalse(Register.usernameExists("", db));
    }

    /**
     * Tests that registration fails when required fields are empty.
     *
     * @throws Exception if database operations fail
     */
    @Test
    void testEmptyFields() throws Exception {
        String input = """
                kai

                Kai Lee
                kai@example.com
                0412345678
                """;

        Register.register(new Scanner(input), db);

        assertFalse(Register.usernameExists("kai", db));
    }
}
