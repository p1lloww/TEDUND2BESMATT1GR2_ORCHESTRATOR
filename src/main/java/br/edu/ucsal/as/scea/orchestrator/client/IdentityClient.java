package br.edu.ucsal.as.scea.orchestrator.client;

import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PatchExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;

/**
 * The access account of a professor in the identity-service (IDA-04), the second step of the sagas ORQ-02
 * to ORQ-04. Mirrors {@code InternalAccountController} of TEDUND2BESMATT1GR2_IDENTITY.
 */
@HttpExchange("/internal/accounts/professors")
public interface IdentityClient {

    /** ORQ-02, step 2: account without password and the invitation; 409 if the e-mail is another login (RN027). */
    @PostExchange
    CreatedAccount create(@RequestBody NewAccount account);

    /** ORQ-03, step 2: the login follows the new e-mail; a pending invitation goes to it (RF016, D25). */
    @PutExchange("/{professorId}/login")
    void changeLogin(@PathVariable UUID professorId, @RequestBody AcademicClient.Email email);

    /** ORQ-04, step 2: blocks the login and revokes links and tokens (RF017, RN028). */
    @PatchExchange("/{professorId}/deactivate")
    void deactivate(@PathVariable UUID professorId);

    record NewAccount(UUID professorId, String email) {
    }

    /** {@code invitationSent} is the real outcome of the e-mail, read after the commit (RN029). */
    record CreatedAccount(UUID accountId, boolean invitationSent) {
    }
}
