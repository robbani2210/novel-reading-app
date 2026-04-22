package com.novelapp.db;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.novelapp.model.Bookmark;

import java.util.List;

/**
 * BookmarkDao.java — Room Data Access Object for the "bookmarks" table.
 *
 * Provides all database operations for bookmark management:
 *   - Insert / Delete bookmarks
 *   - Query bookmarks by userId
 *   - Check if a specific novel is bookmarked
 *   - Count total bookmarks per user
 *
 * All LiveData-returning methods are automatically observed by
 * BookmarkFragment and NovelDetailActivity via NovelViewModel,
 * ensuring the UI updates automatically when data changes.
 */
@Dao
public interface BookmarkDao {

    // ── Insert ────────────────────────────────────────────────

    /**
     * Insert a new bookmark into the local Room database.
     *
     * OnConflictStrategy.REPLACE: if a bookmark with the same
     * bookmarkId already exists, it will be replaced. Since
     * bookmarkId is autoGenerate=true, this effectively acts
     * as an upsert (safe for duplicate-prevention logic).
     *
     * Usage:
     *   Bookmark b = new Bookmark(userId, novelId, novelTitle, coverUrl);
     *   bookmarkDao.insertBookmark(b);  // called on background thread
     *
     * @param bookmark The Bookmark object to insert
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertBookmark(Bookmark bookmark);

    // ── Delete ────────────────────────────────────────────────

    /**
     * Delete a specific bookmark by its object reference.
     * Room matches the bookmark using its @PrimaryKey (bookmarkId).
     *
     * Usage:
     *   bookmarkDao.deleteBookmark(existingBookmark);
     *
     * @param bookmark The Bookmark object to delete (must have valid bookmarkId)
     */
    @Delete
    void deleteBookmark(Bookmark bookmark);

    /**
     * Delete a bookmark by userId + novelId combination.
     * Used when the user taps the bookmark icon to un-bookmark a novel
     * without needing to fetch the full Bookmark object first.
     *
     * Usage:
     *   bookmarkDao.deleteByNovelId(currentUserId, novelId);
     *
     * @param userId  Firebase Auth UID of the current Reader
     * @param novelId Firestore document ID of the novel to un-bookmark
     */
    @Query("DELETE FROM bookmarks WHERE user_id = :userId AND novel_id = :novelId")
    void deleteByNovelId(String userId, String novelId);

    // ── Query: All Bookmarks ──────────────────────────────────

    /**
     * Retrieve all bookmarks saved by a specific user,
     * ordered by most recently saved first (saved_at DESC).
     *
     * Returns LiveData — BookmarkFragment observes this and
     * automatically refreshes the RecyclerView when data changes.
     *
     * Usage (in ViewModel):
     *   LiveData<List<Bookmark>> bookmarks = bookmarkDao.getAllBookmarks(userId);
     *
     * @param userId Firebase Auth UID of the Reader
     * @return LiveData list of all bookmarks, newest first
     */
    @Query("SELECT * FROM bookmarks WHERE user_id = :userId ORDER BY saved_at DESC")
    LiveData<List<Bookmark>> getAllBookmarks(String userId);

    // ── Query: Is Bookmarked ──────────────────────────────────

    /**
     * Check whether a specific novel is bookmarked by the current user.
     * Returns LiveData<Boolean> so NovelDetailActivity can reactively
     * update the bookmark icon (filled vs outline) in real time.
     *
     * Implementation note: COUNT(*) > 0 returns 1 (true) if a matching
     * row exists, 0 (false) otherwise. Room automatically converts
     * the integer result to Boolean.
     *
     * Usage (in ViewModel):
     *   LiveData<Boolean> isBookmarked = bookmarkDao.isBookmarked(userId, novelId);
     *   isBookmarked.observe(this, bookmarked -> {
     *       bookmarkIcon.setImageResource(bookmarked
     *           ? R.drawable.ic_bookmark_filled
     *           : R.drawable.ic_bookmark_outline);
     *   });
     *
     * @param userId  Firebase Auth UID of the Reader
     * @param novelId Firestore document ID of the novel
     * @return LiveData<Boolean> — true if bookmarked, false otherwise
     */
    @Query("SELECT COUNT(*) > 0 FROM bookmarks WHERE user_id = :userId AND novel_id = :novelId")
    LiveData<Boolean> isBookmarked(String userId, String novelId);

    // ── Query: Bookmark Count ─────────────────────────────────

    /**
     * Get the total number of novels bookmarked by a specific user.
     * Displayed in ProfileFragment as "X Bookmarks".
     *
     * Returns LiveData<Integer> so the count updates automatically
     * when bookmarks are added or removed.
     *
     * Usage (in ViewModel):
     *   LiveData<Integer> count = bookmarkDao.getBookmarkCount(userId);
     *   count.observe(this, c -> tvBookmarkCount.setText(c + " Bookmarks"));
     *
     * @param userId Firebase Auth UID of the Reader
     * @return LiveData<Integer> — total number of bookmarks for this user
     */
    @Query("SELECT COUNT(*) FROM bookmarks WHERE user_id = :userId")
    LiveData<Integer> getBookmarkCount(String userId);
}
