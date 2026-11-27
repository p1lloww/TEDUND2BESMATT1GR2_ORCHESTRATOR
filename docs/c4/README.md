# Modelo C4 do SCEA — 2ª unidade (microsserviços)

Diagrama de contêineres (nível 2) da arquitetura em microsserviços, em PlantUML com a biblioteca C4-PlantUML que já
vem no PlantUML (`!include <C4/...>`, funciona offline). Os diagramas da 1ª unidade (níveis 1 a 3 do monólito) ficam
no repositório arquivado `TEDUND1BESMATT1GR2_BACK`, em `docs/c4`.

| Arquivo | Nível | Card |
|---|---|---|
| `c4-nivel2-microsservicos.puml` | 2 — Contêineres | DOC-02 |
| `c4-comum.puml` | Configuração comum (legenda em português, tags, notas), a da 1ª unidade mais os tipos de ligação da 2ª | — |

Cada `.puml` tem ao lado o `.png` e o `.svg` gerados. Ao alterar a fonte, gere as imagens de novo e versione as três juntas.

## Como ler as setas

| Estilo | Significa |
|---|---|
| azul, cheia | HTTP público: o front chama o gateway, e o gateway repassa ao serviço (ou ao orquestrador) |
| vermelha, tracejada | HTTP interno `/internal/**`: só entre serviços, nunca exposto pelo gateway (D47, D54) |
| roxa, grossa | passo de uma das 4 sagas do orquestrador, com a compensação (D46, D53) |
| laranja | mensagem AMQP: a outbox de cada serviço publica a auditoria, que o audit-service consome (D48) |
| cinza, pontilhada | consulta ao Eureka por quem procura outro serviço pelo nome; todas as aplicações se registram (nota) |
| preta | banco de cada serviço (JDBC) e e-mail (SMTP) |

Os serviços em cinza (spaces e requests) são do Henrique e não tinham sido entregues em 27/11/2026; os contratos que
eles devem seguir estão em `../CONTRATOS_INTERNOS.md`.

## Como gerar as imagens

Precisa de Java 17+ e do `plantuml.jar` ([download](https://github.com/plantuml/plantuml/releases/latest), ou o
artefato `net.sourceforge.plantuml:plantuml` do Maven Central). Não precisa do Graphviz: o `c4-comum.puml` usa o
layout embutido (`smetana`).

```bash
cd docs/c4
java -jar plantuml.jar -charset UTF-8 -tpng c4-nivel2-microsservicos.puml
java -jar plantuml.jar -charset UTF-8 -tsvg c4-nivel2-microsservicos.puml
```

Também funciona pela extensão PlantUML do VS Code ou do IntelliJ.

## Fontes

`../DECISOES.md` (D46 a D57), `../CONTRATOS_INTERNOS.md` e o código dos repositórios `TEDUND2BESMATT1GR2_*` (portas,
nomes no Eureka, rotas do gateway, filas).
