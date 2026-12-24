# Called from native code.
-keep class net.zetetic.database.** { *; }
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }
# Optional JPEG 2000 decoder that PdfBox only looks for.
-dontwarn com.gemalto.jp2.**
-dontwarn org.bouncycastle.**
