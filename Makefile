COMPOSE_FILE := infra/docker-compose.yml
ENV_FILE     := infra/.env
COMPOSE      := docker compose -f $(COMPOSE_FILE) --env-file $(ENV_FILE)

.DEFAULT_GOAL := help

.PHONY: help up down logs env

## up     Build the images, start every service and wait for /health
up: env
	$(COMPOSE) up -d --build
	@bash infra/wait-for-health.sh

## down   Stop and remove the containers (volumes are kept)
down:
	$(COMPOSE) down --remove-orphans

## logs   Follow the logs of all services
logs:
	$(COMPOSE) logs -f --tail=100

## env    Create infra/.env from infra/.env.example when missing
env: $(ENV_FILE)

$(ENV_FILE):
	@cp infra/.env.example $(ENV_FILE)
	@echo "Created $(ENV_FILE) from infra/.env.example"

help:
	@echo "Targets:"
	@echo "  make up    Build images, start all services and wait for /health"
	@echo "  make down  Stop and remove containers"
	@echo "  make logs  Follow logs from all services"
