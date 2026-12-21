# Phoenix Vinyl — R8 rules for the release build.

# Keep names readable in crash logs; shrinking and optimizing still apply.
-dontobfuscate

# NewPipe Extractor runs YouTube's player JavaScript with Mozilla Rhino, which loads its
# own classes by name, and parses JSON/HTML with nanojson and jsoup.
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.** { *; }
-keep class com.grack.nanojson.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn org.jsoup.**
-dontwarn com.google.re2j.**

# Kuromoji (romaji): loads its dictionary through class resources and reflection.
-keep class com.atilika.kuromoji.** { *; }
-dontwarn com.atilika.kuromoji.**
