# Default ProGuard rules for LapakKu
-keepattributes *Annotation*, InnerClasses
-dontwarn kotlinx.serialization.**
-keepclassmembers class com.lapakku.app.data.repo.** { *; }
