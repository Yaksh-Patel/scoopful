# Structured-output classes are read reflectively by the generated schema code.
# Minification renames the fields and parsing silently returns nulls.
-keep @com.google.mlkit.genai.schema.annotations.Generable class * { *; }
-keepclassmembers class * {
    @com.google.mlkit.genai.schema.annotations.Guide *;
}
