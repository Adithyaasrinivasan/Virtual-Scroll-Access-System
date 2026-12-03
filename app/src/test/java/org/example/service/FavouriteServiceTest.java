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
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FavouriteServiceTest {

    @TempDir
    Path tempDir;

    private DatabaseManager db;
    private User kai;
    private User sam;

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

        AccountService.createUser(
                admin, "sam", "Password456!", "Sam Ray",
                "sam@x.com", "0422", Role.USER, db
        );

        kai = AccountService.authenticate(
                "kai", "Password123!", db
        ).orElseThrow();

        sam = AccountService.authenticate(
                "sam", "Password456!", db
        ).orElseThrow();

        Path file = tempDir.resolve("scroll.txt");
        Files.writeString(file, "Ancient scroll contents");

       ScrollService.addScroll(
                kai, "S1", "Ancient Map", file, db
        );
    }

    /**
     * adding a favourite makes it appear in the user's list.
     */
    @Test
    void addFavourite() throws Exception {
        FavouriteService.addFavourite(kai, "S1", db);

        List<Scroll> favourites =
                FavouriteService.listFavourites(kai, db);

        assertEquals(1, favourites.size());
        assertEquals("S1", favourites.get(0).scrollKey());
    }

    /**
     * a scroll cannot be added to favourites more than once.
     */
    @Test
    void duplicateFavourite() throws Exception {
        FavouriteService.addFavourite(kai, "S1", db);
        FavouriteService.addFavourite(kai, "S1", db);

        List<Scroll> favourites =
                FavouriteService.listFavourites(kai, db);

        assertEquals(1, favourites.size());
    }

    /**
     * removing a favourite removes it from the user's list.
     */
    @Test
    void removeFavourite() throws Exception {
        FavouriteService.addFavourite(kai, "S1", db);
        FavouriteService.removeFavourite(kai, "S1", db);

        assertTrue(
                FavouriteService.listFavourites(kai, db).isEmpty()
        );
    }

    /**
     * users have separate favourite lists.
     */
    @Test
    void favouritesAreUserSpecific() throws Exception {
        FavouriteService.addFavourite(kai, "S1", db);

        assertEquals(
                1, FavouriteService.listFavourites(kai, db).size()
        );

        assertTrue(
                FavouriteService.listFavourites(sam, db).isEmpty()
        );

        FavouriteService.addFavourite(sam, "S1", db);

        assertEquals(
                1, FavouriteService.listFavourites(sam, db).size()
        );
    }

    /**
     * guests cannot add favourites.
     */
    @Test
    void guestCannotAddFavourite() {
        assertThrows(SecurityException.class, () ->
                FavouriteService.addFavourite(
                        User.guest(), "S1", db
                )
        );
    }

    /**
     * guests cannot remove favourites.
     */
    @Test
    void guestCannotRemoveFavourite() {
        assertThrows(SecurityException.class, () ->
                FavouriteService.removeFavourite(
                        User.guest(), "S1", db
                )
        );
    }

    /**
     * guests cannot access personal favourite lists.
     */
    @Test
    void guestCannotListFavourites() {
        assertThrows(SecurityException.class, () ->
                FavouriteService.listFavourites(
                        User.guest(), db
                )
        );
    }

    /**
     * invalid scroll IDs cannot be favourited.
     */
    @Test
    void invalidScrollCannotBeFavourited() {
        assertThrows(IllegalArgumentException.class, () ->
                FavouriteService.addFavourite(
                        kai, "INVALID", db
                )
        );
    }

    /**
     * deleted scrolls should not appear in favourites.
     */
    @Test
    void deletedScrollIsHidden() throws Exception {
        FavouriteService.addFavourite(kai, "S1", db);

        ScrollService.removeScroll(kai, "S1", db);

        assertTrue(
                FavouriteService.listFavourites(kai, db).isEmpty()
        );
    }

    /**
     * isFavourite returns true only when the user has saved the scroll.
     */
    @Test
    void favouriteStatusChangesCorrectly() throws Exception {
        assertFalse(
                FavouriteService.isFavourite(kai, "S1", db)
        );

        FavouriteService.addFavourite(kai, "S1", db);

        assertTrue(
                FavouriteService.isFavourite(kai, "S1", db)
        );

        assertFalse(
                FavouriteService.isFavourite(sam, "S1", db)
        );

        FavouriteService.removeFavourite(kai, "S1", db);

        assertFalse(
                FavouriteService.isFavourite(kai, "S1", db)
        );
    }

    /**
     * guests should never have a favourite status.
     */
    @Test
    void guestFavouriteStatusIsFalse() throws Exception {
        assertFalse(
                FavouriteService.isFavourite(
                        User.guest(), "S1", db
                )
        );
    }

    /**
     * deleted scrolls should no longer be marked as favourites.
     */
    @Test
    void deletedScrollIsNotFavourite() throws Exception {
        FavouriteService.addFavourite(kai, "S1", db);
        ScrollService.removeScroll(kai, "S1", db);

        assertFalse(
                FavouriteService.isFavourite(kai, "S1", db)
        );
    }

    /**
     * removing a favourite belonging to another user does not affect it.
     */
    @Test
    void removingFavouriteDoesNotAffectOtherUsers()
            throws Exception {

        FavouriteService.addFavourite(kai, "S1", db);
        FavouriteService.addFavourite(sam, "S1", db);

        FavouriteService.removeFavourite(kai, "S1", db);

        assertFalse(
                FavouriteService.isFavourite(kai, "S1", db)
        );

        assertTrue(
                FavouriteService.isFavourite(sam, "S1", db)
        );
    }
}
