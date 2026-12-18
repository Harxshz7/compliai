"""Deterministic regex extractor used when no external LLM is configured.

It returns the same ``{fields, confidence}`` envelope as the LLM providers, so
the validation and retry pipeline is exercised the same way. Set
LLM_PROVIDER=openai, anthropic or ollama for real LLM extraction.
"""

from __future__ import annotations

import re
from datetime import datetime
from typing import Any

from app.llm.base import LlmProvider

ISO_FORMATS = (
    "%Y-%m-%d",
    "%d-%m-%Y",
    "%d/%m/%Y",
    "%d.%m.%Y",
    "%d %b %Y",
    "%d %B %Y",
)


def _to_iso(value: str | None) -> str | None:
    if not value:
        return None
    cleaned = re.sub(r"\s+", " ", value).strip(" .;,")
    for fmt in ISO_FORMATS:
        try:
            return datetime.strptime(cleaned, fmt).date().isoformat()
        except ValueError:
            continue
    return None


def _clean(value: str) -> str:
    return re.sub(r"\s+", " ", value).strip(" .;,")


def _label(text: str, *labels: str) -> str | None:
    for label in labels:
        pattern = re.compile(
            rf"^\s*{re.escape(label)}\s*[:\-]\s*(.+?)\s*$",
            re.IGNORECASE | re.MULTILINE,
        )
        match = pattern.search(text)
        if match:
            value = _clean(match.group(1))
            if value:
                return value
    return None


def _regex(text: str, pattern: str) -> str | None:
    match = re.search(pattern, text, re.IGNORECASE | re.MULTILINE)
    if not match:
        return None
    return _clean(match.group(1) if match.groups() else match.group(0))


class ExtractiveProvider(LlmProvider):
    name = "extractive"

    def extract(
        self,
        *,
        doc_type: str,
        schema: dict[str, Any],
        raw_text: str,
        retry_feedback: str | None = None,
    ) -> Any:
        builders = {
            "gst_certificate": self._gst,
            "pan": self._pan,
            "udyam": self._udyam,
            "incorporation_certificate": self._incorporation,
            "trade_licence": self._trade_licence,
        }
        builder = builders.get(doc_type)
        if builder is None:
            raise ValueError(f"No extractor for doc_type '{doc_type}'")
        fields, confidence = builder(raw_text)
        return {"fields": fields, "confidence": confidence}

    @staticmethod
    def _result(
        fields: dict[str, str | None],
        strong: set[str],
    ) -> tuple[dict[str, str | None], dict[str, float]]:
        confidence = {
            name: (0.9 if name in strong else 0.0) if value else 0.0
            for name, value in fields.items()
        }
        return fields, confidence

    def _gst(self, text: str) -> tuple[dict[str, str | None], dict[str, float]]:
        fields: dict[str, str | None] = {
            "gstin": _regex(
                text, r"\b(\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z])\b"
            ),
            "legal_name": _label(text, "Legal Name", "Name of Business"),
            "trade_name": _label(text, "Trade Name"),
            "registration_date": _to_iso(
                _label(text, "Registration Date", "Date of Registration")
            ),
            "address": _label(text, "Address", "Principal Place of Business"),
            "state": _label(text, "State"),
            "status": _label(text, "Status", "GSTIN Status"),
        }
        if fields["gstin"]:
            fields["gstin"] = fields["gstin"].upper()
        return self._result(fields, set(fields) - {"registration_date"})

    def _pan(self, text: str) -> tuple[dict[str, str | None], dict[str, float]]:
        fields: dict[str, str | None] = {
            "pan": _regex(text, r"\b([A-Z]{5}\d{4}[A-Z])\b"),
            "name": _label(text, "Name", "Name of Assessee"),
            "entity_type": _label(text, "Entity Type", "Category", "Status of PAN")
            if _label(text, "Entity Type", "Category")
            else _label(text, "Category"),
            "date_of_incorporation": _to_iso(
                _label(
                    text,
                    "Date of Incorporation",
                    "Date of Birth",
                    "Incorporation Date",
                )
            ),
            "status": _label(text, "Status", "PAN Status"),
        }
        if fields["pan"]:
            fields["pan"] = fields["pan"].upper()
        return self._result(fields, set(fields) - {"date_of_incorporation"})

    def _udyam(self, text: str) -> tuple[dict[str, str | None], dict[str, float]]:
        fields: dict[str, str | None] = {
            "udyam_number": _regex(
                text, r"\b(UDYAM-[A-Z]{2}-\d{2}-\d{7})\b"
            ),
            "enterprise_name": _label(
                text, "Name of Enterprise", "Enterprise Name", "Name of Unit"
            ),
            "owner_name": _label(text, "Owner Name", "Name of Owner"),
            "enterprise_type": _label(
                text, "Type of Enterprise", "Enterprise Type", "Type"
            ),
            "sector": _label(text, "Major Activity", "Sector", "Activity"),
            "registration_date": _to_iso(
                _label(text, "Registration Date", "Date of Registration", "Date of Udyam Registration")
            ),
            "district": _label(text, "District"),
            "state": _label(text, "State"),
        }
        if fields["udyam_number"]:
            fields["udyam_number"] = fields["udyam_number"].upper()
        return self._result(fields, set(fields) - {"registration_date"})

    def _incorporation(
        self, text: str
    ) -> tuple[dict[str, str | None], dict[str, float]]:
        cin = _regex(
            text, r"\b([LU]\d{5}[A-Z]{2}\d{4}[A-Z]{3}\d{6})\b"
        )
        fields: dict[str, str | None] = {
            "cin": cin,
            "company_name": _label(
                text, "Company Name", "Name of the Company", "Name"
            ),
            "incorporation_date": _to_iso(
                _label(text, "Date of Incorporation", "Incorporation Date")
            ),
            "registered_office": _label(
                text, "Registered Office", "Registered Office Address"
            ),
            "state": _label(text, "State"),
            "company_type": _label(
                text, "Company Type", "Type of Company", "Class of Company"
            ),
        }
        if fields["cin"]:
            fields["cin"] = fields["cin"].upper()
        return self._result(fields, set(fields) - {"incorporation_date"})

    def _trade_licence(
        self, text: str
    ) -> tuple[dict[str, str | None], dict[str, float]]:
        fields: dict[str, str | None] = {
            "licence_number": _label(
                text, "Licence Number", "License Number", "Trade Licence No", "Licence No"
            ),
            "business_name": _label(
                text, "Business Name", "Name of Business", "Name of Establishment"
            ),
            "trade_name": _label(text, "Trade Name"),
            "issuing_authority": _label(
                text, "Issuing Authority", "Authority"
            ),
            "issue_date": _to_iso(
                _label(text, "Issue Date", "Date of Issue")
            ),
            "expiry_date": _to_iso(
                _label(text, "Expiry Date", "Valid Till", "Date of Expiry")
            ),
            "address": _label(text, "Address", "Premises Address"),
            "status": _label(text, "Status"),
        }
        return self._result(
            fields, set(fields) - {"issue_date", "expiry_date"}
        )
