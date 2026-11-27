package br.edu.ucsal.as.scea.orchestrator.saga;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Email;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Professor;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.ProfessorChanges;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.UpdatedProfessor;
import br.edu.ucsal.as.scea.orchestrator.client.IdentityClient;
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

/** The saga of the edition (ORQ-03) with the clients replaced by mocks: when the identity is called and the whole undo. */
@ExtendWith(MockitoExtension.class)
class ProfessorUpdateSagaTest {

    private static final UUID ID = UUID.randomUUID();
    private static final Professor BEFORE = professor("Ana Souza", "ana@ucsal.br");

    @Mock
    private AcademicClient academic;
    @Mock
    private IdentityClient identity;

    private ProfessorUpdateSaga saga;

    @BeforeEach
    void setUp() {
        saga = new ProfessorUpdateSaga(academic, identity);
        when(academic.get(ID)).thenReturn(BEFORE);
    }

    @Test
    void sameEmailCallsOnlyTheAcademicService() {
        ProfessorChanges changes = new ProfessorChanges("M-1", "Ana Souza Lima", "ana@ucsal.br", "71999990000");
        when(academic.update(ID, changes)).thenReturn(new UpdatedProfessor(professor("Ana Souza Lima", "ana@ucsal.br"), "ana@ucsal.br"));

        assertThat(saga.update(ID, changes).fullName()).isEqualTo("Ana Souza Lima");
        verifyNoInteractions(identity);
    }

    @Test
    void newEmailChangesTheLoginAfterTheProfessor() {
        ProfessorChanges changes = new ProfessorChanges("M-1", "Ana Souza", "ana.nova@ucsal.br", "71999990000");
        when(academic.update(ID, changes)).thenReturn(new UpdatedProfessor(professor("Ana Souza", "ana.nova@ucsal.br"), "ana@ucsal.br"));

        assertThat(saga.update(ID, changes).email()).isEqualTo("ana.nova@ucsal.br");
        InOrder order = inOrder(academic, identity);
        order.verify(academic).update(ID, changes);
        order.verify(identity).changeLogin(ID, new Email("ana.nova@ucsal.br"));
    }

    /** The login keeps the e-mail as typed: a change of case also changes it, as in the monolith (D15). */
    @Test
    void changeOfCaseAlsoChangesTheLogin() {
        ProfessorChanges changes = new ProfessorChanges("M-1", "Ana Souza", "Ana@UCSal.br", "71999990000");
        when(academic.update(ID, changes)).thenReturn(new UpdatedProfessor(professor("Ana Souza", "Ana@UCSal.br"), "ana@ucsal.br"));

        saga.update(ID, changes);

        verify(identity).changeLogin(ID, new Email("Ana@UCSal.br"));
    }

    /** RN027: the new e-mail is another login; the professor gets back ALL the data it had, then the 409 goes on. */
    @Test
    void refusedLoginUndoesTheWholeEdition() {
        ProfessorChanges changes = new ProfessorChanges("M-9", "Outro Nome", "admin@ucsal.br", "71988880000");
        when(academic.update(ID, changes)).thenReturn(new UpdatedProfessor(professor("Outro Nome", "admin@ucsal.br"), "ana@ucsal.br"));
        ServiceCallException loginTaken = new ServiceCallException("identity-service", HttpStatus.CONFLICT, "{}".getBytes(), null);
        doThrow(loginTaken).when(identity).changeLogin(eq(ID), any());

        assertThatThrownBy(() -> saga.update(ID, changes)).isSameAs(loginTaken);
        InOrder order = inOrder(academic, identity);
        order.verify(academic).update(ID, changes);
        order.verify(identity).changeLogin(eq(ID), any());
        order.verify(academic).update(ID, new ProfessorChanges("M-1", "Ana Souza", "ana@ucsal.br", "71999990000"));
    }

    @Test
    void identityOffTheAirAlsoUndoesTheEdition() {
        ProfessorChanges changes = new ProfessorChanges("M-1", "Ana Souza", "ana.nova@ucsal.br", "71999990000");
        when(academic.update(ID, changes)).thenReturn(new UpdatedProfessor(professor("Ana Souza", "ana.nova@ucsal.br"), "ana@ucsal.br"));
        doThrow(new ServiceUnavailableException("O serviço de contas de acesso está indisponível."))
                .when(identity).changeLogin(eq(ID), any());

        assertThatThrownBy(() -> saga.update(ID, changes)).isInstanceOf(ServiceUnavailableException.class);
        verify(academic, times(2)).update(eq(ID), any());
    }

    @Test
    void failedCompensationAnswersThatTheEditionWasLeftHalfDone() {
        ProfessorChanges changes = new ProfessorChanges("M-1", "Ana Souza", "ana.nova@ucsal.br", "71999990000");
        when(academic.update(ID, changes)).thenReturn(new UpdatedProfessor(professor("Ana Souza", "ana.nova@ucsal.br"), "ana@ucsal.br"));
        doThrow(new ServiceCallException("identity-service", HttpStatus.CONFLICT, "{}".getBytes(), null))
                .when(identity).changeLogin(eq(ID), any());
        when(academic.update(ID, BEFORE.changes())).thenThrow(new ServiceUnavailableException("academic fora do ar"));

        assertThatThrownBy(() -> saga.update(ID, changes))
                .isInstanceOf(SagaIncompleteException.class)
                .hasMessageContaining("Não foi possível concluir nem desfazer a edição");
    }

    /** The academic refused the edition (e.g. 409 registration number): nothing was changed, nothing to undo. */
    @Test
    void refusedEditionStopsTheSaga() {
        ProfessorChanges changes = new ProfessorChanges("M-2", "Ana Souza", "ana@ucsal.br", "71999990000");
        ServiceCallException taken = new ServiceCallException("academic-service", HttpStatus.CONFLICT, "{}".getBytes(), null);
        when(academic.update(ID, changes)).thenThrow(taken);

        assertThatThrownBy(() -> saga.update(ID, changes)).isSameAs(taken);
        verifyNoInteractions(identity);
        verify(academic, times(1)).update(eq(ID), any());
    }

    private static Professor professor(String name, String email) {
        return new Professor(ID, null, UUID.randomUUID(), "CTC", "M-1", name, email, "71999990000",
                LocalDate.of(2026, 11, 27), "ACTIVE", List.of());
    }
}
