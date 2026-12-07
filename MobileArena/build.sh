#!/bin/bash
# Arena Legends MOBA - APK build script (no Gradle)
set -e
SDK=${ANDROID_SDK:-$HOME/android-sdk}
BT=$SDK/build-tools/34.0.0
PLAT=$SDK/platforms/android-34/android.jar
JDK=${JAVA_HOME:-$HOME/tools/jdk-17.0.13+11}
export PATH=$JDK/bin:$PATH
DIR="$(cd "$(dirname "$0")" && pwd)"
OUT=$DIR/build
rm -rf $OUT
mkdir -p $OUT/gen $OUT/classes $OUT/dex

"$BT/aapt2" compile --dir $DIR/res -o $OUT/res.zip
"$BT/aapt2" link -o $OUT/base.apk -I "$PLAT" --manifest $DIR/AndroidManifest.xml -R $OUT/res.zip --java $OUT/gen --auto-add-overlay

find $DIR/src $OUT/gen -name "*.java" > $OUT/sources.txt
javac -source 8 -target 8 -nowarn -bootclasspath "$PLAT:$BT/core-lambda-stubs.jar" -classpath "$PLAT" -d $OUT/classes @$OUT/sources.txt

"$BT/d8" --release --lib "$PLAT" --output $OUT/dex $(find $OUT/classes -name "*.class")
cp $OUT/base.apk $OUT/unsigned.apk
python3 - "$OUT/unsigned.apk" "$OUT/dex/classes.dex" <<'PYEOF'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
print("dex added")
PYEOF

"$BT/zipalign" -f 4 $OUT/unsigned.apk $OUT/aligned.apk

KS=$DIR/debug.keystore
if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore $KS -storepass arena123 -keypass arena123 -alias arena \
    -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Arena Legends, O=Zhek, C=KZ"
fi
"$BT/apksigner" sign --ks $KS --ks-pass pass:arena123 --key-pass pass:arena123 --out $OUT/ArenaLegends.apk $OUT/aligned.apk
"$BT/apksigner" verify $OUT/ArenaLegends.apk && echo "BUILD OK: $OUT/ArenaLegends.apk"
