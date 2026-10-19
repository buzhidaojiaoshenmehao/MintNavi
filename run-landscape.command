#!/bin/bash
set -euo pipefail
project_dir="$(cd "$(dirname "$0")" && pwd)"
sdk_dir="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
adb_path="$sdk_dir/platform-tools/adb"
device_serial="${1:-emulator-5556}"
avd_name=AmapDemo_Landscape_API35
if [[ -z "${JAVA_HOME:-}" ]]; then
  export JAVA_HOME="$HOME/Library/Java/JavaVirtualMachines/jbr-17.0.14/Contents/Home"
fi
cd "$project_dir"
./gradlew exportDebugApk --console=plain --no-daemon
if "$adb_path" -s "$device_serial" get-state >/dev/null 2>&1; then
  if [[ "$device_serial" == emulator-* ]] && ! "$adb_path" -s "$device_serial" emu avd name | /usr/bin/grep -q "^$avd_name"; then
    echo '此模拟器端口已被其他设备使用，请指定正确的序列号。'
    exit 1
  fi
else
  if [[ "$device_serial" != emulator-5556 ]]; then
    echo "设备未连接：$device_serial"
    exit 1
  fi
  nohup "$sdk_dir/emulator/emulator" -avd "$avd_name" -port 5556 \
    -gpu host -no-snapshot -no-boot-anim -memory 3072 -cores 4 -no-audio \
    -camera-back none -camera-front none >/tmp/mint-navigation-emulator.log 2>&1 &
fi
for attempt in $(seq 1 120); do
  if [[ "$("$adb_path" -s "$device_serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then
    "$adb_path" -s "$device_serial" install -r "$project_dir/dist/amap-demo-debug.apk"
    "$adb_path" -s "$device_serial" shell am start -n com.usernav.amapdemo/.MainActivity
    exit 0
  fi
  sleep 1
done
echo '模拟器启动超时，请查看 /tmp/mint-navigation-emulator.log。'
exit 1
