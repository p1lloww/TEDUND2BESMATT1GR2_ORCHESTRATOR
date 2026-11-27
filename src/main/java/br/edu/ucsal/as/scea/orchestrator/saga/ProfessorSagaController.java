package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.NewProfessor;
import br.edu.ucsal.as.scea.shared.security.AccessProfiles;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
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
@Tag(name = "Docente (sagas)", description = "Cadastro de docente com a conta de acesso (RF015)")
public class ProfessorSagaController {

    private final ProfessorRegistrationSaga registration;

    public ProfessorSagaController(ProfessorRegistrationSaga registration) {
        this.registration = registration;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastra um docente (academic) e cria a conta de acesso com o convite (identity); se a "
            + "conta for recusada, o docente é removido e o erro do identity é devolvido (ORQ-02)")
    public CreatedProfessorResponse register(@RequestBody NewProfessor request) {
        return registration.register(request);
    }
}
