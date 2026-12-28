#!/bin/sh
# Builds build/PicoBackButton.apk (Git Bash on Windows). Needs ANDROID_HOME or the default SDK path, and a JDK.
set -e
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
BT="$SDK/build-tools/35.0.0"
JAR="$(ls -d "$SDK"/platforms/android-* | sort -V | tail -1)/android.jar"
JDK="${JAVA_HOME:-/c/Program Files/Java/jdk-23}/bin"
rm -rf build/obj && mkdir -p build/obj/stubs build/obj/classes build/obj/dex
"$JDK/javac" -source 8 -target 8 -Xlint:-options -cp "$JAR" -d build/obj/stubs $(find stubs -name '*.java')
"$JDK/javac" -source 8 -target 8 -Xlint:-options -cp "$JAR;build/obj/stubs" -d build/obj/classes $(find src -name '*.java')
"$BT/d8.bat" --min-api 29 --lib "$JAR" --classpath build/obj/stubs --output build/obj/dex $(find build/obj/classes -name '*.class')
"$BT/aapt2" compile --dir res -o build/obj/res.zip
"$BT/aapt2" link -o build/obj/unaligned.apk -I "$JAR" --manifest AndroidManifest.xml -A assets build/obj/res.zip
(cd build/obj/dex && "$JDK/jar" uf ../unaligned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/obj/unaligned.apk build/PicoBackButton.apk
[ -f build/debug.keystore ] || "$JDK/keytool" -genkeypair -keystore build/debug.keystore -storepass android -keypass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Debug
"$BT/apksigner.bat" sign --ks build/debug.keystore --ks-pass pass:android build/PicoBackButton.apk
echo "built build/PicoBackButton.apk"
