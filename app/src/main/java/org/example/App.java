package org.example;

import org.example.database.DatabaseManager;
import org.example.model.Role;
import org.example.model.Scroll;
import org.example.model.User;
import org.example.service.AccountService;
import org.example.service.DownloadService;
import org.example.service.FavouriteService;
import org.example.service.ScrollService;
import org.example.util.PasswordUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Scanner;

public class App {
    /**
     * Initialises the database and starts the application.
     *
     * @param args command line arguments
     * @throws Exception if database initialisation fails
     */
    public static void main(String[] args) throws Exception {
        DatabaseManager db = new DatabaseManager(
                Path.of("data", "vsas.db")
        );

        db.initialize();
        db.dummyAdmin();

        Scanner scanner = new Scanner(System.in);
        runMenu(scanner, db);
    }

    /**
     * Runs the start menu using the provided scanner and database.
     *
     * @param scanner scanner for user input
     * @param db database manager
     */
    public static void runMenu(Scanner scanner, DatabaseManager db) {
        while (true) {
            System.out.println("\n=== VSAS ===");
            System.out.println("1. Register");
            System.out.println("2. Login");
            System.out.println("3. Browse as guest");
            System.out.println("4. Exit");

            System.out.print("Choose an option: ");

            if (!scanner.hasNextLine()) {
                return;
            }
            String choice = scanner.nextLine();

            switch (choice) {
                case "1":
                    Register.register(scanner, db);
                    break;
                case "2":
                    User user = login(scanner, db);
                    if (user != null && !userMenu(scanner, db, user)) {
                        return;
                    }
                    break;
                case "3":
                    if (!userMenu(scanner, db, User.guest())) {
                        return;
                    }
                    break;
                case "4":
                    System.out.println("Goodbye!");
                    return;
                default:
                    System.out.println("Invalid option.");
            }
        }
    }

    /**
     * Asks for a username and password and checks them.
     *
     * @param scanner scanner for user input
     * @param db database manager
     * @return logged-in user, or null if login failed
     */
    static User login(Scanner scanner, DatabaseManager db) {
        System.out.println("\n=== Login ===");
        String username = prompt(scanner, "Username: ");
        String password = PasswordUtils.readPassword(scanner, "Password: ");

        try {
            Optional<User> user =
                    AccountService.authenticate(username, password, db);
            if (user.isEmpty()) {
                System.out.println("Invalid username or password.");
                return null;
            }
            return user.get();
        } catch (SQLException e) {
            System.out.println("Login failed: " + e.getMessage());
            return null;
        }
    }

