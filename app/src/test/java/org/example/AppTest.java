
package org.example;

import org.example.database.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.*;

class AppTest {

    @TempDir
    Path tempDir;

    /**
     * Runs the main menu using a temporary database and simulated input.
     *
     * @param input simulated terminal input
     * @return captured terminal output
     * @throws Exception if the application fails
     */
    private String runApp(String input) throws Exception {
        DatabaseManager db = new DatabaseManager(
                tempDir.resolve("test.db")
        );
        db.initialize();

        PrintStream originalOut = System.out;
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        try (PrintStream testOut = new PrintStream(
                output, true, StandardCharsets.UTF_8);
             Scanner scanner = new Scanner(input)) {

            System.setOut(testOut);

            App.runMenu(scanner, db);

        } finally {
            System.setOut(originalOut);
        }

        return output.toString(StandardCharsets.UTF_8);
    }

    /**
     * Tests that the exit option closes the application.
     */
    @Test
    void testExit() throws Exception {
        String output = runApp("4\n");

        assertTrue(output.contains("Goodbye!"));
    }

    /**
     * Tests that invalid menu options are rejected.
     */
    @Test
    void testInvalidOption() throws Exception {
        String output = runApp("9\n4\n");

        assertTrue(output.contains("Invalid option."));
    }

    /**
     * Tests that the registration option creates an account.
     */
    @Test
    void testRegistrationOption() throws Exception {
        String output = runApp("""
                1
                kai
                Password123!
                Password123!
                Kai Lee
                kai@example.com
                0412345678
                4
                """);

        assertTrue(
                output.contains("=== Create Account ==="),
                "Registration menu not displayed:\n" + output
        );

        assertTrue(
                output.contains("Account created successfully!"),
                "Registration failed. Actual output:\n" + output
        );
    }

    /**
     * Tests that guests can access the scroll browsing menu.
     */
    @Test
    void testGuestCanBrowseScrolls() throws Exception {
        String output = runApp("""
                3
                4
                0
                L
                4
                """);

        assertTrue(
                output.contains("=== Browse Scrolls ==="),
                "Guest could not access scroll browsing:\n" + output
        );

        assertTrue(
                output.contains("No scrolls available."),
                "Expected empty scroll list:\n" + output
        );
    }

    /**
     * Tests that guests cannot upload scrolls.
     */
    @Test
    void testGuestCannotUploadScrolls() throws Exception {
        String output = runApp("""
                3
                3
                L
                4
                """);

        assertTrue(
                output.contains("Error: Login required"),
                "Guest was not prevented from uploading:\n" + output
        );
    }

    /**
     * Tests that guests cannot edit or remove scrolls.
     */
    @Test
    void testGuestCannotModifyScrolls() throws Exception {
        String output = runApp("""
                3
                6
                7
                L
                4
                """);

        assertEquals(
                2,
                output.split("Error: Login required", -1).length - 1,
                "Expected both edit and remove to be blocked:\n" + output
        );
    }
}
