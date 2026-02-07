# Keep WebView JavaScript Interface
-keepclassmembers class com.nmtv.musicchannel.MainActivity$AndroidInterface {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep MainActivity
-keep class com.nmtv.musicchannel.MainActivity { *; }

# WebView
-keepclassmembers class * extends android.webkit.WebViewClient {
    public void *(android.webkit.WebView, java.lang.String, android.graphics.Bitmap);
    public boolean *(android.webkit.WebView, java.lang.String);
}
-keepclassmembers class * extends android.webkit.WebChromeClient {
    public void *(android.webkit.WebView, java.lang.String);
}

# Keep line numbers for debugging
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
