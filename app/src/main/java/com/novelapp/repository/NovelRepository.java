package com.novelapp.repository;

import android.net.Uri;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import com.novelapp.model.Chapter;
import com.novelapp.model.Novel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * NovelRepository.java — Single source of truth for all Novel and Chapter data.
 *
 * Handles:
 *   - Firestore reads/writes for novels and chapters
 *   - Firebase Storage uploads for novel cover images
 *   - LiveData wrapping of Firestore real-time snapshot listeners
 *   - Loading and error state broadcasting
 *
 * Architecture: Singleton — obtained via getInstance().
 * ViewModel calls removeListeners() in onCleared() to prevent memory leaks.
 *
 * Firestore collections:
 *   "novels"   — Novel documents, doc ID = novelId
 *   "chapters" — Chapter documents, doc ID = chapterId, filtered by novelId field
 */
public class NovelRepository {

    private static final String TAG = "NovelRepository";

    // ── Firestore Collection Names ────────────────────────────
    // Centralised here — will move to Constants.java in STEP 9
    private static final String COLLECTION_NOVELS   = "novels";
    private static final String COLLECTION_CHAPTERS = "chapters";
    private static final String STORAGE_COVERS_PATH = "covers/";

    // ── Firebase Instances ────────────────────────────────────
    private final FirebaseFirestore db;
    private final FirebaseStorage   storage;

    // ── Singleton ─────────────────────────────────────────────
    private static volatile NovelRepository instance;

    // ── LiveData (exposed to ViewModel) ───────────────────────

    /** All published novels for the Home / Browse screen */
    private final MutableLiveData<List<Novel>> publishedNovelsLiveData = new MutableLiveData<>();

    /** Novels belonging to a specific author (for Author Dashboard) */
    private final MutableLiveData<List<Novel>> authorNovelsLiveData = new MutableLiveData<>();

    /** Single novel detail for NovelDetailActivity */
    private final MutableLiveData<Novel> novelDetailLiveData = new MutableLiveData<>();

    /** Chapters belonging to a specific novel */
    private final MutableLiveData<List<Chapter>> chaptersLiveData = new MutableLiveData<>();

    /** Single chapter content for ReadingActivity */
    private final MutableLiveData<Chapter> chapterDetailLiveData = new MutableLiveData<>();

    /** Client-side filtered search results */
    private final MutableLiveData<List<Novel>> searchResultsLiveData = new MutableLiveData<>();

    /** Broadcasts error messages to the UI layer */
    public final MutableLiveData<String> errorMessage = new MutableLiveData<>();

    /** Broadcasts loading state — drives progress bars in the UI */
    public final MutableLiveData<Boolean> isLoading = new MutableLiveData<>();

    // ── Snapshot Listener References (for cleanup) ────────────
    private ListenerRegistration publishedNovelsListener;
    private ListenerRegistration authorNovelsListener;
    private ListenerRegistration novelDetailListener;
    private ListenerRegistration chaptersListener;
    private ListenerRegistration chapterDetailListener;

    // ── Constructor ───────────────────────────────────────────

    private NovelRepository() {
        db      = FirebaseFirestore.getInstance();
        storage = FirebaseStorage.getInstance();
    }

    /**
     * Returns the singleton NovelRepository instance.
     * Thread-safe via double-checked locking.
     */
    public static NovelRepository getInstance() {
        if (instance == null) {
            synchronized (NovelRepository.class) {
                if (instance == null) {
                    instance = new NovelRepository();
                }
            }
        }
        return instance;
    }

    // ── Read: Published Novels ────────────────────────────────

