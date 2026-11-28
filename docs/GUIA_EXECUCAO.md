# Guia de execução do sistema completo

Como subir o SCEA da 2ª unidade numa máquina nova, a partir de uma pasta vazia: os 8 projetos (5 microsserviços,
gateway, discovery e orquestrador), a infraestrutura (RabbitMQ e Mailpit) e o front da 1ª unidade.

```
pasta vazia ──git clone × 9──▶ repositórios lado a lado
   ──▶ scripts/start.sh --front
         infraestrutura ──▶ discovery ──▶ audit ──▶ academic, identity, spaces, requests ──▶ orquestrador ──▶ gateway ──▶ front
   ──▶ scripts/status.sh (8 aplicações UP) ──▶ http://localhost:4200
```

## 1. Pré-requisitos

| Ferramenta | Versão | Para quê |
|---|---|---|
| Java (JDK) | 21 ou mais novo | os 8 projetos Spring Boot (cada um traz o `mvnw`; não precisa instalar o Maven) |
| Docker com Compose | Compose v2 (`docker compose`) | RabbitMQ, Mailpit e um PostgreSQL por serviço |
| Node.js e npm | 20 ou mais novo | só para o front da 1ª unidade (`--front`) |
| Git | qualquer | clonar os repositórios |

Portas que precisam estar livres (todas publicadas só em `127.0.0.1`, D33):

| Porta | O quê |
|---|---|
| 4200 | front (ng serve) |
| 8080 | API Gateway (D51: o proxy do front aponta para ela) |
| 8081 a 8085 | academic, identity, spaces, requests, audit |
| 8090 | orquestrador |
| 8761 | Service Discovery (Eureka) |
| 5433 a 5437 | PostgreSQL de academic, identity, spaces, requests, audit |
| 5672 e 15672 | RabbitMQ e o painel dele |
| 1025 e 8025 | Mailpit (SMTP e caixa web) |

## 2. Clonar os repositórios lado a lado

Os scripts procuram os repositórios **na mesma pasta** que o ORCHESTRATOR, com estes nomes:

```bash
mkdir scea && cd scea
git clone https://github.com/p1lloww/TEDUND2BESMATT1GR2_ORCHESTRATOR.git
git clone https://github.com/p1lloww/TEDUND2BESMATT1GR2_DISCOVERY.git
git clone https://github.com/p1lloww/TEDUND2BESMATT1GR2_GATEWAY.git
git clone https://github.com/p1lloww/TEDUND2BESMATT1GR2_ACADEMIC.git
git clone https://github.com/p1lloww/TEDUND2BESMATT1GR2_IDENTITY.git
git clone https://github.com/p1lloww/TEDUND2BESMATT1GR2_AUDIT.git
git clone https://github.com/MadureiraHenrique/TEDUND2BESMATT1GR2_SPACES.git
git clone https://github.com/MadureiraHenrique/TEDUND2BESMATT1GR2_REQUESTS.git
# Front da 1ª unidade (repositório arquivado: só leitura). O nome da pasta precisa ser este:
git clone https://github.com/p1lloww/TEDUND1BESMATT1GR2_FRONT.git
```

Os repositórios são privados: é preciso ter acesso a eles. Quem trabalha num **fork** clona o fork, mas mantém o
nome da pasta (ex.: `git clone https://github.com/<você>/<fork-do-front>.git TEDUND1BESMATT1GR2_FRONT`). Outra
pasta para o front pode ser indicada com `FRONT_DIR=/caminho/do/front`.

## 3. Subir, conferir e parar

```bash
cd TEDUND2BESMATT1GR2_ORCHESTRATOR
scripts/start.sh --build --front   # a 1ª vez: empacota os 8 projetos e instala o front (alguns minutos)
scripts/status.sh                  # tabela com processo, health, registro no Eureka e banco de cada aplicação
scripts/stop.sh                    # para tudo; bancos e filas ficam nos volumes do Docker
```

- Sem `--build`, o `start.sh` usa o `.jar` que já existe (~1 minuto). Use `--build` depois de um `git pull`.
- Sem `--front`, sobe só o back-end; o sistema responde em http://localhost:8080 (Swagger em cada serviço).
- Cada `.env` que faltar é criado a partir do `.env.example` do repositório, com valores de desenvolvimento que já
  funcionam juntos. Não é preciso editar nada para subir.
- Logs em `TEDUND2BESMATT1GR2_ORCHESTRATOR/logs/<aplicação>.log`. Se algo não sobe, o script para e mostra as últimas
  linhas do log.

O sistema está pronto quando o `status.sh` mostra as 8 aplicações com `HEALTH UP` (e `EUREKA UP`, menos o próprio
discovery).

## 4. Primeiro acesso

1. Abrir http://localhost:4200 e entrar com o **administrador inicial**, criado pelo identity na primeira subida a
   partir do `.env` dele: `SCEA_ADMIN_EMAIL` / `SCEA_ADMIN_PASSWORD` (no `.env.example`: `admin@scea.local` /
   `change-this-admin-password`). Essa senha só vale na **primeira** subida: o banco do identity fica no volume
   `scea-identity_identity-db`, e uma senha trocada depois continua valendo nas próximas subidas.
