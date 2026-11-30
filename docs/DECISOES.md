# Decisões e Premissas — Sistema de Controle de Espaços Acadêmicos (SCEA, TED, 1ª e 2ª unidades)

> **2ª unidade (monólito → microsserviços):** este arquivo foi copiado do `docs/DECISOES.md` do repositório
> `TEDUND1BESMATT1GR2_BACK` (arquivado em 09/11/2026), com D01 a D45 sem mudança de texto, e recebeu as decisões
> **D46 a D58** da arquitetura em microsserviços (DOC-01). As decisões da 1ª unidade continuam valendo; as que a
> 2ª unidade muda estão marcadas no topo de cada uma. A arquitetura está no `README.md` deste repositório e os
> contratos entre serviços no `docs/CONTRATOS_INTERNOS.md`.

Registro das ambiguidades do cenário e da decisão do grupo para cada uma. As decisões abaixo já estão refletidas no **Documento de Requisitos SCEA v1.2** (v1.0 até 02/10/2026; v1.1 até 07/10/2026) (IDs RF, RNF e RN citados em cada item; a Seção 6 do documento lista as premissas), exceto onde indicado.

Toda decisão nova entra aqui com a data. Se uma decisão mudar, não apague a antiga: marque como **substituída** e aponte a nova (ver "Histórico de mudanças" no fim).

Última atualização: 30/11/2026 (QUA-02, falha da inativação)

---

## D01 — Disponibilidade do espaço é calculada por data e horário
- **Origem:** Colaborador (status "disponível" ao cadastrar; "indisponível" após aprovação) e Usuário ("apenas espaços com status disponível podem receber aprovação"; exemplo de 13/03/2026, 07:00–09:30; confirmação de liberação volta o status para "disponível").
- **Conflito:** se o status fosse um campo único do espaço, uma aprovação deixaria a sala indisponível para todos os outros dias e horários, o que contradiz o exemplo do enunciado.
- **Decisão:** o espaço guarda apenas o status de cadastro (disponível ao ser criado; inativo por manutenção ou desativação). A disponibilidade é **calculada a partir das reservas aprovadas ativas**: o espaço é indisponível em uma data e faixa de horário se existir reserva ativa que se sobreponha (total ou parcialmente). Fora disso está disponível.
- **Confirmação de liberação:** encerra a reserva (status "Finalizada"), que deixa de contar no cálculo, liberando o período antes do horário previsto.
- **Consequência no sistema:** deve existir consulta de disponibilidade (tela e endpoint) que mostre "disponível" ou "indisponível" para o dia e a faixa pesquisados.
- **Documento:** RN012, RN018, RN019, RN020; Seção 6, item 1.
- **Situação:** decisão fechada pelo grupo. O enunciado fala em status sendo "modificado"; o risco foi mitigado com a premissa registrada no documento e com mensagem ao professor.

## D02 — Sobreposição de horários
- **Decisão:** intervalo fechado no início e aberto no fim. Reserva 07:00–09:30 e outra iniciando às 09:30 **não** conflitam.
- **Documento:** RN019.

## D03 — Solicitação de software é independente da solicitação de espaço
- **Origem:** o Usuário tem itens separados para solicitação de espaço e para instalação de software; o Colaborador aprova ou reprova cada uma com justificativa própria.
- **Decisão:** duas entidades independentes, cada uma com seu ciclo de aprovação (D11). A solicitação de software **não depende** de reserva aprovada: exige apenas que o espaço seja um **laboratório de informática ativo**.
- **Efeito da aprovação:** a solicitação aprovada segue para a etapa de instalação. O colaborador registra a conclusão e só então o software entra na lista de softwares do laboratório (status "Instalada").
- **Documento:** RF034, RF036, RF044, RN014, RN024, RN025; Seção 6, itens 9 e 11.
- **Ideia de UX (não é requisito):** a tela de reserva de laboratório pode oferecer atalho para criar solicitações de software, sem vínculo de dados entre elas.

## D04 — Perfis e cadastro de pessoas
- **Origem:** cabeçalhos "Colaborador (Docentes Coordenadores de CA)" e "Usuário (Docentes Cadastrados)"; perfis acumuláveis.
- **Decisão:** o administrador cadastra docentes (RF015) e atribui perfis (RF019). Todo docente ativo tem o perfil Usuário. O perfil Colaborador é acrescentado aos docentes coordenadores de CA. Um docente pode acumular perfis (relação muitos-para-muitos entre usuário e perfil, RF002).
- **Reitor e pró-reitores:** informações cadastrais da IES (RF005, RF006), sem acesso ao sistema por essa condição.
- **Pró-reitoria:** nome e pró-reitor nomeado. **Turnos** dos cursos e **tipo de computador** dos laboratórios: listas configuráveis.
- **Documento:** Seção 6, itens 2, 6 e 10.

## D05 — Termos
- **Decisão:** "Escola" e "Centro Acadêmico (CA)" são a mesma entidade. Padronizar **Centro Acadêmico (CA)** nos documentos.
- **Documento:** RN004; Seção 6, item 5.

## D06 — Correções de redação do enunciado
- Na solicitação do Usuário, "colaborador que solicita" é lido como **Usuário que solicita** (dados preenchidos automaticamente, RF039).
- No relatório do Usuário, "o colaborador deverá emitir" é lido como: o Usuário **emite relatório das próprias solicitações** (RF047).
- Dados de teste (ex.: Direito vinculado ao CCET) são cadastrados exatamente como no enunciado.
- **Documento:** Seção 6, itens 3 e 4.

## D07 — Exclusão
- **Decisão:** não há exclusão. Todas as entidades usam **inativação lógica**, o que atende a regra de não excluir cadastros com histórico. Cadastro inativo não recebe novos vínculos.
- **Documento:** RN007, RN008; Seção 6, item 8.

## D08 — Auditoria e relatórios
> **2ª unidade:** mantida. A auditoria passou a chegar ao audit-service pelo RabbitMQ, com a outbox de cada serviço gravada na mesma transação da operação, o que preserva esta garantia (D48).
- **Auditoria:** registrar automaticamente autenticação, inclusão, alteração, inativação, aprovação e reprovação, com usuário, data e hora, tipo de operação, entidade afetada e valores anteriores e novos. Logs não podem ser alterados nem excluídos pela aplicação.
- **Relatórios:** exibidos em tela **e exportáveis em PDF** (exigência do RNF006; esta decisão substitui a versão anterior, que tratava o PDF como extra). Relatórios do administrador trazem o responsável e a data e hora de emissão.
- **Documento:** RF021, RF022, RNF006, RNF016, RN010.

## D09 — Restrição de acesso ao back-end e ao banco
> **2ª unidade:** complementada pela D49 (o JWT é conferido no gateway, com a versão pelo identity-service) e pela D54 (rotas internas entre serviços). O CORS ficou só no gateway (D51).
- **Decisão técnica do grupo, não é dúvida de requisito.** Abordagem: CORS restrito à origem do front, JWT com Spring Security persistido em banco, e back-end e PostgreSQL em rede interna (sem porta exposta ao exterior), com HTTPS. Detalhar no C4 (nível de containers).
- **Documento:** RNF007, RNF008, RNF010 a RNF013.

## D10 — Inativação de espaço com reservas futuras aprovadas
- **Origem:** o cenário não define o que acontece com reservas futuras já aprovadas quando um espaço é inativado (ex.: manutenção).
- **Decisão:** o sistema alerta o colaborador sobre as reservas afetadas e exige confirmação antes da inativação.
- **Complementada pela D38** (12/10/2026): formato da confirmação na API, o que é reserva futura e o destino das reservas afetadas.
- **Documento:** RF029, RNF004; Seção 6, item 7.

## D11 — Ciclos de status das solicitações
- **Reserva de espaço:** Pendente → Aprovada, Reprovada ou Cancelada; Aprovada → Finalizada (após a confirmação de liberação).
- **Instalação de software:** Pendente → Aprovada, Reprovada ou Cancelada; Aprovada → Instalada.
- **Regras:** o autor só edita ou cancela enquanto "Pendente"; reprovação exige justificativa; só o autor de reserva aprovada confirma a liberação.
- **Documento:** RN021, RN022, RN023, RN024.

## D12 — Repositórios no GitHub do grupo (mudança do demandante)
- **Origem:** mensagem do professor em 30/09/2026. O GitHub Classroom antigo foi descontinuado, então os repositórios da UCSal deixam de ser usados e o formulário de usuários do Git não é mais necessário.
- **Conflito:** o cenário original e o RNF023 (v1.0) exigiam os repositórios da UCSal.
- **Decisão:** o grupo cria **dois repositórios privados** no GitHub, `TEDUND1BESMATT1GR2_BACK` e `TEDUND1BESMATT1GR2_FRONT` (grupo 2), com acesso para os integrantes e para o professor (usuário **fcatv**) nos dois. Os repositórios ficam na conta do Scrum Master (Robson).
- **Não é substituição de decisão do grupo:** a mudança vem do demandante e prevalece sobre o texto do cenário. O cenário original permanece como está, e esta decisão o complementa.
- **Consequência para o Kanban:** a gestão de tarefas pode usar GitHub Projects com issues criadas em lote via `gh`. Os devs precisam aceitar o convite de colaborador.
- **Documento:** RNF023 reescrito (ver histórico).
- **Situação:** fechada. Número do grupo (2) já aplicado no RNF023. Pendente apenas criar os repositórios.

## D13 — Gestão de tarefas no GitHub Projects
- **Decisão:** Kanban em um GitHub Project de usuário (conta do Scrum Master) que agrega os dois repositórios. Issues de back-end, modelagem e documentação ficam no repo BACK; issues de front-end e design ficam no repo FRONT; issues que cruzam os dois lados (C4, Requisitos, Distribuição de Tarefas, Formulário) ficam no BACK.
- **Sprints:** campo "Sprint" no próprio Project (não milestones, que são por repositório). Issues criadas em lote via `gh`.
- **Acesso:** devs e professor (fcatv) são colaboradores nos dois repos e no Project.
- **Complementada por:** D17 (distribuição dinâmica de responsáveis) e D32 (fluxo contínuo a partir de 07/10/2026).
- **Situação:** fechada.

## D14 — Escopo e prazo da 1ª unidade
- **Origem:** informação do grupo em 01/10/2026.
- **Decisão:** a 1ª unidade entrega o sistema completo conforme o cenário (back-end, front-end e banco), além dos 4 artefatos do formulário. Prazo final: **16/10/2026**. ~~O trabalho é dividido em mini sprints no GitHub Project (D13),~~ Substituído em parte pela D32 (fluxo contínuo a partir de 07/10/2026; as sprints viram janelas de tempo). As atividades continuam distribuídas entre os 4 devs e o Scrum Master.
- **Observação:** a lista de entregáveis do formulário cita só documentos; o código é entregue pelos repositórios BACK e FRONT (RNF023). Se surgir dúvida sobre o que é avaliado em código, perguntar ao professor pelo classroom.
- **Situação:** fechada como premissa do grupo.

## D15 — Credenciais de acesso do docente
> **Parcialmente substituída pela D53 em 26/11/2026 (2ª unidade).** Docente e conta passaram a viver em serviços diferentes: a "criação da conta na mesma transação do cadastro" e a "atualização na mesma transação" deram lugar às sagas do orquestrador (cadastro, edição e inativação), com compensação. Continua valendo todo o resto abaixo.
>
> **Parcialmente substituída pela D25 em 07/10/2026.** A senha temporária, a troca obrigatória no primeiro acesso e a redefinição pelo administrador deram lugar ao convite e à redefinição por e-mail. Continuam valendo: o login pelo e-mail (com a cópia no Usuário e a atualização na mesma transação), a criação da conta na mesma transação do cadastro, o bloqueio do docente inativo, o admin inicial sem docente e o perfil Colaborador manual. Os trechos substituídos estão riscados abaixo.

