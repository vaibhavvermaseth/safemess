#!/usr/bin/env bash
set -euo pipefail

SCRIPT_PATH="$(readlink -f "${BASH_SOURCE[0]}")"
ROOT_DIR="$(cd "$(dirname "$SCRIPT_PATH")" && pwd)"
BACKEND_DIR="$ROOT_DIR/backend"
VENV_DIR="$BACKEND_DIR/.venv"
CONFIG_FILE="${XDG_CONFIG_HOME:-$HOME/.config}/safemess/notify.env"
OLD_WA_CONFIG="${XDG_CONFIG_HOME:-$HOME/.config}/safemess/whatsapp.env"
HOST="${SAFEMESS_HOST:-0.0.0.0}"
PORT="${SAFEMESS_PORT:-8000}"

if [ -f "$CONFIG_FILE" ]; then
  # shellcheck disable=SC1090
  source "$CONFIG_FILE"
elif [ -f "$OLD_WA_CONFIG" ]; then
  # shellcheck disable=SC1090
  source "$OLD_WA_CONFIG"
fi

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

send_notifications() {
  local url="$1"
  local sent_any=0

  # 1. ntfy.sh (zero signup, instant push notification to phone)
  if [[ -n "${NTFY_TOPIC:-}" ]]; then
    if curl -fsSL -H "Title: safeMess is Live" -H "Click: $url" -d "Open or share: $url" "https://ntfy.sh/${NTFY_TOPIC}" >/dev/null 2>&1; then
      echo "  (Sent push notification to ntfy topic '$NTFY_TOPIC'!)"
      sent_any=1
    else
      echo "  (Warning: ntfy notification failed)"
    fi
  fi

  # 2. Telegram Bot (official, instant)
  if [[ -n "${TELEGRAM_BOT_TOKEN:-}" && -n "${TELEGRAM_CHAT_ID:-}" ]]; then
    if curl -fsSL -X POST "https://api.telegram.org/bot${TELEGRAM_BOT_TOKEN}/sendMessage" \
      -d "chat_id=${TELEGRAM_CHAT_ID}" \
      --data-urlencode "text=safeMess is live! Open or share: $url" >/dev/null 2>&1; then
      echo "  (Sent link to your Telegram!)"
      sent_any=1
    else
      echo "  (Warning: Telegram notification failed)"
    fi
  fi

  # 3. CallMeBot WhatsApp (if configured)
  if [[ -n "${WHATSAPP_PHONE:-}" && -n "${WHATSAPP_APIKEY:-}" ]]; then
    local encoded_msg
    encoded_msg="$(python3 -c "import urllib.parse, sys; print(urllib.parse.quote(sys.argv[1]))" "safeMess is live! Open or share: $url")"
    local clean_phone="${WHATSAPP_PHONE//+/}"
    if curl -fsSL "https://api.callmebot.com/whatsapp.php?phone=${clean_phone}&text=${encoded_msg}&apikey=${WHATSAPP_APIKEY}" >/dev/null 2>&1; then
      echo "  (Sent link to your WhatsApp!)"
      sent_any=1
    fi
  fi

  if [[ "$sent_any" -eq 0 ]]; then
    echo "  (Tip: configure $CONFIG_FILE with NTFY_TOPIC or TELEGRAM_* to auto-send to your phone)"
  fi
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
    echo "  safeMess is LIVE (Permanent URL)!"
    echo "  Open or share this link: $URL"
    if copy_to_clipboard "$URL"; then
      echo "  (Copied to your clipboard automatically!)"
    fi
    send_notifications "$URL"
    echo "============================================================"
    echo ""
    tailscale funnel "$PORT"
  else
    if ! command -v cloudflared >/dev/null 2>&1; then
      echo ""
      echo "Neither Tailscale Funnel nor cloudflared is ready."
      echo "Install cloudflared on Fedora with:"
      echo "  sudo curl -fsSL https://pkg.cloudflare.com/cloudflared-ascii.repo -o /etc/yum.repos.d/cloudflared.repo"
      echo "  sudo dnf install -y cloudflared"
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
        echo "  Open or share this link: $URL"
        if copy_to_clipboard "$URL"; then
          echo "  (Copied to your clipboard automatically!)"
        fi
        send_notifications "$URL"
        echo "============================================================"
        echo ""
      elif [[ "$line" == *"ERR"* ]] || [[ "$line" == *"Registered tunnel connection"* ]]; then
        echo "[tunnel] $line"
      fi
    done
  fi
else
  echo "[safeMess] Starting locally on http://localhost:$PORT"
  echo "[safeMess] Tip: run 'safemess --tunnel' for a public HTTPS link."
  exec "$VENV_DIR/bin/uvicorn" main:app --host "$HOST" --port "$PORT" --ws-max-size 16777216
fi
