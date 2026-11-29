package br.edu.ucsal.as.scea.orchestrator.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import br.edu.ucsal.as.scea.orchestrator.client.RequestsClient.InstallationPlan;
import br.edu.ucsal.as.scea.shared.exception.ServiceUnavailableException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The failure provoked for the demonstration (QUA-02, D58): off by default, only the step 3 when on. */
class DemoFailureTest {

    private final RequestsClient real = mock(RequestsClient.class);

    @Test
    void withoutThePropertyTheRealClientIsUsed() {
        assertThat(DemoFailure.requests(real, "")).isSameAs(real);
        assertThat(DemoFailure.requests(real, null)).isSameAs(real);
    }

    @Test
    void unknownStepStopsTheStart() {
        assertThatThrownBy(() -> DemoFailure.requests(real, "installation.check"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("installation.check");
    }

    @Test
    void whenOnTheCheckGoesToTheServiceAndMarkInstalledAnswers503WithoutCallingIt() {
        UUID id = UUID.randomUUID();
        InstallationPlan plan = new InstallationPlan(id, UUID.randomUUID(), List.of());
        when(real.checkInstallation(id)).thenReturn(plan);

        RequestsClient failing = DemoFailure.requests(real, DemoFailure.MARK_INSTALLED);

        assertThat(failing.checkInstallation(id)).isSameAs(plan);
        assertThatThrownBy(() -> failing.markInstalled(id))
                .isInstanceOf(ServiceUnavailableException.class)
                .hasMessage("O serviço de solicitações está indisponível; nada foi alterado. Tente novamente mais tarde.");
        verify(real).checkInstallation(id);
        verifyNoMoreInteractions(real);
    }
}
