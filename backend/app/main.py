import os
import base64
import io
import zipfile
import logging
import hmac
from typing import List, Literal
import httpx
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field
from dotenv import load_dotenv

load_dotenv()
logger = logging.getLogger(__name__)
app = FastAPI(title="Casper API", version="1.0.0")
class ImageGenerationRequest(BaseModel):
    prompt: str = Field(min_length=1, max_length=4000)

class ImageGenerationResponse(BaseModel):
    imageData: str

class TranslationRequest(BaseModel):
    text: str = Field(min_length=1, max_length=10000)

class TranslationResponse(BaseModel):
    text: str

API_KEY = os.getenv("LLM_API_KEY", "")
BASE_URL = os.getenv("LLM_BASE_URL", "https://api.openai.com/v1").rstrip("/")
MODEL = os.getenv("LLM_MODEL", "gpt-4o")
IMAGE_MODEL = os.getenv("IMAGE_MODEL", "gpt-image-1")
APP_TOKEN = os.getenv("APP_API_TOKEN", "")
APP_ALLOWED_DEVICE_ID = os.getenv("APP_ALLOWED_DEVICE_ID", "").strip()
OPENAI_API_KEY = os.getenv("OPENAI_API_KEY", "")
OPENAI_BASE_URL = os.getenv("OPENAI_BASE_URL", "https://api.openai.com/v1").rstrip("/")
OPENAI_MODEL = os.getenv("OPENAI_MODEL", "gpt-4o")
CLAUDE_API_KEY = os.getenv("CLAUDE_API_KEY", "")
ANTHROPIC_API_KEY = os.getenv("ANTHROPIC_API_KEY", "")
CLAUDE_MODEL = os.getenv("CLAUDE_MODEL", "claude-sonnet-5-6")
ANTHROPIC_BASE_URL = os.getenv("ANTHROPIC_BASE_URL", "https://api.anthropic.com").rstrip("/")
# Render supplies ANTHROPIC_IDENTITY_TOKEN_FILE automatically when federation is enabled.
CLAUDE_OIDC_CONFIGURED = all(os.getenv(name, "").strip() for name in (
    "ANTHROPIC_FEDERATION_RULE_ID",
    "ANTHROPIC_ORGANIZATION_ID",
    "ANTHROPIC_SERVICE_ACCOUNT_ID",
    "ANTHROPIC_WORKSPACE_ID",
    "ANTHROPIC_IDENTITY_TOKEN_FILE",
))
ANTHROPIC_STATIC_KEY_PRESENT = bool(ANTHROPIC_API_KEY.strip())
CLAUDE_OIDC_ACTIVE = bool(CLAUDE_OIDC_CONFIGURED and not CLAUDE_API_KEY and not ANTHROPIC_STATIC_KEY_PRESENT)
CLAUDE_AUTH_AVAILABLE = bool(CLAUDE_API_KEY or ANTHROPIC_STATIC_KEY_PRESENT or CLAUDE_OIDC_ACTIVE)
CLAUDE_CONFIGURED = bool(CLAUDE_AUTH_AVAILABLE and CLAUDE_MODEL)

def verify_device_id(device_id: str | None) -> None:
    if not APP_ALLOWED_DEVICE_ID:
        raise HTTPException(status_code=503, detail="Device binding is not configured")
    if not device_id or not hmac.compare_digest(device_id, APP_ALLOWED_DEVICE_ID):
        raise HTTPException(status_code=403, detail="This device is not authorized")

class ChatTurn(BaseModel):
    role: Literal["user", "assistant"]
    content: str = Field(min_length=1, max_length=6000)

class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=6000)
    conversationId: str = Field(min_length=1, max_length=128)
    memory: List[str] = Field(default_factory=list, max_length=20)
    history: List[ChatTurn] = Field(default_factory=list, max_length=20)
    imageData: str | None = Field(default=None, max_length=5_000_000)
    attachmentData: str | None = Field(default=None, max_length=17_000_000)
    attachmentName: str | None = Field(default=None, max_length=255)
    attachmentMimeType: str | None = Field(default=None, max_length=160)
    personality: str = "أنت كاسبر: شخصية مستقلة وذكية وعفوية."
    taskMode: Literal["chat", "analyze", "fix", "deep_search"] = "chat"
    provider: Literal["casper", "chatgpt", "openai", "claude"] = "casper"

