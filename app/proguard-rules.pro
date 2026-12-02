# Add project specific ProGuard rules here.
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Keep WebView @JavascriptInterface bridges intact
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Firestore / Firebase model classes & @Keep annotations
-keep class com.example.model.** { *; }
-keepclassmembers class com.example.model.** { *; }
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}

# YouTube auto sign-in: silent Google web-login token (called reflectively)
-keep class com.google.android.gms.auth.GoogleAuthUtil { public static *** getToken(...); }
-dontwarn com.google.android.gms.auth.GoogleAuthUtil

# Credential Manager & Google Identity
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# MediaPipe / MLKit GenAI optional native & JNI hooks
-dontwarn com.google.mediapipe.**
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn javax.annotation.**
