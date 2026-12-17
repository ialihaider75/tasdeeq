package com.intellermatrix.tasdeeq.server.verification;

import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.startsWith;

class VerificationApiIT extends IntegrationTestSupport {

    private static final String ADMIN_KEY = "test-admin-key";

    private String createClientAppAndIssueKey(String name) {
        String appId =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body(String.format("{ \"name\": \"%s\", \"displayName\": \"%s\" }", name, name))
                        .when()
                        .post("/admin/v1/apps")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        return given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .when()
                .post("/admin/v1/apps/" + appId + "/keys")
                .then()
                .statusCode(201)
                .extract().path("key");
    }

    @Test
    void FR1_createsGetsAndCancelsAVerification() {
        String apiKey = createClientAppAndIssueKey("acme");

        String id =
                given()
                        .header("Authorization", "Bearer " + apiKey)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "claimedNumber": "0300 123 4567" }
                                """)
                        .when()
                        .post("/v1/verifications")
                        .then()
                        .statusCode(201)
                        .body("id", startsWith("ver_"))
                        .body("status", equalTo("PENDING"))
                        .body("claimedNumber", equalTo("+923001234567"))
                        .body("instructions", empty())
                        .extract().path("id");

        given()
                .header("Authorization", "Bearer " + apiKey)
                .when()
                .get("/v1/verifications/" + id)
                .then()
                .statusCode(200)
                .body("id", equalTo(id))
                .body("status", equalTo("PENDING"))
                .body("claimedNumber", equalTo("+923001234567"));

        given()
                .header("Authorization", "Bearer " + apiKey)
                .when()
                .post("/v1/verifications/" + id + "/cancel")
                .then()
                .statusCode(200)
                .body("status", equalTo("CANCELLED"));

        given()
                .header("Authorization", "Bearer " + apiKey)
                .when()
                .post("/v1/verifications/" + id + "/cancel")
                .then()
                .statusCode(409)
                .body("code", equalTo("verification_not_pending"));
    }

    @Test
    void FR1_rejectsAnInvalidClaimedNumberAsAnInvalidNumberNotAServerError() {
        String apiKey = createClientAppAndIssueKey("badnumber");

        given()
                .header("Authorization", "Bearer " + apiKey)
                .contentType(ContentType.JSON)
                .body("""
                        { "claimedNumber": "not-a-number" }
                        """)
                .when()
                .post("/v1/verifications")
                .then()
                .statusCode(400)
                .body("code", equalTo("invalid_number"));
    }

    @Test
    void FR1_rejectsANullChannelsElementAtTheRequestBoundary() {
        String apiKey = createClientAppAndIssueKey("nullchannel");

        given()
                .header("Authorization", "Bearer " + apiKey)
                .contentType(ContentType.JSON)
                .body("""
                        { "channels": ["SMS_REVERSE", null] }
                        """)
                .when()
                .post("/v1/verifications")
                .then()
                .statusCode(400)
                .body("code", equalTo("validation_failed"));
    }

    @Test
    void FR11_crossTenantAccessReturnsAUniform404() {
        String apiKeyA = createClientAppAndIssueKey("appA");
        String apiKeyB = createClientAppAndIssueKey("appB");

        String id =
                given()
                        .header("Authorization", "Bearer " + apiKeyA)
                        .contentType(ContentType.JSON)
                        .body("{}")
                        .when()
                        .post("/v1/verifications")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        Response getOtherApps = given()
                .header("Authorization", "Bearer " + apiKeyB)
                .when()
                .get("/v1/verifications/" + id)
                .then()
                .statusCode(404)
                .body("code", equalTo("not_found"))
                .extract().response();

        Response cancelOtherApps = given()
                .header("Authorization", "Bearer " + apiKeyB)
                .when()
                .post("/v1/verifications/" + id + "/cancel")
                .then()
                .statusCode(404)
                .body("code", equalTo("not_found"))
                .extract().response();

        Response getNonexistent = given()
                .header("Authorization", "Bearer " + apiKeyB)
                .when()
                .get("/v1/verifications/ver_does_not_exist")
                .then()
                .statusCode(404)
                .body("code", equalTo("not_found"))
                .extract().response();

        Response cancelNonexistent = given()
                .header("Authorization", "Bearer " + apiKeyB)
                .when()
                .post("/v1/verifications/ver_does_not_exist/cancel")
                .then()
                .statusCode(404)
                .body("code", equalTo("not_found"))
                .extract().response();

        // "instance" legitimately differs (it echoes the request path, which differs between a
        // real id and a made-up one) -- the Review Focus concern is that "wrong app" and "no such
        // id" are indistinguishable otherwise: same code, same detail, nothing else.
        assertThat(getOtherApps.jsonPath().getString("code")).isEqualTo(getNonexistent.jsonPath().getString("code"));
        assertThat(getOtherApps.jsonPath().getString("detail"))
                .isEqualTo(getNonexistent.jsonPath().getString("detail"));
        assertThat(cancelOtherApps.jsonPath().getString("code"))
                .isEqualTo(cancelNonexistent.jsonPath().getString("code"));
        assertThat(cancelOtherApps.jsonPath().getString("detail"))
                .isEqualTo(cancelNonexistent.jsonPath().getString("detail"));
    }

    @Test
    void FR19_unclaimedModeStillAppliesPerAppAndPerIpRateLimitsWithoutErroring() {
        String apiKey = createClientAppAndIssueKey("unclaimed");

        int attempts = 0;
        int statusCode;
        do {
            attempts++;
            statusCode = given()
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(ContentType.JSON)
                    .body("{}")
                    .when()
                    .post("/v1/verifications")
                    .then()
                    .extract().statusCode();
        } while (statusCode == 201 && attempts < 100);

        assertThat(statusCode).isEqualTo(429);
    }

    @Test
    void FR19_perNumberRateLimitSharesOneBucketAcrossDifferentRawFormatsOfTheSameNumber() {
        String apiKey = createClientAppAndIssueKey("samenumberdiffformat");

        // Default per-number limit is 5/min (application.yml) -- exhaust it with one raw format.
        for (int i = 0; i < 5; i++) {
            given()
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(ContentType.JSON)
                    .body("""
                            { "claimedNumber": "03001234567" }
                            """)
                    .when()
                    .post("/v1/verifications")
                    .then()
                    .statusCode(201);
        }

        // A different raw format of the exact same number must hit the same, now-exhausted
        // bucket -- if the key weren't normalised, this would get a fresh bucket and succeed.
        given()
                .header("Authorization", "Bearer " + apiKey)
                .contentType(ContentType.JSON)
                .body("""
                        { "claimedNumber": "+923001234567" }
                        """)
                .when()
                .post("/v1/verifications")
                .then()
                .statusCode(429);
    }

    @Test
    void FR19_perIpRateLimitHonoursXForwardedForBehindTheTrustedCaddyProxy() {
        String apiKey = createClientAppAndIssueKey("xff");

        // Default per-ip limit is 20/min (application.yml). Every call here is the same physical
        // loopback connection -- without server.forward-headers-strategy: framework, Spring would
        // key every one of them by that same connection address regardless of this header,
        // collapsing every caller behind the proxy into one shared bucket (the bug this guards).
        for (int i = 0; i < 20; i++) {
            given()
                    .header("Authorization", "Bearer " + apiKey)
                    .header("X-Forwarded-For", "203.0.113.5")
                    .contentType(ContentType.JSON)
                    .body("{}")
                    .when()
                    .post("/v1/verifications")
                    .then()
                    .statusCode(201);
        }

        given()
                .header("Authorization", "Bearer " + apiKey)
                .header("X-Forwarded-For", "203.0.113.5")
                .contentType(ContentType.JSON)
                .body("{}")
                .when()
                .post("/v1/verifications")
                .then()
                .statusCode(429);

        // A different forwarded-for value must still have its own, unexhausted bucket.
        given()
                .header("Authorization", "Bearer " + apiKey)
                .header("X-Forwarded-For", "203.0.113.9")
                .contentType(ContentType.JSON)
                .body("{}")
                .when()
                .post("/v1/verifications")
                .then()
                .statusCode(201);
    }

    @Test
    void reviewFocus_noResponseEverContainsTheCodeOrItsEncryptedForm() {
        String apiKey = createClientAppAndIssueKey("nocode");

        String createBody =
                given()
                        .header("Authorization", "Bearer " + apiKey)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "claimedNumber": "03001234567" }
                                """)
                        .when()
                        .post("/v1/verifications")
                        .then()
                        .statusCode(201)
                        .extract().response().asString();

        assertThat(createBody.toLowerCase()).doesNotContain("\"code\"").doesNotContain("\"codeenc\"");

        String id = given()
                .header("Authorization", "Bearer " + apiKey)
                .contentType(ContentType.JSON)
                .body("""
                        { "claimedNumber": "03009876543" }
                        """)
                .when()
                .post("/v1/verifications")
                .then()
                .statusCode(201)
                .extract().path("id");

        String getBody = given()
                .header("Authorization", "Bearer " + apiKey)
                .when()
                .get("/v1/verifications/" + id)
                .then()
                .statusCode(200)
                .extract().response().asString();
        assertThat(getBody.toLowerCase()).doesNotContain("\"code\"").doesNotContain("\"codeenc\"");

        String cancelBody = given()
                .header("Authorization", "Bearer " + apiKey)
                .when()
                .post("/v1/verifications/" + id + "/cancel")
                .then()
                .statusCode(200)
                .extract().response().asString();
        assertThat(cancelBody.toLowerCase()).doesNotContain("\"code\"").doesNotContain("\"codeenc\"");
    }
}
