#!/bin/bash
set -e
ROOT="$(cd "$(dirname "$0")" && pwd)"
JH=${JH:-/home/user/jdk17/jdk-17.0.20.1+1}
BT=${BT:-/home/user/android-sdk/build-tools/34.0.0}
PLAT=${PLAT:-$ROOT/libs/plat/android.jar}
SRC=${SRC:-$ROOT/src}
BUILD=${BUILD:-/tmp/modbox_build}
OUT=${OUT:-$ROOT/out}
VCODE=${VCODE:-67}
VNAME=${VNAME:-7.6}
rm -rf $BUILD && mkdir -p $BUILD/gen $BUILD/classes $BUILD/dex $OUT

echo "[0/6] 编译 AIDL"
FA=${FA:-}
if [ -z "$FA" ]; then
  for c in "$ANDROID_HOME/platforms/android-36/framework.aidl" \
           "$ANDROID_HOME/platforms/android-33/framework.aidl" \
           /home/user/android-sdk/platforms/android-36/framework.aidl \
           /home/user/android-sdk/platforms/android-33/framework.aidl; do
    if [ -f "$c" ]; then FA="$c"; break; fi
  done
fi
echo "framework.aidl = $FA"
$BT/aidl -p"$FA" -I$SRC/aidl -o$BUILD/gen $SRC/aidl/com/a11ybox/IUserSvc.aidl

echo "[1/6] 编译资源"
$BT/aapt2 compile --dir $SRC/res -o $BUILD/res.zip

echo "[2/6] 链接资源与清单"
$BT/aapt2 link -o $BUILD/base.apk \
  -I $PLAT \
  --manifest $SRC/AndroidManifest.xml \
  --java $BUILD/gen \
  --min-sdk-version 26 --target-sdk-version 35 \
  --version-code $VCODE --version-name $VNAME \
  -A $SRC/assets \
  $BUILD/res.zip

echo "[3/6] 编译 Java"
$JH/bin/javac -source 11 -target 11 -encoding UTF-8 -nowarn \
  -classpath "$PLAT:$ROOT/libs/api/classes.jar:$ROOT/libs/prov/classes.jar:$ROOT/libs/aidl/classes.jar" \
  -d $BUILD/classes \
  $(find $SRC/java $BUILD/gen -name "*.java")

echo "[4/6] 转 dex"
$BT/d8 --min-api 26 --lib $PLAT --output $BUILD/dex \
  $(find $BUILD/classes -name "*.class") \
  $ROOT/libs/api/classes.jar $ROOT/libs/prov/classes.jar $ROOT/libs/aidl/classes.jar

echo "[5/6] 打包 dex"
cd $BUILD && cp base.apk unsigned.apk && (cd dex && zip -q ../unsigned.apk classes.dex)

echo "[6/6] 对齐签名"
$BT/zipalign -f 4 $BUILD/unsigned.apk $BUILD/aligned.apk
$JH/bin/java -jar $BT/lib/apksigner.jar sign \
  --ks $ROOT/modbox.keystore --ks-pass pass:modbox123 --key-pass pass:modbox123 \
  --ks-key-alias modbox --out $BUILD/signed.apk $BUILD/aligned.apk
cp $BUILD/signed.apk "$OUT/AccessX-v$VNAME.apk"
echo "完成: $OUT/AccessX-v$VNAME.apk"
ls -lh "$OUT/AccessX-v$VNAME.apk"
