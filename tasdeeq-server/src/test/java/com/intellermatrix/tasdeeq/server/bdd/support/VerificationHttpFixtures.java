package com.intellermatrix.tasdeeq.server.bdd.support;

import io.restassured.http.ContentType;

import static io.restassured.RestAssured.given;

/**
 * Plain HTTP fixtures shared by BDD step-definition classes in sibling packages. Deliberately not
 * itself glue (no Cucumber annotations): two Cucumber suites that must run against different Spring
 * contexts (bdd.lifecycle, bdd.cancellation) can't share a step-definition class across their
 * separately configured glue packages, but a plain helper like this one is invisible to Cucumber's
 * glue scan either way.
 */
public final class VerificationHttpFixtures {

    private VerificationHttpFixtures() {
    }

    public static String registerClientAppAndIssueKey(String adminKey, String name) {
        String appId =
                given()
                        .header("Authorization", "Bearer " + adminKey)
                        .contentType(ContentType.JSON)
                        .body(String.format("{ \"name\": \"%s\", \"displayName\": \"%s\" }", name, name))
                        .when()
                        .post("/admin/v1/apps")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        return given()
                .header("Authorization", "Bearer " + adminKey)
                .when()
                .post("/admin/v1/apps/" + appId + "/keys")
                .then()
                .statusCode(201)
                .extract().path("key");
    }

    public static String createVerification(String apiKey, String claimedNumber) {
        return given()
                .header("Authorization", "Bearer " + apiKey)
                .contentType(ContentType.JSON)
                .body(String.format("{ \"claimedNumber\": \"%s\" }", claimedNumber))
                .when()
                .post("/v1/verifications")
                .then()
                .statusCode(201)
                .extract().path("id");
    }
}
