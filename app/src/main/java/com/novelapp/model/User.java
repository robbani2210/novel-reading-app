package com.novelapp.model;

import com.google.firebase.firestore.Exclude;
import com.google.firebase.firestore.IgnoreExtraProperties;

/**
 * User.java — Firestore model for authenticated users.
 *
 * Stored in Firestore collection: "users/{uid}"
 *
 * Roles:
 *   - READER : can browse, read, and bookmark novels
 *   - AUTHOR : can upload and manage novels/chapters
 *
 * Firebase requires an empty no-arg constructor for
 * automatic deserialization via DocumentSnapshot.toObject().
 */
@IgnoreExtraProperties  // Silently ignores unknown Firestore fields during deserialization
public class User {

    // ── Role Constants ────────────────────────────────────────
    /** User role: can browse, read, and bookmark novels */
    public static final String ROLE_READER = "READER";

    /** User role: can upload and manage novels and chapters */
    public static final String ROLE_AUTHOR = "AUTHOR";

    // ── Fields ────────────────────────────────────────────────

    /** Firebase Auth UID — used as the Firestore document ID */
    private String uid;

    /** Display name entered during registration */
    private String name;

    /** Email address used for Firebase Authentication */
    private String email;

    /**
     * User role — either ROLE_READER ("READER") or ROLE_AUTHOR ("AUTHOR").
     * Set during registration and stored in Firestore.
     */
    private String role;

    // ── Constructors ──────────────────────────────────────────

    /**
     * Required empty constructor for Firebase Firestore
     * deserialization (DocumentSnapshot.toObject()).
     */
    public User() {
        // Required by Firebase
    }

    /**
     * Full constructor — used when creating a new user
     * after successful Firebase Auth registration.
     *
     * @param uid   Firebase Auth UID
     * @param name  Display name
     * @param email Email address
     * @param role  User role (ROLE_READER or ROLE_AUTHOR)
     */
    public User(String uid, String name, String email, String role) {
        this.uid = uid;
        this.name = name;
        this.email = email;
        this.role = role;
    }

    // ── Getters ───────────────────────────────────────────────

    public String getUid() {
        return uid;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    // ── Setters ───────────────────────────────────────────────

    public void setUid(String uid) {
        this.uid = uid;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setRole(String role) {
        this.role = role;
    }

    // ── Helpers ───────────────────────────────────────────────

    /**
     * Convenience method to check if this user is a Reader.
     * @Exclude prevents this computed property from being
     * written to Firestore.
     */
    @Exclude
    public boolean isReader() {
        return ROLE_READER.equals(role);
    }

    /**
     * Convenience method to check if this user is an Author.
     * @Exclude prevents this computed property from being
     * written to Firestore.
     */
    @Exclude
    public boolean isAuthor() {
        return ROLE_AUTHOR.equals(role);
    }

    @Override
    public String toString() {
        return "User{uid='" + uid + "', name='" + name
                + "', email='" + email + "', role='" + role + "'}";
    }
}