- **Origem:** lacuna identificada ao montar o backlog em 01/10/2026. O RF001 exige login e senha, e o RF015 e o RF019 descrevem o cadastro do docente e a atribuição de perfis, mas nem o cenário, nem o Documento de Requisitos (nem a Seção 6) diziam **como o docente recebe suas credenciais**.
- **Opções avaliadas:** (1) senha inicial temporária definida pelo administrador, com troca obrigatória no primeiro acesso; (2) senha definida pelo administrador e repassada fora do sistema, sem troca obrigatória; (3) convite ou redefinição por e-mail (maior escopo; exige envio de e-mail, que o cenário não pede).
- ~~**Decisão (01/10/2026, Robson):** opção 1. Ao cadastrar o docente, o administrador dispara a criação da conta e o sistema **gera automaticamente** uma senha inicial temporária. O docente é obrigado a trocar a senha no primeiro acesso, antes de usar qualquer outra funcionalidade.~~ Substituída pela D25 (opção 3: convite por e-mail).
- ~~**Consequências de implementação:**~~ Substituídas pela D25.
  - ~~a senha temporária é exibida ao administrador **uma única vez**, na tela, para que ele a repasse ao docente fora do sistema (não há envio de e-mail no escopo); no banco fica apenas o hash BCrypt (RNF009), nunca o texto puro;~~
  - ~~a conta tem um indicador de "troca de senha obrigatória" (ex.: `deveTrocarSenha`), que o login devolve ao front e o back **faz valer em todos os endpoints** (RNF010): enquanto estiver ativo, só a troca de senha é permitida;~~
  - ~~a troca de senha é uma operação de autenticação e entra no log de auditoria (RF021), sem registrar a senha em si;~~
  - ~~o front precisa da tela de troca obrigatória no primeiro acesso (IDA-06) e de exibir a senha gerada ao administrador no cadastro do docente (EST-08).~~
- **Login (decidido em 01/10/2026, Robson):** o login é o **e-mail de contato** do docente (RF015). O e-mail precisa ser único entre as contas, sem diferenciar maiúsculas de minúsculas.
- **Complementos (02/10/2026, Robson):**
  - ~~**Redefinição de senha:** entra no escopo. O administrador pode gerar uma nova senha temporária para o docente (mesmo mecanismo do cadastro: exibida uma vez, troca obrigatória no próximo acesso). Card IDA-09.~~ Substituída pela D25 (redefinição por e-mail, pedida pelo próprio docente ou pelo administrador).
  - **Criação da conta:** o cadastro do docente (Estrutura Acadêmica) chama a API pública do módulo Identidade e Acesso na mesma transação~~, e a resposta do cadastro devolve a senha temporária~~ (D25: a resposta não traz senha; o convite é enviado depois do commit). A dependência no código vai só de Estrutura Acadêmica para Identidade e Acesso.
  - **Docente inativado:** a inativação do docente bloqueia o login da conta correspondente.
  - **Admin inicial:** o administrador criado no seed não tem docente vinculado (id do docente vazio).
  - **Perfil Colaborador (deduzido de D04 e RF019, aceito pelo Robson):** atribuído manualmente pelo administrador; não é dado automaticamente ao definir o coordenador do CA. O escopo do colaborador (RN015) é o CA do docente vinculado à conta.
- **E-mail de login (02/10/2026, Robson):** o e-mail de contato é do Docente (Estrutura Acadêmica, RF015), que é o único que o altera. O Usuário (Identidade e Acesso) guarda uma cópia como login, criada junto com a conta, e se liga ao docente **pelo id, nunca pelo e-mail**. Ao editar o e-mail do docente, o cadastro chama a API pública de Identidade e Acesso na mesma transação para atualizar o login; se o novo e-mail já for login de outra conta, a edição inteira é recusada e nada muda. A senha não muda. Na 2ª unidade (microsserviços), a chamada vira evento "e-mail do docente alterado" com padrão outbox, mantendo a regra. Verificação do novo e-mail por link fica fora do escopo (exige envio de e-mail).
- **Pontos antes em aberto dentro da D15 (resolvidos em 02/10/2026):**
  - ~~**Onde mora o e-mail de login (D16):** o e-mail está no Docente (Estrutura Acadêmica) e o login está no Usuário (Identidade e Acesso). Sugestão: o Usuário guarda o próprio login, copiado do e-mail do docente na criação da conta; editar o e-mail do docente depois não altera o login automaticamente (alteração de login fica fora do escopo). Confirmar.~~ Substituído pelo item "E-mail de login" acima: a cópia existe, mas é atualizada junto com o e-mail do docente.
  - ~~**Esqueci a senha / redefinição:** o cenário não pede. Sugestão mínima: o administrador pode gerar uma nova senha temporária para o docente (mesmo mecanismo). Decidir se entra no escopo.~~ Resolvido em 02/10/2026 (ver Complementos).
- ~~**Impacto nos documentos (propostas, ainda não aplicadas):** Documento de Requisitos (ajustar RF015 e RF019, acrescentar requisito e regra de negócio para a senha temporária e a troca obrigatória, e um item na Seção 6) e Diagrama de Classes (atributo de troca obrigatória na entidade Usuário). A conferência final é o card DOC-11.~~ Aplicado no Documento de Requisitos v1.1 em 02/10/2026 (ver **Documento** abaixo); o atributo de troca obrigatória no Diagrama de Classes fica no DOC-02.
- **Documento:** RF015, RF016, RF017, RF048, RF049, RN026, RN027, RN028; Seção 6, item 12 (v1.1).
- **Ideia futura (adotada pela D25 em 07/10/2026, com link e token como sugerido aqui):** enviar as credenciais do docente por e-mail. A solução atual não impede isso: a geração da senha fica no módulo Identidade e Acesso, e o envio entraria como um consumidor do evento de conta criada (compatível com o padrão de eventos da D16). Se virar requisito, preferir link de definição de senha com token de uso único e prazo, em vez de enviar a senha.
- **Perguntar ao professor?** Não. A solução fica dentro do escopo do cenário (nenhum requisito do demandante é alterado, só uma lacuna preenchida), então basta registrar como premissa.
- **Situação:** **fechada** em 01/10/2026; complementada e concluída em 02/10/2026 (sem pontos em aberto). O card IDA-07 deixa de ser bloqueado. **Parcialmente substituída pela D25 em 07/10/2026.**

## D16 — Fronteiras dos módulos do monolito (preparação para microsserviços)
> **2ª unidade:** cumprida. Cada módulo virou um serviço com o próprio banco (D50); as APIs públicas entre módulos viraram rotas `/internal` chamadas via Eureka (D47).
- **Origem:** revisão dos módulos candidatos ao montar o backlog, pensando na quebra em microsserviços da 2ª unidade.
- **Decisão:** cinco módulos, cada um dono dos seus dados e acessível pelos outros apenas por uma API pública (sem acesso direto a classes ou tabelas internas de outro módulo):
  1. **Estrutura Acadêmica:** IES, Pró-reitoria, Centro Acadêmico, Curso e **Docente** (o docente fica aqui por ter vínculo com o CA).
  2. **Identidade e Acesso:** Usuário, Perfil e autenticação. O Usuário referencia o docente pelo id, sem acessar as tabelas de Estrutura Acadêmica.
  3. **Espaços:** espaço acadêmico, laboratório de informática, computadores e software instalado.
  4. **Solicitações:** reserva de espaço, solicitação de software, ciclos de status e cálculo de disponibilidade (D01).
  5. **Auditoria (transversal):** recebe eventos publicados pelos outros módulos e guarda os logs. Os módulos publicam o evento e não conhecem o armazenamento.
- **Relatórios:** ficam no módulo dono dos dados, e não em um módulo "relatórios" que leria tudo. Relatórios do administrador (RF023, RF024) em Estrutura Acadêmica; relatórios do colaborador e do usuário (RF037, RF047) em Solicitações, consultando Espaços pela API pública.
- **Substitui:** a lista de módulos candidatos ("Estrutura acadêmica; Identidade e acesso; Espaços; Solicitações; Auditoria e relatórios") das instruções do projeto. A diferença é Docente em Estrutura Acadêmica e a separação de "Auditoria e relatórios".
- **Consequência:** o Diagrama de Classes e o C4 nível 3 do back-end seguem estes módulos. O teste de limites de módulo (QUA-03) verifica a regra de acesso apenas por API pública.
- **Situação:** registrada em 01/10/2026 a pedido do Robson. Se o grupo discordar, registrar a mudança no histórico.

## D17 — Distribuição dinâmica de tarefas por sprint
- **Origem:** definição do Scrum Master em 01/10/2026, para que o time escolha as tarefas de cada sprint em vez de receber uma divisão fixa.
- **Conflito a observar:** o cenário diz que o Scrum Master distribui e controla as atividades. A escolha pelos devs é compatível desde que o Scrum Master valide e feche a distribuição de cada sprint.
- **Decisão:** os cards são criados **sem responsável**. ~~No planning de cada sprint (conduzido pelo Scrum Master), cada dev se atribui aos cards que se compromete a entregar, e o Scrum Master valida e fecha a distribuição.~~ Substituído em parte pela D32 a partir de 07/10/2026: cada dev se atribui ao puxar o card, e o planning é diário. O Scrum Master continua validando e fechando a distribuição.
- **Acordo de planning:**
  - antes da sprint, os cards têm Sprint planejada e nenhum responsável; ~~a capacidade em pontos de cada dev é definida antes;~~ (substituído em 02/10/2026, ver ajuste abaixo)
  - 1 assignee por card; trocas durante a sprint são comentadas na issue e o assignee é atualizado. **O assignee final é quem entregou** e alimenta o artefato 4;
  - cards do caminho crítico são escolhidos primeiro;
  - o Scrum Master confere o equilíbrio ~~de pontos~~ da carga e se todo mundo tem ao menos um bloco coeso de trabalho por sprint; card sem dono não entra em "A fazer";
  - o que não fechar na sprint volta ao backlog e é reatribuído no próximo planning;
  - limite de 2 cards "Em andamento" por pessoa.
- **Implementação no Project (D13):** o responsável é o campo nativo Assignees. O campo "Sugestão" (texto) guarda a afinidade inicial de cada card e **nunca** preenche assignee; fica oculto nas views de impressão. Campos "Caminho crítico" e "Estimativa" (numérico) apoiam o planning. Views: Planning da Sprint, Sem responsável, Carga por pessoa e Distribuição (impressão).
- **Ajuste (02/10/2026, Robson):** sem estimativa em pontos. O backlog só separa o que deve ser feito em cada sprint; o equilíbrio é avaliado pela quantidade e pelo tamanho percebido dos cards de cada pessoa. O campo "Estimativa" não é criado; as demais partes da implementação valem.
- **Funções macro do formulário:** não são predefinidas. São derivadas, ao final, dos cards efetivamente atribuídos a cada integrante, por módulo, camada e entregável, e devem bater com os prints do artefato 4. Textos como "todo mundo fez tudo" continuam inaceitáveis.
- **Situação:** fechada.

## D18 — Espaços não depende de Solicitações
- **Origem:** dry-run do backlog em 01/10/2026. A inativação com alerta de reservas futuras (ESP-05, D10) e a consulta de espaços com períodos reservados (ESP-06, RF038) precisam de dados de Solicitações, enquanto Solicitações já usa a API pública de Espaços (ESP-04). Isso criaria um ciclo entre módulos, contrário à D16.
- **Decisão (02/10/2026, Robson):** o módulo Espaços define a porta `ReservasDoEspacoConsulta` e o módulo Solicitações a implementa (inversão de dependência). No código, a dependência vai só de Solicitações para Espaços. O teste de limites de módulo (QUA-03) verifica a ausência de ciclo.
- **Situação:** fechada.

## D19 — Coordenador de CA e de curso definido depois do docente
- **Origem:** dry-run do backlog em 01/10/2026. O CA exige um coordenador (RF009, RN004), o coordenador é um docente e o docente exige um CA (RN006): não há como cadastrar o primeiro CA com coordenador. O mesmo vale para o coordenador do curso (RF012).
- **Decisão (02/10/2026, Robson):** o coordenador é opcional no cadastro do CA e do curso e é definido depois que o docente existir, com no máximo um coordenador vigente (RN004).
- **Documento:** RF009, RF012, RN004; Seção 6, item 13 (v1.1).
- **Situação:** fechada.

