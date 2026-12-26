from fastapi.testclient import TestClient
from backend.app.main import app

def test_health():
    client = TestClient(app)
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"

def test_local_fallback_contract(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "API_KEY", "")
    monkeypatch.setattr(main, "MODEL", "")
    client = TestClient(app)
    response = client.post("/v1/chat", json={
        "message": "مرحبا",
        "conversationId": "test-session",
        "memory": [],
        "personality": "كاسبر"
    })
    assert response.status_code == 200
    body = response.json()
    assert body["source"] == "local"
    assert body["conversationId"] == "test-session"

def test_app_token_is_required_when_configured(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "APP_TOKEN", "test-secret")
    client = TestClient(app)
    response = client.post("/v1/chat", json={
        "message": "مرحبا",
        "conversationId": "test-session"
    })
    assert response.status_code == 401
