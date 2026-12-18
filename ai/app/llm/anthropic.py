"""Anthropic Messages API provider (LLM_PROVIDER=anthropic)."""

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


class AnthropicProvider(LlmProvider):
    name = "anthropic"

    def extract(
        self,
        *,
        doc_type: str,
        schema: dict[str, Any],
        raw_text: str,
        retry_feedback: str | None = None,
    ) -> Any:
        if not settings.llm_api_key:
            raise LlmProviderError("Set LLM_API_KEY to use the anthropic provider")
        base_url = (settings.llm_base_url or "https://api.anthropic.com/v1").rstrip("/")
        model = (
            settings.llm_model
            if settings.llm_model != "gpt-4o-mini"
            else "claude-3-5-sonnet-latest"
        )
        body = {
            "model": model,
            "max_tokens": settings.llm_max_output_tokens,
            "temperature": 0,
            "system": build_system_prompt(),
            "messages": [
                {
                    "role": "user",
                    "content": build_user_prompt(
                        doc_type, schema, raw_text, retry_feedback
                    ),
                }
            ],
        }
        try:
            response = httpx.post(
                f"{base_url}/messages",
                headers={
                    "x-api-key": settings.llm_api_key,
                    "anthropic-version": "2023-06-01",
                    "Content-Type": "application/json",
                },
                json=body,
                timeout=settings.llm_timeout_seconds,
            )
        except httpx.HTTPError as exc:
            raise LlmProviderError(f"LLM request failed: {exc}") from exc

        if response.status_code >= 400:
            raise LlmProviderError(
                f"Anthropic returned {response.status_code}: {response.text[:300]}"
            )
        try:
            blocks = response.json()["content"]
            content = "".join(
                block.get("text", "")
                for block in blocks
                if block.get("type") == "text"
            )
        except (ValueError, KeyError, TypeError) as exc:
            raise LlmProviderError("Anthropic returned an unexpected response") from exc
        return parse_json_response(content)
