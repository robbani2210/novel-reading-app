package com.novelapp;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.novelapp.auth.LoginActivity;
import com.novelapp.databinding.ActivityMainBinding;
import com.novelapp.model.User;
import com.novelapp.viewmodel.AuthViewModel;

/**
 * MainActivity.java — App entry point / splash router.
 *
 * No persistent UI — this screen exists solely to:
 *   1. Show a branded splash screen (logo + app name + ProgressBar)
 *   2. Check Firebase Auth state via AuthViewModel.isLoggedIn()
 *   3. If NOT logged in  → redirect to LoginActivity
 *   4. If logged in      → fetch user role from Firestore:
 *        · READER → ReaderHostActivity  (BottomNav: Home, Browse, Bookmarks, Profile)
 *        · AUTHOR → AuthorHostActivity  (BottomNav: Dashboard, Upload, Profile)
 *   5. Call finish() after redirect — prevents back-navigation to this screen
 *
 * This screen is always removed from the back stack after redirect.
 */
public class MainActivity extends AppCompatActivity {

    // ViewBinding — eliminates all findViewById() calls
    private ActivityMainBinding binding;
    private AuthViewModel authViewModel;

    // Guard flag — prevents double-routing if LiveData emits multiple times
    private boolean hasRouted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Inflate layout via ViewBinding
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Initialize ViewModel (scoped to this Activity)
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        // Show loading indicator while checking auth state
        binding.progressBar.setVisibility(View.VISIBLE);

        checkAuthAndRoute();
    }

    /**
     * Checks Firebase Auth state and routes the user appropriately.
     *
     * Fast path: if not logged in, redirect to LoginActivity immediately
     * (no Firestore call needed — Firebase Auth is cached locally).
     *
     * Slow path: if logged in, observe Firestore user profile to get the role,
     * then route to the correct host activity.
     */
    private void checkAuthAndRoute() {
        if (!authViewModel.isLoggedIn()) {
            // User is not authenticated — go to login screen
            navigateToLogin();
            return;
        }

        // User is authenticated — fetch Firestore profile to determine role
        String uid = authViewModel.getCurrentUserId();

        if (uid.isEmpty()) {
            // Edge case: Firebase Auth session present but no UID (shouldn't happen)
            navigateToLogin();
            return;
        }

        // Observe user profile LiveData — routes as soon as the role is available
        authViewModel.getUserProfile(uid).observe(this, user -> {
            if (hasRouted) return; // Prevent double-routing on repeated emissions

            if (user != null) {
                hasRouted = true;
                routeByRole(user.getRole());
            }
            // If user is null, keep showing the loading spinner until Firestore responds.
            // A timeout/error handling could be added here for production robustness.
        });
    }

    /**
     * Routes the authenticated user to the correct host activity based on their role.
     *
     * @param role User.ROLE_READER or User.ROLE_AUTHOR
     */
    private void routeByRole(String role) {
        Intent intent;

        if (User.ROLE_AUTHOR.equals(role)) {
            // Authors manage their novels from the Author host activity
            intent = new Intent(this, AuthorHostActivity.class);
        } else {
            // Readers (default) browse and read novels
            intent = new Intent(this, ReaderHostActivity.class);
        }

        startActivity(intent);
        // Remove MainActivity from the back stack — user cannot back-navigate here
        finish();
    }

    /**
     * Navigates to the login screen and removes this activity from the back stack.
     */
    private void navigateToLogin() {
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Release ViewBinding reference to prevent memory leaks
        binding = null;
    }
}
