#!/usr/bin/env bash
# 编译并运行 PasswordCore 的 JVM 自测（不依赖 Android / Gradle / JUnit）。
# 用法: bash tools/tests/run-tests.sh
set -u

cd "$(dirname "$0")" || exit 1

BUILD_DIR="build"
CORE_SRC="../../app/src/main/java/io/dsh/passgen"

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR"

javac --release 11 -encoding UTF-8 -d "$BUILD_DIR" \
    "$CORE_SRC/Config.java" \
    "$CORE_SRC/PasswordCore.java" \
    "$CORE_SRC/WordList.java" \
    "PasswordCoreTest.java"
STATUS=$?
if [ "$STATUS" -ne 0 ]; then
    echo "编译失败（退出码 $STATUS）"
    exit "$STATUS"
fi

java -cp "$BUILD_DIR" PasswordCoreTest
STATUS=$?
echo "run-tests.sh 退出码: $STATUS"
exit "$STATUS"
