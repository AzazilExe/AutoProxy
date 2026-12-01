-repackageclasses ''
-allowaccessmodification
-optimizationpasses 5
-assumenosideeffects class android.util.Log { *; }
-keepnames class moe.shizuku.server.** { *; }
-keepclassmembers class rikka.shizuku.Shizuku {
    private static rikka.shizuku.ShizukuRemoteProcess newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}
