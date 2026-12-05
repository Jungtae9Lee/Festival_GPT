# ML Kit 글자 인식(번들)은 내부에서 리플렉션·컴포넌트 등록을 쓴다.
# R8 full mode(AGP 기본)에서 필드가 지워지면 인식 시 NullPointerException이 나므로 통째로 남긴다.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_** { *; }
-keep class com.google.android.gms.vision.** { *; }
-dontwarn com.google.mlkit.**
