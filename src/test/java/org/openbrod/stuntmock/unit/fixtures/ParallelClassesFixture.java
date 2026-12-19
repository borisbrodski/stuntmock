package org.openbrod.stuntmock.unit.fixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.openbrod.stuntmock.Stunt.verify;
import static org.openbrod.stuntmock.Stunt.when;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StubPartially;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.Tools;

/**
 * Not a test of the suite: two test classes that JUnit runs in parallel to each other, each on its own thread.
 * They meet at a barrier in {@code @BeforeAll}, so both class scopes are open at the same time; each maps the
 * same static method differently and sees only its own mapping.
 */
public final class ParallelClassesFixture {

    static final CyclicBarrier BOTH_CLASSES = new CyclicBarrier(2);

    private ParallelClassesFixture() {
    }

    @ExtendWith(StuntExtension.class)
    @StubPartially(Tools.class)
    public static class Left {

        @BeforeAll
        static void meet() throws Exception {
            BOTH_CLASSES.await(30, TimeUnit.SECONDS);
            when(() -> Tools.version()).thenReturn("left");
        }

        @Test
        void seesItsOwnMapping() {
            assertEquals("left", Tools.version());
        }

        @Test
        void andItsOwnVerification() {
            verify(() -> Tools.doubled(1)).thenReturn(10);
            assertEquals(10, Tools.doubled(1));
            assertEquals("left", Tools.version());
        }
    }

    @ExtendWith(StuntExtension.class)
    @StubPartially(Tools.class)
    public static class Right {

        @BeforeAll
        static void meet() throws Exception {
            BOTH_CLASSES.await(30, TimeUnit.SECONDS);
            when(() -> Tools.version()).thenReturn("right");
        }

        @Test
        void seesItsOwnMapping() {
            assertEquals("right", Tools.version());
        }

        @Test
        void andItsOwnVerification() {
            verify(() -> Tools.doubled(1)).thenReturn(20);
            assertEquals(20, Tools.doubled(1));
            assertEquals("right", Tools.version());
        }
    }
}
