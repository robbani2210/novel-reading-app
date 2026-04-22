package com.novelapp;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.novelapp.author.AuthorDashboardFragment;
import com.novelapp.author.UploadNovelActivity;
import com.novelapp.databinding.ActivityAuthorHostBinding;
import com.novelapp.shared.ProfileFragment;
import com.novelapp.viewmodel.AuthViewModel;
import com.novelapp.viewmodel.NovelViewModel;

import android.content.Intent;

/**
 * AuthorHostActivity.java — Host activity for the Author role.
 *
 * Contains a BottomNavigationView with 3 tabs:
 *   · Dashboard (R.id.nav_dashboard) → AuthorDashboardFragment
 *   · Upload    (R.id.nav_upload)    → UploadNovelActivity (launches as Activity)
 *   · Profile   (R.id.nav_profile)  → ProfileFragment
 *
 * ViewModels scoped here and shared with all child fragments.
 * Menu resource: res/menu/nav_author.xml
 *
 * NOTE: Completed in STEP 8 with full Author UI.
 */
public class AuthorHostActivity extends AppCompatActivity {

    private ActivityAuthorHostBinding binding;

    private NovelViewModel novelViewModel;
    private AuthViewModel  authViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAuthorHostBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        novelViewModel = new ViewModelProvider(this).get(NovelViewModel.class);
        authViewModel  = new ViewModelProvider(this).get(AuthViewModel.class);

        setupBottomNavigation();

        // Load Author Dashboard by default
        if (savedInstanceState == null) {
            loadFragment(new AuthorDashboardFragment());
        }
    }

    private void setupBottomNavigation() {
        binding.bottomNavigation.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();

            if (itemId == R.id.nav_dashboard) {
                loadFragment(new AuthorDashboardFragment());
                return true;
            } else if (itemId == R.id.nav_upload) {
                // Upload opens as a full Activity (not a fragment)
                startActivity(new Intent(this, UploadNovelActivity.class));
                // Return false so the Upload tab does not stay highlighted
                return false;
            } else if (itemId == R.id.nav_profile) {
                loadFragment(new ProfileFragment());
                return true;
            }
            return false;
        });
    }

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