## D20 — Código do back-end em inglês
- **Origem:** criação do esqueleto do monolito (GES-03) em 04/10/2026. Os pacotes tinham nascido em português (`estrutura`, `controle`, `servico`...), e era preciso fixar um padrão antes de os módulos receberem código.
- **Decisão (04/10/2026, Robson):** todo o código do back-end fica em inglês: pacotes, classes, métodos, variáveis, Javadoc e comentários, tabelas e colunas. Ficam em português (pt-BR) as mensagens mostradas ao usuário (erros e validações, GES-06), a documentação em `docs/` e as issues.
- **Nomes dos módulos (D16):** `academic` (Estrutura Acadêmica), `identity` (Identidade e Acesso), `spaces` (Espaços), `requests` (Solicitações), `audit` (Auditoria) e `shared` (núcleo compartilhado). Camadas (RNF027): `controller`, `service`, `persistence`, mais `api` para a API pública do módulo.
- **Glossário:** a correspondência entre os termos do Documento de Requisitos e os nomes no código fica no `docs/GUIA_DO_SISTEMA.md`. Nomes em português citados em decisões anteriores (`deveTrocarSenha` na D15, `ReservasDoEspacoConsulta` na D18) valem pelo equivalente do glossário.
- **Situação:** fechada.

## D21 — Identificadores das entidades em UUID
- **Origem:** definição do contrato `AccountsApi` (GES-03) em 04/10/2026, primeiro ponto do código em que um módulo passa o identificador de uma entidade a outro.
- **Opções avaliadas:** (1) `Long` com `bigserial`/`IDENTITY` no PostgreSQL (mais simples, sequencial); (2) `UUID`.
- **Decisão (04/10/2026, Robson):** opção 2. Todos os identificadores de entidade são `java.util.UUID` no código e `uuid` no PostgreSQL, gerados pela aplicação (no JPA, `@GeneratedValue(strategy = GenerationType.UUID)`, a configurar no GES-05).
- **Motivo:** o identificador não depende da sequência de um banco, o que combina com a preparação para microsserviços (D16): um módulo pode referenciar entidades de outro sem chave estrangeira entre módulos e sem colisão se os bancos forem separados. Também não expõe na API a quantidade de registros nem permite adivinhar IDs vizinhos.
- **Custo aceito:** índices um pouco maiores e URLs menos legíveis, irrelevantes no volume do SCEA.
- **Situação:** fechada.

## D22 — Acesso ao banco em desenvolvimento
- **Origem:** GES-04 (05/10/2026). O banco fica só na rede interna do Docker Compose, sem porta publicada (D09, RNF012), mas o back-end em desenvolvimento roda na IDE, fora do Docker, e assim não alcança o banco.
- **Opções avaliadas:** (1) arquivo `docker-compose.override.yml`, só para desenvolvimento, que publica a porta do banco apenas em `127.0.0.1`; (2) colocar o back-end também no compose, com Dockerfile, sem porta do banco em nenhum modo.
- **Decisão (05/10/2026, Robson):** opção 1. O `docker-compose.yml` segue sem `ports`; o override, mesclado automaticamente pelo `docker compose up`, publica `127.0.0.1:5432` e liga o banco a uma rede comum (`dev`), já que rede `internal` não publica portas. A entrega e a verificação do QUA-02 usam só o arquivo base: `docker compose -f docker-compose.yml up`.
- **Motivo:** mantém o fluxo de desenvolvimento dos quatro devs (IDE, hot reload, debug, cliente de banco) sem abrir o banco para a rede, já que a porta escuta só na própria máquina.
- **Custo aceito:** existe um modo em que o banco tem porta local; precisa estar documentado no README (QUA-05) e não pode ser o modo da demonstração. A opção 2 pode entrar depois, em card próprio, para a demonstração.
- **Situação:** fechada.

## D23 — Proxy reverso Nginx como única porta de entrada
> **2ª unidade:** não refeita. Em desenvolvimento e na apresentação da 2ª unidade, a porta de entrada é o API Gateway na 8080 (D51), e o front usa o proxy de desenvolvimento do Angular; o modo entrega com Nginx e HTTPS ficou na 1ª unidade.
- **Origem:** C4 nível 2 (DOC-07) em 06/10/2026. A D09 e o card GES-09 pediam HTTPS e back-end sem exposição, mas não definiam o produto do proxy nem por onde passa cada requisição.
- **Opções avaliadas:** (1) Nginx; (2) Caddy (HTTPS automático com CA interna, configuração mínima, menos material de apoio); (3) Traefik (descobre containers por labels, mas não serve arquivos estáticos e exigiria um segundo container para o Angular).
- **Decisão (06/10/2026, Robson):** opção 1. Um container Nginx é a única porta de entrada do sistema:
  - publica a porta 443 e a 80, que só redireciona para HTTPS;
  - serve o build do Angular (arquivos estáticos, com fallback para `index.html` nas rotas do SPA);
  - encaminha `/api/**` ao back-end, que não publica porta;
  - termina o TLS com certificado local (gerado com `mkcert` ou `openssl`).
- **Redes do Docker Compose:** `edge` (rede comum, só o proxy, com as portas publicadas), `app` (`internal: true`, proxy ↔ back-end) e `internal` (já existente, `internal: true`, back-end ↔ banco). O proxy não enxerga o banco; o banco só enxerga o back-end.
- **Mesma origem:** front e API saem do mesmo endereço, então o navegador não precisa de CORS para funcionar. O back-end mantém o CORS restrito à origem do front e o JWT obrigatório (RNF011) como segunda barreira.
- **Motivo:** é o padrão mais difundido para servir Angular em Docker, com mais material para os quatro devs, e cobre RNF011, RNF013 e RNF019 em um único ponto.
- **Custo aceito:** o certificado é configurado à mão e precisa ser confiado no navegador da demonstração. Entre o proxy e o back-end o tráfego é HTTP, dentro da rede `app`, que não é alcançável de fora; o HTTPS do RNF013 vale para todo tráfego que sai do navegador.
- **Consequência:** C4 nível 2 (DOC-07), implementação no GES-09 e verificação no QUA-02.
- **Ajuste (11/10/2026, GES-09):** detalhes fechados na implementação.
  - **Prefixo `/api`:** o proxy retira o prefixo antes de encaminhar (`/api/auth/login` chega ao back-end como `/auth/login`), igual ao `proxy.conf.json` do `ng serve`. O back-end não conhece o prefixo.
  - **Certificado:** autoassinado, criado com `openssl` pelo próprio container do proxy na primeira subida, em `docker/proxy/certs/` (fora do git). Um par do `mkcert` colocado nessa pasta é usado no lugar, sem aviso no navegador.
  - **Imagem do proxy:** fica toda no repositório do back-end (`docker/proxy/`); o build do Angular entra pelo clone do repositório do front, apontado por `FRONT_DIR`.
  - **Sem HSTS:** o cabeçalho vale por nome de host, não por porta, e forçaria HTTPS também no `ng serve` e no Mailpit da mesma máquina.
  - **Modo desenvolvimento (D22):** o override põe o proxy e o back-end num profile, então `docker compose up` segue subindo só o banco e o Mailpit.
- **Situação:** fechada.

## D24 — Métodos nas entidades do Diagrama de Classes
- **Origem:** revisão dos diagramas DOC-01, DOC-03 e DOC-04 em 06/10/2026. O critério das issues dizia "`<<entity>>` sem métodos", mas os diagramas punham nas entidades métodos que não funcionariam ali, como a verificação de conflito de horário, que precisa das outras reservas.
- **Opções avaliadas:** (1) entidades sem métodos, com toda a regra no service (modelo anêmico); (2) a entidade cuida do próprio estado e o service cuida do que depende de outros registros ou módulos.
- **Decisão (06/10/2026, Robson):** opção 2.
  - **Na entidade:** métodos que usam só os dados da própria entidade e das partes que ela compõe. Exemplos: `approve()`, `reject(justification)`, `cancel()` e `confirmRelease()` com o ciclo da D11; `deactivate(reason)`; `overlaps(...)`, que compara a própria reserva com um período.
  - **No service:** o que precisa de outros registros, mesmo do mesmo módulo, ou de outro módulo. Exemplos: o conflito de horário (RN019) com controle de concorrência (RNF025), "o espaço existe e está ativo?" (RN018, RN025), criar a conta do docente (D15), publicar o `AuditEvent`.
- **Motivo:** a regra que só depende da entidade fica junto dos dados e não pode ser contornada (não há como aprovar uma reserva cancelada mudando o status direto). Não contraria o RNF022, porque a entidade também está no back-end.
- **Consequência:** critério de aceite das issues DOC-01 a DOC-04 ajustado; diagramas DOC-01, DOC-03 e DOC-04 refeitos com essa regra.
- **Situação:** fechada.

## D25 — Convite e redefinição de senha por e-mail
- **Origem:** revisão da D15 em 07/10/2026 (Robson). Repassar a senha temporária fora do sistema não é o padrão de mercado, e o administrador fica conhecendo a senha do docente. Nenhum card da D15 tinha sido implementado; do que já estava na `main`, só o contrato `AccountsApi` (GES-03) e a tabela `identity_user_account` (GES-05) foram feitos para a D15.
- **Opções avaliadas:** as três da D15, agora com a opção 3 detalhada: (3a) enviar a senha temporária por e-mail (descartada: a senha fica guardada em texto em caixas de e-mail); (3b) enviar um link de definição de senha com token de uso único e prazo.
- **Decisão (07/10/2026, Robson):** opção 3b.
  - **Cadastro do docente:** a conta nasce **sem senha**, com o perfil Usuário (D04), na mesma transação do cadastro (D15). Depois do commit, o sistema envia ao e-mail de contato um **convite** com link para o docente definir a própria senha. Conta sem senha definida não autentica, e o login devolve a mesma mensagem genérica de credencial inválida.
  - **Token:** aleatório e de uso único, com validade de **48 horas** no convite e de **1 hora** na redefinição. No banco fica só o hash do token (SHA-256), nunca o valor. Um novo link para a mesma conta invalida os anteriores ainda não usados.
  - **Esqueci minha senha:** o próprio usuário pede a redefinição informando o e-mail de login e recebe um link por e-mail. A resposta é sempre a mesma ("se o e-mail tiver conta, enviaremos o link"), para não revelar quais e-mails têm conta. Docente inativo não recebe link (RN028).
  - **Administrador:** pode **reenviar o convite** de quem ainda não definiu a senha e **enviar um link de redefinição** a qualquer docente ativo. Nunca vê nem define a senha de ninguém.
  - **Troca do e-mail do docente (RF016):** se houver convite pendente, ele é invalidado e um novo vai para o e-mail novo.
  - **Falha no envio:** não desfaz o cadastro. O administrador vê o aviso e usa o reenvio.
  - **Auditoria (RF021):** convite enviado, senha definida e redefinição pedida ou concluída entram no log, sem o token e sem a senha.
  - **Admin inicial:** continua criado no seed, com a senha vinda de variável de ambiente (D15).
- **Envio de e-mail:** Spring Mail, com o servidor SMTP configurado por variáveis de ambiente (nada no código). Em desenvolvimento e na demonstração, o **Mailpit** roda no Docker Compose: captura os e-mails e mostra numa caixa web local, sem enviar nada para fora. O back-end e o Mailpit dividem uma rede `mail` (`internal: true`); a interface web do Mailpit é publicada só em `127.0.0.1`. Um SMTP real exigiria dar ao back-end uma rede com saída para a internet, o que fica fora do escopo da 1ª unidade.
- **O que não muda:** o login pelo e-mail e a cópia no Usuário (D15, RN027), o bloqueio do docente inativo (RN028), a dependência só de Estrutura Acadêmica para Identidade e Acesso (D16).
- **Motivo:** é o fluxo padrão de mercado, o administrador deixa de ter acesso à senha (LGPD, RNF017) e o "esqueci minha senha" vem com o mesmo mecanismo.
- **Custo aceito:** um componente a mais na infraestrutura (Mailpit) e o C4 ganha um sistema externo (servidor de e-mail). Os cards IDA-07, IDA-08, IDA-09 e EST-08 foram reescritos e IDA-01, IDA-02, IDA-06, EST-04, AUD-01, DOC-02, DOC-07, DOC-11, QUA-04 e QUA-05 tiveram os critérios ajustados; o envio de e-mail ganhou o card GES-10.
- **Banco e contrato:** migration nova `identity_password_setup` (a de criação, já aplicada, não é editada, para não quebrar o checksum do Flyway): `password_hash` passa a aceitar nulo, `must_change_password` sai e entra a tabela `identity_password_token`. O `CreatedAccount` deixa de devolver a senha temporária.
- **Documento:** Documento de Requisitos v1.2: RF015, RF016, RF048, RF049 e RN026 reescritos; RF050, RN029 e RNF029 novos; Seção 6, item 12.
- **Situação:** fechada.

