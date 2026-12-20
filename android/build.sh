#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$PWD/build/android"
sdk="${ANDROID_HOME:-$PWD/build/sdk}"
tools="$sdk/build-tools/35.0.1"
platform="$sdk/platforms/android-35/android.jar"
mkdir -p "$out" "$sdk"
work=$(mktemp -d "$out/work.XXXXXX")
mkdir -p "$work/classes" "$work/dex"
lib="$out/jsoup.jar"
if [[ ! -f $lib ]]; then
  curl -fsSL https://repo.maven.apache.org/maven2/org/jsoup/jsoup/1.18.3/jsoup-1.18.3.jar -o "$lib"
fi
echo "5be1ccd3228ae5fd6eed1bd6d827bac2bc65b91c20e9957d16ea65f739f15302  $lib" | sha256sum -c -
mkdir -p "$work/assets"
cp shared/services.tsv "$work/assets/"
(cd "$work" && jar xf "$lib" META-INF/LICENSE && cp META-INF/LICENSE assets/jsoup-LICENSE)
"$tools/aapt2" compile --dir android/res -o "$work/res.zip"
"$tools/aapt2" link --java "$work/generated" -o "$work/base.apk" -I "$platform" --manifest android/AndroidManifest.xml -A "$work/assets" "$work/res.zip"
javac -encoding UTF-8 --release 11 -classpath "$platform:$lib" -d "$work/classes" android/src/cn/tyutlink/app/*.java "$work/generated/cn/tyutlink/app/R.java"
jar cf "$work/app.jar" -C "$work/classes" .
"$tools/d8" --min-api 26 --lib "$platform" --output "$work/dex" "$work/app.jar" "$lib"
(cd "$work/dex" && jar uf "$work/base.apk" classes*.dex)
"$tools/zipalign" -f 4 "$work/base.apk" "$work/aligned.apk"
key="$out/preview.p12"
if [[ ! -f $key ]]; then
  (umask 077; keytool -genkeypair -keystore "$key" -alias preview -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=TYUT Link Preview' -storepass android)
fi
apk="$out/TYUT-Link-0.3.0.apk"
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out "$apk" "$work/aligned.apk"
"$tools/apksigner" verify --verbose "$apk"
echo "$apk"
