package com.novelapp.reader;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.PagerSnapHelper;

import com.novelapp.adapter.NovelAdapter;
import com.novelapp.databinding.FragmentHomeBinding;
import com.novelapp.model.Novel;
import com.novelapp.viewmodel.NovelViewModel;

import java.util.ArrayList;
import java.util.List;

/**
 * HomeFragment.java — Reader's home screen.
 *
 * Layout:
 *   - Featured novels carousel (horizontal RecyclerView, first 5 novels, snap)
 *   - "All Novels" grid (2-column GridLayoutManager, remaining novels)
 *   - ShimmerFrameLayout while Firestore data is loading
 *   - Empty state when no novels are published
 *
 * ViewModel is shared with ReaderHostActivity so that data
 * is not re-fetched when switching between bottom-nav tabs.
 *
 * String keys (add to res/values/strings.xml):
 *   label_featured, label_all_novels, empty_no_novels
 */
public class HomeFragment extends Fragment {

    // ── Constants ─────────────────────────────────────────────
    public static final String EXTRA_NOVEL_ID = "extra_novel_id";

    // ── ViewBinding & ViewModel ───────────────────────────────
    private FragmentHomeBinding binding;
    private NovelViewModel novelViewModel;

    // ── Adapters ──────────────────────────────────────────────
    private NovelAdapter featuredAdapter;  // Horizontal carousel (first 5)
    private NovelAdapter allNovelsAdapter; // 2-col grid (remaining)

    // ── Lifecycle ─────────────────────────────────────────────

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Share ViewModel with ReaderHostActivity — avoids duplicate Firestore listeners
        novelViewModel = new ViewModelProvider(requireActivity())
                .get(NovelViewModel.class);

        setupRecyclerViews();
        setupSwipeRefresh();
        observeViewModel();
    }

    // ── Setup ─────────────────────────────────────────────────

    private void setupRecyclerViews() {
        // ── Featured (horizontal carousel with snap-to-item) ──
        featuredAdapter = new NovelAdapter(novelId -> openNovelDetail(novelId));
        LinearLayoutManager featuredLM = new LinearLayoutManager(
                requireContext(), LinearLayoutManager.HORIZONTAL, false);

        binding.rvFeatured.setLayoutManager(featuredLM);
        binding.rvFeatured.setAdapter(featuredAdapter);
        binding.rvFeatured.setHasFixedSize(true);

        // Snap each novel card to center when scrolling
        PagerSnapHelper snapHelper = new PagerSnapHelper();
        snapHelper.attachToRecyclerView(binding.rvFeatured);

        // ── All Novels (2-column grid) ─────────────────────────
        allNovelsAdapter = new NovelAdapter(novelId -> openNovelDetail(novelId));
        GridLayoutManager gridLM = new GridLayoutManager(requireContext(), 2);

        binding.rvAllNovels.setLayoutManager(gridLM);
        binding.rvAllNovels.setAdapter(allNovelsAdapter);
        // Don't set fixed size since content changes with data
        binding.rvAllNovels.setNestedScrollingEnabled(false); // Nested inside NestedScrollView
    }

    private void setupSwipeRefresh() {
        // Firestore snapshot listeners auto-refresh — just stop the spinner
        binding.swipeRefreshLayout.setOnRefreshListener(() ->
                binding.swipeRefreshLayout.setRefreshing(false));
    }

    // ── Observers ─────────────────────────────────────────────

    private void observeViewModel() {
        // Loading state → show/hide shimmer skeleton
        novelViewModel.getIsLoading().observe(getViewLifecycleOwner(), isLoading -> {
            if (Boolean.TRUE.equals(isLoading)) {
                binding.shimmerLayout.startShimmer();
                binding.shimmerLayout.setVisibility(View.VISIBLE);
                binding.contentLayout.setVisibility(View.GONE);
                binding.tvEmptyState.setVisibility(View.GONE);
            } else {
                binding.shimmerLayout.stopShimmer();
                binding.shimmerLayout.setVisibility(View.GONE);
            }
        });

        // Novels list — split into featured and all
        novelViewModel.getAllPublishedNovels().observe(getViewLifecycleOwner(), novels -> {
            binding.swipeRefreshLayout.setRefreshing(false);

            if (novels == null || novels.isEmpty()) {
                // Show empty state
                binding.contentLayout.setVisibility(View.GONE);
                binding.tvEmptyState.setVisibility(View.VISIBLE);
                return;
            }

            binding.tvEmptyState.setVisibility(View.GONE);
            binding.contentLayout.setVisibility(View.VISIBLE);

            // First 5 novels → featured carousel
            int featuredCount = Math.min(5, novels.size());
            List<Novel> featured  = new ArrayList<>(novels.subList(0, featuredCount));
            List<Novel> allNovels = novels.size() > featuredCount
                    ? new ArrayList<>(novels.subList(featuredCount, novels.size()))
                    : new ArrayList<>();

            featuredAdapter.setNovels(featured);

            // Show/hide "All Novels" section based on availability
            if (allNovels.isEmpty()) {
                binding.tvAllNovelsLabel.setVisibility(View.GONE);
                binding.rvAllNovels.setVisibility(View.GONE);
            } else {
                binding.tvAllNovelsLabel.setVisibility(View.VISIBLE);
                binding.rvAllNovels.setVisibility(View.VISIBLE);
                allNovelsAdapter.setNovels(allNovels);
            }
        });

        // Error state → logged, Snackbar shown by host activity if needed
        novelViewModel.getErrorMessage().observe(getViewLifecycleOwner(), error -> {
            if (error != null && !error.isEmpty()) {
                com.google.android.material.snackbar.Snackbar.make(
                        binding.getRoot(), error,
                        com.google.android.material.snackbar.Snackbar.LENGTH_LONG).show();
            }
        });
    }

    // ── Navigation ────────────────────────────────────────────

    /**
     * Opens NovelDetailActivity for the selected novel.
     * @param novelId Firestore document ID of the selected novel
     */
    private void openNovelDetail(String novelId) {
        Intent intent = new Intent(requireContext(), NovelDetailActivity.class);
        intent.putExtra(EXTRA_NOVEL_ID, novelId);
        startActivity(intent);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding.shimmerLayout.stopShimmer();
        binding = null;
    }
}
