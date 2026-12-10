"""Shared pytest fixtures and crypto/mock payload helpers for backend security tests."""

import base64
import os
import sys
import tempfile
from pathlib import Path

_TMP_DIR = tempfile.mkdtemp(prefix="safemess_sec_test_")
os.environ["SAFEMESS_DB_PATH"] = str(Path(_TMP_DIR) / "test_chat.db")
os.environ["SAFEMESS_DISABLE_DOCS"] = "1"
os.environ["SAFEMESS_ALLOWED_ORIGINS"] = "https://safemess.d1vy.in"

BACKEND_DIR = Path(__file__).resolve().parent.parent
if str(BACKEND_DIR) not in sys.path:
    sys.path.insert(0, str(BACKEND_DIR))

import pytest  # noqa: E402
from fastapi.testclient import TestClient  # noqa: E402

import main as app_main  # noqa: E402
from security import rate_limiter  # noqa: E402

VALID_PK = base64.b64encode(b"\x30\x59" + b"\xab" * 89).decode()
VALID_PK_2 = base64.b64encode(b"\x30\x59" + b"\xcd" * 89).decode()
VALID_WRAPPED = base64.b64encode(b"\x11" * 64).decode()
VALID_SALT = base64.b64encode(b"\x22" * 16).decode()
VALID_IV = base64.b64encode(b"\x33" * 12).decode()
VALID_CT = base64.b64encode(b"\x44" * 32).decode()


@pytest.fixture(autouse=True)
def clean_env():
    rate_limiter.reset()
    db_file = Path(os.environ["SAFEMESS_DB_PATH"])
    for p in (db_file, Path(f"{db_file}-wal"), Path(f"{db_file}-shm")):
        if p.exists():
            p.unlink()
    app_main.init_db()
    yield
    rate_limiter.reset()


@pytest.fixture()
def client():
    with TestClient(app_main.app) as c:
        yield c


def register_user(client: TestClient, username: str, password: str = "StrongPass#123", pk: str = VALID_PK):
    return client.post(
        "/api/register",
        json={
            "username": username,
            "password": password,
            "public_key": pk,
            "encrypted_private_key": VALID_WRAPPED,
            "key_salt": VALID_SALT,
            "key_iv": VALID_IV,
        },
    )
