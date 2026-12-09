package br.com.itau.conta.adapter.out.observability;

import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.Topology;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Component
public class CamundaHealthIndicator implements HealthIndicator {

    private final CamundaClient camundaClient;

    public CamundaHealthIndicator(CamundaClient camundaClient) {
        this.camundaClient = camundaClient;
    }

    @Override
    public Health health() {
        try {
            Topology topology = camundaClient.newTopologyRequest().send().join();
            return Health.up()
                    .withDetail("clusterSize", topology.getClusterSize())
                    .withDetail("partitionsCount", topology.getPartitionsCount())
                    .withDetail("brokersCount", topology.getBrokers().size())
                    .build();
        } catch (Exception ex) {
            return Health.down(ex).build();
        }
    }
}
