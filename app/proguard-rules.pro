# ---- Release shrinking / obfuscation rules (R8) ----
# R8 renames every class, method and field of the app to a, b, c..., removes unused code and rewrites the rest,
# so a decompiled APK (jadx, apktool) shows no readable names. Keep this file small: every -keep line makes code readable again.

# Move all classes into one root package and let R8 make members more accessible: hides the package structure.
-repackageclasses ''
-allowaccessmodification

# Crashlytics needs line numbers to read crash reports (upload mapping.txt to Firebase on release),
# but the real file names ("GenerationActivity.kt") are hidden.
-keepattributes LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes SourceFile

# Remove debug logging from the release build.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNull(...);
    public static void checkNotNullParameter(...);
    public static void checkNotNullExpressionValue(...);
    public static void checkParameterIsNotNull(...);
    public static void checkExpressionValueIsNotNull(...);
}

# Kotlin metadata is only needed for reflection (the app uses none); dropping it hides Kotlin names/signatures.
-dontwarn kotlin.Metadata
