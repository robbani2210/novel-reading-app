package com.novelapp.author;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.novelapp.R;
import com.novelapp.databinding.ActivityChapterEditorBinding;
import com.novelapp.model.Chapter;
import com.novelapp.reader.NovelDetailActivity;
import com.novelapp.viewmodel.NovelViewModel;

/**
 * ChapterEditorActivity.java — Create or edit a chapter.
 *
 * Dual modes:
 *   NEW  (chapterId null/absent) → create new chapter for the given novel
 *   EDIT (chapterId present)     → pre-populate fields from Firestore
 *
 * Fields:
 *   - Chapter Number (numeric TextInput)
 *   - Chapter Title  (text TextInput)
 *   - Content        (multiline, no max height)
 *
 * Live word count indicator below content field:
 *   "1 234 words · ~6 min read" — updates via TextWatcher
 *
 * "Unsaved changes" AlertDialog when back is pressed with modified content.
 *
 * Validation:
 *   - Chapter number: not empty, positive integer
 *   - Title: not empty
 *   - Content: not empty, min 100 characters
 *
 * String keys (add to res/values/strings.xml):
 *   title_new_chapter, title_edit_chapter,
 *   hint_chapter_number, hint_chapter_title, hint_chapter_content,
 *   label_word_count, error_empty_chapter_number,
 *   error_invalid_chapter_number, error_empty_title,
 *   error_content_too_short, msg_chapter_saved,
 *   title_unsaved_changes, msg_unsaved_changes,
 *   action_leave, action_stay
 */
public class ChapterEditorActivity extends AppCompatActivity {

    private static final int MIN_CONTENT_CHARS = 100;

    // ── ViewBinding & ViewModel ───────────────────────────────
    private ActivityChapterEditorBinding binding;
    private NovelViewModel novelViewModel;

    // ── State ─────────────────────────────────────────────────
    private String  novelId;
    private String  chapterId;
    private boolean isEditMode     = false;
    private boolean contentChanged = false; // Tracks unsaved changes
    private boolean hasLoaded      = false; // Prevents field reset on re-emission

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChapterEditorBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        novelId   = getIntent().getStringExtra(NovelDetailActivity.EXTRA_NOVEL_ID);
        chapterId = getIntent().getStringExtra(NovelDetailActivity.EXTRA_CHAPTER_ID);
        isEditMode = chapterId != null && !chapterId.isEmpty();

        if (novelId == null || novelId.isEmpty()) {
            finish();
            return;
        }

        novelViewModel = new ViewModelProvider(this).get(NovelViewModel.class);

        setupToolbar();
        setupWordCountWatcher();
        setupSaveButton();
        setupObservers();

