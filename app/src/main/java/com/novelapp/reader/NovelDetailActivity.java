package com.novelapp.reader;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.google.android.material.snackbar.Snackbar;
import com.novelapp.R;
import com.novelapp.adapter.ChapterAdapter;
import com.novelapp.databinding.ActivityNovelDetailBinding;
import com.novelapp.model.Bookmark;
import com.novelapp.model.Novel;
import com.novelapp.viewmodel.AuthViewModel;
import com.novelapp.viewmodel.NovelViewModel;

/**
 * NovelDetailActivity.java — Full novel detail screen.
 *
 * Layout: CollapsingToolbarLayout with cover as backdrop.
 *
 * Features:
 *   - Observes getNovelById() → populates title, synopsis, genre, author, views
 *   - Observes getChaptersByNovel() → chapter list RecyclerView
 *   - Observes isBookmarked() → FAB icon (filled/outline bookmark)
 *   - Bookmark FAB toggle: insert or delete from Room
 *   - "Read Now" button → opens ReadingActivity at chapter 1
 *   - Chapter item tap → opens ReadingActivity at selected chapter
 *   - incrementViewCount() called on create
 *   - Synopsis expand/collapse (3 lines → full text)
 *   - Glide loads cover into CollapsingToolbar backdrop ImageView
 *
 * String keys (add to res/values/strings.xml):
 *   label_chapters, label_views, btn_read_now,
 *   label_author_by, label_read_more, label_show_less,
 *   empty_no_chapters, msg_bookmarked, msg_bookmark_removed
 */
public class NovelDetailActivity extends AppCompatActivity {

    // ── Intent Extras ─────────────────────────────────────────
    public static final String EXTRA_NOVEL_ID   = "extra_novel_id";
    public static final String EXTRA_CHAPTER_ID = "extra_chapter_id";

    // ── ViewBinding & ViewModels ──────────────────────────────
    private ActivityNovelDetailBinding binding;
    private NovelViewModel  novelViewModel;
    private AuthViewModel   authViewModel;
    private ChapterAdapter  chapterAdapter;

    // ── State ─────────────────────────────────────────────────
    private String novelId;
    private String userId;
    private boolean isBookmarked = false;
    private boolean synopsisExpanded = false;
    private Novel currentNovel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityNovelDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        novelId = getIntent().getStringExtra(EXTRA_NOVEL_ID);
        if (novelId == null || novelId.isEmpty()) {
            finish();
            return;
        }

        novelViewModel = new ViewModelProvider(this).get(NovelViewModel.class);
        authViewModel  = new ViewModelProvider(this).get(AuthViewModel.class);
        userId         = authViewModel.getCurrentUserId();

        setupToolbar();
        setupChapterRecyclerView();
        setupClickListeners();
        observeViewModel();

