# ai

FastAPI · Python 3.12.

## Requirements

- Python 3.12
- Tesseract OCR binary (local OCR). In Docker it is installed by the image.
  Set `TESSERACT_CMD` when it is not on `PATH`.

## Local development

```bash
cd ai
python -m venv .venv
source .venv/bin/activate        # Windows: .venv\Scripts\activate
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
```

- API: http://localhost:8000
- Interactive docs: http://localhost:8000/docs
- Sample documents: http://localhost:8000/samples/ (served from `samples/`)

## Health check

```bash
curl -i http://localhost:8000/health
# HTTP/1.1 200 OK
# {"status":"ok","service":"ai",...}
```

## Extract a document

```bash
curl -X POST http://localhost:8000/extract \
  -H "Content-Type: application/json" \
  -d '{"url":"http://localhost:8000/samples/gst_certificate.pdf","doc_type":"gst_certificate"}'
```

Response:

```json
{
  "fields": { "gstin": "27AAPFU0939F1ZV", "legal_name": "Acme Precision Industries Private Limited" },
  "confidence_per_field": { "gstin": 0.9, "legal_name": 0.9 },
  "raw_text": "..."
}
```

Supported `doc_type` values: `gst_certificate`, `pan`, `udyam`,
`incorporation_certificate`, `trade_licence` (common aliases such as `pan_card`,
`trade license` and `GST certificate` are accepted).

### Pipeline

1. Download the document URL (PDF or image, max `MAX_DOCUMENT_BYTES`).
2. OCR via the configured provider (`OCR_PROVIDER`).
3. Send the OCR text to the configured LLM provider (`LLM_PROVIDER`), with the
   JSON schema for the document type in the prompt.
4. Validate the output with pydantic. If it is invalid, retry once with the
   validation error as feedback.

### Samples

`samples/` holds one PDF per document type. Regenerate them with:

```bash
python scripts/generate_samples.py
```

## Configuration

| Variable                       | Default                 | Description                                              |
| ------------------------------ | ----------------------- | -------------------------------------------------------- |
| `APP_ENV`                      | `development`           | Reported by `/health`                                    |
| `CORS_ORIGINS`                 | `http://localhost:3000` | Comma-separated allowed origins                          |
| `OCR_PROVIDER`                 | `tesseract`             | `tesseract` or `document_ai`                             |
| `TESSERACT_CMD`                | auto-detected           | Path to the Tesseract binary                             |
| `TESSERACT_LANG`               | `eng`                   | Tesseract language                                       |
| `OCR_DPI`                      | `300`                   | PDF render DPI before OCR                                |
| `DOCUMENT_AI_PROJECT_ID`       | —                       | Google Document AI project (when `OCR_PROVIDER=document_ai`) |
| `DOCUMENT_AI_LOCATION`         | `us`                    | Google Document AI location                              |
| `DOCUMENT_AI_PROCESSOR_ID`     | —                       | Google Document AI processor                             |
| `LLM_PROVIDER`                 | `extractive`            | `extractive`, `openai`, `anthropic` or `ollama`          |
| `LLM_MODEL`                    | `gpt-4o-mini`           | Model name sent to the provider                          |
| `LLM_API_KEY`                  | —                       | API key for OpenAI / Anthropic                           |
| `LLM_BASE_URL`                 | provider default        | Override API base URL                                    |
| `LLM_TIMEOUT_SECONDS`          | `60`                    | LLM request timeout                                      |
| `LLM_MAX_OUTPUT_TOKENS`        | `2048`                  | LLM output token limit                                   |
| `HTTP_TIMEOUT_SECONDS`         | `30`                    | Document download timeout                                |
| `MAX_DOCUMENT_BYTES`           | `20971520`              | Maximum downloaded document size                         |

`extractive` is a deterministic regex extractor with no external calls. It
exists so the service and samples work without an API key. Set
`LLM_PROVIDER=openai`, `anthropic` or `ollama` for real LLM extraction.

When Tesseract or the PDF renderer is not available locally, text-based PDFs
fall back to their embedded text layer. The Docker image installs Tesseract and
PyMuPDF, so real OCR runs there.

## Docker

```bash
docker build -t monorepo-ai .
docker run --rm -p 8000:8000 monorepo-ai
```

Or start it with the rest of the stack from the repository root:

```bash
make up
```

## Layout

```
app/
  main.py           FastAPI app, GET /health, POST /extract, static /samples
  config.py         env-backed settings
  schemas.py        per-doc-type pydantic schemas and output validation
  pipeline.py       download -> OCR -> LLM -> validate with one retry
  ocr/              OCR provider interface, Tesseract, Google Document AI
  llm/              LLM provider interface, extractive, OpenAI, Anthropic, Ollama
samples/            sample compliance PDFs (one per doc_type)
scripts/            sample generator
```
