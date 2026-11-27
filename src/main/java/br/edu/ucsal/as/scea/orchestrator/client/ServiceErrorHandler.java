package br.edu.ucsal.as.scea.orchestrator.client;

import br.edu.ucsal.as.scea.shared.web.error.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Hands the error of a service to the front-end as the service wrote it (ORQ-01): the same status and the
 * same {@code ApiError} of the monolith (message in Portuguese, fields), so a saga fails exactly like the
 * monolith did. Only the {@code path} changes, from the internal route of the service to the public route
 * the front-end called: {@code /internal/professors} never reaches the browser.
 *
 * <p>Before the {@code GlobalExceptionHandler}, whose handler of any exception would answer 500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ServiceErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ServiceErrorHandler.class);

    private final JsonMapper json;

    ServiceErrorHandler(JsonMapper json) {
        this.json = json;
    }

    @ExceptionHandler(ServiceCallException.class)
    ResponseEntity<Object> serviceError(ServiceCallException error, HttpServletRequest request) {
        log.info("{} answered {} on {} {}", error.getService(), error.getStatus().value(), request.getMethod(),
                request.getRequestURI());
        JsonNode body = parse(error.getBody());
        if (body instanceof ObjectNode apiError) {
            if (apiError.has("path")) {
                apiError.put("path", request.getRequestURI());
            }
            return ResponseEntity.status(error.getStatus()).contentType(MediaType.APPLICATION_JSON).body(apiError);
        }
        // Not the error format of the services (e.g. a proxy page): a generic 502, no detail of the service.
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).contentType(MediaType.APPLICATION_JSON)
                .body(GlobalExceptionHandler.error(HttpStatus.BAD_GATEWAY,
                        "Um serviço respondeu com um erro inesperado. Tente novamente mais tarde.", request, List.of()));
    }

    private JsonNode parse(byte[] body) {
        try {
            return body.length == 0 ? null : json.readTree(body);
        } catch (JacksonException notJson) {
            return null;
        }
    }
}
