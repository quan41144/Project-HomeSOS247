from __future__ import annotations

from functools import lru_cache
from urllib.parse import quote_plus

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Cấu hình đọc từ biến môi trường (docker-compose / .env)."""

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        case_sensitive=False,
        extra="ignore",
    )

    app_env: str = "local"
    ai_provider: str = "mock"
    gemini_api_key: str = ""
    gemini_model: str = "gemini-2.5-flash"
    gemini_embedding_model: str = "gemini-embedding-001"
    gemini_embedding_dimensions: int = 768
    gemini_max_retries: int = 4
    gemini_retry_base_seconds: float = 1.0

    ai_db_host: str = "postgres"
    ai_db_port: int = 5432
    ai_db_name: str = "ai_db"
    ai_db_user: str = "ai_user"
    ai_db_password: str = ""

    internal_service_token: str = ""

    @property
    def database_url(self) -> str:
        """DSN PostgreSQL của riêng ai_db (mật khẩu được URL-encode)."""
        return (
            f"postgresql://{self.ai_db_user}:{quote_plus(self.ai_db_password)}"
            f"@{self.ai_db_host}:{self.ai_db_port}/{self.ai_db_name}"
        )


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings()
