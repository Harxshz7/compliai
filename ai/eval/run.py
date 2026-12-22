"""Evaluate extraction accuracy against the local dataset.

Usage (from /ai):
    python -m eval.run --doc-type gst
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from dataclasses import dataclass, field
from datetime import date, datetime, timezone
from pathlib import Path
from typing import Any

EVAL_DIR = Path(__file__).resolve().parent
AI_DIR = EVAL_DIR.parent
if str(AI_DIR) not in sys.path:
    sys.path.insert(0, str(AI_DIR))

from app.llm.base import get_llm_provider  # noqa: E402
from app.ocr.base import get_ocr_provider  # noqa: E402
from app.pipeline import detect_mime, extract_with_retry  # noqa: E402
from app.schemas import (  # noqa: E402
    UnsupportedDocType,
    normalize_doc_type,
)

DEFAULT_DATASET = EVAL_DIR / "dataset"
DEFAULT_OUTPUT = EVAL_DIR / "report.md"

DATE_FORMATS = (
    "%Y-%m-%d",
    "%d-%m-%Y",
    "%d/%m/%Y",
    "%d.%m.%Y",
    "%d %b %Y",
    "%d %B %Y",
)


@dataclass(frozen=True)
class Case:
    document: str
    path: Path
    doc_type: str
    expected: dict[str, Any]


@dataclass(frozen=True)
class FieldResult:
    document: str
    doc_type: str
    field: str
    expected: Any
    predicted: Any
    correct: bool
    error: str | None = None


@dataclass
class DocumentResult:
    case: Case
    fields: list[FieldResult] = field(default_factory=list)
    error: str | None = None

    @property
    def exact(self) -> bool:
        return self.error is None and all(item.correct for item in self.fields)


def _to_date(value: Any) -> date | None:
    text = re.sub(r"\s+", " ", str(value)).strip(" .;,")
    for fmt in DATE_FORMATS:
        try:
            return datetime.strptime(text, fmt).date()
        except ValueError:
            continue
    return None


def _normalize(value: Any) -> str | None:
    if value is None:
        return None
    text = re.sub(r"\s+", " ", str(value)).strip(" .;,")
    return text.casefold() or None


def values_match(expected: Any, predicted: Any) -> bool:
    if _normalize(expected) is None:
        return _normalize(predicted) is None
    if _normalize(predicted) is None:
        return False
    expected_date = _to_date(expected)
    predicted_date = _to_date(predicted)
    if expected_date is not None and predicted_date is not None:
        return expected_date == predicted_date
    return _normalize(expected) == _normalize(predicted)


def load_dataset(dataset_dir: Path) -> list[Case]:
    ground_truth_path = dataset_dir / "ground_truth.json"
    if not ground_truth_path.is_file():
        raise FileNotFoundError(f"Ground truth file not found: {ground_truth_path}")
    raw = json.loads(ground_truth_path.read_text(encoding="utf-8"))
    if not isinstance(raw, dict):
        raise ValueError("ground_truth.json must map document names to entries")

    cases: list[Case] = []
    for document, entry in raw.items():
        if not isinstance(entry, dict) or "doc_type" not in entry or "fields" not in entry:
            raise ValueError(
                f"Ground truth entry for '{document}' needs 'doc_type' and 'fields'"
            )
        path = dataset_dir / document
        if not path.is_file():
            raise FileNotFoundError(f"Dataset document not found: {path}")
        cases.append(
            Case(
                document=document,
                path=path,
                doc_type=normalize_doc_type(str(entry["doc_type"])),
                expected=dict(entry["fields"]),
            )
        )
    return sorted(cases, key=lambda case: (case.doc_type, case.document))


def extract_local(path: Path, doc_type: str, ocr: Any, llm: Any) -> dict[str, Any]:
    content = path.read_bytes()
    mime_type = detect_mime(content)
    ocr_result = ocr.extract_text(content, mime_type)
    fields, _confidence, _attempts = extract_with_retry(
        doc_type=doc_type,
        raw_text=ocr_result.text,
        llm=llm,
    )
    return fields


def evaluate_case(case: Case, ocr: Any, llm: Any) -> DocumentResult:
    try:
        predicted = extract_local(case.path, case.doc_type, ocr, llm)
        extraction_error = None
    except Exception as exc:  # noqa: BLE001 - keep evaluating other documents
        predicted = {}
        extraction_error = f"{type(exc).__name__}: {exc}"

    results: list[FieldResult] = []
    for field_name, expected_value in case.expected.items():
        predicted_value = predicted.get(field_name)
        correct = extraction_error is None and values_match(
            expected_value, predicted_value
        )
        results.append(
            FieldResult(
                document=case.document,
                doc_type=case.doc_type,
                field=field_name,
                expected=expected_value,
                predicted="" if extraction_error else predicted_value,
                correct=correct,
                error=extraction_error,
            )
        )
    return DocumentResult(case=case, fields=results, error=extraction_error)


def _percent(correct: int, total: int) -> str:
    if total == 0:
        return "n/a"
    return f"{100.0 * correct / total:.2f}%"


def _display(value: Any) -> str:
    if value is None or value == "":
        return "*(missing)*"
    text = str(value).replace("|", "\\|").replace("\n", " ")
    return text


def render_report(
    results: list[DocumentResult],
    *,
    doc_type_filter: str | None,
    llm_provider: str,
    ocr_provider: str,
) -> str:
    total_fields = sum(len(doc.fields) for doc in results)
    correct_fields = sum(
        1 for doc in results for item in doc.fields if item.correct
    )
    exact_docs = sum(1 for doc in results if doc.exact)

    lines: list[str] = [
        "# Extraction Evaluation Report",
        "",
        f"Generated: {datetime.now(timezone.utc).isoformat(timespec='seconds')}",
        f"- LLM provider: `{llm_provider}`",
        f"- OCR provider: `{ocr_provider}`",
        f"- Documents: {len(results)}",
    ]
    if doc_type_filter:
        lines.append(f"- Filtered to doc type: `{doc_type_filter}`")
    lines += [
        "",
        "## Overall",
        "",
        f"- **Overall field accuracy: {_percent(correct_fields, total_fields)}** "
        f"({correct_fields}/{total_fields} fields)",
        f"- Document accuracy (all fields correct): {_percent(exact_docs, len(results))} "
        f"({exact_docs}/{len(results)} documents)",
        "",
    ]

    # Per-document-type accuracy.
    doc_types = sorted({doc.case.doc_type for doc in results})
    lines += [
        "## Accuracy by document type",
        "",
        "| Document type | Documents | Exact match | Field accuracy | Correct fields |",
        "| --- | ---: | ---: | ---: | ---: |",
    ]
    for doc_type in doc_types:
        subset = [doc for doc in results if doc.case.doc_type == doc_type]
        type_total = sum(len(doc.fields) for doc in subset)
        type_correct = sum(
            1 for doc in subset for item in doc.fields if item.correct
        )
        type_exact = sum(1 for doc in subset if doc.exact)
        lines.append(
            f"| {doc_type} | {len(subset)} | "
            f"{_percent(type_exact, len(subset))} ({type_exact}/{len(subset)}) | "
            f"{_percent(type_correct, type_total)} | "
            f"{type_correct}/{type_total} |"
        )
    lines.append("")

    # Per-field accuracy.
    lines += [
        "## Accuracy by field",
        "",
        "| Document type | Field | Correct | Total | Accuracy |",
        "| --- | --- | ---: | ---: | ---: |",
    ]
    field_names: dict[str, list[str]] = {}
    for doc in results:
        field_names.setdefault(doc.case.doc_type, [])
        for item in doc.fields:
            if item.field not in field_names[doc.case.doc_type]:
                field_names[doc.case.doc_type].append(item.field)
    for doc_type in doc_types:
        type_results = [
            item
            for doc in results
            if doc.case.doc_type == doc_type
            for item in doc.fields
        ]
        for field_name in field_names[doc_type]:
            field_results = [item for item in type_results if item.field == field_name]
            field_correct = sum(1 for item in field_results if item.correct)
            field_total = len(field_results)
            lines.append(
                f"| {doc_type} | {field_name} | {field_correct} | "
                f"{field_total} | {_percent(field_correct, field_total)} |"
            )
    lines.append("")

    # Confusion list of failures.
    failures = [
        item
        for doc in results
        for item in doc.fields
        if not item.correct
    ]
    lines += [
        "## Confusion list (failures)",
        "",
        f"Failed fields: {len(failures)} of {total_fields}",
        "",
    ]
    if not failures:
        lines.append("No failures.")
        lines.append("")
    else:
        lines += [
            "| Document | Document type | Field | Expected | Predicted | Issue |",
            "| --- | --- | --- | --- | --- | --- |",
        ]
        for item in failures:
            issue = item.error or "mismatch"
            lines.append(
                f"| {_display(item.document)} | {item.doc_type} | "
                f"{_display(item.field)} | {_display(item.expected)} | "
                f"{_display(item.predicted)} | {_display(issue)} |"
            )
        lines.append("")

    return "\n".join(lines)


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Evaluate document extraction accuracy against a local dataset."
    )
    parser.add_argument(
        "--doc-type",
        default=None,
        help=(
            "Only evaluate this document type (canonical name or alias, e.g. gst). "
            "Defaults to all document types."
        ),
    )
    parser.add_argument(
        "--dataset",
        type=Path,
        default=DEFAULT_DATASET,
        help=f"Dataset directory (default: {DEFAULT_DATASET})",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=DEFAULT_OUTPUT,
        help=f"Markdown report path (default: {DEFAULT_OUTPUT})",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)

    try:
        doc_type_filter = (
            normalize_doc_type(args.doc_type) if args.doc_type else None
        )
    except UnsupportedDocType as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 2

    try:
        cases = load_dataset(args.dataset)
    except (FileNotFoundError, ValueError) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 2

    if doc_type_filter is not None:
        cases = [case for case in cases if case.doc_type == doc_type_filter]
    if not cases:
        label = doc_type_filter or "dataset"
        print(f"error: no documents to evaluate for {label}", file=sys.stderr)
        return 2

    try:
        ocr = get_ocr_provider()
        llm = get_llm_provider()
    except Exception as exc:  # noqa: BLE001
        print(f"error: {exc}", file=sys.stderr)
        return 2

    results = [evaluate_case(case, ocr, llm) for case in cases]
    report = render_report(
        results,
        doc_type_filter=doc_type_filter,
        llm_provider=llm.name,
        ocr_provider=ocr.name,
    )

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(report, encoding="utf-8")

    total_fields = sum(len(doc.fields) for doc in results)
    correct_fields = sum(
        1 for doc in results for item in doc.fields if item.correct
    )
    exact_docs = sum(1 for doc in results if doc.exact)
    print(
        f"Overall field accuracy: {_percent(correct_fields, total_fields)} "
        f"({correct_fields}/{total_fields} fields)"
    )
    print(
        f"Document accuracy: {_percent(exact_docs, len(results))} "
        f"({exact_docs}/{len(results)} documents)"
    )
    print(f"Report: {args.output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
