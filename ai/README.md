# ai

FastAPI · Python 3.12.

## Requirements

- Python 3.12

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

## Health check

```bash
curl -i http://localhost:8000/health
# HTTP/1.1 200 OK
# {"status":"ok","service":"ai",...}
```

## Docker

```bash
docker build -t monorepo-ai .
docker run --rm -p 8000:8000 monorepo-ai
```

Or start it with the rest of the stack from the repository root:

```bash
make up
```

## Configuration

| Variable       | Default                 | Description                        |
| -------------- | ----------------------- | ---------------------------------- |
| `APP_ENV`      | `development`           | Reported by `/health`              |
| `CORS_ORIGINS` | `http://localhost:3000` | Comma-separated allowed origins    |

## Layout

```
app/
  main.py     FastAPI app, GET / and GET /health
  config.py   env-backed settings
```
