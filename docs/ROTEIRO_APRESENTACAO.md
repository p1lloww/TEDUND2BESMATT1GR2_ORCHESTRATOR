# Roteiro da apresentação (2ª unidade)

Do monólito modular da 1ª unidade a microsserviços com **composição por orquestração**. A apresentação usa o
**front da 1ª unidade sem nenhuma mudança**, apontando para o API Gateway (FRO-01). Cada aluno explica os
microsserviços que construiu, nos repositórios da própria conta.

Duração prevista: **~20 minutos** de demonstração, mais as perguntas.

## Quem explica o quê

| Projeto | Repositório | Quem explica | Parte do roteiro |
|---|---|---|---|
| Service Discovery (Eureka) | `p1lloww/TEDUND2BESMATT1GR2_DISCOVERY` | Robson | 2 |
| API Gateway | `p1lloww/TEDUND2BESMATT1GR2_GATEWAY` | Robson | 3 |
| Orquestrador (4 sagas) | `p1lloww/TEDUND2BESMATT1GR2_ORCHESTRATOR` | Robson | 4 e 6 |
| academic-service | `p1lloww/TEDUND2BESMATT1GR2_ACADEMIC` | Robson | 4 |
| identity-service | `p1lloww/TEDUND2BESMATT1GR2_IDENTITY` | Robson | 3 e 4 |
| audit-service | `p1lloww/TEDUND2BESMATT1GR2_AUDIT` | Robson | 7 |
| spaces-service | `MadureiraHenrique/TEDUND2BESMATT1GR2_SPACES` | Henrique | 5 e 6 |
| requests-service | `MadureiraHenrique/TEDUND2BESMATT1GR2_REQUESTS` | Henrique | 5 e 6 |

## 0. Antes de começar (5 minutos antes)

```bash
cd TEDUND2BESMATT1GR2_ORCHESTRATOR
scripts/start.sh --build --front   # ~2 min com build; sem --build, ~1 min
scripts/status.sh                  # as 8 aplicações com HEALTH UP e EUREKA UP
SCEA_ADMIN_PASSWORD=<senha atual do admin> scripts/prepare-demo.sh   # contas, espaços e solicitações de exemplo (QUA-04)
```

Use `DEMO_DATE=<dia da apresentação>` se ela não for amanhã: as reservas de exemplo são para essa data.

Abas abertas no navegador, nesta ordem:

| Aba | Endereço | Para quê |
|---|---|---|
| Front | http://localhost:4200 | toda a demonstração |
| Eureka | http://localhost:8761 | parte 2 |
| Mailpit | http://localhost:8025 | convite da parte 4 |
| RabbitMQ | http://localhost:15672 (usuário `scea`, senha do `.env`) | parte 7, aba *Queues* → `audit.events` |
| Diagrama C4 | `docs/c4/c4-nivel2-microsservicos.png` | parte 1 |

Num terminal à vista, o log das sagas:

```bash
tail -f logs/orchestrator.log | grep --line-buffered saga
```

Contas criadas pelo `scripts/prepare-demo.sh` (D44), no CA **CCET** da **UCSAL**, com a senha de demonstração
(`DEMO_PASSWORD`, padrão `Demo@2026`):

| Conta | Perfis | O que já tem |
|---|---|---|
| `admin@scea.local` | Administrador | senha do `.env` do identity (ou a trocada depois) |
| **Ana Paula Ribeiro** (`ana.ribeiro@demo.scea.local`) | Colaborador + Usuário | os espaços LAB-INF1 (laboratório, com 3 softwares), SALA-101 e AUD-CCET |
| **Bruno Carvalho Santos** (`bruno.santos@demo.scea.local`) | Usuário | na data de uso: LAB-INF1 08:00–10:00 aprovada; LAB-INF1 09:00–11:00 e SALA-101 19:00–21:00 pendentes; PostgreSQL para o LAB-INF1 pendente |

## 1. Abertura: a arquitetura (Robson, 2 min)

Mostrar o diagrama C4 (`docs/c4`).

