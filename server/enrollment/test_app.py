import time

from cryptography.fernet import Fernet
from fastapi.testclient import TestClient

import app as enrollment


def test_qr_pairing_claim_approval_and_single_use_credential(monkeypatch, tmp_path):
    monkeypatch.setattr(enrollment, "DB_PATH", tmp_path / "test.sqlite3")
    monkeypatch.setattr(enrollment, "BOOTSTRAP_TOKENS", {"unit-test-car": "unit-test-secret"})
    monkeypatch.setattr(enrollment, "FERNET_KEY", Fernet.generate_key().decode("ascii"))
    monkeypatch.setattr(enrollment, "PUBLIC_ENROLLMENT_URL", "https://gps.example.test")
    monkeypatch.setattr(enrollment, "provision_owner", lambda vehicle, username, password: None)
    monkeypatch.setattr(enrollment, "revoke_owner", lambda vehicle, username: None)

    with TestClient(enrollment.app) as client:
        created = client.post(
            "/v1/pairing-sessions",
            headers={"Authorization": "Bearer unit-test-secret"},
            json={"device_id": "unit-test-car"},
        )
        assert created.status_code == 200
        qr = created.json()
        assert qr["protocol"] == "ctkz-pair-v1"
        assert qr["expiresAt"] - int(time.time()) <= 300
        assert "token=" not in qr["enrollmentUrl"]

        rejected = client.post(
            "/v1/pairing-sessions",
            headers={"Authorization": "Bearer wrong"},
            json={"device_id": "unit-test-car"},
        )
        assert rejected.status_code == 401

        claim = client.post(
            f"/v1/pairing-sessions/{qr['sessionId']}/claim",
            json={"token": qr["token"], "owner_label": "Owner phone"},
        )
        assert claim.status_code == 200
        assert claim.json()["status"] == "awaiting_vehicle_approval"

        replay = client.post(
            f"/v1/pairing-sessions/{qr['sessionId']}/claim",
            json={"token": qr["token"], "owner_label": "Attacker"},
        )
        assert replay.status_code == 409

        pending = client.get(
            f"/v1/device/pairing-sessions/{qr['sessionId']}",
            params={"device_id": "unit-test-car"},
            headers={"Authorization": "Bearer unit-test-secret"},
        )
        assert pending.status_code == 200
        assert pending.json()["ownerLabel"] == "Owner phone"

        approved = client.post(
            f"/v1/device/pairing-sessions/{qr['sessionId']}/approve",
            headers={"Authorization": "Bearer unit-test-secret"},
            json={"device_id": "unit-test-car"},
        )
        assert approved.status_code == 200

        credential = client.post(
            f"/v1/pairing-sessions/{qr['sessionId']}/credential",
            json={"token": qr["token"]},
        )
        assert credential.status_code == 200
        assert credential.json()["role"] == "owner"
        assert credential.json()["vehicleId"] == "unit-test-car"
        assert len(credential.json()["brokerPassword"]) >= 40

        second_read = client.post(
            f"/v1/pairing-sessions/{qr['sessionId']}/credential",
            json={"token": qr["token"]},
        )
        assert second_read.status_code == 409

        revoked = client.post(
            f"/v1/pairing-sessions/{qr['sessionId']}/revoke",
            json={"token": qr["token"]},
        )
        assert revoked.status_code == 200
        assert revoked.json()["status"] == "revoked"
        after_revoke = client.post(
            f"/v1/pairing-sessions/{qr['sessionId']}/credential",
            json={"token": qr["token"]},
        )
        assert after_revoke.status_code == 409



def test_head_unit_can_reject_claim_and_other_device_cannot(monkeypatch, tmp_path):
    monkeypatch.setattr(enrollment, "DB_PATH", tmp_path / "reject.sqlite3")
    monkeypatch.setattr(enrollment, "BOOTSTRAP_TOKENS", {
        "unit-test-car": "unit-test-secret",
        "other-car": "other-secret",
    })
    monkeypatch.setattr(enrollment, "PUBLIC_ENROLLMENT_URL", "https://gps.example.test")
    with TestClient(enrollment.app) as client:
        created = client.post(
            "/v1/pairing-sessions",
            headers={"Authorization": "Bearer unit-test-secret"},
            json={"device_id": "unit-test-car"},
        )
        qr = created.json()
        claim = client.post(
            f"/v1/pairing-sessions/{qr['sessionId']}/claim",
            json={"token": qr["token"], "owner_label": "Unknown phone"},
        )
        assert claim.status_code == 200

        wrong_device = client.post(
            f"/v1/device/pairing-sessions/{qr['sessionId']}/reject",
            headers={"Authorization": "Bearer other-secret"},
            json={"device_id": "other-car"},
        )
        assert wrong_device.status_code == 404

        rejected = client.post(
            f"/v1/device/pairing-sessions/{qr['sessionId']}/reject",
            headers={"Authorization": "Bearer unit-test-secret"},
            json={"device_id": "unit-test-car"},
        )
        assert rejected.status_code == 200
        assert rejected.json()["status"] == "rejected"

        retry = client.post(
            f"/v1/pairing-sessions/{qr['sessionId']}/claim",
            json={"token": qr["token"], "owner_label": "Replay"},
        )
        assert retry.status_code == 409


def test_claim_rate_limit_counts_invalid_tokens(monkeypatch, tmp_path):
    monkeypatch.setattr(enrollment, "DB_PATH", tmp_path / "limits.sqlite3")
    monkeypatch.setattr(enrollment, "BOOTSTRAP_TOKENS", {"unit-test-car": "unit-test-secret"})
    monkeypatch.setattr(enrollment, "PUBLIC_ENROLLMENT_URL", "https://gps.example.test")
    with TestClient(enrollment.app) as client:
        created = client.post(
            "/v1/pairing-sessions",
            headers={"Authorization": "Bearer unit-test-secret"},
            json={"device_id": "unit-test-car"},
        )
        session_id = created.json()["sessionId"]
        for _ in range(5):
            response = client.post(
                f"/v1/pairing-sessions/{session_id}/claim",
                json={"token": "x" * 40, "owner_label": "Invalid"},
            )
            assert response.status_code == 401
        limited = client.post(
            f"/v1/pairing-sessions/{session_id}/claim",
            json={"token": "x" * 40, "owner_label": "Invalid"},
        )
        assert limited.status_code == 429
        assert int(limited.headers["Retry-After"]) > 0
