# SCEA — Orquestrador e ambiente do sistema

Parte da 2ª unidade do TED de Arquitetura de Software (UCSal, GR2): o SCEA (Sistema de Controle de Espaços
Acadêmicos) passa de monólito modular a microsserviços com composição por orquestração.

Este repositório reúne:

- o **orquestrador**, que coordena as operações que escrevem em mais de um serviço (ORQ-01 a ORQ-05);
- a **infraestrutura compartilhada** (`compose.yaml`): RabbitMQ e Mailpit;
- a documentação e os scripts do sistema inteiro.

> **Subir o sistema inteiro** (os 8 projetos, a infraestrutura e o front, com um comando): veja o
> [guia de execução](docs/GUIA_EXECUCAO.md).

## Arquitetura

![Diagrama C4 de contêineres do SCEA em microsserviços](docs/c4/c4-nivel2-microsservicos.png)

Diagrama C4 nível 2 (fonte e legenda em [docs/c4](docs/c4/README.md)): azul é HTTP público, vermelho tracejado é
`/internal` entre serviços, roxo são os passos das 4 sagas, laranja é a auditoria pela fila e cinza pontilhado é a
consulta ao Eureka. Resumo em texto:

```
 Angular (front da 1ª unidade) ──▶ gateway :8080
                                     ├─ operações de um serviço ──────────────▶ serviço
                                     └─ operações em vários (4 sagas) ──▶ orchestrator ──▶ serviços
 discovery :8761  ◀── todos se registram e descobrem uns aos outros pelo nome

 academic, identity, spaces, requests ──eventos de auditoria──▶ RabbitMQ ──▶ audit
 identity ──e-mail──▶ Mailpit
 cada serviço ──▶ o próprio PostgreSQL (no repositório do serviço)
```

## Repositórios

