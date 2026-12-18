"""Regenerate the sample compliance PDFs in /ai/samples."""

from pathlib import Path

import pymupdf

SAMPLES_DIR = Path(__file__).resolve().parent.parent / "samples"

SAMPLES: dict[str, list[str]] = {
    "gst_certificate.pdf": [
        "GOVERNMENT OF INDIA",
        "FORM GST REG-06",
        "REGISTRATION CERTIFICATE",
        "",
        "Registration Number : 27AAPFU0939F1ZV",
        "Legal Name : Acme Precision Industries Private Limited",
        "Trade Name : Acme Precision",
        "Registration Date : 01-04-2019",
        "Address : Plot 42, MIDC Industrial Area, Pune, Maharashtra 411019",
        "State : Maharashtra",
        "Status : Active",
    ],
    "pan_card.pdf": [
        "INCOME TAX DEPARTMENT",
        "GOVT. OF INDIA",
        "PERMANENT ACCOUNT NUMBER CARD",
        "",
        "PAN : AABCA1234C",
        "Name : ACME PRECISION INDUSTRIES PRIVATE LIMITED",
        "Entity Type : Company",
        "Date of Incorporation : 12/05/2015",
        "Status : Active",
    ],
    "udyam_registration.pdf": [
        "UDYAM REGISTRATION CERTIFICATE",
        "MINISTRY OF MICRO, SMALL AND MEDIUM ENTERPRISES",
        "",
        "Udyam Registration Number : UDYAM-MH-01-1234567",
        "Name of Enterprise : Acme Precision Industries Private Limited",
        "Owner Name : Rajesh Kumar Sharma",
        "Type of Enterprise : Micro",
        "Major Activity : Manufacturing",
        "Registration Date : 15-06-2020",
        "District : Pune",
        "State : Maharashtra",
    ],
    "incorporation_certificate.pdf": [
        "CERTIFICATE OF INCORPORATION",
        "MINISTRY OF CORPORATE AFFAIRS",
        "GOVERNMENT OF INDIA",
        "",
        "Company Name : Acme Precision Industries Private Limited",
        "Corporate Identification Number (CIN) : U29253MH2015PTC123456",
        "Date of Incorporation : 12/05/2015",
        "Registered Office : Plot 42, MIDC Industrial Area, Pune, Maharashtra 411019",
        "State : Maharashtra",
        "Company Type : Private Limited Company",
    ],
    "trade_licence.pdf": [
        "MUNICIPAL CORPORATION OF PUNE",
        "TRADE LICENCE",
        "",
        "Licence Number : PMC/TL/2021/04567",
        "Business Name : Acme Precision Industries Private Limited",
        "Trade Name : Acme Precision",
        "Issuing Authority : Pune Municipal Corporation",
        "Issue Date : 10-01-2021",
        "Expiry Date : 31-12-2026",
        "Address : Plot 42, MIDC Industrial Area, Pune, Maharashtra 411019",
        "Status : Active",
    ],
}

MANIFEST = [
    {"file": "gst_certificate.pdf", "doc_type": "gst_certificate"},
    {"file": "pan_card.pdf", "doc_type": "pan"},
    {"file": "udyam_registration.pdf", "doc_type": "udyam"},
    {"file": "incorporation_certificate.pdf", "doc_type": "incorporation_certificate"},
    {"file": "trade_licence.pdf", "doc_type": "trade_licence"},
]


def build_pdf(lines: list[str]) -> bytes:
    document = pymupdf.open()
    page = document.new_page(width=595, height=842)
    y = 72
    for index, line in enumerate(lines):
        if not line:
            y += 14
            continue
        font_size = 16 if index == 0 else 11
        page.insert_text((56, y), line, fontsize=font_size, fontname="helv")
        y += font_size + 10
    data = document.tobytes()
    document.close()
    return data


def main() -> None:
    SAMPLES_DIR.mkdir(parents=True, exist_ok=True)
    for name, lines in SAMPLES.items():
        (SAMPLES_DIR / name).write_bytes(build_pdf(lines))
        print(f"wrote {name}")


if __name__ == "__main__":
    main()
