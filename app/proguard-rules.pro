# WebRTC is called from native code through JNI.
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Paho MQTT loads its network modules and log catalogs reflectively.
-keep class org.eclipse.paho.client.mqttv3.** { *; }
-dontwarn org.eclipse.paho.**

# zxing
-dontwarn com.google.zxing.**
