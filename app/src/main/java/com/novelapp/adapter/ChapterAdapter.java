package com.novelapp.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.novelapp.databinding.ItemChapterBinding;
import com.novelapp.model.Chapter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * ChapterAdapter.java — Shared RecyclerView adapter for a novel's chapter list.
 *
 * Used by NovelDetailActivity (reader) and AuthorDashboardFragment (future
 * chapter-management hook). Layout: item_chapter.xml.
 *
 * Each row shows:
 *   - "Ch. N" short label (tvChapterNumber, colorPrimary)
 *   - Chapter title     (tvChapterTitle)
 *   - Reading stats     (tvReadingTime, e.g., "~12 min read · 2,400 words")
 *
 * Uses DiffUtil.calculateDiff() for efficient updates — chapters are animated
 * in/out instead of the full list redrawing.
 *
 * String keys (add to res/values/strings.xml in STEP 10):
 *   label_chapter_short   ("Ch. %1$d")
 *   label_reading_time    ("~%1$d min read · %2$s words")
 */
public class ChapterAdapter
        extends RecyclerView.Adapter<ChapterAdapter.ChapterViewHolder> {

    /** Click callback — receives the Chapter whose row was tapped. */
    public interface OnChapterClickListener {
        void onChapterClick(Chapter chapter);
    }

    private List<Chapter> chapters = new ArrayList<>();
    private final OnChapterClickListener listener;

    public ChapterAdapter(OnChapterClickListener listener) {
        this.listener = listener;
    }

    /**
     * Replaces the chapter list using DiffUtil for animated, efficient updates.
     * Diff criteria: chapterId (identity), chapterNumber + title (content change).
     */
    public void setChapters(List<Chapter> newChapters) {
        final List<Chapter> oldList = this.chapters;
        final List<Chapter> newList = newChapters != null ? newChapters : new ArrayList<>();

        DiffUtil.DiffResult result = DiffUtil.calculateDiff(
                new ChapterDiffCallback(oldList, newList));

        this.chapters = newList;
        result.dispatchUpdatesTo(this);
    }

    @NonNull
    @Override
    public ChapterViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent, int viewType) {
        ItemChapterBinding binding = ItemChapterBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ChapterViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ChapterViewHolder holder, int position) {
        holder.bind(chapters.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return chapters.size();
    }

    // ══ ViewHolder ═══════════════════════════════════════════

    static class ChapterViewHolder extends RecyclerView.ViewHolder {

        private final ItemChapterBinding binding;

        ChapterViewHolder(@NonNull ItemChapterBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(final Chapter chapter, final OnChapterClickListener listener) {
            // "Ch. N" short label
            binding.tvChapterNumber.setText(
                    binding.getRoot().getContext().getString(
                            com.novelapp.R.string.label_chapter_short,
                            chapter.getChapterNumber()));

            // Use the model's formatted title — shows "The Dark Forest" only
            // (tvChapterNumber already shows "Ch. N") to avoid duplication.
            String title = chapter.getTitle() != null ? chapter.getTitle() : "";
            binding.tvChapterTitle.setText(title);

            // Reading stats row: "~12 min read · 2,400 words"
            int minutes = chapter.getEstimatedReadingMinutes();
            int wordCount = chapter.getWordCount();
            String formattedWords = String.format(java.util.Locale.getDefault(),
                    "%,d", wordCount);
            binding.tvReadingTime.setText(
                    binding.getRoot().getContext().getString(
                            com.novelapp.R.string.label_reading_time,
                            minutes, formattedWords));

            binding.getRoot().setOnClickListener(v -> {
                if (listener != null) listener.onChapterClick(chapter);
            });
        }
    }

    // ══ DiffUtil ═════════════════════════════════════════════

    private static class ChapterDiffCallback extends DiffUtil.Callback {

        private final List<Chapter> oldList;
        private final List<Chapter> newList;

        ChapterDiffCallback(List<Chapter> oldList, List<Chapter> newList) {
            this.oldList = oldList;
            this.newList = newList;
        }

        @Override public int getOldListSize() { return oldList.size(); }
        @Override public int getNewListSize() { return newList.size(); }

        @Override
        public boolean areItemsTheSame(int oldPos, int newPos) {
            return Objects.equals(
                    oldList.get(oldPos).getChapterId(),
                    newList.get(newPos).getChapterId());
        }

        @Override
        public boolean areContentsTheSame(int oldPos, int newPos) {
            Chapter oldItem = oldList.get(oldPos);
            Chapter newItem = newList.get(newPos);
            return oldItem.getChapterNumber() == newItem.getChapterNumber()
                    && Objects.equals(oldItem.getTitle(),   newItem.getTitle())
                    && Objects.equals(oldItem.getContent(), newItem.getContent());
        }
    }
}
