-keepattributes *Annotation*, InnerClasses
-keepclassmembers class ir.ghabz.app.** { *** Companion; }
-keepclasseswithmembers class ir.ghabz.app.** { kotlinx.serialization.KSerializer serializer(...); }
# برنامه کوچک است؛ خوانا ماندن گزارش خطا مهم‌تر از چند کیلوبایت
-keep class ir.ghabz.app.** { *; }
