from __future__ import annotations

import hashlib
import math
import random
import time
from collections.abc import Callable, Sequence
from dataclasses import dataclass
from typing import Any

from app.config import Settings

_RATE_LIMIT_MARKERS = ("429", "resource_exhausted", "rate limit", "quota exceeded", "too many requests")


@dataclass(frozen=True)
class EmbeddingResult:
    vector: list[float]
    model: str
    requested_dimensions: int
    attempts: int
    raw_norm: float
    mock: bool = False


def is_rate_limited(exc: BaseException) -> bool:
    """Nhận diện lỗi 429/RESOURCE_EXHAUSTED từ google-genai hoặc HTTP client bất kỳ."""
    seen: set[int] = set()
    current: BaseException | None = exc
    depth = 0
    while current is not None and depth < 5 and id(current) not in seen:
        seen.add(id(current))
        code = getattr(current, "code", None)
        status = getattr(current, "status_code", None)
        if code == 429 or status == 429:
            return True
        if isinstance(code, str) and code.upper() in {"429", "RESOURCE_EXHAUSTED"}:
            return True
        message = str(current).lower()
        if any(marker in message for marker in _RATE_LIMIT_MARKERS):
            return True
        current = current.__cause__ or current.__context__
        depth += 1
    return False


def retry_after_hint(exc: BaseException) -> float | None:
    """Đọc header Retry-After nếu SDK/response cung cấp."""
    response = getattr(exc, "response", None)
    headers = getattr(response, "headers", None)
    if headers is None:
        return None
    try:
        raw = headers.get("retry-after") or headers.get("Retry-After")
        if raw is None:
            return None
        value = float(raw)
        return value if value >= 0 else None
    except (TypeError, ValueError, AttributeError):
        return None


def backoff_seconds(attempt: int, base: float, cap: float = 30.0) -> float:
    """Exponential backoff (attempt bắt đầu từ 0), có trần để không treo lâu."""
    return min(cap, base * (2 ** attempt))


def retry_delay(
    exc: BaseException,
    attempt: int,
    base: float,
    random_fn: Callable[[], float] = random.random,
) -> float:
    hint = retry_after_hint(exc)
    if hint is not None:
        return min(hint, 60.0)
    delay = backoff_seconds(attempt, base)
    return delay + random_fn() * min(base, 1.0)


def l2_normalize(values: Sequence[float]) -> tuple[list[float], float]:
    """Chuẩn hóa vector về norm = 1 bằng toán học thuần (không cần numpy)."""
    if not values:
        raise ValueError("Embedding rỗng")
    squared = math.fsum(float(v) * float(v) for v in values)
    norm = math.sqrt(squared)
    if norm == 0.0 or not math.isfinite(norm):
        raise ValueError("Embedding có norm bằng 0 hoặc không hữu hạn")
    return [float(v) / norm for v in values], norm


def mock_embedding(text: str, dimensions: int) -> list[float]:
    """Vector giả lập xác định cho unit test/offline mode, đã L2-normalize."""
    if dimensions <= 0:
        raise ValueError("dimensions phải dương")
    raw: list[float] = []
    counter = 0
    while len(raw) < dimensions:
        digest = hashlib.sha256(f"{text}|{counter}".encode("utf-8")).digest()
        for index in range(0, len(digest), 2):
            value = int.from_bytes(digest[index:index + 2], "big")
            raw.append((value / 32767.5) - 1.0)
            if len(raw) == dimensions:
                break
        counter += 1
    normalized, _ = l2_normalize(raw)
    return normalized


def _create_client(settings: Settings) -> Any:
    if not settings.gemini_api_key:
        raise ValueError("GEMINI_API_KEY is required when AI_PROVIDER=gemini")
    from google import genai

    return genai.Client(api_key=settings.gemini_api_key)


def _embed_once(client: Any, settings: Settings, text: str) -> Sequence[float]:
    from google.genai import types

    response = client.models.embed_content(
        model=settings.gemini_embedding_model,
        contents=text,
        config=types.EmbedContentConfig(output_dimensionality=settings.gemini_embedding_dimensions),
    )
    embeddings = getattr(response, "embeddings", None)
    if not embeddings:
        raise ValueError("Gemini không trả về embedding")
    values = getattr(embeddings[0], "values", None)
    if values is None:
        raise ValueError("Embedding thiếu trường values")
    return list(values)


def embed_text_with_retry(
    text: str,
    settings: Settings,
    *,
    client: Any | None = None,
    sleep_fn: Callable[[float], None] = time.sleep,
    random_fn: Callable[[], float] = random.random,
    mock: bool | None = None,
) -> EmbeddingResult:
    dimensions = settings.gemini_embedding_dimensions
    use_mock = (settings.ai_provider.lower() == "mock") if mock is None else mock
    if use_mock:
        vector = mock_embedding(text, dimensions)
        normalized, raw_norm = l2_normalize(vector)
        return EmbeddingResult(
            vector=normalized,
            model=settings.gemini_embedding_model,
            requested_dimensions=dimensions,
            attempts=1,
            raw_norm=raw_norm,
            mock=True,
        )

    sdk_client = client if client is not None else _create_client(settings)
    max_retries = max(0, settings.gemini_max_retries)
    for attempt in range(max_retries + 1):
        try:
            raw = list(_embed_once(sdk_client, settings, text))
            if len(raw) != dimensions:
                raise ValueError(
                    f"Gemini trả về {len(raw)} chiều, yêu cầu {dimensions} chiều"
                )
            normalized, raw_norm = l2_normalize(raw)
            if not all(math.isfinite(v) for v in normalized):
                raise ValueError("Embedding chứa giá trị không hữu hạn")
            return EmbeddingResult(
                vector=normalized,
                model=settings.gemini_embedding_model,
                requested_dimensions=dimensions,
                attempts=attempt + 1,
                raw_norm=raw_norm,
                mock=False,
            )
        except Exception as exc:  # noqa: BLE001 - map SDK errors to retry/abort
            if not is_rate_limited(exc) or attempt >= max_retries:
                raise
            delay = retry_delay(exc, attempt, settings.gemini_retry_base_seconds, random_fn)
            sleep_fn(delay)
    raise RuntimeError("Unreachable retry loop")


def generate_chat_text(
    prompt: str,
    settings: Settings,
    *,
    system_instruction: str = "",
    client: Any | None = None,
) -> str:
    """Gọi Gemini 2.5 Flash (non-streaming); tầng gọi chịu trách nhiệm fallback khi lỗi/429."""
    sdk_client = client if client is not None else _create_client(settings)
    from google.genai import types

    config = types.GenerateContentConfig(
        system_instruction=system_instruction or None,
        temperature=0.3,
        max_output_tokens=512,
    )
    response = sdk_client.models.generate_content(
        model=settings.gemini_model,
        contents=prompt,
        config=config,
    )
    text = getattr(response, "text", None)
    if not text or not str(text).strip():
        raise ValueError("Gemini không trả về nội dung")
    return str(text).strip()
