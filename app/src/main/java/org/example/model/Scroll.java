package org.example.model;

/**
 * A digital scroll uploaded by a user (spec 3.2).
 *
 * @param id database id
 * @param scrollKey unique scroll ID chosen by the uploader
 * @param name unique scroll name
 * @param filePath where the uploaded file is stored
 * @param uploaderId id of the user who uploaded it
 * @param uploadedAt upload time as stored in the database
 */
public record Scroll(long id, String scrollKey, String name,
                     String filePath, long uploaderId, String uploadedAt) {

    /** @return one line for the menu, e.g. "S001 | Ancient Map" */
    public String display() {
        return scrollKey + " | " + name;
    }
}
