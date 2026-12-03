package org.example;

import org.example.database.DatabaseManager;
import org.example.model.Role;
import org.example.service.AccountService;
import org.example.service.ScrollService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.*;

class AppScrollMenuTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private Path file;

    
    @BeforeEach
    void setUp() throws Exception {
        db = new DatabaseManager(tempDir.resolve("test.db"));
        db.initialize();
        db.dummyAdmin();

        var admin = AccountService.authenticate("admin", "Test123$", db)
                .orElseThrow();

        AccountService.createUser(admin, "kai", "Password123!", "Kai Lee",
                "kai@x.com", "0411", Role.USER, db);

        AccountService.createUser(admin, "sam", "Password456!", "Sam Ray",
                "sam@x.com", "0422", Role.USER, db);

        file = tempDir.resolve("map.txt");
        Files.writeString(file, "ancient map");
    }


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

    private static final String LOGIN_KAI = "2\nkai\nPassword123!\n";

    @Test
    void uploadThenListShowsScroll() {
        String out = run(LOGIN_KAI
                + "3\nS1\nAncient Map\n" + file + "\n"
                + "4\n0\nL\n4\n");

        assertTrue(out.contains("Scroll added: S1 | Ancient Map"));
        assertTrue(out.contains("=== Browse Scrolls ==="));
        assertTrue(out.contains("S1 | Ancient Map"));
    }
    @Test
    void guestCanViewUploadedScrolls() {
        String out = run(LOGIN_KAI
                + "3\nS1\nAncient Map\n" + file + "\n"
                + "L\n"
                + "3\n"
                + "4\n0\n"
                + "L\n4\n");

        assertTrue(out.contains("=== Browse Scrolls ==="));
        assertTrue(out.contains("S1 | Ancient Map"));
    }

    @Test
    void quotedPathIsAccepted() {
        String out = run(LOGIN_KAI
                + "3\nS1\nA\n\"" + file + "\"\nL\n4\n");

        assertTrue(out.contains("Scroll added: S1 | A"));
    }

    
    @Test
    void emptyListMessage() {
        String out = run(LOGIN_KAI
                + "4\n0\nL\n4\n");

        assertTrue(out.contains("No scrolls available."));
    }

    @Test
    void editAndRemoveFlow() {
        String out = run(LOGIN_KAI
                + "3\nS1\nA\n" + file + "\n"
                + "6\nS1\nRenamed\n\n"
                + "7\nS1\nL\n4\n");

        assertTrue(out.contains("Scroll updated: S1 | Renamed"));
        assertTrue(out.contains("Scroll removed."));
    }

    @Test
    void editWithReplacementFile() throws Exception {
        Path other = tempDir.resolve("other.txt");
        Files.writeString(other, "x");

        String out = run(LOGIN_KAI
                + "3\nS1\nA\n" + file + "\n"
                + "6\nS1\n\n" + other + "\n"
                + "L\n4\n");

        assertTrue(out.contains("Scroll updated: S1 | A"));
    }

    @Test
    void otherUsersCannotEditOrRemove() {
        String out = run(LOGIN_KAI
                + "3\nS1\nA\n" + file + "\nL\n"
                + "2\nsam\nPassword456!\n"
                + "6\nS1\nHacked\n\n"
                + "7\nS1\nL\n4\n");

        assertTrue(out.contains(
                "Error: You can only edit scrolls you uploaded"));
        assertTrue(out.contains(
                "Error: You can only remove scrolls you uploaded"));
    }


    @Test
    void errorsAreShownNotThrown() {
        String out = run(LOGIN_KAI
                + "3\nS1\nA\n" + tempDir.resolve("missing.txt") + "\n"
                + "L\n4\n");

        assertTrue(out.contains("Error: File not found"));
    }

    @Test
    void storageFailureIsShown() throws Exception {
        Files.writeString(db.scrollStorageDir(), "blocker");
        String out = run(LOGIN_KAI
                + "3\nS1\nA\n" + file + "\nL\n4\n");

        assertTrue(out.contains("Error: Could not store the file"));
    }

    @Test
    void guestCannotSeeOrUseScrollOptions() {
        String out = run("3\n3\nL\n4\n");

        assertFalse(out.contains("Upload a scroll"));
        assertTrue(out.contains("Error: Login required"));
    }

    @Test
    void guestBlockedFromEveryScrollOption() {
        String out = run("3\n4\n0\n3\n6\n7\nL\n4\n");

        assertTrue(out.contains("=== Browse Scrolls ==="));

        int count = out.split("Error: Login required", -1).length - 1;
        assertEquals(3, count);
    }

    @Test
    void scrollsPersistAfterLogout() throws Exception {
        run(LOGIN_KAI + "3\nS1\nA\n" + file + "\nL\n4\n");

        assertTrue(ScrollService.findByKey("S1", db).isPresent());
    }

    @Test
    void userCanDownloadWhileRemainingInBrowse() throws Exception {
        Path destination = tempDir.resolve("downloads").resolve("map-copy.txt");

        String out = run(LOGIN_KAI
                + "3\nS1\nAncient Map\n" + file + "\n"
                + "4\n6\nS1\n" + destination + "\n"
                + "0\nL\n4\n");

        assertTrue(out.contains("Scroll downloaded to:"));
        assertEquals("ancient map", Files.readString(destination));

        long browseScreens = out.lines()
                .filter(line -> line.equals("=== Browse Scrolls ==="))
                .count();
        assertTrue(browseScreens >= 2);
    }

    @Test
    void searchFiltersCanBeCombined() throws Exception {
        var kai = AccountService.authenticate("kai", "Password123!", db)
                .orElseThrow();
        var sam = AccountService.authenticate("sam", "Password456!", db)
                .orElseThrow();

        var matching = ScrollService.addScroll(
                kai, "S1", "Ancient Map", file, db);
        ScrollService.addScroll(
                sam, "S2", "Other Map", file, db);

        String uploadDate = matching.uploadedAt().substring(0, 10);

        String out = run(LOGIN_KAI
                + "4\n"
                + "1\n" + kai.id() + "\nS1\nAncient\n" + uploadDate + "\n"
                + "0\nL\n4\n");

        String[] browseScreens = out.split("=== Browse Scrolls ===");
        assertTrue(browseScreens.length >= 3);
        assertTrue(browseScreens[2].contains("S1 | Ancient Map"));
        assertFalse(browseScreens[2].contains("S2 | Other Map"));
    }

    @Test
    void guestCanPreviewScroll() {
        String out = run(LOGIN_KAI
                + "3\nS1\nAncient Map\n" + file + "\n"
                + "L\n"
                + "3\n4\n3\nS1\n0\nL\n4\n");

        assertTrue(out.contains("=== Preview: S1 | Ancient Map ==="));
        assertTrue(out.contains("ancient map"));
    }
}