> "Pegamos o monólito modular da 1ª unidade e transformamos cada módulo num microsserviço com o próprio banco
> PostgreSQL: academic, identity, spaces, requests e audit. Na frente fica o API Gateway, a única porta do front; o
> Service Discovery registra todos; e as operações que escrevem em mais de um serviço passam por um **orquestrador**
> separado do gateway (D46), que executa cada uma como uma **saga**: chama os serviços na ordem e, se um passo falha,
> desfaz os anteriores. A auditoria não é chamada direto: cada serviço grava o evento numa outbox na mesma transação e
> publica no RabbitMQ (D48)."

Pontos para citar: alta coesão (um serviço por módulo de negócio, as mesmas fronteiras que o ArchUnit garantia no
monólito) e baixo acoplamento (leituras por rotas `/internal` com contratos em `docs/CONTRATOS_INTERNOS.md`,
escritas em dois serviços só pelo orquestrador).

## 2. Service Discovery (Robson, 1 min)

Aba do **Eureka**: as 7 aplicações registradas (`GATEWAY`, `ORCHESTRATOR`, `ACADEMIC-SERVICE`, `IDENTITY-SERVICE`,
`SPACES-SERVICE`, `REQUESTS-SERVICE`, `AUDIT-SERVICE`).

> "Ninguém conhece o endereço de ninguém: cada aplicação se registra pelo nome ao subir e pergunta ao Eureka onde
> está a outra. O gateway roteia para `lb://academic-service`, por exemplo. Heartbeat de 5 s: se um serviço cai, sai
> da lista em ~10 s."

Opcional: `scripts/status.sh` mostra a coluna EUREKA de cada um.

## 3. Gateway e login (Robson, 2 min)

1. No front, entrar como **administrador**. O front é o da 1ª unidade, sem commit: o proxy dele já apontava para a 8080.
2. Explicar o caminho: `front :4200 ──/api──▶ gateway :8080 ──▶ serviço pelo nome no Eureka`.
3. O gateway confere o token antes de encaminhar (INF-03): assinatura, emissor, expiração **e se a sessão ainda vale**
   no identity. Demonstração: clicar em **Sair** e tentar repetir uma requisição com o token antigo → 401.
4. As rotas `/internal/**` (entre serviços) **não passam pelo gateway**: `curl -i localhost:8080/internal/centers/x/active` → 404.

## 4. As sagas de docente (Robson, 5 min)

Com o terminal do log das sagas à vista.

**ORQ-02: cadastro (caminho feliz)**
1. Estrutura → Docentes → **Cadastrar docente** no CCET, com um e-mail novo.
2. Log: `1/2 academic: docente cadastrado` → `2/2 identity: conta criada e convite enviado`.
3. Aba do **Mailpit**: o convite chegou; abrir o link e definir a senha (a tela é a da 1ª unidade).

> "O docente fica no academic e a conta de acesso no identity, cada um no seu banco. Não existe transação entre os
> dois: o orquestrador faz um passo de cada vez."

**ORQ-02: compensação (o momento mais importante)**
1. Cadastrar outro docente com o e-mail **`admin@scea.local`** (que já é o login do administrador).
2. A tela mostra **"Este e-mail já é o login de outra conta."** (409 do identity, repassado ao front).
3. Log: `1/2 academic: docente cadastrado` → `2/2 identity falhou (409): compensando o passo 1` →
   `compensação: docente removido; nada ficou pela metade`.
4. Buscar o nome na lista de docentes: não existe.

> "O academic chegou a gravar o docente. Quando o identity recusou a conta, o orquestrador executou a ação de
> compensação, que remove o docente. Para o usuário, é como se nada tivesse acontecido. A compensação também é
> auditada (D55)."

**ORQ-03: compensação da edição** — abrir o docente do caminho feliz → Editar → trocar o **nome** e pôr o e-mail
**`admin@scea.local`**.
1. A tela mostra o mesmo 409 embaixo do campo de e-mail.
2. Log: `1/2 academic: docente atualizado` → `2/2 identity falhou (409): compensando o passo 1` →
   `compensação: docente … voltou aos dados de antes; nada ficou pela metade`.
3. Recarregar o detalhe: o **nome de antes** também voltou, não só o e-mail (D55).

