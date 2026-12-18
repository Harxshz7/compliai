"""Per-document-type schemas and validation of LLM output."""

from __future__ import annotations

from datetime import date
from typing import Any

from pydantic import BaseModel, Field, ValidationError


class GstCertificate(BaseModel):
    gstin: str = Field(..., pattern=r"^\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")
    legal_name: str
    trade_name: str | None = None
    registration_date: date | None = None
    address: str | None = None
    state: str | None = None
    status: str | None = None


class PanCard(BaseModel):
    pan: str = Field(..., pattern=r"^[A-Z]{5}\d{4}[A-Z]$")
    name: str
    entity_type: str | None = None
    date_of_incorporation: date | None = None
    status: str | None = None


class UdyamRegistration(BaseModel):
    udyam_number: str = Field(..., pattern=r"^UDYAM-[A-Z]{2}-\d{2}-\d{7}$")
    enterprise_name: str
    owner_name: str | None = None
    enterprise_type: str | None = None
    sector: str | None = None
    registration_date: date | None = None
    district: str | None = None
    state: str | None = None


class IncorporationCertificate(BaseModel):
    cin: str = Field(..., pattern=r"^[LU]\d{5}[A-Z]{2}\d{4}[A-Z]{3}\d{6}$")
    company_name: str
    incorporation_date: date
    registered_office: str | None = None
    state: str | None = None
    company_type: str | None = None


class TradeLicence(BaseModel):
    licence_number: str
    business_name: str
    trade_name: str | None = None
    issuing_authority: str | None = None
    issue_date: date | None = None
    expiry_date: date | None = None
    address: str | None = None
    status: str | None = None


SCHEMAS: dict[str, type[BaseModel]] = {
    "gst_certificate": GstCertificate,
    "pan": PanCard,
    "udyam": UdyamRegistration,
    "incorporation_certificate": IncorporationCertificate,
    "trade_licence": TradeLicence,
}

ALIASES: dict[str, str] = {
    "gst": "gst_certificate",
    "gst_certificate": "gst_certificate",
    "gst certificate": "gst_certificate",
    "gstin": "gst_certificate",
    "pan": "pan",
    "pan_card": "pan",
    "pan card": "pan",
    "udyam": "udyam",
    "udyam_registration": "udyam",
    "udyam registration": "udyam",
    "udyam_certificate": "udyam",
    "udyam certificate": "udyam",
    "incorporation": "incorporation_certificate",
    "incorporation_certificate": "incorporation_certificate",
    "incorporation certificate": "incorporation_certificate",
    "certificate_of_incorporation": "incorporation_certificate",
    "certificate of incorporation": "incorporation_certificate",
    "coi": "incorporation_certificate",
    "trade_licence": "trade_licence",
    "trade licence": "trade_licence",
    "trade_license": "trade_licence",
    "trade license": "trade_licence",
}


class UnsupportedDocType(ValueError):
    """The requested doc_type has no extraction schema."""


class InvalidLlmOutput(ValueError):
    """The provider returned output that is not valid JSON or fails the schema."""


def normalize_doc_type(value: str) -> str:
    key = " ".join(value.strip().lower().replace("-", "_").split())
    canonical = ALIASES.get(key) or ALIASES.get(key.replace("_", " "))
    if canonical is None:
        supported = ", ".join(SCHEMAS)
        raise UnsupportedDocType(
            f"Unsupported doc_type '{value}'. Supported types: {supported}"
        )
    return canonical


def schema_for(doc_type: str) -> type[BaseModel]:
    return SCHEMAS[normalize_doc_type(doc_type)]


def validate_output(doc_type: str, payload: Any) -> tuple[dict[str, Any], dict[str, float]]:
    """Validate a provider payload against the document schema.

    The expected envelope is:
    ``{"fields": {...}, "confidence": {field: 0..1}}``
    (a ``confidence_per_field`` key is accepted as an alias).
    """
    model = schema_for(doc_type)

    if not isinstance(payload, dict):
        raise InvalidLlmOutput("LLM output must be a JSON object")

    fields = payload.get("fields")
    if not isinstance(fields, dict):
        raise InvalidLlmOutput("LLM output must contain a 'fields' object")

    try:
        parsed = model.model_validate(fields)
    except ValidationError as exc:
        raise InvalidLlmOutput(f"Fields failed schema validation: {exc}") from exc

    confidence_raw = payload.get("confidence_per_field")
    if confidence_raw is None:
        confidence_raw = payload.get("confidence")
    if confidence_raw is None:
        confidence_raw = {}
    if not isinstance(confidence_raw, dict):
        raise InvalidLlmOutput("'confidence' must be an object of field -> 0..1")

    allowed = set(model.model_fields)
    unknown = set(confidence_raw) - allowed
    if unknown:
        raise InvalidLlmOutput(
            f"Unknown confidence keys: {', '.join(sorted(unknown))}"
        )

    confidence: dict[str, float] = {}
    for field_name in model.model_fields:
        raw = confidence_raw.get(field_name, 0.0)
        if isinstance(raw, bool) or not isinstance(raw, (int, float)):
            raise InvalidLlmOutput(
                f"Confidence for '{field_name}' must be a number between 0 and 1"
            )
        value = float(raw)
        if value < 0 or value > 1:
            raise InvalidLlmOutput(
                f"Confidence for '{field_name}' must be between 0 and 1"
            )
        confidence[field_name] = round(value, 4)

    return parsed.model_dump(mode="json"), confidence
