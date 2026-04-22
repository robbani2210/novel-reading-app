package com.novelapp.reader;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.color.MaterialColors;
import com.novelapp.R;
import com.novelapp.databinding.ActivityReadingBinding;
import com.novelapp.model.Chapter;
import com.novelapp.viewmodel.NovelViewModel;

import java.util.ArrayList;
import java.util.List;

/**
 * ReadingActivity.java — Full-screen immersive chapter reading experience.
 *
 * Features:
 *   - ViewPager2 with inner ChapterPagerAdapter (one page per chapter)
 *   - Navigate to the selected chapter on first load (from NovelDetailActivity)
 *   - Toolbar: chapter title + settings icon
 *   - Bottom bar: Previous / Chapter indicator (3/12) / Next
 *   - Settings BottomSheetDialog:
 *       · Font size: Small(14sp) | Medium(16sp) | Large(18sp)
 *       · Theme:     Light | Dark | Sepia (#F5E6C8 / #4A3728)
 *   - Reading progress saved to SharedPreferences ("last_chapter_{novelId}")
 *   - Immersive mode (hides status + navigation bar)
 *
 * SharedPreferences file: "reading_prefs"
 * Keys:
 *   "font_size"             → int: 14 | 16 | 18
 *   "reading_theme"         → int: THEME_LIGHT(0) | THEME_DARK(1) | THEME_SEPIA(2)
 *   "last_chapter_{novelId}"→ String chapterId
 *
 * String keys (add to res/values/strings.xml):
 *   label_settings, label_font_size, label_theme,
 *   label_small, label_medium, label_large,
 *   label_light, label_dark, label_sepia,
 *   btn_prev_chapter, btn_next_chapter
 */
public class ReadingActivity extends AppCompatActivity {

    // ── Theme Constants ───────────────────────────────────────
    public static final int THEME_LIGHT = 0;
    public static final int THEME_DARK  = 1;
    public static final int THEME_SEPIA = 2;

    // ── SharedPreferences Keys ────────────────────────────────
    private static final String PREFS_FILE      = "reading_prefs";
    private static final String KEY_FONT_SIZE   = "font_size";
    private static final String KEY_THEME       = "reading_theme";
    private static final String KEY_LAST_CHAPTER_PREFIX = "last_chapter_";

    // ── Default Values ────────────────────────────────────────
    private static final int DEFAULT_FONT_SIZE = 16;
    private static final int DEFAULT_THEME     = THEME_LIGHT;

    // ── ViewBinding & ViewModel ───────────────────────────────
    private ActivityReadingBinding binding;
    private NovelViewModel novelViewModel;

    // ── Inner Adapter ─────────────────────────────────────────
    private ChapterPagerAdapter pagerAdapter;

    // ── State ─────────────────────────────────────────────────
    private String novelId;
    private String targetChapterId;
    private List<Chapter> chapters = new ArrayList<>();
    private int currentFontSize;
    private int currentTheme;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReadingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        novelId         = getIntent().getStringExtra(NovelDetailActivity.EXTRA_NOVEL_ID);
        targetChapterId = getIntent().getStringExtra(NovelDetailActivity.EXTRA_CHAPTER_ID);

        if (novelId == null) { finish(); return; }

        prefs           = getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
        currentFontSize = prefs.getInt(KEY_FONT_SIZE, DEFAULT_FONT_SIZE);
        currentTheme    = prefs.getInt(KEY_THEME, DEFAULT_THEME);

        novelViewModel  = new ViewModelProvider(this).get(NovelViewModel.class);

