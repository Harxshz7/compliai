"""FastAPI entry point for the AI service."""

from datetime import datetime, timezone

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.config import settings

app = FastAPI(title="AI Service", version="0.1.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.allowed_origins,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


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
