# Lab 7：契約破壞場景模擬與偵測

這份文件展示 Spring Cloud Contract 「真正的價值」——
當 Producer 或 Consumer 不小心改壞 API,測試會 **立刻** 失敗、CI 立刻紅燈。

> 以下實驗都是「臨時修改」程式碼,觀察測試行為後 **必須還原**。
> 為了避免影響 master 的綠燈狀態,本 Lab 不會把破壞動作 commit 到 git。

---

## 場景一:Producer 修改回傳欄位名稱

### 模擬步驟

編輯 `spring-petclinic-customers-service/src/main/java/org/springframework/samples/petclinic/customers/model/Owner.java`,
在 `firstName` 欄位上加入 `@JsonProperty("first_name")` 改變序列化名稱:

```java
import com.fasterxml.jackson.annotation.JsonProperty;

@Column(name = "first_name")
@NotEmpty
@JsonProperty("first_name")   // ← 模擬不小心改了 JSON field name
private String firstName;
```

執行:

```bash
cd spring-petclinic-customers-service
../mvnw clean install
```

### 預期結果

```
ContractVerifierTest > validate_should_return_all_owners FAILED
java.lang.AssertionError: JSON path "$[0].firstName" not found.
```

Contract Verifier 在 `validate_*` 生成測試裡用 `JsonPath('$[0].firstName')` 斷言,
回應變成 `first_name` 後直接找不到,**契約測試一秒鐘 catch 到問題**。

### 連帶影響

即使 Consumer 端 (api-gateway) 還沒重新編譯也會被 catch:
下次跑 `mvn test` 時 Stub Runner 會載入新版 Stub,
原本的 `assertThat(owner.getFirstName())` 變成 `null` (因為 JSON 欄位變成 `first_name`),
Consumer 測試也會紅燈。

### 還原

移除 `@JsonProperty` 即可。

---

## 場景二:Producer 修改 URL 路徑

### 模擬步驟

編輯 `OwnerResource.java`,把 `@RequestMapping("/owners")` 改成 `@RequestMapping("/api/owners")`。

### 預期結果

```
ContractVerifierTest > validate_should_return_all_owners FAILED
Expected status: 200 OK, actual: 404 Not Found
```

Producer 端自動生成測試直接 GET `/owners` 拿到 404,馬上爆炸。

---

## 場景三:Producer 修改 HTTP Status Code

### 模擬步驟

把 `OwnerResource.createOwner` 上的 `@ResponseStatus(HttpStatus.CREATED)` 移除。

### 預期結果

```
ContractVerifierTest > validate_should_create_owner FAILED
Expected status: 201 CREATED, actual: 200 OK
```

---

## 場景四:Consumer 改錯了反序列化結構

### 模擬步驟

編輯 `spring-petclinic-api-gateway/src/main/java/org/springframework/samples/petclinic/api/dto/OwnerDetails.java`,
把 `firstName` 欄位重新命名為 `givenName`。

### 預期結果

執行 `mvn -pl spring-petclinic-api-gateway test`:

```
CustomersServiceConsumerContractTest > shouldGetSingleOwnerFromStub FAILED
expected: "George" but was: null
```

Consumer 自己的 DTO 與 Producer 契約的欄位名稱對不上, Consumer 測試紅燈。

---

## 場景五:Consumer 用了舊版 Stub

### 描述

如果 Producer 已發布新版 Stub Jar 到 Nexus, 但 Consumer 還沒拉新版,
Consumer 端測試會「假性通過」——這就是為什麼 CI/CD 一定要:

1. Producer push → CI 跑 `mvn install` → deploy stubs 到 Nexus
2. 觸發所有 Consumer pipeline 用最新 stubs 跑測試
3. 任何 Consumer 失敗 → 通知 Producer/Consumer 雙方協調

### 防範方式

- 使用 `version: "+"` 拉最新 stubs (本 Lab 已採用)
- CI 中設定 Producer 完成後自動 trigger Consumer build
- Consumer 端定期 nightly 全量驗證最新 stubs

---

## 場景六:契約被改錯,但 Producer 程式照舊

### 模擬步驟

把 `shouldReturnOwnerById.groovy` 裡的 `firstName: "George"` 改成 `"Georgia"`。

### 預期結果

```
ContractVerifierTest > validate_should_return_owner_by_id FAILED
JSON path "$.firstName" expected value "Georgia", was "George"
```

契約改錯也會立刻爆,代表「契約是有意義的真實規格」而不是擺設。

---

## 偵測機制總覽

| 角色 | 破壞動作 | 哪一邊先紅燈 | 訊號 |
|------|---------|-------------|------|
| Producer | 改欄位/URL/Status | Producer 端 `mvn install` | 生成測試直接 Fail |
| Producer | 刪除 API | Producer 端 + Consumer 端 | Stub 找不到 mapping |
| Consumer | 改錯 DTO 欄位 | Consumer 端 `mvn test` | DTO 反序列化錯誤 |
| 雙方 | 契約寫錯 | Producer 端 `mvn install` | 自動生成測試對不上實作 |

**核心精神**:契約即真實規格,程式碼與契約必須隨時對齊。
