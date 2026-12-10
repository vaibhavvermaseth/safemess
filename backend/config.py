"""Application paths, size caps, and runtime security flags."""

import os
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent
DB_PATH = Path(os.environ.get("SAFEMESS_DB_PATH", str(BASE_DIR / "chat.db")))
FRONTEND_DIR = BASE_DIR.parent / "frontend"

SOFT_DB_CAP_BYTES = 5 * 1024 * 1024 * 1024      # 5 GB normal cap
HARD_DB_CAP_BYTES = 10 * 1024 * 1024 * 1024     # 10 GB burst hard cap
MAX_CIPHERTEXT_CHARS = 8 * 1024 * 1024          # 8 MB max single encrypted payload
MAX_HTTP_BODY_BYTES = 10 * 1024 * 1024          # 10 MB max HTTP request body
DISABLE_DOCS = os.environ.get("SAFEMESS_DISABLE_DOCS", "0") == "1"

ALLOWED_ORIGINS = [
    origin.strip()
    for origin in os.environ.get(
        "SAFEMESS_ALLOWED_ORIGINS",
        "https://safemess.d1vy.in,http://localhost:8000,http://127.0.0.1:8000",
    ).split(",")
    if origin.strip()
]
