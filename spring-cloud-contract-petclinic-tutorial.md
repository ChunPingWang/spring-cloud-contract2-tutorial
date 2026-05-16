# Spring Cloud Contract 完整教學
## 以 Spring Boot 2 Petclinic Microservices 為實戰案例

> **版本資訊**
> - Spring Boot: 2.3.12.RELEASE
> - Spring Cloud: Hoxton.SR12
> - Spring Cloud Contract: 2.2.8.RELEASE
> - Java: **8**（本教學鎖定 JDK 8，JDK 11 亦相容）
> - 基礎專案: spring-petclinic-microservices (Spring Boot 2.3.x tag / commit)
>
> **為什麼是 Boot 2.3？**
> Spring Boot 2.4+ 的最低 JDK 要求已提升至 11。
> 要使用 JDK 8，必須選擇 Boot 2.3.x + Spring Cloud Hoxton 組合。

---

## 目錄

1. [背景與動機](#1-背景與動機)
2. [核心概念](#2-核心概念)
3. [環境準備](#3-環境準備)
4. [專案架構總覽](#4-專案架構總覽)
5. [Lab 1：Producer 端 — customers-service 契約定義與驗證](#5-lab-1producer-端--customers-service-契約定義與驗證)
6. [Lab 2：Consumer 端 — api-gateway 使用 Stub Runner 測試](#6-lab-2consumer-端--api-gateway-使用-stub-runner-測試)
7. [Lab 3：Producer 端 — visits-service 契約定義與驗證](#7-lab-3producer-端--visits-service-契約定義與驗證)
8. [Lab 4：Consumer 端 — api-gateway 驗證 visits-service 契約](#8-lab-4consumer-端--api-gateway-驗證-visits-service-契約)
9. [Lab 5：契約中使用動態值與正則表達式](#9-lab-5契約中使用動態值與正則表達式)
10. [Lab 6：YAML 格式契約定義](#10-lab-6yaml-格式契約定義)
11. [Lab 7：契約破壞場景模擬與偵測](#11-lab-7契約破壞場景模擬與偵測)
12. [Lab 8：Messaging 契約（選修 — Spring Cloud Stream）](#12-lab-8messaging-契約選修--spring-cloud-stream)
13. [CI/CD 整合策略](#13-cicd-整合策略)
14. [最佳實踐與常見陷阱](#14-最佳實踐與常見陷阱)
15. [附錄：完整版本對照表](#15-附錄完整版本對照表)

---

## 1. 背景與動機

在微服務架構中，服務之間透過 REST API 或 Messaging 通訊。傳統的整合測試需要啟動所有上下游服務，成本高且回饋慢。Spring Cloud Contract 提供了 **Consumer Driven Contract (CDC)** 的解決方案：

- **Producer（提供者）** 定義契約，自動生成驗證測試，確保 API 實作與契約一致
- **Consumer（消費者）** 使用 Producer 產生的 Stub JAR，無需啟動真實服務即可進行整合測試
- 任何一方破壞契約，CI 立刻失敗，快速回饋

### 為什麼選 Petclinic Microservices？

Spring Petclinic Microservices 是 Spring 官方維護的微服務範例，包含真實的跨服務呼叫場景：

- `api-gateway` 呼叫 `customers-service` 取得 Owner/Pet 資料
- `api-gateway` 呼叫 `visits-service` 取得 Visit 資料
- `api-gateway` 呼叫 `vets-service` 取得獸醫資料

這些都是 Contract Testing 的完美案例。

---

## 2. 核心概念

### 2.1 角色定義

| 角色 | 說明 | Petclinic 對應 |
|------|------|----------------|
| **Producer** | 提供 REST API 的服務 | `customers-service`, `visits-service`, `vets-service` |
| **Consumer** | 呼叫 Producer API 的服務 | `api-gateway` |

### 2.2 運作流程

```
┌─────────────────────────────────────────────────────────────────┐
│                    CDC 工作流程                                   │
│                                                                 │
│  1. Consumer 團隊提出 API 需求（或 Producer 定義契約）              │
│  2. 在 Producer 專案中撰寫契約定義（Groovy DSL / YAML）            │
│  3. Spring Cloud Contract Maven Plugin 自動生成：                 │
│     ├── 驗證測試（確保 Producer 實作符合契約）                      │
│     └── Stub JAR（WireMock stub 打包）                           │
│  4. Producer 執行 mvn clean install：                            │
│     ├── 自動生成的測試通過 → 契約有效                              │
│     └── Stub JAR 安裝到 Maven local repo                        │
│  5. Consumer 測試使用 @AutoConfigureStubRunner 載入 Stub          │
│     └── WireMock 自動啟動，模擬 Producer 回應                     │
│  6. 任何一方破壞契約 → 測試失敗 → CI 阻斷                         │
└─────────────────────────────────────────────────────────────────┘
```

### 2.3 關鍵元件

| 元件 | 用途 |
|------|------|
| `spring-cloud-contract-verifier` | Producer 端：契約驗證 + 測試自動生成 |
| `spring-cloud-contract-maven-plugin` | Maven plugin：生成測試程式碼與 Stub JAR |
| `spring-cloud-starter-contract-stub-runner` | Consumer 端：自動載入 Stub 並啟動 WireMock |
| 契約定義檔（`.groovy` 或 `.yml`） | 描述 request/response 的規格 |
| Base Test Class | Producer 端的測試基底類別，設定 MockMvc 或 RestAssured |

---

## 3. 環境準備

### 3.1 取得 Spring Boot 2 版本

```bash
# Clone 官方倉庫
git clone https://github.com/spring-petclinic/spring-petclinic-microservices.git
cd spring-petclinic-microservices

# 查看可用的 tags（找 Spring Boot 2.3.x 的版本）
git tag -l

# ⚠️ 關鍵：必須切到 Spring Boot 2.3.x 時期的 commit
# Spring Boot 2.4+ 不再支援 JDK 8
# 方法一：找 tag（如 v2.3.x 或類似命名）
# 方法二：找 2020~2021 年期間的 commit
git log --oneline --before="2021-06-01" | head -20
# 選一個合適的 commit hash
git checkout <commit-hash>

# 或者直接使用保留 Boot 2.3 的社群 fork：
# git clone https://github.com/erickmob/spring-petclinic-microservices.git
```

### 3.2 確認版本

打開根目錄 `pom.xml`，確認以下版本：

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>2.3.12.RELEASE</version>  <!-- 必須是 2.3.x 才支援 JDK 8 -->
</parent>

<properties>
    <java.version>1.8</java.version>  <!-- JDK 8 -->
    <spring-cloud.version>Hoxton.SR12</spring-cloud.version>
</properties>
```

> **Coding Agent 注意**：  
> 如果原始 pom.xml 的 Boot 版本高於 2.3.x（如 2.6、2.7），  
> 需要手動降級到 `2.3.12.RELEASE`，並將 `spring-cloud.version` 改為 `Hoxton.SR12`。  
> 同時確認所有子模組沒有使用 Boot 2.4+ 才引入的 API（如 `spring.config.import`）。

### 3.3 專案結構確認

```
spring-petclinic-microservices/
├── spring-petclinic-api-gateway/        ← Consumer（呼叫其他服務）
├── spring-petclinic-customers-service/  ← Producer（Owner/Pet API）
├── spring-petclinic-visits-service/     ← Producer（Visit API）
├── spring-petclinic-vets-service/       ← Producer（Vet API）
├── spring-petclinic-config-server/
├── spring-petclinic-discovery-server/
├── docker-compose.yml
└── pom.xml
```

### 3.4 先確認專案能正常編譯

```bash
./mvnw clean compile -DskipTests
```

### 3.5 JDK 8 相容性檢查清單

在正式開始 Lab 之前，確認以下事項：

```bash
# 確認 JDK 版本
java -version
# 預期輸出: java version "1.8.0_xxx" 或 openjdk version "1.8.0_xxx"

# 確認沒有使用 JDK 11+ 語法（var, text blocks, records 等）
# 在整個專案中搜尋 'var ' 開頭的區域變數宣告
grep -rn "^\s*var " --include="*.java" .

# 確認 pom.xml 中 maven.compiler.source/target 為 1.8
grep -r "java.version" pom.xml
```

**JDK 8 常見相容性問題**：

| 問題 | 解法 |
|------|------|
| `javax.annotation` 找不到 | JDK 8 內建，不需額外處理（JDK 11+ 才需要加依賴） |
| Spring Boot 2.4+ API 不存在 | 確認已降級到 2.3.x |
| `spring.config.import` 不認識 | 這是 Boot 2.4+ 新配置方式，2.3.x 使用 `bootstrap.yml` |
| Lombok 版本不相容 | 確認 Lombok ≥ 1.18.12（Boot 2.3 預設相容） |

---

## 4. 專案架構總覽

### 4.1 服務間通訊關係

```
                    ┌──────────────────┐
                    │   api-gateway    │
                    │   (Consumer)     │
                    └──────┬───────────┘
                           │
              ┌────────────┼────────────┐
              │            │            │
              ▼            ▼            ▼
   ┌──────────────┐ ┌───────────┐ ┌──────────┐
   │  customers   │ │  visits   │ │   vets   │
   │  -service    │ │  -service │ │ -service │
   │ (Producer)   │ │(Producer) │ │(Producer)│
   └──────────────┘ └───────────┘ └──────────┘
```

### 4.2 核心 REST API（Spring Boot 2 版）

**customers-service**

| Method | Path | 說明 |
|--------|------|------|
| GET | `/owners` | 取得所有 Owner |
| GET | `/owners/{ownerId}` | 取得單一 Owner（含 Pets） |
| POST | `/owners` | 新增 Owner |
| PUT | `/owners/{ownerId}` | 更新 Owner |
| GET | `/owners/{ownerId}/pets/{petId}` | 取得單一 Pet |
| POST | `/owners/{ownerId}/pets` | 新增 Pet |
| PUT | `/owners/{ownerId}/pets/{petId}` | 更新 Pet |

**visits-service**

| Method | Path | 說明 |
|--------|------|------|
| GET | `/pets/visits?petId={id1,id2,...}` | 依 Pet ID 列表查詢 Visit |
| POST | `/owners/*/pets/{petId}/visits` | 新增 Visit |

**vets-service**

| Method | Path | 說明 |
|--------|------|------|
| GET | `/vets` | 取得所有獸醫 |

---

## 5. Lab 1：Producer 端 — customers-service 契約定義與驗證

這是整個教學最核心的 Lab，一步步建立 Producer 端的契約測試。

### 5.1 新增 Maven 依賴

在 `spring-petclinic-customers-service/pom.xml` 中加入：

```xml
<!-- 在 <dependencyManagement> 中確認 Spring Cloud BOM -->
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>org.springframework.cloud</groupId>
            <artifactId>spring-cloud-dependencies</artifactId>
            <version>${spring-cloud.version}</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<!-- 在 <dependencies> 中加入 -->
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-contract-verifier</artifactId>
    <scope>test</scope>
</dependency>

<!-- 在 <build><plugins> 中加入 -->
<plugin>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-contract-maven-plugin</artifactId>
    <version>${spring-cloud-contract.version}</version>
    <extensions>true</extensions>
    <configuration>
        <baseClassForTests>
            org.springframework.samples.petclinic.customers.contract.BaseContractTest
        </baseClassForTests>
        <testFramework>JUNIT5</testFramework>
        <!-- Contract 2.2.x 支援 JUNIT5，JDK 8 完全相容 -->
    </configuration>
</plugin>
```

> **注意**：`spring-cloud-contract.version` 需要與 `spring-cloud.version` 匹配。  
> 對於 Spring Cloud Hoxton.SR12，Contract 版本為 `2.2.8.RELEASE`。  
> 需要在 properties 中明確宣告：  
> `<spring-cloud-contract.version>2.2.8.RELEASE</spring-cloud-contract.version>`

### 5.2 建立 Base Test Class

在 `customers-service` 的 test 目錄下建立：

```
src/test/java/org/springframework/samples/petclinic/customers/contract/
    BaseContractTest.java
```

```java
package org.springframework.samples.petclinic.customers.contract;

import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.springframework.samples.petclinic.customers.model.Owner;
import org.springframework.samples.petclinic.customers.model.OwnerRepository;
import org.springframework.samples.petclinic.customers.model.Pet;
import org.springframework.samples.petclinic.customers.model.PetRepository;
import org.springframework.samples.petclinic.customers.model.PetType;
import org.springframework.samples.petclinic.customers.web.OwnerResource;
import org.springframework.samples.petclinic.customers.web.PetResource;

import java.util.Arrays;
import java.util.Date;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;

/**
 * Spring Cloud Contract 自動生成的測試會繼承此類別。
 * 我們在這裡設定 MockMvc 和 Mock 資料，
 * 不需要啟動完整的 Spring Context 或真實資料庫。
 */
public abstract class BaseContractTest {

    private OwnerResource ownerResource;
    private PetResource petResource;
    private OwnerRepository ownerRepository;
    private PetRepository petRepository;

    @BeforeEach
    public void setup() {
        ownerRepository = Mockito.mock(OwnerRepository.class);
        petRepository = Mockito.mock(PetRepository.class);

        ownerResource = new OwnerResource(ownerRepository);
        petResource = new PetResource(ownerRepository, petRepository);

        // --- Mock 資料準備 ---
        PetType catType = new PetType();
        catType.setId(1);
        catType.setName("cat");

        Pet pet1 = new Pet();
        pet1.setId(1);
        pet1.setName("Leo");
        pet1.setType(catType);
        pet1.setBirthDate(new Date());

        Owner owner1 = new Owner();
        owner1.setId(1);
        owner1.setFirstName("George");
        owner1.setLastName("Franklin");
        owner1.setAddress("110 W. Liberty St.");
        owner1.setCity("Madison");
        owner1.setTelephone("6085551023");
        // 注意：依據實際 Owner 類別的實作方式設定 pets
        // owner1.addPet(pet1);  // 如果有此方法

        Owner owner2 = new Owner();
        owner2.setId(2);
        owner2.setFirstName("Betty");
        owner2.setLastName("Davis");
        owner2.setAddress("638 Cardinal Ave.");
        owner2.setCity("Sun Prairie");
        owner2.setTelephone("6085551749");

        // --- 設定 Mock 行為 ---
        given(ownerRepository.findAll())
            .willReturn(Arrays.asList(owner1, owner2));

        given(ownerRepository.findById(1))
            .willReturn(Optional.of(owner1));

        given(ownerRepository.findById(999))
            .willReturn(Optional.empty());

        given(ownerRepository.save(any(Owner.class)))
            .willAnswer(invocation -> {
                Owner saved = invocation.getArgument(0);
                saved.setId(3);
                return saved;
            });

        // 設定 RestAssuredMockMvc
        RestAssuredMockMvc.standaloneSetup(ownerResource, petResource);
    }
}
```

> **重要提示給 Coding Agent**：  
> 實際的 `Owner`、`Pet`、`PetType` 類別的欄位名稱和建構方式  
> 需要對照 `customers-service` 原始碼來調整。  
> 請先執行 `find . -name "Owner.java" -path "*/model/*"` 確認類別結構。

### 5.3 撰寫第一份契約 — 取得所有 Owners

在 `customers-service` 中建立契約目錄：

```
src/test/resources/contracts/owner/
    shouldReturnAllOwners.groovy
```

```groovy
import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_return_all_owners"
    description "當 GET /owners 時，應回傳所有 Owner 列表"

    request {
        method GET()
        url "/owners"
        headers {
            accept(applicationJson())
        }
    }

    response {
        status OK()
        headers {
            contentType(applicationJson())
        }
        body([
            [
                id       : 1,
                firstName: "George",
                lastName : "Franklin",
                address  : "110 W. Liberty St.",
                city     : "Madison",
                telephone: "6085551023"
            ],
            [
                id       : 2,
                firstName: "Betty",
                lastName : "Davis",
                address  : "638 Cardinal Ave.",
                city     : "Sun Prairie",
                telephone: "6085551749"
            ]
        ])
    }
}
```

### 5.4 撰寫第二份契約 — 根據 ID 取得單一 Owner

```
src/test/resources/contracts/owner/
    shouldReturnOwnerById.groovy
```

```groovy
import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_return_owner_by_id"
    description "當 GET /owners/1 時，應回傳 George Franklin"

    request {
        method GET()
        url "/owners/1"
        headers {
            accept(applicationJson())
        }
    }

    response {
        status OK()
        headers {
            contentType(applicationJson())
        }
        body(
            id       : 1,
            firstName: "George",
            lastName : "Franklin",
            address  : "110 W. Liberty St.",
            city     : "Madison",
            telephone: "6085551023"
        )
    }
}
```

### 5.5 撰寫第三份契約 — 新增 Owner

```
src/test/resources/contracts/owner/
    shouldCreateOwner.groovy
```

```groovy
import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_create_owner"
    description "當 POST /owners 帶有效 JSON body 時，應回傳 201"

    request {
        method POST()
        url "/owners"
        headers {
            contentType(applicationJson())
            accept(applicationJson())
        }
        body(
            firstName: "Carlos",
            lastName : "Estaban",
            address  : "2335 Independence La.",
            city     : "Waunakee",
            telephone: "6085555487"
        )
    }

    response {
        status CREATED()   // 201，依實際 Controller 回傳調整
        headers {
            contentType(applicationJson())
        }
        body(
            id       : $(anyPositiveInt()),  // 動態匹配
            firstName: "Carlos",
            lastName : "Estaban",
            address  : "2335 Independence La.",
            city     : "Waunakee",
            telephone: "6085555487"
        )
    }
}
```

> **Coding Agent 注意**：  
> 實際的 `OwnerResource` 可能回傳 200 而非 201。  
> 請先查看 Controller 的 `@PostMapping` 確認實際的 HTTP Status Code。  
> 如果是 `@ResponseStatus(HttpStatus.CREATED)` 就用 `CREATED()`；  
> 如果沒有明確標註就用 `OK()`。

### 5.6 執行 Producer 端驗證

```bash
cd spring-petclinic-customers-service
../mvnw clean install
```

**Maven Plugin 會做以下事情：**

1. 讀取 `src/test/resources/contracts/` 下所有契約
2. 在 `target/generated-test-sources/contracts/` 自動生成 JUnit 5 測試（JDK 8 相容）
3. 測試繼承 `BaseContractTest`，使用 RestAssured MockMvc 驗證
4. 測試通過後，打包 `*-stubs.jar` 到 `target/` 並安裝到 local Maven repo

**驗證生成的測試**：

```bash
# 查看自動生成的測試程式碼
find target/generated-test-sources -name "*.java" | head -10
cat target/generated-test-sources/contracts/org/springframework/samples/petclinic/customers/contract/OwnerTest.java
```

**驗證 Stub JAR**：

```bash
# 確認 stubs jar 已經產生
ls -la target/*-stubs.jar

# 確認已安裝到 local repo
ls ~/.m2/repository/org/springframework/samples/petclinic/customers/spring-petclinic-customers-service/
```

---

## 6. Lab 2：Consumer 端 — api-gateway 使用 Stub Runner 測試

### 6.1 新增 Maven 依賴

在 `spring-petclinic-api-gateway/pom.xml` 中加入：

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-contract-stub-runner</artifactId>
    <scope>test</scope>
</dependency>

<!-- 如果需要 WireMock -->
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-contract-wiremock</artifactId>
    <scope>test</scope>
</dependency>
```

### 6.2 理解 api-gateway 如何呼叫 customers-service

先找到 api-gateway 中呼叫 customers-service 的程式碼。通常會有一個
REST client（可能用 `WebClient`、`RestTemplate` 或 `FeignClient`）。

```bash
# 在 api-gateway 中搜尋對 customers-service 的呼叫
grep -r "customers-service" spring-petclinic-api-gateway/src/ --include="*.java"
grep -r "owners" spring-petclinic-api-gateway/src/ --include="*.java"
```

> **Coding Agent 注意**：  
> Spring Boot 2.3 時期的 api-gateway 通常使用 **Spring Cloud Gateway（WebFlux）**  
> 或更早期的 **Zuul proxy**。如果是純路由轉發模式，  
> Consumer 測試的重點在驗證「Gateway 能正確路由到 stub」。  
> 如果 api-gateway 有自己的 BFF（Backend for Frontend）邏輯  
> （例如聚合 customers + visits 資料），則可以在 BFF 層寫 Consumer 測試。  
> Boot 2.3 的 Petclinic 通常已使用 Spring Cloud Gateway，而非 Zuul。

### 6.3 撰寫 Consumer 端整合測試

以下示範用 `RestTemplate` 或 `WebClient` 呼叫 stub 的場景：

```java
package org.springframework.samples.petclinic.api.boundary.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.stubrunner.spring.AutoConfigureStubRunner;
import org.springframework.cloud.contract.stubrunner.spring.StubRunnerProperties;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Consumer 端整合測試。
 * StubRunner 會自動：
 *   1. 從 local Maven repo 載入 customers-service 的 stubs jar
 *   2. 啟動 WireMock server 在指定 port
 *   3. 註冊所有契約定義的 stub mapping
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        // 將 customers-service 的 URL 指向 WireMock stub
        "customers-service.url=http://localhost:8081"
    }
)
@AutoConfigureStubRunner(
    ids = "org.springframework.samples.petclinic.customers:spring-petclinic-customers-service:+:stubs:8081",
    stubsMode = StubRunnerProperties.StubsMode.LOCAL
)
class OwnerApiContractTest {

    @Autowired
    private RestTemplate restTemplate;  // 或自訂的 client

    @Test
    void shouldGetAllOwners() {
        // 呼叫 WireMock stub（模擬 customers-service）
        String response = restTemplate.getForObject(
            "http://localhost:8081/owners",
            String.class
        );

        assertThat(response).isNotNull();
        assertThat(response).contains("George");
        assertThat(response).contains("Franklin");
    }

    @Test
    void shouldGetOwnerById() {
        String response = restTemplate.getForObject(
            "http://localhost:8081/owners/1",
            String.class
        );

        assertThat(response).isNotNull();
        assertThat(response).contains("George");
        assertThat(response).contains("Madison");
    }
}
```

### 6.4 Stub Runner 的 ids 格式說明

```
ids = "groupId:artifactId:version:classifier:port"

範例：
"org.springframework.samples.petclinic.customers:spring-petclinic-customers-service:+:stubs:8081"

各欄位：
  groupId    = Producer 的 Maven groupId
  artifactId = Producer 的 Maven artifactId
  version    = "+" 表示取最新版
  classifier = "stubs"（固定值）
  port       = WireMock 啟動的 port
```

> **Coding Agent 注意**：  
> `groupId` 和 `artifactId` 必須與 `customers-service/pom.xml` 完全一致。  
> 執行前需先確認 Lab 1 的 `mvn install` 已成功，stub jar 已在 local repo。

### 6.5 WebFlux 場景（如果 api-gateway 使用 WebClient）

> **JDK 8 + Contract 2.2.x 注意事項**：  
> Spring Cloud Contract 2.2.x 對 WebFlux/WebTestClient 的支援較為基礎。  
> 如果遇到問題，建議改用 `RestTemplate` 直接呼叫 WireMock stub，  
> 繞過 Gateway 路由層，專注測試 BFF 邏輯。

如果 api-gateway 是 WebFlux 應用（Spring Cloud Gateway），Consumer 測試需調整：

```java
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.gateway.discovery.locator.enabled=false"
    }
)
@AutoConfigureStubRunner(
    ids = "org.springframework.samples.petclinic.customers:spring-petclinic-customers-service:+:stubs:8081",
    stubsMode = StubRunnerProperties.StubsMode.LOCAL
)
class OwnerApiWebFluxContractTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void shouldGetAllOwnersThroughGateway() {
        webTestClient.get()
            .uri("/api/gateway/owners")  // 透過 gateway 路由
            .accept(MediaType.APPLICATION_JSON)
            .exchange()
            .expectStatus().isOk()
            .expectBody()
            .jsonPath("$[0].firstName").isEqualTo("George");
    }
}
```

### 6.6 執行 Consumer 端測試

```bash
cd spring-petclinic-api-gateway
../mvnw clean test
```

---

## 7. Lab 3：Producer 端 — visits-service 契約定義與驗證

### 7.1 新增 Maven 依賴

與 Lab 1 相同，在 `spring-petclinic-visits-service/pom.xml` 中加入：

```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-contract-verifier</artifactId>
    <scope>test</scope>
</dependency>

<plugin>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-contract-maven-plugin</artifactId>
    <version>${spring-cloud-contract.version}</version>
    <extensions>true</extensions>
    <configuration>
        <baseClassForTests>
            org.springframework.samples.petclinic.visits.contract.BaseContractTest
        </baseClassForTests>
        <testFramework>JUNIT5</testFramework>
    </configuration>
</plugin>
```

### 7.2 建立 Base Test Class

```java
package org.springframework.samples.petclinic.visits.contract;

import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;
import org.springframework.samples.petclinic.visits.model.Visit;
import org.springframework.samples.petclinic.visits.model.VisitRepository;
import org.springframework.samples.petclinic.visits.web.VisitResource;

import java.util.Arrays;
import java.util.Date;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;

public abstract class BaseContractTest {

    private VisitResource visitResource;
    private VisitRepository visitRepository;

    @BeforeEach
    public void setup() {
        visitRepository = Mockito.mock(VisitRepository.class);
        visitResource = new VisitResource(visitRepository);

        Visit visit1 = new Visit();
        visit1.setId(1);
        visit1.setPetId(1);
        visit1.setDate(new Date());
        visit1.setDescription("Annual checkup");

        Visit visit2 = new Visit();
        visit2.setId(2);
        visit2.setPetId(1);
        visit2.setDate(new Date());
        visit2.setDescription("Vaccination");

        given(visitRepository.findByPetIdIn(anyList()))
            .willReturn(Arrays.asList(visit1, visit2));

        RestAssuredMockMvc.standaloneSetup(visitResource);
    }
}
```

### 7.3 撰寫契約 — 依 Pet ID 查詢 Visits

```
src/test/resources/contracts/visit/
    shouldReturnVisitsForPetIds.groovy
```

```groovy
import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_return_visits_for_pet_ids"
    description "當 GET /pets/visits?petId=1 時，應回傳該 Pet 的所有 Visit"

    request {
        method GET()
        url("/pets/visits") {
            queryParameters {
                parameter "petId": "1"
            }
        }
        headers {
            accept(applicationJson())
        }
    }

    response {
        status OK()
        headers {
            contentType(applicationJson())
        }
        body(
            items: [
                [
                    id         : 1,
                    petId      : 1,
                    description: "Annual checkup"
                ],
                [
                    id         : 2,
                    petId      : 1,
                    description: "Vaccination"
                ]
            ]
        )
    }
}
```

> **Coding Agent 注意**：  
> visits-service 的 `VisitResource` 回傳格式可能是 `Visits` wrapper 物件  
> （包含 `items` 欄位），也可能是直接回傳 `List<Visit>`。  
> 請先查看實際的 Controller 程式碼確認回應結構。

### 7.4 撰寫契約 — 新增 Visit

```
src/test/resources/contracts/visit/
    shouldCreateVisit.groovy
```

```groovy
import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_create_visit"
    description "當 POST 新增 Visit 時，應回傳 201"

    request {
        method POST()
        url "/owners/1/pets/1/visits"
        headers {
            contentType(applicationJson())
            accept(applicationJson())
        }
        body(
            date       : "2023-01-15",
            description: "Dental cleaning"
        )
    }

    response {
        status CREATED()  // 依實際回傳調整
        headers {
            contentType(applicationJson())
        }
        body(
            id         : $(anyPositiveInt()),
            petId      : 1,
            description: "Dental cleaning"
        )
    }
}
```

### 7.5 執行驗證

```bash
cd spring-petclinic-visits-service
../mvnw clean install
```

---

## 8. Lab 4：Consumer 端 — api-gateway 驗證 visits-service 契約

### 8.1 Consumer 測試（多個 Stub 同時載入）

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@AutoConfigureStubRunner(
    ids = {
        "org.springframework.samples.petclinic.customers:spring-petclinic-customers-service:+:stubs:8081",
        "org.springframework.samples.petclinic.visits:spring-petclinic-visits-service:+:stubs:8082"
    },
    stubsMode = StubRunnerProperties.StubsMode.LOCAL
)
class PetclinicApiGatewayContractTest {

    @Test
    void shouldGetVisitsForPet() {
        RestTemplate restTemplate = new RestTemplate();

        String response = restTemplate.getForObject(
            "http://localhost:8082/pets/visits?petId=1",
            String.class
        );

        assertThat(response).isNotNull();
        assertThat(response).contains("Annual checkup");
    }

    @Test
    void shouldGetOwnersFromCustomersService() {
        RestTemplate restTemplate = new RestTemplate();

        String response = restTemplate.getForObject(
            "http://localhost:8081/owners",
            String.class
        );

        assertThat(response).isNotNull();
        assertThat(response).contains("George");
    }
}
```

---

## 9. Lab 5：契約中使用動態值與正則表達式

在真實場景中，回應中的某些欄位（如 ID、時間戳記）是動態生成的。  
Spring Cloud Contract 提供了豐富的動態值支援。

### 9.1 常用動態值函式

| 函式 | 說明 | 範例 |
|------|------|------|
| `anyUuid()` | 任意 UUID | `id: $(anyUuid())` |
| `anyPositiveInt()` | 正整數 | `id: $(anyPositiveInt())` |
| `anyNonEmptyString()` | 非空字串 | `name: $(anyNonEmptyString())` |
| `anyNonBlankString()` | 非空白字串 | `description: $(anyNonBlankString())` |
| `anyIpAddress()` | IP 地址 | `host: $(anyIpAddress())` |
| `anyEmail()` | Email 地址 | `email: $(anyEmail())` |
| `anyDate()` | 日期 (yyyy-MM-dd) | `date: $(anyDate())` |
| `anyDateTime()` | 日期時間 | `createdAt: $(anyDateTime())` |
| `anyBoolean()` | 布林值 | `active: $(anyBoolean())` |
| `regex(pattern)` | 自訂正則 | `phone: $(regex('[0-9]{10}'))` |

### 9.2 Consumer / Producer 雙面值

在契約中可以為 Consumer 和 Producer 分別指定不同的值：

```groovy
Contract.make {
    request {
        method GET()
        url "/owners/${value(consumer('1'), producer(regex('[0-9]+')))} "
    }
    response {
        status OK()
        body(
            // Consumer 看到的 stub 回傳固定值 "George"
            // Producer 測試驗證回傳值匹配正則
            firstName: $(
                consumer("George"),
                producer(regex("[A-Za-z]+"))
            ),
            id: $(
                consumer(1),
                producer(anyPositiveInt())
            ),
            telephone: $(
                consumer("6085551023"),
                producer(regex("[0-9]{10}"))
            )
        )
    }
}
```

**解讀**：
- `consumer(...)` → Stub 回傳給 Consumer 的固定值（WireMock 使用）
- `producer(...)` → Producer 自動生成測試中的斷言（Matcher/正則驗證）

### 9.3 進階範例 — 帶動態值的 Owner 契約

```groovy
import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_return_owner_with_dynamic_values"

    request {
        method GET()
        url $(consumer("/owners/1"), producer(regex("/owners/[0-9]+")))
        headers {
            accept(applicationJson())
        }
    }

    response {
        status OK()
        headers {
            contentType(applicationJson())
        }
        body(
            id       : $(consumer(1), producer(anyPositiveInt())),
            firstName: $(consumer("George"), producer(regex("[A-Za-z]+"))),
            lastName : $(consumer("Franklin"), producer(regex("[A-Za-z]+"))),
            address  : $(consumer("110 W. Liberty St."), producer(anyNonEmptyString())),
            city     : $(consumer("Madison"), producer(anyNonEmptyString())),
            telephone: $(consumer("6085551023"), producer(regex("[0-9]{10}")))
        )
    }
}
```

---

## 10. Lab 6：YAML 格式契約定義

除了 Groovy DSL，Spring Cloud Contract 也支援 YAML 格式，對不熟悉 Groovy 的團隊更友善。

### 10.1 YAML 契約範例 — 取得 Owner

```
src/test/resources/contracts/owner/
    shouldReturnOwnerById.yml
```

```yaml
name: should_return_owner_by_id_yaml
description: 當 GET /owners/1 時，應回傳 George Franklin（YAML 版）
request:
  method: GET
  url: /owners/1
  headers:
    Accept: application/json
response:
  status: 200
  headers:
    Content-Type: application/json
  body:
    id: 1
    firstName: "George"
    lastName: "Franklin"
    address: "110 W. Liberty St."
    city: "Madison"
    telephone: "6085551023"
```

### 10.2 YAML 契約帶 Matchers（動態值）

```yaml
name: should_return_owner_with_matchers
description: 使用 matchers 的 YAML 契約
request:
  method: GET
  url: /owners/1
  headers:
    Accept: application/json
response:
  status: 200
  headers:
    Content-Type: application/json
  body:
    id: 1
    firstName: "George"
    lastName: "Franklin"
    address: "110 W. Liberty St."
    city: "Madison"
    telephone: "6085551023"
  matchers:
    body:
      - path: $.id
        type: by_regex
        value: "[0-9]+"
      - path: $.firstName
        type: by_regex
        value: "[A-Za-z]+"
      - path: $.telephone
        type: by_regex
        value: "[0-9]{10}"
```

### 10.3 YAML 契約 — POST 請求

```yaml
name: should_create_owner_yaml
description: POST 新增 Owner（YAML 版）
request:
  method: POST
  url: /owners
  headers:
    Content-Type: application/json
    Accept: application/json
  body:
    firstName: "Carlos"
    lastName: "Estaban"
    address: "2335 Independence La."
    city: "Waunakee"
    telephone: "6085555487"
  matchers:
    body:
      - path: $.firstName
        type: by_regex
        value: ".+"
      - path: $.lastName
        type: by_regex
        value: ".+"
response:
  status: 201
  headers:
    Content-Type: application/json
  body:
    id: 3
    firstName: "Carlos"
    lastName: "Estaban"
  matchers:
    body:
      - path: $.id
        type: by_regex
        value: "[0-9]+"
```

---

## 11. Lab 7：契約破壞場景模擬與偵測

這是展示 Contract Testing 真正價值的 Lab。

### 11.1 場景一：Producer 修改回傳欄位名稱

**模擬破壞**：在 `customers-service` 中，將 `Owner.firstName` 改成 `Owner.first_name`

```java
// Owner.java - 模擬不小心改了 JSON field name
@JsonProperty("first_name")  // 原本沒有這個，或原本是 "firstName"
private String firstName;
```

**結果**：

```bash
cd spring-petclinic-customers-service
../mvnw clean test

# 預期輸出：
# ContractVerifierTest > should_return_all_owners FAILED
# 因為 response body 中找不到 "firstName" 欄位，而是 "first_name"
```

### 11.2 場景二：Producer 修改 URL 路徑

**模擬破壞**：將 `@GetMapping("/owners")` 改成 `@GetMapping("/api/owners")`

```bash
# 預期輸出：
# ContractVerifierTest > should_return_all_owners FAILED
# 因為 GET /owners 回傳 404
```

### 11.3 場景三：Producer 修改 HTTP Status Code

**模擬破壞**：將 POST `/owners` 的回應從 `201 Created` 改成 `200 OK`

```bash
# 預期輸出：
# ContractVerifierTest > should_create_owner FAILED
# 因為 status code 不匹配
```

### 11.4 場景四：Consumer 端偵測不到破壞（已安裝舊的 stub）

如果 Producer 發布了新版但 Consumer 還用舊 stub，Consumer 測試照樣通過——
這就是為什麼 CI/CD 流程中，Producer 和 Consumer 都需要跑測試。

**修正方式**：確保 CI 中 Producer 先 `mvn install` 再觸發 Consumer 的測試。

---

## 12. Lab 8：Messaging 契約（選修 — Spring Cloud Stream）

如果 Petclinic 加入了非同步通訊（例如：新增 Visit 後發送事件通知），
可以用 Spring Cloud Contract 驗證 Messaging 契約。

### 12.1 Messaging 契約範例

```groovy
import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_publish_visit_created_event"
    description "當新增 Visit 成功後，應發送 VisitCreated 事件到 visit-events topic"

    label "visit_created"

    // 沒有 HTTP request，是 messaging 觸發
    input {
        triggeredBy("createVisitAndPublishEvent()")
    }

    outputMessage {
        sentTo "visit-events"
        headers {
            header("contentType", applicationJson())
        }
        body(
            eventType  : "VISIT_CREATED",
            petId      : $(anyPositiveInt()),
            description: $(anyNonEmptyString()),
            visitDate  : $(anyDate())
        )
    }
}
```

### 12.2 Base Test Class 需要額外設定

```java
public abstract class BaseMessagingContractTest {

    @Autowired
    private VisitService visitService;

    // 契約中 triggeredBy("createVisitAndPublishEvent()") 對應的方法
    public void createVisitAndPublishEvent() {
        Visit visit = new Visit();
        visit.setPetId(1);
        visit.setDescription("Test visit");
        visit.setDate(new Date());
        visitService.createVisit(visit);  // 這個方法會發布事件
    }
}
```

> **提示**：Messaging 契約需要額外依賴 `spring-cloud-stream-test-binder` 或  
> 對應的 messaging test support。這屬於進階場景。

---

## 13. CI/CD 整合策略

### 13.1 推薦的 Pipeline 流程

```
┌─────────────────────────────────────────────────────────────┐
│                    CI/CD Pipeline                           │
│                                                             │
│  Stage 1: Producer Build & Contract Verify                  │
│  ├── git checkout producer-service                          │
│  ├── mvn clean install                                      │
│  │   ├── 自動生成契約測試                                     │
│  │   ├── 執行契約測試（驗證 Producer 實作）                    │
│  │   └── 打包 stubs.jar 並 deploy 到 Artifact Repo          │
│  └── mvn deploy（包含 stubs classifier）                    │
│                                                             │
│  Stage 2: Consumer Build & Stub Test                        │
│  ├── git checkout consumer-service                          │
│  ├── mvn clean test                                         │
│  │   ├── StubRunner 從 Artifact Repo 下載最新 stubs.jar      │
│  │   └── 執行 Consumer 整合測試                              │
│  └── 如果失敗 → 通知 Producer/Consumer 團隊                  │
│                                                             │
│  Stage 3: Deploy to Staging                                 │
│  └── 只有兩端測試都通過才部署                                  │
└─────────────────────────────────────────────────────────────┘
```

### 13.2 使用 Remote Stub Repository

在 CI 環境中，stub 通常存放在 Nexus / Artifactory：

**Producer 端 — 發布 stubs 到遠端 repo**：

```xml
<!-- pom.xml distributionManagement -->
<distributionManagement>
    <repository>
        <id>releases</id>
        <url>https://nexus.example.com/repository/maven-releases/</url>
    </repository>
    <snapshotRepository>
        <id>snapshots</id>
        <url>https://nexus.example.com/repository/maven-snapshots/</url>
    </snapshotRepository>
</distributionManagement>
```

```bash
# CI 中執行
./mvnw clean deploy
```

**Consumer 端 — 從遠端 repo 下載 stubs**：

```java
@AutoConfigureStubRunner(
    ids = "com.example:customers-service:+:stubs:8081",
    stubsMode = StubRunnerProperties.StubsMode.REMOTE,
    repositoryRoot = "https://nexus.example.com/repository/maven-snapshots/"
)
```

### 13.3 Jenkins / GitLab CI 範例

```yaml
# .gitlab-ci.yml 範例

stages:
  - build-producer
  - test-consumer
  - deploy

build-customers-service:
  stage: build-producer
  script:
    - cd spring-petclinic-customers-service
    - ../mvnw clean install deploy
  artifacts:
    paths:
      - spring-petclinic-customers-service/target/*-stubs.jar

build-visits-service:
  stage: build-producer
  script:
    - cd spring-petclinic-visits-service
    - ../mvnw clean install deploy

test-api-gateway:
  stage: test-consumer
  needs:
    - build-customers-service
    - build-visits-service
  script:
    - cd spring-petclinic-api-gateway
    - ../mvnw clean test
```

---

## 14. 最佳實踐與常見陷阱

### 14.1 最佳實踐

| 實踐 | 說明 |
|------|------|
| **契約檔按服務分資料夾** | `contracts/owner/`、`contracts/visit/` 方便管理 |
| **契約檔命名語意化** | `shouldReturnOwnerById.groovy` 而非 `test1.groovy` |
| **使用動態值避免脆弱測試** | 對 ID、時間戳等使用 `anyPositiveInt()`、`anyDate()` |
| **Base Test Class 不啟完整 Context** | 使用 `standaloneSetup` + Mock，速度快 |
| **契約只測 API 結構，不測業務邏輯** | 契約關注 status code、header、body 結構 |
| **版本管理契約檔** | 契約與 Producer 程式碼同倉庫、同 PR |
| **先寫契約再寫實作（CDC TDD）** | Consumer 提 PR 到 Producer 定義契約 |

### 14.2 常見陷阱

| 陷阱 | 解法 |
|------|------|
| **Base Test Class 找不到** | 確認 `<baseClassForTests>` 路徑完全匹配（含 package） |
| **Stub JAR 沒有安裝到 local repo** | 確保 Producer 執行 `mvn install` 而非 `mvn test` |
| **Consumer 端 StubRunner port 衝突** | 每個 Producer stub 用不同 port |
| **Spring Cloud 版本不匹配** | 嚴格對照版本：Boot 2.3.x → Hoxton.SR12 → Contract 2.2.8.RELEASE |
| **契約 body 與實際 JSON 序列化不一致** | 注意 `@JsonProperty`、`@JsonFormat`、null 欄位處理 |
| **WebFlux 應用不能用 RestAssuredMockMvc** | Contract 2.2.x 對 WebFlux 的支援有限，建議在 BFF 層用 `RestTemplate` 測試 |
| **Date 格式問題** | 統一使用 ISO 8601 格式，或在契約中用 `regex()` |
| **集合包裝（Wrapper）不匹配** | 確認回傳是 `List<Visit>` 還是 `Visits{ items: [...] }` |

### 14.3 版本相容性速查

| Spring Boot | Spring Cloud | Spring Cloud Contract | Java |
|-------------|-------------|----------------------|------|
| 2.7.x | 2021.0.x (Jubilee) | 3.1.x | 11, 17 |
| 2.6.x | 2021.0.x | 3.1.x | 11, 17 |
| 2.5.x | 2020.0.x (Ilford) | 3.0.x | 11 |
| 2.4.x | 2020.0.x | 3.0.x | 11 |
| **2.3.x** | **Hoxton.SR12** | **2.2.x** | **8, 11** ← 本教學使用 |

> **JDK 8 只有這一行可以選。** Boot 2.4 開始最低要求 JDK 11。

---

## 15. 附錄：完整版本對照表

### 15.1 根 pom.xml 需要的 properties

```xml
<properties>
    <java.version>1.8</java.version>
    <spring-cloud.version>Hoxton.SR12</spring-cloud.version>
    <spring-cloud-contract.version>2.2.8.RELEASE</spring-cloud-contract.version>
</properties>
```

### 15.2 各模組需要修改的檔案清單

```
# Producer 端（每個服務都需要）
spring-petclinic-customers-service/
├── pom.xml                                              ← 加依賴 + plugin
├── src/test/java/.../contract/BaseContractTest.java     ← 新增
└── src/test/resources/contracts/                        ← 新增契約目錄
    └── owner/
        ├── shouldReturnAllOwners.groovy
        ├── shouldReturnOwnerById.groovy
        └── shouldCreateOwner.groovy

spring-petclinic-visits-service/
├── pom.xml
├── src/test/java/.../contract/BaseContractTest.java
└── src/test/resources/contracts/
    └── visit/
        ├── shouldReturnVisitsForPetIds.groovy
        └── shouldCreateVisit.groovy

# Consumer 端
spring-petclinic-api-gateway/
├── pom.xml                                              ← 加 stub-runner 依賴
└── src/test/java/.../contract/
    ├── OwnerApiContractTest.java                        ← 新增
    └── PetclinicApiGatewayContractTest.java             ← 新增
```

### 15.3 Coding Agent 執行順序

```bash
# Step 1: 確認環境
java -version            # 需要 JDK 8（1.8.x）
./mvnw --version         # 需要 Maven 3.6+

# Step 2: 確認原始碼結構
find . -name "Owner.java" -path "*/model/*"
find . -name "OwnerResource.java" -o -name "OwnerController.java"
find . -name "Visit.java" -path "*/model/*"
find . -name "VisitResource.java" -o -name "VisitController.java"

# Step 3: 確認 pom.xml 的 groupId / artifactId
grep -A2 "<groupId>" spring-petclinic-customers-service/pom.xml | head -6
grep -A2 "<groupId>" spring-petclinic-visits-service/pom.xml | head -6

# Step 4: 實作 Producer 端（customers-service）
# → 修改 pom.xml
# → 建立 BaseContractTest.java
# → 建立契約檔
# → 執行 ../mvnw clean install

# Step 5: 實作 Producer 端（visits-service）
# → 同 Step 4

# Step 6: 實作 Consumer 端（api-gateway）
# → 修改 pom.xml
# → 建立 Consumer 測試
# → 執行 ../mvnw clean test

# Step 7: 模擬契約破壞
# → 修改 Producer 的欄位名稱
# → 重新執行測試，觀察失敗

# Step 8: 修復契約破壞
# → 還原修改或同步更新契約
# → 重新執行全部測試
```

---

## 授權與版權

本教學文件基於 Apache 2.0 License 發布。  
Spring Petclinic 為 Spring 官方維護的開源範例專案。

---

> **給 Coding Agent 的最後提示**：
>
> 1. 先 `git clone` 並 checkout 到 Spring Boot 2.3.x 時期的 commit
> 2. 確認 `pom.xml` 中 `spring-boot-starter-parent` 是 `2.3.12.RELEASE`，若不是則降級
> 3. 確認 `<java.version>1.8</java.version>` 和 `<spring-cloud.version>Hoxton.SR12</spring-cloud.version>`
> 4. 先跑一次 `./mvnw clean compile -DskipTests` 確認 JDK 8 能編譯
> 5. 詳讀各服務的 Controller / Resource 類別，理解實際的 URL mapping 和回傳格式
> 6. `BaseContractTest` 中的 Mock 資料需要與契約定義的 body 完全一致
> 7. 如果 `OwnerResource` 的建構子參數與教學不同，請依實際原始碼調整
> 8. 每完成一個 Lab 就立即執行 `mvn clean install` 驗證
> 9. Contract 版本鎖死 `2.2.8.RELEASE`，不要使用 3.x（不支援 JDK 8）
