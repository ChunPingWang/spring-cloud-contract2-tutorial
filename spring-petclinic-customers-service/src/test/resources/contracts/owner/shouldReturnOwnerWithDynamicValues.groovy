package contracts.owner

import org.springframework.cloud.contract.spec.Contract

/**
 * Lab 5: 展示 consumer/producer 雙面值與動態匹配。
 *
 * - consumer(...) 提供 Stub 回給 Consumer 的固定值 (WireMock 用)
 * - producer(...) 是 Producer 自動生成測試的斷言 (regex / matcher)
 *
 * 同一份契約同時保護 Consumer 的固定資料期望與 Producer 實作的彈性。
 */
Contract.make {
    name "should_return_owner_with_dynamic_values"
    description "GET /owners/{id} — 同一份契約用 consumer/producer 雙面值控制嚴格度"

    request {
        method GET()
        // 注意 request 端的 consumer/producer 與 response 相反:
        //   consumer 側可以是 regex (stub 用來 match 進來的請求)
        //   producer 側必須是固定值 (Producer 自動測試會實際發出此請求)
        url $(consumer(regex("/owners/[0-9]+")), producer("/owners/1"))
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
            id       : $(consumer(1), producer(regex("[0-9]+"))),
            firstName: $(consumer("George"), producer(regex("[A-Za-z]+"))),
            lastName : $(consumer("Franklin"), producer(regex("[A-Za-z]+"))),
            address  : $(consumer("110 W. Liberty St."), producer(anyNonEmptyString())),
            city     : $(consumer("Madison"), producer(anyNonEmptyString())),
            telephone: $(consumer("6085551023"), producer(regex("[0-9]{10}"))),
            pets     : []
        )
    }
}
