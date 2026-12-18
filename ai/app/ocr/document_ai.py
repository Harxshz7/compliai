"""Google Cloud Document AI OCR provider.

Selected with OCR_PROVIDER=document_ai. Uses Application Default Credentials
(``gcloud auth application-default login`` or GOOGLE_APPLICATION_CREDENTIALS).
"""

from __future__ import annotations

import base64

import httpx

from app.config import settings
from app.ocr.base import OcrError, OcrProvider, OcrResult


class DocumentAiOcrProvider(OcrProvider):
    name = "document_ai"

    def extract_text(self, content: bytes, mime_type: str) -> OcrResult:
        project = settings.document_ai_project_id
        location = settings.document_ai_location
        processor = settings.document_ai_processor_id
        if not project or not processor:
            raise OcrError(
                "Set DOCUMENT_AI_PROJECT_ID and DOCUMENT_AI_PROCESSOR_ID to use Document AI"
            )

        try:
            import google.auth
            from google.auth.transport.requests import Request
        except ImportError as exc:  # pragma: no cover - dependency is pinned
            raise OcrError("google-auth is required for Document AI") from exc

        try:
            credentials, _ = google.auth.default(
                scopes=["https://www.googleapis.com/auth/cloud-platform"]
            )
            credentials.refresh(Request())
        except Exception as exc:
            raise OcrError(f"Could not get Google credentials: {exc}") from exc

        url = (
            f"https://{location}-documentai.googleapis.com/v1/projects/{project}"
            f"/locations/{location}/processors/{processor}:processDocument"
        )
        body = {
            "rawDocument": {
                "content": base64.b64encode(content).decode("ascii"),
                "mimeType": mime_type,
            }
        }
        try:
            response = httpx.post(
                url,
                headers={"Authorization": f"Bearer {credentials.token}"},
                json=body,
                timeout=settings.http_timeout_seconds,
            )
        except httpx.HTTPError as exc:
            raise OcrError(f"Document AI request failed: {exc}") from exc

        if response.status_code >= 400:
            raise OcrError(
                f"Document AI returned {response.status_code}: {response.text[:300]}"
            )
        try:
            text = response.json().get("document", {}).get("text", "")
        except ValueError as exc:
            raise OcrError("Document AI returned an invalid response") from exc
        if not text.strip():
            raise OcrError("Document AI returned no text from the document")
        return OcrResult(text=text.strip(), provider=self.name)
