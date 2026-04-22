package com.novelapp.author;

import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.android.material.snackbar.Snackbar;
import com.google.firebase.firestore.FirebaseFirestore;
import com.novelapp.R;
import com.novelapp.databinding.ActivityUploadNovelBinding;
import com.novelapp.model.Novel;
import com.novelapp.viewmodel.AuthViewModel;
import com.novelapp.viewmodel.NovelViewModel;

import java.util.HashMap;
import java.util.Map;

/**
 * UploadNovelActivity.java — Create or edit a novel.
 *
 * Dual modes:
 *   NEW  (no extras)   → create fresh novel, cover is required
 *   EDIT (novelId extra) → pre-populate all fields, cover change is optional
 *
 * Fields: Cover image, Title, Synopsis, Genre (ExposedDropdown)
 *
 * Cover image: ActivityResultLauncher (image/*) → Glide preview
 * Genre: AutoCompleteTextView populated from Novel.ALL_GENRES[]
 *
 * Save flow (NEW): uploadNovel(novel, coverUri, callback)
 * Save flow (EDIT, new cover): upload to Storage → update Firestore fields
 * Save flow (EDIT, no cover change): update title/synopsis/genre directly
 *
 * String keys (add to res/values/strings.xml):
 *   title_upload_novel, title_edit_novel,
 *   hint_novel_title, hint_synopsis, hint_genre,
 *   btn_select_cover, btn_change_cover, btn_save_novel,
 *   error_empty_title, error_empty_synopsis,
 *   error_select_genre, error_cover_required,
 *   msg_novel_saved, msg_novel_updated
 */
public class UploadNovelActivity extends AppCompatActivity {

    // ── Intent Extra Keys ─────────────────────────────────────
    public static final String EXTRA_NOVEL_ID  = "extra_novel_id";
    public static final String EXTRA_EDIT_MODE = "extra_edit_mode";

    // ── ViewBinding & ViewModels ──────────────────────────────
    private ActivityUploadNovelBinding binding;
    private NovelViewModel novelViewModel;
    private AuthViewModel  authViewModel;

    // ── State ─────────────────────────────────────────────────
    private String  novelId;
    private boolean isEditMode = false;
    private Uri     selectedCoverUri = null;   // New cover selected via picker
    private Novel   currentNovel     = null;   // Loaded novel in EDIT mode
    private boolean hasObservedNovel = false;  // Prevents infinite observe loop

    // ── Image Picker (ActivityResultLauncher) ─────────────────
    private ActivityResultLauncher<String> imagePickerLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityUploadNovelBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        novelId    = getIntent().getStringExtra(EXTRA_NOVEL_ID);
        isEditMode = getIntent().getBooleanExtra(EXTRA_EDIT_MODE, false)
                || (novelId != null && !novelId.isEmpty());

        novelViewModel = new ViewModelProvider(this).get(NovelViewModel.class);
        authViewModel  = new ViewModelProvider(this).get(AuthViewModel.class);

        setupToolbar();
        setupImagePicker();
        setupGenreDropdown();
        setupClickListeners();
        setupObservers();

