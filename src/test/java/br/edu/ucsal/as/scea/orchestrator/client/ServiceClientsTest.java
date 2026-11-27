package br.edu.ucsal.as.scea.orchestrator.client;

import static org.assertj.core.api.Assertions.assertThat;

import br.edu.ucsal.as.scea.orchestrator.client.FakeServices.Answer;
import br.edu.ucsal.as.scea.orchestrator.client.FakeServices.Call;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The clients of the sagas against fake services (ORQ-01): the right route, verb and body; the token of the
 * saga forwarded (D54); the error of a service handed to the front-end as the service wrote it; a service that
 * cannot be reached answering 503. The requests-service is not in the discovery list (not up) and the
 * spaces-service points to a closed port (connection refused).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ServiceClientsTest {

    private static final String SECRET = "test-secret-with-at-least-32-bytes-for-hs256";
    private static final String PROFESSOR = """
            {"id":"00000000-0000-0000-0000-000000000004","accountId":null,
             "centerId":"00000000-0000-0000-0000-000000000002","centerName":"CTC","registrationNumber":"M-1",
             "fullName":"Ana Souza","email":"ana@ucsal.br","phone":"71999990000","registeredAt":"2026-11-27",
             "status":"ACTIVE","statusHistory":[]}""";
    private static final String CONFLICT = """
            {"status":409,"error":"Conflito","message":"Este e-mail já é o login de outra conta.",
             "path":"/internal/accounts/professors","timestamp":"2026-11-27T03:00:00-03:00",
             "fields":[{"field":"email","message":"Este e-mail já é o login de outra conta."}]}""";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) throws Exception {
        FakeServices.register(registry, "academic-service", "identity-service");
        FakeServices.registerDown(registry, "spaces-service");
    }

    @BeforeEach
    void reset() {
        FakeServices.reset();
    }

    @Test
    void academicClientCallsTheRouteOfTheStepWithTheBodyAndTheTokenOfTheSaga() throws Exception {
        FakeServices.ANSWERS.put("POST /internal/professors", Answer.json(201, PROFESSOR));
        String token = token();

        HttpResponse<String> response = post("/test/clients/professors", token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"fullName\":\"Ana Souza\"", "\"status\":\"ACTIVE\"");
        Call call = FakeServices.CALLS.getFirst();
        assertThat(call.service()).isEqualTo("academic-service");
        assertThat(call.method()).isEqualTo("POST");
        assertThat(call.path()).isEqualTo("/internal/professors");
        assertThat(call.body()).contains("\"registrationNumber\":\"M-1\"", "\"email\":\"ana@ucsal.br\"");
        // D54: the service gets the token of the administrator who started the saga.
        assertThat(call.authorization()).isEqualTo("Bearer " + token);
    }

    @Test
    void compensationWithoutBodyCallsTheDeleteRoute() throws Exception {
        FakeServices.ANSWERS.put("DELETE /internal/professors/" + ClientsTestController.ID, new Answer(204, "application/json", ""));

        HttpResponse<String> response = send("DELETE", "/test/clients/professors", token());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(FakeServices.CALLS).extracting(Call::method, Call::path)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("DELETE", "/internal/professors/" + ClientsTestController.ID));
    }

    /** RN027 on the identity-service reaches the front-end as in the monolith; only the path is the public one. */
    @Test
    void errorOfTheServiceReachesTheFrontEndAsTheServiceWroteIt() throws Exception {
        FakeServices.ANSWERS.put("POST /internal/accounts/professors", Answer.json(409, CONFLICT));

        HttpResponse<String> response = post("/test/clients/accounts", token());

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.headers().firstValue("Content-Type").orElseThrow()).contains("application/json");
        assertThat(response.body())
                .contains("\"message\":\"Este e-mail já é o login de outra conta.\"",
                        "\"fields\":[{\"field\":\"email\"", "\"path\":\"/test/clients/accounts\"")
                .doesNotContain("/internal/");
    }

    @Test
    void businessRuleOfTheServiceKeepsItsStatus() throws Exception {
        FakeServices.ANSWERS.put("PATCH /internal/professors/" + ClientsTestController.ID + "/deactivate", Answer.json(422,
                "{\"status\":422,\"error\":\"Regra de negócio violada\",\"message\":\"O docente já está inativo.\","
                        + "\"path\":\"/internal/professors/x/deactivate\",\"timestamp\":\"2026-11-27T03:00:00-03:00\",\"fields\":[]}"));

        HttpResponse<String> response = post("/test/clients/deactivation", token());

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(response.body()).contains("O docente já está inativo.");
    }

    @Test
    void errorThatIsNotTheFormatOfTheServicesBecomes502() throws Exception {
        FakeServices.ANSWERS.put("POST /internal/professors", new Answer(500, "text/html", "<html>boom</html>"));

        HttpResponse<String> response = post("/test/clients/professors", token());

        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).contains("Um serviço respondeu com um erro inesperado").doesNotContain("boom");
    }

    /** A service not registered in the Eureka (here, the requests-service): 503, nothing changed. */
    @Test
    void serviceNotUpAnswers503() throws Exception {
        HttpResponse<String> response = post("/test/clients/installation", token());

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.body()).contains("O serviço de solicitações está indisponível; nada foi alterado.");
    }

    @Test
    void serviceRefusingTheConnectionAnswers503() throws Exception {
        HttpResponse<String> response = post("/test/clients/software", token());

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.body()).contains("O serviço de espaços está indisponível");
    }

    /** A field the orchestrator does not know (a newer service) must not break the saga. */
    @Test
    void unknownFieldInTheAnswerOfAServiceIsIgnored() throws Exception {
        FakeServices.ANSWERS.put("POST /internal/professors",
                Answer.json(201, PROFESSOR.replace("\"statusHistory\":[]", "\"statusHistory\":[],\"newField\":1")));

        assertThat(post("/test/clients/professors", token()).statusCode()).isEqualTo(200);
    }

    @Test
    void withoutTokenTheOrchestratorRefusesBeforeCallingAnyService() throws Exception {
        HttpResponse<String> response = post("/test/clients/professors", null);

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(FakeServices.CALLS).isEmpty();
    }

    private HttpResponse<String> post(String path, String token) throws Exception {
        return send("POST", path, token);
    }

    private HttpResponse<String> send(String method, String path, String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody());
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String token() {
        NimbusJwtEncoder encoder = NimbusJwtEncoder
                .withSecretKey(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")).build();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("scea").subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).claim("roles", List.of("ADMIN")).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
