package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.orchestrator.client.RequestsClient;
import br.edu.ucsal.as.scea.orchestrator.client.RequestsClient.InstallationPlan;
import br.edu.ucsal.as.scea.orchestrator.client.SpacesClient;
import br.edu.ucsal.as.scea.orchestrator.client.SpacesClient.InstalledSoftware;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

/**
 * Saga of the installation of a software request (ORQ-05, RF036, D46). In the monolith, marking the request as
 * Instalada registered its softwares in the lab in the same transaction; now the request lives in the
 * requests-service and the inventory of the lab in the spaces-service:
 *
 * <pre>
 * 1. requests  POST  /internal/software-requests/{id}/install/check  ── fails ──▶ its error; nothing to undo
 *               (approved? lab of the CA of the collaborator? RN015, RN024; changes nothing)
 * 2. spaces    POST  /internal/spaces/{labId}/software   one per software (RN014), keeping each id
 *               ── fails ──▶ compensation of the ones already registered ──▶ the error of the spaces
 * 3. requests  PATCH /internal/software-requests/{id}/installed  ── ok ──▶ the request Instalada (monolith)
 *               ── fails ──▶ compensation of all of them ──▶ the error of the requests
 *
 * compensation: spaces DELETE /internal/spaces/{labId}/software/{softwareId}, newest first
 *               ├ ok ──▶ nothing left half done
 *               └ fails ──▶ goes on with the others, then 500 with the ids left in the lab (log)
 * </pre>
 *
 * <p>The rules stay in the services (RNF022): the orchestrator only keeps the order and undoes what it did.
 */
@Service
public class SoftwareInstallationSaga {

    private static final Logger log = LoggerFactory.getLogger(SoftwareInstallationSaga.class);

    private final RequestsClient requests;
    private final SpacesClient spaces;

    public SoftwareInstallationSaga(RequestsClient requests, SpacesClient spaces) {
        this.requests = requests;
        this.spaces = spaces;
    }

    public JsonNode install(UUID requestId) {
        InstallationPlan plan = requests.checkInstallation(requestId);
        UUID labId = plan.computerLabId();
        log.info("[saga instalação] 1/3 requests: solicitação {} pode ser instalada no laboratório {} ({} software(s))",
                requestId, labId, plan.software().size());

        List<UUID> registered = new ArrayList<>();
        try {
            for (InstalledSoftware software : plan.software()) {
                registered.add(spaces.registerSoftware(labId, software).softwareId());
            }
            log.info("[saga instalação] 2/3 spaces: {} software(s) registrado(s) no laboratório", registered.size());

            JsonNode installed = requests.markInstalled(requestId);
            log.info("[saga instalação] 3/3 requests: solicitação {} marcada como Instalada", requestId);
            return installed;
        } catch (RuntimeException stepFailed) {
            log.info("[saga instalação] passo falhou ({}): compensando {} software(s) registrado(s)",
                    stepFailed.getMessage(), registered.size());
            undoRegistrations(requestId, labId, registered, stepFailed);
            throw stepFailed;
        }
    }

    /** Removes every software this saga registered, newest first, even when one of the removals fails. */
    private void undoRegistrations(UUID requestId, UUID labId, List<UUID> registered, RuntimeException stepFailed) {
        List<UUID> leftInTheLab = new ArrayList<>();
        for (UUID softwareId : registered.reversed()) {
            try {
                spaces.removeSoftware(labId, softwareId);
            } catch (RuntimeException removalFailed) {
                leftInTheLab.add(softwareId);
                stepFailed.addSuppressed(removalFailed);
            }
        }
        if (leftInTheLab.isEmpty()) {
            log.info("[saga instalação] compensação: {} software(s) removido(s); nada ficou pela metade", registered.size());
            return;
        }
        log.error("[saga instalação] COMPENSAÇÃO FALHOU: a solicitação {} continua Aprovada, mas o laboratório {} ficou "
                + "com os softwares {}; remova-os à mão. Falha do passo: {}", requestId, labId, leftInTheLab,
                stepFailed.getMessage());
        throw new SagaIncompleteException("Não foi possível concluir nem desfazer a instalação: a solicitação continua "
                + "Aprovada, mas " + leftInTheLab.size() + " software(s) ficaram registrados no laboratório. Avise o "
                + "administrador do sistema.", stepFailed);
    }
}
