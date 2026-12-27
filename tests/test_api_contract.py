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

def test_cloud_chat_forwards_local_conversation_history(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "API_KEY", "test-key")
    monkeypatch.setattr(main, "MODEL", "test-model")
    sent = {}

    class FakeResponse:
        def raise_for_status(self):
            pass

        def json(self):
            return {"choices": [{"message": {"content": "رد مستقل"}}]}

    class FakeClient:
        def __init__(self, timeout):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, exc_type, exc, traceback):
            pass

        async def post(self, url, headers, json):
            sent["messages"] = json["messages"]
            return FakeResponse()

    monkeypatch.setattr(main.httpx, "AsyncClient", FakeClient)
    response = TestClient(app).post("/v1/chat", json={
        "message": "ما رأيك؟",
        "conversationId": "test-session",
        "history": [
            {"role": "user", "content": "أنا أحب الفلك."},
            {"role": "assistant", "content": "ما أكثر ما يثير فضولك؟"}
        ]
    })

    assert response.status_code == 200
    assert response.json()["reply"] == "رد مستقل"
    assert sent["messages"][-3:] == [
        {"role": "user", "content": "أنا أحب الفلك."},
        {"role": "assistant", "content": "ما أكثر ما يثير فضولك؟"},
        {"role": "user", "content": "ما رأيك؟"}
    ]
