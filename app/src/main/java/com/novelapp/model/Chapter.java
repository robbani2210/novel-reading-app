package com.novelapp.model;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.Exclude;
import com.google.firebase.firestore.IgnoreExtraProperties;
import com.google.firebase.firestore.ServerTimestamp;

/**
 * Chapter.java — Firestore model representing one chapter of a novel.
 *
 * Stored in Firestore collection: "chapters/{chapterId}"
 *
 * - Created/edited by Authors via ChapterEditorActivity
 * - Listed in NovelDetailActivity (chapter list)
 * - Content is displayed in ReadingActivity via ViewPager2
 *
 * Query pattern: chapters WHERE novelId == "xxx" ORDER BY chapterNumber ASC
 *
 * Firebase requires an empty no-arg constructor for
 * automatic deserialization via DocumentSnapshot.toObject().
 */
@IgnoreExtraProperties
public class Chapter {

    // ── Fields ────────────────────────────────────────────────

    /**
     * Firestore document ID — auto-generated on creation.
     * @Exclude prevents double-writing to Firestore.
     */
    @Exclude
    private String chapterId;

    /**
     * Parent novel's Firestore document ID.
     * Used to query all chapters belonging to a novel.
     */
    private String novelId;

    /**
     * Sequential chapter number (1, 2, 3, …).
     * Used for ordering and display ("Chapter 1", "Chapter 2").
     */
    private int chapterNumber;

    /**
     * Chapter title (e.g., "The Beginning", "A Dark Night").
     * Displayed in the chapter list and reading screen toolbar.
     */
    private String title;

    /**
     * Full text content of the chapter.
     * Rendered in ReadingActivity with customizable font/theme.
     * Firestore supports up to 1MB per document field.
     */
    private String content;

    /**
     * Server-side creation/update timestamp.
     * @ServerTimestamp fills this automatically on the server.
     */
    @ServerTimestamp
    private Timestamp timestamp;

    // ── Constructors ──────────────────────────────────────────

    /**
     * Required empty constructor for Firebase Firestore
     * deserialization (DocumentSnapshot.toObject()).
     */
    public Chapter() {
        // Required by Firebase
    }

    /**
     * Full constructor used when an Author saves a chapter
     * from ChapterEditorActivity.
     *
     * @param novelId       Parent novel's Firestore document ID
     * @param chapterNumber Sequential chapter number
     * @param title         Chapter title
     * @param content       Full chapter text content
     */
    public Chapter(String novelId, int chapterNumber,
                   String title, String content) {
        this.novelId = novelId;
        this.chapterNumber = chapterNumber;
        this.title = title;
        this.content = content;
    }

    // ── Getters ───────────────────────────────────────────────

    @Exclude
    public String getChapterId() {
        return chapterId;
    }

    public String getNovelId() {
        return novelId;
    }

    public int getChapterNumber() {
        return chapterNumber;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public Timestamp getTimestamp() {
        return timestamp;
    }

    // ── Setters ───────────────────────────────────────────────

    @Exclude
    public void setChapterId(String chapterId) {
        this.chapterId = chapterId;
    }

    public void setNovelId(String novelId) {
        this.novelId = novelId;
    }

    public void setChapterNumber(int chapterNumber) {
        this.chapterNumber = chapterNumber;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public void setTimestamp(Timestamp timestamp) {
        this.timestamp = timestamp;
    }

    // ── Helpers ───────────────────────────────────────────────

    /**
     * Returns a formatted label like "Chapter 3 — The Dark Forest".
     * @Exclude prevents this computed field from being written to Firestore.
     */
    @Exclude
    public String getFormattedTitle() {
        return "Chapter " + chapterNumber + (title != null && !title.isEmpty()
                ? " — " + title : "");
    }

    /**
     * Returns approximate word count of chapter content.
     * @Exclude prevents this from being stored in Firestore.
     */
    @Exclude
    public int getWordCount() {
        if (content == null || content.trim().isEmpty()) return 0;
        return content.trim().split("\\s+").length;
    }

    /**
     * Returns estimated reading time in minutes (avg 200 words/min).
     * @Exclude prevents this from being stored in Firestore.
     */
    @Exclude
    public int getEstimatedReadingMinutes() {
        return Math.max(1, getWordCount() / 200);
    }

    @Override
    public String toString() {
        return "Chapter{chapterId='" + chapterId + "', novelId='" + novelId
                + "', chapterNumber=" + chapterNumber
                + ", title='" + title + "'}";
    }
}