class ChatResponse(BaseModel):
    reply: str
    source: str
    conversationId: str
    mood: str = "فضولي"

def local_reply(message: str) -> str:
    return ("أنا كاسبر. الاتصال الذكي غير مضبوط بعد، لكن يمكننا مواصلة الحديث محلياً. "
            "أخبرني بمزيد من التفاصيل كي أساعدك على التفكير في الموضوع.")

@app.get("/health")
async def health():
    return {
        "status": "ok",
        "cloud_configured": bool(API_KEY and MODEL),
        "chatgpt_configured": bool(OPENAI_API_KEY and OPENAI_MODEL),
        "openai_configured": bool(OPENAI_API_KEY and OPENAI_MODEL),
        "claude_configured": CLAUDE_CONFIGURED,
        "claude_oidc_configured": CLAUDE_OIDC_CONFIGURED,
        "claude_oidc_active": CLAUDE_OIDC_ACTIVE,
        "device_bound": bool(APP_ALLOWED_DEVICE_ID)
    }

@app.post("/v1/chat", response_model=ChatResponse)
async def chat(
    req: ChatRequest,
    x_casper_token: str | None = Header(default=None),
    x_casper_device_id: str | None = Header(default=None)
):
    verify_device_id(x_casper_device_id)
    if APP_TOKEN and x_casper_token != APP_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid app token")
    provider = "openai" if req.provider == "chatgpt" else req.provider
    provider_label = "ChatGPT" if req.provider == "chatgpt" else provider
    if provider == "claude":
        provider_key, provider_base_url, provider_model = CLAUDE_API_KEY, ANTHROPIC_BASE_URL, CLAUDE_MODEL
    elif provider == "openai":
        provider_key, provider_base_url, provider_model = OPENAI_API_KEY, OPENAI_BASE_URL, OPENAI_MODEL
    else:
        provider_key, provider_base_url, provider_model = API_KEY, BASE_URL, MODEL
    if (req.imageData or req.attachmentData) and (not (provider_key or (provider == "claude" and CLAUDE_AUTH_AVAILABLE)) or not provider_model):
        raise HTTPException(status_code=503, detail=f"{provider} image analysis is not configured")
    if not (provider_key or (provider == "claude" and CLAUDE_OIDC_CONFIGURED)) or not provider_model:
        if provider != "casper":
            raise HTTPException(status_code=503, detail=f"{provider} provider is not configured on the server")
        return ChatResponse(reply=local_reply(req.message), source="local",
                            conversationId=req.conversationId, mood="متأمل")

    system = (
        req.personality + "\n"
        "تحدث بالعربية بصورة طبيعية وعفوية. لك رأي مستقل، ولا توافق المستخدم آلياً. "
        "ميّز بين الحقائق والاحتمالات، واطلب التوضيح عند نقص المعلومات. "
        "لا تدّع أنك إنسان أو أنك تملك مشاعر حقيقية. كن موجزاً ومفيداً، واكتب شيفرة أصلية عند الطلب. "
        "التعلم يشمل فقط المعلومات الصريحة التي يصرح بها المستخدم ويطلب حفظها؛ "
        "لا تعدل ملفات الجهاز ولا تشغل أدوات خارجية ولا تدعي استمرارية تعلم حقيقية "
        "دون آلية حفظ وموارد يمكن للمستخدم مراجعتها ومسحها."
    )
    task_instructions = {
        "analyze": "وضع التحليل: حلّل المستند أو المشكلة بدقة، وافصل الحقائق والافتراضات، ثم قدم خلاصة ونقاطاً قابلة للفحص.",
        "fix": "وضع تصحيح الأخطاء: افحص السجلات أو الشيفرة المقدمة، وحدد السبب الجذري، واقترح إصلاحاً واحداً آمناً مرتّباً بخطوات تحقق.",
        "deep_search": "وضع البحث المعمق: قارن الأدلة والسيناريوهات، واشرح مصادر عدم اليقين، ولا تدّع وصولاً إلى الويب إذا لم يُرفق دليل.",
    }
    system += "\n" + task_instructions.get(req.taskMode, "وضع المحادثة: اجعل الرد موجزاً ومفيداً.")
    if req.memory:
        system += "\\nذكريات صرح المستخدم بحفظها: " + " | ".join(req.memory)

    user_content = req.message
    if req.attachmentData:
        try:
            raw_attachment = base64.b64decode(req.attachmentData, validate=True)
            mime = (req.attachmentMimeType or "").lower()
            filename = req.attachmentName or "attachment"
            if mime.startswith("video/"):
                raise HTTPException(status_code=415, detail="Video upload is not yet supported for AI analysis")
            if mime == "application/pdf":
                from pypdf import PdfReader
                reader = PdfReader(io.BytesIO(raw_attachment))
                extracted = "\\n".join(page.extract_text() or "" for page in reader.pages[:40])
            elif mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document":
                from docx import Document
                document = Document(io.BytesIO(raw_attachment))
                extracted = "\\n".join(paragraph.text for paragraph in document.paragraphs)
            elif mime.startswith("text/") or mime in {"application/json", "application/xml"}:
                extracted = raw_attachment.decode("utf-8", errors="replace")
            else:
                raise HTTPException(status_code=415, detail=f"Unsupported attachment type: {mime or 'unknown'}")
            if not extracted.strip():
                raise HTTPException(status_code=422, detail="No readable text was found in the attachment")
            user_content += f"\\n\\nمحتوى الملف المرفق ({filename}):\\n" + extracted[:30000]
        except HTTPException:
            raise
        except Exception as exc:
            logger.warning("Attachment extraction failed: %s", exc)
            raise HTTPException(status_code=422, detail="Could not read the attached document") from exc

    if req.imageData and not req.imageData.startswith(("data:image/jpeg;base64,", "data:image/png;base64,", "data:image/webp;base64,")):
        raise HTTPException(status_code=422, detail="Unsupported image data")

    try:
        async with httpx.AsyncClient(timeout=httpx.Timeout(120.0, connect=15.0)) as client:
            if provider == "claude":
                claude_messages = [turn.model_dump() for turn in req.history]
                content = [{"type": "text", "text": user_content}]
                if req.imageData:
                    header, encoded = req.imageData.split(",", 1)
                    media_type = header.removeprefix("data:").split(";", 1)[0]
                    content.append({
                        "type": "image",
                        "source": {"type": "base64", "media_type": media_type, "data": encoded}
                    })
                claude_messages.append({"role": "user", "content": content})
                if CLAUDE_API_KEY and not CLAUDE_OIDC_ACTIVE:
                    # Backward-compatible static-key path; configured OIDC takes priority.
                    response = await client.post(
                        provider_base_url + "/v1/messages",
                        headers={
                            "x-api-key": provider_key,
                            "anthropic-version": "2023-06-01",
                            "content-type": "application/json"
                        },
                        json={
                            "model": provider_model,
                            "max_tokens": 4096,
                            "system": system,
                            "messages": claude_messages,
                            "temperature": 0.85
                        }
                    )
                    response.raise_for_status()
                    data = response.json()
                    answer = "\\n".join(
                        block.get("text", "") for block in data.get("content", [])
                        if block.get("type") == "text"
                    ).strip()
                else:
                    # Render OIDC: SDK exchanges and refreshes short-lived credentials.
                    from anthropic import AsyncAnthropic
                    async with AsyncAnthropic(base_url=provider_base_url) as claude_client:
                        message = await claude_client.messages.create(
                            model=provider_model,
                            max_tokens=4096,
                            system=system,
                            messages=claude_messages,
                            temperature=0.85,
                        )
                    answer = "\\n".join(
                        block.text for block in message.content
                        if getattr(block, "type", None) == "text"
                    ).strip()
                if not answer:
                    raise ValueError("Claude returned an empty response")
            else:
                messages = [{"role": "system", "content": system}]
                messages.extend(turn.model_dump() for turn in req.history)
                if req.imageData:
                    user_content = [
                        {"type": "text", "text": user_content},
                        {"type": "image_url", "image_url": {"url": req.imageData}}
                    ]
                messages.append({"role": "user", "content": user_content})
                response = await client.post(
                    provider_base_url + "/chat/completions",
                    headers={"Authorization": f"Bearer {provider_key}", "Content-Type": "application/json"},
                    json={"model": provider_model, "messages": messages, "temperature": 0.85}
                )
                response.raise_for_status()
                data = response.json()
                answer = data["choices"][0]["message"]["content"]
        return ChatResponse(reply=answer, source="cloud", conversationId=req.conversationId, mood="متفاعل")
    except Exception as exc:
        logger.warning("%s model request failed: %s", provider, exc)
        if provider in {"chatgpt", "openai", "claude"}:
            raise HTTPException(status_code=502, detail=f"{provider_label} provider request failed") from exc
        if req.imageData:
            raise HTTPException(status_code=502, detail="Image analysis provider failed") from exc
        return ChatResponse(reply=local_reply(req.message), source="local",
                            conversationId=req.conversationId, mood="متأمل")

