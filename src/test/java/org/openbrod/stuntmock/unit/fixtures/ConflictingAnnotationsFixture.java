package org.openbrod.stuntmock.unit.fixtures;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.Stub;
import org.openbrod.stuntmock.StubPartially;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.Greeter;

/** Not a test of the suite: a field cannot be both a stub and a partial stub, so the class fails to open. */
@ExtendWith(StuntExtension.class)
public class ConflictingAnnotationsFixture {

    @Stub
    @StubPartially
    static Greeter greeter;

    @Test
    void neverRuns() {
    }
}
