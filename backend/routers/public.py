"""Public health check and OTA update distribution endpoints."""

import json
import re
from pathlib import Path
from typing import Optional

from fastapi import APIRouter, HTTPException
from fastapi.responses import FileResponse

from config import BASE_DIR
from db import get_db_size_bytes

router = APIRouter()


def _find_release_apk() -> Optional[Path]:
    candidates = [
        BASE_DIR / "updates" / "app-release.apk",
        BASE_DIR.parent / "android" / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk",
    ]
    for path in candidates:
        if path.exists() and path.is_file():
            return path
    return None


def _read_android_version() -> tuple[int, str]:
    version_file = BASE_DIR / "updates" / "version.json"
    if version_file.exists():
        try:
            data = json.loads(version_file.read_text(encoding="utf-8"))
            return int(data.get("version_code", 1)), str(data.get("version_name", "1.0.0"))
        except Exception:
            pass

    gradle_file = BASE_DIR.parent / "android" / "app" / "build.gradle.kts"
    if gradle_file.exists():
        content = gradle_file.read_text(encoding="utf-8")
        code_m = re.search(r"versionCode\s*=\s*(\d+)", content)
        name_m = re.search(r'versionName\s*=\s*"([^"]+)"', content)
        if code_m and name_m:
            return int(code_m.group(1)), name_m.group(1)
    return 1, "1.0.0"


@router.get("/api/health")
def health_check() -> dict:
    return {"status": "ok", "db_bytes": get_db_size_bytes()}


@router.get("/api/app/version")
def get_latest_app_version() -> dict:
    apk_path = _find_release_apk()
    version_code, version_name = _read_android_version()
    return {
        "available": apk_path is not None,
        "version_code": version_code,
        "version_name": version_name,
        "apk_url": "/api/app/download",
    }


@router.get("/api/app/download")
def download_latest_apk():
    apk_path = _find_release_apk()
    if apk_path is None:
        raise HTTPException(status_code=404, detail="Release APK not found on server")
    return FileResponse(
        path=apk_path,
        media_type="application/vnd.android.package-archive",
        filename="safeMess-update.apk",
    )