2. Cadastrar a instituição, o centro acadêmico e os docentes (Estrutura). Cada docente recebe o **convite por
   e-mail**: abrir a caixa do Mailpit (http://localhost:8025), clicar no link e definir a senha.
3. Atribuir o perfil Colaborador na página do docente. Colaborador cadastra espaços e analisa as solicitações;
   Usuário reserva espaços e pede software.

Para não cadastrar tudo à mão, `scripts/prepare-demo.sh` cria pelo gateway as contas de exemplo (um colaborador e um
usuário, com a senha definida pelo convite), os espaços e solicitações pendentes (QUA-04, D44). Se a senha do
administrador foi trocada, informe-a: `SCEA_ADMIN_PASSWORD=<senha> scripts/prepare-demo.sh`. O roteiro completo da
demonstração está em [ROTEIRO_APRESENTACAO.md](ROTEIRO_APRESENTACAO.md).

## 5. Painéis

| Painel | Endereço | Usuário | Senha |
|---|---|---|---|
| Front (SCEA) | http://localhost:4200 | `admin@scea.local` | `SCEA_ADMIN_PASSWORD` do `.env` do identity (`change-this-admin-password`) |
| Eureka (Service Discovery) | http://localhost:8761 | sem login | — |
| RabbitMQ | http://localhost:15672 | `scea` (`RABBITMQ_USER`) | `RABBITMQ_PASSWORD` do `.env` do ORCHESTRATOR (`scea-dev`) |
| Mailpit (e-mails) | http://localhost:8025 | sem login | — |
| Swagger de cada serviço | http://localhost:808X/swagger-ui.html (8081 a 8085, 8090) | token do login (botão *Authorize*) | — |

No RabbitMQ, a aba *Queues* mostra `audit.events` (eventos de auditoria) e `audit.events.dlq` (eventos que não
puderam ser gravados).

## 6. Variáveis de ambiente

Cada repositório tem um `.env.example`; o `.env` é criado a partir dele e fica fora do Git. Os valores de
desenvolvimento já combinam entre si.

| Variável | Onde | Regra |
|---|---|---|
| `SCEA_JWT_SECRET` | gateway, orquestrador e os 5 serviços | **igual em todos** (pelo menos 32 bytes): o identity assina o token e os outros conferem. Diferente = 401 em tudo |
| `EUREKA_URL` | todos menos o discovery | endereço do discovery (`http://localhost:8761/eureka`) |
| `PORT` | todos | porta da aplicação; mudar só se estiver ocupada (o `status.sh` usa as portas padrão) |
| `DB_USER`, `DB_PASSWORD`, `DB_PORT`, `DB_HOST` | os 5 serviços | PostgreSQL próprio de cada um (D50), criado pelo `compose.yaml` do serviço |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | ORCHESTRATOR (compose) e os 5 serviços | **iguais** aos do `.env` do ORCHESTRATOR, que cria o RabbitMQ |
| `RABBITMQ_UI_PORT`, `MAILPIT_SMTP_PORT`, `MAILPIT_UI_PORT` | ORCHESTRATOR | portas da infraestrutura |
| `SCEA_ADMIN_EMAIL`, `SCEA_ADMIN_PASSWORD` | identity | administrador criado na primeira subida (senha de 8 a 72 caracteres, D31) |
| `SMTP_HOST`, `SMTP_PORT` (e `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_AUTH`, `SMTP_STARTTLS`) | identity | servidor de e-mail; em desenvolvimento, o Mailpit (`localhost:1025`, sem autenticação) |
| `SCEA_FRONT_URL` | identity | endereço do front nos links dos e-mails (padrão `http://localhost:4200`) |
| `SCEA_FRONT_ORIGIN` | gateway | origem liberada no CORS (padrão `http://localhost:4200`) |
| `SCEA_CLIENTS_TIMEOUT` | academic, spaces, requests, orquestrador | tempo máximo de cada chamada a outro serviço (padrão 5 s); passou disso, 503 |

## 7. Rodar um projeto sozinho

Para desenvolver um projeto sem os scripts (o discovery e, para auditoria e e-mail, o compose do ORCHESTRATOR
precisam estar no ar):

```bash
cd TEDUND2BESMATT1GR2_ORCHESTRATOR && docker compose up -d --wait   # RabbitMQ e Mailpit
cd ../TEDUND2BESMATT1GR2_DISCOVERY && ./mvnw spring-boot:run        # em outro terminal
cd ../TEDUND2BESMATT1GR2_ACADEMIC && cp .env.example .env && ./mvnw spring-boot:run
```

Rodando com `./mvnw spring-boot:run`, o próprio Spring Boot sobe o PostgreSQL do `compose.yaml` do serviço. Os
testes (`./mvnw test`) usam bancos descartáveis (Testcontainers) e só precisam do Docker.

## 8. Problemas comuns

| Sintoma | Causa e solução |
|---|---|
| `Portas ocupadas por outro programa: 8080` | outro projeto na porta; `ss -ltnp 'sport = :8080'` mostra qual. Pare-o ou rode `scripts/stop.sh` |
| `permission denied: ./mvnw` (rodando um projeto sozinho) | o arquivo veio sem permissão de execução: `chmod +x mvnw` ou `sh ./mvnw ...` (o `start.sh` já usa `sh ./mvnw`) |
| `o compose da infraestrutura não subiu` | Docker parado: `sudo systemctl start docker` (Linux) ou abrir o Docker Desktop |
| Login dá 401 em tudo | `SCEA_JWT_SECRET` diferente entre os `.env` |
| Tela mostra "serviço indisponível" (503) | um serviço caiu ou ainda está subindo: `scripts/status.sh` e o log dele |
| Login responde 503 | o identity está fora: o gateway não consegue conferir o token |
| Convite não chega | conferir o Mailpit (8025) e o `SMTP_*` do identity |
| Front não sobe | `logs/front.log`; na 1ª vez o `npm ci` leva alguns minutos (`logs/front.build.log`) |
