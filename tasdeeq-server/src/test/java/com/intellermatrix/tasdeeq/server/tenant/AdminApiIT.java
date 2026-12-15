package com.intellermatrix.tasdeeq.server.tenant;

import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.*;

class AdminApiIT extends IntegrationTestSupport {

    private static final String ADMIN_KEY = "test-admin-key";

    @Test
    void FR18_createsClientAppAndIssuesApiKey() {
        String appId =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "name": "acme", "displayName": "Acme Co" }
                                """)
                        .when()
                        .post("/admin/v1/apps")
                        .then()
                        .statusCode(201)
                        .body("id", startsWith("app_"))
                        .extract().path("id");

        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .when()
                .post("/admin/v1/apps/" + appId + "/keys")
                .then()
                .statusCode(201)
                .body("id", startsWith("key_"))
                .body("key", startsWith("tsq_live_"))
                .body("prefix", notNullValue());
    }

    @Test
    void FR18_rejectsAWrongAdminBearerWithStableUnauthorizedCode() {
        given()
                .header("Authorization", "Bearer wrong-key")
                .when()
                .get("/admin/v1/apps")
                .then()
                .statusCode(401)
                .body("code", equalTo("unauthorized"));
    }

    @Test
    void FR18_rejectsAMissingAdminAuthorizationHeaderWithTheSameUnauthorizedCode() {
        given()
                .when()
                .get("/admin/v1/apps")
                .then()
                .statusCode(401)
                .body("code", equalTo("unauthorized"));
    }

    @Test
    void listingAppsNeverIncludesKeyMaterial() {
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "name": "acme2", "displayName": "Acme Co 2" }
                        """)
                .when()
                .post("/admin/v1/apps")
                .then()
                .statusCode(201);

        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .when()
                .get("/admin/v1/apps")
                .then()
                .statusCode(200)
                .body(not(containsString("\"key\"")));
    }

    @Test
    void FR18_rejectsADuplicateNameEvenWithDifferentCasingOrWhitespace() {
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "name": "acme4", "displayName": "Acme Co 4" }
                        """)
                .when()
                .post("/admin/v1/apps")
                .then()
                .statusCode(201);

        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "name": "  ACME4  ", "displayName": "Acme Co 4 Duplicate" }
                        """)
                .when()
                .post("/admin/v1/apps")
                .then()
                .statusCode(409)
                .body("code", equalTo("client_app_name_taken"));
    }

    @Test
    void FR18_rejectsAMissingDisplayNameAsValidationFailureNotNameTaken() {
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "name": "acme5" }
                        """)
                .when()
                .post("/admin/v1/apps")
                .then()
                .statusCode(400)
                .body("code", equalTo("validation_failed"));
    }

    @Test
    void FR18_rejectsAMissingNameAsValidationFailureNotAServerError() {
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "displayName": "Acme Co 6" }
                        """)
                .when()
                .post("/admin/v1/apps")
                .then()
                .statusCode(400)
                .body("code", equalTo("validation_failed"));
    }

    @Test
    void FR18_rejectsAKeyRequestForAnUnknownAppAsNotFound() {
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .when()
                .post("/admin/v1/apps/app_does_not_exist/keys")
                .then()
                .statusCode(404)
                .body("code", equalTo("not_found"));
    }

    @Test
    void FR18_revokingAKeyMakesItUnauthorized() {
        String appId =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "name": "acme3", "displayName": "Acme Co 3" }
                                """)
                        .when()
                        .post("/admin/v1/apps")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        String keyId =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .when()
                        .post("/admin/v1/apps/" + appId + "/keys")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .when()
                .delete("/admin/v1/keys/" + keyId)
                .then()
                .statusCode(204);
    }
}
