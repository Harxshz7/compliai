# api

Spring Boot 3 · Java 21 · Maven.

## Requirements

- JDK 21
- Maven 3.9+ (or the `mvnw` wrapper from `mvn wrapper:wrapper`)

## Local development

```bash
cd api
mvn spring-boot:run
```

The service listens on http://localhost:8080.

## Build and run the jar

```bash
mvn clean package
java -jar target/api.jar
```

## Health check

```bash
curl -i http://localhost:8080/health
# HTTP/1.1 200
# {"status":"ok","service":"api","timestamp":"..."}
```

## Docker

```bash
docker build -t monorepo-api .
docker run --rm -p 8080:8080 monorepo-api
```

Or start it with the rest of the stack from the repository root:

```bash
make up
```

## Configuration

| Variable | Default | Description                  |
| -------- | ------- | ---------------------------- |
| `PORT`   | `8080`  | HTTP port (Spring `server.port`) |

Additional Spring settings can be supplied as `SPRING_*` environment variables,
for example `SPRING_PROFILES_ACTIVE=prod`.

## Layout

```
src/main/java/com/example/api/
  ApiApplication.java          entry point
  health/HealthController.java GET /health
src/main/resources/application.yml
```