    /**
     * Browses scrolls with search, preview, and download actions.
     *
     * @param scanner scanner for input
     * @param db database manager
     * @param user current user
     * @throws SQLException if a database operation fails
     */
    private static void browseScrolls(
            Scanner scanner, DatabaseManager db, User user)
            throws SQLException {

        List<Scroll> visibleScrolls = ScrollService.listAll(db);
        boolean filtersApplied = false;

        while (true) {
            System.out.println("\n=== Browse Scrolls ===");

            if (visibleScrolls.isEmpty()) {
                System.out.println(filtersApplied
                        ? "No scrolls match the filters."
                        : "No scrolls available.");
            } else {
                for (Scroll scroll : visibleScrolls) {
                    String star = FavouriteService.isFavourite(
                            user, scroll.scrollKey(), db) ? " ★" : "";
                    System.out.println(scroll.display() + star);
                }
            }

            System.out.println("\n1. Search filters");
            System.out.println("2. Clear search");
            System.out.println("3. Preview a scroll");

            if (!user.isGuest()) {
                System.out.println("4. Add to favourites");
                System.out.println("5. Remove from favourites");
                System.out.println("6. Download a scroll");
            }

            System.out.println("0. Back");
            String choice = prompt(scanner, "Choose an option: ");

            try {
                switch (choice) {
                    case "1":
                        visibleScrolls = searchScrolls(scanner, db);
                        filtersApplied = true;
                        break;

                    case "2":
                        visibleScrolls = ScrollService.listAll(db);
                        filtersApplied = false;
                        System.out.println("Search filters cleared.");
                        break;

                    case "3":
                        String previewKey = prompt(
                                scanner, "Scroll ID to preview: ");
                        previewScroll(previewKey, db);
                        break;

                    case "4":
                        if (user.isGuest()) {
                            System.out.println("Login required.");
                            break;
                        }

                        String addKey = prompt(scanner, "Scroll ID: ");
                        FavouriteService.addFavourite(user, addKey, db);
                        System.out.println("Scroll added to favourites.");
                        break;

                    case "5":
                        if (user.isGuest()) {
                            System.out.println("Login required.");
                            break;
                        }

                        String removeKey = prompt(scanner, "Scroll ID: ");
                        FavouriteService.removeFavourite(user, removeKey, db);
                        System.out.println("Scroll removed from favourites.");
                        break;

                    case "6":
                        if (user.isGuest()) {
                            System.out.println("Login required.");
                            break;
                        }

                        String downloadKey = prompt(scanner, "Scroll ID: ");
                        String destinationText = prompt(
                                scanner,
                                "Save downloaded file to (full path): ");
                        if (destinationText.isBlank()) {
                            throw new IllegalArgumentException(
                                    "Download destination is required");
                        }

                        boolean isDirectory = destinationText.endsWith("/")
                                || destinationText.endsWith("\\");

                        Path destination = filePath(destinationText);

                        Path downloaded = DownloadService.downloadScroll(
                                user, downloadKey, destination, isDirectory, db);
                        System.out.println(
                                "Scroll downloaded to: " + downloaded);
                        break;

                    case "0":
                    case "":
                        return;

                    default:
                        System.out.println("Invalid option.");
                }
            } catch (IllegalArgumentException | SecurityException
                     | IllegalStateException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    /**
     * Prompts for optional filters and returns matching active scrolls.
     */
    private static List<Scroll> searchScrolls(
            Scanner scanner, DatabaseManager db) throws SQLException {

        String uploaderText = prompt(
                scanner, "Uploader ID (blank to skip): ");
        String scrollKey = prompt(scanner, "Scroll ID (blank to skip): ");
        String name = prompt(scanner, "Name contains (blank to skip): ");
        String dateText = prompt(
                scanner, "Upload date YYYY-MM-DD (blank to skip): ");

        Long parsedUploaderId = null;
        if (!uploaderText.isBlank()) {
            try {
                parsedUploaderId = Long.parseLong(uploaderText);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(
                        "Uploader ID must be a number");
            }

            if (parsedUploaderId <= 0) {
                throw new IllegalArgumentException(
                        "Uploader ID must be positive");
            }
        }

        if (!dateText.isBlank()) {
            try {
                LocalDate.parse(dateText);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException(
                        "Upload date must use YYYY-MM-DD");
            }
        }

        Long uploaderFilter = parsedUploaderId;
        String nameFilter = name.toLowerCase(Locale.ROOT);

        return ScrollService.listAll(db).stream()
                .filter(scroll -> uploaderFilter == null
                        || scroll.uploaderId() == uploaderFilter)
                .filter(scroll -> scrollKey.isBlank()
                        || scroll.scrollKey().equalsIgnoreCase(scrollKey))
                .filter(scroll -> nameFilter.isBlank()
                        || scroll.name().toLowerCase(Locale.ROOT)
                                .contains(nameFilter))
                .filter(scroll -> dateText.isBlank()
                        || scroll.uploadedAt().startsWith(dateText))
                .toList();
    }

    /**
     * Displays a UTF-8 text preview. This method allows guests to preview.
     */
    private static void previewScroll(
            String scrollKey, DatabaseManager db) throws SQLException {

        Scroll scroll = ScrollService.findByKey(scrollKey, db)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No scroll with ID " + scrollKey));

        try {
            String content = Files.readString(
                    Path.of(scroll.filePath()), StandardCharsets.UTF_8);

            System.out.println("\n=== Preview: " + scroll.display() + " ===");
            if (content.isEmpty()) {
                System.out.println("(This scroll is empty.)");
            } else if (content.length() > 2_000) {
                System.out.println(content.substring(0, 2_000));
                System.out.println("\n[Preview truncated]");
            } else {
                System.out.println(content);
            }
            System.out.println("=== End Preview ===");
        } catch (IOException e) {
            throw new IllegalStateException(
                    "Could not preview this scroll as UTF-8 text.", e);
        }
    }

    /**
     * Menu shown after login or as guest.
     *
     * @param scanner scanner for user input
     * @param db database manager
     * @param user current user
     * @return true to return to the start menu, false to exit
     */
    static boolean userMenu(Scanner scanner, DatabaseManager db, User user) {
        while (true) {
            System.out.println("\nUser: " + user.display());

            if (user.isGuest()) {
                System.out.println("4. Browse scrolls");
            } else {
                System.out.println("1. Update profile");
                System.out.println("2. Change password");
                System.out.println("3. Upload a scroll");
                System.out.println("4. Browse scrolls");
                System.out.println("6. Edit a scroll");
                System.out.println("7. Remove a scroll");
            }

            if (user.isAdmin()) {
                System.out.println("A. List all users");
                System.out.println("B. Add a user or admin");
                System.out.println("C. Delete a user");
            }

            System.out.println("L. Logout");
            System.out.println("0. Exit");

            System.out.print("Choose an option: ");

            if (!scanner.hasNextLine()) {
                return false;
            }

            String choice = scanner.nextLine().trim().toUpperCase();

            try {
                switch (choice) {
                    case "1":
                        requireAccount(user);
                        user = updateProfile(scanner, db, user);
                        break;

                    case "2":
                        requireAccount(user);
                        changePassword(scanner, db, user);
                        break;

                    case "3":
                        requireAccount(user);
                        uploadScroll(scanner, db, user);
                        break;

                    case "4":
                        browseScrolls(scanner, db, user);
                        break;

                    case "6":
                        requireAccount(user);
                        editScroll(scanner, db, user);
                        break;

                    case "7":
                        requireAccount(user);
                        removeScroll(scanner, db, user);
                        break;

                    case "A":
                        listUsers(db, user);
                        break;

                    case "B":
                        addUser(scanner, db, user);
                        break;

                    case "C":
                        deleteUser(scanner, db, user);
                        break;

                    case "L":
                        return true;

                    case "0":
                        System.out.println("Goodbye!");
                        return false;

                    default:
                        System.out.println("Invalid option.");
                }
            } catch (SecurityException | IllegalArgumentException
                     | IllegalStateException e) {
                System.out.println("Error: " + e.getMessage());
            } catch (SQLException e) {
                System.out.println("Database error: " + e.getMessage());
            }
        }
    }

    private static void requireAccount(User user) {
        if (user.isGuest()) {
            throw new SecurityException("Login required");
        }
    }

    private static User updateProfile(
            Scanner scanner, DatabaseManager db, User user)
            throws SQLException {
        String name = prompt(scanner, "Full name (blank to keep): ");
        String email = prompt(scanner, "Email (blank to keep): ");
        String phone = prompt(scanner, "Phone number (blank to keep): ");

        User updated = AccountService.updateProfile(
                user, name, email, phone, db);
        System.out.println("Profile updated.");
        return updated;
    }

    private static void changePassword(
            Scanner scanner, DatabaseManager db, User user)
            throws SQLException {
        String oldPassword = PasswordUtils.readPassword(
                scanner, "Current Password: ");
        String newPassword = PasswordUtils.readPassword(
                scanner, " New Password: ");

        AccountService.changePassword(user, oldPassword, newPassword, db);
        System.out.println("Password changed.");
    }

    private static void listUsers(DatabaseManager db, User user)
            throws SQLException {
        for (User listedUser : AccountService.listUsers(user, db)) {
            System.out.println(listedUser.username() + " | "
                    + listedUser.fullName() + " | "
                    + listedUser.email() + " | "
                    + listedUser.phone() + " | "
                    + listedUser.role());
        }
    }

    private static void addUser(
            Scanner scanner, DatabaseManager db, User user)
            throws SQLException {
        String username = prompt(scanner, "Username: ");
        String password = PasswordUtils.readPassword(scanner, "Password: ");
        String name = prompt(scanner, "Full name: ");
        String email = prompt(scanner, "Email: ");
        String phone = prompt(scanner, "Phone number: ");
        String roleText = prompt(scanner, "Role (USER/ADMIN): ");

        Role role;
        try {
            role = Role.valueOf(roleText.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Role must be USER or ADMIN");
        }

        AccountService.createUser(
                user, username, password, name, email, phone, role, db);
        System.out.println("User created.");
    }

    private static void deleteUser(
            Scanner scanner, DatabaseManager db, User user)
            throws SQLException {
        String username = prompt(scanner, "Username to delete: ");

        AccountService.deleteUser(user, username, db);
        System.out.println("User deleted.");
    }

    private static void uploadScroll(
            Scanner scanner, DatabaseManager db, User user)
            throws SQLException {
        String key = prompt(scanner, "Scroll ID: ");
        String name = prompt(scanner, "Scroll name: ");
        Path file = filePath(prompt(scanner, "Path of file to upload: "));

        Scroll scroll = ScrollService.addScroll(user, key, name, file, db);
        System.out.println("Scroll added: " + scroll.display());
    }

    private static void editScroll(
            Scanner scanner, DatabaseManager db, User user)
            throws SQLException {
        String key = prompt(scanner, "Scroll ID to edit: ");
        String name = prompt(scanner, "New name (blank to keep): ");
        String fileText = prompt(
                scanner, "Path of replacement file (blank to keep): ");
        Path file = fileText.isBlank() ? null : filePath(fileText);

        Scroll scroll = ScrollService.editScroll(user, key, name, file, db);
        System.out.println("Scroll updated: " + scroll.display());
    }

    private static void removeScroll(
            Scanner scanner, DatabaseManager db, User user)
            throws SQLException {
        String key = prompt(scanner, "Scroll ID to remove: ");

        ScrollService.removeScroll(user, key, db);
        System.out.println("Scroll removed.");
    }

    /** Turns typed text into a path, ignoring quotes added by drag and drop. */
    private static Path filePath(String text) {
        String cleaned = text.trim();
        if (cleaned.length() >= 2 && cleaned.startsWith("\"")
                && cleaned.endsWith("\"")) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        try {
            return Path.of(cleaned);
        } catch (java.nio.file.InvalidPathException e) {
            throw new IllegalArgumentException("Invalid file path");
        }
    }

    private static String prompt(Scanner scanner, String text) {
        System.out.print(text);
        return scanner.hasNextLine() ? scanner.nextLine().trim() : "";
    }
}