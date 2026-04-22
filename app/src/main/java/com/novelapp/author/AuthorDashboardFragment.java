package com.novelapp.author;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.novelapp.R;
import com.novelapp.databinding.FragmentAuthorDashboardBinding;
import com.novelapp.model.Novel;
import com.novelapp.reader.NovelDetailActivity;
import com.novelapp.viewmodel.AuthViewModel;
import com.novelapp.viewmodel.NovelViewModel;

import java.util.ArrayList;
import java.util.List;

/**
 * AuthorDashboardFragment.java — Author's novel management screen.
 *
 * Features:
 *   - Shows all novels by the current author (published + unpublished)
 *   - Inner AuthorNovelAdapter with 3-dot PopupMenu per item:
 *       → Edit Novel       → UploadNovelActivity (edit mode)
 *       → Add Chapter      → ChapterEditorActivity (new chapter)
 *       → Publish/Unpublish → togglePublish() with Snackbar
 *       → Delete            → AlertDialog confirm → deleteNovel()
 *   - FAB (+ icon) → UploadNovelActivity (new novel mode)
 *   - Empty state: "You haven't uploaded any novels yet. Tap + to get started."
 *   - isLoading → ProgressBar  |  errorMessage → Snackbar
 *
 * String keys (add to res/values/strings.xml):
 *   title_my_novels, empty_no_author_novels, empty_no_author_novels_sub,
 *   menu_edit, menu_add_chapter, menu_publish, menu_unpublish,
 *   menu_delete, title_delete_novel, msg_delete_confirm,
 *   msg_novel_deleted, msg_published, msg_unpublished,
 *   label_draft, label_published, label_views
 */
public class AuthorDashboardFragment extends Fragment {

    // ── Intent Extra Keys ─────────────────────────────────────
    public static final String EXTRA_NOVEL_ID = "extra_novel_id";
    public static final String EXTRA_EDIT_MODE = "extra_edit_mode";

