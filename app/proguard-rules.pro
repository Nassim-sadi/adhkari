# Preserve source file and line numbers for readable stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Glance AppWidget ActionCallback zero-argument constructors
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}

# Moshi generated JsonAdapters and model classes
-keepclassmembers class com.ns.adhkari.model.** {
    <init>(...);
}
-keep class com.ns.adhkari.model.*JsonAdapter { *; }

# Keep BroadcastReceivers referenced in AndroidManifest.xml
-keep class com.ns.adhkari.notifications.** { *; }
-keep class com.ns.adhkari.widget.** { *; }

-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
