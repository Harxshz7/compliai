"""Tesseract OCR for images and PDFs.

PDF pages are rendered to images with PyMuPDF and then sent to Tesseract.
When Tesseract or the PDF renderer is unavailable, text-based PDFs fall back
to their embedded text layer (extracted with pypdf); image files still
require Tesseract.
"""

from __future__ import annotations

import io
import os
import shutil
from pathlib import Path

from app.config import settings
from app.ocr.base import OcrError, OcrProvider, OcrResult


def _find_tesseract() -> str | None:
    if settings.tesseract_cmd and Path(settings.tesseract_cmd).exists():
        return settings.tesseract_cmd
    found = shutil.which("tesseract")
    if found:
        return found
    candidates = [
        r"C:\Program Files\Tesseract-OCR\tesseract.exe",
        r"C:\Program Files (x86)\Tesseract-OCR\tesseract.exe",
        "/usr/bin/tesseract",
        "/usr/local/bin/tesseract",
        "/opt/homebrew/bin/tesseract",
    ]
    for candidate in candidates:
        if os.path.exists(candidate):
            return candidate
    return None


class TesseractOcrProvider(OcrProvider):
    name = "tesseract"

    def extract_text(self, content: bytes, mime_type: str) -> OcrResult:
        try:
            import pytesseract
            from PIL import Image
        except ImportError as exc:  # pragma: no cover - dependency is pinned
            raise OcrError("pytesseract and Pillow are required for OCR") from exc

        binary = _find_tesseract()
        if binary:
            pytesseract.pytesseract.tesseract_cmd = binary

        pdf_pages: list[bytes] | None = None
        if mime_type == "application/pdf":
            pdf_pages = self._render_pdf_pages(content)
            if pdf_pages is None:
                # Renderer unavailable: use the embedded text layer if present.
                embedded = self._pdf_text_layer(content)
                if embedded:
                    return OcrResult(text=embedded, provider="tesseract-pdf-text")
                raise OcrError(
                    "Could not render the PDF pages. Install PyMuPDF or use a text PDF."
                )
            images = [Image.open(io.BytesIO(page)) for page in pdf_pages]
        else:
            try:
                images = [Image.open(io.BytesIO(content))]
            except Exception as exc:
                raise OcrError("Could not read the image file") from exc

        texts: list[str] = []
        try:
            for image in images:
                texts.append(
                    pytesseract.image_to_string(
                        image,
                        lang=settings.tesseract_lang,
                        config="--oem 3 --psm 6",
                    )
                )
        except pytesseract.TesseractNotFoundError:
            if mime_type == "application/pdf":
                embedded = self._pdf_text_layer(content)
                if embedded:
                    return OcrResult(text=embedded, provider="tesseract-pdf-text")
            raise OcrError(
                "Tesseract is not installed. Install it or set TESSERACT_CMD."
            )
        except pytesseract.TesseractError as exc:
            raise OcrError(f"Tesseract failed: {exc}") from exc

        text = "\n\n".join(page.strip() for page in texts if page.strip()).strip()
        if not text:
            raise OcrError("OCR returned no text from the document")
        return OcrResult(text=text, provider=self.name)

    @staticmethod
    def _render_pdf_pages(content: bytes) -> list[bytes] | None:
        """Return PNG bytes per page, or None when PDF rendering is unavailable."""
        try:
            import pymupdf
        except Exception:
            return None
        try:
            document = pymupdf.open(stream=content, filetype="pdf")
        except Exception as exc:
            raise OcrError("Could not open the PDF file") from exc
        if document.needs_pass:
            raise OcrError("The PDF file is password protected")

        pages: list[bytes] = []
        try:
            for page in document:
                pixmap = page.get_pixmap(dpi=settings.ocr_dpi)
                pages.append(pixmap.tobytes("png"))
        except Exception:
            return None
        finally:
            document.close()
        if not pages:
            raise OcrError("The PDF file has no pages")
        return pages

    @staticmethod
    def _pdf_text_layer(content: bytes) -> str:
        try:
            from pypdf import PdfReader
        except ImportError:
            return ""
        try:
            reader = PdfReader(io.BytesIO(content))
            pages = [(page.extract_text() or "") for page in reader.pages]
        except Exception:
            return ""
        return "\n".join(pages).strip()
