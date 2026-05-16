package contracts.visit

import org.springframework.cloud.contract.spec.Contract

Contract.make {
    name "should_return_visits_by_pet_id_path"
    description "GET /owners/1/pets/1/visits 應回傳該 Pet 所有 Visit (List)"

    request {
        method GET()
        url "/owners/1/pets/1/visits"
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
        ])
    }
}
