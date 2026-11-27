package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.NewProfessor;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Professor;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient.CreatedAccount;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient.NewAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Saga of the registration of a professor (ORQ-02, RF015, D15, D46). In the monolith the professor and its
 * access account were born in one transaction; now they live in two services:
 *
 * <pre>
 * 1. academic  POST /internal/professors           ── fails ──▶ its error to the front-end; nothing to undo
 * 2. identity  POST /internal/accounts/professors  ── ok ──▶ 201, as the monolith answered
 *                                                  ── fails (409 e-mail is another login, 503, …)
 *                                                       └▶ compensation: academic DELETE /internal/professors/{id}
 *                                                            ├ ok ──▶ the error of the identity to the front-end
 *                                                            └ fails ──▶ 500, professor left without account (log)
 * </pre>
 *
 * <p>The rules and the validation stay in the services (RNF022): the orchestrator only orders the calls. Each
 * service writes its own audit log; the compensation adds a new entry instead of erasing one (D08, D55).
 */
@Service
public class ProfessorRegistrationSaga {

    private static final Logger log = LoggerFactory.getLogger(ProfessorRegistrationSaga.class);

    private final AcademicClient academic;
    private final IdentityClient identity;

    public ProfessorRegistrationSaga(AcademicClient academic, IdentityClient identity) {
        this.academic = academic;
        this.identity = identity;
    }

    public CreatedProfessorResponse register(NewProfessor request) {
        Professor professor = academic.register(request);
        log.info("[saga cadastro] 1/2 academic: docente {} cadastrado ({})", professor.id(), professor.registrationNumber());
        try {
            CreatedAccount account = identity.create(new NewAccount(professor.id(), professor.email()));
            log.info("[saga cadastro] 2/2 identity: conta {} criada, convite enviado: {}", account.accountId(),
                    account.invitationSent());
            return new CreatedProfessorResponse(professor.withAccount(account.accountId()), account.accountId(),
                    professor.email(), account.invitationSent());
        } catch (RuntimeException accountRefused) {
            log.info("[saga cadastro] 2/2 identity falhou ({}): compensando o passo 1", accountRefused.getMessage());
            undoRegistration(professor, accountRefused);
            throw accountRefused;
        }
    }

    private void undoRegistration(Professor professor, RuntimeException accountRefused) {
        try {
            academic.removeAfterFailedRegistration(professor.id());
            log.info("[saga cadastro] compensação: docente {} removido; nada ficou pela metade", professor.id());
        } catch (RuntimeException compensationFailed) {
            log.error("[saga cadastro] COMPENSAÇÃO FALHOU: o docente {} ({}) ficou sem conta de acesso e precisa ser "
                    + "inativado à mão. Falha da conta: {}. Falha da compensação: {}", professor.id(),
                    professor.registrationNumber(), accountRefused.getMessage(), compensationFailed.toString());
            accountRefused.addSuppressed(compensationFailed);
            throw new SagaIncompleteException("Não foi possível concluir nem desfazer o cadastro: o docente de matrícula "
                    + professor.registrationNumber() + " ficou sem conta de acesso. Avise o administrador do sistema.",
                    accountRefused);
        }
    }
}
