# Firebase Setup Guide — NovelApp

## Step 1: Create a Firebase Project

1. Go to [Firebase Console](https://console.firebase.google.com/)
2. Click **"Add project"** → enter project name (e.g., `NovelApp`)
3. Disable or enable Google Analytics as preferred → Click **"Create project"**

---

## Step 2: Register Your Android App

1. In your Firebase project, click **"Add app"** → select **Android** icon
2. Enter your package name: **`com.novelapp`**
3. Enter app nickname: `NovelApp`
4. Click **"Register app"**
5. **Download `google-services.json`**
6. **Replace** the placeholder `app/google-services.json` with your downloaded file

> ⚠️ IMPORTANT: The `package_name` inside `google-services.json` MUST match
> the `applicationId` in `app/build.gradle` → currently set to `com.novelapp`

---

## Step 3: Enable Firebase Authentication

1. In Firebase Console → **Authentication** → **Sign-in method**
2. Enable **Email/Password** provider
3. Click **Save**

---

## Step 4: Create Firestore Database

1. In Firebase Console → **Firestore Database** → **Create database**
2. Select **"Start in test mode"** (for development)
3. Choose a Cloud Firestore location (e.g., `us-central`)
4. Click **"Enable"**

### Firestore Security Rules (Production):
```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {

    // Users can only read/write their own document
    match /users/{userId} {
      allow read, write: if request.auth != null && request.auth.uid == userId;
    }

    // Anyone authenticated can read published novels
    match /novels/{novelId} {
      allow read: if request.auth != null && resource.data.isPublished == true;
      // Authors can write their own novels
      allow write: if request.auth != null && request.auth.uid == resource.data.authorId;
      allow create: if request.auth != null;
    }

    // Chapters follow novel permissions
    match /chapters/{chapterId} {
      allow read: if request.auth != null;
      allow write: if request.auth != null;
    }
  }
}
```

---

## Step 5: Enable Firebase Storage

1. In Firebase Console → **Storage** → **Get started**
2. Select **"Start in test mode"** (for development)
3. Choose a storage location → Click **"Done"**

### Storage Security Rules (Development):
```
rules_version = '2';
service firebase.storage {
  match /b/{bucket}/o {
    match /{allPaths=**} {
      allow read: if request.auth != null;
      allow write: if request.auth != null && request.resource.size < 5 * 1024 * 1024;
    }
  }
}
```

---

## Step 6: Firestore Collection Structure

The app uses the following Firestore collections:

```
Firestore Root
├── users/
│   └── {userId}/          ← User document (uid, name, email, role)
│
├── novels/
│   └── {novelId}/         ← Novel document (title, synopsis, genre, etc.)
│       └── (no subcollection — chapters are top-level)
│
└── chapters/
    └── {chapterId}/       ← Chapter document (novelId, chapterNumber, content, etc.)
```

---

## Step 7: Build & Run

1. Open the `android-novel-app` folder in **Android Studio**
2. Wait for Gradle sync to complete
3. Run on an emulator or physical device (API 24+)

---

## Troubleshooting

| Issue | Solution |
|-------|----------|
| `google-services.json` not found | Ensure it's placed in `/app/` directory |
| `DEFAULT_APP_NOT_INITIALIZED` | Check `google-services.json` package name matches `applicationId` |
| Firestore permission denied | Update Firestore Security Rules to test mode |
| Build fails on Gradle sync | Ensure internet connection and Gradle plugin version compatibility |
