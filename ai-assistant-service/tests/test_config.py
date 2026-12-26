from app.config import Settings


def test_database_url_encodes_password() -> None:
    settings = Settings(
        _env_file=None,
        ai_db_host="postgres",
        ai_db_port=5432,
        ai_db_name="ai_db",
        ai_db_user="ai_user",
        ai_db_password="p@ss/word#1",
    )

    assert settings.database_url == "postgresql://ai_user:p%40ss%2Fword%231@postgres:5432/ai_db"


def test_defaults_safe_for_local() -> None:
    settings = Settings(_env_file=None)

    assert settings.ai_provider == "mock"
    assert settings.ai_db_name == "ai_db"
    assert settings.ai_db_user == "ai_user"
    assert settings.gemini_model == "gemini-2.5-flash"
    assert settings.gemini_embedding_model == "gemini-embedding-001"
    assert settings.gemini_embedding_dimensions == 768
