-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'o'
-overloadaggressively
-useuniqueclassmembernames
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Strip all Android Logs in release APK
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
}

-keep class com.pocketide.app.data.model.** { *; }
-keep class com.pocketide.app.data.api.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
