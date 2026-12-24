#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LIBS_DIR="$SCRIPT_DIR/../app/libs"
mkdir -p "$LIBS_DIR"

TARGET="$LIBS_DIR/sherpa-onnx-2.0.4.aar"
URL="https://huggingface.co/csukuangfj2/sherpa-onnx-libs/resolve/main/android/aar/sherpa-onnx-2.0.4.aar"

if [ -f "$TARGET" ]; then
  echo "Already present: $TARGET"
  exit 0
fi

echo "Downloading sherpa-onnx-2.0.4.aar (ONNX Runtime 1.28.2)..."
curl -fL -o "$TARGET" "$URL"
echo "Saved to $TARGET"
