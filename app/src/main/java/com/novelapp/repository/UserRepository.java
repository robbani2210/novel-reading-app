package com.novelapp.repository;

import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.novelapp.model.User;

/**
 * UserRepository.java — Single source of truth for Authentication and User Profile data.
 *
 * Handles:
 *   - Firebase Auth: register, login, logout
 *   - Firestore "users" collection: profile create and update
 *   - LiveData wrapping of Firestore user document snapshot listener
 *   - Loading and error state broadcasting
 *
 * Architecture: Singleton — obtained via getInstance().
 *
 * Firestore collection:
 *   "users/{uid}" — User document (uid, name, email, role)
 *
 * SharedPreferences (for login persistence) is managed in
 * MainActivity / LoginActivity using the isLoggedIn() helper here.
 */
public class UserRepository {

    private static final String TAG = "UserRepository";

    // ── Firestore Collection Name ─────────────────────────────
    private static final String COLLECTION_USERS = "users";

    // ── Firebase Instances ────────────────────────────────────
    private final FirebaseAuth      auth;
    private final FirebaseFirestore db;

    // ── Singleton ─────────────────────────────────────────────
    private static volatile UserRepository instance;

    // ── LiveData (exposed to ViewModel) ───────────────────────

    /** Current user's Firestore profile document */
    private final MutableLiveData<User> userProfileLiveData = new MutableLiveData<>();

    /** Broadcasts error messages (auth errors, Firestore errors) to the UI */
    public final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    /** Broadcasts loading state — drives progress bars / button disable states */
    public final MutableLiveData<Boolean> isLoading = new MutableLiveData<>();

    // ── Snapshot Listener Reference ───────────────────────────
    private ListenerRegistration userProfileListener;

    // ── Constructor ───────────────────────────────────────────

    private UserRepository() {
        auth = FirebaseAuth.getInstance();
        db   = FirebaseFirestore.getInstance();
    }

    /**
     * Returns the singleton UserRepository instance.
     * Thread-safe via double-checked locking.
     */
    public static UserRepository getInstance() {
        if (instance == null) {
            synchronized (UserRepository.class) {
                if (instance == null) {
                    instance = new UserRepository();
                }
            }
        }
        return instance;
    }

    // ── Auth: Register ────────────────────────────────────────

