# Keep legacy JNI bridge classes intact when minification is enabled in later milestones.
-keep class com.sina.weibo.** { *; }
-keep class com.sina.deviceidjnisdk.** { *; }
-keep class com.hengye.share.module.other.SAUtils { *; }
-keep class com.hengye.share.util.WSUtils { *; }
