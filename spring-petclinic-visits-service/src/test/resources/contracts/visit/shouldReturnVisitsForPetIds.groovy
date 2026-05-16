package contracts.visit

import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_return_visits_for_pet_ids"
    description "GET /pets/visits?petId=1 應回傳該 Pet 所有 Visit (Visits wrapper)"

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
                    date       : "2023-01-15",
                    description: "Annual checkup"
                ],
                [
                    id         : 2,
                    petId      : 1,
                    date       : "2023-02-10",
                    description: "Vaccination"
                ]
            ]
        )
    }
}
