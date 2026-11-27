package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Professor;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Reason;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Saga of the deactivation of a professor (ORQ-04, RF017, RN028, D25). An inactive professor must not log in, so
 * the account is blocked in the identity-service too, with its pending invitation, links and tokens:
 *
 * <pre>
 * 1. academic  PATCH /internal/professors/{id}/deactivate           ── fails ──▶ its error; nothing to undo
 * 2. identity  PATCH /internal/accounts/professors/{id}/deactivate  ── ok ──▶ the inactive professor (monolith)
 *               ── fails (404 professor without account, 503, …)
 *                    └▶ compensation: academic PATCH /internal/professors/{id}/reactivate
 *                         ├ ok ──▶ the error of the identity to the front-end
 *                         └ fails ──▶ 500, deactivation left half done (log)
 * </pre>
 *
 * <p>The reactivation adds an entry to the history instead of erasing the deactivation (D55): the administrator
 * sees what happened, as the audit log does (D08).
 */
@Service
public class ProfessorDeactivationSaga {

    private static final Logger log = LoggerFactory.getLogger(ProfessorDeactivationSaga.class);

    private final AcademicClient academic;
    private final IdentityClient identity;

    public ProfessorDeactivationSaga(AcademicClient academic, IdentityClient identity) {
        this.academic = academic;
        this.identity = identity;
    }

    public Professor deactivate(UUID professorId, Reason reason) {
        Professor professor = academic.deactivate(professorId, reason);
        log.info("[saga inativação] 1/2 academic: docente {} inativado", professorId);
        try {
            identity.deactivate(professorId);
            log.info("[saga inativação] 2/2 identity: conta bloqueada, convites, links e tokens revogados");
            return professor;
        } catch (RuntimeException blockFailed) {
            log.info("[saga inativação] 2/2 identity falhou ({}): compensando o passo 1", blockFailed.getMessage());
            undoDeactivation(professor, blockFailed);
            throw blockFailed;
        }
    }

    private void undoDeactivation(Professor professor, RuntimeException blockFailed) {
        try {
            academic.reactivate(professor.id());
            log.info("[saga inativação] compensação: docente {} reativado; nada ficou pela metade", professor.id());
        } catch (RuntimeException compensationFailed) {
            log.error("[saga inativação] COMPENSAÇÃO FALHOU: o docente {} ({}) ficou inativo com a conta ainda ativa; "
                    + "bloqueie a conta à mão. Falha da conta: {}. Falha da compensação: {}", professor.id(),
                    professor.registrationNumber(), blockFailed.getMessage(), compensationFailed.toString());
            blockFailed.addSuppressed(compensationFailed);
            throw new SagaIncompleteException("Não foi possível concluir nem desfazer a inativação: o docente de matrícula "
                    + professor.registrationNumber() + " ficou inativo, mas a conta de acesso continua ativa. Avise o "
                    + "administrador do sistema.", blockFailed);
        }
    }
}
