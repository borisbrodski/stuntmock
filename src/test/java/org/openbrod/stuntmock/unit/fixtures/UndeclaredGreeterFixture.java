package org.openbrod.stuntmock.unit.fixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.openbrod.stuntmock.Stunt.dump;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.Greeter;

/** Not a test of the suite: declares nothing, so {@code Greeter} must be real whatever ran before on this thread. */
@ExtendWith(StuntExtension.class)
public class UndeclaredGreeterFixture {

    @Test
    void greeterIsReal() {
        assertEquals("Hello, x!", new Greeter().greet("x"));
        assertFalse(dump().contains("fakes.Greeter"), dump());
    }
}
