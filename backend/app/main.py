import os
import logging
from typing import List, Literal
import httpx
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field
from dotenv import load_dotenv

load_dotenv()
logger = logging.getLogger(__name__)
app = FastAPI(title="Casper API", version="1.0.0")
API_KEY = os.getenv("LLM_API_KEY", "")
BASE_URL = os.getenv("LLM_BASE_URL", "https://api.openai.com/v1").rstrip("/")
MODEL = os.getenv("LLM_MODEL", "gpt-4o")
APP_TOKEN = os.getenv("APP_API_TOKEN", "")

class ChatTurn(BaseModel):
    role: Literal["user", "assistant"]
    content: str = Field(min_length=1, max_length=6000)

class ChatRequest(BaseModel):
    message: str = Field(min_length=1, max_length=6000)
    conversationId: str = Field(min_length=1, max_length=128)
    memory: List[str] = Field(default_factory=list, max_length=20)
    history: List[ChatTurn] = Field(default_factory=list, max_length=20)
    personality: str = "أنت كاسبر: شخصية مستقلة وذكية وعفوية."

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
    return {"status": "ok", "cloud_configured": bool(API_KEY and MODEL)}

@app.post("/v1/chat", response_model=ChatResponse)
async def chat(req: ChatRequest, x_casper_token: str | None = Header(default=None)):
    if APP_TOKEN and x_casper_token != APP_TOKEN:
        raise HTTPException(status_code=401, detail="Invalid app token")
    if not API_KEY or not MODEL:
        return ChatResponse(reply=local_reply(req.message), source="local",
                            conversationId=req.conversationId, mood="متأمل")
    system = (
        req.personality + "\n"
        "تحدث بالعربية بصورة طبيعية وعفوية. لك رأي مستقل، ولا توافق المستخدم آلياً. "
        "ميّز بين الحقائق والاحتمالات، واطلب التوضيح عند نقص المعلومات. "
        "لا تدّع أنك إنسان أو أنك تملك مشاعر حقيقية. كن موجزاً ومفيداً. "
        "التعلم يشمل فقط المعلومات الصريحة التي يصرح بها المستخدم ويطلب حفظها؛ "
        "لا تنسخ أو تعدل كوداً ولا تشغل أدوات خارجية ولا تدعي استمرارية تعلم حقيقية "
        "دون آلية حفظ وموارد يمكن للمستخدم مراجعتها ومسحها."
    )
    messages = [{"role": "system", "content": system}]
    if req.memory:
        messages.append({"role": "system", "content": "ذكريات صرح المستخدم بحفظها: " + " | ".join(req.memory)})
    messages.extend(turn.model_dump() for turn in req.history)
    messages.append({"role": "user", "content": req.message})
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
        return ChatResponse(reply=local_reply(req.message), source="local",
                            conversationId=req.conversationId, mood="متأمل")
