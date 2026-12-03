package org.example.model;

/**
 * A logged-in (or guest) user. 
 *
 * @param id database id (0 for guests)
 * @param username unique username, also the public user ID
 * @param fullName full name
 * @param email email address
 * @param phone phone number
 * @param role account type
 */
public record User(long id, String username, String fullName,
                   String email, String phone, Role role) {

    /** @return the anonymous guest user */
    public static User guest() {
        return new User(0, "guest", "Guest", "", "", Role.GUEST);
    }

    public boolean isGuest() {
        return role == Role.GUEST;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    /** @return name and user type for the main UI */
    public String display() {
        return fullName + " [" + role + "]";
    }
}
