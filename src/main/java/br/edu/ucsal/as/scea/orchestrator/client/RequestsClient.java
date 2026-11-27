package br.edu.ucsal.as.scea.orchestrator.client;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PatchExchange;
import org.springframework.web.service.annotation.PostExchange;
import tools.jackson.databind.JsonNode;

/**
 * The installation of a software request in the requests-service, for the saga ORQ-05. The contract is
 * defined here for the SOL-03 (docs/CONTRATOS_INTERNOS.md): the service mirrors it.
 */
@HttpExchange("/internal/software-requests")
public interface RequestsClient {

    /**
     * ORQ-05, step 1: checks that the request may be installed by the logged-in collaborator (approved, lab of
     * its CA, RN015) without changing anything, and answers what to register in the lab.
     */
    @PostExchange("/{id}/install/check")
    InstallationPlan checkInstallation(@PathVariable UUID id);

    /** ORQ-05, step 3: marks the request as Instalada; answers the request as the front-end shows it. */
    @PatchExchange("/{id}/installed")
    JsonNode markInstalled(@PathVariable UUID id);

    record InstallationPlan(UUID requestId, UUID computerLabId, List<SpacesClient.InstalledSoftware> software) {
    }
}
