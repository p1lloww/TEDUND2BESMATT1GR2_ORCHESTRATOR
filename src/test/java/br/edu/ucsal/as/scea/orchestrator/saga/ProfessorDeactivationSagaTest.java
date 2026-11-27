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
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Professor;
import br.edu.ucsal.as.scea.orchestrator.client.AcademicClient.Reason;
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

/** The saga of the deactivation (ORQ-04) with the clients replaced by mocks: the order and the reactivation. */
@ExtendWith(MockitoExtension.class)
class ProfessorDeactivationSagaTest {

    private static final UUID ID = UUID.randomUUID();
    private static final Reason REASON = new Reason("Afastamento");
    private static final Professor INACTIVE = new Professor(ID, null, UUID.randomUUID(), "CTC", "M-1", "Ana Souza",
            "ana@ucsal.br", "71999990000", LocalDate.of(2026, 11, 27), "INACTIVE", List.of());

    @Mock
    private AcademicClient academic;
    @Mock
    private IdentityClient identity;

    private ProfessorDeactivationSaga saga;

    @BeforeEach
    void setUp() {
        saga = new ProfessorDeactivationSaga(academic, identity);
    }

    @Test
    void deactivatesTheProfessorThenBlocksTheAccount() {
        when(academic.deactivate(ID, REASON)).thenReturn(INACTIVE);

        assertThat(saga.deactivate(ID, REASON).status()).isEqualTo("INACTIVE");
        InOrder order = inOrder(academic, identity);
        order.verify(academic).deactivate(ID, REASON);
        order.verify(identity).deactivate(ID);
        verify(academic, never()).reactivate(any());
    }

    /** E.g. 422 "O docente já está inativo." or 400 without reason: nothing changed, nothing to undo. */
    @Test
    void refusedDeactivationStopsBeforeTheAccount() {
        ServiceCallException alreadyInactive = new ServiceCallException("academic-service", HttpStatus.UNPROCESSABLE_CONTENT,
                "{}".getBytes(), null);
        when(academic.deactivate(ID, REASON)).thenThrow(alreadyInactive);

        assertThatThrownBy(() -> saga.deactivate(ID, REASON)).isSameAs(alreadyInactive);
        verifyNoInteractions(identity);
    }

    /** Decision of the card: a professor without account is refused as in the monolith (404), undoing the deactivation. */
    @Test
    void accountNotFoundReactivatesTheProfessorAndPassesThe404On() {
        when(academic.deactivate(ID, REASON)).thenReturn(INACTIVE);
        ServiceCallException noAccount = new ServiceCallException("identity-service", HttpStatus.NOT_FOUND, "{}".getBytes(), null);
        doThrow(noAccount).when(identity).deactivate(ID);

        assertThatThrownBy(() -> saga.deactivate(ID, REASON)).isSameAs(noAccount);
        InOrder order = inOrder(academic, identity);
        order.verify(identity).deactivate(ID);
        order.verify(academic).reactivate(ID);
    }

    @Test
    void identityOffTheAirReactivatesTheProfessor() {
        when(academic.deactivate(ID, REASON)).thenReturn(INACTIVE);
        doThrow(new ServiceUnavailableException("O serviço de contas de acesso está indisponível.")).when(identity).deactivate(ID);

        assertThatThrownBy(() -> saga.deactivate(ID, REASON)).isInstanceOf(ServiceUnavailableException.class);
        verify(academic).reactivate(ID);
    }

    @Test
    void failedCompensationAnswersThatTheDeactivationWasLeftHalfDone() {
        when(academic.deactivate(ID, REASON)).thenReturn(INACTIVE);
        doThrow(new ServiceUnavailableException("identity fora do ar")).when(identity).deactivate(ID);
        when(academic.reactivate(ID)).thenThrow(new ServiceUnavailableException("academic fora do ar"));

        assertThatThrownBy(() -> saga.deactivate(ID, REASON))
                .isInstanceOf(SagaIncompleteException.class)
                .hasMessageContaining("ficou inativo, mas a conta de acesso continua ativa");
    }
}