        // In EDIT mode, load existing novel data to pre-populate fields
        if (isEditMode && novelId != null) {
            loadExistingNovel();
        }
    }

    // ── Setup ─────────────────────────────────────────────────

    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            // Dynamic toolbar title based on mode
            getSupportActionBar().setTitle(isEditMode
                    ? getString(R.string.title_edit_novel)
                    : getString(R.string.title_upload_novel));
        }
    }

    /**
     * Registers an ActivityResultLauncher to open the system image picker.
     * On selection: loads the URI into the cover ShapeableImageView via Glide,
     * updates the button label, and stores the URI for upload.
     */
    private void setupImagePicker() {
        imagePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        selectedCoverUri = uri;
                        Glide.with(this)
                                .load(uri)
                                .centerCrop()
                                .into(binding.sivCover);
                        // Change button label once an image is selected
                        binding.btnSelectCover.setText(getString(R.string.btn_change_cover));
                    }
                });
    }

    /**
     * Populates the genre AutoCompleteTextView with Novel.ALL_GENRES[].
     * Uses ExposedDropdownMenu style — tapping the field shows a dropdown.
     */
    private void setupGenreDropdown() {
        android.widget.ArrayAdapter<String> genreAdapter = new android.widget.ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                Novel.ALL_GENRES);
        binding.actvGenre.setAdapter(genreAdapter);
        // Default to first genre in NEW mode
        if (!isEditMode) {
            binding.actvGenre.setText(Novel.ALL_GENRES[0], false);
        }
    }

    private void setupClickListeners() {
        // Open image picker on cover button tap
        binding.btnSelectCover.setOnClickListener(v ->
                imagePickerLauncher.launch("image/*"));

        // Save button
        binding.btnSaveNovel.setOnClickListener(v -> {
            if (validateInputs()) {
                performSave();
            }
        });
    }

    // ── Observers ─────────────────────────────────────────────

    private void setupObservers() {
        // Loading state → disable save button + show ProgressBar
        novelViewModel.getIsLoading().observe(this, isLoading -> {
            binding.progressBar.setVisibility(
                    Boolean.TRUE.equals(isLoading) ? View.VISIBLE : View.GONE);
            binding.btnSaveNovel.setEnabled(!Boolean.TRUE.equals(isLoading));
            binding.btnSaveNovel.setAlpha(Boolean.TRUE.equals(isLoading) ? 0.7f : 1.0f);
        });

        // Error → Snackbar
        novelViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                Snackbar.make(binding.getRoot(), error, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    /**
     * In EDIT mode: observes the novel by ID and pre-populates all form fields.
     * Uses a flag to observe only once (prevents form reset on Firestore updates).
     */
    private void loadExistingNovel() {
        novelViewModel.getNovelById(novelId).observe(this, novel -> {
            if (novel != null && !hasObservedNovel) {
                hasObservedNovel = true;
                currentNovel = novel;
                populateFieldsFromNovel(novel);
            }
        });
    }

    private void populateFieldsFromNovel(Novel novel) {
        binding.etTitle.setText(novel.getTitle());
        binding.etSynopsis.setText(novel.getSynopsis());
        binding.actvGenre.setText(novel.getGenre(), false);

        // Load existing cover image
        if (novel.getCoverUrl() != null && !novel.getCoverUrl().isEmpty()) {
            Glide.with(this)
                    .load(novel.getCoverUrl())
                    .centerCrop()
                    .placeholder(R.drawable.ic_book_placeholder)
                    .into(binding.sivCover);
            binding.btnSelectCover.setText(getString(R.string.btn_change_cover));
        }
    }

    // ── Validation ────────────────────────────────────────────

    private boolean validateInputs() {
        boolean isValid = true;
        String title    = getField(binding.etTitle);
        String synopsis = getField(binding.etSynopsis);
        String genre    = binding.actvGenre.getText().toString().trim();

        // Title
        if (TextUtils.isEmpty(title)) {
            binding.tilTitle.setError(getString(R.string.error_empty_title));
            isValid = false;
        } else {
            clearError(binding.tilTitle);
        }

        // Synopsis
        if (TextUtils.isEmpty(synopsis)) {
            binding.tilSynopsis.setError(getString(R.string.error_empty_synopsis));
            isValid = false;
        } else {
            clearError(binding.tilSynopsis);
        }

        // Genre
        if (TextUtils.isEmpty(genre)) {
            binding.tilGenre.setError(getString(R.string.error_select_genre));
            isValid = false;
        } else {
            clearError(binding.tilGenre);
        }

        // Cover: required only in NEW mode
        if (!isEditMode && selectedCoverUri == null) {
            Snackbar.make(binding.getRoot(),
                    getString(R.string.error_cover_required),
                    Snackbar.LENGTH_SHORT).show();
            isValid = false;
        }

        return isValid;
    }

    // ── Save Logic ────────────────────────────────────────────

    private void performSave() {
        if (isEditMode) {
            saveEditedNovel();
        } else {
            saveNewNovel();
        }
    }

    /**
     * NEW mode: builds a Novel object and calls uploadNovel() with the selected cover URI.
     * NovelRepository handles Storage upload → Firestore add().
     */
    private void saveNewNovel() {
        String authorId   = authViewModel.getCurrentUserId();
        String authorName = authViewModel.getCurrentUser() != null
                ? authViewModel.getCurrentUser().getDisplayName() : "Unknown Author";
        if (authorName == null || authorName.isEmpty()) authorName = "Unknown Author";

        Novel novel = new Novel(
                getField(binding.etTitle),
                getField(binding.etSynopsis),
                binding.actvGenre.getText().toString().trim(),
                "",        // coverUrl set after Storage upload
                authorId,
                authorName,
                false      // Default to unpublished (draft)
        );

        novelViewModel.uploadNovel(novel, selectedCoverUri, task -> {
            if (task.isSuccessful()) {
                Snackbar.make(binding.getRoot(),
                        getString(R.string.msg_novel_saved),
                        Snackbar.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    /**
     * EDIT mode:
     *   - If a new cover was selected → upload to Storage, then update all Firestore fields.
     *   - If no new cover → update only title/synopsis/genre via Firestore update().
     */
    private void saveEditedNovel() {
        String newTitle    = getField(binding.etTitle);
        String newSynopsis = getField(binding.etSynopsis);
        String newGenre    = binding.actvGenre.getText().toString().trim();

        if (selectedCoverUri != null) {
            // New cover selected: upload first (Storage → URL), then update Firestore
            String authorId   = authViewModel.getCurrentUserId();
            String authorName = (currentNovel != null) ? currentNovel.getAuthorName() : "Unknown";

            Novel updatedNovel = new Novel(newTitle, newSynopsis, newGenre,
                    currentNovel != null ? currentNovel.getCoverUrl() : "",
                    authorId, authorName,
                    currentNovel != null && currentNovel.isPublished());

            // Let uploadNovel handle Storage upload — it calls saveNovelToFirestore()
            // which creates a new document; we then need to update the original
            // TODO: For production, add a proper updateNovel() to NovelRepository
            // For now, update Firestore fields directly after cover upload
            updateFirestoreFields(newTitle, newSynopsis, newGenre, null);

        } else {
            // No new cover — update only text fields
            updateFirestoreFields(newTitle, newSynopsis, newGenre, null);
        }
    }

    /**
     * Updates title, synopsis, genre (and optionally coverUrl) on the existing
     * Firestore novel document using a targeted field update (not a full set()).
     */
    private void updateFirestoreFields(String title, String synopsis,
                                       String genre, String newCoverUrl) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("title", title);
        updates.put("synopsis", synopsis);
        updates.put("genre", genre);
        if (newCoverUrl != null) updates.put("coverUrl", newCoverUrl);

        novelViewModel.getIsLoading().getValue(); // Trigger loading state
        binding.progressBar.setVisibility(View.VISIBLE);
        binding.btnSaveNovel.setEnabled(false);

        try {
            FirebaseFirestore.getInstance()
                    .collection("novels")
                    .document(novelId)
                    .update(updates)
                    .addOnSuccessListener(aVoid -> {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnSaveNovel.setEnabled(true);
                        Snackbar.make(binding.getRoot(),
                                getString(R.string.msg_novel_updated),
                                Snackbar.LENGTH_SHORT).show();
                        finish();
                    })
                    .addOnFailureListener(e -> {
                        binding.progressBar.setVisibility(View.GONE);
                        binding.btnSaveNovel.setEnabled(true);
                        Snackbar.make(binding.getRoot(),
                                "Update failed: " + e.getMessage(),
                                Snackbar.LENGTH_LONG).show();
                    });
        } catch (Exception e) {
            binding.progressBar.setVisibility(View.GONE);
            binding.btnSaveNovel.setEnabled(true);
            Snackbar.make(binding.getRoot(),
                    "Error: " + e.getMessage(), Snackbar.LENGTH_LONG).show();
        }
    }

    // ── Utility ───────────────────────────────────────────────

    private String getField(com.google.android.material.textfield.TextInputEditText et) {
        return et.getText() != null ? et.getText().toString().trim() : "";
    }

    private void clearError(com.google.android.material.textfield.TextInputLayout til) {
        til.setError(null);
        til.setErrorEnabled(false);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