    // ── ViewBinding & ViewModels ──────────────────────────────
    private FragmentAuthorDashboardBinding binding;
    private NovelViewModel novelViewModel;
    private AuthViewModel  authViewModel;
    private AuthorNovelAdapter adapter;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentAuthorDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        novelViewModel = new ViewModelProvider(requireActivity()).get(NovelViewModel.class);
        authViewModel  = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);

        setupRecyclerView();
        setupFab();
        observeViewModel();
    }

    // ── Setup ─────────────────────────────────────────────────

    private void setupRecyclerView() {
        adapter = new AuthorNovelAdapter(new AuthorNovelAdapter.OnAuthorNovelListener() {
            @Override
            public void onEdit(Novel novel) {
                Intent intent = new Intent(requireContext(), UploadNovelActivity.class);
                intent.putExtra(EXTRA_NOVEL_ID, novel.getNovelId());
                intent.putExtra(EXTRA_EDIT_MODE, true);
                startActivity(intent);
            }

            @Override
            public void onAddChapter(Novel novel) {
                Intent intent = new Intent(requireContext(), ChapterEditorActivity.class);
                intent.putExtra(NovelDetailActivity.EXTRA_NOVEL_ID, novel.getNovelId());
                startActivity(intent);
            }

            @Override
            public void onTogglePublish(Novel novel) {
                boolean newState = !novel.isPublished();
                novelViewModel.togglePublish(novel.getNovelId(), newState, task -> {
                    if (task.isSuccessful()) {
                        String msg = newState
                                ? getString(R.string.msg_published)
                                : getString(R.string.msg_unpublished);
                        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                    }
                });
            }

            @Override
            public void onDelete(Novel novel) {
                showDeleteConfirmDialog(novel);
            }
        });

        binding.rvAuthorNovels.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvAuthorNovels.setAdapter(adapter);
        binding.rvAuthorNovels.setHasFixedSize(false);
    }

    private void setupFab() {
        binding.fabAddNovel.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), UploadNovelActivity.class)));
    }

    // ── Observers ─────────────────────────────────────────────

    private void observeViewModel() {
        // Loading state → ProgressBar
        novelViewModel.getIsLoading().observe(getViewLifecycleOwner(), isLoading ->
                binding.progressBar.setVisibility(
                        Boolean.TRUE.equals(isLoading) ? View.VISIBLE : View.GONE));

        // Error → Snackbar
        novelViewModel.getErrorMessage().observe(getViewLifecycleOwner(), error -> {
            if (error != null && !error.isEmpty()) {
                Snackbar.make(binding.getRoot(), error, Snackbar.LENGTH_LONG).show();
            }
        });

        // Author's novels list
        String authorId = authViewModel.getCurrentUserId();
        if (authorId.isEmpty()) return;

        novelViewModel.getNovelsByAuthor(authorId).observe(getViewLifecycleOwner(), novels -> {
            if (novels == null || novels.isEmpty()) {
                binding.rvAuthorNovels.setVisibility(View.GONE);
                binding.emptyStateLayout.setVisibility(View.VISIBLE);
            } else {
                binding.emptyStateLayout.setVisibility(View.GONE);
                binding.rvAuthorNovels.setVisibility(View.VISIBLE);
                adapter.setNovels(novels);
            }
        });
    }

    // ── Delete Confirm Dialog ─────────────────────────────────

    /**
     * Shows a Material AlertDialog to confirm novel deletion.
     * Informs the author that all chapters will also be deleted.
     */
    private void showDeleteConfirmDialog(Novel novel) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.title_delete_novel))
                .setMessage(getString(R.string.msg_delete_confirm, novel.getTitle()))
                .setPositiveButton(getString(R.string.action_delete), (dialog, which) -> {
                    novelViewModel.deleteNovel(novel.getNovelId(), task -> {
                        if (isAdded()) { // Guard against Fragment being detached
                            String msg = task.isSuccessful()
                                    ? getString(R.string.msg_novel_deleted)
                                    : getString(R.string.error_delete_failed);
                            Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton(getString(R.string.action_cancel), null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    // ════════════════════════════════════════════════════════
    // Inner class: AuthorNovelAdapter
    // ════════════════════════════════════════════════════════

    /**
     * RecyclerView adapter for the author's novel list.
     * Each item shows cover, title, genre, publish status badge,
     * view count, and a 3-dot PopupMenu for actions.
     * Uses item_author_novel.xml as the row layout.
     */
    static class AuthorNovelAdapter
            extends RecyclerView.Adapter<AuthorNovelAdapter.AuthorNovelViewHolder> {

        /** Callback interface for all 4 PopupMenu actions. */
        interface OnAuthorNovelListener {
            void onEdit(Novel novel);
            void onAddChapter(Novel novel);
            void onTogglePublish(Novel novel);
            void onDelete(Novel novel);
        }

        private List<Novel> novels = new ArrayList<>();
        private final OnAuthorNovelListener listener;

        AuthorNovelAdapter(OnAuthorNovelListener listener) {
            this.listener = listener;
        }

        void setNovels(List<Novel> novels) {
            this.novels = novels;
            notifyDataSetChanged();
        }

        Novel getNovelAt(int position) {
            return novels.get(position);
        }

        @NonNull
        @Override
        public AuthorNovelViewHolder onCreateViewHolder(
                @NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_author_novel, parent, false);
            return new AuthorNovelViewHolder(view);
        }

        @Override
        public void onBindViewHolder(
                @NonNull AuthorNovelViewHolder holder, int position) {
            Novel novel = novels.get(position);

            // Text content
            holder.tvTitle.setText(novel.getTitle());
            holder.tvGenre.setText(novel.getGenre());
            holder.tvViewCount.setText(novel.getFormattedViewCount());

            // Published status badge
            if (novel.isPublished()) {
                holder.tvStatus.setText(
                        holder.itemView.getContext().getString(R.string.label_published));
                holder.tvStatus.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(
                                MaterialColors.getColor(holder.itemView.getContext(),
                                        com.google.android.material.R.attr.colorPrimaryContainer,
                                        Color.parseColor("#C8E6C9"))));
                holder.tvStatus.setTextColor(
                        MaterialColors.getColor(holder.itemView.getContext(),
                                com.google.android.material.R.attr.colorOnPrimaryContainer,
                                Color.parseColor("#1B5E20")));
            } else {
                holder.tvStatus.setText(
                        holder.itemView.getContext().getString(R.string.label_draft));
                holder.tvStatus.setBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(
                                MaterialColors.getColor(holder.itemView.getContext(),
                                        com.google.android.material.R.attr.colorSurfaceVariant,
                                        Color.LTGRAY)));
                holder.tvStatus.setTextColor(
                        MaterialColors.getColor(holder.itemView.getContext(),
                                com.google.android.material.R.attr.colorOnSurfaceVariant,
                                Color.DKGRAY));
            }

            // Cover image via Glide
            Glide.with(holder.itemView.getContext())
                    .load(novel.getCoverUrl())
                    .placeholder(R.drawable.ic_book_placeholder)
                    .error(R.drawable.ic_book_placeholder)
                    .centerCrop()
                    .into(holder.ivCover);

            // 3-dot menu (PopupMenu with menu_author_novel.xml)
            holder.ibMenu.setOnClickListener(v -> showPopupMenu(v, novel));
        }

        /**
         * Inflates and shows the PopupMenu for a novel card.
         * Dynamically sets the Publish/Unpublish label based on current state.
         */
        private void showPopupMenu(View anchor, Novel novel) {
            PopupMenu popup = new PopupMenu(anchor.getContext(), anchor);
            popup.getMenuInflater().inflate(R.menu.menu_author_novel, popup.getMenu());

            // Dynamically label the publish toggle
            android.view.MenuItem toggleItem =
                    popup.getMenu().findItem(R.id.action_toggle_publish);
            if (toggleItem != null) {
                toggleItem.setTitle(novel.isPublished()
                        ? anchor.getContext().getString(R.string.menu_unpublish)
                        : anchor.getContext().getString(R.string.menu_publish));
            }

            popup.setOnMenuItemClickListener(item -> {
                int id = item.getItemId();
                if (id == R.id.action_edit) {
                    listener.onEdit(novel);
                } else if (id == R.id.action_add_chapter) {
                    listener.onAddChapter(novel);
                } else if (id == R.id.action_toggle_publish) {
                    listener.onTogglePublish(novel);
                } else if (id == R.id.action_delete) {
                    listener.onDelete(novel);
                }
                return true;
            });

            popup.show();
        }

        @Override
        public int getItemCount() { return novels.size(); }

        static class AuthorNovelViewHolder extends RecyclerView.ViewHolder {
            ImageView ivCover;
            TextView  tvTitle, tvGenre, tvStatus, tvViewCount;
            ImageButton ibMenu;

            AuthorNovelViewHolder(@NonNull View itemView) {
                super(itemView);
                ivCover     = itemView.findViewById(R.id.ivCover);
                tvTitle     = itemView.findViewById(R.id.tvTitle);
                tvGenre     = itemView.findViewById(R.id.tvGenre);
                tvStatus    = itemView.findViewById(R.id.tvStatus);
                tvViewCount = itemView.findViewById(R.id.tvViewCount);
                ibMenu      = itemView.findViewById(R.id.ibMenu);
            }
        }
    }
}
