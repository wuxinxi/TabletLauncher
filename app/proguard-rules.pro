# 崩溃栈保留行号，便于用 mapping 还原。
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-keepattributes *Annotation*

# 布局 XML 通过反射创建自定义 View。
-keep public class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
    public <init>(android.content.Context, android.util.AttributeSet, int, int);
}

# Room 按「数据库类名 + _Impl」反射加载生成类，类名不能混淆。
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class cn.xxstudy.launcher.data.db.** { *; }
-dontwarn androidx.room.paging.**

# ViewModel 由系统按构造函数反射创建。
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>();
}

# 枚举的 values/valueOf 可能被序列化或反射调用。
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# 局域网闪传依赖 NanoHTTPD。
-keep class fi.iki.elonen.** { *; }
-dontwarn fi.iki.elonen.**

-dontwarn kotlin.**
-dontwarn kotlinx.**
