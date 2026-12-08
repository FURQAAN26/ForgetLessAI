# Keep Room-generated classes
-keep class com.forgetless.ai.data.local.** { *; }
# Keep model classes used with Gson (weather + routes + calendar responses)
-keep class com.forgetless.ai.data.remote.weather.** { *; }
-keep class com.forgetless.ai.data.remote.route.** { *; }
-keep class com.forgetless.ai.data.remote.calendar.** { *; }