    /**
     * Registers a new user with Firebase Auth and saves their profile to Firestore.
     *
     * Two-step process:
     *   1. Create Firebase Auth account with email + password
     *   2. On success, save a User document to Firestore "users/{uid}"
     *
     * The User document contains: uid, name, email, role.
     * Role is set at registration time and cannot be changed later (by design).
     *
     * @param name     Display name entered by the user
     * @param email    Email address (used for Auth login)
     * @param password Password (min 6 chars — Firebase requirement)
     * @param role     User.ROLE_READER or User.ROLE_AUTHOR
     * @param callback Called on success or failure of the full two-step process
     */
    public void registerUser(String name, String email, String password,
                             String role, OnCompleteListener<Void> callback) {
        isLoading.postValue(true);

        try {
            auth.createUserWithEmailAndPassword(email, password)
                    .addOnCompleteListener(authTask -> {
                        if (authTask.isSuccessful() && auth.getCurrentUser() != null) {
                            FirebaseUser firebaseUser = auth.getCurrentUser();
                            String uid = firebaseUser.getUid();

                            // Step 1b: Update Firebase Auth display name
                            UserProfileChangeRequest profileUpdate =
                                    new UserProfileChangeRequest.Builder()
                                            .setDisplayName(name)
                                            .build();
                            firebaseUser.updateProfile(profileUpdate);

                            // Step 2: Save User profile to Firestore
                            User newUser = new User(uid, name, email, role);
                            saveUserToFirestore(newUser, callback);

                        } else {
                            isLoading.postValue(false);
                            String errMsg = authTask.getException() != null
                                    ? authTask.getException().getMessage()
                                    : "Registration failed.";
                            Log.e(TAG, "Firebase Auth registration failed: " + errMsg);
                            errorMessage.postValue(errMsg);
                            notifyFailure(callback, authTask.getException());
                        }
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Registration error: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    /**
     * Internal helper — saves a User document to Firestore under "users/{uid}".
     * Uses set() with the uid as document ID (not auto-generated).
     */
    private void saveUserToFirestore(User user, OnCompleteListener<Void> callback) {
        try {
            db.collection(COLLECTION_USERS)
                    .document(user.getUid())
                    .set(user)
                    .addOnCompleteListener(firestoreTask -> {
                        isLoading.postValue(false);
                        if (!firestoreTask.isSuccessful()
                                && firestoreTask.getException() != null) {
                            Log.e(TAG, "Failed to save user to Firestore",
                                    firestoreTask.getException());
                            errorMessage.postValue("Profile save failed: "
                                    + firestoreTask.getException().getMessage());
                        }
                        if (callback != null) callback.onComplete(firestoreTask);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error saving profile: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    // ── Auth: Login ───────────────────────────────────────────

    /**
     * Signs in an existing user with email and password via Firebase Auth.
     *
     * On success, the FirebaseAuth instance retains the signed-in state
     * across app restarts (persistent by default).
     * MainActivity checks isLoggedIn() / getCurrentUser() on launch to
     * route the user directly to the correct host activity.
     *
     * @param email    Registered email address
     * @param password Account password
     * @param callback Called on success or failure
     */
    public void loginUser(String email, String password,
                          OnCompleteListener<Void> callback) {
        isLoading.postValue(true);

        try {
            auth.signInWithEmailAndPassword(email, password)
                    .addOnCompleteListener(task -> {
                        isLoading.postValue(false);

                        if (task.isSuccessful()) {
                            Log.d(TAG, "Login successful: " + email);
                            // Signal success via a void task
                            Tasks.forResult((Void) null)
                                    .addOnCompleteListener(voidTask -> {
                                        if (callback != null) callback.onComplete(voidTask);
                                    });
                        } else {
                            String errMsg = task.getException() != null
                                    ? task.getException().getMessage()
                                    : "Login failed. Please check your credentials.";
                            Log.e(TAG, "Login failed: " + errMsg);
                            errorMessage.postValue(errMsg);
                            notifyFailure(callback, task.getException());
                        }
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Login error: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    // ── Auth: Logout ──────────────────────────────────────────

    /**
     * Signs the current user out of Firebase Auth.
     * Clears the persisted auth token — user will see LoginActivity on next launch.
     *
     * Also removes the Firestore user profile listener to stop data updates
     * and prevent permission errors on the now-unauthenticated connection.
     */
    public void logoutUser() {
        removeListeners();
        userProfileLiveData.postValue(null);
        auth.signOut();
        Log.d(TAG, "User signed out.");
    }

    // ── Auth: Current User ────────────────────────────────────

    /**
     * Returns the currently signed-in FirebaseUser, or null if not logged in.
     * Used by MainActivity, ProfileFragment, and ViewModels to get the current UID.
     *
     * @return FirebaseUser or null
     */
    public FirebaseUser getCurrentUser() {
        return auth.getCurrentUser();
    }

    /**
     * Returns true if a user is currently signed in via Firebase Auth.
     * Used by MainActivity to decide the launch destination.
     *
     * @return true if logged in, false otherwise
     */
    public boolean isLoggedIn() {
        return auth.getCurrentUser() != null;
    }

    // ── Read: User Profile ────────────────────────────────────

    /**
     * Returns real-time data for the user's Firestore profile document.
     *
     * Uses a snapshot listener — the LiveData updates automatically if
     * the user's name or role is changed (e.g., by an admin).
     *
     * Typically called once per session in ProfileFragment and AuthViewModel.
     *
     * @param uid Firebase Auth UID of the user to load
     * @return LiveData<User> auto-updating user profile
     */
    public LiveData<User> getUserProfile(String uid) {
        // Remove stale listener before registering a new one
        if (userProfileListener != null) {
            userProfileListener.remove();
        }

        isLoading.postValue(true);

        try {
            userProfileListener = db.collection(COLLECTION_USERS)
                    .document(uid)
                    .addSnapshotListener((doc, error) -> {
                        isLoading.postValue(false);

                        if (error != null) {
                            Log.e(TAG, "getUserProfile error for uid=" + uid, error);
                            errorMessage.postValue("Failed to load profile: " + error.getMessage());
                            return;
                        }

                        if (doc != null && doc.exists()) {
                            try {
                                User user = doc.toObject(User.class);
                                userProfileLiveData.postValue(user);
                            } catch (Exception e) {
                                Log.e(TAG, "Error parsing user document", e);
                                errorMessage.postValue("Error loading profile data.");
                            }
                        } else {
                            // Document doesn't exist — user may have been deleted
                            Log.w(TAG, "User document not found for uid=" + uid);
                            userProfileLiveData.postValue(null);
                        }
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error setting up profile listener: " + e.getMessage());
        }

        return userProfileLiveData;
    }

    // ── Write: Update Profile ─────────────────────────────────

    /**
     * Updates the user's display name in both:
     *   1. Firebase Auth (updateProfile) — affects FirebaseUser.getDisplayName()
     *   2. Firestore "users/{uid}" — updates the "name" field
     *
     * Only the name field is updated — email and role are immutable after registration.
     *
     * @param uid      Firebase Auth UID of the user
     * @param newName  New display name to set
     * @param callback Called on success or failure of the Firestore update
     */
    public void updateUserProfile(String uid, String newName,
                                  OnCompleteListener<Void> callback) {
        isLoading.postValue(true);

        try {
            // Update Firebase Auth display name
            FirebaseUser firebaseUser = auth.getCurrentUser();
            if (firebaseUser != null) {
                UserProfileChangeRequest profileUpdate =
                        new UserProfileChangeRequest.Builder()
                                .setDisplayName(newName)
                                .build();
                firebaseUser.updateProfile(profileUpdate);
            }

            // Update Firestore user document's "name" field
            db.collection(COLLECTION_USERS)
                    .document(uid)
                    .update("name", newName)
                    .addOnCompleteListener(task -> {
                        isLoading.postValue(false);
                        if (!task.isSuccessful() && task.getException() != null) {
                            Log.e(TAG, "Failed to update user name in Firestore",
                                    task.getException());
                            errorMessage.postValue("Failed to update name: "
                                    + task.getException().getMessage());
                        }
                        if (callback != null) callback.onComplete(task);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error updating profile: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    // ── Listener Cleanup ──────────────────────────────────────

    /**
     * Removes the active Firestore user profile snapshot listener.
     * MUST be called from AuthViewModel.onCleared() to prevent memory leaks.
     * Also called on logout to stop receiving updates for the signed-out user.
     */
    public void removeListeners() {
        if (userProfileListener != null) {
            userProfileListener.remove();
            userProfileListener = null;
        }
    }

    // ── Private Utility ───────────────────────────────────────

    /**
     * Wraps an exception in a failed Task and notifies the callback.
     * Used when we catch an exception before a Firebase operation starts.
     */
    private void notifyFailure(OnCompleteListener<Void> callback, Exception e) {
        if (callback != null) {
            Exception safeException = (e != null) ? e : new Exception("Unknown error occurred.");
            Tasks.forException(safeException)
                    .addOnCompleteListener(callback);
        }
    }
}