        if (isEditMode) {
            loadExistingChapter();
        }
    }

    // ── Setup ─────────────────────────────────────────────────

    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(isEditMode
                    ? getString(R.string.title_edit_chapter)
                    : getString(R.string.title_new_chapter));
        }
    }

    /**
     * Attaches a TextWatcher to the content field to update the word count
     * in real time. Also marks contentChanged = true on any text change.
     */
    private void setupWordCountWatcher() {
        binding.etContent.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                contentChanged = true;
                updateWordCount(s.toString());
            }
        });

        // Also track changes in title and chapter number fields
        binding.etChapterTitle.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                contentChanged = true;
            }
        });
    }

    /**
     * Updates the word count display: "X words · ~Y min read".
     * Called on every content text change.
     */
    private void updateWordCount(String text) {
        if (text == null || text.trim().isEmpty()) {
            binding.tvWordCount.setText(getString(R.string.label_word_count, 0, 1));
            return;
        }
        String[] words   = text.trim().split("\\s+");
        int wordCount    = words.length;
        int minuteCount  = Math.max(1, wordCount / 200); // Avg 200 words/min
        binding.tvWordCount.setText(
                getString(R.string.label_word_count, wordCount, minuteCount));
    }

    private void setupSaveButton() {
        binding.btnSaveChapter.setOnClickListener(v -> {
            if (validateInputs()) {
                performSave();
            }
        });
    }

    // ── Observers ─────────────────────────────────────────────

    private void setupObservers() {
        // Loading state → disable save + show ProgressBar
        novelViewModel.getIsLoading().observe(this, isLoading -> {
            binding.progressBar.setVisibility(
                    Boolean.TRUE.equals(isLoading) ? View.VISIBLE : View.GONE);
            binding.btnSaveChapter.setEnabled(!Boolean.TRUE.equals(isLoading));
            binding.btnSaveChapter.setAlpha(Boolean.TRUE.equals(isLoading) ? 0.7f : 1.0f);
        });

        // Error → Snackbar
        novelViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                Snackbar.make(binding.getRoot(), error, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    /**
     * In EDIT mode: loads the chapter from Firestore and pre-fills all fields.
     * Uses hasLoaded flag to prevent form reset when Firestore emits updates.
     */
    private void loadExistingChapter() {
        novelViewModel.getChapterById(novelId, chapterId).observe(this, chapter -> {
            if (chapter != null && !hasLoaded) {
                hasLoaded = true;
                binding.etChapterNumber.setText(String.valueOf(chapter.getChapterNumber()));
                binding.etChapterTitle.setText(chapter.getTitle());
                binding.etContent.setText(chapter.getContent());
                // Initial word count display
                updateWordCount(chapter.getContent());
                // Reset contentChanged after initial load (not yet "dirty")
                contentChanged = false;
            }
        });
    }

    // ── Validation ────────────────────────────────────────────

    private boolean validateInputs() {
        boolean isValid = true;

        String numberStr = getField(binding.etChapterNumber);
        String title     = getField(binding.etChapterTitle);
        String content   = binding.etContent.getText() != null
                ? binding.etContent.getText().toString().trim() : "";

        // Chapter number: not empty + positive integer
        if (TextUtils.isEmpty(numberStr)) {
            binding.tilChapterNumber.setError(
                    getString(R.string.error_empty_chapter_number));
            isValid = false;
        } else {
            try {
                int num = Integer.parseInt(numberStr);
                if (num <= 0) {
                    binding.tilChapterNumber.setError(
                            getString(R.string.error_invalid_chapter_number));
                    isValid = false;
                } else {
                    clearError(binding.tilChapterNumber);
                }
            } catch (NumberFormatException e) {
                binding.tilChapterNumber.setError(
                        getString(R.string.error_invalid_chapter_number));
                isValid = false;
            }
        }

        // Title: not empty
        if (TextUtils.isEmpty(title)) {
            binding.tilChapterTitle.setError(getString(R.string.error_empty_title));
            isValid = false;
        } else {
            clearError(binding.tilChapterTitle);
        }

        // Content: not empty + min 100 characters
        if (TextUtils.isEmpty(content)) {
            binding.tilContent.setError(getString(R.string.error_empty_synopsis));
            isValid = false;
        } else if (content.length() < MIN_CONTENT_CHARS) {
            binding.tilContent.setError(
                    getString(R.string.error_content_too_short, MIN_CONTENT_CHARS));
            isValid = false;
        } else {
            clearError(binding.tilContent);
        }

        return isValid;
    }

    // ── Save Logic ────────────────────────────────────────────

    private void performSave() {
        int chapterNumber = Integer.parseInt(getField(binding.etChapterNumber));
        String title      = getField(binding.etChapterTitle);
        String content    = binding.etContent.getText() != null
                ? binding.etContent.getText().toString().trim() : "";

        Chapter chapter = new Chapter(novelId, chapterNumber, title, content);

        if (isEditMode) {
            // Set the existing chapterId so saveChapter() uses set() instead of add()
            chapter.setChapterId(chapterId);
        }

        novelViewModel.saveChapter(chapter, task -> {
            if (task.isSuccessful()) {
                contentChanged = false; // No longer dirty
                Snackbar.make(binding.getRoot(),
                        getString(R.string.msg_chapter_saved),
                        Snackbar.LENGTH_SHORT).show();
                finish();
            }
        });
    }

    // ── Back Press (Unsaved Changes Dialog) ──────────────────

    @Override
    public void onBackPressed() {
        if (contentChanged) {
            showUnsavedChangesDialog();
        } else {
            super.onBackPressed();
            finish();
        }
    }

    /**
     * Shows a confirmation dialog when the user has unsaved changes
     * and tries to navigate back. Prevents accidental data loss.
     */
    private void showUnsavedChangesDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.title_unsaved_changes))
                .setMessage(getString(R.string.msg_unsaved_changes))
                .setPositiveButton(getString(R.string.action_leave), (dialog, which) -> {
                    contentChanged = false;
                    finish();
                })
                .setNegativeButton(getString(R.string.action_stay), null)
                .show();
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed(); // Respects unsaved changes dialog
            return true;
        }
        return super.onOptionsItemSelected(item);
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
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
