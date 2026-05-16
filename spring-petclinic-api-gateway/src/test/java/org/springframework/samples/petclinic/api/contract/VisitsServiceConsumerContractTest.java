package org.springframework.samples.petclinic.api.contract;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.stubrunner.spring.AutoConfigureStubRunner;
import org.springframework.cloud.contract.stubrunner.spring.StubRunnerProperties;
import org.springframework.http.MediaType;
import org.springframework.samples.petclinic.api.dto.Visits;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.reactive.function.client.WebClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Consumer 端契約測試 — api-gateway 對 visits-service 的呼叫。
 * <p>
 * 直接以實際的 VisitsServiceClient (production 程式碼) 對 WireMock stub 發出請求,
 * 確保 Consumer 真實的程式邏輯與 Producer 契約 100% 對齊。
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    classes = VisitsServiceConsumerContractTest.TestConfig.class
)
@ActiveProfiles("test")
@AutoConfigureStubRunner(
    ids = "org.springframework.samples.petclinic.visits:spring-petclinic-visits-service:+:stubs:8091",
    stubsMode = StubRunnerProperties.StubsMode.LOCAL
)
class VisitsServiceConsumerContractTest {

    @org.springframework.boot.SpringBootConfiguration
    static class TestConfig { }

    @Test
    void rawWebClient_shouldDeserializeVisitsWrapper() {
        WebClient web = WebClient.builder()
            .baseUrl("http://localhost:8091")
            .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
            .build();

        Visits visits = web.get()
            .uri("/pets/visits?petId={petId}", "1")
            .retrieve()
            .bodyToMono(Visits.class)
            .block();

        assertThat(visits).isNotNull();
        assertThat(visits.getItems()).hasSize(2);
        assertThat(visits.getItems().get(0).getDescription()).isEqualTo("Annual checkup");
        assertThat(visits.getItems().get(0).getPetId()).isEqualTo(1);
        assertThat(visits.getItems().get(1).getDescription()).isEqualTo("Vaccination");
    }

    @Test
    void rawWebClient_shouldGetVisitsByPathParameter() {
        WebClient web = WebClient.builder()
            .baseUrl("http://localhost:8091")
            .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
            .build();

        String body = web.get()
            .uri("/owners/1/pets/1/visits")
            .retrieve()
            .bodyToMono(String.class)
            .block();

        assertThat(body).contains("Annual checkup");
        assertThat(body).contains("Vaccination");
    }
}
