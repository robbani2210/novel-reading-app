package com.novelapp.viewmodel;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.google.android.gms.tasks.OnCompleteListener;
import com.novelapp.db.AppDatabase;
import com.novelapp.db.BookmarkDao;
import com.novelapp.model.Bookmark;
import com.novelapp.model.Chapter;
import com.novelapp.model.Novel;
import com.novelapp.repository.NovelRepository;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * NovelViewModel.java — MVVM bridge between the UI layer and data layer.
 *
 * Responsibilities:
 *   - Exposes LiveData from NovelRepository (Firestore: novels, chapters)
 *   - Exposes LiveData from BookmarkDao (Room: bookmarks)
 *   - Routes write operations to NovelRepository and BookmarkDao
 *   - Runs all Room (BookmarkDao) write operations on a background thread
 *     via a single-thread ExecutorService (Room forbids main-thread writes)
 *   - Survives configuration changes (screen rotation) — the UI
 *     re-subscribes to the same LiveData without re-fetching from Firestore
 *
 * Lifecycle: Created by ViewModelProvider; destroyed when the host
 * Activity/Fragment is finished (not rotated). onCleared() cleans up
 * Firestore listeners and the ExecutorService.
 *
 * Usage (in Fragment/Activity):
 *   NovelViewModel vm = new ViewModelProvider(this).get(NovelViewModel.class);
 *   vm.getAllPublishedNovels().observe(getViewLifecycleOwner(), novels -> { ... });
 */
public class NovelViewModel extends AndroidViewModel {

    // ── Dependencies ──────────────────────────────────────────
    private final NovelRepository novelRepository;
    private final BookmarkDao     bookmarkDao;

    /**
     * Single-thread executor for all Room database write operations.
     * Room does not allow reads/writes on the main (UI) thread.
     * Using a single thread ensures writes are sequential and ordered.
     */
    private final ExecutorService executorService;

    // ── Constructor ───────────────────────────────────────────

    /**
     * Called by ViewModelProvider. Application context is used to
     * initialize the Room AppDatabase singleton without leaking Activity context.
     *
     * @param application The Application instance (from AndroidViewModel)
     */
    public NovelViewModel(@NonNull Application application) {
        super(application);
        novelRepository  = NovelRepository.getInstance();
        bookmarkDao      = AppDatabase.getInstance(application).bookmarkDao();
        executorService  = Executors.newSingleThreadExecutor();
    }

    // ── LiveData: Published Novels ────────────────────────────

    /**
     * All published novels ordered by newest first.
     * Powers HomeFragment (featured section) and BrowseFragment (grid).
     * Real-time Firestore listener — updates automatically.
     *
     * @return LiveData<List<Novel>>
     */
    public LiveData<List<Novel>> getAllPublishedNovels() {
        return novelRepository.getAllPublishedNovels();
    }

    // ── LiveData: Author's Novels ─────────────────────────────

    /**
     * All novels (published + unpublished) for a specific author.
     * Powers AuthorDashboardFragment.
     *
     * @param authorId Firebase Auth UID of the author
     * @return LiveData<List<Novel>>
     */
    public LiveData<List<Novel>> getNovelsByAuthor(String authorId) {
        return novelRepository.getNovelsByAuthor(authorId);
    }

    // ── LiveData: Single Novel ────────────────────────────────

    /**
     * Real-time data for a single novel by Firestore document ID.
     * Powers NovelDetailActivity (cover, title, synopsis, author, chapter count).
     *
     * @param novelId Firestore document ID
     * @return LiveData<Novel>
     */
    public LiveData<Novel> getNovelById(String novelId) {
        return novelRepository.getNovelById(novelId);
    }

    // ── LiveData: Chapters by Novel ───────────────────────────

    /**
     * All chapters for a novel, ordered by chapterNumber ASC.
     * Powers NovelDetailActivity (chapter list) and ReadingActivity (ViewPager2 pages).
     *
     * @param novelId Firestore document ID of the parent novel
     * @return LiveData<List<Chapter>>
     */
    public LiveData<List<Chapter>> getChaptersByNovel(String novelId) {
        return novelRepository.getChaptersByNovel(novelId);
    }

    // ── LiveData: Single Chapter ──────────────────────────────

    /**
     * Real-time data for a single chapter.
     * Powers ReadingActivity when opening a specific chapter by ID.
     *
     * @param novelId   Parent novel ID (for logging/validation)
     * @param chapterId Firestore document ID of the chapter
     * @return LiveData<Chapter>
     */
    public LiveData<Chapter> getChapterById(String novelId, String chapterId) {
        return novelRepository.getChapterById(novelId, chapterId);
    }

    // ── LiveData: Search ──────────────────────────────────────

    /**
     * Client-side filtered search results by novel title.
     * Powers BrowseFragment search bar.
     * Each call triggers a fresh Firestore fetch + filter pass.
     *
     * @param query Case-insensitive search string
     * @return LiveData<List<Novel>> filtered results
     */
    public LiveData<List<Novel>> searchNovels(String query) {
        return novelRepository.searchNovels(query);
    }

    // ── LiveData: Error & Loading ─────────────────────────────

    /**
     * Error message from Firestore/Storage operations.
     * Observed by Activities/Fragments to show Snackbar/Toast on error.
     *
     * @return LiveData<String> error message (null when no error)
     */
    public LiveData<String> getErrorMessage() {
        return novelRepository.errorMessage;
    }

    /**
     * Loading state from Firestore/Storage operations.
     * Observed by Activities/Fragments to show/hide ProgressBar.
     *
     * @return LiveData<Boolean> true = loading, false = done
     */
    public LiveData<Boolean> getIsLoading() {
        return novelRepository.isLoading;
    }

