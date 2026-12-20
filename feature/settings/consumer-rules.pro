# Started by name in the shell process (app_process) through Shizuku.
-keep class com.codrutsoft.codysettings.feature.settings.shell.*Main { public static void main(java.lang.String[]); }
-keep class android.net.IIntResultListener** { *; }
-keep class android.net.wifi.IActionListener** { *; }
-keep class android.net.wifi.IBooleanListener** { *; }
