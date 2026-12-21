#!/usr/bin/env bash
# 在桌面生成「知行服务.app」快捷方式：双击即重启服务（未运行时就是启动）
# 用法：scripts/desktop-shortcut.sh [图标源图，默认取 web/public/pwa-512x512.png]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ICON_SRC="${1:-$ROOT/web/public/pwa-512x512.png}"
APP_DIR="$HOME/Desktop/知行服务.app"
RUN_SH="$ROOT/run.sh"

[ -f "$ICON_SRC" ] || { echo "图标源图不存在：$ICON_SRC"; exit 1; }

step() { printf '\n\033[1;32m==> %s\033[0m\n' "$1"; }

step "1/3 由 $ICON_SRC 生成 AppIcon.icns"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
ICONSET="$WORK/AppIcon.iconset"
mkdir -p "$ICONSET"
for spec in "16 16" "32 32" "64 64" "128 128" "256 256" "512 512" "1024 1024"; do
  set -- $spec
  sips -s format png -z "$1" "$1" "$ICON_SRC" --out "$WORK/$1.png" >/dev/null
done
cp "$WORK/16.png"   "$ICONSET/icon_16x16.png"
cp "$WORK/32.png"   "$ICONSET/icon_16x16@2x.png"
cp "$WORK/32.png"   "$ICONSET/icon_32x32.png"
cp "$WORK/64.png"   "$ICONSET/icon_32x32@2x.png"
cp "$WORK/128.png"  "$ICONSET/icon_128x128.png"
cp "$WORK/256.png"  "$ICONSET/icon_128x128@2x.png"
cp "$WORK/512.png"  "$ICONSET/icon_256x256@2x.png"
cp "$WORK/512.png"  "$ICONSET/icon_512x512.png"
cp "$WORK/1024.png" "$ICONSET/icon_512x512@2x.png"
iconutil -c icns "$ICONSET" -o "$WORK/AppIcon.icns"

step "2/3 写入 $APP_DIR"
rm -rf "$APP_DIR"
mkdir -p "$APP_DIR/Contents/MacOS" "$APP_DIR/Contents/Resources"
cp "$WORK/AppIcon.icns" "$APP_DIR/Contents/Resources/AppIcon.icns"

cat > "$APP_DIR/Contents/Info.plist" <<'PLIST'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>CFBundleName</key><string>知行服务</string>
  <key>CFBundleDisplayName</key><string>知行服务</string>
  <key>CFBundleExecutable</key><string>launcher</string>
  <key>CFBundleIdentifier</key><string>com.zhixing.desktop.launcher</string>
  <key>CFBundleIconFile</key><string>AppIcon</string>
  <key>CFBundleInfoDictionaryVersion</key><string>6.0</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>1.0</string>
  <key>CFBundleVersion</key><string>1</string>
  <key>LSMinimumSystemVersion</key><string>10.13</string>
  <key>LSUIElement</key><true/>
  <key>NSHighResolutionCapable</key><true/>
</dict>
</plist>
PLIST

cat > "$APP_DIR/Contents/MacOS/launcher" <<SH
#!/bin/bash
# 双击入口：调 run.sh restart（停旧服务 → 重新构建 → 后台常驻启动）
LOG="/tmp/zhixing-launch.log"
if bash "$RUN_SH" restart > "\$LOG" 2>&1; then
  osascript -e 'display notification "知行服务已就绪 http://localhost:8080/login" with title "知行"'
else
  osascript -e 'display notification "启动失败，日志见 /tmp/zhixing-launch.log" with title "知行" sound name "Basso"'
fi
SH
chmod +x "$APP_DIR/Contents/MacOS/launcher"

step "3/3 刷新图标缓存"
/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -f "$APP_DIR" 2>/dev/null || true
touch "$APP_DIR"
echo "完成：$APP_DIR"
