# 需要 PowerShell 5.1+
$ErrorActionPreference = 'Stop'

function Test-Command($name) {
    return [bool](Get-Command $name -ErrorAction SilentlyContinue)
}

Write-Host '=== 人脸闹钟环境自检 ===' -ForegroundColor Cyan

$java = Test-Command 'java'
$javaHome = $env:JAVA_HOME
$androidHome = $env:ANDROID_HOME
if (-not $androidHome) { $androidHome = $env:ANDROID_SDK_ROOT }
$gradle = Test-Command 'gradle'

Write-Host ("JDK (java):        " + $(if ($java) { '已安装' } else { '缺失' }))
Write-Host ("JAVA_HOME:         " + $(if ($javaHome) { $javaHome } else { '未设置' }))
Write-Host ("ANDROID_HOME:      " + $(if ($androidHome) { $androidHome } else { '未设置' }))
Write-Host ("Gradle:            " + $(if ($gradle) { '已安装' } else { '缺失' }))
Write-Host ("Node.js:           " + $(if (Test-Command 'node') { (node --version) } else { '缺失' }))

$missing = @()
if (-not $java) { $missing += 'JDK 17' }
if (-not $androidHome) { $missing += 'Android SDK' }
if (-not $gradle) { $missing += 'Gradle 8.9' }

if ($missing.Count -eq 0) {
    Write-Host '本机工具链完整，可执行：gradle :app:assembleDebug' -ForegroundColor Green
} else {
    Write-Host ''
    Write-Host ('缺失项：' + ($missing -join '、')) -ForegroundColor Yellow
    Write-Host '本机不出包，请使用 GitHub Actions 路径 B：' -ForegroundColor Yellow
    Write-Host '  1) 配置 4 个签名 secrets（见 .github/workflows/README.md）'
    Write-Host '  2) git tag v1.0.0 && git push origin v1.0.0'
    Write-Host '  3) 或手动触发：gh workflow run build-apk.yml'
}

exit 0