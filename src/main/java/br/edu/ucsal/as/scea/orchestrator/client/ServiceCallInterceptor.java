package br.edu.ucsal.as.scea.orchestrator.client;

import br.edu.ucsal.as.scea.shared.exception.ServiceUnavailableException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Runs around every call of the orchestrator to a service (ORQ-01):
 *
 * <ul>
 *   <li>forwards the {@code Authorization} of the request that started the saga, so each service knows the
 *       administrator and checks the token as always (D54);</li>
 *   <li>turns "cannot reach the service" (no instance in the Eureka, connection refused, time out) into a
 *       503 with a message in Portuguese, instead of a 500.</li>
 * </ul>
 *
 * <p>Registered before the load balancer, so it also sees the failure of finding the service in the Eureka.
 */
class ServiceCallInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ServiceCallInterceptor.class);

    private static final Map<String, String> NAMES = Map.of(
            "academic-service", "de estrutura acadêmica",
            "identity-service", "de contas de acesso",
            "spaces-service", "de espaços",
            "requests-service", "de solicitações");

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String authorization = currentAuthorization();
        if (authorization != null) {
            request.getHeaders().set(HttpHeaders.AUTHORIZATION, authorization);
        }
        try {
            return execution.execute(request, body);
        } catch (IOException | IllegalStateException unreachable) {
            // IllegalStateException: "No instances available for <service>" from the load balancer.
            log.warn("{} {} not reached: {}", request.getMethod(), request.getURI(), unreachable.toString());
            throw unavailable(request.getURI().getHost());
        }
    }

    static ServiceUnavailableException unavailable(String service) {
        return new ServiceUnavailableException("O serviço " + NAMES.getOrDefault(service, service)
                + " está indisponível; nada foi alterado. Tente novamente mais tarde.");
    }

    private static String currentAuthorization() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            HttpServletRequest request = attributes.getRequest();
            return request.getHeader(HttpHeaders.AUTHORIZATION);
        }
        return null;
    }
}
