# Java plugins cannot safely encrypt their own class loader: the key and loader
# would ship with the plugin. This release profile applies practical protection:
# aggressive shrinking/renaming, no debug metadata, and no readable package map.
-dontwarn **
-ignorewarnings
-dontnote **
-optimizationpasses 5
# Paper's plugin remapper requires unique member names within each class.
# Do not enable ProGuard's aggressive member overloading here.
-useuniqueclassmembernames
-repackageclasses 'k'
-allowaccessmodification
-adaptclassstrings
-renamesourcefileattribute HiddenSource
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepparameternames
-keep public class com.kyrox.farmshop.KyroxFarmshopPlugin { public <init>(); }
-keepclassmembers class * {
    @org.bukkit.event.EventHandler <methods>;
}
-keep class org.bukkit.** { *; }
-keep class net.kyori.** { *; }
-keep class com.sk89q.** { *; }
-keep class org.bstats.** { *; }
-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }
-dontusemixedcaseclassnames
-verbose
