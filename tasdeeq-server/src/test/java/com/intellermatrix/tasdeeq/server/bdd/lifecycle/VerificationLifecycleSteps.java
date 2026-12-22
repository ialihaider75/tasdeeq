package com.intellermatrix.tasdeeq.server.bdd.lifecycle;

import com.intellermatrix.tasdeeq.server.bdd.support.VerificationHttpFixtures;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

/**
 * Covers only the expiry and cross-app-isolation scenarios. The self-cancel scenario lives in the
 * sibling {@code bdd.cancellation} package/context instead: it needs the default (long) TTL to be
 * deterministically race-free against the sweep, and TTL is one Spring-context-wide value, so it
 * can't share this class's {@code ttl=PT1S} context.
 */
@CucumberContextConfiguration
@TestPropertySource(properties = {
        "tasdeeq.verification.ttl=PT1S",
        "tasdeeq.verification.expiry-sweep-interval=PT1S"
})
public class VerificationLifecycleSteps extends IntegrationTestSupport {

    private static final String ADMIN_KEY = "test-admin-key";

    private final Map<String, String> apiKeyByLabel = new HashMap<>();
    private String currentApiKey;
    private String currentVerificationId;

    @Before
    public void resetDatabaseBeforeScenario() {
        resetState();
    }

    @Given("a registered client app with an active API key")
    public void aRegisteredClientAppWithAnActiveApiKey() {
        currentApiKey = VerificationHttpFixtures.registerClientAppAndIssueKey(ADMIN_KEY, "bdd-single");
    }

    @Given("two registered client apps, A and B")
    public void twoRegisteredClientApps() {
        apiKeyByLabel.put("A", VerificationHttpFixtures.registerClientAppAndIssueKey(ADMIN_KEY, "bdd-app-a"));
        apiKeyByLabel.put("B", VerificationHttpFixtures.registerClientAppAndIssueKey(ADMIN_KEY, "bdd-app-b"));
    }

    @When("it creates a verification for claimed number {string} with a 1 second TTL")
    public void itCreatesAVerificationForClaimedNumber(String claimedNumber) {
        currentVerificationId = VerificationHttpFixtures.createVerification(currentApiKey, claimedNumber);
    }

    @When("client app {word} creates a verification")
    public void clientAppCreatesAVerification(String label) {
        currentVerificationId =
                VerificationHttpFixtures.createVerification(apiKeyByLabel.get(label), "03001234567");
    }

    @When("1 second passes and the expiry sweep runs")
    public void aSecondPassesAndTheExpirySweepRuns() {
        // No action: tasdeeq.verification.ttl=PT1S and expiry-sweep-interval=PT1S (above) mean the
        // scheduled sweep is already ticking every second in the background. The next "Then" step
        // polls for its effect instead of forcing a synchronous tick.
    }

    @Then("the verification is {string} with a normalised claimed number {string}")
    public void theVerificationIsWithANormalisedClaimedNumber(String status, String normalisedNumber) {
        given()
                .header("Authorization", "Bearer " + currentApiKey)
                .when()
                .get("/v1/verifications/" + currentVerificationId)
                .then()
                .statusCode(200)
                .body("status", equalTo(status))
                .body("claimedNumber", equalTo(normalisedNumber));
    }

    @Then("the verification is {string}")
    public void theVerificationIs(String status) {
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                given()
                        .header("Authorization", "Bearer " + currentApiKey)
                        .when()
                        .get("/v1/verifications/" + currentVerificationId)
                        .then()
                        .statusCode(200)
                        .body("status", equalTo(status)));
    }

    @Then("client app {word} gets a 404 trying to read or cancel it")
    public void clientAppGetsA404TryingToReadOrCancelIt(String label) {
        String apiKey = apiKeyByLabel.get(label);

        given()
                .header("Authorization", "Bearer " + apiKey)
                .when()
                .get("/v1/verifications/" + currentVerificationId)
                .then()
                .statusCode(404);

        given()
                .header("Authorization", "Bearer " + apiKey)
                .when()
                .post("/v1/verifications/" + currentVerificationId + "/cancel")
                .then()
                .statusCode(404);
    }
}
