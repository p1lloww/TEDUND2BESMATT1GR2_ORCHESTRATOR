package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.shared.security.AccessProfiles;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * The installation of a software request, which touches two services (ORQ-05): the gateway sends it here (INF-02)
 * with the same path and answer of the monolith, so the front-end of the 1st unit works unchanged. Collaborator
 * only, as in the monolith; whether the lab is of the CA of the collaborator (RN015) is checked by the
 * requests-service in the first step (RNF022: the rule in one place).
 */
@RestController
@RequestMapping("/software-requests")
@PreAuthorize(AccessProfiles.COLLABORATOR)
@Tag(name = "Solicitação de software (saga)", description = "Instalação com o registro no inventário do laboratório (RF036)")
public class SoftwareRequestSagaController {

    private final SoftwareInstallationSaga installation;

    public SoftwareRequestSagaController(SoftwareInstallationSaga installation) {
        this.installation = installation;
    }

    @PatchMapping("/{id}/install")
    @Operation(summary = "Registra a conclusão de uma solicitação Aprovada: inclui os softwares no inventário do "
            + "laboratório (spaces) e marca a solicitação como Instalada (requests); se o segundo falhar, os softwares "
            + "registrados são removidos e o erro do serviço é devolvido (ORQ-05)")
    public JsonNode install(@PathVariable UUID id) {
        return installation.install(id);
    }
}
