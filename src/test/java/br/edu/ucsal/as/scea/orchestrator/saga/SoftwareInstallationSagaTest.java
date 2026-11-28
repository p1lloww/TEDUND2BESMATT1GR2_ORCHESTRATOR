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

import br.edu.ucsal.as.scea.orchestrator.client.RequestsClient;
import br.edu.ucsal.as.scea.orchestrator.client.RequestsClient.InstallationPlan;
import br.edu.ucsal.as.scea.orchestrator.client.ServiceCallException;
import br.edu.ucsal.as.scea.orchestrator.client.SpacesClient;
import br.edu.ucsal.as.scea.orchestrator.client.SpacesClient.InstalledSoftware;
import br.edu.ucsal.as.scea.orchestrator.client.SpacesClient.RegisteredSoftware;
import br.edu.ucsal.as.scea.shared.exception.ServiceUnavailableException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The saga of the installation (ORQ-05) with the clients replaced by mocks: the order and the compensation. */
@ExtendWith(MockitoExtension.class)
class SoftwareInstallationSagaTest {

    private static final UUID REQUEST_ID = UUID.randomUUID();
    private static final UUID LAB_ID = UUID.randomUUID();
    private static final UUID FIRST_ID = UUID.randomUUID();
    private static final UUID SECOND_ID = UUID.randomUUID();
    private static final InstalledSoftware ECLIPSE =
            new InstalledSoftware("Eclipse", "https://eclipse.org", "FREE", "Aulas de Java", List.of());
    private static final InstalledSoftware MATLAB =
            new InstalledSoftware("MATLAB", "https://mathworks.com", "PROPRIETARY", "Cálculo numérico", List.of());
    private static final InstallationPlan PLAN = new InstallationPlan(REQUEST_ID, LAB_ID, List.of(ECLIPSE, MATLAB));
    private static final JsonNode INSTALLED = JsonMapper.builder().build()
            .readTree("{\"id\":\"" + REQUEST_ID + "\",\"status\":\"INSTALLED\"}");

    @Mock
    private RequestsClient requests;
    @Mock
    private SpacesClient spaces;

    private SoftwareInstallationSaga saga;

    @BeforeEach
    void setUp() {
        saga = new SoftwareInstallationSaga(requests, spaces);
    }

    @Test
    void checksRegistersEachSoftwareThenMarksTheRequestInstalled() {
        when(requests.checkInstallation(REQUEST_ID)).thenReturn(PLAN);
        when(spaces.registerSoftware(LAB_ID, ECLIPSE)).thenReturn(new RegisteredSoftware(FIRST_ID));
        when(spaces.registerSoftware(LAB_ID, MATLAB)).thenReturn(new RegisteredSoftware(SECOND_ID));
        when(requests.markInstalled(REQUEST_ID)).thenReturn(INSTALLED);

        assertThat(saga.install(REQUEST_ID)).isSameAs(INSTALLED);
        InOrder order = inOrder(requests, spaces);
        order.verify(requests).checkInstallation(REQUEST_ID);
        order.verify(spaces).registerSoftware(LAB_ID, ECLIPSE);
        order.verify(spaces).registerSoftware(LAB_ID, MATLAB);
        order.verify(requests).markInstalled(REQUEST_ID);
        verify(spaces, never()).removeSoftware(any(), any());
    }

    /** E.g. 422 "not approved" or the lab of another CA (RN015): nothing changed, nothing to undo. */
    @Test
    void refusedCheckStopsBeforeTheLab() {
        ServiceCallException otherCenter = new ServiceCallException("requests-service", HttpStatus.UNPROCESSABLE_CONTENT,
                "{}".getBytes(), null);
        when(requests.checkInstallation(REQUEST_ID)).thenThrow(otherCenter);

        assertThatThrownBy(() -> saga.install(REQUEST_ID)).isSameAs(otherCenter);
        verifyNoInteractions(spaces);
        verify(requests, never()).markInstalled(any());
    }

    /** Decision of the card: a software refused in the middle removes the ones already registered. */
    @Test
    void softwareRefusedRemovesTheOnesAlreadyRegistered() {
        when(requests.checkInstallation(REQUEST_ID)).thenReturn(PLAN);
        when(spaces.registerSoftware(LAB_ID, ECLIPSE)).thenReturn(new RegisteredSoftware(FIRST_ID));
        ServiceCallException labInactive = new ServiceCallException("spaces-service", HttpStatus.UNPROCESSABLE_CONTENT,
                "{}".getBytes(), null);
        when(spaces.registerSoftware(LAB_ID, MATLAB)).thenThrow(labInactive);

        assertThatThrownBy(() -> saga.install(REQUEST_ID)).isSameAs(labInactive);
        verify(spaces).removeSoftware(LAB_ID, FIRST_ID);
        verify(requests, never()).markInstalled(any());
    }

    @Test
    void requestNotMarkedRemovesEverySoftwareNewestFirst() {
        when(requests.checkInstallation(REQUEST_ID)).thenReturn(PLAN);
        when(spaces.registerSoftware(LAB_ID, ECLIPSE)).thenReturn(new RegisteredSoftware(FIRST_ID));
        when(spaces.registerSoftware(LAB_ID, MATLAB)).thenReturn(new RegisteredSoftware(SECOND_ID));
        when(requests.markInstalled(REQUEST_ID)).thenThrow(new ServiceUnavailableException("requests fora do ar"));

        assertThatThrownBy(() -> saga.install(REQUEST_ID)).isInstanceOf(ServiceUnavailableException.class);
        InOrder order = inOrder(spaces);
        order.verify(spaces).removeSoftware(LAB_ID, SECOND_ID);
        order.verify(spaces).removeSoftware(LAB_ID, FIRST_ID);
    }

    /** Decision of the card: one removal failing does not stop the others; the answer says what was left. */
    @Test
    void failedCompensationRemovesTheOthersAndAnswersWhatWasLeft() {
        when(requests.checkInstallation(REQUEST_ID)).thenReturn(PLAN);
        when(spaces.registerSoftware(LAB_ID, ECLIPSE)).thenReturn(new RegisteredSoftware(FIRST_ID));
        when(spaces.registerSoftware(LAB_ID, MATLAB)).thenReturn(new RegisteredSoftware(SECOND_ID));
        when(requests.markInstalled(REQUEST_ID)).thenThrow(new ServiceUnavailableException("requests fora do ar"));
        doThrow(new ServiceUnavailableException("spaces fora do ar")).when(spaces).removeSoftware(LAB_ID, SECOND_ID);

        assertThatThrownBy(() -> saga.install(REQUEST_ID))
                .isInstanceOf(SagaIncompleteException.class)
                .hasMessageContaining("1 software(s) ficaram registrados no laboratório");
        verify(spaces).removeSoftware(LAB_ID, FIRST_ID);
    }

    @Test
    void requestWithoutSoftwareGoesStraightToInstalled() {
        when(requests.checkInstallation(REQUEST_ID)).thenReturn(new InstallationPlan(REQUEST_ID, LAB_ID, List.of()));
        when(requests.markInstalled(REQUEST_ID)).thenReturn(INSTALLED);

        assertThat(saga.install(REQUEST_ID)).isSameAs(INSTALLED);
        verifyNoInteractions(spaces);
    }
}
