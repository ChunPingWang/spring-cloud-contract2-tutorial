package org.springframework.samples.petclinic.api.contract;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.stubrunner.spring.AutoConfigureStubRunner;
import org.springframework.cloud.contract.stubrunner.spring.StubRunnerProperties;
import org.springframework.samples.petclinic.api.dto.OwnerDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Consumer 端契約測試 — api-gateway 對 customers-service 的呼叫。
 * <p>
 * StubRunner 會自動:
 * 1. 從 local Maven repo 載入 customers-service 的 stubs jar
 * 2. 啟動 WireMock server 在 port 8090
 * 3. 註冊所有契約定義的 stub mapping
 * <p>
 * Consumer (本服務) 用相同的 DTO 反序列化 stub 回應,
 * 驗證 Consumer 對 Producer 契約的「使用方式」永遠對齊。
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    classes = CustomersServiceConsumerContractTest.TestConfig.class
)
@ActiveProfiles("test")
@AutoConfigureStubRunner(
    ids = "org.springframework.samples.petclinic.client:spring-petclinic-customers-service:+:stubs:8090",
    stubsMode = StubRunnerProperties.StubsMode.LOCAL
)
class CustomersServiceConsumerContractTest {

    @org.springframework.boot.SpringBootConfiguration
    static class TestConfig { }

    private final WebClient webClient = WebClient.builder()
        .baseUrl("http://localhost:8090")
        .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
        .build();

    @Test
    void shouldGetAllOwnersFromStub() {
        List<OwnerDetails> owners = webClient.get()
            .uri("/owners")
            .retrieve()
            .bodyToFlux(OwnerDetails.class)
            .collectList()
            .block();

        assertThat(owners).hasSize(2);
        assertThat(owners.get(0).getFirstName()).isEqualTo("George");
        assertThat(owners.get(0).getLastName()).isEqualTo("Franklin");
        assertThat(owners.get(0).getCity()).isEqualTo("Madison");
        assertThat(owners.get(1).getFirstName()).isEqualTo("Betty");
    }

    @Test
    void shouldGetSingleOwnerFromStub() {
        OwnerDetails owner = webClient.get()
            .uri("/owners/1")
            .retrieve()
            .bodyToMono(OwnerDetails.class)
            .block();

        assertThat(owner).isNotNull();
        assertThat(owner.getId()).isEqualTo(1);
        assertThat(owner.getFirstName()).isEqualTo("George");
        assertThat(owner.getTelephone()).isEqualTo("6085551023");
        // 驗證 Consumer DTO 能正確反序列化 pets 欄位 (即使為空陣列)
        assertThat(owner.getPets()).isEmpty();
    }
}