        // Track view count every time this screen is opened
        novelViewModel.incrementViewCount(novelId);
    }

    // ── Setup ─────────────────────────────────────────────────

    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
    }

    private void setupChapterRecyclerView() {
        chapterAdapter = new ChapterAdapter(chapter -> {
            // Open ReadingActivity at the tapped chapter
            openReadingActivity(novelId, chapter.getChapterId());
        });
        binding.rvChapters.setLayoutManager(new LinearLayoutManager(this));
        binding.rvChapters.setAdapter(chapterAdapter);
        binding.rvChapters.setHasFixedSize(false);
        binding.rvChapters.setNestedScrollingEnabled(false); // Inside NestedScrollView
    }

    private void setupClickListeners() {
        // ── Bookmark FAB ──────────────────────────────────────
        binding.fabBookmark.setOnClickListener(v -> toggleBookmark());

        // ── "Read Now" button ─────────────────────────────────
        binding.btnReadNow.setOnClickListener(v -> {
            // Open at first chapter if chapters are loaded
            if (chapterAdapter != null && chapterAdapter.getItemCount() > 0) {
                String firstChapterId = chapterAdapter.getChapterAt(0).getChapterId();
                openReadingActivity(novelId, firstChapterId);
            } else {
                Snackbar.make(binding.getRoot(),
                        getString(R.string.empty_no_chapters),
                        Snackbar.LENGTH_SHORT).show();
            }
        });

        // ── Synopsis expand/collapse ──────────────────────────
        binding.tvReadMore.setOnClickListener(v -> toggleSynopsis());
        binding.tvSynopsis.setOnClickListener(v -> toggleSynopsis());
    }

    // ── Observers ─────────────────────────────────────────────

    private void observeViewModel() {
        // Loading state
        novelViewModel.getIsLoading().observe(this, isLoading ->
                binding.progressBar.setVisibility(
                        Boolean.TRUE.equals(isLoading) ? View.VISIBLE : View.GONE));

        // ── Novel detail ──────────────────────────────────────
        novelViewModel.getNovelById(novelId).observe(this, novel -> {
            if (novel == null) return;
            currentNovel = novel;
            populateNovelUI(novel);
        });

        // ── Chapters list ─────────────────────────────────────
        novelViewModel.getChaptersByNovel(novelId).observe(this, chapters -> {
            if (chapters == null || chapters.isEmpty()) {
                binding.tvNoChapters.setVisibility(View.VISIBLE);
                binding.rvChapters.setVisibility(View.GONE);
            } else {
                binding.tvNoChapters.setVisibility(View.GONE);
                binding.rvChapters.setVisibility(View.VISIBLE);
                chapterAdapter.setChapters(chapters);
            }
        });

        // ── Bookmark state ────────────────────────────────────
        if (!userId.isEmpty()) {
            novelViewModel.isBookmarked(userId, novelId).observe(this, bookmarked -> {
                isBookmarked = Boolean.TRUE.equals(bookmarked);
                binding.fabBookmark.setImageResource(isBookmarked
                        ? R.drawable.ic_bookmark_filled
                        : R.drawable.ic_bookmark_outline);
            });
        }

        // Error messages
        novelViewModel.getErrorMessage().observe(this, error -> {
            if (error != null && !error.isEmpty()) {
                Snackbar.make(binding.getRoot(), error, Snackbar.LENGTH_LONG).show();
            }
        });
    }

    // ── UI Population ─────────────────────────────────────────

    private void populateNovelUI(Novel novel) {
        // CollapsingToolbar title (shown when collapsed)
        binding.collapsingToolbar.setTitle(novel.getTitle());

        // Cover image via Glide
        Glide.with(this)
                .load(novel.getCoverUrl())
                .placeholder(R.drawable.ic_book_placeholder)
                .error(R.drawable.ic_book_placeholder)
                .centerCrop()
                .into(binding.ivCover);

        // Text fields
        binding.tvTitle.setText(novel.getTitle());
        binding.tvAuthorName.setText(
                getString(R.string.label_author_by, novel.getAuthorName()));
        binding.tvViewCount.setText(novel.getFormattedViewCount());
        binding.tvSynopsis.setText(novel.getSynopsis());
        binding.chipGenre.setText(novel.getGenre());

        // Initially collapsed synopsis
        binding.tvSynopsis.setMaxLines(3);
        binding.tvReadMore.setVisibility(View.VISIBLE);
        binding.tvReadMore.setText(getString(R.string.label_read_more));
    }

    // ── Bookmark Toggle ───────────────────────────────────────

    private void toggleBookmark() {
        if (userId.isEmpty() || currentNovel == null) return;

        if (isBookmarked) {
            novelViewModel.deleteBookmarkByNovelId(userId, novelId);
            Snackbar.make(binding.getRoot(),
                    getString(R.string.msg_bookmark_removed),
                    Snackbar.LENGTH_SHORT).show();
        } else {
            Bookmark newBookmark = new Bookmark(
                    userId,
                    novelId,
                    currentNovel.getTitle(),
                    currentNovel.getCoverUrl()
            );
            novelViewModel.insertBookmark(newBookmark);
            Snackbar.make(binding.getRoot(),
                    getString(R.string.msg_bookmarked),
                    Snackbar.LENGTH_SHORT).show();
        }
    }

    // ── Synopsis Expand/Collapse ──────────────────────────────

    private void toggleSynopsis() {
        if (synopsisExpanded) {
            binding.tvSynopsis.setMaxLines(3);
            binding.tvReadMore.setText(getString(R.string.label_read_more));
        } else {
            binding.tvSynopsis.setMaxLines(Integer.MAX_VALUE);
            binding.tvReadMore.setText(getString(R.string.label_show_less));
        }
        synopsisExpanded = !synopsisExpanded;
    }

    // ── Navigation ────────────────────────────────────────────

    private void openReadingActivity(String novelId, String chapterId) {
        Intent intent = new Intent(this, ReadingActivity.class);
        intent.putExtra(EXTRA_NOVEL_ID, novelId);
        intent.putExtra(EXTRA_CHAPTER_ID, chapterId);
        startActivity(intent);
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
