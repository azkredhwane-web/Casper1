import pytest
from fastapi.testclient import TestClient
from backend.app.main import app

DEVICE_HEADERS = {"X-Casper-Device-ID": "test-device"}

@pytest.fixture(autouse=True)
def configured_device(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "APP_ALLOWED_DEVICE_ID", "test-device")

def test_health():
    client = TestClient(app)
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"
    assert response.json()["device_bound"] is True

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
    }, headers=DEVICE_HEADERS)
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
    }, headers=DEVICE_HEADERS)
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
        ],
        "imageData": "data:image/jpeg;base64,aGVsbG8="
    }, headers=DEVICE_HEADERS)

    assert response.status_code == 200
    assert response.json()["reply"] == "رد مستقل"
    assert sent["messages"][-3:] == [
        {"role": "user", "content": "أنا أحب الفلك."},
        {"role": "assistant", "content": "ما أكثر ما يثير فضولك؟"},
        {"role": "user", "content": [
            {"type": "text", "text": "ما رأيك؟"},
            {"type": "image_url", "image_url": {"url": "data:image/jpeg;base64,aGVsbG8="}}
        ]}
    ]

def test_chatgpt_provider_uses_separate_server_credentials(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "OPENAI_API_KEY", "openai-test-key")
    monkeypatch.setattr(main, "OPENAI_MODEL", "gpt-test-model")
    monkeypatch.setattr(main, "OPENAI_BASE_URL", "https://api.openai.com/v1")
    sent = {}

    class FakeResponse:
        def raise_for_status(self):
            pass

        def json(self):
            return {"choices": [{"message": {"content": "رد ChatGPT"}}]}

    class FakeClient:
        def __init__(self, timeout):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, exc_type, exc, traceback):
            pass

        async def post(self, url, headers, json):
            sent["url"] = url
            sent["authorization"] = headers["Authorization"]
            sent["model"] = json["model"]
            return FakeResponse()

    monkeypatch.setattr(main.httpx, "AsyncClient", FakeClient)
    response = TestClient(app).post("/v1/chat", json={
        "message": "اختبر اتصال ChatGPT",
        "conversationId": "chatgpt-session",
        "provider": "chatgpt"
    }, headers=DEVICE_HEADERS)

    assert response.status_code == 200
    assert response.json()["reply"] == "رد ChatGPT"
    assert sent["url"] == "https://api.openai.com/v1/chat/completions"
    assert sent["authorization"] == "Bearer openai-test-key"
    assert sent["model"] == "gpt-test-model"


def test_chatgpt_provider_fails_clearly_when_not_configured(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "OPENAI_API_KEY", "")
    monkeypatch.setattr(main, "OPENAI_MODEL", "gpt-test-model")
    response = TestClient(app).post("/v1/chat", json={
        "message": "اختبر اتصال ChatGPT",
        "conversationId": "chatgpt-session",
        "provider": "chatgpt"
    }, headers=DEVICE_HEADERS)

    assert response.status_code == 503


def test_image_generation_uses_configured_openai_model(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "API_KEY", "test-key")
    monkeypatch.setattr(main, "IMAGE_MODEL", "test-image-model")
    sent = {}

    class FakeResponse:
        def raise_for_status(self):
            pass

        def json(self):
            return {"data": [{"b64_json": "aGVsbG8="}]}

    class FakeClient:
        def __init__(self, timeout):
            assert timeout == 120

        async def __aenter__(self):
            return self

        async def __aexit__(self, exc_type, exc, traceback):
            pass

        async def post(self, url, headers, json):
            sent["url"] = url
            sent["payload"] = json
            return FakeResponse()

    monkeypatch.setattr(main.httpx, "AsyncClient", FakeClient)
    response = TestClient(app).post(
        "/v1/images/generate",
        json={"prompt": "سماء مرصعة بالنجوم"},
        headers=DEVICE_HEADERS
    )

    assert response.status_code == 200
    assert response.json() == {"imageData": "aGVsbG8="}
    assert sent["url"].endswith("/images/generations")
    assert sent["payload"]["model"] == "test-image-model"

def test_image_generation_requires_app_token_when_configured(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "APP_TOKEN", "test-secret")
    response = TestClient(app).post(
        "/v1/images/generate",
        json={"prompt": "رسم نجوم"},
        headers=DEVICE_HEADERS
    )
    assert response.status_code == 401

def test_image_analysis_requires_configured_model(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "API_KEY", "")
    response = TestClient(app).post("/v1/chat", json={
        "message": "صف الصورة",
        "conversationId": "test-session",
        "imageData": "data:image/jpeg;base64,aGVsbG8="
    }, headers=DEVICE_HEADERS)
    assert response.status_code == 503

