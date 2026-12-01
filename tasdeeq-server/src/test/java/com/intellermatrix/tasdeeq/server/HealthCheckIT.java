package com.intellermatrix.tasdeeq.server;

import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;

class HealthCheckIT extends IntegrationTestSupport {

    @Test
    void healthEndpointReportsUp() {
        given().when().get("/actuator/health").then().statusCode(200).body("status", equalTo("UP"));
    }

    @Test
    void flywayBaselineStaysEmpty() {
        assertThat(dbOperations.flywaySchemaHistoryRowCount()).isEqualTo(1);
        assertThat(dbOperations.publicTables()).containsExactly("flyway_schema_history");
    }
}
