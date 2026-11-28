package br.edu.ucsal.as.scea.orchestrator.saga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import br.edu.ucsal.as.scea.orchestrator.client.FakeServices;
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
 * PATCH /software-requests/{id}/install end to end through the orchestrator against fake requests and spaces
 * services (ORQ-05): the calls in order with the body and the token, the answer of the monolith, the compensation
 * really sent and the profile of the route.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SoftwareInstallationRoutesTest {

    private static final String SECRET = "test-secret-with-at-least-32-bytes-for-hs256";
    private static final String REQUEST_ID = "00000000-0000-0000-0000-000000000020";
    private static final String LAB_ID = "00000000-0000-0000-0000-000000000030";
    private static final String SOFTWARE_ID = "00000000-0000-0000-0000-000000000040";
    private static final String PLAN = """
            {"requestId":"%s","computerLabId":"%s","software":[{"name":"Eclipse","downloadUrl":"https://eclipse.org",
             "licenseType":"FREE","purpose":"Aulas de Java","subjects":[]}]}""".formatted(REQUEST_ID, LAB_ID);
    private static final String INSTALLED = """
            {"id":"%s","computerLabId":"%s","status":"INSTALLED","items":[{"softwareName":"Eclipse"}]}"""
            .formatted(REQUEST_ID, LAB_ID);

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        FakeServices.register(registry, "requests-service", "spaces-service");
    }

    @BeforeEach
    void reset() {
        FakeServices.reset();
        FakeServices.ANSWERS.put("POST /internal/software-requests/" + REQUEST_ID + "/install/check", Answer.json(200, PLAN));
        FakeServices.ANSWERS.put("POST /internal/spaces/" + LAB_ID + "/software",
                Answer.json(201, "{\"softwareId\":\"" + SOFTWARE_ID + "\"}"));
        FakeServices.ANSWERS.put("DELETE /internal/spaces/" + LAB_ID + "/software/" + SOFTWARE_ID,
                new Answer(204, "application/json", ""));
    }

    @Test
    void installationAnswersTheRequestAsTheMonolith() throws Exception {
        FakeServices.ANSWERS.put("PATCH /internal/software-requests/" + REQUEST_ID + "/installed", Answer.json(200, INSTALLED));
        String token = token("USER", "COLLABORATOR");

        HttpResponse<String> response = install(token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"status\":\"INSTALLED\"", "\"id\":\"" + REQUEST_ID);
        assertThat(FakeServices.CALLS).extracting(Call::service, Call::method, Call::path).containsExactly(
                tuple("requests-service", "POST", "/internal/software-requests/" + REQUEST_ID + "/install/check"),
                tuple("spaces-service", "POST", "/internal/spaces/" + LAB_ID + "/software"),
                tuple("requests-service", "PATCH", "/internal/software-requests/" + REQUEST_ID + "/installed"));
        assertThat(FakeServices.CALLS.get(1).body()).contains("\"name\":\"Eclipse\"", "\"licenseType\":\"FREE\"");
        assertThat(FakeServices.CALLS).extracting(Call::authorization).containsOnly("Bearer " + token);
    }

    @Test
    void requestNotMarkedRemovesTheSoftwareAndAnswersTheErrorOfTheRequests() throws Exception {
        FakeServices.ANSWERS.put("PATCH /internal/software-requests/" + REQUEST_ID + "/installed", Answer.json(422, """
                {"status":422,"error":"Regra de negócio violada","message":"A solicitação não está Aprovada.",
                 "path":"/internal/software-requests/x/installed","timestamp":"2026-11-28T03:00:00-03:00","fields":[]}"""));

        HttpResponse<String> response = install(token("USER", "COLLABORATOR"));

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(response.body()).contains("A solicitação não está Aprovada.",
                "\"path\":\"/software-requests/" + REQUEST_ID + "/install\"");
        assertThat(FakeServices.CALLS).extracting(Call::service, Call::method, Call::path).containsExactly(
                tuple("requests-service", "POST", "/internal/software-requests/" + REQUEST_ID + "/install/check"),
                tuple("spaces-service", "POST", "/internal/spaces/" + LAB_ID + "/software"),
                tuple("requests-service", "PATCH", "/internal/software-requests/" + REQUEST_ID + "/installed"),
                tuple("spaces-service", "DELETE", "/internal/spaces/" + LAB_ID + "/software/" + SOFTWARE_ID));
    }

    /** RN015 is checked by the requests-service: its refusal reaches the front-end and the lab is not touched. */
    @Test
    void labOfAnotherCenterIsRefusedByTheRequestsBeforeTheLab() throws Exception {
        FakeServices.ANSWERS.put("POST /internal/software-requests/" + REQUEST_ID + "/install/check", Answer.json(422, """
                {"status":422,"error":"Regra de negócio violada","message":"O laboratório não é do seu centro acadêmico.",
                 "path":"/internal/software-requests/x/install/check","timestamp":"2026-11-28T03:00:00-03:00","fields":[]}"""));

        HttpResponse<String> response = install(token("USER", "COLLABORATOR"));

        assertThat(response.statusCode()).isEqualTo(422);
        assertThat(response.body()).contains("O laboratório não é do seu centro acadêmico.");
        assertThat(FakeServices.CALLS).extracting(Call::service).containsExactly("requests-service");
    }

    @Test
    void onlyTheCollaboratorInstalls() throws Exception {
        assertThat(install(token("USER")).statusCode()).isEqualTo(403);
        assertThat(install(token("ADMIN")).statusCode()).isEqualTo(403);
        assertThat(FakeServices.CALLS).isEmpty();
    }

    @Test
    void withoutTokenAnswers401() throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/software-requests/" + REQUEST_ID + "/install"))
                .method("PATCH", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(FakeServices.CALLS).isEmpty();
    }

    private HttpResponse<String> install(String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/software-requests/" + REQUEST_ID + "/install"))
                .header("Authorization", "Bearer " + token)
                .method("PATCH", HttpRequest.BodyPublishers.noBody()).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static String token(String... roles) {
        NimbusJwtEncoder encoder = NimbusJwtEncoder
                .withSecretKey(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")).build();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("scea").subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).claim("roles", List.of(roles)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
