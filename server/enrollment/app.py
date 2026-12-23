from __future__ import annotations

import hashlib
import hmac
import json
import os
import secrets
import signal
import sqlite3
import subprocess
import tempfile
import time
from contextlib import contextmanager
from pathlib import Path
from typing import Any

from cryptography.fernet import Fernet
from fastapi import FastAPI, Header, HTTPException, Request
from pydantic import BaseModel, Field

DB_PATH = Path(os.getenv("ENROLLMENT_DB", "/data/enrollment.sqlite3"))
CONFIG_DIR = Path(os.getenv("MOSQUITTO_CONFIG_DIR", "/mosquitto/config"))
PASSWORD_FILE = CONFIG_DIR / "passwords"
ACL_FILE = CONFIG_DIR / "acl"
TOKEN_TTL_SECONDS = 300
BOOTSTRAP_TOKENS: dict[str, str] = json.loads(os.getenv("DEVICE_BOOTSTRAP_TOKENS", "{}"))
FERNET_KEY = os.getenv("ENROLLMENT_FERNET_KEY", "")
PUBLIC_ENROLLMENT_URL = os.getenv("PUBLIC_ENROLLMENT_URL", "")

app = FastAPI(title="CAR TUNING KZ GPS Enrollment API", version="1.0.0")


def db() -> sqlite3.Connection:
    DB_PATH.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(DB_PATH, timeout=10, isolation_level=None)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA journal_mode=WAL")
    conn.execute("PRAGMA foreign_keys=ON")
    return conn


@contextmanager
def database():
    conn = db()
    try:
        yield conn
    finally:
        conn.close()


def init_db() -> None:
    with database() as conn:
        conn.executescript("""
        CREATE TABLE IF NOT EXISTS pairing_sessions (
            id TEXT PRIMARY KEY,
            vehicle_id TEXT NOT NULL,
            token_hash TEXT NOT NULL,
            status TEXT NOT NULL CHECK(status IN ('pending','claimed','approved','expired','cancelled')),
            owner_label TEXT,
            created_at INTEGER NOT NULL,
            expires_at INTEGER NOT NULL,
            owner_username TEXT UNIQUE,
            owner_password_enc BLOB,
            credential_delivered_at INTEGER
        );
        CREATE INDEX IF NOT EXISTS idx_pairing_vehicle_status
          ON pairing_sessions(vehicle_id, status);
        CREATE TABLE IF NOT EXISTS request_limits (
            bucket TEXT PRIMARY KEY,
            window_start INTEGER NOT NULL,
            request_count INTEGER NOT NULL
        );
        """)


@app.on_event("startup")
def startup() -> None:
    init_db()



def enforce_rate_limit(conn: sqlite3.Connection, bucket: str, limit: int, window_seconds: int = 300) -> None:
    now = int(time.time())
    row = conn.execute("SELECT window_start, request_count FROM request_limits WHERE bucket=?", (bucket,)).fetchone()
    if row is None or row["window_start"] + window_seconds <= now:
        conn.execute(
            "INSERT INTO request_limits(bucket, window_start, request_count) VALUES(?,?,1) "
            "ON CONFLICT(bucket) DO UPDATE SET window_start=excluded.window_start, request_count=1",
            (bucket, now),
        )
        conn.commit()
        return
    if row["request_count"] >= limit:
        retry_after = max(1, row["window_start"] + window_seconds - now)
        raise HTTPException(429, "Too many requests", headers={"Retry-After": str(retry_after)})
    conn.execute("UPDATE request_limits SET request_count=request_count+1 WHERE bucket=?", (bucket,))
    conn.commit()


def token_digest(token: str) -> str:
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def require_device(device_id: str, authorization: str | None) -> None:
    expected = BOOTSTRAP_TOKENS.get(device_id)
    supplied = authorization.removeprefix("Bearer ").strip() if authorization else ""
    if not expected or not hmac.compare_digest(expected, supplied):
        raise HTTPException(401, "Invalid device credentials")


