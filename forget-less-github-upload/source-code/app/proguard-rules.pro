# Keep Room-generated classes
-keep class com.forgetless.ai.data.local.** { *; }
# Keep model classes used with Gson (weather + directions/routes responses)
-keep class com.forgetless.ai.data.remote.weather.** { *; }
-keep class com.forgetless.ai.data.remote.route.** { *; }

