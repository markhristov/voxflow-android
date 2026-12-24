$ErrorActionPreference = "Stop"
$libsDir = Join-Path $PSScriptRoot "..\app\libs"
New-Item -ItemType Directory -Force -Path $libsDir | Out-Null

$target = Join-Path $libsDir "sherpa-onnx-2.0.4.aar"
$url = "https://huggingface.co/csukuangfj2/sherpa-onnx-libs/resolve/main/android/aar/sherpa-onnx-2.0.4.aar"

if (Test-Path $target) {
    Write-Host "Already present: $target"
    exit 0
}

Write-Host "Downloading sherpa-onnx-2.0.4.aar (ONNX Runtime 1.28.2)..."
Invoke-WebRequest -Uri $url -OutFile $target
Write-Host "Saved to $target"
