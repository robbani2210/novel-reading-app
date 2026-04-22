package com.novelapp.util;

/**
 * Constants.java — App-wide compile-time constants.
 *
 * Centralises all Firestore collection/field names, SharedPreferences keys,
 * Intent extra keys, and enum-like value constants. This prevents typos that
 * would otherwise silently break Firestore queries or preference look-ups.
 *
 * Utility class: cannot be instantiated.
 */
public final class Constants {

    // ═══ Firestore: Collection names ════════════════════════════
    public static final String COLLECTION_USERS    = "users";
    public static final String COLLECTION_NOVELS   = "novels";
    public static final String COLLECTION_CHAPTERS = "chapters";

    // ═══ Firestore: Field names (used in where/orderBy/update clauses) ═══
    public static final String FIELD_PUBLISHED      = "isPublished";
    public static final String FIELD_VIEW_COUNT     = "viewCount";
    public static final String FIELD_AUTHOR_ID      = "authorId";
    public static final String FIELD_TIMESTAMP      = "timestamp";
    public static final String FIELD_CHAPTER_NUMBER = "chapterNumber";
    public static final String FIELD_NOVEL_ID       = "novelId";
    public static final String FIELD_TITLE          = "title";
    public static final String FIELD_GENRE          = "genre";

    // ═══ SharedPreferences keys ═════════════════════════════════
    public static final String PREF_NAME          = "novel_app_prefs";
    public static final String PREF_FONT_SIZE     = "font_size";
    public static final String PREF_READING_THEME = "reading_theme";
    /** Prefix — append novelId to get the last-read chapter key, e.g. "last_chapter_abc123". */
    public static final String PREF_LAST_CHAPTER  = "last_chapter_";
    public static final String PREF_NIGHT_MODE    = "night_mode";

    // ═══ Intent extra keys ════════════════════════════════════
    public static final String EXTRA_NOVEL_ID      = "extra_novel_id";
    public static final String EXTRA_CHAPTER_ID    = "extra_chapter_id";
    public static final String EXTRA_IS_EDIT_MODE  = "extra_is_edit_mode";

    // ═══ Reader preferences: Font size (sp) ══════════════════════
    public static final int FONT_SIZE_SMALL  = 14;
    public static final int FONT_SIZE_MEDIUM = 16;
    public static final int FONT_SIZE_LARGE  = 18;

    // ═══ Reader preferences: Reading theme values ════════════════
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK  = "dark";
    public static final String THEME_SEPIA = "sepia";

    // ═══ User roles (mirrors User.ROLE_READER / User.ROLE_AUTHOR) ══════
    public static final String ROLE_READER = "READER";
    public static final String ROLE_AUTHOR = "AUTHOR";

    /** Prevent instantiation — utility class. */
    private Constants() {
        throw new AssertionError("Constants cannot be instantiated");
    }
}
