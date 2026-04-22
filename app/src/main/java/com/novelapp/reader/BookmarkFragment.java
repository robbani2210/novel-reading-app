package com.novelapp.reader;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.snackbar.Snackbar;
import com.novelapp.databinding.FragmentBookmarkBinding;
import com.novelapp.model.Bookmark;
import com.novelapp.viewmodel.AuthViewModel;
import com.novelapp.viewmodel.NovelViewModel;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.novelapp.R;

import java.util.ArrayList;
import java.util.List;

/**
 * BookmarkFragment.java — Shows all bookmarks saved by the current Reader.
 *
 * Features:
 *   - Observes Room BookmarkDao via NovelViewModel (instant — no network)
 *   - Empty state: "No bookmarks yet. Start reading!" when list is empty
 *   - Swipe left on any item to delete bookmark
 *   - Snackbar with "Undo" restores the deleted bookmark
 *   - Tap any bookmark → opens NovelDetailActivity
 *
 * String keys (add to res/values/strings.xml):
 *   empty_no_bookmarks, msg_bookmark_removed, action_undo
 */
public class BookmarkFragment extends Fragment {

    private FragmentBookmarkBinding binding;
    private NovelViewModel   novelViewModel;
    private AuthViewModel    authViewModel;
    private BookmarkAdapter  bookmarkAdapter;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentBookmarkBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        novelViewModel = new ViewModelProvider(requireActivity()).get(NovelViewModel.class);
        authViewModel  = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);

        setupRecyclerView();
        setupSwipeToDelete();
        observeBookmarks();
    }

    // ── Setup ─────────────────────────────────────────────────

    private void setupRecyclerView() {
        bookmarkAdapter = new BookmarkAdapter(bookmark -> openNovelDetail(bookmark.getNovelId()));
        binding.rvBookmarks.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvBookmarks.setAdapter(bookmarkAdapter);
        binding.rvBookmarks.setHasFixedSize(false);
    }

    /**
     * Attaches ItemTouchHelper for swipe-left-to-delete.
     * Shows a Snackbar with an Undo action after deletion.
     */
    private void setupSwipeToDelete() {
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                0, // No drag-and-drop direction
                ItemTouchHelper.LEFT // Swipe left to delete
        ) {
            @Override
            public boolean onMove(@NonNull RecyclerView rv,
                                  @NonNull RecyclerView.ViewHolder vh,
                                  @NonNull RecyclerView.ViewHolder target) {
                return false; // Drag-and-drop not needed
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getAdapterPosition();
                Bookmark deletedBookmark = bookmarkAdapter.getBookmarkAt(position);

                // Delete from Room DB via ViewModel (background thread)
                novelViewModel.deleteBookmark(deletedBookmark);

                // Show undo Snackbar
                Snackbar.make(binding.getRoot(),
                        getString(R.string.msg_bookmark_removed),
                        Snackbar.LENGTH_LONG)
                        .setAction(getString(R.string.action_undo), v -> {
                            // Re-insert the deleted bookmark
                            novelViewModel.insertBookmark(deletedBookmark);
                        })
                        .show();
            }
        }).attachToRecyclerView(binding.rvBookmarks);
    }

    // ── Observers ─────────────────────────────────────────────

    private void observeBookmarks() {
        String userId = authViewModel.getCurrentUserId();

        if (userId.isEmpty()) {
            showEmptyState();
            return;
        }

        // Room LiveData — instant, no network, updates automatically on insert/delete
        novelViewModel.getAllBookmarks(userId).observe(getViewLifecycleOwner(), bookmarks -> {
            if (bookmarks == null || bookmarks.isEmpty()) {
                showEmptyState();
            } else {
                binding.emptyStateLayout.setVisibility(View.GONE);
                binding.rvBookmarks.setVisibility(View.VISIBLE);
                bookmarkAdapter.setBookmarks(bookmarks);
            }
        });
    }

    // ── UI Helpers ────────────────────────────────────────────

    private void showEmptyState() {
        binding.rvBookmarks.setVisibility(View.GONE);
        binding.emptyStateLayout.setVisibility(View.VISIBLE);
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
        binding = null;
    }

    // ════════════════════════════════════════════════════════
    // Inner class: BookmarkAdapter
    // ════════════════════════════════════════════════════════

    /**
     * Simple RecyclerView.Adapter for the Bookmarks list.
     * Shows cover image (Glide), novel title, and saved-at timestamp.
     * ViewHolder binds to item_bookmark.xml (created in STEP 9).
     */
    static class BookmarkAdapter
            extends RecyclerView.Adapter<BookmarkAdapter.BookmarkViewHolder> {

        interface OnBookmarkClickListener {
            void onClick(Bookmark bookmark);
        }

        private List<Bookmark> bookmarks = new ArrayList<>();
        private final OnBookmarkClickListener listener;

        BookmarkAdapter(OnBookmarkClickListener listener) {
            this.listener = listener;
        }

        /** Updates the dataset and refreshes the RecyclerView. */
        void setBookmarks(List<Bookmark> bookmarks) {
            this.bookmarks = bookmarks;
            notifyDataSetChanged();
        }

        /** Returns the bookmark at a given position — used by swipe-to-delete. */
        Bookmark getBookmarkAt(int position) {
            return bookmarks.get(position);
        }

        @NonNull
        @Override
        public BookmarkViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_bookmark, parent, false);
            return new BookmarkViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull BookmarkViewHolder holder, int position) {
            Bookmark bookmark = bookmarks.get(position);

            holder.tvTitle.setText(bookmark.getNovelTitle());
            holder.tvSavedAt.setText(bookmark.getFormattedSavedAt());

            // Load cover image with Glide
            Glide.with(holder.itemView.getContext())
                    .load(bookmark.getCoverUrl())
                    .placeholder(R.drawable.ic_book_placeholder)
                    .error(R.drawable.ic_book_placeholder)
                    .centerCrop()
                    .into(holder.ivCover);

            holder.itemView.setOnClickListener(v -> listener.onClick(bookmark));
        }

        @Override
        public int getItemCount() {
            return bookmarks.size();
        }

        static class BookmarkViewHolder extends RecyclerView.ViewHolder {
            ImageView ivCover;
            TextView  tvTitle;
            TextView  tvSavedAt;

            BookmarkViewHolder(@NonNull View itemView) {
                super(itemView);
                ivCover   = itemView.findViewById(R.id.ivCover);
                tvTitle   = itemView.findViewById(R.id.tvNovelTitle);
                tvSavedAt = itemView.findViewById(R.id.tvSavedAt);
            }
        }
    }
}
