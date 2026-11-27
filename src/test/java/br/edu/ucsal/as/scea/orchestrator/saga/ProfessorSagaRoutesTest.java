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
 * POST /professors end to end through the orchestrator against fake academic and identity services (ORQ-02):
 * the calls in order with the body and the token, the answer of the monolith, and the compensation really sent.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class ProfessorSagaRoutesTest {

    private static final String SECRET = "test-secret-with-at-least-32-bytes-for-hs256";
    private static final String PROFESSOR_ID = "00000000-0000-0000-0000-000000000004";
    private static final String BODY = """
            {"centerId":"00000000-0000-0000-0000-000000000002","registrationNumber":"M-1","fullName":"Ana Souza",
             "email":"ana@ucsal.br","phone":"71999990000"}""";
    private static final String PROFESSOR = """
            {"id":"%s","accountId":null,"centerId":"00000000-0000-0000-0000-000000000002","centerName":"CTC",
             "registrationNumber":"M-1","fullName":"Ana Souza","email":"ana@ucsal.br","phone":"71999990000",
             "registeredAt":"2026-11-27","status":"ACTIVE","statusHistory":[]}""".formatted(PROFESSOR_ID);

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void services(DynamicPropertyRegistry registry) {
        FakeServices.register(registry, "academic-service", "identity-service");
    }

    @BeforeEach
    void reset() {
        FakeServices.reset();
        FakeServices.ANSWERS.put("POST /internal/professors", Answer.json(201, PROFESSOR));
        FakeServices.ANSWERS.put("DELETE /internal/professors/" + PROFESSOR_ID, new Answer(204, "application/json", ""));
    }

    @Test
    void registrationAnswers201AsTheMonolith() throws Exception {
        FakeServices.ANSWERS.put("POST /internal/accounts/professors", Answer.json(201,
                "{\"accountId\":\"00000000-0000-0000-0000-000000000010\",\"invitationSent\":true}"));
        String token = token("ADMIN");

        HttpResponse<String> response = post(BODY, token);

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.body()).contains("\"accountId\":\"00000000-0000-0000-0000-000000000010\"",
                "\"invitationSentTo\":\"ana@ucsal.br\"", "\"emailSent\":true", "\"professor\":{\"id\":\"" + PROFESSOR_ID);
        assertThat(FakeServices.CALLS).extracting(Call::service, Call::method, Call::path).containsExactly(
                tuple("academic-service", "POST", "/internal/professors"),
                tuple("identity-service", "POST", "/internal/accounts/professors"));
        assertThat(FakeServices.CALLS.get(1).body()).contains("\"professorId\":\"" + PROFESSOR_ID, "\"email\":\"ana@ucsal.br\"");
        assertThat(FakeServices.CALLS).extracting(Call::authorization).containsOnly("Bearer " + token);
    }

    @Test
    void loginTakenRemovesTheProfessorAndAnswersTheErrorOfTheIdentity() throws Exception {
        FakeServices.ANSWERS.put("POST /internal/accounts/professors", Answer.json(409, """
                {"status":409,"error":"Conflito","message":"Este e-mail já é o login de outra conta.",
                 "path":"/internal/accounts/professors","timestamp":"2026-11-27T03:00:00-03:00",
                 "fields":[{"field":"email","message":"Este e-mail já é o login de outra conta."}]}"""));

        HttpResponse<String> response = post(BODY, token("ADMIN"));

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("Este e-mail já é o login de outra conta.", "\"path\":\"/professors\"");
        assertThat(FakeServices.CALLS).extracting(Call::service, Call::method, Call::path).containsExactly(
                tuple("academic-service", "POST", "/internal/professors"),
                tuple("identity-service", "POST", "/internal/accounts/professors"),
                tuple("academic-service", "DELETE", "/internal/professors/" + PROFESSOR_ID));
    }

    /** The validation is the one of the academic-service: its 400 with the fields reaches the front-end. */
    @Test
    void invalidBodyAnswersTheFieldsOfTheAcademicService() throws Exception {
        FakeServices.ANSWERS.put("POST /internal/professors", Answer.json(400, """
                {"status":400,"error":"Requisição inválida","message":"Há campos inválidos na requisição.",
                 "path":"/internal/professors","timestamp":"2026-11-27T03:00:00-03:00",
                 "fields":[{"field":"email","message":"deve ser um endereço de e-mail bem formado"}]}"""));

        HttpResponse<String> response = post(BODY.replace("ana@ucsal.br", "não-é-e-mail"), token("ADMIN"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("\"field\":\"email\"");
        assertThat(FakeServices.CALLS).extracting(Call::service).containsExactly("academic-service");
    }

    @Test
    void unknownFieldIsRefusedAsInTheMonolith() throws Exception {
        assertThat(post(BODY.replace("}", ",\"password\":\"x\"}"), token("ADMIN")).statusCode()).isEqualTo(400);
        assertThat(FakeServices.CALLS).isEmpty();
    }

    @Test
    void onlyTheAdministratorRegisters() throws Exception {
        assertThat(post(BODY, token("USER", "COLLABORATOR")).statusCode()).isEqualTo(403);
        assertThat(FakeServices.CALLS).isEmpty();
    }

    /** ORQ-03 through the orchestrator: the 409 of the identity writes the data before back to the academic. */
    @Test
    void editionWithALoginTakenWritesTheDataBeforeBack() throws Exception {
        FakeServices.ANSWERS.put("GET /professors/" + PROFESSOR_ID, Answer.json(200, PROFESSOR));
        FakeServices.ANSWERS.put("PUT /internal/professors/" + PROFESSOR_ID, Answer.json(200,
                "{\"professor\":" + PROFESSOR.replace("ana@ucsal.br", "admin@ucsal.br") + ",\"previousEmail\":\"ana@ucsal.br\"}"));
        FakeServices.ANSWERS.put("PUT /internal/accounts/professors/" + PROFESSOR_ID + "/login", Answer.json(409,
                "{\"status\":409,\"error\":\"Conflito\",\"message\":\"Este e-mail já é o login de outra conta.\","
                        + "\"path\":\"/internal/accounts/professors/x/login\",\"timestamp\":\"2026-11-27T03:00:00-03:00\",\"fields\":[]}"));
        String token = token("ADMIN");

        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/professors/" + PROFESSOR_ID))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token)
                .PUT(HttpRequest.BodyPublishers.ofString("""
                        {"registrationNumber":"M-1","fullName":"Outro Nome","email":"admin@ucsal.br","phone":"71999990000"}"""))
                .build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(409);
        assertThat(response.body()).contains("Este e-mail já é o login de outra conta.", "\"path\":\"/professors/" + PROFESSOR_ID);
        assertThat(FakeServices.CALLS).extracting(Call::service, Call::method).containsExactly(
                tuple("academic-service", "GET"), tuple("academic-service", "PUT"), tuple("identity-service", "PUT"),
                tuple("academic-service", "PUT"));
        // The compensation sends the data before, the name included.
        assertThat(FakeServices.CALLS.getLast().body()).contains("\"fullName\":\"Ana Souza\"", "\"email\":\"ana@ucsal.br\"");
        assertThat(FakeServices.CALLS).extracting(Call::authorization).containsOnly("Bearer " + token);
    }

    /** ORQ-04 through the orchestrator: the identity down after the deactivation reactivates the professor. */
    @Test
    void deactivationWithTheAccountNotBlockedReactivatesTheProfessor() throws Exception {
        FakeServices.ANSWERS.put("PATCH /internal/professors/" + PROFESSOR_ID + "/deactivate",
                Answer.json(200, PROFESSOR.replace("\"ACTIVE\"", "\"INACTIVE\"")));
        FakeServices.ANSWERS.put("PATCH /internal/accounts/professors/" + PROFESSOR_ID + "/deactivate", Answer.json(404,
                "{\"status\":404,\"error\":\"Não encontrado\",\"message\":\"Conta de acesso do docente não encontrada.\","
                        + "\"path\":\"/internal/accounts/professors/x/deactivate\",\"timestamp\":\"2026-11-27T03:00:00-03:00\",\"fields\":[]}"));
        FakeServices.ANSWERS.put("PATCH /internal/professors/" + PROFESSOR_ID + "/reactivate", Answer.json(200, PROFESSOR));

        HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/professors/" + PROFESSOR_ID + "/deactivate"))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token("ADMIN"))
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"reason\":\"Afastamento\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("Conta de acesso do docente não encontrada.");
        assertThat(FakeServices.CALLS).extracting(Call::service, Call::method, Call::path).containsExactly(
                tuple("academic-service", "PATCH", "/internal/professors/" + PROFESSOR_ID + "/deactivate"),
                tuple("identity-service", "PATCH", "/internal/accounts/professors/" + PROFESSOR_ID + "/deactivate"),
                tuple("academic-service", "PATCH", "/internal/professors/" + PROFESSOR_ID + "/reactivate"));
        assertThat(FakeServices.CALLS.getFirst().body()).contains("\"reason\":\"Afastamento\"");
    }

    private HttpResponse<String> post(String body, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/professors"))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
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
