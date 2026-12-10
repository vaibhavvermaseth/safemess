"""Pydantic request schemas with centralized input validation."""

from datetime import datetime, timezone
from typing import Optional

from fastapi import HTTPException
from pydantic import BaseModel, field_validator

from security import (
    MAX_PASSWORD_LENGTH,
    MIN_PASSWORD_LENGTH,
    normalize_handle,
    validate_avatar_data_url,
    validate_base64_blob,
    validate_display_name,
    validate_handle,
    validate_spki_public_key,
)


class RegisterRequest(BaseModel):
    username: str
    display_name: str = ""
    password: str
    public_key: str
    encrypted_private_key: str = ""
    key_salt: str = ""
    key_iv: str = ""

    @field_validator("username")
    @classmethod
    def validate_username(cls, value: str) -> str:
        ok, norm, reason = validate_handle(value)
        if not ok:
            raise ValueError(reason or "Invalid username")
        return norm

    @field_validator("display_name")
    @classmethod
    def validate_disp(cls, value: str) -> str:
        return validate_display_name(value)

    @field_validator("password")
    @classmethod
    def validate_password(cls, value: str) -> str:
        if len(value) < MIN_PASSWORD_LENGTH or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError(f"Password must be {MIN_PASSWORD_LENGTH}–{MAX_PASSWORD_LENGTH} characters")
        return value

    @field_validator("public_key")
    @classmethod
    def validate_pk(cls, value: str) -> str:
        return validate_spki_public_key(value)

    @field_validator("encrypted_private_key")
    @classmethod
    def validate_enc_priv(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=32, max_bytes=4096, field_name="encrypted_private_key")

    @field_validator("key_salt")
    @classmethod
    def validate_salt(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=8, max_bytes=64, field_name="key_salt")

    @field_validator("key_iv")
    @classmethod
    def validate_kiv(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=12, max_bytes=16, field_name="key_iv")


