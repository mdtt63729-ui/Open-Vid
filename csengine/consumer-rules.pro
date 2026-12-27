# Keep the CloudStream 3 runtime and everything a .cs3 extension links against.
-keep class com.lagradost.cloudstream3.** { *; }
-keep class com.lagradost.api.** { *; }
-keep class com.lagradost.nicehttp.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.lagradost.**
-dontwarn com.fasterxml.jackson.**
