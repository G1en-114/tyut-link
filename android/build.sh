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
cp android/kotlin-LICENSE.txt "$work/assets/"
(cd "$work" && jar xf "$lib" META-INF/LICENSE && cp META-INF/LICENSE assets/jsoup-LICENSE)
"$tools/aapt2" compile --dir android/res -o "$work/res.zip"
"$tools/aapt2" link --java "$work/generated" -o "$work/base.apk" -I "$platform" --manifest android/AndroidManifest.xml -A "$work/assets" "$work/res.zip"
if command -v kotlinc >/dev/null; then
  compiler=(kotlinc)
  runtime="$(dirname "$(realpath "$(command -v kotlinc)")")/../lib/kotlin-stdlib.jar"
else
  gradle_lib=("$HOME"/.gradle/wrapper/dists/gradle-9.7.1-bin/*/gradle-9.7.1/lib)
  compiler=(java -cp "${gradle_lib[0]}/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler)
  runtime="${gradle_lib[0]}/kotlin-stdlib-2.4.0.jar"
fi
[[ -f "$runtime" ]] || { echo 'Install Kotlin 2.4 (kotlinc) to build the Android app.' >&2; exit 1; }
"${compiler[@]}" -no-reflect -no-stdlib -classpath "$runtime" -jvm-target 11 -d "$work/classes" android/src/cn/tyutlink/app/*.kt
javac -encoding UTF-8 --release 11 -classpath "$platform:$lib:$runtime:$work/classes" -d "$work/classes" android/src/cn/tyutlink/app/*.java "$work/generated/cn/tyutlink/app/R.java"
javac --release 11 -classpath "$work/classes:$runtime:$lib" -d "$work/tests" android/tests/*.java
for test in TermTest NoticesTest; do
  java -cp "$work/tests:$work/classes:$runtime:$lib" "cn.tyutlink.app.$test"
done
jar cf "$work/app.jar" -C "$work/classes" .
"$tools/d8" --min-api 26 --lib "$platform" --output "$work/dex" "$work/app.jar" "$lib" "$runtime"
(cd "$work/dex" && jar uf "$work/base.apk" classes*.dex)
"$tools/zipalign" -f 4 "$work/base.apk" "$work/aligned.apk"
key="$out/preview.p12"
if [[ ! -f $key ]]; then
  (umask 077; keytool -genkeypair -keystore "$key" -alias preview -keyalg RSA -keysize 3072 -validity 3650 -dname 'CN=TYUT Link Preview' -storepass android)
fi
apk="$out/TYUT-Link-0.4.0.apk"
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --out "$apk" "$work/aligned.apk"
"$tools/apksigner" verify --verbose "$apk"
echo "$apk"
