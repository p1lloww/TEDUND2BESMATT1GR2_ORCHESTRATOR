# Contratos das rotas internas usadas pelo orquestrador

As sagas (ORQ-02 a ORQ-05) chamam os serviços por rotas `/internal/**`, que o gateway nunca expõe (D47).
Cada chamada leva o token do usuário que iniciou a saga no cabeçalho `Authorization` (D54): a rota exige um
token válido, de qualquer perfil, e o `sub` dele é quem fez a operação (auditoria e regras de perfil, como o
RN015). Os erros seguem o `ApiError` do monólito (`status`, `error`, `message`, `path`, `timestamp`,
`fields`), que o orquestrador repassa ao front com o mesmo status.

Os clientes do orquestrador estão em `src/main/java/br/edu/ucsal/as/scea/orchestrator/client/`.

## academic-service (EST-05, pronto)

| Rota | Corpo | Resposta | Saga |
|---|---|---|---|
| `POST /internal/professors` | `{centerId, registrationNumber, fullName, email, phone}` | 201 `ProfessorResponse` (sem conta) | ORQ-02 passo |
| `DELETE /internal/professors/{id}` | — | 204; 422 se já tem histórico ou coordenação | ORQ-02 compensação |
| `PUT /internal/professors/{id}` | `{registrationNumber, fullName, email, phone}` | 200 `{professor, previousEmail}` | ORQ-03 passo |
| `PATCH /internal/professors/{id}/deactivate` | `{reason}` | 200 `ProfessorResponse` | ORQ-04 passo |
| `PATCH /internal/professors/{id}/reactivate` | — | 200 `ProfessorResponse` | ORQ-04 compensação |
| `GET /professors/{id}` (rota pública, token do admin) | — | 200 `ProfessorResponse` | ORQ-03: os dados de antes, para desfazer a edição inteira com o `PUT /internal/professors/{id}` |

## identity-service (IDA-04, pronto)

| Rota | Corpo | Resposta | Saga |
|---|---|---|---|
| `POST /internal/accounts/professors` | `{professorId, email}` | 201 `{accountId, invitationSent}`; 409 e-mail já é login | ORQ-02 passo |
| `PUT /internal/accounts/professors/{professorId}/login` | `{email}` | 204; 409; 404 sem conta | ORQ-03 passo |
| `PATCH /internal/accounts/professors/{professorId}/deactivate` | — | 204; 404 | ORQ-04 passo |

## requests-service (SOL-03, pronto)

A instalação de software (RF036) deixa de chamar o spaces direto: o orquestrador coordena os dois.

| Rota | Corpo | Resposta | Saga |
|---|---|---|---|
| `POST /internal/software-requests/{id}/install/check` | — | 200 `{requestId, computerLabId, software: [InstalledSoftware]}`, **sem alterar nada**; os mesmos erros do `install` do monólito (404, 422 se não está aprovada, 403/422 se o laboratório não é do CA do colaborador, RN015) | ORQ-05 passo 1 |
| `PATCH /internal/software-requests/{id}/installed` | — | 200 `SoftwareRequestResponse` (como o `PATCH /software-requests/{id}/install` do monólito respondia), com a solicitação **Instalada** e o log de auditoria | ORQ-05 passo 3 |

`InstalledSoftware` é o `NewInstalledSoftware` do monólito, um por item da solicitação:
`{name, downloadUrl, licenseType ("PROPRIETARY" | "FREE"), purpose, subjects: [string]}`.

## spaces-service (ESP-03, pronto)

| Rota | Corpo | Resposta | Saga |
|---|---|---|---|
| `POST /internal/spaces/{labId}/software` | `InstalledSoftware` | 201 `{softwareId}`; o mesmo `registerInstalledSoftware` do monólito (com o log) | ORQ-05 passo 2, um por software |
| `DELETE /internal/spaces/{labId}/software/{softwareId}` | — | 204 (com o log) | ORQ-05 compensação |
| `GET /internal/spaces/centers/{centerId}/active` | — | 200 `{"hasActiveSpaces": true\|false}`: o `CenterSpacesQuery.hasActiveSpaces` do monólito (D28) | usada pelo **academic** (EST-04) antes de inativar um CA; sem o spaces no ar, o academic responde 503 |

## academic-service: leituras para spaces e requests (EST-03, pronto)

A `AcademicApi` do monólito, uma rota por método, para os clientes do ESP-04 e do SOL-04. Fora das sagas: o
spaces e o requests repassam o token do usuário em nome de quem trabalham (D54). Resultado vazio é **200 com o
campo nulo**, não 404 (como no identity, IDA-04). As rotas de conta perguntam ao identity qual é o docente da
conta: sem o identity, 503.

| Rota | Corpo | Resposta | Método da `AcademicApi` |
|---|---|---|---|
| `GET /internal/centers/{centerId}/institution` | — | 200 `{institutionId}` (nulo se o CA não existe) | `findCenterInstitutionId` |
| `GET /internal/centers/{centerId}/active` | — | 200 `{active}` | `isCenterActive` |
| `GET /internal/accounts/{accountId}/center` | — | 200 `{centerId}` (nulo se a conta não tem docente ativo) | `findActiveAccountCenterId` |
| `GET /internal/accounts/{accountId}/professor` | — | 200 `{professor: ProfessorSummary}` (nulo se a conta não tem docente ativo) | `findActiveAccountProfessor` |
| `POST /internal/professors/summaries` | `{professorIds: [uuid]}` (até 200) | 200 `{professors: {"<id>": ProfessorSummary}}`; id desconhecido fica de fora | `findProfessors` |

`ProfessorSummary` = `{professorId, fullName, centerId, centerName, institutionId}`, o record de `academic/api`.

## A saga da instalação (ORQ-05, pronto)

```
PATCH /software-requests/{id}/install ──▶ orquestrador
  1. requests  POST  /internal/software-requests/{id}/install/check  ──▶ plano (laboratório + softwares)
  2. spaces    POST  /internal/spaces/{labId}/software               ──▶ um por software (guarda os ids)
  3. requests  PATCH /internal/software-requests/{id}/installed      ──▶ resposta ao front
  se o 2 ou o 3 falhar: spaces DELETE /internal/spaces/{labId}/software/{softwareId} para cada id já registrado
  (do mais novo ao mais antigo), e o erro do serviço volta ao front; se uma remoção falhar, as outras continuam
  e a resposta é 500 com quantos softwares ficaram no laboratório
```