    // ── LiveData: Bookmarks (Room) ────────────────────────────

    /**
     * All bookmarks saved by a specific user, ordered by newest first.
     * Powers BookmarkFragment RecyclerView.
     * Room LiveData — automatically updates when bookmarks are added/removed.
     *
     * @param userId Firebase Auth UID of the Reader
     * @return LiveData<List<Bookmark>>
     */
    public LiveData<List<Bookmark>> getAllBookmarks(String userId) {
        return bookmarkDao.getAllBookmarks(userId);
    }

    /**
     * Reactive boolean — true if the user has bookmarked the given novel.
     * Powers NovelDetailActivity bookmark icon state (filled vs outline).
     *
     * @param userId  Firebase Auth UID of the Reader
     * @param novelId Firestore document ID of the novel
     * @return LiveData<Boolean>
     */
    public LiveData<Boolean> isBookmarked(String userId, String novelId) {
        return bookmarkDao.isBookmarked(userId, novelId);
    }

    /**
     * Total number of novels bookmarked by a user.
     * Displayed on ProfileFragment as "X Bookmarks".
     *
     * @param userId Firebase Auth UID of the Reader
     * @return LiveData<Integer>
     */
    public LiveData<Integer> getBookmarkCount(String userId) {
        return bookmarkDao.getBookmarkCount(userId);
    }

    // ── Actions: Novel Writes ─────────────────────────────────

    /**
     * Uploads a novel with an optional cover image.
     * Delegates to NovelRepository (Storage upload → Firestore save).
     *
     * @param novel          Novel object with all fields set
     * @param coverImageUri  Local URI of the cover image (nullable)
     * @param callback       Success/failure callback
     */
    public void uploadNovel(Novel novel, Uri coverImageUri,
                            OnCompleteListener<Void> callback) {
        novelRepository.uploadNovel(novel, coverImageUri, callback);
    }

    /**
     * Saves a new or existing chapter to Firestore.
     * Delegates to NovelRepository.
     *
     * @param chapter  Chapter object to save
     * @param callback Success/failure callback
     */
    public void saveChapter(Chapter chapter, OnCompleteListener<Void> callback) {
        novelRepository.saveChapter(chapter, callback);
    }

    /**
     * Deletes a single chapter from Firestore.
     *
     * @param novelId   Parent novel ID
     * @param chapterId Firestore document ID of the chapter
     * @param callback  Success/failure callback
     */
    public void deleteChapter(String novelId, String chapterId,
                              OnCompleteListener<Void> callback) {
        novelRepository.deleteChapter(novelId, chapterId, callback);
    }

    /**
     * Toggles the publish state of a novel.
     * true = visible to Readers; false = hidden (draft).
     *
     * @param novelId     Firestore document ID
     * @param isPublished New publish state
     * @param callback    Success/failure callback
     */
    public void togglePublish(String novelId, boolean isPublished,
                              OnCompleteListener<Void> callback) {
        novelRepository.togglePublish(novelId, isPublished, callback);
    }

    /**
     * Cascade-deletes a novel: cover image → all chapters → novel document.
     *
     * @param novelId  Firestore document ID of the novel to delete
     * @param callback Success/failure callback
     */
    public void deleteNovel(String novelId, OnCompleteListener<Void> callback) {
        novelRepository.deleteNovel(novelId, callback);
    }

    /**
     * Atomically increments the view count for a novel.
     * Called whenever NovelDetailActivity opens a novel.
     *
     * @param novelId Firestore document ID of the novel
     */
    public void incrementViewCount(String novelId) {
        novelRepository.incrementViewCount(novelId);
    }

    // ── Actions: Bookmark Writes (Room — Background Thread) ───

    /**
     * Inserts a new bookmark into the local Room database.
     *
     * IMPORTANT: Room write operations MUST run off the main thread.
     * This method submits the insert to a single-thread ExecutorService.
     *
     * @param bookmark Bookmark object to insert
     */
    public void insertBookmark(Bookmark bookmark) {
        executorService.execute(() -> bookmarkDao.insertBookmark(bookmark));
    }

    /**
     * Deletes a bookmark from the local Room database by object reference.
     * Room uses the @PrimaryKey (bookmarkId) to identify the row.
     *
     * @param bookmark Bookmark object to delete (must have valid bookmarkId)
     */
    public void deleteBookmark(Bookmark bookmark) {
        executorService.execute(() -> bookmarkDao.deleteBookmark(bookmark));
    }

    /**
     * Deletes a bookmark by userId + novelId — no need to fetch the object first.
     * Used when the user taps the bookmark icon in NovelDetailActivity to un-bookmark.
     *
     * @param userId  Firebase Auth UID of the Reader
     * @param novelId Firestore document ID of the novel
     */
    public void deleteBookmarkByNovelId(String userId, String novelId) {
        executorService.execute(() -> bookmarkDao.deleteByNovelId(userId, novelId));
    }

    // ── Lifecycle ─────────────────────────────────────────────

    /**
     * Called when the ViewModel is about to be destroyed (host Activity/Fragment finished).
     *
     * Cleanup:
     *   1. Removes all Firestore snapshot listeners (prevents memory leaks + billing)
     *   2. Shuts down the ExecutorService (waits for pending tasks to complete)
     */
    @Override
    protected void onCleared() {
        super.onCleared();
        // Remove Firestore real-time listeners
        novelRepository.removeListeners();
        // Gracefully shut down the background thread executor
        // (completes any pending Room operations before terminating)
        executorService.shutdown();
    }
}
