"""Pydantic request schemas with centralized input validation."""

import re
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


def validate_banner_data_url(value: str) -> str:
    cleaned = value.strip()
    if not cleaned:
        return ""
    if len(cleaned) > 560_000:
        raise ValueError("Group banner image is too large (max ~400 KB)")
    if not re.match(r"^data:image/(png|jpeg|jpg|webp);base64,[A-Za-z0-9+/=]+$", cleaned):
        raise ValueError("Banner must be a valid PNG, JPEG, or WebP Data URL")
    return cleaned


class CreateGroupRequest(BaseModel):
    name: str
    description: str = ""
    category: str = "general"
    parent_group_id: Optional[int] = None
    post_permission: str = "everyone"
    slowmode_seconds: int = 0
    banner_data: str = ""
    avatar_data: str = ""
    wrapped_group_key: str
    wrap_iv: str

    @field_validator("name")
    @classmethod
    def validate_name(cls, value: str) -> str:
        cleaned = re.sub(r"\s+", " ", value).strip()
        if len(cleaned) < 2 or len(cleaned) > 60:
            raise ValueError("Group name must be 2 to 60 characters")
        return cleaned

    @field_validator("description")
    @classmethod
    def validate_desc(cls, value: str) -> str:
        cleaned = value.strip()
        if len(cleaned) > 240:
            raise ValueError("Group description max 240 characters")
        return cleaned

    @field_validator("category")
    @classmethod
    def validate_cat(cls, value: str) -> str:
        cleaned = value.strip().lower() or "general"
        if cleaned not in {"general", "home", "hostel", "college", "study", "project"}:
            return "general"
        return cleaned

    @field_validator("post_permission")
    @classmethod
    def validate_perm(cls, value: str) -> str:
        cleaned = value.strip().lower()
        if cleaned not in {"everyone", "admins_only"}:
            raise ValueError("post_permission must be 'everyone' or 'admins_only'")
        return cleaned

    @field_validator("slowmode_seconds")
    @classmethod
    def validate_slowmode(cls, value: int) -> int:
        if value < 0 or value > 3600:
            raise ValueError("slowmode_seconds must be between 0 and 3600")
        return value

    @field_validator("banner_data")
    @classmethod
    def validate_banner(cls, value: str) -> str:
        return validate_banner_data_url(value)

    @field_validator("avatar_data")
    @classmethod
    def validate_avatar(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_avatar_data_url(value)

    @field_validator("wrapped_group_key")
    @classmethod
    def validate_wgk(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=32, max_bytes=128, field_name="wrapped_group_key")

    @field_validator("wrap_iv")
    @classmethod
    def validate_wiv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=12, field_name="wrap_iv")


