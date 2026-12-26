from __future__ import annotations

import argparse
import json
import math
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from app.config import Settings  # noqa: E402
from app.gemini_client import (  # noqa: E402
    EmbeddingResult,
    embed_text_with_retry,
)


def main() -> int:
    parser = argparse.ArgumentParser(description="Spike gemini-embedding-001 768 chiều, L2-normalized")
    parser.add_argument("--text", default="Máy lạnh không mát, cần kiểm tra gas và dàn lạnh")
    parser.add_argument("--mock", action="store_true", help="Chạy vector giả lập offline (không gọi API)")
    parser.add_argument("--dims", type=int, default=768)
    parser.add_argument("--output", default="", help="Ghi kết quả JSON (không ghi API key) ra file")
    args = parser.parse_args()

    settings = Settings(gemini_embedding_dimensions=args.dims)
    started = time.perf_counter()
    result: EmbeddingResult = embed_text_with_retry(
        args.text,
        settings,
        mock=True if args.mock else None,
    )
    elapsed_ms = round((time.perf_counter() - started) * 1000, 2)

    vector = result.vector
    norm = math.sqrt(math.fsum(v * v for v in vector))
    summary = {
        "provider": "mock" if result.mock else "gemini",
        "model": result.model,
        "requestedDimensions": result.requested_dimensions,
        "actualDimensions": len(vector),
        "l2Norm": round(norm, 9),
        "rawNorm": round(result.raw_norm, 9),
        "attempts": result.attempts,
        "elapsedMs": elapsed_ms,
        "first5": [round(v, 6) for v in vector[:5]],
        "normalized": math.isclose(norm, 1.0, rel_tol=1e-6),
    }
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    if args.output:
        Path(args.output).write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    if len(vector) != args.dims or not summary["normalized"]:
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