class LoginRequest(BaseModel):
    username: str
    password: str
    public_key: Optional[str] = None

    @field_validator("username")
    @classmethod
    def validate_username(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Invalid username")
        return cleaned

    @field_validator("password")
    @classmethod
    def validate_pw(cls, value: str) -> str:
        if not value or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError("Invalid password")
        return value

    @field_validator("public_key")
    @classmethod
    def validate_opt_pk(cls, value: Optional[str]) -> Optional[str]:
        if value is None or not value.strip():
            return None
        return validate_spki_public_key(value)


class KeyBackupRequest(BaseModel):
    public_key: str
    encrypted_private_key: str
    key_salt: str
    key_iv: str

    @field_validator("public_key")
    @classmethod
    def validate_pk(cls, value: str) -> str:
        return validate_spki_public_key(value)

    @field_validator("encrypted_private_key")
    @classmethod
    def validate_enc(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=32, max_bytes=4096, field_name="encrypted_private_key")

    @field_validator("key_salt")
    @classmethod
    def validate_salt(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=8, max_bytes=64, field_name="key_salt")

    @field_validator("key_iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=16, field_name="key_iv")


class AvatarRequest(BaseModel):
    avatar: str

    @field_validator("avatar")
    @classmethod
    def validate_avatar(cls, value: str) -> str:
        return validate_avatar_data_url(value)


class UpdateHandleRequest(BaseModel):
    handle: Optional[str] = None
    display_name: Optional[str] = None

    @field_validator("handle")
    @classmethod
    def validate_h(cls, value: Optional[str]) -> Optional[str]:
        if value is None or not value.strip():
            return None
        ok, norm, reason = validate_handle(value)
        if not ok:
            raise ValueError(reason or "Invalid username")
        return norm

    @field_validator("display_name")
    @classmethod
    def validate_dn(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        return validate_display_name(value)


class ChangePasswordRequest(BaseModel):
    current_password: str
    new_password: str
    encrypted_private_key: str = ""
    key_salt: str = ""
    key_iv: str = ""

    @field_validator("current_password")
    @classmethod
    def validate_curr_pw(cls, value: str) -> str:
        if not value or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError("Invalid current password")
        return value

    @field_validator("new_password")
    @classmethod
    def validate_new_password(cls, value: str) -> str:
        if len(value) < MIN_PASSWORD_LENGTH or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError(f"New password must be {MIN_PASSWORD_LENGTH}–{MAX_PASSWORD_LENGTH} characters")
        return value

    @field_validator("encrypted_private_key")
    @classmethod
    def validate_enc(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=32, max_bytes=4096, field_name="encrypted_private_key")

    @field_validator("key_salt")
    @classmethod
    def validate_salt(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=8, max_bytes=64, field_name="key_salt")

    @field_validator("key_iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_base64_blob(value, min_bytes=12, max_bytes=16, field_name="key_iv")


class DeleteAccountRequest(BaseModel):
    password: str

    @field_validator("password")
    @classmethod
    def validate_del_pw(cls, value: str) -> str:
        if not value or len(value) > MAX_PASSWORD_LENGTH:
            raise ValueError("Invalid password")
        return value


class EditMessageRequest(BaseModel):
    ciphertext: str
    iv: str

    @field_validator("ciphertext")
    @classmethod
    def validate_cipher(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=16, max_bytes=6_291_456, field_name="ciphertext")

    @field_validator("iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=12, field_name="iv")


class SendMessageRequest(BaseModel):
    recipient: str
    ciphertext: str
    iv: str
    is_media: bool = False
    reply_to_id: Optional[int] = None
    client_msg_id: Optional[str] = None
    expires_in_seconds: Optional[int] = None

    @field_validator("expires_in_seconds")
    @classmethod
    def validate_expires_in(cls, value: Optional[int]) -> Optional[int]:
        if value is None or value == 0:
            return None
        if value < 1 or value > 2_592_000:
            raise ValueError("expires_in_seconds must be between 1 and 2592000 (30 days)")
        return value

    @field_validator("recipient")
    @classmethod
    def validate_rec(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Invalid recipient")
        return cleaned

    @field_validator("ciphertext")
    @classmethod
    def validate_cipher(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=16, max_bytes=6_291_456, field_name="ciphertext")

    @field_validator("iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=12, field_name="iv")

    @field_validator("client_msg_id")
    @classmethod
    def validate_cmi(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        cleaned = value.strip()
        if len(cleaned) > 128:
            raise ValueError("client_msg_id too long")
        return cleaned


class ScheduleMessageRequest(SendMessageRequest):
    scheduled_for: str

    @field_validator("scheduled_for")
    @classmethod
    def validate_scheduled_for(cls, value: str) -> str:
        raw = value.strip()
        if not raw:
            raise ValueError("scheduled_for is required")
        normalized = raw.replace(" ", "T")
        if normalized.endswith("Z"):
            normalized = normalized[:-1] + "+00:00"
        try:
            dt = datetime.fromisoformat(normalized)
        except ValueError as exc:
            raise ValueError("Invalid scheduled_for ISO timestamp") from exc
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=timezone.utc)
        else:
            dt = dt.astimezone(timezone.utc)
        return dt.strftime("%Y-%m-%d %H:%M:%S")


class AddContactRequest(BaseModel):
    username: str = ""
    handle: str = ""
    uid: str = ""

    def resolve_handle(self) -> str:
        raw = self.username or self.handle or self.uid
        ok, norm, reason = validate_handle(raw)
        if not ok:
            raise HTTPException(status_code=400, detail=reason or "Invalid @username")
        return norm


class ReactRequest(BaseModel):
    emoji: str

    @field_validator("emoji")
    @classmethod
    def validate_emoji(cls, value: str) -> str:
        cleaned = value.strip()
        if not cleaned or len(cleaned) > 16:
            raise ValueError("Invalid emoji")
        return cleaned


class BlockUserRequest(BaseModel):
    username: str

    @field_validator("username")
    @classmethod
    def validate_block_user(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Username must not be empty")
        return cleaned


ALLOWED_REPORT_REASONS = frozenset({"spam", "harassment", "impersonation", "other"})


class ReportUserRequest(BaseModel):
    username: str
    reason: str
    details: str = ""
    also_block: bool = False

    @field_validator("username")
    @classmethod
    def validate_report_user(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Username must not be empty")
        return cleaned

    @field_validator("reason")
    @classmethod
    def validate_reason(cls, value: str) -> str:
        cleaned = value.strip().lower()
        if cleaned not in ALLOWED_REPORT_REASONS:
            raise ValueError("Reason must be one of: spam, harassment, impersonation, other")
        return cleaned

    @field_validator("details")
    @classmethod
    def validate_details(cls, value: str) -> str:
        cleaned = "".join(ch for ch in (value or "").strip() if ch.isprintable() or ch == "\n")
        return cleaned[:300]


class MarkSeenRequest(BaseModel):
    peer: str

    @field_validator("peer")
    @classmethod
    def validate_peer(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Peer username must not be empty")
        return cleaned


class PrivacySettingsRequest(BaseModel):
    show_online_status: bool
