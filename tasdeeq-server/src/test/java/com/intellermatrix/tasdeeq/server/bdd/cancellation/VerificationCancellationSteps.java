package com.intellermatrix.tasdeeq.server.bdd.cancellation;

import com.intellermatrix.tasdeeq.server.bdd.support.VerificationHttpFixtures;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.cucumber.spring.CucumberContextConfiguration;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

/**
 * Deliberately runs with the default (long) TTL from application-test.yml, not a short one: unlike
 * {@code bdd.lifecycle}'s context, cancelling must never race a sweep that could expire the row
 * first. TTL is one Spring-context-wide value, so getting a genuinely race-free guarantee (not just
 * a low-probability one) requires its own context instead of reusing the lifecycle scenarios' one.
 */
@CucumberContextConfiguration
public class VerificationCancellationSteps extends IntegrationTestSupport {

    private static final String ADMIN_KEY = "test-admin-key";

    private String currentApiKey;
    private String currentVerificationId;

    @Before
    public void resetDatabaseBeforeScenario() {
        resetState();
    }

    @Given("a registered client app with an active API key")
    public void aRegisteredClientAppWithAnActiveApiKey() {
        currentApiKey = VerificationHttpFixtures.registerClientAppAndIssueKey(ADMIN_KEY, "bdd-cancel");
    }

    @When("it creates a verification for claimed number {string}")
    public void itCreatesAVerificationForClaimedNumber(String claimedNumber) {
        currentVerificationId = VerificationHttpFixtures.createVerification(currentApiKey, claimedNumber);
    }

    @When("it cancels that verification")
    public void itCancelsThatVerification() {
        given()
                .header("Authorization", "Bearer " + currentApiKey)
                .when()
                .post("/v1/verifications/" + currentVerificationId + "/cancel")
                .then()
                .statusCode(200);
    }

    @Then("the verification is {string}")
    public void theVerificationIs(String status) {
        given()
                .header("Authorization", "Bearer " + currentApiKey)
                .when()
                .get("/v1/verifications/" + currentVerificationId)
                .then()
                .statusCode(200)
                .body("status", equalTo(status));
    }
}
