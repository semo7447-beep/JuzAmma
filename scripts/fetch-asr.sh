#!/usr/bin/env bash
# ينزّل مكتبة sherpa-onnx ونموذج القرآن (quran-asr-tiny) قبل البناء
set -euo pipefail
SHERPA=1.12.15
mkdir -p app/libs app/src/main/assets/quran-asr
if [ ! -s app/libs/sherpa-onnx.aar ]; then
  curl -fsSL --retry 3 -o app/libs/sherpa-onnx.aar \
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$SHERPA/sherpa-onnx-$SHERPA.aar"
fi
for f in model.int8.onnx tokens.txt spelling.json; do
  if [ ! -s "app/src/main/assets/quran-asr/$f" ]; then
    curl -fsSL --retry 3 -o "app/src/main/assets/quran-asr/$f" \
      "https://huggingface.co/Abdou/quran-asr-tiny/resolve/main/$f"
  fi
done
ls -la app/libs app/src/main/assets/quran-asr
