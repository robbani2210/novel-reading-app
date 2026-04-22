package com.novelapp.reader;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;

import com.google.android.material.button.MaterialButton;
import com.novelapp.adapter.NovelAdapter;
import com.novelapp.databinding.FragmentBrowseBinding;
import com.novelapp.model.Novel;
import com.novelapp.viewmodel.NovelViewModel;

/**
 * BrowseFragment.java — Search and genre filter screen.
 *
 * Features:
 *   - Inline SearchView (TextInputLayout) with 300ms debounce
 *     to avoid excessive Firestore reads on every keystroke
 *   - Genre filter chips (HorizontalScrollView, Novel.ALL_GENRES)
 *     tapping a chip filters by genre on the client side
 *   - Results shown in 2-column GridLayoutManager
 *   - Empty state when no novels match the search/filter
 *   - ProgressBar during search (simpler than shimmer for this screen)
 *
 * String keys (add to res/values/strings.xml):
 *   hint_search_novels, empty_no_results, label_genres
 */
public class BrowseFragment extends Fragment {

    // ── Constants ─────────────────────────────────────────────
    private static final int DEBOUNCE_DELAY_MS = 300;

    // ── ViewBinding & ViewModel ───────────────────────────────
    private FragmentBrowseBinding binding;
    private NovelViewModel novelViewModel;

    // ── Adapter ───────────────────────────────────────────────
    private NovelAdapter browseAdapter;

    // ── Search debounce handler ───────────────────────────────
    private final Handler debounceHandler = new Handler(Looper.getMainLooper());
    private Runnable debounceRunnable;

    // ── Current filter state ──────────────────────────────────
    private String currentQuery       = "";
    private String currentGenreFilter = ""; // "" = no filter
    private MaterialButton activeGenreButton = null;

    // ── Lifecycle ─────────────────────────────────────────────

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentBrowseBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        novelViewModel = new ViewModelProvider(requireActivity()).get(NovelViewModel.class);

