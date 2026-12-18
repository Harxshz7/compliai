"""FastAPI entry point for the AI service."""

from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

from app.config import settings
from app.llm import LlmProviderError
from app.ocr import OcrError
from app.pipeline import (
    DocumentFetchError,
    ExtractionError,
    extract_document,
)
from app.schemas import UnsupportedDocType

app = FastAPI(title="AI Service", version="0.2.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.allowed_origins,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

SAMPLES_DIR = Path(__file__).resolve().parent.parent / "samples"
if SAMPLES_DIR.is_dir():
    app.mount("/samples", StaticFiles(directory=SAMPLES_DIR), name="samples")


class ExtractRequest(BaseModel):
    url: str = Field(..., min_length=1, description="Public URL of a PDF or image")
    doc_type: str = Field(
        ...,
        min_length=1,
        description=(
            "gst_certificate, pan, udyam, incorporation_certificate or trade_licence"
        ),
    )


class ExtractResponse(BaseModel):
    fields: dict[str, Any]
    confidence_per_field: dict[str, float]
    raw_text: str


@app.get("/")
def root() -> dict:
    return {"service": settings.service_name, "docs": "/docs", "health": "/health"}


@app.get("/health")
def health() -> dict:
    """Liveness endpoint used by Docker Compose health checks."""
    return {
        "status": "ok",
        "service": settings.service_name,
        "env": settings.app_env,
        "timestamp": datetime.now(timezone.utc).isoformat(),
    }


@app.post("/extract", response_model=ExtractResponse)
def extract(request: ExtractRequest) -> ExtractResponse:
    """Download a document, OCR it, extract schema fields and validate them."""
    try:
        result = extract_document(url=request.url, doc_type=request.doc_type)
    except UnsupportedDocType as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except DocumentFetchError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc
    except OcrError as exc:
        raise HTTPException(status_code=502, detail=str(exc)) from exc
    except LlmProviderError as exc:
        raise HTTPException(status_code=502, detail=str(exc)) from exc
    except ExtractionError as exc:
        raise HTTPException(status_code=502, detail=str(exc)) from exc

    return ExtractResponse(
        fields=result.fields,
        confidence_per_field=result.confidence_per_field,
        raw_text=result.raw_text,
    )
