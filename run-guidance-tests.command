#!/bin/bash
set -euo pipefail
project_dir="$(cd "$(dirname "$0")" && pwd)"
sdk_dir="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Library/Android/sdk}}"
adb_path="$sdk_dir/platform-tools/adb"
device_serial="${1:-emulator-5556}"
package_name=com.usernav.amapdemo
report_dir="$project_dir/app/build/reports/guidance"
if ! "$adb_path" -s "$device_serial" get-state >/dev/null 2>&1; then
  echo "设备未连接：$device_serial"
  exit 1
fi
if "$adb_path" -s "$device_serial" shell pm path "$package_name" | /usr/bin/grep -q '^package:'; then
  backup_dir="$(mktemp -d "${TMPDIR:-/tmp}/mint-navigation-backup.XXXXXX")"
  "$adb_path" -s "$device_serial" shell am force-stop "$package_name"
  "$adb_path" -s "$device_serial" exec-out run-as "$package_name" tar -cf - . > "$backup_dir/app-data.tar"
  echo "应用数据备份：$backup_dir/app-data.tar"
fi
if [[ -z "${JAVA_HOME:-}" ]]; then
  export JAVA_HOME="$HOME/Library/Java/JavaVirtualMachines/jbr-17.0.14/Contents/Home"
fi
cd "$project_dir"
./gradlew exportDebugApk :app:assembleDebugAndroidTest :app:lintDebug --console=plain --no-daemon
mkdir -p "$report_dir"
"$adb_path" -s "$device_serial" install -r app/build/outputs/apk/debug/app-debug.apk
"$adb_path" -s "$device_serial" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
"$adb_path" -s "$device_serial" shell am instrument -w -r \
  -e class com.usernav.amapdemo.GuidanceHudTest,com.usernav.amapdemo.NavigationDataTest,com.usernav.amapdemo.NavigationSceneTest \
  com.usernav.amapdemo.test/androidx.test.runner.AndroidJUnitRunner | tee "$report_dir/instrumentation.txt"
/usr/bin/grep -Eq '^OK \([1-9][0-9]* tests\)' "$report_dir/instrumentation.txt"
"$adb_path" -s "$device_serial" shell am start -W -n "$package_name/.MainActivity"
echo '设备检查通过，安装包与应用数据已保留。'
