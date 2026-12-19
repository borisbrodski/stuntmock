package org.openbrod.stuntmock.unit.fixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.openbrod.stuntmock.Stunt.when;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestInstancePostProcessor;

import org.openbrod.stuntmock.StubPartially;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.Tools;

/**
 * Not a test of the suite: run with JUnit's parallel execution switched on for the methods of a class. The two
 * tests meet at a barrier before Stunt sees them, which proves that they run on two threads at the same time;
 * one of them is therefore not on the thread the class was set up on.
 */
@ExtendWith({ParallelMethodsFixture.Rendezvous.class, StuntExtension.class})
@StubPartially(Tools.class)
public class ParallelMethodsFixture {

    static final CyclicBarrier BOTH_TESTS = new CyclicBarrier(2);

    @Test
    void one() {
        when(() -> Tools.version()).thenReturn("one");
        assertEquals("one", Tools.version());
    }

    @Test
    void two() {
        when(() -> Tools.version()).thenReturn("two");
        assertEquals("two", Tools.version());
    }

    public static class Rendezvous implements TestInstancePostProcessor {
        @Override
        public void postProcessTestInstance(Object testInstance, ExtensionContext context) throws Exception {
            BOTH_TESTS.await(30, TimeUnit.SECONDS);
        }
    }
}
