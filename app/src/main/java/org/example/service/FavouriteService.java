package org.example.service;

import org.example.database.DatabaseManager;
import org.example.model.Scroll;
import org.example.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class FavouriteService {

    private FavouriteService() {}

    /**
     * adds an active scroll to the user's favourites.
     */
    public static void addFavourite(
            User user, String scrollKey, DatabaseManager db)
            throws SQLException {

        requireAccount(user);

        Scroll scroll = ScrollService.findByKey(scrollKey, db)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Scroll not found"));

        String sql = "INSERT OR IGNORE INTO favourites "
                + "(user_id, scroll_id) VALUES (?, ?)";

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, user.id());
            stmt.setLong(2, scroll.id());
            stmt.executeUpdate();
        }
    }

    /**
     * removes a scroll from the user's favourites.
     */
    public static void removeFavourite(
            User user, String scrollKey, DatabaseManager db)
            throws SQLException {

        requireAccount(user);

        String sql = "DELETE FROM favourites "
                + "WHERE user_id = ? AND scroll_id IN "
                + "(SELECT id FROM scrolls WHERE scroll_key = ?)";

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, user.id());
            stmt.setString(2, scrollKey);
            stmt.executeUpdate();
        }
    }

    /**
     * lists the user's active favourite scrolls.
     */
    public static List<Scroll> listFavourites(
            User user, DatabaseManager db)
            throws SQLException {

        requireAccount(user);

        String sql = "SELECT s.id, s.scroll_key, s.name, "
                + "s.file_path, s.uploader_id, s.uploaded_at "
                + "FROM favourites f "
                + "JOIN scrolls s ON f.scroll_id = s.id "
                + "WHERE f.user_id = ? AND s.is_deleted = 0 "
                + "ORDER BY s.name COLLATE NOCASE";

        List<Scroll> favourites = new ArrayList<>();

        try (Connection conn = db.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, user.id());

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    favourites.add(new Scroll(
                            rs.getLong("id"),
                            rs.getString("scroll_key"),
                            rs.getString("name"),
                            rs.getString("file_path"),
                            rs.getLong("uploader_id"),
                            rs.getString("uploaded_at")
                    ));
                }
            }
        }

        return favourites;
    }

    private static void requireAccount(User user) {
        if (user == null || user.isGuest()) {
            throw new SecurityException("Login required");
        }
    }

    /**
     * checks whether a scroll is in the user's favourites.
     */
    public static boolean isFavourite(
            User user, String scrollKey, DatabaseManager db)
            throws SQLException {

        if (user == null || user.isGuest()) {
            return false;
        }

        String sql = "SELECT 1 FROM favourites f "
                + "JOIN scrolls s ON f.scroll_id = s.id "
                + "WHERE f.user_id = ? "
                + "AND s.scroll_key = ? "
                + "AND s.is_deleted = 0";

        try (Connection conn = db.getConnection();
            PreparedStatement stmt = conn.prepareStatement(sql)) {

            stmt.setLong(1, user.id());
            stmt.setString(2, scrollKey);

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        }
    }

}
