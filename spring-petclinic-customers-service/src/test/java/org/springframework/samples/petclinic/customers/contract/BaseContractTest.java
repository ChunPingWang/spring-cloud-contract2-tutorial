package org.springframework.samples.petclinic.customers.contract;

import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.springframework.samples.petclinic.customers.model.Owner;
import org.springframework.samples.petclinic.customers.model.OwnerRepository;
import org.springframework.samples.petclinic.customers.model.Pet;
import org.springframework.samples.petclinic.customers.model.PetRepository;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

/**
 * Spring Cloud Contract 自動生成的測試會繼承此類別。
 * 用 Mockito 取代真實 Repository,並以 RestAssuredMockMvc 啟動 standalone Controller,
 * 不需要拉起完整 Spring Context 或真實資料庫,契約測試啟動極快。
 *
 * OwnerResource 與 PetResource 為 package-private,以反射建立 instance 即可注入測試。
 */
public abstract class BaseContractTest {

    @BeforeEach
    public void setup() throws Exception {
        OwnerRepository ownerRepository = Mockito.mock(OwnerRepository.class);
        PetRepository petRepository = Mockito.mock(PetRepository.class);

        Owner george = newOwner(1, "George", "Franklin",
            "110 W. Liberty St.", "Madison", "6085551023");
        Owner betty = newOwner(2, "Betty", "Davis",
            "638 Cardinal Ave.", "Sun Prairie", "6085551749");

        given(ownerRepository.findAll())
            .willReturn(Arrays.asList(george, betty));

        given(ownerRepository.findById(1))
            .willReturn(Optional.of(george));

        given(ownerRepository.findById(999))
            .willReturn(Optional.empty());

        given(ownerRepository.save(any(Owner.class)))
            .willAnswer(invocation -> {
                Owner saved = invocation.getArgument(0);
                ReflectionTestUtils.setField(saved, "id", 3);
                return saved;
            });

        given(petRepository.save(any(Pet.class)))
            .willAnswer(invocation -> {
                Pet saved = invocation.getArgument(0);
                ReflectionTestUtils.setField(saved, "id", 100);
                return saved;
            });

        Object ownerResource = newInstance(
            "org.springframework.samples.petclinic.customers.web.OwnerResource",
            ownerRepository);
        Object petResource = newInstance(
            "org.springframework.samples.petclinic.customers.web.PetResource",
            petRepository, ownerRepository);

        RestAssuredMockMvc.standaloneSetup(ownerResource, petResource);
    }

    private static Owner newOwner(int id, String firstName, String lastName,
                                  String address, String city, String telephone) {
        Owner owner = new Owner();
        ReflectionTestUtils.setField(owner, "id", id);
        owner.setFirstName(firstName);
        owner.setLastName(lastName);
        owner.setAddress(address);
        owner.setCity(city);
        owner.setTelephone(telephone);
        return owner;
    }

    private static Object newInstance(String fqcn, Object... args) throws Exception {
        Class<?> clazz = Class.forName(fqcn);
        for (Constructor<?> c : clazz.getDeclaredConstructors()) {
            if (c.getParameterTypes().length == args.length) {
                c.setAccessible(true);
                return c.newInstance(args);
            }
        }
        throw new IllegalStateException("No matching constructor for " + fqcn);
    }
}
