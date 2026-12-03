# Keep Room schema classes and generated database accessors used by the runtime.
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep @androidx.room.Database class * { *; }

# Preserve signatures and annotations used by AndroidX reflection and generic adapters.
-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod
