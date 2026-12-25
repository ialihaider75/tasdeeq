package com.intellermatrix.tasdeeq.server.gateway;

import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.startsWith;

/**
 * Black-box HTTP coverage for both of this module's endpoints (admin pairing-token issuance,
 * device pairing) -- same shape as {@code tenant.AdminApiIT}/{@code verification.VerificationApiIT}:
 * lives directly under the module's own test package, not nested under {@code internal.service},
 * because it exercises the endpoints through real requests, not a service method directly (see
 * {@code CLAUDE.md}'s testing-conventions note on this exact distinction).
 */
class GatewayApiIT extends IntegrationTestSupport {

    private static final String ADMIN_KEY = "test-admin-key";

    @Test
    void FR12_issuesAPairingTokenAndExchangesItForADeviceCredential() {
        String token =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "pixel-1" }
                                """)
                        .when()
                        .post("/admin/v1/devices/pairing-tokens")
                        .then()
                        .statusCode(201)
                        .body("token", notNullValue())
                        .extract().path("token");

        String deviceId =
                given()
                        .contentType(ContentType.JSON)
                        .body(String.format("""
                                { "token": "%s", "gatewayNumber": "03211234567" }
                                """, token))
                        .when()
                        .post("/gateway/v1/pair")
                        .then()
                        .statusCode(201)
                        .body("deviceId", startsWith("dev_"))
                        .body("credential", notNullValue())
                        .extract().path("deviceId");

        assertThat(dbOperations.deviceHealth(deviceId)).isEqualTo("HEALTHY");
    }

    @Test
    void FR12_rejectsReusingAnAlreadyUsedPairingTokenWithTheSameShapeAsAnUnknownOne() {
        String token =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "pixel-2" }
                                """)
                        .when()
                        .post("/admin/v1/devices/pairing-tokens")
                        .then()
                        .statusCode(201)
                        .extract().path("token");

        String pairBody = String.format("""
                { "token": "%s", "gatewayNumber": "03211234567" }
                """, token);

        given().contentType(ContentType.JSON).body(pairBody)
                .when().post("/gateway/v1/pair")
                .then().statusCode(201);

        // Reusing the same token a second time must look identical to pairing with a token that
        // never existed -- same cross-tenant-safety reasoning as M1-T2's API key lookups.
        given().contentType(ContentType.JSON).body(pairBody)
                .when().post("/gateway/v1/pair")
                .then().statusCode(404).body("code", equalTo("pairing_token_invalid"));

        given().contentType(ContentType.JSON)
                .body("""
                        { "token": "does-not-exist", "gatewayNumber": "03211234567" }
                        """)
                .when().post("/gateway/v1/pair")
                .then().statusCode(404).body("code", equalTo("pairing_token_invalid"));
    }

    @Test
    void FR12_rejectsCreatingASecondPendingPairingTokenWithAnAlreadyPendingLabel() {
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "label": "shared-label" }
                        """)
                .when().post("/admin/v1/devices/pairing-tokens")
                .then().statusCode(201);

        // A second token for the same still-pending label would, if both were later redeemed,
        // produce two devices with the same label -- rejected here, before any device exists.
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "label": "shared-label" }
                        """)
                .when().post("/admin/v1/devices/pairing-tokens")
                .then().statusCode(409).body("code", equalTo("device_label_taken"));
    }

    @Test
    void FR12_allowsReusingALabelOnceItsPriorPairingTokenIsAlreadyUsed() {
        String firstToken =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "reusable-label" }
                                """)
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "03211234567" }
                        """, firstToken))
                .when().post("/gateway/v1/pair")
                .then().statusCode(201);

        // The first token is spent, so it no longer occupies "reusable-label" among pending ones.
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "label": "reusable-label" }
                        """)
                .when().post("/admin/v1/devices/pairing-tokens")
                .then().statusCode(201);
    }

    @Test
    void FR12_rejectsPairingADeviceWithALabelAlreadyHeldByAnExistingDevice() {
        String firstToken =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "dup-device-label" }
                                """)
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "03211234567" }
                        """, firstToken))
                .when().post("/gateway/v1/pair")
                .then().statusCode(201);

        // Creating the second token succeeds (the first is already used, so the label isn't
        // "pending" anymore) -- but redeeming it must still fail: a real, paired device already
        // holds this label.
        String secondToken =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "dup-device-label" }
                                """)
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "03221234567" }
                        """, secondToken))
                .when().post("/gateway/v1/pair")
                .then().statusCode(409).body("code", equalTo("device_label_taken"));
    }

    @Test
    void FR12_rejectsCreatingAPairingTokenWithABlankLabel() {
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body("""
                        { "label": "" }
                        """)
                .when().post("/admin/v1/devices/pairing-tokens")
                .then().statusCode(400).body("code", equalTo("validation_failed"));
    }

    @Test
    void FR12_rejectsPairingWithABlankToken() {
        given().contentType(ContentType.JSON)
                .body("""
                        { "token": "", "gatewayNumber": "03211234567" }
                        """)
                .when().post("/gateway/v1/pair")
                .then().statusCode(400).body("code", equalTo("validation_failed"));
    }

    @Test
    void FR12_rejectsPairingWithABlankGatewayNumber() {
        String token =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "blank-gateway-number" }
                                """)
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "" }
                        """, token))
                .when().post("/gateway/v1/pair")
                .then().statusCode(400).body("code", equalTo("validation_failed"));
    }

    @Test
    void FR12_rejectsAnInvalidGatewayNumberAndLeavesTheTokenUnconsumedForARetry() {
        String token =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "invalid-gateway-number" }
                                """)
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        // 0211112223 is a Karachi landline range (same fixture PhoneNumbersTest already uses) --
        // syntactically present (passes @NotBlank) but not a valid Pakistani MOBILE number.
        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "0211112223" }
                        """, token))
                .when().post("/gateway/v1/pair")
                .then().statusCode(400).body("code", equalTo("invalid_number"));

        // The failed attempt must not have burned the token -- normalisation happens after
        // setUsedAt but before the unflushed update ever reaches Postgres, so the whole
        // transaction rolls back and the token is still redeemable with a valid number.
        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "03211234567" }
                        """, token))
                .when().post("/gateway/v1/pair")
                .then().statusCode(201);
    }

    @Test
    void FR12_rejectsAPairingTokenLabelLongerThanTheColumnWidth() {
        // device_pairing_token.label is VARCHAR(100) -- without a boundary check this would
        // reach the DB as a truncation DataIntegrityViolationException, indistinguishable from
        // the intended unique-constraint violation in PairingService's catch block.
        String tooLong = "x".repeat(101);
        given()
                .header("Authorization", "Bearer " + ADMIN_KEY)
                .contentType(ContentType.JSON)
                .body(String.format("""
                        { "label": "%s" }
                        """, tooLong))
                .when().post("/admin/v1/devices/pairing-tokens")
                .then().statusCode(400).body("code", equalTo("validation_failed"));
    }

    @Test
    void FR12_rejectsAnAppVersionLongerThanTheColumnWidth() {
        String token =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "oversized-app-version" }
                                """)
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        // gateway_device.app_version is VARCHAR(50) -- same truncation risk as the label case.
        String tooLong = "9".repeat(51);
        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "03211234567", "appVersion": "%s" }
                        """, token, tooLong))
                .when().post("/gateway/v1/pair")
                .then().statusCode(400).body("code", equalTo("validation_failed"));
    }

    @Test
    void FR12_rejectsPairingADeviceWithAGatewayNumberAlreadyHeldByAnotherDevice() {
        String firstToken =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "dup-number-device-a" }
                                """)
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "03211234567" }
                        """, firstToken))
                .when().post("/gateway/v1/pair")
                .then().statusCode(201);

        String secondToken =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "label": "dup-number-device-b" }
                                """)
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        // A different device, different label, but the *same real SIM number* -- two physical
        // phones cannot share one MSISDN, so this must be rejected, not silently accepted.
        given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "03211234567" }
                        """, secondToken))
                .when().post("/gateway/v1/pair")
                .then().statusCode(409).body("code", equalTo("gateway_number_taken"));
    }

    @Test
    void FR13_recordsAHeartbeatForARealPairedDeviceAndEchoesTheConfiguredInterval() {
        // Pairs through the real flow (not DbOperations.insertHealthyDevice) so this proves
        // findByCredentialHash/DeviceAuthenticatorImpl end-to-end, against a real credential and a
        // real Postgres row -- the gap CLAUDE.md's security-component-testing rule flagged after
        // M2-T1, since /gateway/v1/pair is intentionally unauthenticated and so never exercised it.
        String credential = pairDevice("heartbeat-device");

        given()
                .header("Authorization", "Device " + credential)
                .contentType(ContentType.JSON)
                .body("""
                        { "appVersion": "1.2.0", "battery": 80, "networkType": "LTE", "signalLevel": 3, "queueDepth": 0 }
                        """)
                .when().post("/gateway/v1/heartbeat")
                .then().statusCode(200).body("heartbeatInterval", equalTo("PT1M"));
    }

    @Test
    void FR13_rejectsAHeartbeatWithAGarbageCredential() {
        given()
                .header("Authorization", "Device not-a-real-credential")
                .contentType(ContentType.JSON)
                .body("""
                        { "appVersion": "1.2.0", "battery": 80, "networkType": "LTE", "signalLevel": 3, "queueDepth": 0 }
                        """)
                .when().post("/gateway/v1/heartbeat")
                .then().statusCode(401).body("code", equalTo("unauthorized"));
    }

    @Test
    void FR13_rejectsAHeartbeatWithAnAppVersionLongerThanFiftyCharacters() {
        // HeartbeatRequest.appVersion isn't persisted (M2-design.md scopes a heartbeat to
        // last_heartbeat_at/health only) but still carries the same @Size(max = 50) bound as
        // PairRequest's appVersion, as a sane input-size guard rather than a DB-truncation one.
        String credential = pairDevice("oversized-heartbeat-app-version");
        String tooLong = "9".repeat(51);

        given()
                .header("Authorization", "Device " + credential)
                .contentType(ContentType.JSON)
                .body(String.format("""
                        { "appVersion": "%s", "battery": 80, "networkType": "LTE", "signalLevel": 3, "queueDepth": 0 }
                        """, tooLong))
                .when().post("/gateway/v1/heartbeat")
                .then().statusCode(400).body("code", equalTo("validation_failed"));
    }

    private static String pairDevice(String label) {
        String token =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body(String.format("""
                                { "label": "%s" }
                                """, label))
                        .when().post("/admin/v1/devices/pairing-tokens")
                        .then().statusCode(201)
                        .extract().path("token");

        return given().contentType(ContentType.JSON)
                .body(String.format("""
                        { "token": "%s", "gatewayNumber": "03211234567" }
                        """, token))
                .when().post("/gateway/v1/pair")
                .then().statusCode(201)
                .extract().path("credential");
    }
}
