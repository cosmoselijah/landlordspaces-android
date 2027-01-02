# v3.40.0: what the release build must leave alone. The libraries bring their own rules.

# The maps inside a page call these by name.
-keepclassmembers class com.landlordspaces.app.** {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

# Android keeps the place a person was at while the app is updated. The names of these choices must stay the same from one version to the next.
-keepnames enum com.landlordspaces.app.** { *; }

# Crash reports in Play Console point to the right line.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
