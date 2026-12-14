# Preserve source file and line numbers for readable stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Glance AppWidget ActionCallback zero-argument constructors
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

# Moshi generated JsonAdapters and model classes
-keepclassmembers class com.example.model.** {
    <init>(...);
}
-keep class com.example.model.*JsonAdapter { *; }

# Keep BroadcastReceivers referenced in AndroidManifest.xml
-keep class com.example.notifications.** { *; }
-keep class com.example.widget.** { *; }
