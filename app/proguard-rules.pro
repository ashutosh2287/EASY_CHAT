# ProGuard / R8 rules for EasyChat
# Required for Firebase and Glide

# Firebase - keep classes used by Firebase Auth, Firestore, Messaging, Storage
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }

# FirebaseUI Firestore
-keep class com.firebase.ui.** { *; }

# Glide
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep public class * extends com.bumptech.glide.module.AppGlideModule
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}

# Keep Model classes for Firestore serialization
-keep class com.chatterbox.easychat.model.** { *; }