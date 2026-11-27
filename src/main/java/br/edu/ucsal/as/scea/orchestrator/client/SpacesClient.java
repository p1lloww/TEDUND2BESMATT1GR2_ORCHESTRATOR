package br.edu.ucsal.as.scea.orchestrator.client;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.DeleteExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * The installed software of a computer lab in the spaces-service, for the saga ORQ-05. The contract is
 * defined here for the ESP-03 (docs/CONTRATOS_INTERNOS.md): the service mirrors it.
 */
@HttpExchange("/internal/spaces")
public interface SpacesClient {

    /** ORQ-05, step 2: one software in the lab (RF036), as the monolith did for each item of the request. */
    @PostExchange("/{labId}/software")
    RegisteredSoftware registerSoftware(@PathVariable UUID labId, @RequestBody InstalledSoftware software);

    /** ORQ-05, compensation: removes a software registered by this saga. */
    @DeleteExchange("/{labId}/software/{softwareId}")
    void removeSoftware(@PathVariable UUID labId, @PathVariable UUID softwareId);

    /** {@code NewInstalledSoftware} of the monolith; {@code licenseType} is PROPRIETARY or FREE. */
    record InstalledSoftware(String name, String downloadUrl, String licenseType, String purpose, List<String> subjects) {
    }

    record RegisteredSoftware(UUID softwareId) {
    }
}
