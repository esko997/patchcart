#!/usr/bin/env bash
# Packages the release build of PatchCart desktop as dist/PatchCart-<version>-x86_64.AppImage (+ .sha256),
# bundling libSDL3.so.0 in usr/bin/lib (resolved via rpath $ORIGIN/lib).
# Usage: desktop/tools/package-appimage.sh <version>
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.."
version=${1:?usage: package-appimage.sh <version>}
bin=build/bin/linuxX64/releaseExecutable
[ -x "$bin/patchcart.kexe" ] || { echo "build :desktop:linkReleaseExecutableLinuxX64 first" >&2; exit 1; }
[ -f deps/lib/libSDL3.so.0 ] || { echo "deps/lib/libSDL3.so.0 missing (tools/build-sdl3.sh)" >&2; exit 1; }

app=build/AppDir
rm -rf "$app" && mkdir -p "$app/usr/bin/lib"
cp "$bin/patchcart.kexe" "$app/usr/bin/patchcart"
cp -L deps/lib/libSDL3.so.0 "$app/usr/bin/lib/"
for f in deps/SDL3-*/LICENSE.txt; do cp "$f" "$app/usr/bin/lib/SDL3-LICENSE.txt"; done
[ -f ../LICENSE ] && cp ../LICENSE "$app/usr/bin/LICENSE"
cp packaging/AppRun packaging/patchcart.desktop packaging/patchcart.svg "$app/"
cp packaging/patchcart.svg "$app/.DirIcon"
chmod -R u=rwX,go=rX "$app"
chmod a+x "$app/AppRun" "$app/usr/bin/patchcart"

echo "DT_NEEDED for usr/bin/patchcart:"
readelf -d "$app/usr/bin/patchcart" | grep NEEDED || true
if readelf -d "$app/usr/bin/patchcart" | grep -q 'libcrypt\.so\.1'; then
  echo "ERROR: unexpected DT_NEEDED libcrypt.so.1 (breaks Bazzite/Arch without libxcrypt-compat)" >&2
  exit 1
fi

# Pinned appimagetool 1.9.1 and type2-runtime 20251108 verified by SHA-256
tool=build/appimagetool-1.9.1-x86_64.AppImage
runtime=build/appimage-runtime-20251108-x86_64
fetch() {
  [ -f "$3" ] && return 0
  curl -sSfL --retry 5 --retry-all-errors -o "$3.part" "$1"
  echo "$2  $3.part" | sha256sum -c --quiet
  mv "$3.part" "$3"
}
fetch https://github.com/AppImage/appimagetool/releases/download/1.9.1/appimagetool-x86_64.AppImage \
  ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0 "$tool"
fetch https://github.com/AppImage/type2-runtime/releases/download/20251108/runtime-x86_64 \
  2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d "$runtime"
chmod +x "$tool"

mkdir -p ../dist
out="../dist/PatchCart-$version-x86_64.AppImage"
APPIMAGE_EXTRACT_AND_RUN=1 ARCH=x86_64 "$tool" --no-appstream --runtime-file "$runtime" \
  --mksquashfs-opt -processors --mksquashfs-opt 2 "$app" "$out"
(cd ../dist && sha256sum "PatchCart-$version-x86_64.AppImage" > "PatchCart-$version-x86_64.AppImage.sha256")
echo "packaged $out"
