package contracts.owner

import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_return_owner_by_id"
    description "GET /owners/1 應回傳 George Franklin"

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
            telephone: "6085551023",
            pets     : []
        )
    }
}
