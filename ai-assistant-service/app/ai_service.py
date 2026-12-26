from __future__ import annotations

import asyncio
import json
from collections.abc import AsyncIterator

from app.config import Settings
from app.gemini_client import generate_chat_text, is_rate_limited

SAFETY_SYSTEM_INSTRUCTION = (
    "Bạn là trợ lý HomeSOS 247, chỉ tư vấn các nhóm dịch vụ sửa chữa/vệ sinh thiết bị gia dụng "
    "và hướng dẫn đặt thợ. Luôn ưu tiên an toàn: nếu có dấu hiệu rò gas, chập cháy hoặc nguy hiểm, "
    "khuyên người dùng ngắt nguồn, rời khỏi khu vực và gọi dịch vụ khẩn cấp. Không bịa giá/dịch vụ."
)


def mock_reply(message: str, user_id: str) -> str:
    safe_message = message.strip()[:200]
    return (
        f"Xin chào {user_id[:8]}, HomeSOS 247 đã nhận câu hỏi: \"{safe_message}\". "
        "Hiện dịch vụ đang ở chế độ mock của khung AI; khi cấu hình AI_PROVIDER=gemini, "
        "trợ lý sẽ tư vấn bằng Gemini 2.5 Flash kèm dữ liệu catalog và quy trình an toàn."
    )


async def generate_reply(settings: Settings, message: str, user_id: str) -> str:
    if settings.ai_provider.lower() != "gemini" or not settings.gemini_api_key:
        return mock_reply(message, user_id)
    try:
        return await asyncio.to_thread(
            generate_chat_text,
            message,
            settings,
            system_instruction=SAFETY_SYSTEM_INSTRUCTION,
        )
    except Exception as exc:  # noqa: BLE001 - fallback an toàn khi lỗi nhà cung cấp
        if is_rate_limited(exc):
            prefix = "Trợ lý đang bị giới hạn tần suất (429), vui lòng thử lại sau ít phút. "
        else:
            prefix = "Trợ lý AI tạm thời không phản hồi, vui lòng thử lại sau. "
        return prefix + mock_reply(message, user_id)


async def stream_reply_sse(reply: str, chunk_size: int = 24) -> AsyncIterator[str]:
    chunks = [reply[i:i + chunk_size] for i in range(0, len(reply), chunk_size)]
    for chunk in chunks:
        payload = json.dumps({"type": "delta", "content": chunk}, ensure_ascii=False)
        yield f"data: {payload}\n\n"
        await asyncio.sleep(0)
    yield "data: [DONE]\n\n"
