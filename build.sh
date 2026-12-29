#!/usr/bin/env bash
# 极空调优：本地/CI 通用构建（纯 framework Java + 纯 shell 模块，无第三方依赖）
# 中间产物放 tmpfs：apksigner 的并行分块读取在某些 overlayfs 工作区会报 I/O error。
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
SDK=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/data/workspace/v44/sdk}}
BT=$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)
AJ="$SDK/platforms/android-34/android.jar"
[[ -x "$BT/aapt2" && -f "$AJ" ]] || { echo "缺少 build-tools / android-34: SDK=$SDK BT=$BT"; exit 1; }
VER=${APP_VERSION:-v1.1.0}
OUT="$HERE/out"
WORK=$(mktemp -d "${TMPDIR:-/dev/shm}/auroratune.XXXXXX")
trap 'rm -rf "$WORK"' EXIT
mkdir -p "$WORK"/{compiled,classes,dex,gen,stub} "$OUT"
export LD_LIBRARY_PATH="$BT/lib:${LD_LIBRARY_PATH:-}"

"$BT/aapt2" compile --dir "$HERE/src/res" -o "$WORK/compiled/res.zip"
"$BT/aapt2" link -o "$WORK/base.apk" -I "$AJ" \
  --manifest "$HERE/src/AndroidManifest.xml" --java "$WORK/gen" \
  --min-sdk-version 28 --target-sdk-version 35 --auto-add-overlay \
  -A "$HERE/assets" -R "$WORK/compiled/res.zip"
# Xposed API stub 仅参与编译/解析，绝不打进 APK（运行时由 LSPosed 框架提供）
find "$HERE/stub" -name '*.java' > "$WORK/stub_sources.txt"
javac --release 11 -cp "$AJ" -d "$WORK/stub" @"$WORK/stub_sources.txt"
python3 - <<PY
import zipfile, os
with zipfile.ZipFile("$WORK/xposed-stub.jar", 'w', zipfile.ZIP_DEFLATED) as z:
    for root, _, fs in os.walk("$WORK/stub"):
        for f in fs:
            p = os.path.join(root, f)
            z.write(p, os.path.relpath(p, "$WORK/stub"))
PY
find "$HERE/src" -name '*.java' > "$WORK/sources.txt"
find "$WORK/gen" -name '*.java' >> "$WORK/sources.txt"
javac --release 11 -cp "$AJ:$WORK/stub" -d "$WORK/classes" @"$WORK/sources.txt" 2>&1 | grep -v '^Note:' || true
"$BT/d8" --lib "$AJ" --lib "$WORK/xposed-stub.jar" --min-api 28 --output "$WORK/dex" $(find "$WORK/classes" -name '*.class')
cp "$WORK/dex/classes.dex" "$WORK/classes.dex"
python3 - <<PY
import zipfile, shutil
p = "$WORK/base.apk"
with zipfile.ZipFile(p,'r') as zin, zipfile.ZipFile(p+'.tmp','w',zipfile.ZIP_DEFLATED) as zout:
    for i in zin.infolist(): zout.writestr(i, zin.read(i.filename))
    zout.write("$WORK/classes.dex",'classes.dex')
shutil.move(p+'.tmp',p)
PY
"$BT/zipalign" -f -p 4 "$WORK/base.apk" "$WORK/aligned.apk"
APK="$WORK/AuroraTune-$VER.apk"
"$BT/apksigner" sign --ks "$HERE/signing/auroratune.jks" \
  --ks-key-alias auroratune --ks-pass pass:auroratune123 --key-pass pass:auroratune123 \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$APK" "$WORK/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$APK" | grep -E 'Verifies|Verified using v3 |SHA-256 digest'

# 模块 zip（KernelSU / Magisk / APatch 通用格式，纯文本脚本）
ZIP="$WORK/AuroraTune-$VER-module.zip"
(cd "$HERE/module" && zip -q -r -X "$ZIP" . -x '.*' -x '__MACOSX/*')
python3 "$HERE/check_safety.py" "$APK" "$ZIP" "$BT" "$HERE"

cp "$APK" "$ZIP" "$OUT/"
(cd "$OUT" && sha256sum "AuroraTune-$VER.apk" "AuroraTune-$VER-module.zip" > SHA256SUMS.txt)
echo "构建完成:"; ls -l "$OUT/AuroraTune-$VER.apk" "$OUT/AuroraTune-$VER-module.zip" "$OUT/SHA256SUMS.txt"