**ORQ-04: compensação da inativação** — precisa de um docente **sem conta de acesso** (o estado que sobra quando a
compensação do cadastro falha), que só se cria direto no academic; fica para o `verify-sagas.sh` (abaixo). Explicar
pelo log: `1/2 academic: docente inativado` → `2/2 identity falhou (identity-service answered 404)` →
`compensação: docente … reativado`, e o histórico ganha "Inativação desfeita…" em vez de perder a inativação.

Se perguntarem "e se o identity cair?": a inativação responde 503 e **nada muda**, mas sem compensação, porque o
próprio academic já pergunta ao identity o id da conta para montar a resposta do passo 1 (EST-04) e desfaz a
transação.

**As 4 compensações de uma vez:** `scripts/verify-sagas.sh` (QUA-02), de preferência **antes** da apresentação ou
no fim, porque ele reinicia o orquestrador por alguns segundos:

```bash
SCEA_ADMIN_PASSWORD=<senha atual do admin> scripts/verify-sagas.sh
```

| Saga | Falha provocada | Compensação no log | Estado conferido nos dois serviços |
|---|---|---|---|
| Cadastro (ORQ-02) | e-mail já é o login do admin → identity 409 | `docente … removido` | academic sem o docente · identity sem conta nova · audit `CREATE UPDATE` |
| Edição (ORQ-03) | nome novo + e-mail do admin → identity 409 | `voltou aos dados de antes` | academic com nome e e-mail de antes · login da conta igual · audit `CREATE UPDATE UPDATE` |
| Inativação (ORQ-04) | docente cadastrado só no academic, **sem conta** → identity 404 | `docente … reativado` | academic ACTIVE com "Inativação desfeita…" · identity ainda sem conta · audit `CREATE DEACTIVATE UPDATE` |
| Instalação (ORQ-05) | orquestrador com `scea.demo.fail-step=installation.mark-installed` (D58) → passo 3 responde 503 | `compensando 2 software(s)` → `2 software(s) removido(s)` | requests com a solicitação APPROVED · spaces sem os 2 softwares no LAB-INF1 |

No fim ele desfaz o que criou: a solicitação do teste é instalada normalmente (prova de que o sistema voltou), os
softwares saem do laboratório e os docentes de teste são inativados.

## 5. Espaços e solicitações (Henrique, 5 min)

1. Entrar como **Ana** (colaboradora): menu Espaços e Solicitações. Abrir o **LAB-INF1** (inventário de software,
   tipo de computador) e mostrar o cadastro de espaço.
2. Entrar como **Bruno** (usuário, outra janela anônima): Solicitações → **Espaços** (catálogo da IES dele, com o
   período 08:00–10:00 do LAB-INF1 ocupado, RF029) → **Reservas** (as três de exemplo).
3. Voltar à Ana: **Analisar reservas** → aprovar a da SALA-101; a do LAB-INF1 09:00–11:00 se sobrepõe à aprovada
   (RN019) e é recusada ao aprovar.

Pontos para o Henrique explicar no código dele:
- o módulo migrado do monólito (mesmas regras e testes), com o banco próprio (portas 5435 e 5436);
- as rotas `/internal` que ele expõe (`InternalSpacesController`, `InternalRequestsController`) e os clientes HTTP
  que consomem o academic (`academic/client`), com o token do usuário repassado (D54) e **503** se o outro serviço cai;
- por que a restrição "colaborador só mexe no próprio CA" (RN015) continua dentro do serviço.

## 6. Saga da instalação de software (Henrique e Robson, 2 min)

1. Ana → **Analisar software** → aprovar o PostgreSQL pedido pelo Bruno → **Concluir instalação**.
2. Log: `1/3 requests: pode ser instalada` → `2/3 spaces: software registrado` → `3/3 requests: Instalada`.
3. Abrir o LAB-INF1: o PostgreSQL está no inventário.

> Henrique: "No monólito, marcar Instalada e registrar o software no laboratório era uma transação só. Agora a
> solicitação está no requests e o inventário no spaces; por isso o requests separou a instalação em dois passos:
> conferir e marcar."
>
> Robson: "O orquestrador chama os dois na ordem; se marcar Instalada falhar, ele remove os softwares que já
> registrou no laboratório."

