package br.edu.ucsal.as.scea.orchestrator.client;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;

/**
 * A service answered a step of a saga with an error (4xx or 5xx). Carries its status and its body, the
 * {@code ApiError} of the monolith, so the front-end gets exactly what the service said (ORQ-01).
 */
public class ServiceCallException extends RuntimeException {

    private final String service;
    private final HttpStatusCode status;
    private final byte[] body;
    private final MediaType contentType;

    public ServiceCallException(String service, HttpStatusCode status, byte[] body, MediaType contentType) {
        super(service + " answered " + status.value());
        this.service = service;
        this.status = status;
        this.body = body;
        this.contentType = contentType;
    }

    /** Name of the service in the Eureka, e.g. {@code identity-service}. */
    public String getService() {
        return service;
    }

    public HttpStatusCode getStatus() {
        return status;
    }

    public byte[] getBody() {
        return body.clone();
    }

    /** {@code null} when the service sent no content type. */
    public MediaType getContentType() {
        return contentType;
    }
}
