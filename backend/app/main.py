import os
import logging
import hmac
import re
from html import unescape
from urllib.parse import quote_plus, urlparse, parse_qs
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
    personality: str = "أنت كاسبر: شخصية مستقلة وذكية وعفوية."
    taskMode: Literal["chat", "analyze", "fix", "deep_search"] = "chat"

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
        "device_bound": bool(APP_ALLOWED_DEVICE_ID)
    }

async def search_web(query: str) -> list[dict[str, str]]:
    """Fetch real public web results from DuckDuckGo HTML; never fabricate results."""
    try:
        async with httpx.AsyncClient(
            timeout=18,
            follow_redirects=True,
            headers={"User-Agent": "Mozilla/5.0 (compatible; CasperSearch/1.0)"}
        ) as client:
            response = await client.get(
                "https://html.duckduckgo.com/html/?q=" + quote_plus(query)
            )
            response.raise_for_status()
            html = response.text
        anchors = re.findall(
            r'<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>',
            html, flags=re.I | re.S
        )
        snippets = re.findall(
            r'<(?:a|div)[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</(?:a|div)>',
            html, flags=re.I | re.S
        )
        results: list[dict[str, str]] = []
        for index, (href, title_html) in enumerate(anchors[:6]):
            url = unescape(href)
            if "uddg=" in url:
                url = parse_qs(urlparse(url).query).get("uddg", [url])[0]
            if not url.startswith(("https://", "http://")):
                continue
            title = re.sub(r"<[^>]+>", "", unescape(title_html)).strip()
            snippet_html = snippets[index] if index < len(snippets) else ""
            snippet = re.sub(r"<[^>]+>", " ", unescape(snippet_html))
            snippet = re.sub(r"\s+", " ", snippet).strip()
            if title:
                results.append({"title": title[:300], "url": url, "snippet": snippet[:800]})
        return results
    except (httpx.HTTPError, ValueError) as exc:
        logger.warning("Internet search failed: %s", exc)
        raise HTTPException(status_code=502, detail="Internet search service is unavailable") from exc


@app.post("/v1/chat", response_model=ChatResponse)
async def chat(
    req: ChatRequest,
    x_casper_token: str | None = Header(default=None),
    x_casper_device_id: str | None = Header(default=None)
):
    verify_device_id(x_casper_device_id)
    if APP_TOKEN and x_casper_token != APP_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid app token")
    if req.imageData and (not API_KEY or not MODEL):
        raise HTTPException(status_code=503, detail="Image analysis is not configured")
    if not API_KEY or not MODEL:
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
    if req.taskMode == "deep_search":
        search_results = await search_web(req.message)
        if not search_results:
            raise HTTPException(status_code=502, detail="Internet search returned no usable results")
        evidence = "\n".join(
            f"[{i}] {item['title']}\nURL: {item['url']}\nSnippet: {item['snippet']}"
            for i, item in enumerate(search_results, 1)
        )
        system += (
            "\nأنت تحلل نتائج بحث ويب حقيقية مرفقة أدناه. استند إليها فقط في الادعاءات الحديثة، "
            "ميّز بين ما تؤكده النتائج وما لا تؤكده، وأدرج روابط المصادر ذات الصلة كاملة في نهاية الرد. "
            "لا تختلق مصادر أو روابط.\nنتائج البحث:\n" + evidence
        )
    messages = [{"role": "system", "content": system}]
    if req.memory:
        messages.append({"role": "system", "content": "ذكريات صرح المستخدم بحفظها: " + " | ".join(req.memory)})
    messages.extend(turn.model_dump() for turn in req.history)
    user_content = req.message
    if req.imageData:
        if not req.imageData.startswith(("data:image/jpeg;base64,", "data:image/png;base64,", "data:image/webp;base64,")):
            raise HTTPException(status_code=422, detail="Unsupported image data")
        user_content = [
            {"type": "text", "text": req.message},
            {"type": "image_url", "image_url": {"url": req.imageData}}
        ]
    messages.append({"role": "user", "content": user_content})
    try:
        async with httpx.AsyncClient(timeout=40) as client:
            response = await client.post(
                BASE_URL + "/chat/completions",
                headers={"Authorization": f"Bearer {API_KEY}", "Content-Type": "application/json"},
                json={"model": MODEL, "messages": messages, "temperature": 0.85}
            )
            response.raise_for_status()
            data = response.json()
            answer = data["choices"][0]["message"]["content"]
        return ChatResponse(reply=answer, source="cloud", conversationId=req.conversationId, mood="متفاعل")
    except (httpx.HTTPError, KeyError, ValueError) as exc:
        logger.warning("Cloud model request failed: %s", exc)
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