def get_session(conn: sqlite3.Connection, session_id: str) -> sqlite3.Row:
    row = conn.execute("SELECT * FROM pairing_sessions WHERE id=?", (session_id,)).fetchone()
    if row is None:
        raise HTTPException(404, "Pairing session not found")
    if row["expires_at"] <= int(time.time()) and row["status"] in ("pending", "claimed"):
        raise HTTPException(410, "Pairing session expired")
    return row


def encryptor() -> Fernet:
    if not FERNET_KEY:
        raise RuntimeError("ENROLLMENT_FERNET_KEY is not configured")
    return Fernet(FERNET_KEY.encode("ascii"))


def atomic_write(path: Path, data: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix=path.name + ".", dir=path.parent)
    try:
        with os.fdopen(fd, "wb") as stream:
            stream.write(data)
            stream.flush()
            os.fsync(stream.fileno())
        os.chown(tmp_name, 1883, 1883)
        os.chmod(tmp_name, 0o640)
        os.replace(tmp_name, path)
    finally:
        if os.path.exists(tmp_name):
            os.unlink(tmp_name)


def revoke_owner(vehicle_id: str, username: str) -> None:
    if not PASSWORD_FILE.exists() or not ACL_FILE.exists():
        raise RuntimeError("Mosquitto password and ACL files must exist before revocation")
    with tempfile.TemporaryDirectory(dir=CONFIG_DIR) as tmp:
        temp_passwords = Path(tmp) / "passwords"
        temp_acl = Path(tmp) / "acl"
        temp_passwords.write_bytes(PASSWORD_FILE.read_bytes())
        os.chmod(temp_passwords, 0o600)
        subprocess.run(
            ["mosquitto_passwd", "-D", str(temp_passwords), username],
            check=True, capture_output=True, text=True, timeout=10,
        )
        acl_lines = ACL_FILE.read_text(encoding="utf-8").splitlines()
        marker = f"# BEGIN ENROLLMENT {username}"
        end_marker = f"# END ENROLLMENT {username}"
        if marker not in acl_lines or end_marker not in acl_lines:
            raise RuntimeError("Owner ACL block was not found")
        start = acl_lines.index(marker)
        end = acl_lines.index(end_marker, start)
        del acl_lines[start:end + 1]
        temp_acl.write_text("\n".join(acl_lines).rstrip() + "\n", encoding="utf-8")
        old_passwords, old_acl = PASSWORD_FILE.read_bytes(), ACL_FILE.read_bytes()
        try:
            atomic_write(PASSWORD_FILE, temp_passwords.read_bytes())
            atomic_write(ACL_FILE, temp_acl.read_bytes())
            os.kill(1, signal.SIGHUP)
        except Exception:
            atomic_write(PASSWORD_FILE, old_passwords)
            atomic_write(ACL_FILE, old_acl)
            try:
                os.kill(1, signal.SIGHUP)
            except OSError:
                pass
            raise


def provision_owner(vehicle_id: str, username: str, password: str) -> None:
    if not PASSWORD_FILE.exists() or not ACL_FILE.exists():
        raise RuntimeError("Mosquitto password and ACL files must exist before enrollment")
    with tempfile.TemporaryDirectory(dir=CONFIG_DIR) as tmp:
        temp_passwords = Path(tmp) / "passwords"
        temp_acl = Path(tmp) / "acl"
        temp_passwords.write_bytes(PASSWORD_FILE.read_bytes())
        os.chmod(temp_passwords, 0o600)
        subprocess.run(
            ["mosquitto_passwd", "-b", str(temp_passwords), username, password],
            check=True, capture_output=True, text=True, timeout=10,
        )
        acl = ACL_FILE.read_text(encoding="utf-8")
        marker = f"# BEGIN ENROLLMENT {username}"
        if marker in acl:
            raise RuntimeError("Credential already exists")
        block = (
            f"\n{marker}\n"
            f"user {username}\n"
            f"topic write vehicles/{vehicle_id}/commands\n"
            f"topic read vehicles/{vehicle_id}/telemetry\n"
            f"topic read vehicles/{vehicle_id}/status\n"
            f"# END ENROLLMENT {username}\n"
        )
        temp_acl.write_text(acl.rstrip() + "\n" + block, encoding="utf-8")
        old_passwords, old_acl = PASSWORD_FILE.read_bytes(), ACL_FILE.read_bytes()
        try:
            atomic_write(PASSWORD_FILE, temp_passwords.read_bytes())
            atomic_write(ACL_FILE, temp_acl.read_bytes())
            # The API shares the broker PID namespace. SIGHUP makes Mosquitto reload
            # password_file and acl_file; it does not expose a public admin endpoint.
            os.kill(1, signal.SIGHUP)
        except Exception:
            atomic_write(PASSWORD_FILE, old_passwords)
            atomic_write(ACL_FILE, old_acl)
            try:
                os.kill(1, signal.SIGHUP)
            except OSError:
                pass
            raise