        setupRecyclerView();
        setupSearchView();
        setupGenreChips();
        observeViewModel();
    }

    // ── Setup ─────────────────────────────────────────────────

    private void setupRecyclerView() {
        browseAdapter = new NovelAdapter(novelId -> openNovelDetail(novelId));
        binding.rvBrowseNovels.setLayoutManager(new GridLayoutManager(requireContext(), 2));
        binding.rvBrowseNovels.setAdapter(browseAdapter);
        binding.rvBrowseNovels.setHasFixedSize(false);
    }

    private void setupSearchView() {
        // TextWatcher with 300ms debounce — prevents excessive Firestore fetches
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int c, int a) {}
            @Override public void afterTextChanged(Editable s) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s.toString().trim();

                // Cancel the previous pending search
                if (debounceRunnable != null) {
                    debounceHandler.removeCallbacks(debounceRunnable);
                }

                if (currentQuery.isEmpty() && currentGenreFilter.isEmpty()) {
                    // Empty search + no genre → show all novels
                    observeAllNovels();
                    return;
                }

                // Debounce: fire the search 300ms after the user stops typing
                debounceRunnable = () -> performSearch(currentQuery);
                debounceHandler.postDelayed(debounceRunnable, DEBOUNCE_DELAY_MS);
            }
        });
    }

    /**
     * Dynamically creates a MaterialButton chip for each genre in Novel.ALL_GENRES.
     * Chips are added to binding.llGenreChips (LinearLayout inside HorizontalScrollView).
     * Tapping a chip sets currentGenreFilter and re-filters the current results.
     */
    private void setupGenreChips() {
        for (String genre : Novel.ALL_GENRES) {
            MaterialButton chip = new MaterialButton(
                    requireContext(), null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);

            chip.setText(genre);
            chip.setTextSize(12f);
            chip.setPadding(24, 0, 24, 0);

            chip.setOnClickListener(v -> {
                if (genre.equals(currentGenreFilter)) {
                    // Deselect — clear genre filter
                    clearGenreFilter();
                } else {
                    applyGenreFilter(genre, chip);
                }
            });

            // Add spacing between chips
            android.widget.LinearLayout.LayoutParams params =
                    new android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
            params.setMargins(0, 0, 12, 0);
            chip.setLayoutParams(params);

            binding.llGenreChips.addView(chip);
        }
    }

    // ── Filter Logic ──────────────────────────────────────────

    /**
     * Applies a genre filter — highlights selected chip and triggers search.
     */
    private void applyGenreFilter(String genre, MaterialButton chipButton) {
        // Reset previous active chip styling
        if (activeGenreButton != null) {
            activeGenreButton.setStrokeWidth(
                    (int) (1 * getResources().getDisplayMetrics().density));
        }

        currentGenreFilter = genre;
        activeGenreButton  = chipButton;

        // Highlight selected chip with thicker border
        chipButton.setStrokeWidth((int) (3 * getResources().getDisplayMetrics().density));

        performSearch(currentQuery);
    }

    /**
     * Clears genre filter and resets chip highlighting.
     */
    private void clearGenreFilter() {
        if (activeGenreButton != null) {
            activeGenreButton.setStrokeWidth(
                    (int) (1 * getResources().getDisplayMetrics().density));
            activeGenreButton = null;
        }
        currentGenreFilter = "";
        performSearch(currentQuery);
    }

    /**
     * Calls NovelViewModel.searchNovels() if query is present, or observes all
     * published novels if both query and genre filter are empty.
     */
    private void performSearch(String query) {
        if (query.isEmpty() && currentGenreFilter.isEmpty()) {
            observeAllNovels();
        } else {
            // Search by title (repo does client-side filter)
            novelViewModel.searchNovels(query).observe(getViewLifecycleOwner(),
                    novels -> applyGenreAndUpdateUI(novels, query));
        }
    }

    /**
     * Falls back to showing all published novels when search is cleared.
     */
    private void observeAllNovels() {
        novelViewModel.getAllPublishedNovels().observe(getViewLifecycleOwner(),
                novels -> applyGenreAndUpdateUI(novels, ""));
    }

    /**
     * Applies genre filter on top of search results, then updates the RecyclerView.
     */
    private void applyGenreAndUpdateUI(java.util.List<Novel> novels, String query) {
        if (novels == null) {
            showEmptyState(query);
            return;
        }

        java.util.List<Novel> filtered = new java.util.ArrayList<>();
        for (Novel novel : novels) {
            boolean matchesGenre = currentGenreFilter.isEmpty()
                    || currentGenreFilter.equals(novel.getGenre());
            if (matchesGenre) {
                filtered.add(novel);
            }
        }

        if (filtered.isEmpty()) {
            showEmptyState(query);
        } else {
            binding.tvEmptyState.setVisibility(View.GONE);
            binding.rvBrowseNovels.setVisibility(View.VISIBLE);
            browseAdapter.setNovels(filtered);
        }
    }

    // ── Observers ─────────────────────────────────────────────

    private void observeViewModel() {
        // Loading state → ProgressBar visibility
        novelViewModel.getIsLoading().observe(getViewLifecycleOwner(), isLoading -> {
            binding.progressBar.setVisibility(
                    Boolean.TRUE.equals(isLoading) ? View.VISIBLE : View.GONE);
        });

        // Load all novels initially (before any search)
        observeAllNovels();
    }

    // ── UI Helpers ────────────────────────────────────────────

    private void showEmptyState(String query) {
        binding.rvBrowseNovels.setVisibility(View.GONE);
        binding.tvEmptyState.setVisibility(View.VISIBLE);
        // String key: empty_no_results
        if (!query.isEmpty()) {
            binding.tvEmptyState.setText(
                    getString(com.novelapp.R.string.empty_no_results, query));
        } else {
            binding.tvEmptyState.setText(
                    getString(com.novelapp.R.string.empty_no_novels));
        }
    }

    // ── Navigation ────────────────────────────────────────────

    private void openNovelDetail(String novelId) {
        Intent intent = new Intent(requireContext(), NovelDetailActivity.class);
        intent.putExtra(HomeFragment.EXTRA_NOVEL_ID, novelId);
        startActivity(intent);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Cancel pending debounce to prevent crash after Fragment is destroyed
        if (debounceRunnable != null) {
            debounceHandler.removeCallbacks(debounceRunnable);
        }
        binding = null;
    }
}
