package org.openbrod.stuntmock.unit.fixtures;

import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

/**
 * Runs test classes, in the order given, in a fresh JVM, for tests of once-per-JVM behaviour; exit code 0 means
 * all tests passed. Failures go to standard error, one {@code FAILURE} line each, followed by a {@code REPORT}
 * line with the system property {@code stunt.fixture.report} if a fixture set it.
 */
public final class ForkedMain {

    private ForkedMain() {
    }

    public static void main(String[] args) throws Exception {
        SummaryGeneratingListener listener = new SummaryGeneratingListener();
        LauncherDiscoveryRequestBuilder request = LauncherDiscoveryRequestBuilder.request();
        for (String className : args) {
            request.selectors(selectClass(Class.forName(className)));
        }
        LauncherFactory.create().execute(request.build(), listener);
        TestExecutionSummary summary = listener.getSummary();
        for (TestExecutionSummary.Failure failure : summary.getFailures()) {
            System.err.println("FAILURE " + failure.getTestIdentifier().getDisplayName() + ": " + failure.getException());
        }
        if (System.getProperty("stunt.fixture.report") != null) {
            System.err.println("REPORT " + System.getProperty("stunt.fixture.report"));
        }
        System.exit(summary.getTotalFailureCount() == 0 && summary.getTestsSucceededCount() > 0 ? 0 : 1);
    }
}
