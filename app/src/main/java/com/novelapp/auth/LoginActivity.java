package com.novelapp.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.snackbar.Snackbar;
import com.novelapp.AuthorHostActivity;
import com.novelapp.ReaderHostActivity;
import com.novelapp.databinding.ActivityLoginBinding;
import com.novelapp.model.User;
import com.novelapp.viewmodel.AuthViewModel;

/**
 * LoginActivity.java — Email/Password sign-in screen.
 *
 * Flow:
 *   1. User enters email + password
 *   2. Client-side validation (non-empty, email format, min 6-char password)
 *   3. AuthViewModel.login() → Firebase Auth signInWithEmailAndPassword
 *   4. On success: fetch Firestore profile → route by role → finish()
 *   5. Errors broadcast via errorMessage LiveData → shown as Snackbar
 *   6. isLoading LiveData → drives ProgressBar + button disable state
 *
 * String resource keys used (add to res/values/strings.xml):
 *   app_name, hint_email, hint_password, btn_login,
 *   tv_no_account, error_empty_email, error_invalid_email,
 *   error_empty_password, error_password_too_short
 */
public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private AuthViewModel authViewModel;

    // Guard flag — prevents double-routing if profile LiveData emits multiple times
    private boolean hasRouted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Inflate layout via ViewBinding
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // ViewModel scoped to this Activity
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        setupObservers();
        setupClickListeners();
    }

    // ── Observers ─────────────────────────────────────────────

    /**
     * Observes isLoading and errorMessage from AuthViewModel.
     * isLoading → shows/hides ProgressBar and disables/enables login button.
     * errorMessage → displays a Snackbar with the error text.
     */
    private void setupObservers() {
        // Loading state — drives ProgressBar + button enabled state
        authViewModel.getIsLoading().observe(this, isLoading -> {
            binding.progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
            binding.btnLogin.setEnabled(!isLoading);
            // Dim the button slightly when loading for visual feedback
            binding.btnLogin.setAlpha(isLoading ? 0.7f : 1.0f);
        });

        // Error messages — shown as a persistent Snackbar (LENGTH_LONG)
        authViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                Snackbar.make(binding.getRoot(), error, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    // ── Click Listeners ───────────────────────────────────────

    private void setupClickListeners() {
        // Login button — validates then submits
        binding.btnLogin.setOnClickListener(v -> {
            if (validateInputs()) {
                performLogin();
            }
        });

        // "Don't have an account? Register" link — opens RegisterActivity
        binding.tvRegisterLink.setOnClickListener(v -> {
            startActivity(new Intent(this, RegisterActivity.class));
            // Don't finish — user can back-navigate to login
        });
    }

    // ── Input Validation ──────────────────────────────────────

    /**
     * Validates email and password fields.
     * Sets inline error messages on TextInputLayout when invalid.
     *
     * @return true if all inputs are valid, false otherwise
     */
    private boolean validateInputs() {
        boolean isValid = true;

        String email    = binding.etEmail.getText() != null
                ? binding.etEmail.getText().toString().trim() : "";
        String password = binding.etPassword.getText() != null
                ? binding.etPassword.getText().toString() : "";

        // ── Email Validation ──────────────────────────────────
        if (TextUtils.isEmpty(email)) {
            binding.tilEmail.setError(getString(com.novelapp.R.string.error_empty_email));
            isValid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError(getString(com.novelapp.R.string.error_invalid_email));
            isValid = false;
        } else {
            binding.tilEmail.setError(null); // Clear any previous error
            binding.tilEmail.setErrorEnabled(false);
        }

        // ── Password Validation ───────────────────────────────
        if (TextUtils.isEmpty(password)) {
            binding.tilPassword.setError(getString(com.novelapp.R.string.error_empty_password));
            isValid = false;
        } else if (password.length() < 6) {
            binding.tilPassword.setError(getString(com.novelapp.R.string.error_password_too_short));
            isValid = false;
        } else {
            binding.tilPassword.setError(null);
            binding.tilPassword.setErrorEnabled(false);
        }

        return isValid;
    }

    // ── Login Logic ───────────────────────────────────────────

    /**
     * Calls AuthViewModel.login() with trimmed email and raw password.
     * On success: fetches the Firestore user profile and routes by role.
     * On failure: errorMessage LiveData handles the error display.
     */
    private void performLogin() {
        String email    = binding.etEmail.getText().toString().trim();
        String password = binding.etPassword.getText().toString();

        authViewModel.login(email, password, task -> {
            if (task.isSuccessful()) {
                // Login succeeded — fetch Firestore profile to determine role
                fetchProfileAndRoute();
            }
            // Failures are automatically posted to errorMessage LiveData
            // by UserRepository and shown via the observer above
        });
    }

    /**
     * Fetches the authenticated user's Firestore profile and routes to the
     * correct host activity based on their role (READER or AUTHOR).
     * Called on the main thread (Firebase callbacks run on main thread by default).
     */
    private void fetchProfileAndRoute() {
        String uid = authViewModel.getCurrentUserId();

        authViewModel.getUserProfile(uid).observe(this, user -> {
            if (hasRouted) return;

            if (user != null) {
                hasRouted = true;
                routeByRole(user.getRole());
            }
        });
    }

    /**
     * Starts the appropriate host activity and removes this activity
     * from the back stack so the user cannot navigate back to login.
     *
     * @param role User.ROLE_READER or User.ROLE_AUTHOR
     */
    private void routeByRole(String role) {
        Intent intent = User.ROLE_AUTHOR.equals(role)
                ? new Intent(this, AuthorHostActivity.class)
                : new Intent(this, ReaderHostActivity.class);

        // Clear back stack — LoginActivity should not be reachable after login
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    public void onBackPressed() {
        // Standard back press on login screen — closes the app
        super.onBackPressed();
        finishAffinity();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
