#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
export OPENBLAS_NUM_THREADS=1 OMP_NUM_THREADS=1
python prepare.py "${COUNTDOWN_ROOT:-..}"
"${CXX:-g++}" -ffast-math -O3 -march=native -std=c++17 -fPIC -shared replay/paint.cpp -o replay/paint2.so
python replay/mixaudio.py
if [[ "${1:-}" == "--check" ]]; then
    python check.py
else
    python replay/encode.py "$@"
fi
