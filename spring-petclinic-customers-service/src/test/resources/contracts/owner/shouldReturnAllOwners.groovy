package contracts.owner

import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_return_all_owners"
    description "GET /owners 應回傳所有 Owner 列表"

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
                telephone: "6085551023",
                pets     : []
            ],
            [
                id       : 2,
                firstName: "Betty",
                lastName : "Davis",
                address  : "638 Cardinal Ave.",
                city     : "Sun Prairie",
                telephone: "6085551749",
                pets     : []
            ]
        ])
    }
}
