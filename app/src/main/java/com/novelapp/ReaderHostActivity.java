package com.novelapp;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.novelapp.databinding.ActivityReaderHostBinding;
import com.novelapp.reader.BookmarkFragment;
import com.novelapp.reader.BrowseFragment;
import com.novelapp.reader.HomeFragment;
import com.novelapp.shared.ProfileFragment;
import com.novelapp.viewmodel.AuthViewModel;
import com.novelapp.viewmodel.NovelViewModel;

/**
 * ReaderHostActivity.java — Host activity for the Reader role.
 *
 * Contains a BottomNavigationView with 4 tabs:
 *   · Home      (R.id.nav_home)       → HomeFragment
 *   · Browse    (R.id.nav_browse)     → BrowseFragment
 *   · Bookmarks (R.id.nav_bookmarks)  → BookmarkFragment
 *   · Profile   (R.id.nav_profile)    → ProfileFragment
 *
 * ViewModels (NovelViewModel, AuthViewModel) are scoped to THIS activity
 * so all child fragments share the same instances without re-fetching data.
 *
 * Menu resource: res/menu/nav_reader.xml
 */
public class ReaderHostActivity extends AppCompatActivity {

    private ActivityReaderHostBinding binding;

    // ViewModels instantiated here so all fragments share them
    private NovelViewModel novelViewModel;
    private AuthViewModel  authViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReaderHostBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Initialize shared ViewModels (scoped to this Activity)
        novelViewModel = new ViewModelProvider(this).get(NovelViewModel.class);
        authViewModel  = new ViewModelProvider(this).get(AuthViewModel.class);

        setupBottomNavigation();

        // Load Home fragment by default on launch
        if (savedInstanceState == null) {
            loadFragment(new HomeFragment());
        }
    }

    // ── Bottom Navigation ─────────────────────────────────────

    private void setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener(item -> {
            Fragment fragment;
            int itemId = item.getItemId();

            if (itemId == R.id.nav_home) {
                fragment = new HomeFragment();
            } else if (itemId == R.id.nav_browse) {
                fragment = new BrowseFragment();
            } else if (itemId == R.id.nav_bookmarks) {
                fragment = new BookmarkFragment();
            } else if (itemId == R.id.nav_profile) {
                fragment = new ProfileFragment();
            } else {
                return false;
            }

            loadFragment(fragment);
            return true;
        });
    }

    /**
     * Replaces the current fragment in the container.
     * Uses replace() so memory is freed when switching tabs.
     */
    private void loadFragment(Fragment fragment) {
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragment_container, fragment)
                .commit();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
