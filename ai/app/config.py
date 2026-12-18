from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Runtime configuration, read from the environment."""

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    app_env: str = "development"
    service_name: str = "ai"
    cors_origins: str = "http://localhost:3000"

    # OCR
    ocr_provider: str = "tesseract"
    tesseract_cmd: str | None = None
    tesseract_lang: str = "eng"
    ocr_dpi: int = 300

    # Google Document AI (when OCR_PROVIDER=document_ai)
    document_ai_project_id: str | None = None
    document_ai_location: str = "us"
    document_ai_processor_id: str | None = None

    # LLM
    llm_provider: str = "extractive"
    llm_model: str = "gpt-4o-mini"
    llm_api_key: str | None = None
    llm_base_url: str | None = None
    llm_timeout_seconds: float = 60.0
    llm_max_output_tokens: int = 2048

    # Document download / limits
    http_timeout_seconds: float = 30.0
    max_document_bytes: int = 20 * 1024 * 1024

    @property
    def allowed_origins(self) -> list[str]:
        return [origin.strip() for origin in self.cors_origins.split(",") if origin.strip()]


settings = Settings()
