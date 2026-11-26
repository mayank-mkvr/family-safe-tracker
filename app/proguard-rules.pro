# ProGuard configuration for FamilySafetyTracker
-keepattributes *Annotation*
-keepclassmembers class * {
    @org.jetbrains.annotations.* <fields>;
    @org.jetbrains.annotations.* <methods>;
}

# Keep Firestore models
-keepclassmembers class com.familysafety.tracker.data.model.** {
    public <methods>;
    public <fields>;
}
