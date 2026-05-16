package contracts.visit

import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_create_visit"
    description "POST /owners/1/pets/1/visits 應建立 Visit 並回傳 201"

    request {
        method POST()
        url "/owners/1/pets/1/visits"
        headers {
            contentType(applicationJson())
        }
        body(
            date       : "2023-03-20",
            description: "Dental cleaning"
        )
    }

    response {
        status CREATED()
        headers {
            contentType(applicationJson())
        }
        body(
            id         : 100,
            petId      : 1,
            date       : "2023-03-20",
            description: "Dental cleaning"
        )
        bodyMatchers {
            jsonPath('$.id', byRegex("[0-9]+"))
        }
    }
}
