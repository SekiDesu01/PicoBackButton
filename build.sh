#!/bin/sh
# Builds build/PicoBackButton.apk on Linux or Windows (Git Bash). Needs the Android SDK and a JDK.
# Signs with $KEYSTORE (plus KEYSTORE_PASS, KEY_ALIAS, KEY_PASS) if set, else a local debug key.
set -e
cd "$(dirname "$0")"
case "$(uname -s)" in
    MINGW*|MSYS*) SEP=';'; BAT=.bat; SDK="${ANDROID_HOME:-$LOCALAPPDATA/Android/Sdk}"
                  [ -n "$JAVA_HOME" ] || command -v javac >/dev/null || JAVA_HOME="/c/Program Files/Java/jdk-23" ;;
    *)            SEP=':'; BAT=; SDK="${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}" ;;
esac
JDK="${JAVA_HOME:+$JAVA_HOME/bin/}"
BT="$SDK/build-tools/35.0.0"
JAR="$(ls -d "$SDK"/platforms/android-* | sort -V | tail -1)/android.jar"
rm -rf build/obj && mkdir -p build/obj/stubs build/obj/classes build/obj/dex
"${JDK}javac" -source 8 -target 8 -Xlint:-options -cp "$JAR" -d build/obj/stubs $(find stubs -name '*.java')
"${JDK}javac" -source 8 -target 8 -Xlint:-options -cp "$JAR${SEP}build/obj/stubs" -d build/obj/classes $(find src -name '*.java')
"$BT/d8$BAT" --min-api 29 --lib "$JAR" --classpath build/obj/stubs --output build/obj/dex $(find build/obj/classes -name '*.class')
"$BT/aapt2" compile --dir res -o build/obj/res.zip
"$BT/aapt2" link -o build/obj/unaligned.apk -I "$JAR" --manifest AndroidManifest.xml -A assets build/obj/res.zip
(cd build/obj/dex && "${JDK}jar" uf ../unaligned.apk classes.dex)
"$BT/zipalign" -f -p 4 build/obj/unaligned.apk build/PicoBackButton.apk
if [ -n "$KEYSTORE" ]; then
    export KEY_PASS="${KEY_PASS:-$KEYSTORE_PASS}"
    "$BT/apksigner$BAT" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
        --ks-pass env:KEYSTORE_PASS --key-pass env:KEY_PASS build/PicoBackButton.apk
else
    [ -f build/debug.keystore ] || "${JDK}keytool" -genkeypair -keystore build/debug.keystore -storepass android \
        -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname CN=Debug
    "$BT/apksigner$BAT" sign --ks build/debug.keystore --ks-pass pass:android build/PicoBackButton.apk
fi
echo "built build/PicoBackButton.apk"
