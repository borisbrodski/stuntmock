package org.openbrod.stuntmock.unit.fixtures;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.time.FrozenClock;

/** Not a test of the suite: {@code FrozenClock} without {@code StuntExtension} before it has no scope to map in. */
@ExtendWith(FrozenClock.class)
public class ClockWithoutStuntFixture {

    @Test
    void neverRuns() {
    }
}
