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
-repackageclasses 'fun.arbuzikland.guard.x'

# Точка входа из fabric.mod.json.
-keep class fun.arbuzikland.guard.ArbuzikGuard { public void onInitializeClient(); }
