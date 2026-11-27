package br.edu.ucsal.as.scea.orchestrator.saga;

import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient;
import java.util.UUID;

/**
 * The answer of the registration of a professor, the same of the monolith (RF015, D25, IDA-11): the professor,
 * its account, where the invitation went and whether the e-mail left. The front-end of the 1st unit shows
 * "Convite enviado para …" or asks to resend it (RN029, RF049).
 */
public record CreatedProfessorResponse(AcademicClient.Professor professor, UUID accountId, String invitationSentTo,
                                       boolean emailSent) {
}