def test_chat_rejects_a_different_device(monkeypatch):
    response = TestClient(app).post(
        "/v1/chat",
        json={"message": "مرحبا", "conversationId": "test-session"},
        headers={"X-Casper-Device-ID": "other-device"}
    )
    assert response.status_code == 403

def test_chat_fails_closed_when_device_is_not_bound(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "APP_ALLOWED_DEVICE_ID", "")
    response = TestClient(app).post(
        "/v1/chat",
        json={"message": "مرحبا", "conversationId": "test-session"},
        headers=DEVICE_HEADERS
    )
    assert response.status_code == 503

def test_translation_endpoint(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "API_KEY", "test-key")
    monkeypatch.setattr(main, "MODEL", "test-model")

    class FakeResponse:
        def raise_for_status(self):
            pass

        def json(self):
            return {"choices": [{"message": {"content": "مرحبا بك"}}]}

    class FakeClient:
        def __init__(self, timeout):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, exc_type, exc, traceback):
            pass

        async def post(self, url, headers, json):
            return FakeResponse()

    monkeypatch.setattr(main.httpx, "AsyncClient", FakeClient)
    response = TestClient(app).post(
        "/v1/translate",
        json={"text": "Hello"},
        headers=DEVICE_HEADERS
    )
    assert response.status_code == 200
    assert response.json() == {"text": "مرحبا بك"}

def test_task_mode_is_validated(monkeypatch):
    response = TestClient(app).post(
        "/v1/chat",
        json={
            "message": "حلل هذه المشكلة",
            "conversationId": "test-session",
            "taskMode": "analyze"
        },
        headers=DEVICE_HEADERS
    )
    assert response.status_code in (200, 503)

def test_chatgpt_provider_does_not_fallback_when_upstream_fails(monkeypatch):
    import backend.app.main as main
    monkeypatch.setattr(main, "OPENAI_API_KEY", "openai-test-key")
    monkeypatch.setattr(main, "OPENAI_MODEL", "gpt-test-model")

    class FakeResponse:
        def raise_for_status(self):
            raise main.httpx.ConnectError("provider unavailable")

    class FakeClient:
        def __init__(self, timeout):
            pass

        async def __aenter__(self):
            return self

        async def __aexit__(self, exc_type, exc, traceback):
            pass

        async def post(self, url, headers, json):
            return FakeResponse()

    monkeypatch.setattr(main.httpx, "AsyncClient", FakeClient)
    response = TestClient(app).post("/v1/chat", json={
        "message": "اختبر اتصال ChatGPT",
        "conversationId": "chatgpt-failure-session",
        "provider": "chatgpt"
    }, headers=DEVICE_HEADERS)

    assert response.status_code == 502
    assert "ChatGPT provider request failed" in response.json()["detail"]

def test_claude_oidc_provider_uses_anthropic_sdk_without_static_key(monkeypatch):
    import sys
    import types
    from types import SimpleNamespace
    import backend.app.main as main

    monkeypatch.setattr(main, "CLAUDE_API_KEY", "")
    monkeypatch.setattr(main, "CLAUDE_OIDC_ACTIVE", True)
    monkeypatch.setattr(main, "CLAUDE_OIDC_CONFIGURED", True)
    monkeypatch.setattr(main, "CLAUDE_CONFIGURED", True)
    monkeypatch.setattr(main, "CLAUDE_MODEL", "claude-sonnet-5-6")

    class FakeHTTPClient:
        def __init__(self, timeout):
            pass
        async def __aenter__(self):
            return self
        async def __aexit__(self, exc_type, exc, traceback):
            pass

    class FakeMessages:
        async def create(self, **kwargs):
            assert kwargs["model"] == "claude-sonnet-5-6"
            assert kwargs["messages"][-1]["role"] == "user"
            return SimpleNamespace(content=[SimpleNamespace(type="text", text="رد Claude عبر OIDC")])

    class FakeAnthropicClient:
        def __init__(self, **kwargs):
            self.messages = FakeMessages()
        async def __aenter__(self):
            return self
        async def __aexit__(self, exc_type, exc, traceback):
            pass

    fake_sdk = types.ModuleType("anthropic")
    fake_sdk.AsyncAnthropic = FakeAnthropicClient
    monkeypatch.setitem(sys.modules, "anthropic", fake_sdk)
    monkeypatch.setattr(main.httpx, "AsyncClient", FakeHTTPClient)

    response = TestClient(app).post("/v1/chat", json={
        "message": "اختبر Claude",
        "conversationId": "claude-oidc-session",
        "provider": "claude"
    }, headers=DEVICE_HEADERS)

    assert response.status_code == 200
    assert response.json()["reply"] == "رد Claude عبر OIDC"
