package org.example.service;

import org.example.database.DatabaseManager;
import org.example.model.Role;
import org.example.model.Scroll;
import org.example.model.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScrollServiceTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private User kai;
    private User sam;
    private Path file;

    
    @BeforeEach
    void setUp() throws Exception {
        db = new DatabaseManager(tempDir.resolve("test.db"));
        db.initialize();
        db.dummyAdmin();

        User admin = AccountService.authenticate("admin", "Test123$", db)
                .orElseThrow();

        AccountService.createUser(admin, "kai", "Password123!", "Kai Lee",
                "kai@x.com", "0411", Role.USER, db);

        AccountService.createUser(admin, "sam", "Password456!", "Sam Ray",
                "sam@x.com", "0422", Role.USER, db);

        kai = AccountService.authenticate("kai", "Password123!", db)
                .orElseThrow();

        sam = AccountService.authenticate("sam", "Password456!", db)
                .orElseThrow();

        file = tempDir.resolve("map.txt");
        Files.writeString(file, "ancient map");
    }


    private Path another(String name, String text) throws Exception {
        Path p = tempDir.resolve(name);
        Files.writeString(p, text);
        return p;
    }

    private int rowCount(String where) throws Exception {
        try (Connection c = db.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(
                     "SELECT COUNT(*) FROM scrolls WHERE " + where)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void addScrollStoresFileAndRow() throws Exception {
        Scroll s = ScrollService.addScroll(kai, " S1 ", " Ancient Map ",
                file, db);

        assertEquals("S1", s.scrollKey());
        assertEquals("Ancient Map", s.name());
        assertEquals(kai.id(), s.uploaderId());
        assertTrue(Files.exists(Path.of(s.filePath())));
        assertEquals("ancient map", Files.readString(Path.of(s.filePath())));
        assertTrue(Path.of(s.filePath()).startsWith(db.scrollStorageDir()));
        assertEquals(s.display(), "S1 | Ancient Map");
    }

    @Test
    void guestAndNullCannotAdd() {
        assertThrows(SecurityException.class, () ->
                ScrollService.addScroll(User.guest(), "S1", "A", file, db));
        assertThrows(SecurityException.class, () ->
                ScrollService.addScroll(null, "S1", "A", file, db));
        assertThrows(SecurityException.class, () ->
                ScrollService.listMine(User.guest(), db));
    }

    @Test
    void addRejectsBlankFieldsAndMissingFile() {
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.addScroll(kai, " ", "A", file, db));
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.addScroll(kai, "S1", null, file, db));
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.addScroll(kai, "S1", "A",
                        tempDir.resolve("nope.txt"), db));
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.addScroll(kai, "S1", "A", null, db));
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.addScroll(kai, "S1", "A", tempDir, db));
    }

    @Test
    void duplicateIdOrNameRejectedAndFileCleanedUp() throws Exception {
        ScrollService.addScroll(kai, "S1", "Ancient Map", file, db);

        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.addScroll(sam, "S1", "Other", file, db));
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.addScroll(sam, "S2", "ancient map", file, db));

        try (var files = Files.list(db.scrollStorageDir())) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void listMineOnlyShowsOwnScrolls() throws Exception {
        ScrollService.addScroll(kai, "S1", "A", file, db);
        ScrollService.addScroll(sam, "S2", "B", file, db);
        ScrollService.addScroll(kai, "S3", "C", file, db);

        List<Scroll> mine = ScrollService.listMine(kai, db);
        assertEquals(2, mine.size());
        assertEquals("S1", mine.get(0).scrollKey());
        assertEquals("S3", mine.get(1).scrollKey());
        assertTrue(ScrollService.listMine(
                AccountService.authenticate("admin", "Test123$", db)
                        .orElseThrow(), db).isEmpty());
    }

    @Test
    void findByKeyHandlesMissingAndNull() throws Exception {
        assertTrue(ScrollService.findByKey("nope", db).isEmpty());
        assertTrue(ScrollService.findByKey(null, db).isEmpty());
    }

    @Test
    void ownerCanRenameAndReplaceFile() throws Exception {
        Scroll old = ScrollService.addScroll(kai, "S1", "A", file, db);
        Path replacement = another("new.txt", "new text");

        Scroll edited = ScrollService.editScroll(kai, "S1", "Better Name",
                replacement, db);

        assertEquals("Better Name", edited.name());
        assertEquals("new text",
                Files.readString(Path.of(edited.filePath())));
        assertFalse(Files.exists(Path.of(old.filePath())));
    }

    @Test
    void blankNameAndNoFileKeepsEverything() throws Exception {
        Scroll old = ScrollService.addScroll(kai, "S1", "A", file, db);

        Scroll same = ScrollService.editScroll(kai, "S1", "  ", null, db);

        assertEquals("A", same.name());
        assertEquals(old.filePath(), same.filePath());
        assertTrue(Files.exists(Path.of(same.filePath())));
    }

    @Test
    void keepingOwnNameIsNotADuplicate() throws Exception {
        ScrollService.addScroll(kai, "S1", "A", file, db);

        Scroll s = ScrollService.editScroll(kai, "S1", "a", null, db);
        assertEquals("a", s.name());
    }

    @Test
    void cannotEditSomeoneElsesScroll() throws Exception {
        ScrollService.addScroll(kai, "S1", "A", file, db);

        SecurityException e = assertThrows(SecurityException.class, () ->
                ScrollService.editScroll(sam, "S1", "Hacked", null, db));
        assertEquals("You can only edit scrolls you uploaded",
                e.getMessage());
        assertEquals("A", ScrollService.findByKey("S1", db)
                .orElseThrow().name());
    }

    @Test
    void editRejectsDuplicateNameMissingScrollAndBadFile() throws Exception {
        ScrollService.addScroll(kai, "S1", "A", file, db);
        ScrollService.addScroll(kai, "S2", "B", file, db);

        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.editScroll(kai, "S2", "A", null, db));
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.editScroll(kai, "S9", "Z", null, db));
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.editScroll(kai, "S1", "Z",
                        tempDir.resolve("nope.txt"), db));
        assertThrows(SecurityException.class, () ->
                ScrollService.editScroll(User.guest(), "S1", "Z", null, db));
    }

    @Test
    void failedEditDoesNotLeaveNewFileBehind() throws Exception {
        ScrollService.addScroll(kai, "S1", "A", file, db);
        ScrollService.addScroll(kai, "S2", "B", file, db);

        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.editScroll(kai, "S2", "A",
                        another("x.txt", "x"), db));

        try (var files = Files.list(db.scrollStorageDir())) {
            assertEquals(2, files.count());
        }
    }

    @Test
    void ownerCanRemoveScrollAndFileIsDeleted() throws Exception {
        Scroll s = ScrollService.addScroll(kai, "S1", "A", file, db);

        ScrollService.removeScroll(kai, "S1", db);

        assertTrue(ScrollService.findByKey("S1", db).isEmpty());
        assertTrue(ScrollService.listMine(kai, db).isEmpty());
        assertFalse(Files.exists(Path.of(s.filePath())));
        assertEquals(1, rowCount("is_deleted = 1"));
    }

    @Test
    void cannotRemoveSomeoneElsesScroll() throws Exception {
        ScrollService.addScroll(kai, "S1", "A", file, db);

        SecurityException e = assertThrows(SecurityException.class, () ->
                ScrollService.removeScroll(sam, "S1", db));
        assertEquals("You can only remove scrolls you uploaded",
                e.getMessage());
        assertTrue(ScrollService.findByKey("S1", db).isPresent());
        assertThrows(IllegalArgumentException.class, () ->
                ScrollService.removeScroll(kai, "S9", db));
        assertThrows(SecurityException.class, () ->
                ScrollService.removeScroll(User.guest(), "S1", db));
    }

    @Test
    void idAndNameCanBeReusedAfterRemoval() throws Exception {
        ScrollService.addScroll(kai, "S1", "A", file, db);
        ScrollService.removeScroll(kai, "S1", db);

        Scroll again = ScrollService.addScroll(sam, "S1", "A", file, db);

        assertEquals(sam.id(), again.uploaderId());
        assertEquals(2, rowCount("scroll_key = 'S1'"));
    }

    @Test
    void storageProblemBecomesIllegalState() throws Exception {
        // a regular file where the storage folder should be
        Files.writeString(db.scrollStorageDir(), "blocker");

        assertThrows(IllegalStateException.class, () ->
                ScrollService.addScroll(kai, "S1", "A", file, db));
    }

    @Test
    void removingScrollPreservesDownloadHistory() throws Exception {
        Scroll scroll = ScrollService.addScroll(kai, "S1", "A", file, db);

        try (Connection connection = db.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO downloads (scroll_id, user_id) VALUES (?, ?)")) {
            statement.setLong(1, scroll.id());
            statement.setLong(2, sam.id());
            statement.executeUpdate();
        }

        ScrollService.removeScroll(kai, "S1", db);

        assertTrue(ScrollService.findByKey("S1", db).isEmpty());

        try (Connection connection = db.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT COUNT(*) FROM downloads WHERE scroll_id = ?")) {
            statement.setLong(1, scroll.id());

            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                assertEquals(1, result.getInt(1));
            }
        }
    }
}
