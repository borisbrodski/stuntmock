package org.openbrod.stuntmock.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

import org.openbrod.stuntmock.unit.fixtures.ParallelClassesFixture;
import org.openbrod.stuntmock.unit.fixtures.ParallelMethodsFixture;

/**
 * Stunt's state is per thread. Test classes may run in parallel to each other, each on its own thread; the
 * tests of one class must run on the thread the class was set up on, and a test that does not is failed with
 * the reason instead of running without the class's declarations.
 */
class ParallelExecutionTest {

    private static Map< String, String > parallel(String methods, String classes) {
        Map< String, String > configuration = new HashMap<>();
        configuration.put("junit.jupiter.execution.parallel.enabled", "true");
        configuration.put("junit.jupiter.execution.parallel.mode.default", methods);
        configuration.put("junit.jupiter.execution.parallel.mode.classes.default", classes);
        configuration.put("junit.jupiter.execution.parallel.config.strategy", "fixed");
        configuration.put("junit.jupiter.execution.parallel.config.fixed.parallelism", "2");
        return configuration;
    }

    @Test
    void aTestOnAnotherThreadThanItsClassIsFailedWithTheReason() {
        TestExecutionSummary summary = Launch.summaryOf(parallel("concurrent", "same_thread"),
            ParallelMethodsFixture.class);
        assertEquals(1, summary.getTestsSucceededCount(), Launch.describe(summary));
        assertEquals(1, summary.getTotalFailureCount(), Launch.describe(summary));
        String message = String.valueOf(summary.getFailures().get(0).getException().getMessage());
        assertTrue(message.startsWith("Stunt keeps its state per thread, and ParallelMethodsFixture was set up on thread"),
            message);
        assertTrue(message.contains("the tests of one class must run on one thread"), message);
        assertTrue(message.contains("@Execution(ExecutionMode.SAME_THREAD)"), message);
    }

    @Test
    void testClassesMayRunInParallelToEachOther() {
        TestExecutionSummary summary = Launch.summaryOf(parallel("same_thread", "concurrent"),
            ParallelClassesFixture.Left.class, ParallelClassesFixture.Right.class);
        assertEquals(0, summary.getTotalFailureCount(), Launch.describe(summary));
        assertEquals(4, summary.getTestsSucceededCount(), Launch.describe(summary));
    }
}