class CreateSession(BaseModel):
    device_id: str = Field(min_length=3, max_length=64)


class ClaimSession(BaseModel):
    token: str = Field(min_length=32, max_length=128)
    owner_label: str = Field(min_length=1, max_length=80)


class DeviceAction(BaseModel):
    device_id: str = Field(min_length=3, max_length=64)


class CredentialRequest(BaseModel):
    token: str = Field(min_length=32, max_length=128)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


@app.post("/v1/pairing-sessions")
def create_pairing_session(payload: CreateSession, authorization: str | None = Header(default=None)) -> dict[str, Any]:
    require_device(payload.device_id, authorization)
    if not PUBLIC_ENROLLMENT_URL.startswith("https://"):
        raise HTTPException(503, "PUBLIC_ENROLLMENT_URL must be configured with HTTPS")
    token = secrets.token_urlsafe(32)
    session_id = secrets.token_urlsafe(18)
    now = int(time.time())
    expires = now + TOKEN_TTL_SECONDS
    vehicle_id = payload.device_id
    with database() as conn:
        conn.execute(
            "INSERT INTO pairing_sessions(id,vehicle_id,token_hash,status,created_at,expires_at) VALUES(?,?,?,'pending',?,?)",
            (session_id, vehicle_id, token_digest(token), now, expires),
        )
    return {
        "protocol": "ctkz-pair-v1",
        "sessionId": session_id,
        "token": token,
        "expiresAt": expires,
        "enrollmentUrl": PUBLIC_ENROLLMENT_URL.rstrip("/") + "/v1/pairing-sessions/" + session_id + "/claim",
    }


@app.post("/v1/pairing-sessions/{session_id}/claim")
def claim_pairing_session(session_id: str, payload: ClaimSession, request: Request) -> dict[str, str]:
    with database() as conn:
        conn.execute("BEGIN IMMEDIATE")
        client_ip = request.client.host if request.client else "unknown"
        enforce_rate_limit(conn, f"claim:{session_id}:{client_ip}", 5)
        conn.execute("BEGIN IMMEDIATE")
        row = get_session(conn, session_id)
        if row["status"] != "pending" or not hmac.compare_digest(row["token_hash"], token_digest(payload.token)):
            conn.rollback()
            raise HTTPException(409, "Pairing session is invalid or already claimed")
        conn.execute(
            "UPDATE pairing_sessions SET status='claimed', owner_label=? WHERE id=?",
            (payload.owner_label.strip(), session_id),
        )
        conn.commit()
    return {"status": "awaiting_vehicle_approval", "vehicleId": row["vehicle_id"], "ownerLabel": payload.owner_label.strip()}


@app.get("/v1/device/pairing-sessions/{session_id}")
def get_pending_claim(session_id: str, device_id: str, authorization: str | None = Header(default=None)) -> dict[str, Any]:
    require_device(device_id, authorization)
    with database() as conn:
        row = get_session(conn, session_id)
        if row["vehicle_id"] != device_id:
            raise HTTPException(404, "Pairing session not found")
        if row["status"] != "claimed":
            return {"status": row["status"]}
        return {"status": "claimed", "sessionId": session_id, "vehicleId": device_id, "ownerLabel": row["owner_label"]}


