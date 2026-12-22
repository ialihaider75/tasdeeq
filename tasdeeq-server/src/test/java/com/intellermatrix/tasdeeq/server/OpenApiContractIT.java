package com.intellermatrix.tasdeeq.server;

import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import io.restassured.path.json.JsonPath;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

class OpenApiContractIT extends IntegrationTestSupport {

    private static final Set<String> HTTP_METHODS =
            Set.of("get", "put", "post", "delete", "options", "head", "patch", "trace");

    @Test
    void liveApiDocsMatchCommittedOpenApiYaml() throws IOException {
        Set<String> committed = pathMethodPairs(loadCommittedPaths());
        Set<String> live = pathMethodPairs(fetchLivePaths());

        assertThat(live).containsExactlyInAnyOrderElementsOf(committed);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> loadCommittedPaths() throws IOException {
        Path openApiYaml = Path.of("..", "openapi.yaml");
        if (!Files.exists(openApiYaml)) {
            throw new IllegalStateException(String.format(
                    "Committed openapi.yaml not found at %s (expected module working directory to be"
                            + " the Maven module root)", openApiYaml.toAbsolutePath()));
        }
        Map<String, Object> document;
        try (var in = Files.newInputStream(openApiYaml)) {
            document = new Yaml().load(in);
        }
        Object paths = document.get("paths");
        if (paths == null) {
            throw new IllegalStateException(String.format("%s has no top-level 'paths' key", openApiYaml));
        }
        return (Map<String, Object>) paths;
    }

    private Map<String, Object> fetchLivePaths() {
        String body = given().when().get("/v3/api-docs").then().statusCode(200).extract().asString();
        return JsonPath.from(body).<String, Object>getMap("paths");
    }

    @SuppressWarnings("unchecked")
    private Set<String> pathMethodPairs(Map<String, Object> paths) {
        Set<String> pairs = new LinkedHashSet<>();
        for (var pathEntry : paths.entrySet()) {
            String path = pathEntry.getKey();
            Map<String, Object> operations = (Map<String, Object>) pathEntry.getValue();
            for (String method : operations.keySet()) {
                if (HTTP_METHODS.contains(method.toLowerCase())) {
                    pairs.add(String.format("%s %s", method.toUpperCase(), path));
                }
            }
        }
        return pairs;
    }
}
