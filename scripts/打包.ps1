param([string]$OutputDirectory = (Join-Path $PSScriptRoot '..\artifacts\release'))
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$destination = [System.IO.Path]::GetFullPath($OutputDirectory)
if (Test-Path -LiteralPath $destination) { throw '输出目录已存在，请指定新的目录以保留历史交付包。' }
$temporaryRoot = [System.IO.Path]::GetFullPath([System.IO.Path]::GetTempPath())
$frontendBuild = Join-Path $temporaryRoot ('waimai-build-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $frontendBuild | Out-Null
Push-Location $projectRoot
try {
    & .\mvnw.cmd -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw '后端打包失败' }
    # Build in an isolated directory so a running editor or preview cannot lock dependencies.
    foreach ($entry in @('package.json', 'package-lock.json', 'index.html', 'vite.config.js', 'src', 'public')) {
        Copy-Item -Recurse (Join-Path frontend $entry) (Join-Path $frontendBuild $entry)
    }
    Push-Location $frontendBuild
    try {
        & npm.cmd ci
        if ($LASTEXITCODE -ne 0) { throw '前端依赖安装失败' }
        & npm.cmd run build
        if ($LASTEXITCODE -ne 0) { throw '前端构建失败' }
    } finally { Pop-Location }
    New-Item -ItemType Directory -Path $destination | Out-Null
    Copy-Item target\waimai-xitong-0.1.0-SNAPSHOT.jar (Join-Path $destination 'app.jar')
    Copy-Item -Recurse (Join-Path $frontendBuild 'dist') (Join-Path $destination 'web')
    Copy-Item -Recurse deploy (Join-Path $destination 'deploy')
    Get-FileHash (Join-Path $destination 'app.jar') -Algorithm SHA256 |
        Select-Object Hash | ConvertTo-Json | Set-Content -Encoding utf8 (Join-Path $destination '校验.json')
    Write-Output $destination
} finally {
    Pop-Location
    $resolvedBuild = [System.IO.Path]::GetFullPath($frontendBuild)
    if ($resolvedBuild.StartsWith($temporaryRoot, [System.StringComparison]::OrdinalIgnoreCase) -and
        (Split-Path $resolvedBuild -Leaf) -match '^waimai-build-[a-f0-9]{32}$') {
        Remove-Item -LiteralPath $resolvedBuild -Recurse -Force -ErrorAction SilentlyContinue
    }
}