## D26 — Usuário consulta e solicita só espaços da própria IES
- **Origem:** conversa sobre o alcance do sistema em 07/10/2026 (Robson). O cenário cadastra várias IES na mesma instalação (UCSAL, UCB, PUC-Rio, PUC-SP), e o RF038 permitia ao usuário consultar "os espaços acadêmicos ativos" sem limitar por IES: lido ao pé da letra, um docente da UCSAL poderia reservar um laboratório da PUC-Rio.
- **Opções avaliadas:** (1) restringir à IES do docente; (2) deixar aberto, como o texto permite.
- **Decisão (07/10/2026, Robson):** opção 1. O usuário só consulta (RF038), solicita reserva (RF039, RF040) e solicita instalação de software (RF044, RF045) em espaços cuja IES é a mesma do CA ao qual o seu docente está vinculado. O back-end aplica a regra: filtra a consulta e recusa a solicitação de espaço de outra IES, independentemente do que o front mostra (RNF010, RNF022). Conta sem docente vinculado (o admin inicial, D15) não registra solicitações.
- **Como o back descobre a IES:** o espaço pertence a um CA (Espaços) e o docente pertence a um CA (Estrutura Acadêmica); a API pública de Estrutura Acadêmica informa a IES de um CA. Espaços e Solicitações já dependem de Estrutura Acadêmica (CA ativo, dados do solicitante), sem ciclo (D16).
- **O que não muda:** o Administrador continua com acesso a todas as IES (administração central, como no cenário), e o Colaborador continua restrito ao próprio CA (RN015).
- **Documento:** RF038 ajustado; RN030 novo; Seção 6, item 14 (v1.2).
- **Situação:** fechada.

## D27 — IES do CA fixa após o cadastro
- **Origem:** revisão do PR #79 (EST-02) em 08/10/2026. A edição do CA permitia trocar a IES. Docentes e espaços não guardam a IES: chegam a ela pelo CA. Trocar a IES do CA mudaria, de uma vez e sem aviso, a IES de todos os docentes e espaços dele, e deixaria reservas já feitas entre IES diferentes, contra o RN030 (D26).
- **Opções avaliadas:** (1) troca livre; (2) troca só sem docentes, cursos e espaços vinculados (os espaços ficam em outro módulo, e checá-los criaria um ciclo entre Espaços e Estrutura Acadêmica, D16); (3) IES fixa após o cadastro.
- **Decisão (08/10/2026, Robson):** opção 3. O CA é uma unidade da IES (a Escola, D05) e não passa para outra IES. A IES é definida no cadastro e não é editada: a edição não aceita o campo `institutionId` (400, campo desconhecido). Para corrigir uma IES informada errado, o CA é inativado e cadastrado de novo na IES certa.
- **Documento:** RF010 e RN003 (sem mudança de texto: RN003 já diz "uma única IES").
- **Situação:** fechada.

## D28 — Inativação sem cascata: recusada enquanto houver vínculos ativos
- **Origem:** revisão do PR #79 (EST-02) em 08/10/2026. O RN008 diz que um cadastro inativo não recebe vínculos novos, mas não diz o que acontece com os vínculos que já existem. Inativar o CA só trocava o status: docentes, cursos e espaços continuavam ativos, os docentes faziam login e reservavam, e o espaço seguia recebendo reservas numa Escola inativa. O mesmo acontecia com a IES e os seus CAs.
- **Opções avaliadas:** (1) nada muda, só o próprio cadastro é inativado; (2) recusar a inativação enquanto houver vínculos ativos; (3) cascata automática, inativando tudo abaixo.
- **Decisão (08/10/2026, Robson):** opção 2. A inativação é feita de baixo para cima, e o back-end recusa (422) a inativação enquanto houver vínculos ativos, informando o que falta inativar:
  - **IES:** recusada enquanto tiver CA ativo.
  - **CA:** recusada enquanto tiver docente, curso ou espaço acadêmico ativo.
- **Por que não a cascata:** inativar docente exige motivo do administrador (RN009) e tira o login (D15); inativar espaço é do colaborador, com motivo e alerta das reservas futuras (RF029, D10). Uma cascata passaria por cima dessas regras, e um clique errado derrubaria o acesso de vários docentes de uma vez.
- **Espaços sem ciclo:** Estrutura Acadêmica não pode depender de Espaços (D16). A checagem de espaços segue a inversão de dependência da D18: Estrutura Acadêmica define a porta `CenterSpacesQuery` em `academic.api` e o módulo Espaços a implementa.
- **Implementação por partes:** cada checagem entra com o card que cria o vínculo, porque antes dele o vínculo não pode existir. IES com CA ativo e CA com docente ativo: PR da D28 (a `Professor` mínima da EST-02 já tem status). CA com curso ativo: EST-03. CA com espaço ativo (porta e implementação): ESP-01.
- **Documento:** RF008, RF011, RN007, RN008 (sem mudança de texto).
- **Situação:** fechada.

## D29 — Tipo do espaço fixo após o cadastro
- **Origem:** revisão do PR #86 (ESP-01) em 09/10/2026. A edição do espaço permitia trocar o tipo (RN011). Os dados de laboratório (`spaces_computer_lab`, ESP-02) apontam para o espaço por FK composta `(space_id, space_type)`, que garante no banco que só laboratório tem tipo de computador e softwares (RN014). Trocar um laboratório para sala ou auditório violaria essa FK e deixaria tipo de computador e softwares sem laboratório.
- **Opções avaliadas:** (1) troca livre; (2) troca recusada só enquanto houver dados de laboratório, checada no service a partir do ESP-02; (3) tipo fixo após o cadastro.
- **Decisão (09/10/2026, Robson):** opção 3, pelo mesmo raciocínio da D27. O tipo é definido no cadastro e não é editado: a edição não recebe o tipo (o endpoint recusa o campo `type` com 400, campo desconhecido). Para corrigir um tipo informado errado, o espaço é inativado com motivo e cadastrado de novo. O CA do espaço também não muda (RN013).
- **Documento:** RF028 e RN011 (sem mudança de texto).
- **Situação:** fechada.

## D30 — CA do docente fixo após o cadastro
- **Origem:** implementação do EST-04 em 10/10/2026. O RF016 permite editar os dados do docente e o RN006 exige um único CA, mas nada diz se o CA pode ser trocado na edição. O docente pode ser coordenador vigente do CA ou de um curso do CA (D19), e o escopo do colaborador é o CA do docente vinculado à conta (RN015, D15). Trocar o CA levaria junto, sem aviso, essas coordenações e o escopo dos espaços.
- **Opções avaliadas:** (1) troca livre; (2) troca só para CA ativo, recusada enquanto o docente for coordenador vigente de CA ou de curso; (3) CA fixo após o cadastro.
- **Decisão (10/10/2026, Robson):** opção 3, pelo mesmo raciocínio da D27 e da D29. O CA é definido no cadastro e não é editado: a edição não aceita o campo `centerId` (400, campo desconhecido). Para transferir o docente de CA, ele é inativado com motivo (RN009) e cadastrado de novo no CA certo.
- **Documento:** RF016 e RN006 (sem mudança de texto).
- **Situação:** fechada.

## D31 — Tamanho da senha: de 8 a 72 caracteres
- **Origem:** implementação do IDA-07 em 10/10/2026. Com a D25, o próprio docente define a senha pelo link, mas nem o cenário nem o Documento de Requisitos dizem que senha é aceita. A tela do IDA-08 já prevê o erro de "senha fraca".
- **Opções avaliadas:** (1) só obrigatória, sem tamanho mínimo; (2) tamanho mínimo, sem regra de composição; (3) tamanho mínimo e composição obrigatória (maiúscula, número, símbolo).
- **Decisão (10/10/2026, Robson):** opção 2. A senha tem de **8 a 72 caracteres**, sem exigência de composição, como recomenda o NIST (SP 800-63B): regras de composição levam a senhas previsíveis e não aumentam a segurança. O limite de 72 vem do BCrypt (RNF009), que só lê 72 bytes; uma senha com acentos que passe de 72 bytes é recusada com mensagem própria. A senha chega ao back exatamente como digitada (sem sanitização nem `trim`).
- **Onde vale:** na definição da senha pelo convite (IDA-07) e pela redefinição (IDA-09), ambas pelo `POST /auth/password`. O login continua aceitando qualquer senha até 72 caracteres, para não recusar a do admin inicial (D15), que vem de variável de ambiente.
- **Documento:** RF048 e RNF009 (sem mudança de texto).
- **Situação:** fechada.

## D32 — Fluxo contínuo com meta diária, a partir de 07/10/2026
- **Origem:** o planning por sprint da D17 funcionou na Sprint 1 (fundação e modelagem). A partir de 07/10/2026, com o backlog liberado pelas dependências, o time passou a puxar os cards um a um assim que terminava o anterior, e o planning por sprint deixou de refletir o trabalho. Registrada em 11/10/2026.
- **Decisão (07/10/2026, Robson):** Kanban em **fluxo contínuo**, com meta de **cerca de 9 cards concluídos por dia** pelo time.
  - Cada dev se atribui ao card quando o puxa. Continua valendo da D17: 1 assignee por card, o assignee final é quem entregou, cards do caminho crítico primeiro, limite de 2 cards "Em andamento" por pessoa, e o Scrum Master acompanha a carga e fecha a distribuição.
  - O planning passa a ser **diário**: o Scrum Master confere o que fechou no dia, o que está bloqueado e se a carga continua equilibrada.
  - ~~As sprints viram **janelas de tempo** para o registro: o campo Sprint de um card concluído é a iteração que contém a data de conclusão (S1 01–06/10, S2 07–12/10, S3 13–14/10, S4 15–16/10).~~ (substituído em 11/10/2026, ver ajuste abaixo)
- **Substitui em parte:** D14 (divisão em mini sprints) e D17 (planning por sprint). O resto das duas continua valendo.
- **Ajuste (11/10/2026, Robson):** as sprints foram **abolidas**, inclusive como janelas de tempo para o registro. O time segue só o fluxo contínuo, em busca de cerca de 9 cards concluídos por dia. O campo Sprint do Project deixa de ser atualizado: fica com o valor do planejamento inicial e não indica quando o card foi concluído (a data de conclusão é a do fechamento da issue). Card concluído fora da sprint marcada não é corrigido. O prazo final de 16/10/2026 (D14) não muda.
- **Consequência no artefato 4 (DOC-12):** o Documento de Distribuição de Tarefas traz o método (D13, D17 e esta decisão), a distribuição por responsável, a cronologia dos cards concluídos por dia e o resumo de cada integrante por módulo, camada e entregável. Ele é gerado a partir do GitHub Project, então bate com os prints e com as funções macro do formulário (DOC-13).
- **Situação:** fechada.

---

## Pontos a conferir
- ~~O Documento de Requisitos cita itens numerados do cenário original (3.1, 10.1, 12.1). Conferir no cenário original, pois a numeração se perdeu na extração do .docx.~~ Conferido em 13/10/2026 (DOC-11): os itens 3.1, 10.1 e 12.1 existem no cenário (versão 03) com essa numeração e dizem o que a Seção 6 cita.
- ~~As instruções do projeto no Claude ainda citam os repositórios da UCSal e as decisões D01 a D11. Atualizar para refletir D12 a D17 (repositórios privados do grupo, GitHub Projects, escopo e prazo, módulos revistos e distribuição dinâmica).~~ Atualizadas em 07/10/2026: o `CLAUDE.md` cita os repositórios do grupo, o GitHub Project e as decisões D01 a D26.

## Pendências com o professor
- Nenhuma por enquanto. A D01 foi informada ao professor por mensagem; se ele vier a discordar, ajustar RN019, RN020 e a Seção 6 do documento e registrar a mudança no histórico.

