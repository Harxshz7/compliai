"""OCR provider interface and factory."""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass

from app.config import settings


class OcrError(RuntimeError):
    """Raised when text cannot be read from a document."""


@dataclass(frozen=True)
class OcrResult:
    text: str
    provider: str


class OcrProvider(ABC):
    """Turns PDF or image bytes into plain text."""

    name: str

    @abstractmethod
    def extract_text(self, content: bytes, mime_type: str) -> OcrResult:
        raise NotImplementedError


def get_ocr_provider(name: str | None = None) -> OcrProvider:
    selected = (name or settings.ocr_provider).strip().lower()
    if selected in {"tesseract", "local"}:
        from app.ocr.tesseract import TesseractOcrProvider

        return TesseractOcrProvider()
    if selected in {"document_ai", "google_document_ai", "documentai"}:
        from app.ocr.document_ai import DocumentAiOcrProvider

        return DocumentAiOcrProvider()
    raise OcrError(
        f"Unknown OCR_PROVIDER '{selected}'. Use 'tesseract' or 'document_ai'."
    )
