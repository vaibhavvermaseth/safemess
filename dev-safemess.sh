#!/usr/bin/env bash
set -euo pipefail

SCRIPT_PATH="$(readlink -f "${BASH_SOURCE[0]}")"
ROOT_DIR="$(cd "$(dirname "$SCRIPT_PATH")" && pwd)"
VENV_DIR="$ROOT_DIR/backend/.venv"
DEV_DIR="$ROOT_DIR/dev-admin"
PORT="${DEV_SAFEMESS_PORT:-8001}"

if [ ! -x "$VENV_DIR/bin/uvicorn" ]; then
  echo "Error: $VENV_DIR not initialized. Run 'safemess' once first." >&2
  exit 1
fi

echo "[dev safeMess] Starting local-only admin dashboard on http://127.0.0.1:$PORT"
cd "$DEV_DIR"
exec "$VENV_DIR/bin/uvicorn" main:app --host 127.0.0.1 --port "$PORT"
