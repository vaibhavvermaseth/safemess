#!/usr/bin/env bash
set -euo pipefail

SCRIPT_PATH="$(readlink -f "${BASH_SOURCE[0]}")"
ROOT_DIR="$(cd "$(dirname "$SCRIPT_PATH")" && pwd)"
BACKEND_DIR="$ROOT_DIR/backend"
VENV_DIR="$BACKEND_DIR/.venv"
HOST="${SAFEMESS_HOST:-0.0.0.0}"
PORT="${SAFEMESS_PORT:-8000}"

if ! command -v python3 >/dev/null 2>&1; then
  echo "Error: python3 is not installed." >&2
  exit 1
fi

if [ ! -d "$VENV_DIR" ]; then
  echo "[safeMess] Creating Python virtual environment..."
  python3 -m venv "$VENV_DIR"
fi

if ! "$VENV_DIR/bin/python" -c "import fastapi, uvicorn, websockets, cryptography" >/dev/null 2>&1; then
  echo "[safeMess] Installing backend dependencies..."
  "$VENV_DIR/bin/pip" install -r "$BACKEND_DIR/requirements.txt"
fi

copy_to_clipboard() {
  local text="$1"
  if command -v wl-copy >/dev/null 2>&1; then
    printf "%s" "$text" | wl-copy && return 0
  elif command -v xclip >/dev/null 2>&1; then
    printf "%s" "$text" | xclip -selection clipboard && return 0
  fi
  return 1
}

cd "$BACKEND_DIR"

DOMAIN_URL="${SAFEMESS_PUBLIC_URL:-https://safemess.d1vy.in}"

if [[ "${1:-}" == "--tunnel" ]]; then
  if ! command -v cloudflared >/dev/null 2>&1; then
    echo ""
    echo "Error: cloudflared is not installed."
    echo "Install cloudflared to expose safeMess on $DOMAIN_URL."
    echo ""
    exit 1
  fi

  "$VENV_DIR/bin/uvicorn" main:app --host 127.0.0.1 --port "$PORT" --ws-max-size 16777216 --log-level warning &
  UVICORN_PID=$!
  trap 'kill "$UVICORN_PID" 2>/dev/null || true' EXIT
  sleep 1

  echo "[safeMess] Local server ready on http://localhost:$PORT"

  if [[ "${2:-}" == "--quick" ]]; then
    echo "[safeMess] Opening temporary Cloudflare quick tunnel (Ctrl+C to stop)..."
    PRINTED_URL=0
    cloudflared tunnel --no-autoupdate --protocol http2 --url "http://127.0.0.1:$PORT" 2>&1 | while IFS= read -r line; do
      if [[ "$PRINTED_URL" -eq 0 ]] && [[ "$line" =~ (https://[a-zA-Z0-9-]+\.trycloudflare\.com) ]]; then
        URL="${BASH_REMATCH[1]}"
        PRINTED_URL=1
        echo ""
        echo "============================================================"
        echo "  safeMess is LIVE!"
        echo "  Quick Tunnel URL: $URL"
        if copy_to_clipboard "$URL"; then
          echo "  (Copied to clipboard)"
        fi
        echo "============================================================"
        echo ""
      elif [[ "$line" == *"ERR"* ]] || [[ "$line" == *"Registered tunnel connection"* ]]; then
        echo "[tunnel] $line"
      fi
    done
  else
    echo "[safeMess] Starting Cloudflare Tunnel for $DOMAIN_URL (Ctrl+C to stop)..."
    echo ""
    echo "============================================================"
    echo "  safeMess is LIVE!"
    echo "  Permanent URL: $DOMAIN_URL"
    if copy_to_clipboard "$DOMAIN_URL"; then
      echo "  (Copied to clipboard)"
    fi
    echo "============================================================"
    echo ""
    if [[ -n "${SAFEMESS_CLOUDFLARE_TOKEN:-}" ]]; then
      cloudflared tunnel --no-autoupdate --protocol http2 run --token "$SAFEMESS_CLOUDFLARE_TOKEN"
    elif [[ -n "${SAFEMESS_CLOUDFLARE_TUNNEL:-}" ]]; then
      cloudflared tunnel --no-autoupdate --protocol http2 run "$SAFEMESS_CLOUDFLARE_TUNNEL"
    elif [[ -f "$HOME/.cloudflared/config.yml" ]] || [[ -f "/etc/cloudflared/config.yml" ]]; then
      cloudflared tunnel --no-autoupdate --protocol http2 run
    else
      cloudflared tunnel --no-autoupdate --protocol http2 run safemess
    fi
  fi
else
  echo "[safeMess] Starting locally on http://localhost:$PORT"
  echo "[safeMess] Tip: run './start.sh --tunnel' to expose $DOMAIN_URL via cloudflared."
  exec "$VENV_DIR/bin/uvicorn" main:app --host "$HOST" --port "$PORT" --ws-max-size 16777216
fi
