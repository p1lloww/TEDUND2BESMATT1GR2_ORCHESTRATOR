package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Email;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Professor;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.ProfessorChanges;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.UpdatedProfessor;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Saga of the edition of a professor (ORQ-03, RF016, RN027, D25). The contact e-mail is the login of the account,
 * so a new e-mail must change it in the identity-service too:
 *
 * <pre>
 * 0. academic  GET /professors/{id}                       the data before the edition
 * 1. academic  PUT /internal/professors/{id}              ── fails ──▶ its error; nothing to undo
 *    same e-mail? ──▶ done; the identity is not called
 * 2. identity  PUT /internal/accounts/professors/{id}/login
 *               ── ok ──▶ the professor, as the monolith answered
 *               ── fails (409 e-mail is another login, 503, …)
 *                    └▶ compensation: academic PUT /internal/professors/{id} with the data before
 *                         ├ ok ──▶ the error of the identity to the front-end
 *                         └ fails ──▶ 500, edition left half done (log)
 * </pre>
 *
 * <p>The compensation writes back the whole edition, not only the e-mail: in the monolith the transaction undid
 * everything, and the administrator who sees the error must find the professor as it was (ORQ-03). The new
 * audit entry of the academic-service records it (D08, D55).
 */
@Service
public class ProfessorUpdateSaga {

    private static final Logger log = LoggerFactory.getLogger(ProfessorUpdateSaga.class);

    private final AcademicClient academic;
    private final IdentityClient identity;

    public ProfessorUpdateSaga(AcademicClient academic, IdentityClient identity) {
        this.academic = academic;
        this.identity = identity;
    }

    public Professor update(UUID professorId, ProfessorChanges changes) {
        Professor before = academic.get(professorId);
        UpdatedProfessor updated = academic.update(professorId, changes);
        Professor professor = updated.professor();
        log.info("[saga edição] 1/2 academic: docente {} atualizado", professorId);
        // The exact text, as the monolith compared it: a change of case also changes the login (D15).
        if (professor.email().equals(updated.previousEmail())) {
            log.info("[saga edição] e-mail não mudou: a conta não é chamada");
            return professor;
        }
        try {
            identity.changeLogin(professorId, new Email(professor.email()));
            log.info("[saga edição] 2/2 identity: login trocado para o novo e-mail");
            return professor;
        } catch (RuntimeException loginRefused) {
            log.info("[saga edição] 2/2 identity falhou ({}): compensando o passo 1", loginRefused.getMessage());
            undoEdition(before, loginRefused);
            throw loginRefused;
        }
    }

    private void undoEdition(Professor before, RuntimeException loginRefused) {
        try {
            academic.update(before.id(), before.changes());
            log.info("[saga edição] compensação: docente {} voltou aos dados de antes; nada ficou pela metade", before.id());
        } catch (RuntimeException compensationFailed) {
            log.error("[saga edição] COMPENSAÇÃO FALHOU: o docente {} ({}) ficou com o e-mail novo e a conta com o login "
                    + "antigo ({}); corrija à mão. Falha da conta: {}. Falha da compensação: {}", before.id(),
                    before.registrationNumber(), before.email(), loginRefused.getMessage(), compensationFailed.toString());
            loginRefused.addSuppressed(compensationFailed);
            throw new SagaIncompleteException("Não foi possível concluir nem desfazer a edição: o docente de matrícula "
                    + before.registrationNumber() + " ficou com um e-mail diferente do login da conta. Avise o "
                    + "administrador do sistema.", loginRefused);
        }
    }
}
