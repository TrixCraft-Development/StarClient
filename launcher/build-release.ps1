param(
    [switch]$BundleInstaller
)

$ErrorActionPreference = "Stop"
$launcherDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $launcherDir

Write-Host "[1/2] Building TypeScript + Vite frontend..."
& ".\node_modules\.bin\tsc.cmd"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& ".\node_modules\.bin\vite.cmd" build
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$vcvars = "C:\Program Files\Microsoft Visual Studio\2022\Community\VC\Auxiliary\Build\vcvars64.bat"
if (-not (Test-Path $vcvars)) {
    Write-Error "Visual Studio 2022 vcvars64.bat not found at $vcvars"
    exit 1
}

if ($BundleInstaller) {
    Write-Host "[2/2] Building Tauri NSIS/MSI installer bundle..."
    cmd /c "`"$vcvars`" && set `"PATH=%USERPROFILE%\.cargo\bin;%PATH%`" && cd /d `"$launcherDir`" && .\node_modules\.bin\tauri.cmd build"
    exit $LASTEXITCODE
} else {
    Write-Host "[2/2] Building standalone release executable..."
    cmd /c "`"$vcvars`" && set `"PATH=%USERPROFILE%\.cargo\bin;%PATH%`" && cd /d `"$launcherDir\src-tauri`" && cargo build --release"
    exit $LASTEXITCODE
}
