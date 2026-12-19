package org.openbrod.stuntmock.unit;

import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

/**
 * Runs a fixture test class through the JUnit launcher on its own thread (Stunt scopes are thread-local) and
 * returns the failures, so that a test can assert how the extension rejects a wrong declaration.
 */
final class Launch {

    private Launch() {
    }

    static List< TestExecutionSummary.Failure > failuresOf(Class< ? >... fixtures) {
        return summaryOf(fixtures).getFailures();
    }

    /** Runs the fixtures, in order, on one fresh thread and returns the summary. */
    static TestExecutionSummary summaryOf(Class< ? >... fixtures) {
        return summaryOf(Collections.emptyMap(), fixtures);
    }

    /** {@link #summaryOf(Class...)} with JUnit configuration parameters, e.g. to switch parallel execution on. */
    static TestExecutionSummary summaryOf(Map< String, String > configuration, Class< ? >... fixtures) {
        SummaryGeneratingListener listener = new SummaryGeneratingListener();
        Thread thread = new Thread(() -> {
            LauncherDiscoveryRequestBuilder builder = LauncherDiscoveryRequestBuilder.request()
                .configurationParameters(configuration);
            for (Class< ? > fixture : fixtures) {
                builder.selectors(selectClass(fixture));
            }
            LauncherDiscoveryRequest request = builder.build();
            Launcher launcher = LauncherFactory.create();
            launcher.execute(request, listener);
        }, "stunt-fixture-launcher");
        thread.start();
        try {
            thread.join();
        }
        catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return listener.getSummary();
    }

    /** Every failure of a summary as text, for assertion messages. */
    static String describe(TestExecutionSummary summary) {
        StringBuilder sb = new StringBuilder();
        for (TestExecutionSummary.Failure f : summary.getFailures()) {
            sb.append(f.getTestIdentifier().getDisplayName()).append(" -> ").append(f.getException()).append('\n');
        }
        return sb.toString();
    }

    /** The first failure's exception, or {@code null} if the fixture passed. */
    static Throwable firstFailure(Class< ? > fixture) {
        List< TestExecutionSummary.Failure > failures = failuresOf(fixture);
        return failures.isEmpty() ? null : failures.get(0).getException();
    }
}