        setupToolbar();
        setupViewPager();
        setupBottomBar();
        applyReadingTheme(currentTheme);
        enableImmersiveMode();
        observeViewModel();
    }

    // ── Setup ─────────────────────────────────────────────────

    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.ibSettings.setOnClickListener(v -> showSettingsBottomSheet());
    }

    private void setupViewPager() {
        pagerAdapter = new ChapterPagerAdapter(currentFontSize, currentTheme);
        binding.viewPager.setAdapter(pagerAdapter);

        // Update toolbar title + chapter indicator on page change
        binding.viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position < chapters.size()) {
                    Chapter chapter = chapters.get(position);
                    binding.toolbar.setTitle(chapter.getFormattedTitle());
                    binding.tvChapterIndicator.setText(
                            (position + 1) + " / " + chapters.size());
                    // Save reading progress
                    saveProgress(chapter.getChapterId());
                    // Update prev/next button states
                    updateNavButtons(position);
                }
            }
        });
    }

    private void setupBottomBar() {
        binding.btnPrevChapter.setOnClickListener(v -> {
            int current = binding.viewPager.getCurrentItem();
            if (current > 0) binding.viewPager.setCurrentItem(current - 1, true);
        });

        binding.btnNextChapter.setOnClickListener(v -> {
            int current = binding.viewPager.getCurrentItem();
            if (current < chapters.size() - 1)
                binding.viewPager.setCurrentItem(current + 1, true);
        });
    }

    // ── Observers ─────────────────────────────────────────────

    private void observeViewModel() {
        novelViewModel.getChaptersByNovel(novelId).observe(this, chapterList -> {
            if (chapterList == null || chapterList.isEmpty()) return;

            chapters = chapterList;
            pagerAdapter.setChapters(chapters);

            binding.tvChapterIndicator.setText("1 / " + chapters.size());

            // Navigate to the target chapter (from Intent) or last saved chapter
            navigateToTargetChapter();
        });
    }

    /**
     * Finds the index of the target chapter (from Intent or last saved) and
     * scrolls ViewPager2 to that position without animation.
     */
    private void navigateToTargetChapter() {
        String savedChapterId = prefs.getString(
                KEY_LAST_CHAPTER_PREFIX + novelId, null);

        // Intent chapter takes priority over saved progress
        String chapterToOpen = (targetChapterId != null && !targetChapterId.isEmpty())
                ? targetChapterId : savedChapterId;

        if (chapterToOpen != null) {
            for (int i = 0; i < chapters.size(); i++) {
                if (chapterToOpen.equals(chapters.get(i).getChapterId())) {
                    binding.viewPager.setCurrentItem(i, false); // No animation on first load
                    binding.toolbar.setTitle(chapters.get(i).getFormattedTitle());
                    binding.tvChapterIndicator.setText((i + 1) + " / " + chapters.size());
                    updateNavButtons(i);
                    return;
                }
            }
        }
        // Default to first chapter
        updateNavButtons(0);
    }

    // ── Reading Theme ─────────────────────────────────────────

    /**
     * Applies reading theme to the root layout background.
     * The ChapterPagerAdapter also uses this theme for page backgrounds + text color.
     *
     * @param theme THEME_LIGHT | THEME_DARK | THEME_SEPIA
     */
    private void applyReadingTheme(int theme) {
        int bgColor;
        switch (theme) {
            case THEME_DARK:
                bgColor = Color.parseColor("#0D0D1A");
                binding.toolbar.setBackgroundColor(Color.parseColor("#1B1B2F"));
                binding.bottomBar.setBackgroundColor(Color.parseColor("#1B1B2F"));
                break;
            case THEME_SEPIA:
                bgColor = Color.parseColor("#F5E6C8");
                binding.toolbar.setBackgroundColor(Color.parseColor("#E8D5A8"));
                binding.bottomBar.setBackgroundColor(Color.parseColor("#E8D5A8"));
                break;
            default: // THEME_LIGHT
                bgColor = MaterialColors.getColor(this,
                        com.google.android.material.R.attr.colorSurface, Color.WHITE);
                int surfaceColor = MaterialColors.getColor(this,
                        com.google.android.material.R.attr.colorSurface, Color.WHITE);
                binding.toolbar.setBackgroundColor(surfaceColor);
                binding.bottomBar.setBackgroundColor(surfaceColor);
                break;
        }
        binding.getRoot().setBackgroundColor(bgColor);
        if (pagerAdapter != null) {
            pagerAdapter.setTheme(theme);
        }
    }

    // ── Settings Bottom Sheet ─────────────────────────────────

    /**
     * Shows the reading settings BottomSheetDialog.
     * Changes are applied immediately and saved to SharedPreferences.
     */
    private void showSettingsBottomSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheetView = LayoutInflater.from(this)
                .inflate(R.layout.bottom_sheet_reading_settings, null);
        dialog.setContentView(sheetView);

        RadioGroup rgFontSize = sheetView.findViewById(R.id.rgFontSize);
        RadioGroup rgTheme    = sheetView.findViewById(R.id.rgTheme);

        // Pre-select current font size
        switch (currentFontSize) {
            case 14: rgFontSize.check(R.id.rbSmall);  break;
            case 18: rgFontSize.check(R.id.rbLarge);  break;
            default: rgFontSize.check(R.id.rbMedium); break;
        }

        // Pre-select current theme
        switch (currentTheme) {
            case THEME_DARK:  rgTheme.check(R.id.rbDark);  break;
            case THEME_SEPIA: rgTheme.check(R.id.rbSepia); break;
            default:          rgTheme.check(R.id.rbLight); break;
        }

        // Font size change listener — apply immediately
        rgFontSize.setOnCheckedChangeListener((group, checkedId) -> {
            if      (checkedId == R.id.rbSmall)  currentFontSize = 14;
            else if (checkedId == R.id.rbLarge)  currentFontSize = 18;
            else                                 currentFontSize = 16;

            pagerAdapter.setFontSize(currentFontSize);
            prefs.edit().putInt(KEY_FONT_SIZE, currentFontSize).apply();
        });

        // Theme change listener — apply immediately
        rgTheme.setOnCheckedChangeListener((group, checkedId) -> {
            if      (checkedId == R.id.rbDark)  currentTheme = THEME_DARK;
            else if (checkedId == R.id.rbSepia) currentTheme = THEME_SEPIA;
            else                                currentTheme = THEME_LIGHT;

            applyReadingTheme(currentTheme);
            prefs.edit().putInt(KEY_THEME, currentTheme).apply();
        });

        dialog.show();
    }

    // ── Helpers ───────────────────────────────────────────────

    private void saveProgress(String chapterId) {
        prefs.edit()
                .putString(KEY_LAST_CHAPTER_PREFIX + novelId, chapterId)
                .apply();
    }

    private void updateNavButtons(int position) {
        binding.btnPrevChapter.setEnabled(position > 0);
        binding.btnPrevChapter.setAlpha(position > 0 ? 1.0f : 0.4f);
        binding.btnNextChapter.setEnabled(position < chapters.size() - 1);
        binding.btnNextChapter.setAlpha(position < chapters.size() - 1 ? 1.0f : 0.4f);
    }

    /**
     * Enables immersive full-screen mode — hides system status bar and nav bar.
     * Uses WindowInsetsController on API 30+; legacy flags for API 24-29.
     */
    private void enableImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            if (getWindow().getInsetsController() != null) {
                getWindow().getInsetsController().hide(
                        android.view.WindowInsets.Type.statusBars()
                                | android.view.WindowInsets.Type.navigationBars());
                getWindow().getInsetsController().setSystemBarsBehavior(
                        android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            //noinspection deprecation
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }

    // ════════════════════════════════════════════════════════
    // Inner class: ChapterPagerAdapter
    // ════════════════════════════════════════════════════════

    /**
     * ViewPager2 adapter — each page displays one chapter's content.
     * Uses item_chapter_page.xml as the page layout.
     * Supports dynamic font size and reading theme updates.
     */
    static class ChapterPagerAdapter
            extends RecyclerView.Adapter<ChapterPagerAdapter.ChapterViewHolder> {

        private List<Chapter> chapters = new ArrayList<>();
        private int fontSize;
        private int theme;

        ChapterPagerAdapter(int fontSize, int theme) {
            this.fontSize = fontSize;
            this.theme    = theme;
        }

        void setChapters(List<Chapter> chapters) {
            this.chapters = chapters;
            notifyDataSetChanged();
        }

        /** Updates font size and re-renders all visible pages. */
        void setFontSize(int fontSize) {
            this.fontSize = fontSize;
            notifyDataSetChanged();
        }

        /** Updates reading theme and re-renders all visible pages. */
        void setTheme(int theme) {
            this.theme = theme;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ChapterViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_chapter_page, parent, false);
            return new ChapterViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ChapterViewHolder holder, int position) {
            Chapter chapter = chapters.get(position);

            holder.tvChapterTitle.setText(chapter.getFormattedTitle());
            holder.tvChapterContent.setText(chapter.getContent());
            holder.tvChapterContent.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, fontSize);

            // Apply reading theme to page background and text color
            switch (theme) {
                case THEME_DARK:
                    holder.scrollView.setBackgroundColor(Color.parseColor("#0D0D1A"));
                    holder.tvChapterTitle.setTextColor(Color.parseColor("#C9A84C"));
                    holder.tvChapterContent.setTextColor(Color.parseColor("#F0F0F0"));
                    break;
                case THEME_SEPIA:
                    holder.scrollView.setBackgroundColor(Color.parseColor("#F5E6C8"));
                    holder.tvChapterTitle.setTextColor(Color.parseColor("#6B4226"));
                    holder.tvChapterContent.setTextColor(Color.parseColor("#4A3728"));
                    break;
                default: // THEME_LIGHT
                    holder.scrollView.setBackgroundColor(Color.WHITE);
                    holder.tvChapterTitle.setTextColor(Color.parseColor("#1B1B2F"));
                    holder.tvChapterContent.setTextColor(Color.parseColor("#333333"));
                    break;
            }
        }

        @Override
        public int getItemCount() {
            return chapters.size();
        }

        static class ChapterViewHolder extends RecyclerView.ViewHolder {
            ScrollView scrollView;
            TextView   tvChapterTitle;
            TextView   tvChapterContent;

            ChapterViewHolder(@NonNull View itemView) {
                super(itemView);
                scrollView        = itemView.findViewById(R.id.scrollViewChapter);
                tvChapterTitle    = itemView.findViewById(R.id.tvChapterTitle);
                tvChapterContent  = itemView.findViewById(R.id.tvChapterContent);
            }
        }
    }
}
