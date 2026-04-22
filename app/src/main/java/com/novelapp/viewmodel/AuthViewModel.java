package com.novelapp.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.firebase.auth.FirebaseUser;
import com.novelapp.repository.UserRepository;

/**
 * AuthViewModel.java — MVVM bridge between auth/profile UI and UserRepository.
 *
 * Responsibilities:
 *   - Exposes LiveData from UserRepository (user profile, error, loading)
 *   - Routes all auth operations (register, login, logout) to UserRepository
 *   - Provides helper methods: getCurrentUser(), isLoggedIn(), getCurrentUserId()
 *   - Derives getCurrentUserRole() from the user profile LiveData via Transformations
 *   - Survives configuration changes (screen rotation) without losing auth state
 *
 * Lifecycle: Shared across Fragments within the same Activity using:
 *   AuthViewModel vm = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);
 *
 * onCleared() removes the Firestore profile snapshot listener to prevent leaks.
 */
public class AuthViewModel extends AndroidViewModel {

    // ── Dependency ────────────────────────────────────────────
    private final UserRepository userRepository;

    // ── Constructor ───────────────────────────────────────────

    /**
     * Called by ViewModelProvider. Application context used to
     * initialize dependencies without leaking Activity context.
     *
     * @param application The Application instance (from AndroidViewModel)
     */
    public AuthViewModel(@NonNull Application application) {
        super(application);
        userRepository = UserRepository.getInstance();
    }

    // ── LiveData: User Profile ────────────────────────────────

    /**
     * Real-time Firestore profile for a given user UID.
     *
     * Typically called once after login with the current user's UID:
     *   vm.getUserProfile(vm.getCurrentUserId()).observe(this, user -> { ... });
     *
     * Used by:
     *   - ProfileFragment — display name, email, role, bookmark count
     *   - AuthorDashboardFragment — verify author role before showing dashboard
     *
     * @param uid Firebase Auth UID
     * @return LiveData<User> auto-updating user profile (null if not found)
     */
    public LiveData<com.novelapp.model.User> getUserProfile(String uid) {
        return userRepository.getUserProfile(uid);
    }

    // ── LiveData: Error & Loading ─────────────────────────────

    /**
     * Error messages from Firebase Auth and Firestore profile operations.
     * Observed by LoginActivity / RegisterActivity to show error text.
     *
     * @return LiveData<String> error message (null when no error)
     */
    public LiveData<String> getErrorMessage() {
        return userRepository.errorMessage;
    }

    /**
     * Loading state — true while a Firebase Auth or Firestore operation is in progress.
     * Observed by UI to show ProgressBar and disable the submit button.
     *
     * @return LiveData<Boolean> true = loading, false = done
     */
    public LiveData<Boolean> getIsLoading() {
        return userRepository.isLoading;
    }

    // ── Actions: Authentication ───────────────────────────────

    /**
     * Registers a new user via Firebase Auth, then saves their profile to Firestore.
     *
     * Two-step:
     *   1. createUserWithEmailAndPassword → sets Firebase Auth display name
     *   2. Writes User document to Firestore "users/{uid}"
     *
     * On success: callback.onComplete(task) with task.isSuccessful() == true.
     * On failure: errorMessage LiveData is updated AND callback is called with failure.
     *
     * @param name     Display name
     * @param email    Email address
     * @param password Password (min 6 characters)
     * @param role     User.ROLE_READER or User.ROLE_AUTHOR
     * @param callback Called on success or failure
     */
    public void register(String name, String email, String password,
                         String role, OnCompleteListener<Void> callback) {
        userRepository.registerUser(name, email, password, role, callback);
    }

    /**
     * Signs in an existing user with email and password.
     *
     * On success: Firebase Auth state is persisted across app restarts.
     * MainActivity checks isLoggedIn() at launch to skip the login screen.
     *
     * @param email    Registered email
     * @param password Account password
     * @param callback Called on success or failure
     */
    public void login(String email, String password,
                      OnCompleteListener<Void> callback) {
        userRepository.loginUser(email, password, callback);
    }

    /**
     * Signs the current user out of Firebase Auth.
     * Clears the persisted auth token. Removes Firestore profile listener.
     * Called from ProfileFragment's "Sign Out" button.
     */
    public void logout() {
        userRepository.logoutUser();
    }

    // ── Actions: Profile Update ───────────────────────────────

    /**
     * Updates the user's display name in Firebase Auth and Firestore.
     * Called from ProfileFragment's edit name flow.
     *
     * @param uid      Firebase Auth UID
     * @param name     New display name
     * @param callback Called on success or failure
     */
    public void updateProfile(String uid, String name,
                              OnCompleteListener<Void> callback) {
        userRepository.updateUserProfile(uid, name, callback);
    }

    // ── Helpers: Current User ─────────────────────────────────

    /**
     * Returns the currently signed-in FirebaseUser, or null if not logged in.
     * Used by Activities to get the UID for loading data and personalization.
     *
     * @return FirebaseUser or null
     */
    public FirebaseUser getCurrentUser() {
        return userRepository.getCurrentUser();
    }

    /**
     * Returns true if a user is currently signed in via Firebase Auth.
     * Used by MainActivity to decide whether to show LoginActivity or the host activity.
     *
     * @return true if logged in, false otherwise
     */
    public boolean isLoggedIn() {
        return userRepository.isLoggedIn();
    }

    /**
     * Returns the UID of the currently signed-in user.
     * Returns an empty string if no user is logged in (avoids null checks at call sites).
     *
     * Usage:
     *   String uid = vm.getCurrentUserId();
     *   if (!uid.isEmpty()) { vm.getUserProfile(uid).observe(...); }
     *
     * @return UID string, or "" if not logged in
     */
    public String getCurrentUserId() {
        FirebaseUser user = userRepository.getCurrentUser();
        return (user != null) ? user.getUid() : "";
    }

    /**
     * Returns the role of the currently signed-in user as a LiveData<String>.
     *
     * Derived from getUserProfile() using Transformations.map():
     *   - Returns "READER", "AUTHOR", or null (if profile not yet loaded)
     *   - Automatically updates if the profile document changes in Firestore
     *
     * Usage (in Activity/Fragment):
     *   vm.getCurrentUserRole().observe(this, role -> {
     *       if (User.ROLE_AUTHOR.equals(role)) {
     *           // Show author UI
     *       }
     *   });
     *
     * @return LiveData<String> user role (User.ROLE_READER / User.ROLE_AUTHOR / null)
     */
    public LiveData<String> getCurrentUserRole() {
        String uid = getCurrentUserId();

        // If no user is logged in, return a LiveData that immediately emits null
        if (uid.isEmpty()) {
            androidx.lifecycle.MutableLiveData<String> nullRole =
                    new androidx.lifecycle.MutableLiveData<>();
            nullRole.setValue(null);
            return nullRole;
        }

        // Map the User profile LiveData to just the role string
        // Transformations.map() is lifecycle-aware — no memory leak
        return Transformations.map(
                userRepository.getUserProfile(uid),
                user -> user != null ? user.getRole() : null
        );
    }

    // ── Lifecycle ─────────────────────────────────────────────

    /**
     * Called when the ViewModel is about to be destroyed.
     *
     * Cleanup:
     *   - Removes the Firestore user profile snapshot listener
     *     to prevent memory leaks and unnecessary reads after logout.
     */
    @Override
    protected void onCleared() {
        super.onCleared();
        userRepository.removeListeners();
    }
}
