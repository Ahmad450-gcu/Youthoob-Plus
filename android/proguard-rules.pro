# Java's own web client, which the shared code uses on computers only.
-dontwarn java.net.http.**
# The extractor runs YouTube's scripts with Rhino, which finds its own parts by name.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn com.google.re2j.**

# Called by the page of YouTube that is open inside the app.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
