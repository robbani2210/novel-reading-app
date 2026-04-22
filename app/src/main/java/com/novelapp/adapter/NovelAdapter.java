package com.novelapp.adapter;

import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.google.android.material.color.MaterialColors;
import com.novelapp.databinding.ItemNovelGridBinding;
import com.novelapp.model.Novel;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * NovelAdapter.java — Shared RecyclerView adapter for displaying a grid of novels.
 *
 * Used by HomeFragment (featured) and BrowseFragment (filtered results).
 * Layout: item_novel_grid.xml (MaterialCardView with cover, title, author, genre chip).
 *
 * Uses DiffUtil.calculateDiff() for efficient, animated updates — avoids the
 * flicker caused by notifyDataSetChanged() and properly animates insertions,
 * removals, and changes.
 *
 * Glide config:
 *   - Cover placeholder: ColorDrawable using ?attr/colorSurfaceVariant
 *     (respects Material 3 light/dark theming automatically).
 *   - centerCrop scaling, DiskCacheStrategy.ALL for offline reads.
 */
public class NovelAdapter
        extends RecyclerView.Adapter<NovelAdapter.NovelViewHolder> {

    /** Click callback — receives the Novel whose card was tapped. */
    public interface OnNovelClickListener {
        void onNovelClick(Novel novel);
    }

    private List<Novel> novels = new ArrayList<>();
    private final OnNovelClickListener listener;

    public NovelAdapter(OnNovelClickListener listener) {
        this.listener = listener;
    }

    /**
     * Replaces the list using DiffUtil so only the changed rows are re-bound.
     * Diff criteria: novelId (identity), title + coverUrl (content change).
     */
    public void setNovels(List<Novel> newNovels) {
        final List<Novel> oldList = this.novels;
        final List<Novel> newList = newNovels != null ? newNovels : new ArrayList<>();

        DiffUtil.DiffResult result = DiffUtil.calculateDiff(
                new NovelDiffCallback(oldList, newList));

        this.novels = newList;
        result.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public NovelViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent, int viewType) {
        ItemNovelGridBinding binding = ItemNovelGridBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new NovelViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(
            @NonNull NovelViewHolder holder, int position) {
        holder.bind(novels.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return novels.size();
    }

    // ══ ViewHolder ═══════════════════════════════════════════

    static class NovelViewHolder extends RecyclerView.ViewHolder {

        private final ItemNovelGridBinding binding;

        NovelViewHolder(@NonNull ItemNovelGridBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(final Novel novel, final OnNovelClickListener listener) {
            binding.tvTitle.setText(novel.getTitle());
            binding.tvAuthor.setText(novel.getAuthorName());
            binding.chipGenre.setText(novel.getGenre());

            // Theme-aware placeholder derived from ?attr/colorSurfaceVariant
            int placeholderColor = MaterialColors.getColor(
                    itemView,
                    com.google.android.material.R.attr.colorSurfaceVariant);
            ColorDrawable placeholder = new ColorDrawable(placeholderColor);

            Glide.with(binding.ivCover.getContext())
                    .load(novel.getCoverUrl())
                    .placeholder(placeholder)
                    .error(placeholder)
                    .centerCrop()
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .into(binding.ivCover);

            binding.getRoot().setOnClickListener(v -> {
                if (listener != null) listener.onNovelClick(novel);
            });
        }
    }

    // ══ DiffUtil ═════════════════════════════════════════════

    /**
     * DiffUtil callback — determines which rows changed between two lists so
     * RecyclerView only animates/rebinds the rows that actually differ.
     *
     * areItemsTheSame():    same novelId  → same row identity
     * areContentsTheSame(): title + coverUrl unchanged → no rebind needed
     */
    private static class NovelDiffCallback extends DiffUtil.Callback {

        private final List<Novel> oldList;
        private final List<Novel> newList;

        NovelDiffCallback(List<Novel> oldList, List<Novel> newList) {
            this.oldList = oldList;
            this.newList = newList;
        }

        @Override public int getOldListSize() { return oldList.size(); }
        @Override public int getNewListSize() { return newList.size(); }

        @Override
        public boolean areItemsTheSame(int oldPos, int newPos) {
            return Objects.equals(
                    oldList.get(oldPos).getNovelId(),
                    newList.get(newPos).getNovelId());
        }

        @Override
        public boolean areContentsTheSame(int oldPos, int newPos) {
            Novel oldItem = oldList.get(oldPos);
            Novel newItem = newList.get(newPos);
            return Objects.equals(oldItem.getTitle(), newItem.getTitle())
                    && Objects.equals(oldItem.getCoverUrl(), newItem.getCoverUrl())
                    && Objects.equals(oldItem.getAuthorName(), newItem.getAuthorName())
                    && Objects.equals(oldItem.getGenre(), newItem.getGenre());
        }
    }
}
