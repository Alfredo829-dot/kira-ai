#!/bin/bash
# foto_check.sh — prueba en la compu qué frases disparan foto (Img.request / Img.wantsSee), sin emulador.
T=/tmp/kv/fotochk; rm -rf $T; mkdir -p $T/src/android/{content,graphics,util,net} $T/src/com/kiraai/app
cd $T/src || exit 1
echo 'package android.content; public class Context { public CR getContentResolver(){return null;} public static class CR { public java.io.InputStream openInputStream(android.net.Uri u){return null;} } public java.io.File getFilesDir(){return null;} }' > android/content/Context.java
echo 'package android.net; public class Uri {}' > android/net/Uri.java
echo 'package android.graphics; public class Bitmap { public enum CompressFormat {JPEG} public boolean compress(CompressFormat f,int q, java.io.OutputStream o){return true;} }' > android/graphics/Bitmap.java
echo 'package android.graphics; public class BitmapFactory { public static class Options { public boolean inJustDecodeBounds; public int inSampleSize, outWidth, outHeight; public String outMimeType; } public static Bitmap decodeFile(String p, Options o){return null;} }' > android/graphics/BitmapFactory.java
echo 'package android.util; public class Log { public static int w(String a,String b){return 0;} public static int i(String a,String b){return 0;} }' > android/util/Log.java
echo 'package com.kiraai.app; class Prefs { Prefs(android.content.Context c){} String str(String a,String b){return "";} String secret(String a){return "";} }' > com/kiraai/app/Prefs.java
echo 'package com.kiraai.app; class Cfg { static String IMG_URL="", IMG_TOKEN=""; }' > com/kiraai/app/Cfg.java
echo 'package com.kiraai.app; class Ai { static java.util.regex.Pattern SEXY = java.util.regex.Pattern.compile("\\b(sexy|erotic)\\b"); static boolean minorSignal(String t){return false;} static String guard(String t, boolean a){return null;} }' > com/kiraai/app/Ai.java
cat > com/kiraai/app/Chk.java <<'EOF'
package com.kiraai.app;
import java.nio.file.*; import java.util.*;
public class Chk {
  public static void main(String[] a) throws Exception {
    int ok = 0, bad = 0, total = 0;
    for (String file : new String[]{"foto_si.txt", "foto_no.txt"}) {
      boolean want = file.equals("foto_si.txt"); int o = 0, n = 0;
      for (String l : Files.readAllLines(Paths.get("/workspace/kira-ai/tools/" + file))) {
        if (l.trim().isEmpty() || l.startsWith("#")) continue;
        boolean got = Img.wantsSee(l); n++;
        String[] r = Img.request(l);
        if (got == want) { o++; ok++; } else { bad++; System.out.println("  FALLA | " + l + "  (request=" + (r == null ? "no" : r[1]) + ")"); }
      }
      System.out.println((want ? "SÍ piden foto" : "NO piden foto") + ": " + o + "/" + n + " bien");
    }
    System.out.println("TOTAL: " + ok + " bien, " + bad + " fallas");
  }
}
EOF
export PATH=/workspace/panel-cel/toolchain/jdk-17.0.20.1+1/bin:$PATH
cp /workspace/kira-ai/app/src/com/kiraai/app/Img.java com/kiraai/app/
javac --release 11 -d ../out $(find . -name "*.java") && java -cp ../out com.kiraai.app.Chk
