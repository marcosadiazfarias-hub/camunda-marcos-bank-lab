package br.com.itau.conta.adapter.out.observability;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.CamundaFuture;
import io.camunda.client.api.command.TopologyRequestStep1;
import io.camunda.client.api.response.BrokerInfo;
import io.camunda.client.api.response.Topology;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CamundaHealthIndicatorTest {

    @Mock
    private CamundaClient camundaClient;

    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnUpWithClusterDetailsWhenTopologySucceeds() {
        TopologyRequestStep1 step1 = mock(TopologyRequestStep1.class);
        CamundaFuture<Topology> future = mock(CamundaFuture.class);
        Topology topology = mock(Topology.class);

        when(camundaClient.newTopologyRequest()).thenReturn(step1);
        when(step1.send()).thenReturn(future);
        when(future.join()).thenReturn(topology);
        when(topology.getClusterSize()).thenReturn(1);
        when(topology.getPartitionsCount()).thenReturn(1);
        when(topology.getBrokers()).thenReturn(List.of(mock(BrokerInfo.class)));

        CamundaHealthIndicator indicator = new CamundaHealthIndicator(camundaClient);
        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails())
                .containsEntry("clusterSize", 1)
                .containsEntry("partitionsCount", 1)
                .containsEntry("brokersCount", 1);
    }

    @Test
    void shouldReturnDownWhenTopologyFails() {
        when(camundaClient.newTopologyRequest()).thenThrow(new RuntimeException("Broker offline"));

        CamundaHealthIndicator indicator = new CamundaHealthIndicator(camundaClient);
        Health health = indicator.health();

        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
    }
}