| Componente | Repositório | Porta | Banco (porta) |
|---|---|---|---|
| Service Discovery (Eureka) | [TEDUND2BESMATT1GR2_DISCOVERY](https://github.com/p1lloww/TEDUND2BESMATT1GR2_DISCOVERY) | 8761 | — |
| API Gateway | [TEDUND2BESMATT1GR2_GATEWAY](https://github.com/p1lloww/TEDUND2BESMATT1GR2_GATEWAY) | 8080 | — |
| Orquestrador | este repositório | 8090 | — |
| academic-service | [TEDUND2BESMATT1GR2_ACADEMIC](https://github.com/p1lloww/TEDUND2BESMATT1GR2_ACADEMIC) | 8081 | 5433 |
| identity-service | [TEDUND2BESMATT1GR2_IDENTITY](https://github.com/p1lloww/TEDUND2BESMATT1GR2_IDENTITY) | 8082 | 5434 |
| spaces-service | TEDUND2BESMATT1GR2_SPACES (MadureiraHenrique) | 8083 | 5435 |
| requests-service | TEDUND2BESMATT1GR2_REQUESTS (MadureiraHenrique) | 8084 | 5436 |
| audit-service | [TEDUND2BESMATT1GR2_AUDIT](https://github.com/p1lloww/TEDUND2BESMATT1GR2_AUDIT) | 8085 | 5437 |
| RabbitMQ | `compose.yaml` deste repositório | 5672, painel 15672 | — |
| Mailpit | `compose.yaml` deste repositório | SMTP 1025, caixa 8025 | — |

O PostgreSQL de cada serviço fica no repositório do serviço e sobe junto com ele (D50).

## Subir e parar o sistema inteiro

Requer Java 21, Docker e os repositórios **lado a lado** numa mesma pasta (o `TEDUND1BESMATT1GR2_FRONT` só para
o `--front`). Um comando sobe tudo, na ordem e esperando cada peça:

```bash
scripts/start.sh            # infraestrutura ──▶ discovery ──▶ audit ──▶ academic, identity (spaces, requests) ──▶ orquestrador ──▶ gateway
scripts/start.sh --build    # empacota tudo de novo antes (necessário depois de um git pull)
scripts/start.sh --front    # também o front da 1ª unidade em http://localhost:4200
scripts/status.sh           # o que está no ar: processo, health, registro no Eureka e banco de cada aplicação
scripts/stop.sh             # para tudo (aplicações saem do Eureka; bancos e filas ficam nos volumes)
scripts/prepare-demo.sh     # com o sistema no ar: contas, espaços e solicitações de exemplo (QUA-04, D44)
scripts/verify-outbox.sh    # com o sistema no ar: prova da outbox com o RabbitMQ parado (QUA-03, D48)
scripts/verify-sagas.sh     # com o sistema no ar e o prepare-demo: compensação das 4 sagas, com a falha provocada (QUA-02, D58)
```

- Cada aplicação roda o próprio `.jar` a partir da sua pasta (lê o `.env` dela; se faltar, é criado do
  `.env.example`). O banco de cada serviço sobe pelo `compose.yaml` dele, antes da aplicação.
- O **audit-service sobe antes dos outros serviços**: ele cria a fila da auditoria, então o primeiro evento das
  outbox já encontra destino. O **gateway sobe por último**: quando ele responde, tudo atrás já está no ar.
- Um serviço cujo repositório não está na pasta (ex.: `TEDUND2BESMATT1GR2_SPACES`) é pulado com um aviso.
- Uma porta ocupada por outro programa (ex.: outro projeto na 8080) faz o script parar antes de subir qualquer coisa.
- Logs em `logs/<app>.log` (e `logs/<app>.build.log` do empacotamento). Se uma aplicação não sobe, o script mostra
  as últimas linhas do log dela.

## Orquestrador (porta 8090)

Coordena as operações que escrevem em mais de um serviço como **sagas** (D46): chama cada serviço na ordem e,
se um passo falha, desfaz os anteriores (compensação). Não tem banco nem regra de negócio própria.

```
gateway ──(POST /professors etc.)──▶ orchestrator ──clientes @HttpExchange──▶ academic, identity, spaces, requests
                                        │ repassa o token de quem iniciou a saga (D54)
                                        └ erro de um serviço ──▶ o mesmo status e o mesmo JSON de erro ao front
```

| Rota pública (pelo gateway) | Perfil | Passos | Compensação |
|---|---|---|---|
| `POST /professors` (ORQ-02) | Administrador | academic cria o docente → identity cria a conta e o convite | academic remove o docente |
| `PUT /professors/{id}` (ORQ-03) | Administrador | academic edita → identity troca o login, se o e-mail mudou | academic regrava os dados de antes |
| `PATCH /professors/{id}/deactivate` (ORQ-04) | Administrador | academic inativa → identity bloqueia a conta | academic reativa o docente |
| `PATCH /software-requests/{id}/install` (ORQ-05) | Colaborador | requests confere (RN015) → spaces registra cada software → requests marca Instalada | spaces remove os softwares registrados |

Se a compensação também falha, a resposta é **500** com a mensagem do que ficou pela metade, e o log do orquestrador
diz o que corrigir à mão.

Os contratos das rotas internas que ele chama estão em [docs/CONTRATOS_INTERNOS.md](docs/CONTRATOS_INTERNOS.md). As
decisões da arquitetura (D46 a D58, além das da 1ª unidade) estão em [docs/DECISOES.md](docs/DECISOES.md).

```bash
cp .env.example .env      # uma vez; SCEA_JWT_SECRET igual ao dos outros serviços
./mvnw test
./mvnw spring-boot:run    # discovery no ar; registra-se como ORCHESTRATOR
```

## Infraestrutura compartilhada

Sobe **antes** de qualquer serviço. Requer Docker com Compose.

```bash
cp .env.example .env      # uma vez; ajuste as portas se já estiverem em uso
docker compose up -d --wait
docker compose down       # para parar (as filas duráveis ficam no volume rabbitmq-data)
```

| O quê | Endereço | Acesso |
|---|---|---|
| Painel do RabbitMQ | http://localhost:15672 | `RABBITMQ_USER` / `RABBITMQ_PASSWORD` do `.env` |
| Caixa do Mailpit | http://localhost:8025 | sem login |

Todas as portas são publicadas só em `127.0.0.1` (D33): nada fica exposto na rede.

Os serviços se conectam com:

```yaml
spring:
  rabbitmq:
    host: localhost
    port: 5672
    username: scea
    password: scea-dev
  mail:
    host: localhost
    port: 1025
```

## Portas em uso na máquina

O gateway precisa da porta **8080**, porque o proxy de desenvolvimento do front da 1ª unidade manda `/api/**`
para `localhost:8080` (D51). Se outro projeto estiver usando a 8080, pare-o antes de subir o SCEA. As portas
do RabbitMQ e do Mailpit podem ser trocadas no `.env`.
