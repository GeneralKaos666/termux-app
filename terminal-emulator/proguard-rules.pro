# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in /Users/fornwall/lib/android-sdk/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Add any project specific keep options here:

# The terminal emulator is a published library; keep its API (incl. the JNI class com.termux.terminal.JNI)
# intact in consuming builds.
-keep class com.termux.terminal.** { *; }

# terminal-core 1.3.x has no public API for a bottom-anchored row resize. TerminalEmulator
# reflects into ScreenBuffer's row storage and asks TerminalRow how many non-default cells it
# holds. Without these names, release builds silently fall back to the top-anchored resize, which
# hides the rows above the prompt when the keyboard shrinks the terminal.
-keepclassmembers class com.generalkaos666.terminal.core.ScreenBuffer {
    *** buffer;
    *** scrollback;
    *** maxScrollback;
    *** scrollbackVersion;
    *** pendingWrap;
    *** scrollTop;
    *** scrollBottom;
    *** savedCursorRow;
    *** savedCursorCol;
}
-keepclassmembers class com.generalkaos666.terminal.core.TerminalRow {
    public int getCols();
    public int getNonDefaultCells();
    public *** copy();
}
-keepclassmembers class com.generalkaos666.terminal.core.TerminalEmulator {
    *** ansiParser;
}
-keepclassmembers class com.generalkaos666.terminal.core.AnsiParser {
    public void processBytes(byte[], int);
}

# kotlinx-datetime 0.9.0's JvmTimeZone.toString() references the JDK-only
# java.time.zone.ZoneRulesProvider, which Android's java.time does not provide.
-dontwarn java.time.zone.ZoneRulesProvider

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile
