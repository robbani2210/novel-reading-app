package com.novelapp.ui.profile;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.shape.MaterialShapeDrawable;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.novelapp.R;
import com.novelapp.auth.LoginActivity;
import com.novelapp.databinding.FragmentProfileBinding;
import com.novelapp.model.User;
import com.novelapp.util.Constants;
import com.novelapp.viewmodel.AuthViewModel;
import com.novelapp.viewmodel.NovelViewModel;

/**
 * ProfileFragment.java — Shared profile screen for both Reader and Author hosts.
 *
 * Layout: fragment_profile.xml.
 *
 * Contents:
 *   - Circular avatar (first letter of name, tinted with colorPrimary)
 *   - Full name, email
 *   - Role badge (Reader / Author chip)
 *   - Stat card:
 *       • READER → "Bookmarks" count via NovelViewModel.getBookmarkCount()
 *       • AUTHOR → "Novels"    count via NovelViewModel.getNovelsByAuthor()
 *   - Dark-mode toggle (MaterialSwitch) — persisted in SharedPreferences
 *     and applied immediately via AppCompatDelegate.setDefaultNightMode().
 *   - Logout button (outlined, colorError) — confirmation dialog, then
 *     redirects to LoginActivity with finishAffinity().
 *
 * String keys (for STEP 10 strings.xml):
 *   label_reader, label_author, label_bookmarks, label_novels,
 *   label_dark_mode, action_logout, title_logout_confirm,
 *   msg_logout_confirm, action_cancel
 */
public class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private AuthViewModel  authViewModel;
    private NovelViewModel novelViewModel;
    private SharedPreferences prefs;

    /** Guard to avoid re-triggering AppCompatDelegate on programmatic switch set. */
    private boolean suppressSwitchListener = false;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        authViewModel  = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);
        novelViewModel = new ViewModelProvider(requireActivity()).get(NovelViewModel.class);

        prefs = requireContext().getSharedPreferences(
                Constants.PREF_NAME, Context.MODE_PRIVATE);

        setupDarkModeSwitch();
        setupLogoutButton();
        observeUserProfile();
    }

    // ── Observers ─────────────────────────────────────────────

    private void observeUserProfile() {
        String uid = authViewModel.getCurrentUserId();
        if (uid == null || uid.isEmpty()) return;

        authViewModel.getUserProfile(uid).observe(getViewLifecycleOwner(), user -> {
            if (user == null) return;
            bindUser(user);
            bindStats(user, uid);
        });
    }

    /** Renders avatar, name, email, role chip. */
    private void bindUser(User user) {
        String name = user.getName() != null && !user.getName().isEmpty()
                ? user.getName() : "User";
        binding.tvName.setText(name);
        binding.tvEmail.setText(user.getEmail() != null ? user.getEmail() : "");

        // Avatar — first letter on a colored circular MaterialShapeDrawable
        binding.tvAvatarLetter.setText(
                String.valueOf(Character.toUpperCase(name.charAt(0))));
        applyAvatarBackground();

        // Role chip
        boolean isAuthor = user.isAuthor();
        binding.chipRole.setText(isAuthor
                ? getString(R.string.label_author)
                : getString(R.string.label_reader));
    }

    /** Shows the correct stat card (Bookmarks for Reader, Novels for Author). */
    private void bindStats(User user, String uid) {
        if (user.isAuthor()) {
            binding.tvStatLabel.setText(getString(R.string.label_novels));
            novelViewModel.getNovelsByAuthor(uid).observe(getViewLifecycleOwner(), novels ->
                    binding.tvStatCount.setText(String.valueOf(novels == null ? 0 : novels.size())));
        } else {
            binding.tvStatLabel.setText(getString(R.string.label_bookmarks));
            novelViewModel.getBookmarkCount(uid).observe(getViewLifecycleOwner(), count ->
                    binding.tvStatCount.setText(String.valueOf(count == null ? 0 : count)));
        }
    }

    /**
     * Builds a circular MaterialShapeDrawable tinted with colorPrimary and
     * assigns it as the avatar FrameLayout's background. Guarantees a perfect
     * circle regardless of density or screen size.
     */
    private void applyAvatarBackground() {
        int bgColor = MaterialColors.getColor(
                binding.avatarContainer,
                com.google.android.material.R.attr.colorPrimary,
                Color.DKGRAY);

        MaterialShapeDrawable bg = new MaterialShapeDrawable(
                ShapeAppearanceModel.builder()
                        .setAllCornerSizes(ShapeAppearanceModel.PILL)
                        .build());
        bg.setTint(bgColor);
        binding.avatarContainer.setBackground(bg);

        int fgColor = MaterialColors.getColor(
                binding.avatarContainer,
                com.google.android.material.R.attr.colorOnPrimary,
                Color.WHITE);
        binding.tvAvatarLetter.setTextColor(fgColor);
    }

    // ── Dark Mode Toggle ───────────────────────────────────────

    /**
     * Reads the saved night-mode preference, syncs the MaterialSwitch, and
     * wires an onChange listener that:
     *   1. Saves the new value to SharedPreferences.
     *   2. Calls AppCompatDelegate.setDefaultNightMode() — Activity recreates
     *      automatically so the entire app refreshes with the new theme.
     */
    private void setupDarkModeSwitch() {
        boolean nightOn = prefs.getBoolean(Constants.PREF_NIGHT_MODE, isSystemInDarkMode());

        // Sync switch state without firing the listener
        suppressSwitchListener = true;
        binding.switchDarkMode.setChecked(nightOn);
        suppressSwitchListener = false;

        binding.switchDarkMode.setOnCheckedChangeListener((btn, isChecked) -> {
            if (suppressSwitchListener) return;
            prefs.edit().putBoolean(Constants.PREF_NIGHT_MODE, isChecked).apply();
            AppCompatDelegate.setDefaultNightMode(isChecked
                    ? AppCompatDelegate.MODE_NIGHT_YES
                    : AppCompatDelegate.MODE_NIGHT_NO);
        });
    }

    private boolean isSystemInDarkMode() {
        int currentMode = getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return currentMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    // ── Logout ────────────────────────────────────────────────

    private void setupLogoutButton() {
        binding.btnLogout.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.title_logout_confirm)
                .setMessage(R.string.msg_logout_confirm)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_logout, (d, w) -> performLogout())
                .show());
    }

    private void performLogout() {
        authViewModel.logout();
        Intent intent = new Intent(requireContext(), LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        if (getActivity() != null) {
            getActivity().finishAffinity();
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