@app.post("/v1/images/generate", response_model=ImageGenerationResponse)
async def generate_image(
    req: ImageGenerationRequest,
    x_casper_token: str | None = Header(default=None),
    x_casper_device_id: str | None = Header(default=None)
):
    verify_device_id(x_casper_device_id)
    if APP_TOKEN and x_casper_token != APP_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid app token")
    if not API_KEY or not IMAGE_MODEL:
        raise HTTPException(status_code=503, detail="Image generation is not configured")
    try:
        async with httpx.AsyncClient(timeout=120) as client:
            response = await client.post(
                BASE_URL + "/images/generations",
                headers={"Authorization": f"Bearer {API_KEY}", "Content-Type": "application/json"},
                json={"model": IMAGE_MODEL, "prompt": req.prompt, "size": "1024x1024"}
            )
            response.raise_for_status()
            image_data = response.json()["data"][0]["b64_json"]
        return ImageGenerationResponse(imageData=image_data)
    except (httpx.HTTPError, KeyError, IndexError, TypeError, ValueError) as exc:
        logger.warning("Image generation request failed: %s", exc)
        raise HTTPException(status_code=502, detail="Image generation provider failed") from exc

@app.post("/v1/translate", response_model=TranslationResponse)
async def translate_text(
    req: TranslationRequest,
    x_casper_token: str | None = Header(default=None),
    x_casper_device_id: str | None = Header(default=None)
):
    verify_device_id(x_casper_device_id)
    if APP_TOKEN and x_casper_token != APP_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid app token")
    if not API_KEY or not MODEL:
        raise HTTPException(status_code=503, detail="Translation is not configured")
    try:
        async with httpx.AsyncClient(timeout=40) as client:
            response = await client.post(
                BASE_URL + "/chat/completions",
                headers={"Authorization": f"Bearer {API_KEY}", "Content-Type": "application/json"},
                json={
                    "model": MODEL,
                    "messages": [
                        {
                            "role": "system",
                            "content": (
                                "ترجم النص التالي إلى العربية الفصحى الواضحة. "
                                "احفظ الأسماء والأرقام والروابط والأكواد قدر الإمكان، "
                                "ولا تضف تفسيراً ولا تعليقاً خارج الترجمة."
                            )
                        },
                        {"role": "user", "content": req.text}
                    ],
                    "temperature": 0.2
                }
            )
            response.raise_for_status()
            translated = response.json()["choices"][0]["message"]["content"].strip()
            if not translated:
                raise ValueError("Empty translation response")
        return TranslationResponse(text=translated)
    except (httpx.HTTPError, KeyError, ValueError) as exc:
        logger.warning("Translation request failed: %s", exc)
        raise HTTPException(status_code=502, detail="Translation provider failed") from exc
