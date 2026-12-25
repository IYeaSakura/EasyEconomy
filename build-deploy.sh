#!/usr/bin/env bash
# 构建并部署 EasyEconomy 到本地测试服务器
# 用法：./build-deploy.sh          构建 + 部署
#       ./build-deploy.sh --no-build   跳过构建，仅部署现有产物
set -euo pipefail

# 默认指向本机测试服；其他机器用环境变量覆盖，例如
#   EASYECONOMY_SERVER_DIR="/srv/mc/paper" ./build-deploy.sh
SERVER_DIR="${EASYECONOMY_SERVER_DIR:-/d/MC/PaperMC 1.21.11 TEST}"
PLUGIN_DIR="$SERVER_DIR/plugins"
JAR_NAME="EasyEconomy-1.20.1_26.4.1-1.jar"

cd "$(dirname "$0")"

if [ ! -d "$PLUGIN_DIR" ]; then
    echo "错误：找不到测试服插件目录 $PLUGIN_DIR" >&2
    exit 1
fi

if [ "${1:-}" != "--no-build" ]; then
    echo "==> 正在构建..."
    mvn -B clean package -DskipTests -q
fi

JAR_PATH="target/$JAR_NAME"
if [ ! -f "$JAR_PATH" ]; then
    echo "错误：构建产物不存在 $JAR_PATH" >&2
    exit 1
fi

# 服务器运行中时旧 jar 可能被锁定，先尝试备份（备份失败不阻断部署）
if [ -f "$PLUGIN_DIR/$JAR_NAME" ]; then
    BAK="$PLUGIN_DIR/$JAR_NAME.bak-$(date +%H%M)"
    if cp "$PLUGIN_DIR/$JAR_NAME" "$BAK" 2>/dev/null; then
        echo "==> 旧版本已备份：$(basename "$BAK")"
    else
        echo "==> 警告：旧版本备份失败（可能被服务器占用），继续覆盖"
    fi
fi

if ! cp "$JAR_PATH" "$PLUGIN_DIR/$JAR_NAME" 2>/dev/null; then
    echo "错误：复制失败，jar 可能被运行中的服务器锁定。请先停服再部署。" >&2
    exit 1
fi

# 校验复制完整性
LOCAL_MD5=$(md5sum "$JAR_PATH" | cut -d' ' -f1)
REMOTE_MD5=$(md5sum "$PLUGIN_DIR/$JAR_NAME" | cut -d' ' -f1)
if [ "$LOCAL_MD5" != "$REMOTE_MD5" ]; then
    echo "错误：校验失败，两端 MD5 不一致" >&2
    exit 1
fi

echo "==> 部署完成：$PLUGIN_DIR/$JAR_NAME"
echo "    MD5: $LOCAL_MD5"
echo "    大小: $(du -h "$JAR_PATH" | cut -f1)"
echo ""
echo "提示：插件jar不会被热加载，需重启服务器或 /reload confirm 生效。"
