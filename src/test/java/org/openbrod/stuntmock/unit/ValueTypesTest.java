package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StuntException;
import org.openbrod.stuntmock.StuntExtension;

/**
 * Return values by type: what an unmapped call on a {@code @Stub} class answers, which numbers
 * {@code thenReturn} widens the way the Java language does, and the message for a value that cannot be returned.
 */
@ExtendWith(StuntExtension.class)
class ValueTypesTest {

    /** Fake with one method per kind of return type; every method returns something else than the stub default. */
    static class Sample {

        boolean flag() {
            return true;
        }

        char letter() {
            return 'x';
        }

        byte tiny() {
            return 1;
        }

        short small() {
            return 1;
        }

        int number() {
            return 1;
        }

        long big() {
            return 1;
        }

        float fraction() {
            return 1;
        }

        double precise() {
            return 1;
        }

        Integer boxed() {
            return 1;
        }

        String text() {
            return "real";
        }

        List< String > list() {
            return Arrays.asList("real");
        }

        Collection< String > collection() {
            return Arrays.asList("real");
        }

        Iterable< String > iterable() {
            return Arrays.asList("real");
        }

        Set< String > set() {
            return Collections.singleton("real");
        }

        Map< String, String > map() {
            return Collections.singletonMap("real", "real");
        }

        Optional< String > optional() {
            return Optional.of("real");
        }

        Stream< String > stream() {
            return Stream.of("real");
        }

        String[] words() {
            return new String[] {"real"};
        }

        int[] numbers() {
            return new int[] {1};
        }

        void nothing() {
            throw new IllegalStateException("real");
        }
    }

    @Test
    void unmappedStubAnswersZeroForPrimitivesAndNullForObjects() {
        Sample sample = stub(new Sample());
        assertFalse(sample.flag());
        assertEquals('\0', sample.letter());
        assertEquals(0, sample.tiny());
        assertEquals(0, sample.small());
        assertEquals(0, sample.number());
        assertEquals(0L, sample.big());
        assertEquals(0f, sample.fraction());
        assertEquals(0d, sample.precise());
        assertNull(sample.boxed());
        assertNull(sample.text());
        sample.nothing();
    }

    /** Containers come back empty rather than null, so that production code can iterate what it gets. */
    @Test
    void unmappedStubAnswersEmptyContainers() {
        Sample sample = stub(new Sample());
        assertEquals(Collections.emptyList(), sample.list());
        assertEquals(Collections.emptyList(), sample.collection());
        assertFalse(sample.iterable().iterator().hasNext());
        assertEquals(Collections.emptySet(), sample.set());
        assertEquals(Collections.emptyMap(), sample.map());
        assertEquals(Optional.empty(), sample.optional());
        assertEquals(0, sample.stream().count());
        assertEquals(0, sample.words().length);
        assertEquals(0, sample.numbers().length);
    }

    @Test
    void thenReturnWidensNumbersLikeTheLanguage() {
        Sample sample = stub(new Sample());
        when(sample::small).thenReturn((byte) 2);
        when(sample::number).thenReturn((short) 3, (byte) 4);
        when(sample::big).thenReturn((byte) 5, (short) 6, 7);
        when(sample::fraction).thenReturn(8, 9L);
        when(sample::precise).thenReturn(10, 11L, 12f);
        assertEquals(2, sample.small());
        assertEquals(3, sample.number());
        assertEquals(4, sample.number());
        assertEquals(5L, sample.big());
        assertEquals(6L, sample.big());
        assertEquals(7L, sample.big());
        assertEquals(8f, sample.fraction());
        assertEquals(9f, sample.fraction());
        assertEquals(10d, sample.precise());
        assertEquals(11d, sample.precise());
        assertEquals(12d, sample.precise());
    }

    private static String refused(org.junit.jupiter.api.function.Executable mapping) {
        return assertThrows(StuntException.class, mapping).getMessage();
    }

    /** Narrowing would lose information silently; it is refused where the test wrote it. */
    @Test
    void thenReturnRefusesNarrowing() {
        Sample sample = stub(new Sample());
        assertEquals("when(Sample.number()).thenReturn: 1 of type java.lang.Long cannot be returned from a method"
            + " returning int", refused(() -> when(Sample.class, s -> s.number()).thenReturn(1L)));
        assertTrue(refused(() -> when(sample::big).thenReturn(1.5)).endsWith(
            "1.5 of type java.lang.Double cannot be returned from a method returning long"));
        assertTrue(refused(() -> when(sample::fraction).thenReturn(1.5d)).endsWith("returning float"));
        assertTrue(refused(() -> when(sample::small).thenReturn(1)).endsWith("returning short"));
        assertTrue(refused(() -> when(sample::tiny).thenReturn((short) 1)).endsWith("returning byte"));
    }

    @Test
    void thenReturnRefusesAForeignTypeNullForAPrimitiveAndAValueForVoid() {
        Sample sample = stub(new Sample());
        assertTrue(refused(() -> when(sample::number).thenReturn("one")).endsWith(
            "\"one\" of type java.lang.String cannot be returned from a method returning int"));
        assertTrue(refused(() -> when(sample::number).thenReturn((Object) null)).endsWith(
            "null cannot be returned from a method returning int"));
        assertTrue(refused(() -> when(sample::nothing).thenReturn(1)).endsWith(
            "the method is void and cannot return 1"));
        when(sample::boxed).thenReturn((Object) null);     // null is fine for an object type
        assertNull(sample.boxed());
    }

    /** The values of a sequence are checked when they are handed out; a wrong one fails the call that gets it. */
    @Test
    void thenReturnsChecksEachValueWhenItIsReturned() {
        Sample sample = stub(new Sample());
        when(sample::big).thenReturns(Arrays.asList(1, "two"));
        assertEquals(1L, sample.big());
        StuntException e = assertThrows(StuntException.class, sample::big);
        assertEquals("thenReturns(...): \"two\" of type java.lang.String cannot be returned from a method returning"
            + " long", e.getMessage());
    }
}
