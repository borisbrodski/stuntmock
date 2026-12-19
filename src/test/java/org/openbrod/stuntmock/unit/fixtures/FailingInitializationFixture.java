package org.openbrod.stuntmock.unit.fixtures;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.StuntSettings;

/**
 * Not a test of the suite: run in a fresh JVM by {@code InitializationTest}. The first class registers an
 * initialization block that fails; both classes must fail with the cause, and the block must run only once
 * (the count goes to the system property that {@code ForkedMain} reports).
 */
public final class FailingInitializationFixture {

    static int runs;

    private FailingInitializationFixture() {
    }

    @ExtendWith(StuntExtension.class)
    public static class First {

        static {
            StuntSettings.initialization(() -> {
                System.setProperty("stunt.fixture.report", "initialization runs: " + ++runs);
                throw new IllegalStateException("the test container did not start");
            });
        }

        @Test
        void neverRuns() {
        }
    }

    @ExtendWith(StuntExtension.class)
    public static class Second {

        @Test
        void neverRunsEither() {
        }
    }
}
