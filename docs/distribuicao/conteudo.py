"""Conteúdo do Documento de Distribuição de Tarefas da 2ª unidade (DOC-05).

Editar aqui e rodar `python3 gerar.py` para gerar o .docx e o .pdf de novo.
"""

TITULO = "DISTRIBUÇÃO DAS TAREFAS DA EQUIPE"

SUBTITULO = (
    "SCEA (Sistema de Controle de Espaços Acadêmicos) · Grupo 2 · "
    "monólito modular da 1ª unidade dividido em 5 microsserviços, com API Gateway, "
    "Service Discovery e orquestrador"
)

ALUNOS = [
    {
        "matricula": "200037520",
        "nome": "Robson Santos Cardoso Filho",
        "projetos": [
            {
                "nome": "API Gateway (gateway)",
                "objetivo": (
                    "Ser a única porta de entrada do front-end para o sistema, na porta 8080 e com os "
                    "mesmos caminhos do monólito, de modo que o front da 1ª unidade funciona sem mudança. "
                    "Encaminha cada requisição ao serviço certo pelo nome registrado no Eureka."
                ),
                "funcionalidades": [
                    "Rotas por prefixo de caminho para os 5 serviços (lb://academic-service, identity, spaces, "
                    "requests, audit) e rotas das 4 operações orquestradas para o orquestrador.",
                    "Bloqueio das rotas /internal (só servem às chamadas entre serviços): o gateway responde 404.",
                    "Validação do token JWT antes de encaminhar (TokenCheckFilter): confere assinatura, emissor e "
                    "expiração e pergunta ao identity-service se a sessão ainda vale (logout revoga o token).",
                    "Rotas públicas liberadas sem token: login, definição de senha e \"esqueci minha senha\".",
                    "CORS centralizado (os serviços não tratam CORS) e erros 401/503 no formato ApiError do sistema.",
                    "Testes automatizados das rotas, do bloqueio do /internal e do filtro de token.",
                ],
                "repo": "https://github.com/p1lloww/TEDUND2BESMATT1GR2_GATEWAY",
            },
            {
                "nome": "Service Discovery (Eureka)",
                "objetivo": (
                    "Registro de serviços: cada componente se registra pelo nome ao subir e consulta o "
                    "endereço dos outros, sem nenhum endereço fixo na configuração."
                ),
                "funcionalidades": [
                    "Eureka Server na porta 8761, com painel dos serviços registrados.",
                    "Gateway, orquestrador e os 5 microsserviços registrados pelo spring.application.name.",
                    "Heartbeat de 5 s e expiração de 10 s, para um serviço parado sair logo da lista.",
                ],
                "repo": "https://github.com/p1lloww/TEDUND2BESMATT1GR2_DISCOVERY",
            },
            {
                "nome": "Orquestrador (orchestrator) e ambiente do sistema",
                "objetivo": (
                    "Coordenar as operações que escrevem em mais de um serviço (sagas por orquestração, "
                    "com compensação quando um passo falha) e reunir a infraestrutura, os scripts e a "
                    "documentação do sistema inteiro."
                ),
                "funcionalidades": [
                    "Clientes HTTP dos serviços orquestrados via Eureka, repassando o token do usuário; "
                    "serviço fora do ar vira 503 e o erro do serviço é repassado com o status original.",
                    "Saga do cadastro de docente: cria o docente no academic e a conta no identity (com "
                    "convite por e-mail); se a conta falha, apaga o docente.",
                    "Saga da edição de docente com troca de e-mail: atualiza academic e login no identity; "
                    "se o identity falha, regrava os dados anteriores no academic.",
                    "Saga da inativação de docente: inativa no academic e a conta no identity; se falha, "
                    "reativa o docente.",
                    "Infraestrutura compartilhada em compose.yaml: RabbitMQ (auditoria) e Mailpit (e-mails).",
                    "Scripts start.sh, stop.sh e status.sh que sobem e param o sistema inteiro (e o front).",
                    "Documentação: decisões de arquitetura D46 a D57, diagrama C4 de contêineres e o "
                    "contrato das rotas internas entre os serviços.",
                ],
                "repo": "https://github.com/p1lloww/TEDUND2BESMATT1GR2_ORCHESTRATOR",
            },
            {
                "nome": "Microsserviço academic-service (Estrutura Acadêmica)",
                "objetivo": (
                    "Cadastro da estrutura acadêmica: instituições, pró-reitorias, centros acadêmicos, "
                    "cursos, turnos e docentes, com banco PostgreSQL próprio (porta 5433)."
                ),
                "funcionalidades": [
                    "Módulo Estrutura Acadêmica migrado do monólito com as regras de negócio e os testes.",
                    "Rotas internas de docente usadas pelas sagas, com as compensações (apagar, regravar, reativar).",
                    "Clientes HTTP para o identity (contas dos docentes) e para o spaces (impede inativar um "
                    "centro com espaços ativos).",
                    "Relatórios em PDF da estrutura acadêmica.",
                    "Auditoria por outbox: o registro do evento é gravado na mesma transação da operação e "
                    "publicado depois no RabbitMQ, sem perder evento se o RabbitMQ estiver fora do ar.",
                ],
                "repo": "https://github.com/p1lloww/TEDUND2BESMATT1GR2_ACADEMIC",
            },
            {
                "nome": "Microsserviço identity-service (Identidade e Acesso)",
                "objetivo": (
                    "Login, contas e perfis de acesso; único serviço que emite o token JWT e que envia "
                    "e-mails. Banco PostgreSQL próprio (porta 5434)."
                ),
                "funcionalidades": [
                    "Módulo Identidade e Acesso migrado do monólito: login, logout, contas, perfis, convite e "
                    "\"esqueci minha senha\" por e-mail.",
                    "Token com o professorId e rota interna que confirma se a sessão do token ainda vale "
                    "(usada pelo gateway).",
                    "Rotas internas de conta do docente usadas pelas sagas (criar, trocar login, inativar).",
                    "Auditoria por outbox, inclusive das tentativas de login sem sucesso.",
                ],
                "repo": "https://github.com/p1lloww/TEDUND2BESMATT1GR2_IDENTITY",
            },
            {
                "nome": "Microsserviço audit-service (Auditoria)",
                "objetivo": (
                    "Guardar o log de todas as operações do sistema e devolvê-lo ao administrador. "
                    "Banco PostgreSQL próprio (porta 5437); o log só cresce."
                ),
                "funcionalidades": [
                    "Consumidor RabbitMQ (exchange scea.audit, fila audit.events) que grava cada evento uma "
                    "única vez, pelo id do evento.",
                    "Fila de mensagens mortas (audit.events.dlq) para eventos que não puderam ser gravados.",
                    "Banco recusa UPDATE, DELETE e TRUNCATE na tabela do log.",
                    "Consulta do log de auditoria pelo administrador, com filtros, usada pela tela de "
                    "Auditoria do front.",
                ],
                "repo": "https://github.com/p1lloww/TEDUND2BESMATT1GR2_AUDIT",
            },
        ],
    },
    {
        "matricula": "200037374",
        "nome": "Carlos Henrique Madureira Santos",
        "projetos": [
            {
                "nome": "Microsserviço spaces-service (Espaços)",
                "objetivo": (
                    "Cadastro dos espaços acadêmicos, dos tipos de computador e dos softwares instalados "
                    "nos laboratórios, e o catálogo de espaços. Banco PostgreSQL próprio (porta 5435)."
                ),
                "funcionalidades": [
                    "Módulo Espaços migrado do monólito com as regras de negócio e os testes: espaços, tipos "
                    "de computador, softwares instalados, catálogo e inativação de espaço.",
                    "Rotas internas para os outros serviços: resumo e relatório de espaços, espaços de um "
                    "centro, consulta de espaços ativos (usada pelo academic) e registro e remoção de "
                    "software no laboratório (passo e compensação da saga de instalação).",
                ],
                "repo": "https://github.com/MadureiraHenrique/TEDUND2BESMATT1GR2_SPACES",
            },
            {
                "nome": "Microsserviço requests-service (Solicitações)",
                "objetivo": (
                    "Reservas de espaços e solicitações de instalação de software, com aprovação, minhas "
                    "solicitações e relatórios. Banco PostgreSQL próprio (porta 5436)."
                ),
                "funcionalidades": [
                    "Módulo Solicitações migrado do monólito com as regras de negócio e os testes: reservas, "
                    "solicitações de software, aprovação e reprovação, minhas solicitações e relatórios em PDF.",
                    "Rotas internas para os outros serviços: conferência e conclusão da instalação de software "
                    "(passos da saga de instalação) e períodos reservados de um espaço (usados pelo spaces).",
                ],
                "repo": "https://github.com/MadureiraHenrique/TEDUND2BESMATT1GR2_REQUESTS",
            },
        ],
    },
]
