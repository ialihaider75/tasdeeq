package com.intellermatrix.tasdeeq.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

// Excludes Spring Boot's default in-memory user/generated-password auto-config: every /admin/v1
// and /v1 request is authenticated by our own filters (AdminApiKeyAuthFilter,
// IntegratorApiKeyAuthFilter), never by form-login/HTTP Basic, so this auto-config is unused —
// it only added a "Using generated security password" log line on every startup.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
// Required for a @ConfigurationProperties record (e.g. RateLimitProperties) to bind via its
// constructor. Without this, a plain @Component on such a record makes Spring treat its
// constructor as a normal autowiring point instead, failing to find beans for nested record
// params like BucketConfig that are meant to come from property binding, not the bean graph.
@ConfigurationPropertiesScan
@EnableScheduling
public class TasdeeqServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TasdeeqServerApplication.class, args);
    }
}
