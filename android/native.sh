#!/usr/bin/env bash
# Build the unmodified upstream Array client and JNI wrapper for Android.
set -euo pipefail
cd "$(dirname "$0")/.."
base="$PWD/build/native"
mkdir -p "$base"
cd "$base"
export ANDROID_NDK_ROOT="${ANDROID_NDK_ROOT:-$base/android-ndk-r27d}"
bin="$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin"
export PATH="$bin:$PATH"
[[ -x "$bin/clang" ]] || { echo 'Set ANDROID_NDK_ROOT to the extracted Android NDK r27d.' >&2;exit 1; }
fetch(){
 local name=${1##*/}
 if [[ ! -f "$name" ]];then
   curl --retry 4 -fLsS "$1" -o "$name.partial"
   echo "$2  $name.partial" | sha256sum -c -
   mv "$name.partial" "$name"
 fi
 echo "$2  $name" | sha256sum -c -
}
fetch https://github.com/openssl/openssl/releases/download/openssl-3.5.10/openssl-3.5.10.tar.gz 809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03
fetch https://download.gnome.org/sources/libxml2/2.15/libxml2-2.15.4.tar.xz 98087fd181d9070724f3fbc65c7377db03038eb92bd882374daff44940138821
fetch https://www.infradead.org/openconnect/download/openconnect-9.21.tar.gz 5b32369467db6e5f317aa1ed12cfcbb81ed00bdbc765450b6bfcbdc300944a58
fetch https://raw.githubusercontent.com/QcN3ep/tyut-vpn4openconnect/6e273af0f0007ea68bb8c7ec7a055dd43e9e07f8/certs/gsrsaovsslca2018.pem 20ab099881f1a46dd93b360ba3fd28fba95d37e36067e85e79db0ede29a5e963
for file in openconnect-9.21.tar.gz libxml2-2.15.4.tar.xz openssl-3.5.10.tar.gz; do
 [[ -d ${file%.tar.*} ]] || tar xf "$file"
done
mkdir -p assets
cp gsrsaovsslca2018.pem assets/
cp openconnect-9.21/COPYING.LGPL assets/openconnect-LICENSE
cp openssl-3.5.10/LICENSE.txt assets/openssl-LICENSE
cp libxml2-2.15.4/Copyright assets/libxml2-LICENSE
jobs=${JOBS:-10}
build_abi() (
 abi=$1
 case "$abi" in
 arm64-v8a) host=aarch64-linux-android; target=android-arm64;;
 x86_64) host=x86_64-linux-android; target=android-x86_64;;
 *) exit 2;;
 esac
 prefix="$base/$abi"
 mkdir -p "$prefix"/{ssl,xml,oc} "$base/lib/$abi"
 if [[ ! -s "$prefix/lib/libssl.a" ]];then
   cd "$prefix/ssl"
   "$base/openssl-3.5.10/Configure" "$target" -D__ANDROID_API__=26 -fPIC -Os no-shared no-tests no-apps no-module no-engine no-legacy no-ui-console --prefix="$prefix" --libdir=lib
   make -j"$jobs" build_libs
   make install_dev
 fi
 export CC="$bin/${host}26-clang" AR=llvm-ar RANLIB=llvm-ranlib NM=llvm-nm STRIP=llvm-strip
 export PKG_CONFIG_LIBDIR="$prefix/lib/pkgconfig" PKG_CONFIG_PATH="" CFLAGS="-fPIC -Os -ffunction-sections -fdata-sections"
 if [[ ! -s "$prefix/lib/libxml2.a" ]];then
   cd "$prefix/xml"
   "$base/libxml2-2.15.4/configure" --host="$host" --prefix="$prefix" --disable-shared --enable-static --without-python --without-iconv --without-zlib --without-readline --without-lzma --without-http
   make -j"$jobs" libxml2.la
   make -C include install
   make install-libLTLIBRARIES
 fi
 cd "$prefix/oc"
 oc="$base/openconnect-9.21"
 if [[ ! -f Makefile ]];then
   LIBXML2_CFLAGS="-I$prefix/include/libxml2" LIBXML2_LIBS="$prefix/lib/libxml2.a -lm" \
   OPENSSL_CFLAGS="-I$prefix/include" OPENSSL_LIBS="$prefix/lib/libssl.a $prefix/lib/libcrypto.a -ldl" \
   "$oc/configure" --host="$host" --prefix="$prefix" --enable-static --disable-shared --disable-nls --disable-symvers --without-gnutls --with-openssl --without-lz4 --without-gssapi --without-libproxy --without-libpcsclite --without-stoken --without-libpskc --with-builtin-json --with-vpnc-script=/dev/null --without-external-browser
 fi
 make -j"$jobs" libopenconnect.la
 "$CC" -shared -fPIC -Os -I. -I"$oc" "$oc/jni.c" .libs/libopenconnect.a "$prefix/lib/libxml2.a" "$prefix/lib/libssl.a" "$prefix/lib/libcrypto.a" -ldl -lz -lm -llog \
   -Wl,-soname,libtyutvpn.so,-z,max-page-size=16384,--gc-sections,--exclude-libs,ALL,--no-undefined -o "$base/lib/$abi/libtyutvpn.so"
 llvm-strip --strip-unneeded "$base/lib/$abi/libtyutvpn.so"
)
for abi in ${ABIS:-arm64-v8a x86_64};do
 echo "Building $abi"
 build_abi "$abi" >"$abi.log" 2>&1
done
