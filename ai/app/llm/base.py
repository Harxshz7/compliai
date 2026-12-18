"""LLM provider interface, prompt helpers and factory."""

from __future__ import annotations

import json
import re
from abc import ABC, abstractmethod
from typing import Any

from app.config import settings


class LlmProviderError(RuntimeError):
    """Raised when the LLM provider cannot be reached or returns no answer."""


class LlmProvider(ABC):
    """Extracts structured fields from OCR text."""

    name: str

    @abstractmethod
    def extract(
        self,
        *,
        doc_type: str,
        schema: dict[str, Any],
        raw_text: str,
        retry_feedback: str | None = None,
    ) -> Any:
        """Return a parsed payload with ``fields`` and ``confidence``.

        Providers must raise ``ValueError`` for output that is not JSON so the
        service can retry once with feedback.
        """
        raise NotImplementedError


def build_system_prompt() -> str:
    return (
        "You extract structured fields from compliance documents. "
        "Reply with ONLY a JSON object, no markdown, in this exact shape:\n"
        '{"fields": {<field>: <value or null>}, '
        '"confidence": {<field>: <number between 0 and 1>}}\n'
        "Use ISO dates (YYYY-MM-DD). Use null when a field is not present. "
        "Do not invent values. Confidence keys must match field names."
    )


def build_user_prompt(
    doc_type: str,
    schema: dict[str, Any],
    raw_text: str,
    retry_feedback: str | None = None,
) -> str:
    prompt = (
        f"Document type: {doc_type}\n"
        f"JSON schema for the fields object:\n{json.dumps(schema)}\n\n"
        f"Document text:\n---\n{raw_text}\n---"
    )
    if retry_feedback:
        prompt += (
            "\n\nYour previous answer was rejected. Fix it and return valid JSON.\n"
            f"Validation error:\n{retry_feedback}"
        )
    return prompt


_FENCE_RE = re.compile(r"^```(?:json)?\s*|\s*```$", re.IGNORECASE | re.MULTILINE)


def parse_json_response(text: str) -> Any:
    """Parse a provider reply, removing markdown code fences if present."""
    cleaned = _FENCE_RE.sub("", text.strip()).strip()
    try:
        return json.loads(cleaned)
    except json.JSONDecodeError as exc:
        start = cleaned.find("{")
        end = cleaned.rfind("}")
        if start >= 0 and end > start:
            try:
                return json.loads(cleaned[start : end + 1])
            except json.JSONDecodeError:
                pass
        raise ValueError(f"LLM output is not valid JSON: {exc}") from exc


def get_llm_provider(name: str | None = None) -> LlmProvider:
    selected = (name or settings.llm_provider).strip().lower()
    if selected in {"extractive", "mock", "stub", "local"}:
        from app.llm.extractive import ExtractiveProvider

        return ExtractiveProvider()
    if selected in {"openai", "openai_compatible", "azure_openai"}:
        from app.llm.openai_compat import OpenAiProvider

        return OpenAiProvider()
    if selected in {"ollama"}:
        from app.llm.openai_compat import OllamaProvider

        return OllamaProvider()
    if selected in {"anthropic", "claude"}:
        from app.llm.anthropic import AnthropicProvider

        return AnthropicProvider()
    raise LlmProviderError(
        f"Unknown LLM_PROVIDER '{selected}'. Use 'extractive', 'openai', "
        "'anthropic' or 'ollama'."
    )
