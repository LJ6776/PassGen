#!/usr/bin/env bash
# tools/probe_build.sh — 用最小 hello-world 工程验证整条无 Gradle 构建管线
#   aapt2 version / compile / link / javac / d8 / 打包 dex / zipalign / apksigner sign+verify / dump badging
# 工程生成在 /tmp/probe，不会碰真实 app/src。可重复执行。
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT="$(cd "$SCRIPT_DIR/.." && pwd)"
PROBE="${PROBE_ROOT:-/tmp/probe}"
SDK="${ANDROID_SDK_ROOT:-/opt/android-sdk}"

step() { printf '\n\033[1;35m### %s\033[0m\n' "$*"; }
die()  { printf '\n\033[1;31m[PROBE FAILED] %s\033[0m\n' "$*" >&2; exit 1; }

step "1/3 生成最小工程到 $PROBE"
rm -rf "$PROBE"
mkdir -p "$PROBE/app/src/main/res/values" "$PROBE/app/src/main/java/io/dsh/probe"

cat >"$PROBE/app/src/main/AndroidManifest.xml" <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="io.dsh.probe"
    android:versionCode="1"
    android:versionName="1.0">
    <uses-sdk android:minSdkVersion="21" android:targetSdkVersion="34" />
    <application
        android:label="@string/app_name"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        <activity android:name=".MainActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
EOF

cat >"$PROBE/app/src/main/res/values/strings.xml" <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">PassGen Probe</string>
    <string name="hello">Hello, PassGen!</string>
</resources>
EOF

cat >"$PROBE/app/src/main/java/io/dsh/probe/MainActivity.java" <<'EOF'
package io.dsh.probe;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView tv = new TextView(this);
        tv.setText(R.string.hello);
        setContentView(tv);
    }
}
EOF

step "2/3 打印工具版本"
if [ -x "$SDK/bin/aapt2" ]; then AAPT2="$SDK/bin/aapt2"; else AAPT2="$SDK/build-tools/34.0.0/aapt2"; fi
"$AAPT2" version || die "aapt2 不可运行"
java -version 2>&1 | head -1
java -cp "$SDK/build-tools/34.0.0/lib/d8.jar" com.android.tools.r8.D8 --version 2>&1 | tail -1
java -jar "$SDK/build-tools/34.0.0/lib/apksigner.jar" version 2>&1 | tail -1

step "3/3 用真实 build.sh 构建探针工程"
PROJECT_ROOT="$PROBE" bash "$PROJECT/build.sh" || die "build.sh 在探针工程上失败"

echo
printf '\033[1;32m===== PROBE OK =====\033[0m\n'
ls -l "$PROBE/output/PassGen.apk"
echo "探针 APK: $PROBE/output/PassGen.apk"
