package org.example;

import org.example.database.DatabaseManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.*;

class AppLoginMenuTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;

    @BeforeEach
    void setUp() throws Exception {
        db = new DatabaseManager(tempDir.resolve("test.db"));
        db.initialize();
        db.dummyAdmin();
    }

    /** Runs the start menu with simulated input and returns the output. */
    private String run(String input) {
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

    @Test
    void testFailedLogin() {
        String out = run("2\nadmin\nwrong\n4\n");

        assertTrue(out.contains("Invalid username or password."));
        assertTrue(out.contains("Goodbye!"));
    }

    @Test
    void testAdminLoginShowsNameAndTypeAndAdminOptions() {
        String out = run("2\nadmin\nTest123$\n0\n");

        assertTrue(out.contains("User: Test Administrator [ADMIN]"));
        assertTrue(out.contains("A. List all users"));
    }

    @Test
    void testGuestBrowse() {
        String out = run("3\n1\nL\n4\n");

        assertTrue(out.contains("User: Guest [GUEST]"));
        assertTrue(out.contains("Error: Login required"));
        assertFalse(out.contains("A. List all users"));
    }

    
    @Test
    void testAdminListAddDeleteFlow() {
        String out = run("""
                2
                admin
                Test123$
                A
                B
                kai
                Password123!
                Kai Lee
                kai@x.com
                0411
                user
                A
                C
                kai
                C
                admin
                C
                nobody
                B
                x
                pw
                N
                e@x.com
                1
                wizard
                L
                4
                """);

        assertTrue(out.contains("User created."));
        assertTrue(out.contains("kai | Kai Lee | kai@x.com | 0411 | USER"));
        assertTrue(out.contains("User deleted."));
        assertTrue(out.contains("You cannot delete your own account"));
        assertTrue(out.contains("No such user"));
        assertTrue(out.contains("Role must be USER or ADMIN"));
    }


    
    @Test
    void testUserProfileAndPasswordFlow() {
        String out = run("""
                1
                kai
                Password123!
                Password123!
                Kai Lee
                kai@x.com
                0411
                2
                kai
                Password123!
                1
                Kai Smith


                2
                Password123!
                NewPassword456!
                A
                Z
                L
                2
                kai
                NewPassword456!
                0
                """);

        assertTrue(out.contains("Profile updated."));
        assertTrue(out.contains("Password changed."));
        assertTrue(out.contains("Error: Admin access required"));
        assertTrue(out.contains("Invalid option."));
        assertTrue(out.contains("User: Kai Smith [USER]"));
    }


    @Test
    void testEndOfInputExitsCleanly() {
        assertDoesNotThrow(() -> run("2\nadmin\nTest123$\n"));
        assertDoesNotThrow(() -> run("3\n"));
        assertDoesNotThrow(() -> run("2\n"));
    }
}
