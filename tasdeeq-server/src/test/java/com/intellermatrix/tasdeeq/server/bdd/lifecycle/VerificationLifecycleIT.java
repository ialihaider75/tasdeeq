package com.intellermatrix.tasdeeq.server.bdd.lifecycle;

import io.cucumber.junit.platform.engine.Constants;
import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

/**
 * Selects only this suite's own feature file, not the whole "features" directory: the
 * cancellation scenario lives in a sibling glue package/Spring context (see
 * {@code bdd.cancellation}'s {@code VerificationCancellationIT}) and would fail here with
 * undefined-step errors if discovered by this suite instead.
 */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features/verification_lifecycle.feature")
@ConfigurationParameter(
        key = Constants.GLUE_PROPERTY_NAME,
        value = "com.intellermatrix.tasdeeq.server.bdd.lifecycle")
public class VerificationLifecycleIT {
}
