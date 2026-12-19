package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StuntException;
import org.openbrod.stuntmock.StuntExtension;

/**
 * Every matcher form once, prefixed ({@code arg.anyInt()}) and unprefixed ({@code anyInt()}), on a fake whose
 * parameters cover the primitive types and the collection interfaces; and how each matcher reads in a message.
 */
@ExtendWith(StuntExtension.class)
class MatcherFormsTest {

    static class Sink {

        String primitives(boolean flag, byte tiny, short small, char letter, int number, long big, float fraction,
                          double precise) {
            return "real";
        }

        String containers(List< String > list, Set< String > set, Collection< String > collection,
                          Map< String, String > map, String text) {
            return "real";
        }

        String numbers(int number, long big, double precise, boolean flag) {
            return "real";
        }

        String text(String text) {
            return "real";
        }

        String object(Object value) {
            return "real";
        }
    }

    @Test
    void everyPrimitiveAnyUnprefixed() {
        Sink sink = stubPartially(new Sink());
        when(() -> sink.primitives(anyBoolean(), anyByte(), anyShort(), anyChar(), anyInt(), anyLong(), anyFloat(),
            anyDouble())).thenReturn("stubbed");
        assertEquals("stubbed", sink.primitives(true, (byte) 1, (short) 2, 'c', 4, 5L, 6f, 7d));
    }

    @Test
    void everyPrimitiveAnyPrefixed() {
        Sink sink = stubPartially(new Sink());
        String described = when(() -> sink.primitives(arg.anyBoolean(), arg.anyByte(), arg.anyShort(), arg.anyChar(),
            arg.anyInt(), arg.anyLong(), arg.anyFloat(), arg.anyDouble())).thenReturn("stubbed").toString();
        assertEquals("stubbed", sink.primitives(false, (byte) 0, (short) 0, ' ', 0, 0L, 0f, 0d));
        assertTrue(described.contains(".primitives(any(boolean), any(byte), any(short), any(char), any(int), any(long),"
            + " any(float), any(double))"), described);
    }

    /** The collection forms return empty collections into the closure and match any instance, or null. */
    @Test
    void containerAndStringAny() {
        Sink sink = stubPartially(new Sink());
        when(() -> sink.containers(anyList(), anySet(), anyCollection(), anyMap(), anyString())).thenReturn("stubbed");
        assertEquals("stubbed", sink.containers(Arrays.asList("a"), Collections.singleton("b"), Arrays.asList("c"),
            Collections.singletonMap("k", "v"), "text"));
        assertEquals("stubbed", sink.containers(null, null, null, null, null));
    }

    @Test
    void typedAnyUnprefixed() {
        Sink sink = stubPartially(new Sink());
        when(() -> sink.object(any(String.class))).thenReturn("a string");
        assertEquals("a string", sink.object("x"));
        assertEquals("a string", sink.object(null));
        assertEquals("real", sink.object(1));
    }

    @Test
    void primitivePredicates() {
        Sink sink = stubPartially(new Sink());
        String described = when(() -> sink.numbers(arg.intThat(i -> i > 0), arg.longThat(l -> l > 0),
            arg.doubleThat(d -> d > 0), arg.booleanThat(b -> b))).thenReturn("positive").toString();
        assertEquals("positive", sink.numbers(1, 1L, 1d, true));
        assertEquals("real", sink.numbers(0, 1L, 1d, true));
        assertEquals("real", sink.numbers(1, 0L, 1d, true));
        assertEquals("real", sink.numbers(1, 1L, 0d, true));
        assertEquals("real", sink.numbers(1, 1L, 1d, false));
        assertTrue(described.contains(".numbers(intThat(...), longThat(...), doubleThat(...), booleanThat(...))"),
            described);
    }

    @Test
    void stringPredicates() {
        Sink sink = stubPartially(new Sink());
        when(() -> sink.text(arg.contains("mid"))).thenReturn("contains");
        when(() -> sink.text(arg.endsWith("end"))).thenReturn("endsWith");
        when(() -> sink.text(arg.matches("[0-9]+"))).thenReturn("matches");
        assertEquals("contains", sink.text("a mid b"));
        assertEquals("endsWith", sink.text("the end"));
        assertEquals("matches", sink.text("2026"));
        assertEquals("real", sink.text("nothing"));
        assertEquals("real", sink.text(null), "string predicates do not match null");
        assertTrue(when(() -> sink.text(arg.matches("x+"))).toString().contains(".text(matches(\"x+\"))"));
        assertTrue(when(() -> sink.text(arg.contains("x"))).toString().contains(".text(contains(\"x\"))"));
        assertTrue(when(() -> sink.text(arg.endsWith("x"))).toString().contains(".text(endsWith(\"x\"))"));
        assertTrue(when(() -> sink.text(arg.startsWith("x"))).toString().contains(".text(startsWith(\"x\"))"));
    }

    /** A predicate typed for another class than the argument's does not match and does not throw. */
    @Test
    void argThatOnAValueOfAnotherTypeDoesNotMatch() {
        Sink sink = stubPartially(new Sink());
        when(() -> sink.object(arg.argThat((String s) -> s.isEmpty()))).thenReturn("empty string");
        when(() -> sink.object(arg.argThat(Integer.class, i -> i > 5))).thenReturn("big number");
        assertEquals("empty string", sink.object(""));
        assertEquals("big number", sink.object(6));
        assertEquals("real", sink.object(1));
        assertEquals("real", sink.object(new Object()));
        assertTrue(when(() -> sink.object(arg.argThat(Integer.class, i -> true))).toString()
            .contains(".object(argThat(Integer))"));
    }

    @Test
    void identityAndNullMatchersInMessages() {
        Sink sink = stubPartially(new Sink());
        Object shared = "shared";
        assertTrue(when(() -> sink.object(arg.same(shared))).toString().contains(".object(same(\"shared\"))"));
        assertTrue(when(() -> sink.object(arg.isNull())).toString().contains(".object(isNull())"));
        assertTrue(when(() -> sink.object(arg.notNull())).toString().contains(".object(notNull())"));
        assertTrue(when(() -> sink.object(arg.any())).toString().contains(".object(any())"));
        assertTrue(when(() -> sink.object(arg.eq(5))).toString().contains(".object(5)"));
    }

    /** A matcher of a type the parameter can never hold is a mistake in the test, reported where it was written. */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void matcherOfAnUnrelatedTypeIsRejected() {
        Sink sink = stubPartially(new Sink());
        Class unrelated = java.util.Date.class;
        StuntException e = assertThrows(StuntException.class, () -> when(() -> sink.text((String) arg.any(unrelated))));
        assertEquals("when(Sink.text(String)): matcher any(Date) at position 1 cannot match a String", e.getMessage());
    }
}
