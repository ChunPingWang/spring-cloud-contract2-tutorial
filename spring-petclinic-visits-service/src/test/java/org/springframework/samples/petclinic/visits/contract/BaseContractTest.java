package org.springframework.samples.petclinic.visits.contract;

import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.springframework.samples.petclinic.visits.model.Visit;
import org.springframework.samples.petclinic.visits.model.VisitRepository;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.TimeZone;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;

/**
 * visits-service 契約測試的基底類別。
 * 依契約定義準備固定的 Visit 資料,並啟動 standalone Controller。
 */
public abstract class BaseContractTest {

    @BeforeEach
    public void setup() throws Exception {
        VisitRepository visitRepository = Mockito.mock(VisitRepository.class);

        // Jackson 預設用 UTC 序列化日期,所以解析時也要用 UTC 才能對齊契約字串
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd");
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        Date jan = fmt.parse("2023-01-15");
        Date feb = fmt.parse("2023-02-10");

        Visit visit1 = Visit.visit()
            .id(1)
            .petId(1)
            .description("Annual checkup")
            .date(jan)
            .build();

        Visit visit2 = Visit.visit()
            .id(2)
            .petId(1)
            .description("Vaccination")
            .date(feb)
            .build();

        given(visitRepository.findByPetIdIn(anyList()))
            .willReturn(Arrays.asList(visit1, visit2));

        given(visitRepository.findByPetId(1))
            .willReturn(Arrays.asList(visit1, visit2));

        // 模擬 JPA 儲存後自動分配 id
        given(visitRepository.save(any(Visit.class)))
            .willAnswer(invocation -> {
                Visit input = invocation.getArgument(0);
                ReflectionTestUtils.setField(input, "id", 100);
                return input;
            });

        // VisitResource 為 package-private,用反射建立物件
        Class<?> resourceClass = Class.forName(
            "org.springframework.samples.petclinic.visits.web.VisitResource");
        Constructor<?> ctor = resourceClass.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        Object visitResource = ctor.newInstance(visitRepository);

        RestAssuredMockMvc.standaloneSetup(visitResource);
    }
}
