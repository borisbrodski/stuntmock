package org.openbrod.stuntmock.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.platform.launcher.listeners.TestExecutionSummary;

import org.openbrod.stuntmock.unit.fixtures.BrokenDeclarationFixture;
import org.openbrod.stuntmock.unit.fixtures.FailingInstanceFixture;
import org.openbrod.stuntmock.unit.fixtures.HealthyFixture;
import org.openbrod.stuntmock.unit.fixtures.NestedFixture;
import org.openbrod.stuntmock.unit.fixtures.StaticNestedClockFixture;
import org.openbrod.stuntmock.unit.fixtures.UndeclaredGreeterFixture;

/**
 * Scopes never leak from one test class into the next: a class whose {@code beforeAll} fails leaves nothing
 * behind, a stale scope that somehow survived is closed with a warning when the next class starts, and
 * {@code @Nested} classes nest their scopes. Run through the launcher on a fresh thread, class after class.
 */
class ScopeRecoveryTest {

    /** The broken class fails once; the healthy class that follows on the same thread is untouched by it. */
    @Test
    void aFailedBeforeAllLeavesNoScopeBehind() {
        TestExecutionSummary summary = Launch.summaryOf(BrokenDeclarationFixture.class, HealthyFixture.class);
        assertEquals(1, summary.getTotalFailureCount(), Launch.describe(summary));
        assertTrue(String.valueOf(summary.getFailures().get(0).getException()).contains("PriceService"), Launch.describe(summary));
        assertEquals(1, summary.getTestsSucceededCount(), Launch.describe(summary));
    }

    @Test
    void nestedClassesNestTheirScopes() {
        assertNull(Launch.firstFailure(NestedFixture.class), String.valueOf(Launch.firstFailure(NestedFixture.class)));
    }

    /**
     * A {@code static} nested class is a top-level class to JUnit; Gradle runs it before its enclosing class.
     * Its frozen clock must not be mistaken for the enclosing class's when that one starts afterwards.
     */
    @Test
    void aStaticNestedClassRunFirstLeavesNoFrozenClockBehind() {
        TestExecutionSummary summary = Launch.summaryOf(StaticNestedClockFixture.Standalone.class, StaticNestedClockFixture.class);
        assertEquals(0, summary.getTotalFailureCount(), Launch.describe(summary));
        assertEquals(2, summary.getTestsSucceededCount(), Launch.describe(summary));
    }

    /**
     * A test instance that another extension fails to prepare, after Stunt bound its fields, never reaches
     * {@code afterEach}. Whatever its fields declared must not be declared in the class that runs next.
     */
    @Test
    void aTestInstanceThatCouldNotBePreparedLeavesNoDeclarationBehind() {
        TestExecutionSummary summary = Launch.summaryOf(FailingInstanceFixture.class, UndeclaredGreeterFixture.class);
        assertEquals(1, summary.getTotalFailureCount(), Launch.describe(summary));
        assertTrue(Launch.describe(summary).contains("injection failed"), Launch.describe(summary));
        assertEquals(1, summary.getTestsSucceededCount(), Launch.describe(summary));
    }
}
