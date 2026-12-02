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

if ! "$VENV_DIR/bin/python" -c "import fastapi, uvicorn, websockets" >/dev/null 2>&1; then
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

if [[ "${1:-}" == "--tunnel" ]]; then
  USE_TAILSCALE=0
  TS_DNS=""
  if [[ "${2:-}" != "--cloudflare" ]] && command -v tailscale >/dev/null 2>&1; then
    TS_DNS="$(tailscale status --json 2>/dev/null | python3 -c 'import sys,json; d=json.load(sys.stdin); print((d.get("Self",{}).get("DNSName") or "").rstrip(".")) if d.get("BackendState")=="Running" else print("")' 2>/dev/null || true)"
    if [[ -n "$TS_DNS" ]]; then
      USE_TAILSCALE=1
    fi
  fi

  "$VENV_DIR/bin/uvicorn" main:app --host 127.0.0.1 --port "$PORT" --ws-max-size 16777216 --log-level warning &
  UVICORN_PID=$!
  trap 'kill "$UVICORN_PID" 2>/dev/null || true' EXIT
  sleep 1

  echo "[safeMess] Local server ready on http://localhost:$PORT"

  if [[ "$USE_TAILSCALE" -eq 1 ]]; then
    URL="https://$TS_DNS"
    echo "[safeMess] Starting permanent Tailscale Funnel (Ctrl+C to stop)..."
    echo ""
    echo "============================================================"
    echo "  safeMess is LIVE!"
    echo "  Permanent URL: $URL"
    if copy_to_clipboard "$URL"; then
      echo "  (Copied to clipboard)"
    fi
    echo "============================================================"
    echo ""
    tailscale funnel "$PORT"
  else
    if ! command -v cloudflared >/dev/null 2>&1; then
      echo ""
      echo "Neither Tailscale Funnel nor cloudflared is ready."
      echo "Install Tailscale or cloudflared to expose safeMess publicly."
      echo ""
      exit 1
    fi

    echo "[safeMess] Opening public Cloudflare HTTPS tunnel (Ctrl+C to stop)..."
    PRINTED_URL=0
    cloudflared tunnel --protocol http2 --url "http://127.0.0.1:$PORT" 2>&1 | while IFS= read -r line; do
      if [[ "$PRINTED_URL" -eq 0 ]] && [[ "$line" =~ (https://[a-zA-Z0-9-]+\.trycloudflare\.com) ]]; then
        URL="${BASH_REMATCH[1]}"
        PRINTED_URL=1
        echo ""
        echo "============================================================"
        echo "  safeMess is LIVE!"
        echo "  URL: $URL"
        if copy_to_clipboard "$URL"; then
          echo "  (Copied to clipboard)"
        fi
        echo "============================================================"
        echo ""
      elif [[ "$line" == *"ERR"* ]] || [[ "$line" == *"Registered tunnel connection"* ]]; then
        echo "[tunnel] $line"
      fi
    done
  fi
else
  echo "[safeMess] Starting locally on http://localhost:$PORT"
  echo "[safeMess] Tip: run 'safemess --tunnel' for your public HTTPS endpoint."
  exec "$VENV_DIR/bin/uvicorn" main:app --host "$HOST" --port "$PORT" --ws-max-size 16777216
fi