    /**
     * Returns all published novels ordered by newest first.
     * Uses a real-time Firestore snapshot listener — the LiveData
     * updates automatically when any novel's data changes.
     *
     * Only novels where isPublished == true are returned,
     * so unpublished author drafts are never shown to Readers.
     *
     * @return LiveData<List<Novel>> auto-updating list of published novels
     */
    public LiveData<List<Novel>> getAllPublishedNovels() {
        // Remove stale listener before registering a new one
        if (publishedNovelsListener != null) {
            publishedNovelsListener.remove();
        }

        isLoading.postValue(true);

        try {
            publishedNovelsListener = db.collection(COLLECTION_NOVELS)
                    .whereEqualTo("published", true)
                    .orderBy("timestamp", Query.Direction.DESCENDING)
                    .addSnapshotListener((snapshots, error) -> {
                        isLoading.postValue(false);

                        if (error != null) {
                            Log.e(TAG, "getAllPublishedNovels error", error);
                            errorMessage.postValue("Failed to load novels: " + error.getMessage());
                            return;
                        }

                        if (snapshots == null) {
                            publishedNovelsLiveData.postValue(new ArrayList<>());
                            return;
                        }

                        // Convert each Firestore document to a Novel POJO
                        List<Novel> novels = new ArrayList<>();
                        for (QueryDocumentSnapshot doc : snapshots) {
                            try {
                                Novel novel = doc.toObject(Novel.class);
                                novel.setNovelId(doc.getId()); // Manually set the doc ID
                                novels.add(novel);
                            } catch (Exception e) {
                                Log.e(TAG, "Error parsing novel doc: " + doc.getId(), e);
                            }
                        }
                        publishedNovelsLiveData.postValue(novels);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error setting up novels listener: " + e.getMessage());
        }

        return publishedNovelsLiveData;
    }

    // ── Read: Author's Novels ─────────────────────────────────

    /**
     * Returns all novels created by a specific author (published + unpublished).
     * Used in AuthorDashboardFragment to show the author's full catalogue.
     *
     * @param authorId Firebase Auth UID of the author
     * @return LiveData<List<Novel>> auto-updating list of the author's novels
     */
    public LiveData<List<Novel>> getNovelsByAuthor(String authorId) {
        if (authorNovelsListener != null) {
            authorNovelsListener.remove();
        }

        isLoading.postValue(true);

        try {
            authorNovelsListener = db.collection(COLLECTION_NOVELS)
                    .whereEqualTo("authorId", authorId)
                    .orderBy("timestamp", Query.Direction.DESCENDING)
                    .addSnapshotListener((snapshots, error) -> {
                        isLoading.postValue(false);

                        if (error != null) {
                            Log.e(TAG, "getNovelsByAuthor error", error);
                            errorMessage.postValue("Failed to load your novels: " + error.getMessage());
                            return;
                        }

                        List<Novel> novels = new ArrayList<>();
                        if (snapshots != null) {
                            for (QueryDocumentSnapshot doc : snapshots) {
                                try {
                                    Novel novel = doc.toObject(Novel.class);
                                    novel.setNovelId(doc.getId());
                                    novels.add(novel);
                                } catch (Exception e) {
                                    Log.e(TAG, "Error parsing author novel: " + doc.getId(), e);
                                }
                            }
                        }
                        authorNovelsLiveData.postValue(novels);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error loading author novels: " + e.getMessage());
        }

        return authorNovelsLiveData;
    }

    // ── Read: Single Novel ────────────────────────────────────

    /**
     * Returns real-time data for a single novel by its Firestore document ID.
     * Used in NovelDetailActivity to display cover, title, synopsis, etc.
     *
     * @param novelId Firestore document ID of the novel
     * @return LiveData<Novel> auto-updating single novel
     */
    public LiveData<Novel> getNovelById(String novelId) {
        if (novelDetailListener != null) {
            novelDetailListener.remove();
        }

        isLoading.postValue(true);

        try {
            novelDetailListener = db.collection(COLLECTION_NOVELS)
                    .document(novelId)
                    .addSnapshotListener((doc, error) -> {
                        isLoading.postValue(false);

                        if (error != null) {
                            Log.e(TAG, "getNovelById error", error);
                            errorMessage.postValue("Failed to load novel: " + error.getMessage());
                            return;
                        }

                        if (doc != null && doc.exists()) {
                            try {
                                Novel novel = doc.toObject(Novel.class);
                                if (novel != null) {
                                    novel.setNovelId(doc.getId());
                                    novelDetailLiveData.postValue(novel);
                                }
                            } catch (Exception e) {
                                Log.e(TAG, "Error parsing novel: " + novelId, e);
                                errorMessage.postValue("Error loading novel details.");
                            }
                        } else {
                            novelDetailLiveData.postValue(null);
                        }
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error setting up novel listener: " + e.getMessage());
        }

        return novelDetailLiveData;
    }

    // ── Read: Chapters by Novel ───────────────────────────────

    /**
     * Returns all chapters for a novel, ordered by chapterNumber ASC.
     * Used in NovelDetailActivity (chapter list) and ReadingActivity (ViewPager2 pages).
     *
     * @param novelId Firestore document ID of the parent novel
     * @return LiveData<List<Chapter>> ordered chapter list
     */
    public LiveData<List<Chapter>> getChaptersByNovel(String novelId) {
        if (chaptersListener != null) {
            chaptersListener.remove();
        }

        isLoading.postValue(true);

        try {
            chaptersListener = db.collection(COLLECTION_CHAPTERS)
                    .whereEqualTo("novelId", novelId)
                    .orderBy("chapterNumber", Query.Direction.ASCENDING)
                    .addSnapshotListener((snapshots, error) -> {
                        isLoading.postValue(false);

                        if (error != null) {
                            Log.e(TAG, "getChaptersByNovel error", error);
                            errorMessage.postValue("Failed to load chapters: " + error.getMessage());
                            return;
                        }

                        List<Chapter> chapters = new ArrayList<>();
                        if (snapshots != null) {
                            for (QueryDocumentSnapshot doc : snapshots) {
                                try {
                                    Chapter chapter = doc.toObject(Chapter.class);
                                    chapter.setChapterId(doc.getId());
                                    chapters.add(chapter);
                                } catch (Exception e) {
                                    Log.e(TAG, "Error parsing chapter: " + doc.getId(), e);
                                }
                            }
                        }
                        chaptersLiveData.postValue(chapters);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error loading chapters: " + e.getMessage());
        }

        return chaptersLiveData;
    }

    // ── Read: Single Chapter ──────────────────────────────────

    /**
     * Returns real-time data for a single chapter by its document ID.
     * Used in ReadingActivity when opening a specific chapter directly.
     *
     * @param novelId   Parent novel ID (used for validation logging)
     * @param chapterId Firestore document ID of the chapter
     * @return LiveData<Chapter> auto-updating single chapter
     */
    public LiveData<Chapter> getChapterById(String novelId, String chapterId) {
        if (chapterDetailListener != null) {
            chapterDetailListener.remove();
        }

        isLoading.postValue(true);

        try {
            chapterDetailListener = db.collection(COLLECTION_CHAPTERS)
                    .document(chapterId)
                    .addSnapshotListener((doc, error) -> {
                        isLoading.postValue(false);

                        if (error != null) {
                            Log.e(TAG, "getChapterById error [novel=" + novelId + "]", error);
                            errorMessage.postValue("Failed to load chapter: " + error.getMessage());
                            return;
                        }

                        if (doc != null && doc.exists()) {
                            try {
                                Chapter chapter = doc.toObject(Chapter.class);
                                if (chapter != null) {
                                    chapter.setChapterId(doc.getId());
                                    chapterDetailLiveData.postValue(chapter);
                                }
                            } catch (Exception e) {
                                Log.e(TAG, "Error parsing chapter: " + chapterId, e);
                            }
                        } else {
                            chapterDetailLiveData.postValue(null);
                        }
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error loading chapter: " + e.getMessage());
        }

        return chapterDetailLiveData;
    }

    // ── Write: Upload Novel (Cover + Firestore) ───────────────

    /**
     * Uploads a novel to Firestore with a cover image.
     *
     * Two-step process:
     *   1. Upload cover image to Firebase Storage → get download URL
     *   2. Set coverUrl on the Novel object → save to Firestore
     *
     * If coverImageUri is null, the novel is saved without a cover.
     *
     * @param novel          Novel object with all fields set (except coverUrl)
     * @param coverImageUri  Local URI of the cover image to upload (nullable)
     * @param callback       Called on success or failure (check task.isSuccessful())
     */
    public void uploadNovel(Novel novel, Uri coverImageUri, OnCompleteListener<Void> callback) {
        isLoading.postValue(true);

        if (coverImageUri != null) {
            // Step 1: Upload cover image to Firebase Storage
            String fileName = STORAGE_COVERS_PATH + UUID.randomUUID().toString() + ".jpg";
            StorageReference coverRef = storage.getReference().child(fileName);

            try {
                coverRef.putFile(coverImageUri)
                        .addOnSuccessListener(taskSnapshot -> {
                            // Step 2: Get public download URL
                            coverRef.getDownloadUrl()
                                    .addOnSuccessListener(uri -> {
                                        novel.setCoverUrl(uri.toString());
                                        // Step 3: Save Novel to Firestore
                                        saveNovelToFirestore(novel, callback);
                                    })
                                    .addOnFailureListener(e -> {
                                        isLoading.postValue(false);
                                        Log.e(TAG, "Failed to get cover download URL", e);
                                        errorMessage.postValue("Failed to get cover URL: " + e.getMessage());
                                        // Notify callback with a failed task wrapper
                                        notifyFailure(callback, e);
                                    });
                        })
                        .addOnFailureListener(e -> {
                            isLoading.postValue(false);
                            Log.e(TAG, "Cover image upload failed", e);
                            errorMessage.postValue("Cover upload failed: " + e.getMessage());
                            notifyFailure(callback, e);
                        });
            } catch (Exception e) {
                isLoading.postValue(false);
                errorMessage.postValue("Error starting cover upload: " + e.getMessage());
                notifyFailure(callback, e);
            }
        } else {
            // No cover image — save directly to Firestore
            saveNovelToFirestore(novel, callback);
        }
    }

    /**
     * Internal helper — saves a Novel document to Firestore.
     * Called after the cover upload is complete (or immediately if no cover).
     */
    private void saveNovelToFirestore(Novel novel, OnCompleteListener<Void> callback) {
        try {
            db.collection(COLLECTION_NOVELS)
                    .add(novel)
                    .addOnSuccessListener(docRef -> {
                        isLoading.postValue(false);
                        Log.d(TAG, "Novel saved with ID: " + docRef.getId());
                        // Signal success to caller via a void task
                        Tasks.forResult((Void) null)
                                .addOnCompleteListener(task -> {
                                    if (callback != null) callback.onComplete(task);
                                });
                    })
                    .addOnFailureListener(e -> {
                        isLoading.postValue(false);
                        Log.e(TAG, "Failed to save novel to Firestore", e);
                        errorMessage.postValue("Failed to save novel: " + e.getMessage());
                        notifyFailure(callback, e);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error saving novel: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    // ── Write: Save / Update Chapter ─────────────────────────

    /**
     * Saves a new chapter or updates an existing one.
     *
     * - If chapter.getChapterId() is null → creates a new document (auto-ID)
     * - If chapter.getChapterId() is set  → overwrites the existing document
     *
     * @param chapter  Chapter object with all fields set
     * @param callback Called on success or failure
     */
    public void saveChapter(Chapter chapter, OnCompleteListener<Void> callback) {
        isLoading.postValue(true);

        try {
            Task<Void> task;

            if (chapter.getChapterId() == null || chapter.getChapterId().isEmpty()) {
                // New chapter — auto-generate Firestore document ID
                task = db.collection(COLLECTION_CHAPTERS)
                        .document()            // Let Firestore generate ID
                        .set(chapter);
            } else {
                // Existing chapter — overwrite with updated content
                task = db.collection(COLLECTION_CHAPTERS)
                        .document(chapter.getChapterId())
                        .set(chapter);
            }

            task.addOnCompleteListener(result -> {
                isLoading.postValue(false);
                if (!result.isSuccessful() && result.getException() != null) {
                    Log.e(TAG, "Failed to save chapter", result.getException());
                    errorMessage.postValue("Failed to save chapter: "
                            + result.getException().getMessage());
                }
                if (callback != null) callback.onComplete(result);
            });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error saving chapter: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    // ── Write: Delete Chapter ─────────────────────────────────

    /**
     * Deletes a single chapter from Firestore.
     *
     * @param novelId   Parent novel ID (used for logging)
     * @param chapterId Firestore document ID of the chapter to delete
     * @param callback  Called on success or failure
     */
    public void deleteChapter(String novelId, String chapterId,
                              OnCompleteListener<Void> callback) {
        isLoading.postValue(true);

        try {
            db.collection(COLLECTION_CHAPTERS)
                    .document(chapterId)
                    .delete()
                    .addOnCompleteListener(task -> {
                        isLoading.postValue(false);
                        if (!task.isSuccessful() && task.getException() != null) {
                            Log.e(TAG, "Failed to delete chapter [novel=" + novelId + "]",
                                    task.getException());
                            errorMessage.postValue("Failed to delete chapter: "
                                    + task.getException().getMessage());
                        }
                        if (callback != null) callback.onComplete(task);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error deleting chapter: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    // ── Write: Toggle Publish ─────────────────────────────────

    /**
     * Toggles the isPublished flag on a novel document.
     * Only updates the single "published" field — no full document rewrite.
     *
     * @param novelId     Firestore document ID of the novel
     * @param isPublished true to publish (visible to Readers), false to unpublish
     * @param callback    Called on success or failure
     */
    public void togglePublish(String novelId, boolean isPublished,
                              OnCompleteListener<Void> callback) {
        try {
            db.collection(COLLECTION_NOVELS)
                    .document(novelId)
                    .update("published", isPublished)
                    .addOnCompleteListener(task -> {
                        if (!task.isSuccessful() && task.getException() != null) {
                            Log.e(TAG, "Failed to toggle publish", task.getException());
                            errorMessage.postValue("Failed to update publish status: "
                                    + task.getException().getMessage());
                        }
                        if (callback != null) callback.onComplete(task);
                    });
        } catch (Exception e) {
            errorMessage.postValue("Error toggling publish: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    // ── Write: Increment View Count ───────────────────────────

    /**
     * Atomically increments the viewCount field by 1 on a novel.
     * Called when NovelDetailActivity opens a novel.
     * Uses FieldValue.increment() — safe for concurrent updates (no race conditions).
     *
     * @param novelId Firestore document ID of the novel
     */
    public void incrementViewCount(String novelId) {
        try {
            db.collection(COLLECTION_NOVELS)
                    .document(novelId)
                    .update("viewCount", FieldValue.increment(1))
                    .addOnFailureListener(e ->
                            Log.e(TAG, "Failed to increment viewCount for: " + novelId, e));
        } catch (Exception e) {
            Log.e(TAG, "Error incrementing viewCount", e);
        }
    }

    // ── Search: Client-side Filtering ────────────────────────

    /**
     * Searches novels by title using client-side filtering.
     *
     * Firestore does not support native full-text search, so this method:
     *   1. Fetches all published novels (one-time get, not snapshot listener)
     *   2. Filters client-side by checking if the title contains the query
     *      (case-insensitive)
     *   3. Posts filtered results to searchResultsLiveData
     *
     * For production with large datasets, consider Algolia or Firestore
     * array-contains queries on indexed title tokens.
     *
     * @param query Search string (case-insensitive title match)
     * @return LiveData<List<Novel>> filtered list, updates on each search call
     */
    public LiveData<List<Novel>> searchNovels(String query) {
        isLoading.postValue(true);

        try {
            db.collection(COLLECTION_NOVELS)
                    .whereEqualTo("published", true)
                    .get()
                    .addOnSuccessListener(snapshots -> {
                        isLoading.postValue(false);
                        List<Novel> results = new ArrayList<>();
                        String lowerQuery = query.toLowerCase().trim();

                        for (QueryDocumentSnapshot doc : snapshots) {
                            try {
                                Novel novel = doc.toObject(Novel.class);
                                novel.setNovelId(doc.getId());
                                // Case-insensitive title match
                                if (novel.getTitle() != null &&
                                        novel.getTitle().toLowerCase().contains(lowerQuery)) {
                                    results.add(novel);
                                }
                            } catch (Exception e) {
                                Log.e(TAG, "Error parsing novel in search: " + doc.getId(), e);
                            }
                        }
                        searchResultsLiveData.postValue(results);
                    })
                    .addOnFailureListener(e -> {
                        isLoading.postValue(false);
                        Log.e(TAG, "searchNovels error", e);
                        errorMessage.postValue("Search failed: " + e.getMessage());
                        searchResultsLiveData.postValue(new ArrayList<>());
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error searching novels: " + e.getMessage());
        }

        return searchResultsLiveData;
    }

    // ── Write: Delete Novel (Full Cascade) ────────────────────

    /**
     * Deletes a novel completely — in this order:
     *   1. Delete cover image from Firebase Storage (if URL exists)
     *   2. Delete all chapters in "chapters" where novelId == novelId (batch)
     *   3. Delete the novel document itself from "novels"
     *
     * All three steps must succeed for a clean delete.
     * If step 1 fails (e.g., cover already deleted), the process continues.
     *
     * @param novelId  Firestore document ID of the novel to delete
     * @param callback Called on success or failure of the final step
     */
    public void deleteNovel(String novelId, OnCompleteListener<Void> callback) {
        isLoading.postValue(true);

        try {
            // Step 1: Get novel to retrieve coverUrl for Storage deletion
            db.collection(COLLECTION_NOVELS)
                    .document(novelId)
                    .get()
                    .addOnSuccessListener(doc -> {
                        if (doc.exists()) {
                            String coverUrl = doc.getString("coverUrl");
                            // Step 1a: Delete cover from Storage (non-blocking — continue even if fails)
                            if (coverUrl != null && !coverUrl.isEmpty()) {
                                try {
                                    storage.getReferenceFromUrl(coverUrl)
                                            .delete()
                                            .addOnFailureListener(e ->
                                                    Log.w(TAG, "Cover delete failed (ignoring): " + e.getMessage()));
                                } catch (Exception e) {
                                    Log.w(TAG, "Invalid storage URL, skipping cover delete: " + e.getMessage());
                                }
                            }
                        }
                        // Step 2: Delete all chapters for this novel
                        deleteAllChaptersForNovel(novelId, callback);
                    })
                    .addOnFailureListener(e -> {
                        // Novel doc not found — still try to clean up chapters
                        Log.w(TAG, "Could not fetch novel for delete: " + e.getMessage());
                        deleteAllChaptersForNovel(novelId, callback);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error deleting novel: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    /**
     * Internal helper — deletes all chapters for a novel using a Firestore batch write,
     * then deletes the novel document itself.
     */
    private void deleteAllChaptersForNovel(String novelId, OnCompleteListener<Void> callback) {
        try {
            db.collection(COLLECTION_CHAPTERS)
                    .whereEqualTo("novelId", novelId)
                    .get()
                    .addOnSuccessListener(snapshots -> {
                        // Build a batch delete for all chapters
                        WriteBatch batch = db.batch();
                        for (DocumentSnapshot chapterDoc : snapshots.getDocuments()) {
                            batch.delete(chapterDoc.getReference());
                        }

                        batch.commit()
                                .addOnSuccessListener(aVoid -> {
                                    // Step 3: Delete the novel document
                                    db.collection(COLLECTION_NOVELS)
                                            .document(novelId)
                                            .delete()
                                            .addOnCompleteListener(task -> {
                                                isLoading.postValue(false);
                                                if (!task.isSuccessful()
                                                        && task.getException() != null) {
                                                    Log.e(TAG, "Failed to delete novel doc", task.getException());
                                                    errorMessage.postValue("Failed to delete novel: "
                                                            + task.getException().getMessage());
                                                }
                                                if (callback != null) callback.onComplete(task);
                                            });
                                })
                                .addOnFailureListener(e -> {
                                    isLoading.postValue(false);
                                    Log.e(TAG, "Failed to delete chapters batch", e);
                                    errorMessage.postValue("Failed to delete chapters: " + e.getMessage());
                                    notifyFailure(callback, e);
                                });
                    })
                    .addOnFailureListener(e -> {
                        isLoading.postValue(false);
                        Log.e(TAG, "Failed to fetch chapters for batch delete", e);
                        errorMessage.postValue("Failed to load chapters for deletion.");
                        notifyFailure(callback, e);
                    });
        } catch (Exception e) {
            isLoading.postValue(false);
            errorMessage.postValue("Error deleting chapters: " + e.getMessage());
            notifyFailure(callback, e);
        }
    }

    // ── Listener Cleanup ──────────────────────────────────────

    /**
     * Removes all active Firestore snapshot listeners.
     * MUST be called from NovelViewModel.onCleared() to prevent memory leaks
     * and unnecessary Firestore reads after the ViewModel is destroyed.
     */
    public void removeListeners() {
        if (publishedNovelsListener  != null) publishedNovelsListener.remove();
        if (authorNovelsListener     != null) authorNovelsListener.remove();
        if (novelDetailListener      != null) novelDetailListener.remove();
        if (chaptersListener         != null) chaptersListener.remove();
        if (chapterDetailListener    != null) chapterDetailListener.remove();
    }

    // ── Private Utility ───────────────────────────────────────

    /**
     * Wraps an exception in a failed Task and notifies the callback.
     * Used when we catch an exception before a Firebase operation starts.
     */
    private void notifyFailure(OnCompleteListener<Void> callback, Exception e) {
        if (callback != null) {
            Task<Void> failedTask = Tasks.forException(e);
            failedTask.addOnCompleteListener(callback);
        }
    }
}