Nenhuma ação do usuário faz o passo 3 falhar (o requests confere as mesmas regras no passo 1); por isso a
compensação da instalação é mostrada pelo `verify-sagas.sh`, com a falha provocada da D58 (tabela da parte 4).

## 7. Auditoria com outbox e RabbitMQ (Robson, 3 min)

1. Aba do **RabbitMQ** → *Queues*: `audit.events` (consumida pelo audit-service) e `audit.events.dlq` (eventos que
   não puderam ser gravados).
2. Front como administrador → **Auditoria**: os eventos das partes anteriores, vindos de academic, identity, spaces e
   requests.
3. **Demonstração da outbox** (QUA-03): no terminal do ORCHESTRATOR,
   ```bash
   docker compose stop rabbitmq
   ```
   Fazer uma operação no front (ex.: editar o telefone de um docente): **funciona normalmente**. O evento espera no
   banco do serviço:
   ```bash
   docker exec scea-academic-postgres-1 sh -c 'psql -U $POSTGRES_USER -d $POSTGRES_DB -c "select routing_key, created_at, sent_at from scea.audit_outbox order by created_at desc limit 3"'
   ```
   (`sent_at` vazio). Então `docker compose start rabbitmq`: em poucos segundos `sent_at` é preenchido e o evento
   aparece na tela de Auditoria.

Sem tempo para a versão manual, `scripts/verify-outbox.sh` faz a mesma prova sozinho e mostra cada conferência:
operação com o RabbitMQ parado (201), evento esperando na outbox, log no audit depois de religar, uma vez só.

> "O evento de auditoria é gravado na mesma transação da operação (D08); um agendador publica no RabbitMQ e só marca
> como enviado quando o RabbitMQ confirma. Com o RabbitMQ fora do ar, nada se perde e o sistema não para."

## 8. Encerramento (1 min)

> "Todas as funcionalidades da 1ª unidade continuam funcionando, agora distribuídas: 5 microsserviços com banco
> próprio, gateway, discovery e orquestrador. O mesmo front, sem nenhuma linha alterada."

## Perguntas prováveis

| Pergunta | Resposta curta | Onde está |
|---|---|---|
| Por que o orquestrador não é o gateway? | O gateway só roteia e confere o token; misturar coordenação de negócio nele o tornaria um ponto com regra. O enunciado permite os dois; separamos (D46). | `docs/DECISOES.md` D46 |
| Por que leituras entre serviços são diretas, sem o orquestrador? | Leitura não deixa nada pela metade: não precisa de saga. Só escritas em dois serviços passam pelo orquestrador (D47). | D47, `CONTRATOS_INTERNOS.md` |
| E se a compensação falhar? | É o limite de toda saga: a resposta é 500 com a mensagem do que ficou pela metade, e o log diz o que corrigir à mão. | `SagaIncompleteException` |
| Como um serviço sabe quem é o usuário? | O token do login é repassado em cada chamada interna (D54); cada serviço confere a assinatura. | D49, D54 |
| Por que o RabbitMQ não aparece no Eureka? | Não é uma aplicação Spring; os serviços o encontram pelo endereço da infraestrutura. | D48 |
| O que acontece se um serviço cai? | Quem depende dele responde 503 com o nome do serviço, nunca uma resposta inventada; o Eureka o tira da lista. | `ServiceCallInterceptor` dos clientes (ORQ-01, EST-04, ESP-04, SOL-04) |
| Os bancos são separados mesmo? | Sim, um PostgreSQL por serviço, cada um no `compose.yaml` do próprio repositório (portas 5433 a 5437). | D50 |

## Se algo der errado durante a apresentação

| Sintoma | O que fazer |
|---|---|
| Tela mostra "serviço indisponível" (503) | `scripts/status.sh`: o serviço com HEALTH ou EUREKA fora; ver `logs/<serviço>.log` |
| Login responde 503 | o identity caiu: o gateway não consegue conferir o token |
| Convite não chega | aba do Mailpit; o identity é o único que manda e-mail |
| Porta ocupada ao subir | `scripts/stop.sh` e subir de novo; o script mostra quem está na porta |
