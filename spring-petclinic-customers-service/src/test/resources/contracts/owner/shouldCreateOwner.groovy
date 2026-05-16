package contracts.owner

import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_create_owner"
    description "POST /owners 帶有效 JSON body 時,應建立新 Owner 並回傳 201"

    request {
        method POST()
        url "/owners"
        headers {
            contentType(applicationJson())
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
        status CREATED()
        headers {
            contentType(applicationJson())
        }
        body(
            id       : 3,
            firstName: "Carlos",
            lastName : "Estaban",
            address  : "2335 Independence La.",
            city     : "Waunakee",
            telephone: "6085555487",
            pets     : []
        )
        bodyMatchers {
            jsonPath('$.id', byRegex("[0-9]+"))
        }
    }
}
