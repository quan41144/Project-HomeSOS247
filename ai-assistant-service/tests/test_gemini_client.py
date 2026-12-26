from __future__ import annotations

import math
from types import SimpleNamespace

import pytest

from app.config import Settings
from app.gemini_client import (
    EmbeddingResult,
    embed_text_with_retry,
    generate_chat_text,
    is_rate_limited,
    l2_normalize,
    mock_embedding,
    retry_after_hint,
    retry_delay,
)


class RateLimitError(Exception):
    def __init__(self, message: str = "429 RESOURCE_EXHAUSTED") -> None:
        super().__init__(message)
        self.code = 429


class FakeModels:
    def __init__(self, outcomes: list[object]) -> None:
        self.outcomes = iter(outcomes)
        self.calls = 0

    def embed_content(self, **_kwargs: object) -> SimpleNamespace:
        self.calls += 1
        outcome = next(self.outcomes)
        if isinstance(outcome, BaseException):
            raise outcome
        return SimpleNamespace(embeddings=[SimpleNamespace(values=outcome)])


class FakeClient:
    def __init__(self, outcomes: list[object]) -> None:
        self.models = FakeModels(outcomes)


def _settings(**overrides: object) -> Settings:
    defaults = dict(
        _env_file=None,
        ai_provider="gemini",
        gemini_api_key="dummy-key",
        gemini_embedding_dimensions=3,
        gemini_max_retries=4,
        gemini_retry_base_seconds=1.0,
    )
    defaults.update(overrides)
    return Settings(**defaults)


def test_l2_normalize_and_zero_vector() -> None:
    vector, norm = l2_normalize([3.0, 4.0])
    assert norm == 5.0
    assert math.isclose(vector[0], 0.6)
    assert math.isclose(vector[1], 0.8)
    assert math.isclose(math.sqrt(sum(v * v for v in vector)), 1.0)
    with pytest.raises(ValueError):
        l2_normalize([0.0, 0.0, 0.0])
    with pytest.raises(ValueError):
        l2_normalize([])


def test_mock_embedding_is_deterministic_768_and_normalized() -> None:
    vec = mock_embedding("điều hòa không mát", 768)
    assert len(vec) == 768
    assert math.isclose(math.sqrt(sum(v * v for v in vec)), 1.0, rel_tol=1e-9)
    assert vec == mock_embedding("điều hòa không mát", 768)
    assert vec != mock_embedding("tủ lạnh không lạnh", 768)


def test_is_rate_limited_detects_common_shapes() -> None:
    assert is_rate_limited(RateLimitError())
    assert is_rate_limited(RuntimeError("HTTP 429 Too Many Requests"))
    assert is_rate_limited(RuntimeError("RESOURCE_EXHAUSTED from Gemini"))
    status_error = RuntimeError("boom")
    status_error.status_code = 429  # type: ignore[attr-defined]
    assert is_rate_limited(status_error)
    assert not is_rate_limited(ValueError("invalid dimension"))


def test_retry_after_hint_and_backoff() -> None:
    response_exc = RuntimeError("429")
    response_exc.response = SimpleNamespace(headers={"Retry-After": "7"})  # type: ignore[attr-defined]
    assert retry_after_hint(response_exc) == 7.0
    assert retry_after_hint(RuntimeError("429")) is None
    assert retry_delay(response_exc, 0, 1.0, lambda: 0.5) == 7.0
    assert retry_delay(RuntimeError("reset"), 0, 1.0, lambda: 0.5) == 1.5
    assert retry_delay(RuntimeError("reset"), 2, 1.0, lambda: 0.0) == 4.0


def test_embed_retries_on_429_then_normalizes_success() -> None:
    client = FakeClient([RateLimitError(), RateLimitError(), [3.0, 4.0, 0.0]])
    sleeps: list[float] = []

    result = embed_text_with_retry(
        "máy giặt rung lắc",
        _settings(),
        client=client,
        sleep_fn=sleeps.append,
        random_fn=lambda: 0.0,
    )

    assert isinstance(result, EmbeddingResult)
    assert result.attempts == 3
    assert result.mock is False
    assert result.raw_norm == 5.0
    assert len(result.vector) == 3
    assert math.isclose(result.vector[0], 0.6)
    assert math.isclose(result.vector[1], 0.8)
    assert sleeps == [1.0, 2.0]
    assert client.models.calls == 3


def test_embed_exhausts_retries_and_raises() -> None:
    client = FakeClient([RateLimitError(), RateLimitError()])
    sleeps: list[float] = []

    with pytest.raises(RateLimitError):
        embed_text_with_retry(
            "text",
            _settings(gemini_max_retries=1),
            client=client,
            sleep_fn=sleeps.append,
            random_fn=lambda: 0.0,
        )
    assert sleeps == [1.0]
    assert client.models.calls == 2


def test_embed_non_retryable_error_aborts_and_wrong_dimensions_rejected() -> None:
    sleeps: list[float] = []
    with pytest.raises(ValueError):
        embed_text_with_retry(
            "text",
            _settings(),
            client=FakeClient([ValueError("invalid argument")]),
            sleep_fn=sleeps.append,
        )
    assert sleeps == []

    with pytest.raises(ValueError, match="3 chiều"):
        embed_text_with_retry(
            "text",
            _settings(),
            client=FakeClient([[1.0, 2.0]]),
            sleep_fn=sleeps.append,
        )


def test_embed_mock_provider_does_not_call_sdk() -> None:
    result = embed_text_with_retry(
        "text",
        _settings(ai_provider="mock"),
        sleep_fn=lambda _: (_ for _ in ()).throw(AssertionError("must not sleep")),
    )
    assert result.mock is True
    assert result.attempts == 1
    assert len(result.vector) == 3
    assert math.isclose(math.sqrt(sum(v * v for v in result.vector)), 1.0)


def test_generate_chat_text_uses_configured_model() -> None:
    captured: dict[str, object] = {}

    class FakeChatModels:
        def generate_content(self, **kwargs: object) -> SimpleNamespace:
            captured.update(kwargs)
            return SimpleNamespace(text="  Xin chào  ")

    client = SimpleNamespace(models=FakeChatModels())
    text = generate_chat_text("Bếp lỗi", _settings(gemini_model="gemini-2.5-flash"), client=client)

    assert text == "Xin chào"
    assert captured["model"] == "gemini-2.5-flash"
    assert captured["contents"] == "Bếp lỗi"
