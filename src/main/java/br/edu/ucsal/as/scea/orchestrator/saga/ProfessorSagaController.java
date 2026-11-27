package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.NewProfessor;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Professor;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.ProfessorChanges;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Reason;
import br.edu.ucsal.as.scea.shared.security.AccessProfiles;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The public routes of the professor that touch two services, which the gateway sends here (INF-02): the
 * same paths, bodies and answers of the monolith, so the front-end of the 1st unit works unchanged.
 * Administrator only (RNF010). The body is validated by the academic-service, whose 400 with the fields
 * reaches the front-end as it was (RNF022: the rule in one place).
 */
@RestController
@RequestMapping("/professors")
@PreAuthorize(AccessProfiles.ADMIN)
@Tag(name = "Docente (sagas)", description = "Cadastro, edição e inativação de docente com a conta de acesso (RF015 a RF017)")
public class ProfessorSagaController {

    private final ProfessorRegistrationSaga registration;
    private final ProfessorUpdateSaga update;
    private final ProfessorDeactivationSaga deactivation;

    public ProfessorSagaController(ProfessorRegistrationSaga registration, ProfessorUpdateSaga update,
                                   ProfessorDeactivationSaga deactivation) {
        this.registration = registration;
        this.update = update;
        this.deactivation = deactivation;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastra um docente (academic) e cria a conta de acesso com o convite (identity); se a "
            + "conta for recusada, o docente é removido e o erro do identity é devolvido (ORQ-02)")
    public CreatedProfessorResponse register(@RequestBody NewProfessor request) {
        return registration.register(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edita o docente (academic) e, se o e-mail mudou, troca o login da conta (identity); se a "
            + "conta recusar, a edição inteira é desfeita e o erro do identity é devolvido (ORQ-03)")
    public Professor update(@PathVariable UUID id, @RequestBody ProfessorChanges changes) {
        return update.update(id, changes);
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Inativa o docente com o motivo (academic) e bloqueia a conta (identity); se a conta não for "
            + "bloqueada, o docente é reativado e o erro do identity é devolvido (ORQ-04)")
    public Professor deactivate(@PathVariable UUID id, @RequestBody Reason reason) {
        return deactivation.deactivate(id, reason);
    }
}