## Pendências internas do grupo
- ~~**D15:** aplicar as alterações no Documento de Requisitos (inclusive a redefinição de senha, D18 e D19) e no Diagrama de Classes (DOC-11 do backlog cobre a conferência final).~~ Documento de Requisitos v1.1 aplicado em 02/10/2026; ~~falta exportar o PDF (DOC-11)~~ PDF da v1.2 exportado em 13/10/2026. Diagrama de Classes de Identidade (DOC-02) concluído em 08/10/2026.
- **D25:** Documento de Requisitos v1.2 aplicado em 07/10/2026 (PR #74). ~~Falta exportar o PDF da v1.2 (DOC-11).~~ PDF exportado em 13/10/2026 (`docs/Documento_de_Requisitos_SCEA_v1_2.pdf`). ~~No Diagrama de Classes de Identidade (DOC-02), modelar o token de senha no lugar da troca obrigatória da D15.~~ Feito em 08/10/2026 (`PasswordToken` e `TokenPurpose`, sem `mustChangePassword`).

## D33 — Caixa do Mailpit publicada em 127.0.0.1 também no modo entrega
- **Origem:** GES-09, em 11/10/2026. Com o sistema inteiro em containers, o `docker-compose.yml` base não publicava nenhuma porta do Mailpit: o convite chegava, mas ninguém conseguia abrir a caixa, e o docente cadastrado na demonstração não tinha como definir a senha (D25).
- **Opções avaliadas:** (A) o arquivo base publica a caixa web em `127.0.0.1:8025`; (B) o proxy serve a caixa em `https://localhost/mailpit/`.
- **Decisão (11/10/2026, Robson):** opção A. O Mailpit entra numa rede comum (`mailbox`) só para publicar a porta 8025 em `127.0.0.1`. O SMTP (1025) não é publicado no arquivo base: só o back-end o alcança, pela rede `mail`. Em desenvolvimento, o override segue publicando o SMTP para o back-end na IDE.
- **Motivo:** o Mailpit faz o papel do servidor de e-mail externo, que não ficaria atrás do proxy do sistema. Na opção B, qualquer um que alcançasse a porta 443 leria os e-mails de todos, e o proxy passaria a enxergar a rede `mail`.
- **Custo aceito:** a caixa é HTTP, acessível só da própria máquina; o HTTPS do RNF013 vale para a comunicação entre usuário, front e back. O Mailpit passa a ter uma rede com saída, mas não repassa e-mail para fora.
- **Consequência:** D25 detalhada neste ponto ("publicada só em `127.0.0.1`" vale para os dois modos); README (QUA-05) e roteiro da apresentação (QUA-04) usam `http://localhost:8025`.
- **Situação:** fechada.

## D34 — "Esqueci minha senha": um pedido por minuto e envio fora da requisição
- **Origem:** IDA-10 (PR #114), em 11/10/2026, achado na revisão do IDA-09. O `POST /auth/password/forgot` respondia igual existisse ou não a conta (RF050), mas aceitava pedidos sem limite e enviava o e-mail antes de responder: dava para encher a caixa de um docente e, pelo tempo de resposta, descobrir quais e-mails têm conta.
- **Opções avaliadas para o envio:** (1) assíncrono só no "esqueci minha senha"; (2) assíncrono em todos os links (convite, reenvio pelo administrador e redefinição).
- **Decisão (11/10/2026, Robson):** opção 1.
  - **Limite:** um pedido aceito por conta a cada **1 minuto**. O pedido repetido dentro do intervalo recebe o mesmo `204`, não gera token nem e-mail, e o link já enviado continua válido. O reenvio pelo administrador (RF049) não entra no limite.
  - **Onde fica o limite:** em memória, no back-end (RNF022). Zera quando o back-end reinicia e vale por instância, o que basta para a instalação única da 1ª unidade.
  - **Envio:** o e-mail do "esqueci minha senha" sai em outra thread, depois do commit. O convite do cadastro e o link pedido pelo administrador continuam sendo enviados antes da resposta.
- **Motivo:** o tempo de resposta só revela conta no "esqueci minha senha", que é a única rota pública. No cadastro e no reenvio, quem chama é o administrador, e a resposta precisa poder dizer se o e-mail saiu (RN029, card IDA-11).
- **Custo aceito:** se o back-end cair entre o commit e o envio, o e-mail do "esqueci" se perde; o usuário pede de novo depois de 1 minuto. A falha de envio continua na auditoria (`LINK_NOT_SENT`).
- **Consequência:** D25 detalhada neste ponto ("Esqueci minha senha"). Documento de Requisitos sem mudança de texto (RF050, RN026, RN029).
- **Situação:** fechada.

## D35 — RN017 na edição da reserva: a data de uso conta a partir do dia da edição
- **Origem:** SOL-03 (PR #121), revisão em 12/10/2026. A RN017 diz que a data de uso não pode ser anterior à **data da solicitação**. No cadastro, a data da solicitação é o próprio dia, então a regra equivale a "de hoje em diante". Na edição (RF040) as duas datas se separam: a data da solicitação continua sendo a do cadastro, e a regra, lida ao pé da letra, deixaria remarcar a reserva para um dia que já passou.
- **Exemplo:** pedido feito em 01/10 para 13/10. Em 05/10 o docente tenta mudar a data de uso para 03/10. Pela letra da RN017 passaria (03/10 é depois de 01/10), mas é uma reserva para o passado.
- **Opções avaliadas:** (1) na edição, comparar com o dia da edição; (2) seguir a letra e comparar com a data da solicitação original.
- **Decisão (12/10/2026, Robson):** opção 1. Na edição, a data de uso não pode ser anterior ao dia em que a edição é feita. A data da solicitação não muda com a edição (D06). O cadastro (RF039) segue como estava.
- **Onde fica a regra:** na entidade `Reservation` (`reschedule`), como as demais regras de data (D24). O `CHECK` do banco (`usage_date >= request_date`) continua válido, porque o dia da edição nunca é anterior à data da solicitação.
- **O que não muda:** o horário já passado no mesmo dia continua aceito, no cadastro e na edição; a RN017 trata só da data. O cancelamento não olha a data de uso.
- **Consequência:** a solicitação de instalação de software não tem data de uso, então a decisão vale só para a reserva. Documento de Requisitos sem mudança de texto (RN017, RF040).
- **Situação:** fechada.

## D36 — Concorrência na aprovação de reserva: trava da solicitação e trava por espaço e data
- **Origem:** SOL-05 (PR #123), revisão em 12/10/2026. O RNF025 exige controle transacional e de concorrência na aprovação, sem dizer como; o card citava "lock por espaço/data ou constraint de exclusão".
- **Opções avaliadas:** (1) constraint de exclusão no banco (`EXCLUDE USING gist` sobre espaço, data e faixa de horário das reservas aprovadas); (2) travas dentro da transação da aprovação.
- **Decisão (12/10/2026, Robson):** opção 2, com duas travas, as duas liberadas no commit ou no rollback.
  - **Trava da solicitação** (`SELECT ... FOR UPDATE`, `ReservationRepository.findByIdForUpdate`): toda operação que muda uma solicitação de reserva lê a linha com essa trava. Vale para aprovar e também para **editar e cancelar** (RF040, RF041); as próximas (reprovar, confirmar liberação) seguem a mesma regra. A **solicitação de software** segue a mesma regra desde o SOL-09 (`SoftwareRequestRepository.findByIdForUpdate`), para que a aprovação do SOL-10 já encontre editar e cancelar protegidos. Quem chega depois espera, enxerga o status que o primeiro deixou e é recusado pela entidade (RN022, RN024).
  - **Trava do par espaço e data** (`pg_advisory_xact_lock`, com chave derivada do espaço e da data): duas aprovações do mesmo espaço e dia rodam uma depois da outra, e a segunda já enxerga a primeira aprovada (RN019). A trava de linha sozinha não cobre esse caso: quando ainda não existe reserva aprovada no dia, não há linha para travar.
- **Por que não a constraint de exclusão:** misturar igualdade (espaço, data) com faixa de horário exige a extensão `btree_gist`, que precisa de superusuário para ser criada; o usuário do back-end não é superusuário (`docker/postgres/init/01-create-app-user.sh`) e as migrations rodam com ele.
- **Exemplo do que a trava da solicitação evita:** o colaborador aprova e, no mesmo instante, o docente cancela. Sem a trava no cancelamento, os dois recebiam sucesso e a reserva ficava Cancelada depois de aprovada, com um registro de aprovação na auditoria. Com a trava, o cancelamento espera, vê "Aprovada" e é recusado (422).
- **Custo aceito:** não há uma segunda barreira no banco contra sobreposição; a garantia está no service, e o `ReservationApprovalConcurrencyTest` a prova no PostgreSQL real (duas aprovações sobrepostas, cancelamento e edição durante a aprovação). Duas chaves de trava iguais para pares diferentes (colisão do hash, rara) só fazem uma aprovação esperar a outra; nunca dão resposta errada.
- **Documento:** RNF025, RN019, RN020, RN022, RN024. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.

## D37 — Identidade visual e biblioteca de componentes do front
- **Origem:** início das telas dos módulos, em 12/10/2026 (Robson). O front tinha cores e espaçamentos fixos em cada `.scss` (cinco azuis e três anéis de foco diferentes), a fonte declarada não era carregada, e as telas que faltavam (listagens com filtro, formulários, aprovações) pediam tabela, seletor de data e diálogo.
- **Opções avaliadas:** (1) seguir com componentes feitos à mão; (2) PrimeNG 22; (3) Angular Material 22.
- **Decisão (12/10/2026, Robson):** opção 3. O front adota o **Angular Material 22** vestido com a identidade visual do SCEA:
  - **Tokens:** cor, espaço, raio, sombra e fonte são variáveis CSS em `src/styles/_tokens.scss`. As telas não usam valor fixo; as cores de sistema do Material apontam para os tokens (`src/styles/_material.scss`).
  - **Tema claro e escuro:** os mesmos tokens com dois conjuntos de valores. O escuro entra pela preferência do sistema operacional ou pela escolha do usuário, guardada no navegador.
  - **Marca:** o símbolo é uma grade de horários de 3 × 3 com uma célula dupla em âmbar (a reserva). Títulos em Archivo e texto em IBM Plex Sans, as duas com licença aberta e servidas pelo próprio front, sem CDN.
  - **Componentes próprios** para o que o Material não tem: aviso, selo de status e cabeçalho de página.
- **Por que não o PrimeNG:** a partir da versão 22 ele exige chave de licença. A licença gratuita cobre até 4 desenvolvedores por organização, é renovada a cada 12 meses e a chave ficaria no código; sem chave válida a biblioteca pode exibir um aviso de licença na tela. A versão 21, de licença MIT, exige Angular 21, e o projeto está no 22.
- **Custo aceito:** o carregamento inicial do front sobe para cerca de 610 kB (o limite de aviso do build passou de 500 kB para 750 kB); `app-form-field` e o diálogo de confirmação feitos à mão no GES-08 foram substituídos pelos equivalentes do Material.
- **Documento:** RNF018 (o Angular Material é uma biblioteca Angular) e RNF001, RNF003 a RNF005 (layout e padrões de interface). Documento de Requisitos sem mudança de texto. O livro da identidade fica em `docs/identidade-visual/` (PDF, com o HTML e o CSS de origem).
- **Situação:** fechada.

## D38 — Inativação de espaço: confirmação no mesmo endpoint e reservas mantidas (complementa a D10)
- **Origem:** ESP-05, em 12/10/2026. A D10 manda alertar o colaborador sobre as reservas afetadas e exigir confirmação, mas não diz como a API recebe a confirmação, o que conta como reserva "futura" nem o que acontece com as reservas depois.
- **Decisão (12/10/2026, Robson):**
  - **Confirmação no mesmo endpoint.** `PATCH /spaces/{id}/deactivate` recebe `reason` e `confirmed`. Sem `confirmed: true`, nada é alterado e a resposta (200) traz `deactivated: false` e as reservas afetadas; com `confirmed: true`, o espaço é inativado e a resposta traz `deactivated: true` e a mesma lista. A prévia não é um erro: o motivo, o CA do colaborador (RN015) e o status do espaço são conferidos nos dois casos.
  - **Confirmação sempre exigida**, mesmo sem reserva afetada (RNF004).
  - **Reserva "futura"** é a reserva **Aprovada** com data de uso de hoje em diante, contando o dia de hoje inteiro. Finalizadas, pendentes, reprovadas e canceladas ficam de fora.
  - **As reservas afetadas continuam Aprovadas.** A inativação não cancela nem altera solicitações (mesma linha da D28, sem cascata); o colaborador é quem avisa os solicitantes. Novas solicitações e aprovações no espaço inativo já são recusadas (RN018).
- **Opção descartada:** responder 409 com a lista no corpo do erro. O corpo de erro do `PADRAO_API.md` não tem lugar para a lista, e pedir a prévia não é uma falha.
- **Custo aceito:** uma reserva aprovada entre a prévia e a confirmação não aparece na prévia; aparece na lista da resposta confirmada. Não há trava entre a inativação e a aprovação.
- **Documento:** RF029, RNF004; D10, D18. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.

## D39 — Consulta de espaços do usuário: intervalo dos períodos, solicitante oculto e conta sem docente
- **Origem:** ESP-06, em 12/10/2026. O RF038 pede a consulta dos espaços ativos com recursos e "períodos já reservados", sem dizer de qual intervalo, se o usuário vê quem reservou nem o que responder à conta sem docente (RN030).
- **Decisão (12/10/2026, Robson):**
  - **Rota própria do perfil Usuário:** `GET /spaces/catalog`. `GET /spaces` continua do Colaborador, com outro formato.
  - **Intervalo dos períodos reservados:** `from` e `to` opcionais. Sem `from`, vale hoje; sem `to`, não há limite. Para um dia só, `from = to`. Entram só as reservas **Aprovadas** (as Finalizadas já liberaram o período, D01).
  - **Quem reservou não aparece:** cada período traz só data, hora inicial e hora final. O usuário precisa saber quando o espaço está ocupado, não por quem.
  - **Conta sem docente ativo:** 422 com a mesma mensagem da consulta de disponibilidade (SOL-08), em vez de lista vazia, para o usuário saber o motivo.
  - **Laboratório de informática:** `computerLab: true` quando o laboratório tem tipo de computador registrado; o `id` do espaço é o `computerLabId` da solicitação de software.
- **O que não muda:** disponível ou indisponível para uma faixa de horário continua em `GET /reservations/availability` (SOL-08).
- **Documento:** RF038, RN020, RN030; D01, D18, D26. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.

## D40 — Relatórios do colaborador e do usuário: data do período e status incluídos
- **Origem:** SOL-12, em 13/10/2026 (PR #137). O RF037 e o RF047 pedem "filtro por período" sem dizer qual data é comparada, e o RF037 fala em solicitações "aprovadas e reprovadas", sem dizer o que acontece com as que já passaram de Aprovada para Finalizada ou Instalada.
- **Decisão (13/10/2026, Robson):**
  - **O período compara com a data da solicitação** (`requestDate`), nos dois relatórios, com `from` e `to` obrigatórios e incluídos no intervalo. É a única data que toda solicitação tem: Pendente e Cancelada não têm data de análise, e solicitação de software não tem data de uso. Exemplo: reserva pedida em 28/09 e reprovada em 02/10 aparece no relatório de setembro.
  - **Relatório do colaborador (RF037):** entram as solicitações **Aprovadas, Reprovadas, Finalizadas e Instaladas** dos espaços do seu CA. Finalizada e Instalada foram aprovadas antes de chegar ao status final (D11), então continuam no relatório depois da liberação ou da instalação. Pendentes e Canceladas ficam de fora, porque não foram analisadas.
  - **Relatório do usuário (RF047):** entram as próprias solicitações em qualquer status.
- **Documento:** RF037, RF047, RNF006; D06, D08, D11, D16. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.

## D41 — Relatórios do administrador: identificação de quem emite e conteúdo
- **Origem:** EST-09, em 13/10/2026. A RN010 pede "a identificação do administrador responsável", mas o administrador inicial não é docente e não tem nome cadastrado (D15); o token traz só o id da conta. O RF023 e o RF024 pedem relatórios "completos", sem dizer se os registros inativos e o histórico de cargos entram.
- **Decisão (13/10/2026, Robson):**
  - **Quem emitiu:** o **e-mail de login** da conta, que toda conta tem, e o **nome do docente** quando o administrador também é docente. A data e hora de emissão vêm do relógio da aplicação; no PDF aparecem no fuso da instituição.
  - **Sem filtro, com inativos:** os dois relatórios trazem todos os registros, ativos e inativos, com o status de cada um. Não há filtro por período, IES ou status.
  - **Só os vínculos vigentes:** reitor, pró-reitores e coordenadores atuais. O histórico de quem já ocupou cada cargo, o motivo da inativação do docente e os perfis de acesso ficam de fora; o RF024 pede só o vínculo do docente com o CA.
  - **Emitir relatório não entra na auditoria:** a D08 lista autenticação, inclusão, alteração, inativação, aprovação e reprovação.
  - **Rotas:** `GET /academic-reports/structure` e `/professors`, com os equivalentes `.pdf`, no módulo Estrutura Acadêmica (D16), só para o Administrador.
- **Consequência no código:** `AccountsApi.findLoginEmail`, para Estrutura Acadêmica saber o e-mail da conta sem acessar os internos de Identidade; o desenho do PDF, antes dentro de Solicitações (SOL-12), passou para `shared.pdf.PdfTextWriter`.
- **Documento:** RF023, RF024, RN010, RNF006; D08, D15, D16. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.

## D42 — RNF024: o que são "condições normais de uso" na medição dos tempos
- **Origem:** QUA-01, em 13/10/2026. O RNF024 pede resposta em até 3 segundos em 95% das requisições de consulta e cadastro "em condições normais de uso", sem dizer quantos usuários, que volume de dados nem onde se mede.
- **Decisão (13/10/2026, Robson):**
  - **Um usuário por vez:** as requisições são feitas em sequência, sem acessos simultâneos. Não é teste de carga.
  - **Amostras:** 30 repetições de cada consulta; cada cadastro da estrutura uma vez por execução, e o pedido e o cancelamento de reserva 10 vezes cada.
  - **Onde se mede:** no modo entrega (D22, D23), pelo endereço público, com o tempo total visto por quem chama (TLS e proxy incluídos), no mesmo computador do sistema.
  - **Base:** os dados do próprio roteiro somados aos que já estiverem no banco. Volumes grandes não são medidos.
  - **Critério:** o percentil 95 das consultas, o dos cadastros e alterações e o de todas as requisições da execução ficam em até 3 segundos. O login entra só no total: não é consulta nem cadastro.
- **Consequência no código:** `scripts/verify-main-flow.sh`, que percorre o fluxo principal com os três perfis e mede os tempos; nenhuma mudança no sistema. Resultado e limites em `docs/TESTE_PONTA_A_PONTA.md`.
- **Documento:** RNF024. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.

## D43 — Rotas do front em inglês e fim da entrada "Identidade"
- **Origem:** QUA-01, teste manual de 14/10/2026. As rotas do front estavam mistas: o módulo em inglês (`/academic`, `/requests`) e as telas em português (`/academic/docentes/novo`, `/requests/reservas/:id/editar`, `/definir-senha`). O menu "Identidade" abria um componente vazio do esqueleto do GES-07: o que o administrador faz sobre contas (perfis, convite, redefinição de senha) ficou na página do docente (EST-08), e o back não tem rota que liste contas.
- **Decisão (14/10/2026, Robson):**
  - **Tudo em inglês:** todos os caminhos de rota do front, como o código (D20). Os textos da tela seguem em pt-BR. Exemplos: `/academic/professors/new`, `/requests/reservations/:id/edit`, `/requests/reservation-review`, `/set-password`, `/forgot-password`, `/style-guide`.
  - **Endereços antigos:** `/definir-senha` e `/esqueci-senha` redirecionam para os novos, mantendo o `token`, para os convites já enviados continuarem valendo. As demais rotas antigas não têm redirecionamento.
  - **Link do e-mail:** o back passa a montar `SCEA_FRONT_URL/set-password?token=...` no convite e na redefinição.
  - **Sem "Identidade" no menu:** `/identity` redireciona para `/academic/professors`. A pasta `identity` do front continua com o login, as telas de senha, o acesso negado e o serviço de contas.
- **Consequência no código:** rotas, `routerLink` e testes do front (QUA-06, FRONT); `PasswordLinkMailer.PASSWORD_PATH` e os testes do e-mail no back.
- **Documento:** D20, D25. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.

## D44 — Contas de exemplo da apresentação criadas por script, pelo fluxo do convite
- **Origem:** QUA-04, em 15/10/2026. A apresentação precisa de uma conta pronta de cada perfil, mas o seed do cenário (EST-06) cria só IES, CAs e cursos. A conta do docente nasce sem senha e só ganha senha pelo link do convite (D25).
- **Opções avaliadas:** (1) estender o `DemoDataSeeder` com docentes e contas já com senha, o que exigiria gravar a senha por fora do convite e contornaria a D25; (2) um script que, com o sistema no ar, cadastra pela API e define cada senha pelo link do convite lido na caixa do Mailpit.
- **Decisão (15/10/2026, Robson):** opção 2.
  - **`scripts/prepare-demo.sh`:** com o sistema no modo entrega e o seed carregado, cadastra os docentes de exemplo no CCET (um Colaborador, que também é Usuário, e um só Usuário), define as senhas pelo convite, cria os espaços do colaborador e deixa solicitações pendentes para a análise ao vivo.
  - **Idempotente:** o que já existe é reaproveitado e nada é duplicado.
  - **Senha comum de demonstração:** fictícia, configurável por variável de ambiente e escrita no roteiro.
  - **Cadastro ao vivo reduzido:** o obrigatório é PUC-Rio → CTC → Ciência da Computação (IES → CA → curso); CHUM entra se houver tempo; PUC-SP, CCSA, CTCH e Engenharia de Controle e Automação ficam listados no roteiro como do cenário, não cadastrados. O enunciado pede "algumas" IES e CAs ao vivo (D06).
- **Motivo:** as regras, a auditoria e o convite valem como num uso real; o seed continua só com a estrutura e sem senhas.
- **Consequência no código:** `scripts/prepare-demo.sh` e `docs/ROTEIRO_APRESENTACAO.md`; nenhuma mudança no sistema.
- **Documento:** D06, D25. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.

## D45 — Camadas dentro do módulo, e não Clean Architecture
- **Origem:** preparação da apresentação, em 17/10/2026, ao escrever os objetivos da arquitetura no `GUIA_DO_SISTEMA.md` (seção 3). A escolha existia desde o esqueleto do monolito (GES-03, 05/10/2026), mas não estava registrada.
- **Opções avaliadas:** (1) Clean Architecture dentro de cada módulo, com domínio sem framework, casos de uso e adaptadores, e entidade de domínio separada da entidade JPA; (2) as camadas do RNF027 (controle, serviço e persistência), com a regra de negócio na própria entidade JPA.
- **Decisão (17/10/2026, Robson, registrando a escolha do GES-03):** opção 2.
- **Motivo:** o objetivo é a separação entre módulos (D16), já garantida pelo `ModuleBoundariesTest` (QUA-03), e a Clean Architecture organiza o interior do módulo, sem reforçar essa separação. Isolar o domínio do Spring e do PostgreSQL não é objetivo, porque os dois são restrições (RNF019, RNF020). A opção 1 dobraria o código de persistência (entidade de domínio, entidade JPA, mapeador, interface e implementação do repositório) para uma equipe de quatro com prazo até 16/10/2026. A regra na entidade continua testável sem banco.
- **Consequência no código:** nenhuma mudança. As entidades ficam em `persistence/`, com as anotações JPA e os métodos de regra (por exemplo, `Space.deactivate`). A inversão de dependência é usada entre módulos (D18).
- **Documento:** RNF027, D16, D18. Documento de Requisitos sem mudança de texto.
- **Situação:** fechada.


---

# 2ª unidade — arquitetura em microsserviços

## D46 — Orquestrador separado do gateway
- **Origem:** enunciado da 2ª unidade (composição por orquestração, API Gateway, Service Discovery, pelo menos 4 microsserviços), na reunião de planejamento de 24/11/2026.
- **Opções avaliadas:** (1) as sagas dentro do gateway; (2) um orquestrador próprio, só para as operações que escrevem em mais de um serviço; (3) um orquestrador no caminho de todas as operações.
- **Decisão (24/11/2026, Robson):** opção 2. O gateway só roteia (e confere o token, D49); o orquestrador (porta 8090) coordena as **4 sagas**: cadastro, edição com troca de e-mail e inativação de docente (academic + identity) e instalação de software (spaces + requests). Toda operação de um serviço só vai **direto do gateway ao serviço**.
- **Motivo:** o gateway fica simples e sem regra; o orquestrador tem um papel só, fácil de explicar e de testar; e as operações de um serviço não pagam uma chamada a mais.
- **Consequência no código:** rotas das sagas no gateway antes das genéricas (`order: -10`, INF-02); pacote `orchestrator.saga` e clientes em `orchestrator.client` (ORQ-01 a ORQ-04).
- **Situação:** fechada.

## D47 — Leituras entre serviços por chamada direta, em rotas `/internal`
- **Origem:** levantamento das dependências do monólito em 24/11/2026: os módulos se liam pelas interfaces `*Api` (D16).
- **Decisão (24/11/2026, Robson):** cada interface `*Api` vira um conjunto de rotas `/internal/**` no serviço dono, chamadas por clientes `@HttpExchange` com `RestClient` `@LoadBalanced` (o nome do serviço resolvido no Eureka). O gateway **nunca** expõe `/internal/**` (lista branca de rotas, com bloqueio explícito, INF-02). As **escritas** em mais de um serviço ficam com o orquestrador (D46).
- **Contratos:** os de academic e identity estão implementados (EST-05, IDA-04); os de spaces e requests, usados pelo ORQ-05 e pelo academic, foram **definidos pelo Robson para o Henrique implementar** (ESP-03, SOL-03), no `docs/CONTRATOS_INTERNOS.md`.
- **Consequência no código:** `InternalProfessorController` (academic), `InternalAccountController` e `InternalTokenController` (identity); `HttpAccountsApi` e `HttpCenterSpacesQuery` no academic (EST-04), sem mudar o código que usa as interfaces.
- **Situação:** fechada.

## D48 — Auditoria por outbox e RabbitMQ, mantendo a D08
- **Origem:** no monólito, o log era gravado na mesma transação da operação (D08). Com o audit em outro serviço, publicar direto no RabbitMQ perderia o evento se ele estivesse fora do ar no momento.
- **Opções avaliadas:** (1) chamada HTTP ao audit-service; (2) publicar direto no RabbitMQ; (3) **outbox**: gravar o evento numa tabela do próprio serviço, na mesma transação, e publicar depois.
- **Decisão (24/11/2026, Robson):** opção 3, com os detalhes fechados nos cards:
  - **Publicação (EST-06, IDA-05):** o ouvinte do `AuditEvent` grava em `audit_outbox` na transação da operação; uma tarefa a cada 2 s publica na exchange `scea.audit` (topic) com a chave `<serviço>.<Entidade>` e só marca como enviado com a **confirmação do RabbitMQ e a entrega a uma fila** (publisher confirms e `mandatory`). RabbitMQ fora não perde evento nem desfaz a operação; o health dos serviços não depende do RabbitMQ.
  - **Consumo (AUD-02):** o audit-service declara a fila durável `audit.events` (ligada com `#`) e a de descarte `audit.events.dlq`; o **id do log é o `eventId`**, então a entrega repetida (a outbox entrega "pelo menos uma vez") não duplica; chaves sensíveis são descartadas como no monólito; mensagem que nunca vira log vai para a DLQ, e falha passageira volta para a fila.
- **Consequência no código:** pacote `shared/audit/outbox` (igual em academic e identity), `audit.messaging` no audit-service; contrato da mensagem no README do audit-service.
- **Situação:** fechada. Demonstrada com o RabbitMQ parado e religado (EST-06, IDA-05; roteiro no QUA-03).

## D49 — Token conferido no gateway e `professorId` no token
- **Origem:** no monólito, o `TokenVersionValidator` conferia a versão da conta (logout, perfil retirado, conta inativa) em toda requisição. Só o identity-service tem a tabela de contas.
- **Decisão (24/11/2026, Robson; detalhes em 27/11/2026):**
  - o **gateway** confere assinatura HS256, validade e emissor **sem rede** e pergunta a versão ao identity em `GET /internal/tokens/current`, com o mesmo token (INF-03, IDA-03): revogado → 401; identity fora do ar → 503 (não 401, para o front não mandar o usuário ao login por uma falha que não é dele); sem cache, para o logout valer na próxima requisição;
  - cada serviço continua conferindo assinatura e validade (resource server); o identity confere também a versão, porque é dono das contas;
  - o token de uma conta de docente traz o `professorId`.
- **Limite conhecido:** chamando um serviço direto na porta dele, sem o gateway, um token revogado ainda passa; os serviços ficam em `127.0.0.1` atrás do gateway (D51).
- **Consequência no código:** `TokenCheckFilter` e `ApiErrorResponses` (gateway); `InternalTokenController`, `TokenService` (identity).
- **Situação:** fechada.

## D50 — Cada serviço traz o próprio PostgreSQL
- **Decisão (24/11/2026, Robson):** cada serviço tem o próprio banco no **seu** repositório (`compose.yaml`, portas 5433 academic, 5434 identity, 5435 spaces, 5436 requests, 5437 audit), com as migrations da pasta do módulo no monólito. Nenhum serviço lê a tabela de outro. O `compose.yaml` do ORCHESTRATOR tem só a infraestrutura comum (RabbitMQ e Mailpit).
- **Consequência no código:** chaves entre serviços são só ids, sem FK (já era a regra da D16).
- **Situação:** fechada.

## D51 — Gateway na 8080 com os caminhos do monólito
- **Decisão (24/11/2026, Robson):** o API Gateway (Spring Cloud Gateway, WebFlux) ocupa a porta 8080 e expõe **os mesmos caminhos** do monólito; o proxy de desenvolvimento do front da 1ª unidade (`/api` → `localhost:8080`) continua igual, e **o front funciona sem nenhuma mudança**. O CORS do monólito fica só no gateway. Só o `/actuator/health` é exposto (o `/actuator/gateway` também cria rotas).
- **Consequência no código:** `application.yml` do gateway (INF-02); o front da 1ª unidade testado de ponta a ponta no Chrome headless a cada card.
- **Situação:** fechada.

## D52 — Implementações temporárias com 503 até os clientes HTTP
> **Encerrada em 27/11/2026 pelo EST-04**, que trocou as implementações temporárias pelos clientes HTTP de verdade (D47).
- **Origem:** EST-02, em 26/11/2026. O módulo academic foi migrado antes de existirem as rotas do identity e do spaces.
- **Decisão (26/11/2026, Robson):** `PendingAccountsApi` e `PendingCenterSpacesQuery` respondiam **503** a tudo que dependia do outro serviço (só a lista de ids de conta respondia "nenhuma"), sem deixar operação pela metade nem decidir no chute (por exemplo, nunca liberar a inativação de um CA sem saber dos espaços, D28).
- **Situação:** encerrada.

## D53 — Docente e conta em serviços separados, coordenados pelas sagas
- **Origem:** EST-02 e EST-05, em 26/11/2026. No monólito, docente e conta nasciam, mudavam de e-mail e eram inativados na mesma transação (D15).
- **Decisão (26/11/2026, Robson):** o academic cuida só do docente e oferece cada passo com o seu "desfazer" em rotas internas; o orquestrador chama academic e identity na ordem e compensa se a conta falhar (ORQ-02 a ORQ-04). As escritas públicas de docente saíram do academic (o gateway as manda ao orquestrador); no academic, a `AccountsApi` ficou só com as leituras (EST-04).
- **Consequência no código:** `ProfessorRegistrationSaga`, `ProfessorUpdateSaga`, `ProfessorDeactivationSaga`; `InternalProfessorController`.
- **Documento:** substitui em parte a D15.
- **Situação:** fechada.

## D54 — Rotas `/internal` exigem token válido, de qualquer perfil, repassado por quem chama
- **Origem:** IDA-03, em 27/11/2026: as portas dos serviços ficam abertas em `127.0.0.1` e o gateway não expõe `/internal`, mas faltava dizer como as rotas internas se protegem.
- **Opções avaliadas:** (1) token do usuário repassado pelo serviço que chama; (2) rotas abertas, confiando só no gateway; (3) um segredo próprio entre serviços.
- **Decisão (27/11/2026, Robson):** opção 1. O gateway repassa o token que recebeu; o orquestrador e o academic repassam o da requisição que estão atendendo (interceptor dos clientes); não há checagem de perfil, porque quem chama é um serviço agindo pelo usuário. Declarado com `@PreAuthorize(AccessProfiles.AUTHENTICATED)`, para o teste que exige perfil em toda rota continuar valendo.
- **Limite conhecido:** uma chamada fora de uma requisição de usuário não teria token para repassar; nenhuma existe hoje.
- **Situação:** fechada.

## D55 — Compensação é um registro novo; a edição é desfeita inteira
- **Origem:** EST-05 e ORQ-03, em 26 e 27/11/2026.
- **Decisão (26 e 27/11/2026, Robson):**
  - toda compensação gera um **log novo** com os tipos que já existem (apagar o docente recém-criado e reativar viram `UPDATE`), e o log do passo original fica (D08); o histórico de situação (RF018) também só cresce: a reativação acrescenta uma entrada "Inativação desfeita…";
  - só se apaga um docente ainda como foi cadastrado (sem histórico e sem coordenação);
  - a compensação da **edição regrava todos os dados de antes**, lidos antes do passo, e não só o e-mail: no monólito a transação desfazia tudo.
- **Situação:** fechada.

## D56 — Regras comuns das sagas
- **Origem:** ORQ-01 e ORQ-02, em 27/11/2026.
- **Decisão (27/11/2026, Robson):**
  - a **validação** do corpo fica só no serviço dono (RNF022); o orquestrador só recusa campo desconhecido, como o monólito;
  - o **erro de um serviço** chega ao front com o mesmo status e o mesmo `ApiError`, trocando o `path` interno pelo público; serviço inacessível → 503 "nada foi alterado";
  - **compensação que falha** → 500 com a mensagem para o administrador e log de erro com o id (o limite de toda saga);
  - **tempo esgotado** num passo é tratado como falha e compensado, **sem retry** (um retry poderia criar a conta duas vezes).
- **Consequência no código:** `ServiceCallInterceptor`, `ServiceErrorHandler`, `SagaIncompleteException`; cliente HTTP do JDK, porque o `HttpURLConnection` não envia PATCH.
- **Situação:** fechada.

## D57 — Sistema inteiro com um comando
- **Origem:** INF-05, em 27/11/2026: oito aplicações e a infraestrutura precisam subir na ordem certa para a apresentação.
- **Decisão (27/11/2026, Robson):** `scripts/start.sh` (e `stop.sh`, `status.sh`) do ORCHESTRATOR roda o `.jar` de cada aplicação a partir da pasta dela, sobe antes o banco pelo `compose.yaml` dela (o `.jar` não traz o `spring-boot-docker-compose`), espera health e registro no Eureka, e segue a ordem infraestrutura → discovery → **audit** (cria a fila) → academic, identity, spaces, requests → orquestrador → **gateway** (por último). Serviço sem repositório na pasta é pulado com aviso; porta ocupada por outro programa para o script antes de subir.
- **Situação:** fechada.

## D58 — Falha provocada só para demonstrar a compensação da instalação
- **Origem:** QUA-02, em 28/11/2026: o card pede a falha provocada e o estado final de cada saga. Três sagas falham com ações reais (e-mail que já é login → 409; identity parado → 503), mas nenhuma ação do usuário faz o passo 3 da instalação falhar: o requests confere no passo 1 as mesmas regras que confere no 3, e o spaces aceita software repetido.
- **Opções avaliadas:** (1) parar o spaces: falha logo no 1º software, sem nada a desfazer; (2) mostrar só o teste com serviços falsos (`SoftwareInstallationRoutesTest`), sem o estado nos serviços reais; (3) uma falha provocada no orquestrador, desligada por padrão.
- **Decisão (28/11/2026, Robson):** opção 3. Com `--scea.demo.fail-step=installation.mark-installed` na subida, o cliente do requests responde ao passo 3 o mesmo 503 de "serviço indisponível", sem chamar o serviço; os passos 1 e 2 são reais. Qualquer outro valor impede a subida; vazio (o padrão do `start.sh`) usa o cliente de verdade. Nunca é ligada por HTTP.
- **Consequência no código:** `orchestrator.client.DemoFailure`, aplicada em `ClientsConfig.requestsClient`; o `scripts/verify-sagas.sh` reinicia o orquestrador com a propriedade e depois sem ela (`start_app` e `stop_pid` foram para o `lib.sh`).
- **Situação:** fechada.

## Histórico de mudanças
- **30/11/2026 — QUA-02 ajustado, sem decisão nova:** a falha da inativação (ORQ-04) no `scripts/verify-sagas.sh` deixou de ser o identity-service parado, que a origem da D58 cita: desde o EST-04 o academic pede ao identity o id da conta para montar a resposta do passo 1, então com o identity parado o passo 1 já responde 503 e não há o que compensar. A falha passou a ser um docente sem conta, cadastrado direto no academic: o identity responde 404 e o academic reativa o docente.
- **28/11/2026 — D58 nova (QUA-02):** falha provocada no passo 3 da saga da instalação, só por propriedade na subida do orquestrador, para demonstrar a compensação com os serviços reais; `scripts/verify-sagas.sh` prova as 4 compensações.
- **28/11/2026 — D44 aplicada na 2ª unidade (QUA-04):** `scripts/prepare-demo.sh` do ORCHESTRATOR faz o mesmo que o da 1ª unidade, chamando o gateway (8080): os docentes de exemplo passam pela saga do cadastro (ORQ-02) e definem a senha pelo convite do Mailpit. Como o `start.sh` não liga o perfil `demo` do academic, o script cadastra pela API a UCSAL e o CCET quando não existem, com os mesmos dados do seed. Nenhuma decisão nova.
- **27/11/2026 — D46 a D57 registradas (DOC-01):** as decisões da arquitetura em microsserviços, tomadas de 24/11 a 27/11/2026. D52 encerrada pelo EST-04. Marcadas no topo: D08 (mantida pela D48), D09 (complementada pela D49 e D54), D15 (parcialmente substituída pela D53), D16 (cumprida pela D47 e D50) e D23 (não refeita na 2ª unidade).
- **17/10/2026 — D45 nova:** camadas do RNF027 dentro de cada módulo, e não Clean Architecture; registra a escolha feita no GES-03. Seção 3 do `GUIA_DO_SISTEMA.md`, "Objetivos da arquitetura", criada.
- **15/10/2026 — Artefatos prontos para o envio (DOC-14):** o Documento de Distribuição de Tarefas (`docs/Distribuicao_de_Tarefas_SCEA_GR2.pdf`, 8 páginas, cerca de 0,5 MB) e o `docs/FUNCOES_MACRO_FORMULARIO.md` foram gerados de novo a partir do GitHub Project, com 83 cards concluídos de 84 (só o DOC-14 aberto). Os 5 integrantes conferiram e aprovaram o próprio parágrafo das funções macro. Nenhuma decisão nova.
- **15/10/2026 — D44 nova:** contas de exemplo da apresentação criadas pelo `scripts/prepare-demo.sh`, com a senha definida pelo link do convite; cadastro ao vivo reduzido a PUC-Rio → CTC → Ciência da Computação, com CHUM se houver tempo (QUA-04).
- **14/10/2026 — D43 nova:** rotas do front em inglês, com `/definir-senha` e `/esqueci-senha` redirecionando para `/set-password` e `/forgot-password`; o link do e-mail usa `/set-password`; a entrada "Identidade" sai do menu (QUA-06).
- **13/10/2026 — D42 nova:** na medição do RNF024, "condições normais de uso" é um usuário por vez, no modo entrega, com 30 amostras de cada consulta e a base do roteiro; não é teste de carga (QUA-01).
- **13/10/2026 — Funções macro por integrante (DOC-13):** `docs/FUNCOES_MACRO_FORMULARIO.md` traz o texto do formulário para cada integrante, derivado dos 79 cards concluídos até a data, com os cards que sustentam cada frase e as contagens por módulo, camada e entregável (D17). Usa os mesmos dados do Documento de Distribuição de Tarefas. Nenhuma decisão nova.
- **13/10/2026 — Documento de Distribuição de Tarefas gerado (DOC-12):** `docs/Distribuicao_de_Tarefas_SCEA_GR2.pdf`, com 8 páginas e cerca de 0,5 MB (limite: 10 MB), gerado a partir do GitHub Project como prevê a D32: método, equipe, cronologia por dia, resumo por integrante e cards por responsável, sem a coluna Sugestão. Retrato de 13/10/2026, com 78 cards concluídos de 84; é gerado de novo antes do envio (DOC-14), quando os cards restantes fecharem. Nenhuma decisão nova.
- **13/10/2026 — Modelo C4 exportado em PDF e formato dos artefatos 2 e 3 conferido (DOC-10):** `docs/c4/C4_SCEA.pdf` reúne os níveis 1 a 3 em 5 páginas (capa e uma página por diagrama, em vetor), com cerca de 1 MB (limite: 10 MB). O artefato 2 são os 5 PNG dos Diagramas de Classes (DOC-01 a DOC-05), dentro do limite de 10 arquivos. O nível 3 deixou de ser chamado de "arquitetura-alvo": depois do DOC-09 ele descreve o código. Nenhuma decisão nova.
- **13/10/2026 — Documento de Requisitos v1.2 conferido e exportado em PDF (DOC-11):** relido contra as decisões D01 a D41, sem mudança no texto dos requisitos; os 109 IDs (50 RF, 29 RNF e 30 RN) existem no documento, e todo ID citado nos cards e neste arquivo existe nele. Ajustes só de forma no `.md` (título e um resto da extração do .docx). Itens 3.1, 10.1 e 12.1 do cenário conferidos.
- **13/10/2026 — D41 nova:** relatórios do administrador identificam quem emitiu pelo e-mail de login (e pelo nome, se for docente), trazem ativos e inativos sem filtro e só os vínculos vigentes; emissão não entra na auditoria (EST-09).
- **13/10/2026 — D40 nova:** nos relatórios do colaborador e do usuário, o período compara com a data da solicitação; o do colaborador inclui Aprovadas, Reprovadas, Finalizadas e Instaladas (SOL-12).
- **12/10/2026 — D37 nova:** identidade visual do SCEA e Angular Material 22 no front, com tema claro e escuro; PrimeNG 22 descartado pela exigência de chave de licença.
- **12/10/2026 — D36 detalhada:** a leitura com trava vale também para a solicitação de software, a partir do SOL-09 (PR #124).
- **12/10/2026 — D36 nova:** concorrência na aprovação de reserva com trava da solicitação (também em editar e cancelar) e trava consultiva por espaço e data; constraint de exclusão descartada (SOL-05).
- **12/10/2026 — D39 nova:** consulta de espaços do usuário em `GET /spaces/catalog`, com `from` e `to` opcionais para os períodos reservados, sem mostrar quem reservou e com 422 para conta sem docente (ESP-06).
- **12/10/2026 — D38 nova:** inativação de espaço com `confirmed` no mesmo endpoint, confirmação sempre exigida, reserva futura = aprovada de hoje em diante, e reservas afetadas mantidas como aprovadas (ESP-05). Complementa a D10.
- **12/10/2026 — D35 nova:** na edição da reserva, a RN017 compara a data de uso com o dia da edição, não com a data da solicitação original (SOL-03).
- **11/10/2026 — D32 ajustada:** sprints abolidas, inclusive como janelas de registro; o campo Sprint do Project deixa de ser atualizado. Segue o fluxo contínuo com meta de cerca de 9 cards por dia.
- **11/10/2026 — D34 nova:** "esqueci minha senha" com um pedido por conta a cada minuto e envio do e-mail fora da requisição; convite e reenvio pelo administrador seguem síncronos (IDA-10).
- **11/10/2026 — D33 nova:** caixa web do Mailpit publicada em `127.0.0.1:8025` também no modo entrega; SMTP sem porta no arquivo base (GES-09).
- **11/10/2026 — D23 ajustada:** prefixo `/api` retirado pelo proxy, certificado autoassinado criado na primeira subida, imagem do proxy no repositório do back-end, sem HSTS (GES-09).
- **11/10/2026 — D32 nova (vale desde 07/10/2026):** fluxo contínuo com meta de cerca de 9 cards por dia; planning diário; sprints como janelas de tempo para o registro. D14 e D17 substituídas em parte.
- **10/10/2026 — D31 nova:** senha de 8 a 72 caracteres, sem regra de composição (IDA-07).
- **10/10/2026 — D30 nova:** o CA do docente é definido no cadastro e não é editado (EST-04).
- **09/10/2026 — D29 nova:** o tipo do espaço é definido no cadastro e não é editado (PR #86, ESP-01), por causa da FK composta dos dados de laboratório.
- **08/10/2026 — D28 nova:** inativação de IES e CA recusada enquanto houver vínculos ativos, de baixo para cima e sem cascata; espaços pela porta `CenterSpacesQuery` (inversão de dependência, como na D18).
- **08/10/2026 — D27 nova:** a IES do CA é definida no cadastro e não muda (PR #79, EST-02).
- **07/10/2026 — D26 nova:** o usuário só consulta e solicita espaços da IES do seu CA (RF038 ajustado, RN030 e item 14 da Seção 6 novos).
- **07/10/2026 — D25 nova:** convite e redefinição de senha por e-mail (link com token de uso único; Mailpit no compose); D15 parcialmente substituída (senha temporária, troca obrigatória e redefinição pelo administrador). Documento de Requisitos v1.2.
- **06/10/2026 — D24 nova:** entidades têm métodos que usam só os próprios dados; o que depende de outros registros ou módulos fica no service (DOC-01 a DOC-04).
- **06/10/2026 — D23 nova:** proxy reverso Nginx como única porta de entrada (HTTPS, serve o Angular, encaminha `/api` ao back-end); redes `edge`, `app` e `internal` no compose (DOC-07, GES-09).
- **05/10/2026 — D22 nova:** em desenvolvimento, `docker-compose.override.yml` publica o banco só em `127.0.0.1`; o `docker-compose.yml` base segue sem porta (GES-04).
- **04/10/2026 — D21 nova:** identificadores das entidades em UUID (código e banco), em vez de `Long`/`bigserial`.
- **04/10/2026 — D20 nova:** código do back-end em inglês (pacotes, classes, Javadoc, banco); mensagens ao usuário e documentação seguem em pt-BR. Glossário PT → EN no `docs/GUIA_DO_SISTEMA.md`.
- **02/10/2026 — Documento de Requisitos v1.1:** aplicadas as alterações da D15 e da D19 (RF009, RF012, RF015, RF016, RF017 e RN004 ajustados; RF048, RF049, RN026, RN027 e RN028 novos; itens 12 e 13 na Seção 6). Arquivo renomeado para `Documento_de_Requisitos_SCEA_v1_1.md`.
- **02/10/2026 — D15 concluída:** e-mail de login copiado para o Usuário e atualizado na mesma transação quando o e-mail do docente muda; e-mail já usado por outra conta recusa a edição. Sugestão anterior (não atualizar o login) substituída.
- **02/10/2026 — D15 complementada, D17 ajustada, D18 e D19 novas:** redefinição de senha pelo administrador entra no escopo; criação de conta síncrona a partir do cadastro do docente; docente inativado não faz login; admin inicial sem docente; perfil Colaborador atribuído manualmente. D17 sem estimativa em pontos. D18 inverte a dependência Espaços/Solicitações; D19 torna o coordenador opcional no cadastro.
- **01/10/2026 — D15 fechada:** adotada a opção 1 (senha inicial temporária gerada automaticamente, troca obrigatória no primeiro acesso). Card IDA-07 desbloqueado. Login = e-mail de contato (decidido no mesmo dia); redefinição de senha e local do e-mail de login seguem como pontos a confirmar.
- **01/10/2026 — D15, D16 e D17 novas:** D15 aberta (credenciais do docente); D16 define as fronteiras dos módulos (Docente em Estrutura Acadêmica, relatórios no módulo dono dos dados, Auditoria transversal por eventos); D17 define a distribuição dinâmica de tarefas por sprint. D13 marcada como complementada pela D17.
- **01/10/2026 — D13 e D14 novas:** GitHub Projects como Kanban; escopo (sistema completo) e prazo (16/10/2026) da 1ª unidade. Número do grupo (2) aplicado no RNF023 e na D12.
- **30/09/2026 — D12 nova:** repositórios passam a ser privados no GitHub do grupo, com o professor (fcatv) como colaborador. RNF023 do Documento de Requisitos reescrito de acordo; cenário original não alterado.
- **30/09/2026 — D03 substituída:** a versão anterior previa vínculo opcional entre solicitação de software e de espaço, e inclusão do software na lista do laboratório já na aprovação. Passou a seguir o documento: solicitações independentes e inclusão na lista só após a conclusão da instalação.
- **30/09/2026 — D08 ajustada:** exportação em PDF deixou de ser extra (RNF006).
- **30/09/2026 — D04, D02, D01:** detalhados conforme a Seção 6 e as RN019 e RN020 do documento.
- **30/09/2026 — D10 e D11:** novas.
- **30/09/2026 — D01 fechada:** deixou de ser tratada como pendência com o professor. Campo "Equipe" do Documento de Requisitos preenchido (Robson Santos, Scrum Master; Carlos Henrique, Matheus Pombo, Caique Souza e Edson Abdon).
