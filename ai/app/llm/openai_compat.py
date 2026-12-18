"""OpenAI-compatible and Ollama LLM providers."""

from __future__ import annotations

from typing import Any

import httpx

from app.config import settings
from app.llm.base import (
    LlmProvider,
    LlmProviderError,
    build_system_prompt,
    build_user_prompt,
    parse_json_response,
)


class OpenAiProvider(LlmProvider):
    """OpenAI chat completions (also works with OpenAI-compatible servers)."""

    name = "openai"

    def extract(
        self,
        *,
        doc_type: str,
        schema: dict[str, Any],
        raw_text: str,
        retry_feedback: str | None = None,
    ) -> Any:
        if not settings.llm_api_key:
            raise LlmProviderError("Set LLM_API_KEY to use the openai provider")
        base_url = (settings.llm_base_url or "https://api.openai.com/v1").rstrip("/")
        body = {
            "model": settings.llm_model,
            "temperature": 0,
            "max_tokens": settings.llm_max_output_tokens,
            "response_format": {"type": "json_object"},
            "messages": [
                {"role": "system", "content": build_system_prompt()},
                {
                    "role": "user",
                    "content": build_user_prompt(
                        doc_type, schema, raw_text, retry_feedback
                    ),
                },
            ],
        }
        try:
            response = httpx.post(
                f"{base_url}/chat/completions",
                headers={
                    "Authorization": f"Bearer {settings.llm_api_key}",
                    "Content-Type": "application/json",
                },
                json=body,
                timeout=settings.llm_timeout_seconds,
            )
        except httpx.HTTPError as exc:
            raise LlmProviderError(f"LLM request failed: {exc}") from exc

        if response.status_code >= 400:
            raise LlmProviderError(
                f"LLM returned {response.status_code}: {response.text[:300]}"
            )
        try:
            content = response.json()["choices"][0]["message"]["content"]
        except (ValueError, KeyError, IndexError, TypeError) as exc:
            raise LlmProviderError("LLM returned an unexpected response") from exc
        return parse_json_response(content or "")


class OllamaProvider(LlmProvider):
    """Local Ollama chat endpoint (LLM_PROVIDER=ollama)."""

    name = "ollama"

    def extract(
        self,
        *,
        doc_type: str,
        schema: dict[str, Any],
        raw_text: str,
        retry_feedback: str | None = None,
    ) -> Any:
        base_url = (settings.llm_base_url or "http://localhost:11434").rstrip("/")
        body = {
            "model": settings.llm_model if settings.llm_model != "gpt-4o-mini" else "llama3.2",
            "stream": False,
            "format": "json",
            "options": {"temperature": 0},
            "messages": [
                {"role": "system", "content": build_system_prompt()},
                {
                    "role": "user",
                    "content": build_user_prompt(
                        doc_type, schema, raw_text, retry_feedback
                    ),
                },
            ],
        }
        try:
            response = httpx.post(
                f"{base_url}/api/chat",
                json=body,
                timeout=settings.llm_timeout_seconds,
            )
        except httpx.HTTPError as exc:
            raise LlmProviderError(f"LLM request failed: {exc}") from exc

        if response.status_code >= 400:
            raise LlmProviderError(
                f"Ollama returned {response.status_code}: {response.text[:300]}"
            )
        try:
            content = response.json()["message"]["content"]
        except (ValueError, KeyError, TypeError) as exc:
            raise LlmProviderError("Ollama returned an unexpected response") from exc
        return parse_json_response(content or "")
