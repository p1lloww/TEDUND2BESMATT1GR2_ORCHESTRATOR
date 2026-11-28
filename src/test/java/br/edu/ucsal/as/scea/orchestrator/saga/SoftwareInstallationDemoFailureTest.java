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
 * The orchestrator started with the failure of the demonstration on (QUA-02, D58): the step 3 answers 503 without
 * reaching the requests-service, and the saga removes from the lab the two softwares it had registered.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "scea.demo.fail-step=installation.mark-installed")
class SoftwareInstallationDemoFailureTest {

    private static final String SECRET = "test-secret-with-at-least-32-bytes-for-hs256";
    private static final String REQUEST_ID = "00000000-0000-0000-0000-000000000021";
    private static final String LAB_ID = "00000000-0000-0000-0000-000000000031";
    private static final String SOFTWARE_ID = "00000000-0000-0000-0000-000000000041";
    private static final String PLAN = """
            {"requestId":"%s","computerLabId":"%s","software":[
             {"name":"Eclipse","downloadUrl":"https://eclipse.org","licenseType":"FREE","purpose":"Aulas","subjects":[]},
             {"name":"Git","downloadUrl":"https://git-scm.com","licenseType":"FREE","purpose":"Aulas","subjects":[]}]}"""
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
        // The fake spaces answers the same id twice: the saga removes one per registration.
        FakeServices.ANSWERS.put("POST /internal/spaces/" + LAB_ID + "/software",
                Answer.json(201, "{\"softwareId\":\"" + SOFTWARE_ID + "\"}"));
        FakeServices.ANSWERS.put("DELETE /internal/spaces/" + LAB_ID + "/software/" + SOFTWARE_ID,
                new Answer(204, "application/json", ""));
    }

    @Test
    void step3Fails503AndTheSoftwaresAreRemovedWithoutCallingTheInstalled() throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/software-requests/" + REQUEST_ID + "/install"))
                .header("Authorization", "Bearer " + token("USER", "COLLABORATOR"))
                .method("PATCH", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.body()).contains("O serviço de solicitações está indisponível; nada foi alterado.");
        assertThat(FakeServices.CALLS).extracting(Call::service, Call::method, Call::path).containsExactly(
                tuple("requests-service", "POST", "/internal/software-requests/" + REQUEST_ID + "/install/check"),
                tuple("spaces-service", "POST", "/internal/spaces/" + LAB_ID + "/software"),
                tuple("spaces-service", "POST", "/internal/spaces/" + LAB_ID + "/software"),
                tuple("spaces-service", "DELETE", "/internal/spaces/" + LAB_ID + "/software/" + SOFTWARE_ID),
                tuple("spaces-service", "DELETE", "/internal/spaces/" + LAB_ID + "/software/" + SOFTWARE_ID));
    }

    private static String token(String... roles) {
        NimbusJwtEncoder encoder = NimbusJwtEncoder
                .withSecretKey(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")).build();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("scea").subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).claim("roles", List.of(roles)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