class UpdateGroupRequest(BaseModel):
    name: Optional[str] = None
    description: Optional[str] = None
    category: Optional[str] = None
    post_permission: Optional[str] = None
    slowmode_seconds: Optional[int] = None
    banner_data: Optional[str] = None
    avatar_data: Optional[str] = None

    @field_validator("name")
    @classmethod
    def validate_name(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        cleaned = re.sub(r"\s+", " ", value).strip()
        if len(cleaned) < 2 or len(cleaned) > 60:
            raise ValueError("Group name must be 2 to 60 characters")
        return cleaned

    @field_validator("description")
    @classmethod
    def validate_desc(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        cleaned = value.strip()
        if len(cleaned) > 240:
            raise ValueError("Group description max 240 characters")
        return cleaned

    @field_validator("post_permission")
    @classmethod
    def validate_perm(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        cleaned = value.strip().lower()
        if cleaned not in {"everyone", "admins_only"}:
            raise ValueError("post_permission must be 'everyone' or 'admins_only'")
        return cleaned

    @field_validator("slowmode_seconds")
    @classmethod
    def validate_slowmode(cls, value: Optional[int]) -> Optional[int]:
        if value is None:
            return None
        if value < 0 or value > 3600:
            raise ValueError("slowmode_seconds must be between 0 and 3600")
        return value

    @field_validator("banner_data")
    @classmethod
    def validate_banner(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        return validate_banner_data_url(value)

    @field_validator("avatar_data")
    @classmethod
    def validate_avatar(cls, value: Optional[str]) -> Optional[str]:
        if value is None:
            return None
        if not value.strip():
            return ""
        return validate_avatar_data_url(value)


class AddGroupMemberRequest(BaseModel):
    username: str
    wrapped_group_key: str
    wrap_iv: str
    role: str = "member"

    @field_validator("username")
    @classmethod
    def validate_uname(cls, value: str) -> str:
        cleaned = normalize_handle(value)
        if not cleaned or len(cleaned) > 64:
            raise ValueError("Invalid username")
        return cleaned

    @field_validator("wrapped_group_key")
    @classmethod
    def validate_wgk(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=32, max_bytes=128, field_name="wrapped_group_key")

    @field_validator("wrap_iv")
    @classmethod
    def validate_wiv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=12, field_name="wrap_iv")

    @field_validator("role")
    @classmethod
    def validate_role(cls, value: str) -> str:
        cleaned = value.strip().lower()
        if cleaned not in {"member", "admin"}:
            raise ValueError("Role must be 'member' or 'admin'")
        return cleaned


class UpdateGroupRoleRequest(BaseModel):
    role: str

    @field_validator("role")
    @classmethod
    def validate_role(cls, value: str) -> str:
        cleaned = value.strip().lower()
        if cleaned not in {"member", "admin"}:
            raise ValueError("Role must be 'member' or 'admin'")
        return cleaned


class MuteGroupMemberRequest(BaseModel):
    minutes: int = 0

    @field_validator("minutes")
    @classmethod
    def validate_mins(cls, value: int) -> int:
        if value < 0 or value > 43_200:
            raise ValueError("Mute duration must be 0 to 43200 minutes")
        return value


class SendGroupMessageRequest(BaseModel):
    ciphertext: str
    iv: str
    is_media: bool = False
    reply_to_id: Optional[int] = None
    expires_in_seconds: Optional[int] = None

    @field_validator("ciphertext")
    @classmethod
    def validate_cipher(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=16, max_bytes=6_291_456, field_name="ciphertext")

    @field_validator("iv")
    @classmethod
    def validate_iv(cls, value: str) -> str:
        return validate_base64_blob(value, min_bytes=12, max_bytes=12, field_name="iv")

    @field_validator("expires_in_seconds")
    @classmethod
    def validate_exp(cls, value: Optional[int]) -> Optional[int]:
        if value is None or value == 0:
            return None
        if value < 1 or value > 2_592_000:
            raise ValueError("Invalid expires_in_seconds")
        return value


class RespondGroupInviteRequest(BaseModel):
    accept: bool


class CreateWorkspaceItemRequest(BaseModel):
    scope_type: str = "personal"
    scope_id: str = ""
    item_type: str = "task"
    title: str
    details: str = ""
    subject_tag: str = ""
    assigned_to: Optional[str] = None
    due_at: Optional[str] = None

    @field_validator("scope_type")
    @classmethod
    def validate_scope(cls, value: str) -> str:
        c = value.strip().lower()
        if c not in {"personal", "chat", "group"}:
            raise ValueError("scope_type must be personal, chat, or group")
        return c

    @field_validator("item_type")
    @classmethod
    def validate_item_type(cls, value: str) -> str:
        c = value.strip().lower()
        if c not in {"reminder", "task", "calendar_event", "pinned_note", "assignment", "study_note"}:
            raise ValueError("Invalid item_type")
        return c

    @field_validator("title")
    @classmethod
    def validate_title(cls, value: str) -> str:
        c = re.sub(r"\s+", " ", value).strip()
        if len(c) < 1 or len(c) > 160:
            raise ValueError("Title must be 1 to 160 characters")
        return c

    @field_validator("details")
    @classmethod
    def validate_details(cls, value: str) -> str:
        return value.strip()[:1200]

    @field_validator("subject_tag")
    @classmethod
    def validate_tag(cls, value: str) -> str:
        return value.strip()[:40]

    @field_validator("assigned_to")
    @classmethod
    def validate_assignee(cls, value: Optional[str]) -> Optional[str]:
        if value is None or not value.strip():
            return None
        return normalize_handle(value)


class CreateMarketplaceListingRequest(BaseModel):
    title: str
    description: str = ""
    category: str = "instrument"
    listing_type: str = "sell"
    price_inr: int = 0
    rent_period: str = ""
    campus: str = ""
    image_data: str = ""

    @field_validator("title")
    @classmethod
    def validate_title(cls, value: str) -> str:
        c = re.sub(r"\s+", " ", value).strip()
        if len(c) < 2 or len(c) > 100:
            raise ValueError("Title must be 2 to 100 characters")
        return c

    @field_validator("description")
    @classmethod
    def validate_desc(cls, value: str) -> str:
        return value.strip()[:600]

    @field_validator("category")
    @classmethod
    def validate_cat(cls, value: str) -> str:
        c = value.strip().lower()
        if c not in {"instrument", "books", "electronics", "lab_gear", "other"}:
            return "other"
        return c

    @field_validator("listing_type")
    @classmethod
    def validate_ltype(cls, value: str) -> str:
        c = value.strip().lower()
        if c not in {"sell", "rent"}:
            raise ValueError("listing_type must be sell or rent")
        return c

    @field_validator("price_inr")
    @classmethod
    def validate_price(cls, value: int) -> int:
        if value < 0 or value > 500_000:
            raise ValueError("price_inr must be between 0 and 500000")
        return value

    @field_validator("image_data")
    @classmethod
    def validate_img(cls, value: str) -> str:
        if not value.strip():
            return ""
        return validate_avatar_data_url(value)
