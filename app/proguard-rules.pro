# The library can read a video's details with Jackson, a large JSON library. PlayNKeep reads them itself, so creating Jackson's
# reader may be dropped, and everything behind it with it.
-assumenosideeffects class com.fasterxml.jackson.databind.ObjectMapper { <init>(...); }

# Optional parts of libraries that aren't included.
-dontwarn org.apache.commons.compress.**
-dontwarn java.beans.**
-dontwarn org.w3c.dom.bootstrap.**
-dontwarn org.objectweb.asm.**
-dontwarn org.brotli.**
-dontwarn com.github.luben.**
