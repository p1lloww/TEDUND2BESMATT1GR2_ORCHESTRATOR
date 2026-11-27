package br.edu.ucsal.as.scea.orchestrator.client;

import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Only in the tests: calls the clients inside a request, as the controllers of the sagas will (ORQ-02 to 05). */
@RestController
@RequestMapping("/test/clients")
class ClientsTestController {

    static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000004");

    private final AcademicClient academic;
    private final IdentityClient identity;
    private final SpacesClient spaces;
    private final RequestsClient requests;

    ClientsTestController(AcademicClient academic, IdentityClient identity, SpacesClient spaces, RequestsClient requests) {
        this.academic = academic;
        this.identity = identity;
        this.spaces = spaces;
        this.requests = requests;
    }

    @PostMapping("/professors")
    AcademicClient.Professor register() {
        return academic.register(new AcademicClient.NewProfessor(ID, "M-1", "Ana Souza", "ana@ucsal.br", "71999990000"));
    }

    @DeleteMapping("/professors")
    void remove() {
        academic.removeAfterFailedRegistration(ID);
    }

    @PostMapping("/accounts")
    IdentityClient.CreatedAccount createAccount() {
        return identity.create(new IdentityClient.NewAccount(ID, "ana@ucsal.br"));
    }

    @PostMapping("/software")
    SpacesClient.RegisteredSoftware registerSoftware() {
        return spaces.registerSoftware(ID, new SpacesClient.InstalledSoftware("Eclipse", "https://eclipse.org",
                "FREE", "Aulas de Java", List.of()));
    }

    @PostMapping("/installation")
    RequestsClient.InstallationPlan checkInstallation() {
        return requests.checkInstallation(ID);
    }

    @PostMapping("/installed")
    JsonNode markInstalled() {
        return requests.markInstalled(ID);
    }

    @PostMapping("/deactivation")
    AcademicClient.Professor deactivate() {
        return academic.deactivate(ID, new AcademicClient.Reason("Afastamento"));
    }
}
