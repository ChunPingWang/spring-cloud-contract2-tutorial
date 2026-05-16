# Spring Cloud Contract × Petclinic Microservices 實戰教學

> 一份「跟著敲就會」的 Consumer-Driven Contract 測試實戰倉庫,
> 以 Spring Petclinic Microservices 為案例,完整展示 Producer/Consumer 端如何協作。

| 項目 | 版本 |
|------|------|
| Spring Boot | 2.3.12.RELEASE |
| Spring Cloud | Hoxton.SR12 |
| Spring Cloud Contract | 2.2.8.RELEASE |
| Java | 1.8 |
| Maven | 3.6+ |

---

## 目錄

1. [為什麼需要契約測試?](#1-為什麼需要契約測試)
2. [Consumer-Driven Contract 核心精神](#2-consumer-driven-contract-核心精神)
3. [系統架構](#3-系統架構)
4. [資料模型 (ER Diagram)](#4-資料模型-er-diagram)
5. [契約測試循序圖](#5-契約測試循序圖)
6. [Lab 進度與對應 Commit](#6-lab-進度與對應-commit)
7. [快速開始](#7-快速開始)
8. [專案結構](#8-專案結構)
9. [契約測試運作原理](#9-契約測試運作原理)
10. [微服務開發測試最佳實踐](#10-微服務開發測試最佳實踐)
11. [CI/CD 整合策略](#11-cicd-整合策略)
12. [常見陷阱與排錯](#12-常見陷阱與排錯)

---

## 1. 為什麼需要契約測試?

```
傳統做法                          契約測試做法
───────                          ──────────
Producer 改 API                  Producer 改 API
    │                                 │
    ▼                                 ▼
Consumer 不知情                   契約測試自動失敗
    │                                 │
    ▼                                 ▼
上線後爆炸 💥                     CI 紅燈, 立刻發現 ✅
```

**痛點**:微服務之間的整合測試,如果採傳統做法 (端到端啟動所有服務),會遇到:

- **啟動慢**:5 個服務 + DB + Eureka + Config Server 才能跑一支整合測試。
- **回饋慢**:E2E pipeline 跑 30 分鐘,工程師早就忘記改了什麼。
- **不穩定**:服務暫時掛掉、網路抖動,測試一下紅一下綠。
- **缺乏隔離**:Consumer 改了 DTO 沒同步給 Producer,只能等線上爆炸。

**Spring Cloud Contract 的解法**:

- Producer 用契約 (DSL/YAML) 定義 API 規格 → 自動生成驗證測試確保實作不偏離契約
- Producer 同時產出 Stub Jar (WireMock 預錄回應) → 給 Consumer 在本地以毫秒級啟動模擬服務
- Consumer 拿 Stub Jar 跑整合測試 → 不用啟動 Producer 也能保證 Consumer 的呼叫端永遠對齊真實 API

---

## 2. Consumer-Driven Contract 核心精神

```
       ┌─────────────────────────────────────────────────────────┐
       │  契約 = Producer 與 Consumer 雙方共同協議的「真實規格」  │
       └─────────────────────────────────────────────────────────┘
                                  │
            ┌─────────────────────┼─────────────────────┐
            ▼                     ▼                     ▼
   ┌──────────────┐      ┌──────────────┐      ┌──────────────┐
   │ Producer 實作 │ ────▶│  契約定義檔   │◀──── │ Consumer 使用 │
   │ 必須符合契約 │      │ (Groovy/YAML)│      │ 必須符合契約  │
   └──────────────┘      └──────────────┘      └──────────────┘
        │                                              │
        ▼                                              ▼
  自動生成驗證測試                              載入 Stub 跑測試
  任何 API 變更                                 任何反序列化錯誤
  立刻紅燈                                       立刻紅燈
```

三句話講完原理:
1. **契約是真實規格**,不是文件 (它會 fail 你的 build)
2. **Producer** 用契約自我驗證 (生成的測試對著真實 controller 跑)
3. **Consumer** 用 Stub 自我驗證 (WireMock 預錄真實 API 回應)

---

## 3. 系統架構

### 服務組成

```
                ┌───────────────────────────┐
                │     spring-petclinic-     │
                │       api-gateway         │  ← Consumer
                │ (Spring Cloud Gateway)    │     (WebFlux)
                │   port 8080               │
                └────────────┬──────────────┘
                             │
              ┌──────────────┼──────────────┐
              │              │              │
              ▼              ▼              ▼
   ┌──────────────────┐ ┌──────────────────┐ ┌──────────────────┐
   │   customers-     │ │     visits-      │ │      vets-       │
   │    service       │ │    service       │ │    service       │
   │  port 8081       │ │   port 8082      │ │   port 8083      │
   │  (Producer)      │ │   (Producer)     │ │   (Producer)     │
   │                  │ │                  │ │                  │
   │ Owner / Pet API  │ │  Visit API       │ │  Vet API         │
   └────────┬─────────┘ └────────┬─────────┘ └────────┬─────────┘
            │                    │                    │
            ▼                    ▼                    ▼
       ┌────────┐           ┌────────┐           ┌────────┐
       │ MySQL  │           │ MySQL  │           │ MySQL  │
       │/HSQLDB │           │/HSQLDB │           │/HSQLDB │
       └────────┘           └────────┘           └────────┘

   ┌─────────────────────────────────────────────────────────────┐
   │  基礎設施服務:                                              │
   │   - config-server     (port 8888) — 統一設定中心            │
   │   - discovery-server  (port 8761) — Eureka 服務發現         │
   │   - admin-server      (port 9090) — Spring Boot Admin       │
   └─────────────────────────────────────────────────────────────┘
```

### 契約測試在架構中的位置

```
┌──────────────────────────────────────────────────────────────────┐
│                  Spring Cloud Contract 在哪裡介入                  │
└──────────────────────────────────────────────────────────────────┘

  customers-service (Producer)            api-gateway (Consumer)
  ──────────────────────────              ─────────────────────────
       │                                       │
       │ 1. 撰寫契約                          │
       │    src/test/resources/contracts/      │
       │                                       │
       │ 2. mvn install                        │
       │    ├─ 自動生成 OwnerTest              │
       │    │  (繼承 BaseContractTest)         │
       │    ├─ 跑測試驗證真實 Controller       │
       │    └─ 打包 *-stubs.jar 到 ~/.m2       │
       │                                       │
       │ 3. ──── stubs.jar 透過 ~/.m2 ────────▶│
       │                                       │
       │                                       │ 4. mvn test
       │                                       │    ├─ @AutoConfigureStubRunner
       │                                       │    ├─ 載入 stubs.jar
       │                                       │    ├─ 啟動 WireMock @ 8090
       │                                       │    └─ Consumer 測試對 stub
       │                                       │       發出真實 HTTP 請求
       ▼                                       ▼
  契約驗證 PASS                          Consumer 整合測試 PASS
  Producer 實作沒走偏                    Consumer 反序列化沒走偏
```

---

## 4. 資料模型 (ER Diagram)

```
┌─────────────────────────┐
│        Owner            │
│─────────────────────────│         1     N    ┌─────────────────────┐
│  id          INT  PK    │◀──────────────────│        Pet          │
│  first_name  STR        │                    │─────────────────────│
│  last_name   STR        │                    │  id        INT  PK  │
│  address     STR        │                    │  name      STR      │
│  city        STR        │                    │  birth_date DATE    │
│  telephone   STR(10)    │                    │  type_id   FK ──┐   │
└─────────────────────────┘                    │  owner_id  FK   │   │
                                               └─────────────────┼───┘
                                                                 │
                                                                 ▼
                                                        ┌─────────────┐
                                                        │  PetType    │
                                                        │─────────────│
                                                        │  id   PK    │
                                                        │  name STR   │
                                                        └─────────────┘

                            ┌─────────────────────────┐
                            │        Visit            │
                            │─────────────────────────│
                            │  id          INT  PK    │
                            │  pet_id      INT (FK)   │  ← 不是 JPA 關聯,
                            │  visit_date  DATE       │     而是跨服務以 pet_id
                            │  description VARCHAR    │     在 visits-service 維護
                            └─────────────────────────┘

         ┌──────────────────────────┬──────────────────────────┐
         ▼                          ▼                          ▼
  customers-service            visits-service              vets-service
  ─────────────────            ─────────────               ────────────
  Owner / Pet / PetType         Visit                       Vet / Specialty

  服務之間是「資料邊界」,僅以 pet_id / vet_id 等 ID 互相引用,
  不共用資料表也不共用實體。契約測試正是保護「引用 ID 與 API 結構」的工具。
```

---

## 5. 契約測試循序圖

### 5.1 Producer 端 — 契約驗證 (Lab 1, 3)

```
┌──────────┐    ┌───────────────┐    ┌──────────────┐    ┌──────────────┐
│ Developer│    │ Maven Plugin  │    │ Generated    │    │ MockMvc +    │
│          │    │ (Contract)    │    │ OwnerTest    │    │ Mocked Repo  │
└─────┬────┘    └───────┬───────┘    └──────┬───────┘    └──────┬───────┘
      │                 │                   │                   │
      │ 1. 寫契約       │                   │                   │
      │   shouldReturn  │                   │                   │
      │   AllOwners     │                   │                   │
      │   .groovy       │                   │                   │
      ├────────────────▶│                   │                   │
      │                 │                   │                   │
      │ 2. mvn install  │                   │                   │
      ├────────────────▶│                   │                   │
      │                 │                   │                   │
      │                 │ 3. 解析契約       │                   │
      │                 │   → 生成 Java 測試│                   │
      │                 ├──────────────────▶│                   │
      │                 │                   │                   │
      │                 │                   │ 4. extends        │
      │                 │                   │   BaseContractTest│
      │                 │                   │   ├ Mockito mock  │
      │                 │                   │   │  Repository   │
      │                 │                   │   └ RestAssured   │
      │                 │                   │     MockMvc       │
      │                 │                   ├──────────────────▶│
      │                 │                   │                   │
      │                 │                   │ 5. GET /owners    │
      │                 │                   │                   │
      │                 │                   │◀──────────────────┤
      │                 │                   │   200 OK + JSON   │
      │                 │                   │                   │
      │                 │ 6. 斷言 status/   │                   │
      │                 │   header/body     │                   │
      │                 │◀──────────────────┤                   │
      │                 │                   │                   │
      │                 │ 7. 打包 stubs.jar │                   │
      │                 │   → 安裝到 ~/.m2  │                   │
      │◀────────────────┤                   │                   │
      │   BUILD SUCCESS │                   │                   │
      │                 │                   │                   │
```

### 5.2 Consumer 端 — Stub Runner 測試 (Lab 2, 4)

```
┌──────────┐  ┌──────────────────┐  ┌────────────┐  ┌──────────────┐
│ Developer│  │ Consumer Test    │  │ Stub Runner│  │ WireMock     │
│          │  │ (api-gateway)    │  │            │  │ @ port 8090  │
└─────┬────┘  └────────┬─────────┘  └──────┬─────┘  └──────┬───────┘
      │                │                   │               │
      │ 1. mvn test    │                   │               │
      ├───────────────▶│                   │               │
      │                │                   │               │
      │                │ 2. @AutoConfigure │               │
      │                │    StubRunner     │               │
      │                ├──────────────────▶│               │
      │                │                   │               │
      │                │                   │ 3. 從 ~/.m2   │
      │                │                   │   載入        │
      │                │                   │   stubs.jar   │
      │                │                   │               │
      │                │                   │ 4. 啟動 8090  │
      │                │                   ├──────────────▶│
      │                │                   │   註冊 stub   │
      │                │                   │   mappings    │
      │                │                   │               │
      │                │ 5. WebClient      │               │
      │                │   GET /owners/1   │               │
      │                ├───────────────────────────────────▶│
      │                │                   │               │
      │                │                   │               │ 6. 比對 stub
      │                │                   │               │    回 JSON
      │                │◀───────────────────────────────────┤
      │                │   200 + Owner DTO │               │
      │                │                   │               │
      │                │ 7. assertThat     │               │
      │                │   (firstName)     │               │
      │                │   ==              │               │
      │                │   "George"        │               │
      │                │                   │               │
      │◀───────────────┤                   │               │
      │  BUILD SUCCESS │                   │               │
```

### 5.3 完整 CDC 工作流程

```
       Producer 開發迴圈                       Consumer 開發迴圈
       ─────────────────                       ────────────────

       1. 收到 Consumer 需求
            (或主動定義新 API)
                │
                ▼
       2. 在 contracts/ 寫契約
            (Groovy / YAML)
                │
                ▼
       3. mvn install
            ├─ 生成測試
            ├─ 跑驗證
            └─ 產 stubs.jar  ──── deploy 到 Nexus ────┐
                │                                      │
                ▼                                      │
       4. 實作 Controller                              │
            (或修正)                                   │
                │                                      ▼
                │                            5. @AutoConfigureStubRunner
                │                                 拉最新 stubs.jar
                │                                      │
                │                                      ▼
                │                            6. 寫 Consumer 測試
                │                                 (用 DTO 反序列化)
                │                                      │
                │                                      ▼
                │                            7. mvn test
                │                                 ├─ 啟 WireMock
                │                                 └─ 對 stub 發請求
                │                                      │
                ▼                                      ▼
       任何 Producer 偏離契約              任何 Consumer 偏離契約
        Producer build 紅燈                  Consumer build 紅燈
```

---

## 6. Lab 進度與對應 Commit

| Lab | 主題 | Commit |
|-----|------|--------|
| 0 | 教學文件 | `docs: initial tutorial document` |
| Setup | 匯入 Petclinic + 升級至 Boot 2.3.12 | `chore: 匯入 Spring Petclinic 微服務 baseline 並升級至 Boot 2.3.12` |
| 1 | customers-service Producer 契約 (3 contracts) | `test(customers-service): 新增 Producer 契約 (Lab 1)` |
| 2 | api-gateway Consumer (customers stubs) | `test(api-gateway): Consumer 端 customers-service 契約測試 (Lab 2)` |
| 3 | visits-service Producer 契約 (3 contracts) | `test(visits-service): 新增 Producer 契約 (Lab 3)` |
| 4 | api-gateway Consumer (visits stubs) | `test(api-gateway): Consumer 端 visits-service 契約測試 (Lab 4)` |
| 5 | 動態值與 consumer/producer 雙面值 | `test(contracts): Lab 5 — 動態值與 consumer/producer 雙面值` |
| 6 | YAML 格式契約 | `test(contracts): Lab 6 — YAML 格式契約` |
| 7 | 契約破壞場景模擬 (見 `docs/labs/`) | `docs(lab7): 契約破壞場景模擬與偵測說明` |

### 測試統計

| 模組 | 契約 / Consumer 測試 | 狀態 |
|------|---------------------|------|
| customers-service | 5 個 Producer 契約測試 (3 Groovy + 1 YAML + 1 動態值) | ✅ |
| visits-service | 3 個 Producer 契約測試 | ✅ |
| api-gateway | 4 個 Consumer 契約測試 (2 customers + 2 visits) | ✅ |

---

## 7. 快速開始

### 7.1 環境需求

```bash
# JDK 8 (1.8.x)
java -version
# openjdk version "1.8.0_xxx"

# Maven 3.6+
mvn -version
```

### 7.2 跑完所有契約測試

```bash
# Lab 1 + Lab 5 + Lab 6: customers-service Producer 端契約 + 產 stub jar
mvn -pl spring-petclinic-customers-service install

# Lab 3: visits-service Producer 端契約 + 產 stub jar
mvn -pl spring-petclinic-visits-service install

# Lab 2 + Lab 4: api-gateway Consumer 端契約測試
mvn -pl spring-petclinic-api-gateway test -Dtest='*Contract*'
```

### 7.3 觀察生成的測試與 Stub

```bash
# Producer 自動生成的契約驗證測試
ls spring-petclinic-customers-service/target/generated-test-sources/contracts/

# 已打包的 Stub Jar
ls spring-petclinic-customers-service/target/*-stubs.jar
ls ~/.m2/repository/org/springframework/samples/petclinic/client/

# 解開 stub jar 看 WireMock mapping
unzip -p ~/.m2/repository/org/springframework/samples/petclinic/client/\
spring-petclinic-customers-service/2.3.12/\
spring-petclinic-customers-service-2.3.12-stubs.jar \
  META-INF/.../mappings/owner/should_return_all_owners.json
```

### 7.4 模擬契約破壞 (Lab 7)

請見 `docs/labs/lab7-contract-break-scenarios.md`,
裡面詳列 6 種破壞場景與預期的測試失敗訊息,
並附上實際模擬「`@JsonProperty("first_name")`」後 Producer 端 4 個契約測試同時紅燈的證據檔案。

---

## 8. 專案結構

```
spring-cloud-contract-petclinic-tutorial/
│
├── README.md                                          ← 本文件
├── spring-cloud-contract-petclinic-tutorial.md        ← 詳細逐步教學
├── docs/labs/
│   ├── lab7-contract-break-scenarios.md               ← 破壞場景說明
│   └── lab7-evidence-firstname-rename-failure.txt     ← 失敗證據
│
├── pom.xml                                            ← Boot 2.3.12 + Hoxton.SR12
│
├── spring-petclinic-customers-service/                ← Producer
│   ├── pom.xml                                        ← + contract-verifier + plugin
│   └── src/test/
│       ├── java/.../contract/
│       │   └── BaseContractTest.java                  ← Mock Repo + RestAssuredMockMvc
│       └── resources/contracts/owner/
│           ├── shouldReturnAllOwners.groovy           ← Lab 1
│           ├── shouldReturnOwnerById.groovy           ← Lab 1
│           ├── shouldCreateOwner.groovy               ← Lab 1
│           ├── shouldReturnOwnerWithDynamicValues.groovy ← Lab 5
│           └── shouldReturnOwnerByIdYaml.yml          ← Lab 6
│
├── spring-petclinic-visits-service/                   ← Producer
│   ├── pom.xml                                        ← + contract-verifier + plugin
│   └── src/test/
│       ├── java/.../contract/
│       │   └── BaseContractTest.java
│       └── resources/contracts/visit/
│           ├── shouldReturnVisitsForPetIds.groovy     ← Lab 3
│           ├── shouldReturnVisitsByPetIdPath.groovy   ← Lab 3
│           └── shouldCreateVisit.groovy               ← Lab 3
│
├── spring-petclinic-api-gateway/                      ← Consumer
│   ├── pom.xml                                        ← + stub-runner
│   └── src/test/java/.../contract/
│       ├── CustomersServiceConsumerContractTest.java  ← Lab 2
│       └── VisitsServiceConsumerContractTest.java     ← Lab 4
│
└── (其他 Petclinic 模組: vets-service, config-server, discovery-server, admin-server)
```

---

## 9. 契約測試運作原理

### 9.1 Maven 外掛做了什麼?

```xml
<plugin>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-contract-maven-plugin</artifactId>
    <version>2.2.8.RELEASE</version>
    <extensions>true</extensions>
    <configuration>
        <baseClassForTests>...BaseContractTest</baseClassForTests>
        <testFramework>JUNIT5</testFramework>
    </configuration>
</plugin>
```

每次 `mvn install` (Producer 端) 時, plugin 會:

1. **generateTests**: 掃描 `src/test/resources/contracts/`,把每份 `.groovy` / `.yml`
   翻譯成 JUnit 5 測試,放到 `target/generated-test-sources/contracts/`,
   類別會 `extends` 你設定的 `BaseContractTest`。

2. **convert + generateStubs**: 同一份契約再翻譯成 WireMock JSON mapping,
   放到 `target/stubs/`。

3. **stubsJar (package phase)**: 將 stubs 打包成 `*-stubs.jar`。

4. **install**: 將 stubs jar 與主 jar 同時 install 到 local Maven repo。

### 9.2 BaseContractTest 的角色

Spring Cloud Contract 生成的測試只負責「對著 endpoint 發 request, 比對 response」。
它不知道你的 Spring Bean、Repository、DB 連線怎麼準備。

**BaseContractTest** 是給開發者填這層空白的:

- Mock Repository (Mockito) → 不需要真實資料庫
- RestAssuredMockMvc.standaloneSetup → 不需要完整 Spring Context
- `@BeforeEach setup()` → 準備契約中宣告的固定資料

> 真實的 Repository 變了沒關係,因為這層是 Mock。
> 一旦 **Controller** 改動 (URL/欄位/Status),契約測試就會立刻紅燈。

### 9.3 Stub Runner 怎麼運作?

```java
@AutoConfigureStubRunner(
    ids = "groupId:artifactId:version:stubs:port",
    stubsMode = StubRunnerProperties.StubsMode.LOCAL
)
```

啟動測試時:
1. 從 `~/.m2/` (LOCAL) 或 Nexus (REMOTE) 找到對應的 `*-stubs.jar`
2. 解開裡面的 WireMock JSON mappings
3. 啟動一個 WireMock server 在指定 port
4. 註冊所有 mapping → 你的 Consumer 就可以對 `http://localhost:8090` 發請求

**整個過程毫秒級, 不需要 Producer 程序在跑,
不需要資料庫,不需要 Eureka, 不需要任何網路依賴。**

### 9.4 consumer/producer 雙面值

```groovy
body(
    firstName: $(
        consumer("George"),                  // Stub 回給 Consumer 的固定值
        producer(regex("[A-Za-z]+"))         // Producer 測試對 Controller 回應的斷言
    )
)
```

| 端 | 用途 | 行為 |
|----|------|------|
| consumer(...) | Stub 回應內容 | WireMock 直接回 "George" |
| producer(...) | 自動生成測試的斷言 | 允許實作回任何字母字串 |

→ **同一份契約,雙方都受保護**,但容忍對方有合理彈性。

---

## 10. 微服務開發測試最佳實踐

### 10.1 測試金字塔在微服務的形狀

```
                    ┌──────────────┐
                    │  E2E (極少)  │  跨服務端到端
                    └──────────────┘
                  ┌──────────────────┐
                  │   契約測試 (多)   │  ← Spring Cloud Contract
                  └──────────────────┘
                ┌──────────────────────┐
                │ 服務內整合 (中)       │  ← @SpringBootTest, @WebMvcTest
                └──────────────────────┘
              ┌──────────────────────────┐
              │     單元測試 (最多)        │  ← JUnit + Mockito
              └──────────────────────────┘
```

**契約測試取代「跨服務 E2E 測試」的位置**,
保留 E2E 給少數真正需要跑完整 path 的場景 (如 SSO、結帳)。

### 10.2 契約檔治理

| 實踐 | 做法 |
|------|------|
| 契約檔位置 | 與 Producer 同 repo,放 `src/test/resources/contracts/<feature>/` |
| 命名語意化 | `shouldReturnOwnerById.groovy` 而非 `test1.groovy` |
| 一個檔案一個 case | 一份契約描述一個 request/response 對應 |
| 動態值 | ID、時間戳、UUID 用 `anyPositiveInt()`、`anyDate()` 不要寫死 |
| 評審流程 | Consumer 提 PR 到 Producer repo 修契約 (CDC 精神) |

### 10.3 BaseContractTest 設計原則

- **不啟整個 Spring Context**: `standaloneSetup` + Mock 比 `@SpringBootTest` 快 10 倍
- **Mock 資料與契約對齊**: Mock 回的資料必須能讓契約 body 的固定值通過
- **避免時區陷阱**: 用 `UTC` 解析日期,避免 Jackson 與 SimpleDateFormat 衝突
- **`@BeforeEach` 每個測試獨立**: 確保契約測試之間不互相污染

### 10.4 Consumer DTO 與契約對齊

```java
// OwnerDetails.java (Consumer 端 DTO)
@Data
public class OwnerDetails {
    private int id;
    private String firstName;     // ← 必須與契約 body 的 key 完全一致
    private String lastName;
    private List<PetDetails> pets = new ArrayList<>();
}
```

如果 Producer 契約改了欄位名稱,Consumer 沒同步,
`@Data` 自動生成的 setter 找不到 setter,Jackson 不會報錯但欄位會是 null,
Consumer 測試的 `assertThat(getFirstName()).isEqualTo("George")` 就會失敗。

---

## 11. CI/CD 整合策略

```
┌─────────────────────────────────────────────────────────────────────┐
│                      建議的 GitLab/GitHub Pipeline                    │
├─────────────────────────────────────────────────────────────────────┤
│                                                                       │
│  Stage 1: Producer build                                              │
│    customers-service ─┐                                               │
│    visits-service    ─┼─▶ mvn deploy ──▶ Nexus (stubs.jar)            │
│    vets-service      ─┘                                               │
│                                                                       │
│  Stage 2: Consumer build (parallel)                                   │
│    api-gateway ──▶ mvn test                                           │
│        └─ @AutoConfigureStubRunner(stubsMode=REMOTE,                  │
│                                    repositoryRoot="nexus")            │
│                                                                       │
│  Stage 3: Deploy to Staging (只有兩端都 PASS 才進)                     │
│                                                                       │
│  Stage 4 (選用): E2E smoke test on Staging                            │
└─────────────────────────────────────────────────────────────────────┘
```

### 11.1 Producer 發布 Stubs 到 Nexus

```xml
<distributionManagement>
    <snapshotRepository>
        <id>nexus-snapshots</id>
        <url>https://nexus.example.com/repository/maven-snapshots/</url>
    </snapshotRepository>
</distributionManagement>
```

```bash
# CI 中執行
mvn clean deploy
# 會同時 deploy 主 jar 與 stubs jar
```

### 11.2 Consumer 從 Nexus 拉 Stubs

```java
@AutoConfigureStubRunner(
    ids = "com.example:customers-service:+:stubs:8090",
    stubsMode = StubRunnerProperties.StubsMode.REMOTE,
    repositoryRoot = "https://nexus.example.com/repository/maven-snapshots/"
)
```

### 11.3 觸發策略

- Producer pipeline 完成 → 觸發所有 Consumer pipeline
- Consumer 必須能在 5 分鐘內跑完 → 鼓勵頻繁部署
- Nightly 全量 verify: 所有 Consumer 對所有 Producer 的最新 stubs 重新跑一次

---

## 12. 常見陷阱與排錯

| 症狀 | 原因 | 對策 |
|------|------|------|
| `IllegalStateException: You can't have a regular expression for the request on the server side` | `request.url` 用了 `producer(regex(...))` | 在 request 端,consumer 才能是 regex,producer 必須是固定值 |
| Stub WireMock 回 404 | Consumer 沒帶 `Accept: application/json` header | WebClient 加 `.defaultHeader("Accept", "application/json")` |
| Date 對不上 (差 1 天) | 時區差異 | `SimpleDateFormat.setTimeZone(UTC)` |
| Base Test Class 找不到 | `<baseClassForTests>` 路徑錯 | 完整 FQCN 包含 package 名稱 |
| `OwnerResource is not public` | Controller 是 package-private | Test 用 `Class.forName` + 反射 instantiate |
| Owner.setId 不存在 | Entity 用 JPA `@GeneratedValue` | `ReflectionTestUtils.setField(owner, "id", 1)` |
| Stub Jar 沒裝到 local repo | Producer 跑了 `mvn test` 而非 `mvn install` | 改用 `mvn install` |
| Consumer port 衝突 | 多個 Producer 共用 stub port | 每個 Producer stub 用不同 port (8090, 8091...) |

---

## 授權

Apache License 2.0 — 基於 Spring 官方 Spring Petclinic Microservices 範例改造。

---

> **下一步**:
> - 看完 README 後,跟著 `spring-cloud-contract-petclinic-tutorial.md` 逐步動手實作
> - 看 commit 歷史可以對應每個 Lab 的最小變更:`git log --oneline`
> - 嘗試自己加一個契約 (例如 `shouldUpdateOwner.groovy`),體驗完整流程
