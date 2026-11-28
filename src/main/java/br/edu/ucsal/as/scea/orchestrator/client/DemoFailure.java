package br.edu.ucsal.as.scea.orchestrator.client;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

/**
 * A failure provoked on purpose, to show the compensation of the saga of the installation with the real services
 * (QUA-02, D58). No action of a user makes its step 3 fail: the requests-service checks the same rules in the
 * step 1. So, only when the orchestrator is started with {@code --scea.demo.fail-step=installation.mark-installed},
 * the call of the step 3 answers as if the requests-service had gone off the air between the steps:
 *
 * <pre>
 * 1. requests  check           ──▶ the real service
 * 2. spaces    register × N    ──▶ the real service: the softwares are in the lab
 * 3. requests  markInstalled   ──▶ 503 here, without calling the service ──▶ the saga removes the N softwares
 * </pre>
 *
 * <p>Off by default and never reachable by HTTP: only a property read at the start (scripts/verify-sagas.sh).
 */
final class DemoFailure {

    static final String MARK_INSTALLED = "installation.mark-installed";

    private static final Logger log = LoggerFactory.getLogger(DemoFailure.class);

    private DemoFailure() {
    }

    /** The real client, or one whose step 3 fails, according to {@code scea.demo.fail-step}. */
    static RequestsClient requests(RequestsClient real, String failStep) {
        if (failStep == null || failStep.isBlank()) {
            return real;
        }
        if (!MARK_INSTALLED.equals(failStep)) {
            // A typo must not start a system that looks normal but fails, nor one that silently does not.
            throw new IllegalStateException("scea.demo.fail-step desconhecido: " + failStep
                    + " (o único aceito é " + MARK_INSTALLED + ")");
        }
        log.warn("FALHA PROVOCADA LIGADA (QUA-02): o passo 3 da saga da instalação vai responder 503. "
                + "Só para a demonstração; reinicie o orquestrador sem scea.demo.fail-step.");
        return new RequestsClient() {
            @Override
            public InstallationPlan checkInstallation(UUID id) {
                return real.checkInstallation(id);
            }

            @Override
            public JsonNode markInstalled(UUID id) {
                log.warn("[falha provocada] requests markInstalled da solicitação {}: respondendo 503 sem chamar o serviço", id);
                throw ServiceCallInterceptor.unavailable("requests-service");
            }
        };
    }
}
