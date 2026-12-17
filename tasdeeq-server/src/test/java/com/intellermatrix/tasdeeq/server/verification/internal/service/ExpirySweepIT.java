package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

@TestPropertySource(properties = {
        "tasdeeq.verification.ttl=PT1S",
        "tasdeeq.verification.expiry-sweep-interval=PT1S"
})
class ExpirySweepIT extends IntegrationTestSupport {

    private static final String ADMIN_KEY = "test-admin-key";

    @Test
    void FR7_aPendingVerificationExpiresOnItsOwnAfterTheSweepRuns() {
        String appId =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "name": "expirysweep", "displayName": "expirysweep" }
                                """)
                        .when()
                        .post("/admin/v1/apps")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        String apiKey =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .when()
                        .post("/admin/v1/apps/" + appId + "/keys")
                        .then()
                        .statusCode(201)
                        .extract().path("key");

        String id =
                given()
                        .header("Authorization", "Bearer " + apiKey)
                        .contentType(ContentType.JSON)
                        .body("{}")
                        .when()
                        .post("/v1/verifications")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                given()
                        .header("Authorization", "Bearer " + apiKey)
                        .when()
                        .get("/v1/verifications/" + id)
                        .then()
                        .statusCode(200)
                        .body("status", equalTo("EXPIRED")));
    }
}
