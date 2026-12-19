package org.openbrod.stuntmock.unit.fixtures;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestInstancePostProcessor;

import org.openbrod.stuntmock.Stub;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.Greeter;

/**
 * Not a test of the suite: Stunt binds the instance field, then another extension fails to prepare the test
 * instance (a container that does not start, an injection that fails). JUnit then calls neither
 * {@code beforeEach} nor {@code afterEach}, so the test scope Stunt opened for the field is never closed by the
 * test itself.
 */
@ExtendWith({StuntExtension.class, FailingInstanceFixture.FailingInjection.class})
public class FailingInstanceFixture {

    @Stub
    Greeter greeter;

    @Test
    void neverRuns() {
    }

    public static class FailingInjection implements TestInstancePostProcessor {
        @Override
        public void postProcessTestInstance(Object testInstance, ExtensionContext context) {
            throw new IllegalStateException("injection failed");
        }
    }
}
