"""Document extraction pipeline: download -> OCR -> LLM -> validate."""

from __future__ import annotations

from dataclasses import dataclass
from urllib.parse import urlparse

import httpx

from app.config import settings
from app.llm.base import LlmProvider, LlmProviderError, get_llm_provider
from app.ocr.base import OcrError, OcrProvider, get_ocr_provider
from app.schemas import (
    InvalidLlmOutput,
    normalize_doc_type,
    schema_for,
    validate_output,
)


class DocumentFetchError(RuntimeError):
    """The document URL could not be downloaded or is unsupported."""


class ExtractionError(RuntimeError):
    """OCR or LLM extraction failed."""


@dataclass(frozen=True)
class ExtractionResult:
    fields: dict
    confidence_per_field: dict[str, float]
    raw_text: str


def detect_mime(content: bytes) -> str:
    if content.startswith(b"%PDF-"):
        return "application/pdf"
    if content.startswith(b"\x89PNG\r\n\x1a\n"):
        return "image/png"
    if content.startswith(b"\xff\xd8\xff"):
        return "image/jpeg"
    if content.startswith(b"II*\x00") or content.startswith(b"MM\x00*"):
        return "image/tiff"
    if len(content) >= 12 and content[:4] == b"RIFF" and content[8:12] == b"WEBP":
        return "image/webp"
    if content.startswith(b"BM"):
        return "image/bmp"
    raise DocumentFetchError(
        "Unsupported document type. Provide a PDF or an image (PNG, JPG, TIFF, WebP, BMP)."
    )


def fetch_document(url: str) -> tuple[bytes, str]:
    parsed = urlparse(url)
    if parsed.scheme not in {"http", "https"} or not parsed.netloc:
        raise DocumentFetchError("Document URL must start with http:// or https://")
    try:
        response = httpx.get(
            url,
            follow_redirects=True,
            timeout=settings.http_timeout_seconds,
        )
    except httpx.HTTPError as exc:
        raise DocumentFetchError(f"Could not download the document: {exc}") from exc

    if response.status_code >= 400:
        raise DocumentFetchError(
            f"Document URL returned HTTP {response.status_code}"
        )
    content = response.content
    if not content:
        raise DocumentFetchError("The downloaded document is empty")
    if len(content) > settings.max_document_bytes:
        raise DocumentFetchError("The document is larger than the allowed limit")
    return content, detect_mime(content)


def extract_with_retry(
    *,
    doc_type: str,
    raw_text: str,
    llm: LlmProvider,
) -> tuple[dict, dict[str, float], int]:
    """Run the LLM and validate its output. Retry once on invalid output."""
    schema = schema_for(doc_type)
    json_schema = schema.model_json_schema()
    feedback: str | None = None

    for attempt in (1, 2):
        try:
            payload = llm.extract(
                doc_type=doc_type,
                schema=json_schema,
                raw_text=raw_text,
                retry_feedback=feedback,
            )
            fields, confidence = validate_output(doc_type, payload)
            return fields, confidence, attempt
        except (InvalidLlmOutput, ValueError) as exc:
            feedback = str(exc)[:2000]
            if attempt == 2:
                raise ExtractionError(
                    f"LLM output was invalid after retry: {feedback}"
                ) from exc
        except LlmProviderError as exc:
            raise ExtractionError(str(exc)) from exc
    raise ExtractionError("LLM extraction failed")


def extract_document(
    *,
    url: str,
    doc_type: str,
    ocr: OcrProvider | None = None,
    llm: LlmProvider | None = None,
) -> ExtractionResult:
    canonical_type = normalize_doc_type(doc_type)
    content, mime_type = fetch_document(url)

    ocr_provider = ocr or get_ocr_provider()
    try:
        ocr_result = ocr_provider.extract_text(content, mime_type)
    except OcrError as exc:
        raise ExtractionError(str(exc)) from exc

    llm_provider = llm or get_llm_provider()
    fields, confidence, _attempts = extract_with_retry(
        doc_type=canonical_type,
        raw_text=ocr_result.text,
        llm=llm_provider,
    )
    return ExtractionResult(
        fields=fields,
        confidence_per_field=confidence,
        raw_text=ocr_result.text,
    )
