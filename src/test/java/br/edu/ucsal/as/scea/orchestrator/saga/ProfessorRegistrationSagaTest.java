package br.edu.ucsal.as.scea.orchestrator.saga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.NewProfessor;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Professor;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient.CreatedAccount;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient.NewAccount;
import br.edu.ucsal.as.scea.orchestrator.client.ServiceCallException;
import br.edu.ucsal.as.scea.shared.exception.ServiceUnavailableException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

/** The saga of the registration (ORQ-02) with the clients replaced by mocks: the order of the steps and the compensation. */
@ExtendWith(MockitoExtension.class)
class ProfessorRegistrationSagaTest {

    private static final UUID PROFESSOR_ID = UUID.randomUUID();
    private static final UUID ACCOUNT_ID = UUID.randomUUID();
    private static final NewProfessor REQUEST =
            new NewProfessor(UUID.randomUUID(), "M-1", "Ana Souza", "ana@ucsal.br", "71999990000");
    private static final Professor PROFESSOR = new Professor(PROFESSOR_ID, null, REQUEST.centerId(), "CTC", "M-1",
            "Ana Souza", "ana@ucsal.br", "71999990000", LocalDate.of(2026, 11, 27), "ACTIVE", List.of());

    @Mock
    private AcademicClient academic;
    @Mock
    private IdentityClient identity;

    private ProfessorRegistrationSaga saga;

    @BeforeEach
    void setUp() {
        saga = new ProfessorRegistrationSaga(academic, identity);
    }

    @Test
    void registersTheProfessorThenTheAccountAndAnswersAsTheMonolith() {
        when(academic.register(REQUEST)).thenReturn(PROFESSOR);
        when(identity.create(new NewAccount(PROFESSOR_ID, "ana@ucsal.br"))).thenReturn(new CreatedAccount(ACCOUNT_ID, true));

        CreatedProfessorResponse created = saga.register(REQUEST);

        assertThat(created.accountId()).isEqualTo(ACCOUNT_ID);
        assertThat(created.professor().accountId()).isEqualTo(ACCOUNT_ID);
        assertThat(created.professor().id()).isEqualTo(PROFESSOR_ID);
        assertThat(created.invitationSentTo()).isEqualTo("ana@ucsal.br");
        assertThat(created.emailSent()).isTrue();
        // The account points to the professor by id (D15): the professor must exist first.
        InOrder order = inOrder(academic, identity);
        order.verify(academic).register(REQUEST);
        order.verify(identity).create(any());
        verify(academic, never()).removeAfterFailedRegistration(any());
    }

    /** RN029: the e-mail did not leave, the registration stands and the administrator resends it. */
    @Test
    void invitationNotSentKeepsTheRegistration() {
        when(academic.register(REQUEST)).thenReturn(PROFESSOR);
        when(identity.create(any())).thenReturn(new CreatedAccount(ACCOUNT_ID, false));

        assertThat(saga.register(REQUEST).emailSent()).isFalse();
        verify(academic, never()).removeAfterFailedRegistration(any());
    }

    /** The professor was refused (e.g. 409 registration number): nothing was done, so nothing is undone. */
    @Test
    void refusedProfessorStopsTheSagaBeforeTheAccount() {
        ServiceCallException refused = refusal(HttpStatus.CONFLICT);
        when(academic.register(REQUEST)).thenThrow(refused);

        assertThatThrownBy(() -> saga.register(REQUEST)).isSameAs(refused);
        verifyNoInteractions(identity);
        verify(academic, never()).removeAfterFailedRegistration(any());
    }

    /** RN027: the e-mail is the login of another account; the professor is removed and the 409 goes on. */
    @Test
    void refusedAccountRemovesTheProfessorAndPassesTheErrorOn() {
        ServiceCallException loginTaken = refusal(HttpStatus.CONFLICT);
        when(academic.register(REQUEST)).thenReturn(PROFESSOR);
        when(identity.create(any())).thenThrow(loginTaken);

        assertThatThrownBy(() -> saga.register(REQUEST)).isSameAs(loginTaken);
        InOrder order = inOrder(academic, identity);
        order.verify(identity).create(any());
        order.verify(academic).removeAfterFailedRegistration(PROFESSOR_ID);
    }

    @Test
    void identityOffTheAirAlsoRemovesTheProfessor() {
        ServiceUnavailableException down = new ServiceUnavailableException("O serviço de contas de acesso está indisponível.");
        when(academic.register(REQUEST)).thenReturn(PROFESSOR);
        when(identity.create(any())).thenThrow(down);

        assertThatThrownBy(() -> saga.register(REQUEST)).isSameAs(down);
        verify(academic).removeAfterFailedRegistration(PROFESSOR_ID);
    }

    /** The limit of every saga: the undo also failed, so the answer says it plainly instead of the 409. */
    @Test
    void failedCompensationAnswersThatTheRegistrationWasLeftHalfDone() {
        when(academic.register(REQUEST)).thenReturn(PROFESSOR);
        when(identity.create(any())).thenThrow(refusal(HttpStatus.CONFLICT));
        doThrow(new ServiceUnavailableException("O serviço de estrutura acadêmica está indisponível."))
                .when(academic).removeAfterFailedRegistration(PROFESSOR_ID);

        assertThatThrownBy(() -> saga.register(REQUEST))
                .isInstanceOf(SagaIncompleteException.class)
                .hasMessage("Não foi possível concluir nem desfazer o cadastro: o docente de matrícula M-1 ficou sem "
                        + "conta de acesso. Avise o administrador do sistema.");
    }

    private static ServiceCallException refusal(HttpStatus status) {
        return new ServiceCallException("identity-service", status, "{}".getBytes(), null);
    }
}
