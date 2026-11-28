package br.edu.ucsal.as.scea.orchestrator.client;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

/**
 * The HTTP clients of the four services the sagas call (ORQ-01, D46, D47): interfaces with
 * {@code @HttpExchange}, implemented by Spring over a {@link RestClient}.
 *
 * <pre>
 * saga ──▶ AcademicClient.register(...) ──▶ POST http://academic-service/internal/professors
 *                                             │ ServiceCallInterceptor: Authorization of the saga (D54)
 *                                             │ @LoadBalanced: "academic-service" ──Eureka──▶ localhost:8081
 *                                             └ 4xx/5xx ──▶ ServiceCallException (status and ApiError of the service)
 * </pre>
 */
@Configuration
class ClientsConfig {

    /**
     * The common builder, for everything that is not a service of the SCEA. The Eureka client itself builds
     * its RestClient from a builder to reach localhost:8761; if only the load balanced one existed, it would
     * look for a service named "localhost" in the Eureka and the registration would fail.
     */
    @Bean
    @Primary
    RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }

    /** The host of the URL is the NAME of the service in the Eureka, not an address. */
    @Bean
    @LoadBalanced
    RestClient.Builder serviceRestClientBuilder(@Value("${scea.clients.timeout:PT5S}") Duration timeout) {
        // The HttpClient of the JDK: the old HttpURLConnection does not send PATCH (ORQ-04, ORQ-05).
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        requests.setReadTimeout(timeout);
        return RestClient.builder()
                .requestFactory(requests)
                .requestInterceptor(new ServiceCallInterceptor())
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                    throw new ServiceCallException(request.getURI().getHost(), response.getStatusCode(),
                            response.getBody().readAllBytes(), response.getHeaders().getContentType());
                });
    }

    @Bean
    AcademicClient academicClient(@LoadBalanced RestClient.Builder services) {
        return client(services, "http://academic-service", AcademicClient.class);
    }

    @Bean
    IdentityClient identityClient(@LoadBalanced RestClient.Builder services) {
        return client(services, "http://identity-service", IdentityClient.class);
    }

    @Bean
    SpacesClient spacesClient(@LoadBalanced RestClient.Builder services) {
        return client(services, "http://spaces-service", SpacesClient.class);
    }

    @Bean
    RequestsClient requestsClient(@LoadBalanced RestClient.Builder services,
            @Value("${scea.demo.fail-step:}") String failStep) {
        return DemoFailure.requests(client(services, "http://requests-service", RequestsClient.class), failStep);
    }

    private static <T> T client(RestClient.Builder builder, String baseUrl, Class<T> type) {
        RestClient restClient = builder.clone().baseUrl(baseUrl).build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(restClient)).build().createClient(type);
    }
}
