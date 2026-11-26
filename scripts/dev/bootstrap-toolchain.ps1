# 可选路径：本机工具链引导（不阻塞云端出包）
# 本脚本不自动下载 SDK，避免不可控的网络与磁盘行为，仅给出可复制的安装指引。
$ErrorActionPreference = 'Stop'

Write-Host '=== 人脸闹钟本机工具链引导 ===' -ForegroundColor Cyan
Write-Host ''
Write-Host '推荐路径 B：使用 GitHub Actions 云端构建，本机无需 JDK/SDK。'
Write-Host ''
Write-Host '若坚持本机构建，请按顺序安装：'
Write-Host '  1) JDK 17（Temurin）: https://adoptium.net/temurin/releases/?version=17'
Write-Host '  2) Android Command-line Tools: https://developer.android.com/studio#command-line-tools-only'
Write-Host '  3) 设置环境变量：'
Write-Host '       JAVA_HOME  -> JDK 17 目录'
Write-Host '       ANDROID_HOME -> Android SDK 目录'
Write-Host '  4) 安装 SDK 组件：'
Write-Host '       sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0"'
Write-Host '  5) 安装 Gradle 8.9 并执行：'
Write-Host '       gradle :domain:test :app:assembleDebug'
Write-Host ''
Write-Host '云端出包（推荐）：'
Write-Host '  git tag v1.0.0'
Write-Host '  git push origin v1.0.0'
Write-Host '  # 或：gh workflow run build-apk.yml'
exit 0