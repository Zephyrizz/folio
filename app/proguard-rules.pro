# Keep readable stack-trace line numbers while stripping local file paths
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations
-renamesourcefileattribute SourceFile

# kotlinx.serialization models & generated serializers
-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keep,includedescriptorclasses class com.folio.**$$serializer { *; }
-keepclassmembers class com.folio.** {
    *** Companion;
}
-keepclasseswithmembers class com.folio.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit API interfaces
-keep interface com.folio.core.network.WeiboMobileWebApi { *; }
-keep interface com.folio.core.network.WeiboWebAjaxApi { *; }
-keep interface com.folio.core.network.WeiboChatApi { *; }
-keep interface com.folio.core.network.WeiboRemindApi { *; }

# WorkManager Workers instantiated via reflection
-keepclassmembers class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase
-keep class com.folio.core.database.FolioDatabase_Impl { *; }
-keep @androidx.room.Entity class com.folio.core.database.** { *; }
-keep @androidx.room.Dao interface com.folio.core.database.** { *; }
