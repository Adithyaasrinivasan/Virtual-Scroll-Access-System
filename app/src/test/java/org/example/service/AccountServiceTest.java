package org.example.service;

import org.example.database.DatabaseManager;
import org.example.model.Role;
import org.example.model.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AccountServiceTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private User admin;
    private static final String KAI_PASSWORD = "Password123!";
    private static final String NEW_PASSWORD = "NewPassword456!";

    /**
     * Creates a fresh database with the dev admin and logs in as admin.
     *
     * @throws Exception if database setup fails
     */
    @BeforeEach
    void setUp() throws Exception {
        db = new DatabaseManager(tempDir.resolve("test.db"));
        db.initialize();
        db.dummyAdmin();
        admin = AccountService.authenticate("admin", "Test123$", db).orElseThrow();
    }

    private User addKai() throws Exception {
        AccountService.createUser(admin, "kai", KAI_PASSWORD, "Kai Lee",
                "kai@x.com", "0411", Role.USER, db);

        return AccountService.authenticate("kai", KAI_PASSWORD, db)
                .orElseThrow();
    }

    @Test
    void testAuthenticateSuccess() {
        assertEquals(Role.ADMIN, admin.role());
        assertEquals("Test Administrator [ADMIN]", admin.display());
    }

    @Test
    void testAuthenticateFailures() throws Exception {
        assertTrue(AccountService.authenticate("admin", "wrong", db).isEmpty());
        assertTrue(AccountService.authenticate("nobody", "Test123$", db).isEmpty());
        assertTrue(AccountService.authenticate(null, "x", db).isEmpty());
        assertTrue(AccountService.authenticate("admin", null, db).isEmpty());
    }

    @Test
    void testSqlInjectionIsJustAWrongLogin() throws Exception {
        assertTrue(AccountService.authenticate(
                "admin' OR '1'='1", "x", db).isEmpty());
    }

    @Test
    void testGuestUser() {
        User guest = User.guest();
        assertTrue(guest.isGuest());
        assertFalse(guest.isAdmin());
        assertEquals("Guest [GUEST]", guest.display());
    }

    @Test
    void testUpdateProfile() throws Exception {
        User kai = addKai();
        User updated = AccountService.updateProfile(
                kai, "Kai Smith", "new@x.com", "0499", db);

        assertEquals("Kai Smith", updated.fullName());

        User reloaded = AccountService.authenticate(
                "kai", KAI_PASSWORD, db).orElseThrow();

        assertEquals("Kai Smith", reloaded.fullName());
        assertEquals("new@x.com", reloaded.email());
        assertEquals("0499", reloaded.phone());
    }

    @Test
    void testUpdateProfileBlankKeepsOldValues() throws Exception {
        User kai = addKai();
        User updated = AccountService.updateProfile(kai, "", null, "  ", db);

        assertEquals("Kai Lee", updated.fullName());
        assertEquals("kai@x.com", updated.email());
        assertEquals("0411", updated.phone());
    }

    @Test
    void testGuestCannotUpdateProfileOrPassword() {
        User guest = User.guest();
        assertThrows(SecurityException.class,
                () -> AccountService.updateProfile(guest, "a", "b", "c", db));
        assertThrows(SecurityException.class,
                () -> AccountService.changePassword(guest, "a", "b", db));
        assertThrows(SecurityException.class,
                () -> AccountService.updateProfile(null, "a", "b", "c", db));
    }

    @Test
    void testChangePassword() throws Exception {
        User kai = addKai();

        AccountService.changePassword(
                kai, KAI_PASSWORD, NEW_PASSWORD, db);

        assertTrue(AccountService.authenticate(
                "kai", KAI_PASSWORD, db).isEmpty());

        assertTrue(AccountService.authenticate(
                "kai", NEW_PASSWORD, db).isPresent());
    }

    @Test
    void testChangePasswordRejectsBadInput() throws Exception {
        User kai = addKai();

        // incorrect current password
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.changePassword(
                        kai, "wrong", NEW_PASSWORD, db));

        // blank new password
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.changePassword(
                        kai, KAI_PASSWORD, " ", db));

        // new password does not meet complexity requirements
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.changePassword(
                        kai, KAI_PASSWORD, "weak", db));

        // original password should still work
        assertTrue(AccountService.authenticate(
                "kai", KAI_PASSWORD, db).isPresent());
    }

    @Test
    void testAdminListsUsers() throws Exception {
        addKai();
        List<User> users = AccountService.listUsers(admin, db);

        assertEquals(2, users.size());
        assertEquals("admin", users.get(0).username());
        assertEquals("kai", users.get(1).username());
    }

    @Test
    void testAdminCreatesUserAndAdmin() throws Exception {
        addKai();

        AccountService.createUser(
                admin, "boss", "AdminPassword123!", "Boss",
                "b@x.com", "0400", Role.ADMIN, db);

        assertEquals(Role.USER,
                AccountService.authenticate("kai", KAI_PASSWORD, db)
                        .orElseThrow().role());

        assertTrue(AccountService.authenticate(
                "boss", "AdminPassword123!", db).orElseThrow().isAdmin());
    }

    @Test
    void testCreateUserRejectsBadInput() throws Exception {
        addKai();

        // duplicate username with an otherwise valid password
        IllegalArgumentException duplicate = assertThrows(
                IllegalArgumentException.class,
                () -> AccountService.createUser(
                        admin, "kai", KAI_PASSWORD, "Dup",
                        "d@x.com", "1", Role.USER, db));

        assertEquals("Username already taken", duplicate.getMessage());

        // blank username
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.createUser(
                        admin, "", KAI_PASSWORD, "N",
                        "e@x.com", "1", Role.USER, db));

        // invalid role
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.createUser(
                        admin, "x", KAI_PASSWORD, "N",
                        "e@x.com", "1", Role.GUEST, db));

        // null role
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.createUser(
                        admin, "x", KAI_PASSWORD, "N",
                        "e@x.com", "1", null, db));

        // weak password
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.createUser(
                        admin, "newuser", "pw", "New User",
                        "new@x.com", "0400", Role.USER, db));
    }

    @Test
    void testAdminDeletesUser() throws Exception {
        addKai();
        AccountService.deleteUser(admin, "kai", db);

        assertTrue(AccountService.authenticate(
                "kai", KAI_PASSWORD, db).isEmpty());

        assertEquals(1, AccountService.listUsers(admin, db).size());
    }

    @Test
    void testDeleteUserRules() throws Exception {
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.deleteUser(admin, "admin", db));
        assertThrows(IllegalArgumentException.class,
                () -> AccountService.deleteUser(admin, "nobody", db));
    }

    @Test
    void testDeleteUserWithScrollsIsBlockedByForeignKey() throws Exception {
        User kai = addKai();

        try (var conn = db.getConnection();
             var stmt = conn.createStatement()) {
            stmt.execute("INSERT INTO scrolls "
                    + "(scroll_key, name, file_path, uploader_id) "
                    + "VALUES ('S1', 'Map', 'x.txt', " + kai.id() + ")");
        }

        assertThrows(IllegalArgumentException.class,
                () -> AccountService.deleteUser(admin, "kai", db));
    }

    @Test
    void testNonAdminsCannotUseAdminFeatures() throws Exception {
        User kai = addKai();
        User guest = User.guest();

        assertThrows(SecurityException.class,
                () -> AccountService.listUsers(kai, db));
        assertThrows(SecurityException.class,
                () -> AccountService.listUsers(guest, db));
        assertThrows(SecurityException.class,
                () -> AccountService.listUsers(null, db));
        assertThrows(SecurityException.class, () -> AccountService.createUser(
                kai, "x", "pw", "N", "e@x.com", "1", Role.ADMIN, db));
        assertThrows(SecurityException.class,
                () -> AccountService.deleteUser(kai, "admin", db));
    }

    @Test
    void testValidatePhoneAcceptsValidNumbers() {
        assertDoesNotThrow(() ->
                AccountService.validatePhone("0412345678"));

        assertDoesNotThrow(() ->
                AccountService.validatePhone("+61412345678"));

        assertDoesNotThrow(() ->
                AccountService.validatePhone("12345"));
    }
    @Test
    void testValidatePhoneRejectsInvalidNumbers() {
        assertThrows(IllegalArgumentException.class, () ->
                AccountService.validatePhone("0412abc678"));

        assertThrows(IllegalArgumentException.class, () ->
                AccountService.validatePhone("0412 345 678"));

        assertThrows(IllegalArgumentException.class, () ->
                AccountService.validatePhone("0412+345678"));

        assertThrows(IllegalArgumentException.class, () ->
                AccountService.validatePhone("+"));

        assertThrows(IllegalArgumentException.class, () ->
                AccountService.validatePhone(""));

        assertThrows(IllegalArgumentException.class, () ->
                AccountService.validatePhone(null));
    }
}