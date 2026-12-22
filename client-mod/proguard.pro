# Только переименование: ничего не выкидываем и не «оптимизируем», поведение мода не меняется.
-dontshrink
-dontoptimize
-dontnote
# На Windows a.class и A.class — один файл: без пар, отличающихся регистром.
-dontusemixedcaseclassnames
-allowaccessmodification
-adaptclassstrings
-keepattributes RuntimeVisible*Annotations,RuntimeInvisible*Annotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod,Record,BootstrapMethods
# Метка вместо имени файла и номера строки в ошибках.
-renamesourcefileattribute ArbuzikLand
-keepattributes SourceFile

# Методы, которые Java ищет по имени.
-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }
-repackageclasses 'fun.arbuzikland.client.x'

# Точка входа из fabric.mod.json.
-keep class fun.arbuzikland.client.ArbuzikClient { public void onInitializeClient(); }
# Mixin-классы: имена записаны в arbuzik-client.mixins.json и refmap.
-keep class fun.arbuzikland.client.mixin.** { *; }
# Поля настроек = ключи в config/arbuzik-client.json у игрока, их Gson читает по имени.
-keepclassmembers class fun.arbuzikland.client.data.ClientConfig { !static <fields>; }
-keepclassmembers class fun.arbuzikland.client.data.ClientConfig$HudElem { <fields>; <init>(); }
