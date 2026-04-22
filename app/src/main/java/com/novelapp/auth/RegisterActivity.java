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
import com.novelapp.databinding.ActivityRegisterBinding;
import com.novelapp.model.User;
import com.novelapp.viewmodel.AuthViewModel;

/**
 * RegisterActivity.java — New user registration screen.
 *
 * Fields:
 *   - Full Name   (TextInputLayout)
 *   - Email       (TextInputLayout, email format)
 *   - Password    (TextInputLayout, min 6 chars, show/hide toggle)
 *   - Confirm Password (TextInputLayout, must match password)
 *   - Role        (RadioGroup: Reader | Author)
 *
 * Flow:
 *   1. User fills all fields and selects a role
 *   2. Client-side validation
 *   3. AuthViewModel.register() → Firebase Auth createUser + Firestore profile
 *   4. On success: route to ReaderHostActivity or AuthorHostActivity
 *   5. finishAffinity() — clears entire back stack (no back to login or register)
 *
 * String resource keys used (add to res/values/strings.xml):
 *   hint_full_name, hint_email, hint_password, hint_confirm_password,
 *   label_role_reader, label_role_author, btn_create_account, tv_have_account,
 *   error_empty_name, error_empty_email, error_invalid_email,
 *   error_empty_password, error_password_too_short,
 *   error_passwords_no_match, error_select_role
 */
public class RegisterActivity extends AppCompatActivity {

    private ActivityRegisterBinding binding;
    private AuthViewModel authViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        setupObservers();
        setupClickListeners();
    }

    // ── Observers ─────────────────────────────────────────────

    /**
     * Observes isLoading and errorMessage from AuthViewModel.
     * isLoading → shows/hides ProgressBar, disables/enables Create Account button.
     * errorMessage → Snackbar (e.g., "Email already in use").
     */
    private void setupObservers() {
        authViewModel.getIsLoading().observe(this, isLoading -> {
            binding.progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
            binding.btnCreateAccount.setEnabled(!isLoading);
            binding.btnCreateAccount.setAlpha(isLoading ? 0.7f : 1.0f);
        });

        authViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                Snackbar.make(binding.getRoot(), error, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    // ── Click Listeners ───────────────────────────────────────

    private void setupClickListeners() {
        // Create Account button
        binding.btnCreateAccount.setOnClickListener(v -> {
            if (validateInputs()) {
                performRegistration();
            }
        });

        // "Already have an account? Login" → back to LoginActivity
        binding.tvLoginLink.setOnClickListener(v -> {
            // finish() navigates back to LoginActivity (natural back-stack behavior)
            finish();
        });
    }

    // ── Input Validation ──────────────────────────────────────

    /**
     * Validates all registration fields:
     *   - Full Name: not empty
     *   - Email: not empty + valid format
     *   - Password: not empty + min 6 characters
     *   - Confirm Password: matches password
     *   - Role: one of Reader / Author must be selected
     *
     * @return true if all inputs pass validation
     */
    private boolean validateInputs() {
        boolean isValid = true;

        String name            = getTextFrom(binding.etName);
        String email           = getTextFrom(binding.etEmail);
        String password        = binding.etPassword.getText() != null
                                    ? binding.etPassword.getText().toString() : "";
        String confirmPassword = binding.etConfirmPassword.getText() != null
                                    ? binding.etConfirmPassword.getText().toString() : "";

        // ── Name ──────────────────────────────────────────────
        if (TextUtils.isEmpty(name)) {
            binding.tilName.setError(getString(com.novelapp.R.string.error_empty_name));
            isValid = false;
        } else {
            clearError(binding.tilName);
        }

        // ── Email ─────────────────────────────────────────────
        if (TextUtils.isEmpty(email)) {
            binding.tilEmail.setError(getString(com.novelapp.R.string.error_empty_email));
            isValid = false;
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError(getString(com.novelapp.R.string.error_invalid_email));
            isValid = false;
        } else {
            clearError(binding.tilEmail);
        }

        // ── Password ──────────────────────────────────────────
        if (TextUtils.isEmpty(password)) {
            binding.tilPassword.setError(getString(com.novelapp.R.string.error_empty_password));
            isValid = false;
        } else if (password.length() < 6) {
            binding.tilPassword.setError(getString(com.novelapp.R.string.error_password_too_short));
            isValid = false;
        } else {
            clearError(binding.tilPassword);
        }

        // ── Confirm Password ──────────────────────────────────
        if (TextUtils.isEmpty(confirmPassword)) {
            binding.tilConfirmPassword.setError(getString(com.novelapp.R.string.error_empty_password));
            isValid = false;
        } else if (!password.equals(confirmPassword)) {
            binding.tilConfirmPassword.setError(getString(com.novelapp.R.string.error_passwords_no_match));
            isValid = false;
        } else {
            clearError(binding.tilConfirmPassword);
        }

        // ── Role ──────────────────────────────────────────────
        if (binding.rgRole.getCheckedRadioButtonId() == -1) {
            // No role selected — show a Snackbar (RadioGroup has no inline error)
            Snackbar.make(binding.getRoot(),
                    getString(com.novelapp.R.string.error_select_role),
                    Snackbar.LENGTH_SHORT).show();
            isValid = false;
        }

        return isValid;
    }

    // ── Registration Logic ────────────────────────────────────

    /**
     * Determines the selected role and calls AuthViewModel.register().
     * On success: routes to the appropriate host activity and clears back stack.
     */
    private void performRegistration() {
        String name     = getTextFrom(binding.etName);
        String email    = getTextFrom(binding.etEmail);
        String password = binding.etPassword.getText().toString();
        String role     = resolveSelectedRole();

        authViewModel.register(name, email, password, role, task -> {
            if (task.isSuccessful()) {
                // Registration and Firestore profile save succeeded
                routeByRole(role);
            }
            // Failures posted to errorMessage LiveData → shown as Snackbar
        });
    }

    /**
     * Resolves which role RadioButton is selected.
     *
     * @return User.ROLE_AUTHOR if Author is selected, User.ROLE_READER otherwise
     */
    private String resolveSelectedRole() {
        int selectedId = binding.rgRole.getCheckedRadioButtonId();
        return (selectedId == binding.rbAuthor.getId())
                ? User.ROLE_AUTHOR
                : User.ROLE_READER;
    }

    /**
     * Routes the newly registered user to the correct host activity.
     * Calls finishAffinity() to clear the entire back stack
     * (LoginActivity + RegisterActivity both removed).
     *
     * @param role User.ROLE_READER or User.ROLE_AUTHOR
     */
    private void routeByRole(String role) {
        Intent intent = User.ROLE_AUTHOR.equals(role)
                ? new Intent(this, AuthorHostActivity.class)
                : new Intent(this, ReaderHostActivity.class);

        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        // Clear entire back stack — user cannot navigate back to register/login
        finishAffinity();
    }

    // ── Utility Helpers ───────────────────────────────────────

    /** Safely extracts trimmed text from a TextInputEditText. */
    private String getTextFrom(com.google.android.material.textfield.TextInputEditText editText) {
        return editText.getText() != null ? editText.getText().toString().trim() : "";
    }

    /** Clears any error state on a TextInputLayout. */
    private void clearError(com.google.android.material.textfield.TextInputLayout til) {
        til.setError(null);
        til.setErrorEnabled(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
