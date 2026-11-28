#!/usr/bin/env bash
# Starts the whole SCEA in order (INF-05):
#   infrastructure (RabbitMQ, Mailpit) ──▶ discovery ──▶ audit ──▶ academic, identity (spaces, requests) ──▶
#   orchestrator ──▶ gateway, waiting for each one (health and Eureka) before the next. Logs in logs/<app>.log.
#
# Usage: scripts/start.sh [--build] [--front]
#   --build   packages every application again (./mvnw package) even if its .jar exists
#   --front   also starts the front-end of the 1st unit on http://localhost:4200 (ng serve)
set -u
source "$(dirname "$0")/lib.sh"

BUILD=false; FRONT=false
for arg in "$@"; do
  case "$arg" in
    --build) BUILD=true ;;
    --front) FRONT=true ;;
    -h|--help) sed -n '2,9p' "$0"; exit 0 ;;
    *) echo "Unknown option: $arg (see --help)"; exit 2 ;;
  esac
done
mkdir -p "$LOGS"

# ---------------------------------------------------------------- 0. ports
info "Conferindo as portas"
busy=()
for entry in "${APPS[@]}"; do
  name=$(field "$entry" 1); port=$(field "$entry" 3)
  if port_in_use "$port" && ! pid_alive "$name"; then busy+=("$port ($name)"); fi
done
[ "$FRONT" = true ] && port_in_use 4200 && ! pid_alive front && busy+=("4200 (front)")
for port in "${INFRA_PORTS[@]}"; do
  if port_in_use "$port" && [ -z "$(scea_container_on "$port")" ]; then busy+=("$port (RabbitMQ/Mailpit)"); fi
done
if [ ${#busy[@]} -gt 0 ]; then
  fail "Portas ocupadas por outro programa: ${busy[*]}"
  echo "    Pare o que está usando (ex.: outro projeto na 8080: ss -ltnp 'sport = :8080') ou rode scripts/stop.sh."
  exit 1
fi
ok "livres"

# ---------------------------------------------------------------- 1. infrastructure
info "Infraestrutura (RabbitMQ e Mailpit)"
[ -f "$ORCHESTRATOR_DIR/.env" ] || { cp "$ORCHESTRATOR_DIR/.env.example" "$ORCHESTRATOR_DIR/.env"; warn ".env criado a partir do .env.example"; }
(cd "$ORCHESTRATOR_DIR" && docker compose up -d --wait --quiet-pull >"$LOGS/infra.log" 2>&1) \
  || { fail "o compose da infraestrutura não subiu (logs/infra.log)"; exit 1; }
ok "RabbitMQ e Mailpit no ar"

# ---------------------------------------------------------------- 2..7. applications
start_app() {
  local entry="$1" name repo port db dir jar
  name=$(field "$entry" 1); repo=$(field "$entry" 2); port=$(field "$entry" 3); db=$(field "$entry" 4)
  dir=$(repo_dir "$repo")
  if [ ! -d "$dir" ]; then warn "$name: repositório $(basename "$dir") não encontrado, pulando"; return 0; fi
  if pid_alive "$name" && health_up "$port"; then ok "$name já estava no ar (:$port)"; return 0; fi

  if [ ! -f "$dir/.env" ] && [ -f "$dir/.env.example" ]; then
    cp "$dir/.env.example" "$dir/.env"; warn "$name: .env criado a partir do .env.example"
  fi
  jar=$(ls "$dir"/target/*-SNAPSHOT.jar 2>/dev/null | head -1)
  if [ "$BUILD" = true ] || [ -z "$jar" ]; then
    echo "  … empacotando $name"
    # "sh ./mvnw": works even when the wrapper came from Git without the execute permission.
    (cd "$dir" && sh ./mvnw -q -DskipTests package >"$LOGS/$name.build.log" 2>&1) \
      || { fail "$name não compilou (logs/$name.build.log)"; return 1; }
    jar=$(ls "$dir"/target/*-SNAPSHOT.jar | head -1)
  fi
  # Its own PostgreSQL: the .jar does not carry spring-boot-docker-compose, so the script starts it (D50).
  if [ "$db" != "-" ]; then
    (cd "$dir" && docker compose up -d --wait --quiet-pull >>"$LOGS/$name.log" 2>&1) \
      || { fail "$name: o banco (porta $db) não subiu (logs/$name.log)"; return 1; }
  fi
  # From its own directory, so it reads its .env (spring.config.import). The "&" applies only to the java command,
  # so the pid saved is the one of the JVM, which stop.sh stops gracefully.
  (cd "$dir" || exit 1; nohup java -jar "$jar" >>"$LOGS/$name.log" 2>&1 & echo $! >"$LOGS/$name.pid")
  local waited=0
  until health_up "$port" && { [ "$name" = discovery ] || [ "$(eureka_status "$name")" = UP ]; }; do
    if ! pid_alive "$name"; then fail "$name parou ao subir. Últimas linhas de logs/$name.log:"; tail -15 "$LOGS/$name.log"; return 1; fi
    if [ "$waited" -ge "$WAIT_SECONDS" ]; then fail "$name não ficou pronto em ${WAIT_SECONDS}s (logs/$name.log)"; return 1; fi
    sleep 2; waited=$((waited + 2))
  done
  ok "$name no ar (:$port$([ "$db" != "-" ] && echo ", banco :$db")) em ${waited}s"
}

info "Aplicações"
for entry in "${APPS[@]}"; do
  start_app "$entry" || { echo; fail "Parando: corrija o erro acima e rode scripts/stop.sh antes de tentar de novo."; exit 1; }
done

# ---------------------------------------------------------------- front-end (optional)
if [ "$FRONT" = true ]; then
  info "Front-end da 1ª unidade"
  if [ ! -d "$FRONT_DIR" ]; then
    warn "front não encontrado em $FRONT_DIR (defina FRONT_DIR)"
  elif pid_alive front; then
    ok "front já estava no ar (:4200)"
  else
    (cd "$FRONT_DIR" || exit 1
     [ -d node_modules ] || npm ci >"$LOGS/front.build.log" 2>&1
     nohup npx ng serve --port 4200 >"$LOGS/front.log" 2>&1 & echo $! >"$LOGS/front.pid")
    waited=0
    until curl -sf -m 3 -o /dev/null http://localhost:4200; do
      [ "$waited" -ge "$WAIT_SECONDS" ] && { fail "o front não subiu em ${WAIT_SECONDS}s (logs/front.log)"; break; }
      sleep 2; waited=$((waited + 2))
    done
    curl -sf -m 3 -o /dev/null http://localhost:4200 && ok "front no ar (:4200) em ${waited}s"
  fi
fi

echo
"$(dirname "$0")/status.sh"