@app.post("/v1/device/pairing-sessions/{session_id}/approve")
def approve_claim(session_id: str, payload: DeviceAction, authorization: str | None = Header(default=None)) -> dict[str, str]:
    require_device(payload.device_id, authorization)
    with database() as conn:
        conn.execute("BEGIN IMMEDIATE")
        row = get_session(conn, session_id)
        if row["vehicle_id"] != payload.device_id or row["status"] != "claimed":
            conn.rollback()
            raise HTTPException(409, "No pending claim to approve")
        username = "ctkz-" + secrets.token_hex(12)
        password = secrets.token_urlsafe(32)
        try:
            cipher = encryptor()
            encrypted = cipher.encrypt(password.encode("utf-8"))
            provision_owner(row["vehicle_id"], username, password)
            conn.execute(
                "UPDATE pairing_sessions SET status='approved', owner_username=?, owner_password_enc=? WHERE id=?",
                (username, encrypted, session_id),
            )
            conn.commit()
        except Exception:
            conn.rollback()
            raise HTTPException(503, "Credential provisioning failed; pairing was not completed")
    return {"status": "approved", "ownerCredential": "ready_for_owner_retrieval"}


@app.post("/v1/pairing-sessions/{session_id}/credential")
def retrieve_owner_credential(session_id: str, payload: CredentialRequest, request: Request) -> dict[str, str]:
    with database() as conn:
        conn.execute("BEGIN IMMEDIATE")
        client_ip = request.client.host if request.client else "unknown"
        enforce_rate_limit(conn, f"credential:{session_id}:{client_ip}", 140)
        conn.execute("BEGIN IMMEDIATE")
        row = get_session(conn, session_id)
        if not hmac.compare_digest(row["token_hash"], token_digest(payload.token)):
            conn.rollback()
            raise HTTPException(401, "Invalid pairing token")
        if row["status"] != "approved" or row["credential_delivered_at"] is not None:
            conn.rollback()
            raise HTTPException(409, "Credential is not available or was already retrieved")
        password = encryptor().decrypt(row["owner_password_enc"]).decode("utf-8")
        conn.execute(
            "UPDATE pairing_sessions SET credential_delivered_at=? WHERE id=?",
            (int(time.time()), session_id),
        )
        conn.commit()
    return {
        "brokerUsername": row["owner_username"],
        "brokerPassword": password,
        "vehicleId": row["vehicle_id"],
        "role": "owner",
    }


@app.post("/v1/pairing-sessions/{session_id}/revoke")
def revoke_pairing_credential(session_id: str, payload: CredentialRequest, request: Request) -> dict[str, str]:
    with database() as conn:
        conn.execute("BEGIN IMMEDIATE")
        client_ip = request.client.host if request.client else "unknown"
        enforce_rate_limit(conn, f"revoke:{session_id}:{client_ip}", 5)
        conn.execute("BEGIN IMMEDIATE")
        row = get_session(conn, session_id)
        if not hmac.compare_digest(row["token_hash"], token_digest(payload.token)):
            conn.rollback()
            raise HTTPException(401, "Invalid pairing token")
        if row["status"] != "approved" or not row["owner_username"]:
            conn.rollback()
            raise HTTPException(409, "No active owner credential to revoke")
        try:
            revoke_owner(row["vehicle_id"], row["owner_username"])
            conn.execute("UPDATE pairing_sessions SET status='cancelled' WHERE id=?", (session_id,))
            conn.commit()
        except Exception:
            conn.rollback()
            raise HTTPException(503, "Credential revocation failed")
    return {"status": "revoked", "vehicleId": row["vehicle_id"]}


@app.post("/v1/device/pairing-sessions/{session_id}/reject")
def reject_claim(session_id: str, payload: DeviceAction, authorization: str | None = Header(default=None)) -> dict[str, str]:
    require_device(payload.device_id, authorization)
    with database() as conn:
        conn.execute("BEGIN IMMEDIATE")
        row = get_session(conn, session_id)
        if row["vehicle_id"] != payload.device_id:
            conn.rollback()
            raise HTTPException(404, "Pairing session not found")
        if row["status"] != "claimed":
            conn.rollback()
            raise HTTPException(409, "No pending claim to reject")
        conn.execute("UPDATE pairing_sessions SET status='cancelled' WHERE id=?", (session_id,))
        conn.commit()
    return {"status": "rejected", "vehicleId": row["vehicle_id"]}
