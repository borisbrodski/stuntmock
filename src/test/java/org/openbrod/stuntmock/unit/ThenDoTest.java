package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.Invocation;
import org.openbrod.stuntmock.Stub;
import org.openbrod.stuntmock.StubPartially;
import org.openbrod.stuntmock.StuntException;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.Counter;
import org.openbrod.stuntmock.fakes.Greeter;
import org.openbrod.stuntmock.fakes.Tools;

/**
 * {@code thenDo}: the three closure shapes (no parameters, the method's parameters with boxed types,
 * {@code (Invocation inv)}), value and void bodies, calling the original from a closure, and the definition-time
 * checks of arity and types.
 */
@ExtendWith(StuntExtension.class)
@StubPartially({Greeter.class, Counter.class})
@Stub(Tools.class)
class ThenDoTest {

    private final List< String > log = new ArrayList<>();

    /** {@code () -> value} */
    @Test
    void noParameterValueClosure() {
        int[] calls = {0};
        when(() -> Tools.version()).thenDo(() -> "v" + ++calls[0]);
        assertEquals("v1", Tools.version());
        assertEquals("v2", Tools.version());
    }

    /** {@code () -> { side effect }} on a void method, no {@code return null} needed. */
    @Test
    void noParameterVoidClosure() {
        Greeter g = new Greeter();
        when(() -> g.setGreeting(arg.anyString())).thenDo(() -> log.add("set called"));
        g.setGreeting("x");
        assertEquals(List.of("set called"), log);
        assertEquals("Hello", g.getGreeting());
    }

    /** The method's parameters, explicitly typed with boxed types. */
    @Test
    void typedParameterClosure() {
        when(Greeter.class, g -> g.add(arg.anyInt(), arg.anyInt())).thenDo((Integer a, Integer b) -> a * b);
        when(() -> Tools.describe(arg.anyString(), arg.anyInt())).thenDo((String name, Integer n) -> {
            log.add(name + "/" + n);
        });
        assertEquals(12, new Greeter().add(3, 4));
        assertNull(Tools.describe("x", 2)); // void body on a non-void method: default value
        assertEquals(List.of("x/2"), log);
    }

    /** {@code (Invocation inv)}: receiver, method, args, original. */
    @Test
    void invocationClosure() {
        Greeter g = new Greeter("Hey");
        when(() -> g.greet(arg.anyString())).thenDo((Invocation inv) ->
            inv.method().getName() + ":" + inv.<String>arg(0) + ":" + ((Greeter) inv.receiver()).getGreeting());
        assertEquals("greet:Bob:Hey", g.greet("Bob"));
    }

    /** {@code inv.callOriginal()} runs the real method and lets the closure adjust the result. */
    @Test
    void callOriginalFromClosure() {
        when(Counter.class, c -> c.next()).thenDo((Invocation inv) -> (Integer) inv.callOriginal() + 100);
        Counter counter = new Counter();
        assertEquals(101, counter.next());
        assertEquals(102, counter.next());
        assertEquals(2, counter.value()); // the real state advanced twice
    }

    /** A closure may call other mapped methods; they are dispatched normally. */
    @Test
    void closureCallingOtherMappedMethods() {
        when(() -> Tools.doubled(arg.anyInt())).thenReturn(5);
        when(() -> Tools.version()).thenDo(() -> "v" + Tools.doubled(1));
        assertEquals("v5", Tools.version());
    }

    /** A closure may throw, checked or not. */
    @Test
    void closureMayThrow() {
        when(() -> Tools.version()).thenDo(() -> {
            throw new java.io.IOException("from closure");
        });
        java.io.IOException e = assertThrows(java.io.IOException.class, Tools::version);
        assertEquals("from closure", e.getMessage());
    }

    /** Wrong arity is reported on the {@code thenDo} line. */
    @Test
    void wrongArityIsRejected() {
        StuntException e = assertThrows(StuntException.class,
            () -> when(() -> Tools.describe(arg.anyString(), arg.anyInt())).thenDo((String only) -> only));
        assertTrue(e.getMessage().contains("takes 1 parameter(s) but Tools.describe(String, int) has 2"),
            e.getMessage());
    }

    /** A wrong parameter type is reported with the boxed type to use. */
    @Test
    void wrongParameterTypeIsRejected() {
        StuntException e = assertThrows(StuntException.class,
            () -> when(() -> Tools.doubled(arg.anyInt())).thenDo((String s) -> 1));
        assertTrue(e.getMessage().contains("closure parameter 1 is String but Tools.doubled(int) takes int"),
            e.getMessage());
        assertTrue(e.getMessage().contains("declare it as Integer"), e.getMessage());
    }

    /** A returned value is checked against the return type when the call happens. */
    @Test
    void returnedValueIsTypeChecked() {
        when(() -> Tools.doubled(arg.anyInt())).thenDo(() -> "not an int");
        StuntException e = assertThrows(StuntException.class, () -> Tools.doubled(1));
        assertTrue(e.getMessage().contains("cannot be returned from a method returning int"), e.getMessage());
    }

    // ---------------------------------------------------------------- every closure shape

    /** Fake with methods of three and four parameters. */
    static class Calculator {

        int sum3(int a, int b, int c) {
            return a + b + c;
        }

        int sum4(int a, int b, int c, int d) {
            return a + b + c + d;
        }

        void note(String text) {
            throw new IllegalStateException("real");
        }

        void note3(String a, String b, String c) {
            throw new IllegalStateException("real");
        }

        void note4(String a, String b, String c, String d) {
            throw new IllegalStateException("real");
        }

        int[] scale(int[] values, int factor) {
            return values;
        }
    }

    @Test
    void threeAndFourParameterValueClosures() {
        Calculator calculator = stubPartially(new Calculator());
        when(() -> calculator.sum3(anyInt(), anyInt(), anyInt())).thenDo((Integer a, Integer b, Integer c) -> a * b * c);
        when(() -> calculator.sum4(anyInt(), anyInt(), anyInt(), anyInt()))
            .thenDo((Integer a, Integer b, Integer c, Integer d) -> a * b * c * d);
        assertEquals(24, calculator.sum3(2, 3, 4));
        assertEquals(120, calculator.sum4(2, 3, 4, 5));
    }

    @Test
    void oneThreeAndFourParameterVoidClosures() {
        Calculator calculator = stubPartially(new Calculator());
        java.util.List< String > seen = new java.util.ArrayList<>();
        when(() -> calculator.note(any())).thenDo((String text) -> {
            seen.add(text);
        });
        when(() -> calculator.note3(any(), any(), any())).thenDo((String a, String b, String c) -> {
            seen.add(a + b + c);
        });
        when(() -> calculator.note4(any(), any(), any(), any())).thenDo((String a, String b, String c, String d) -> {
            seen.add(a + b + c + d);
        });
        calculator.note("1");
        calculator.note3("a", "b", "c");
        calculator.note4("w", "x", "y", "z");
        assertEquals(java.util.Arrays.asList("1", "abc", "wxyz"), seen);
    }

    /** Array and primitive-array parameters are declared as they are; only primitives are boxed. */
    @Test
    void arrayParameters() {
        Calculator calculator = stubPartially(new Calculator());
        String described = when(() -> calculator.scale(any(), anyInt())).thenDo((int[] values, Integer factor) -> {
            int[] scaled = new int[values.length];
            for (int i = 0; i < values.length; i++) {
                scaled[i] = values[i] * factor;
            }
            return scaled;
        }).toString();
        assertArrayEquals(new int[] {2, 4}, calculator.scale(new int[] {1, 2}, 2));
        assertTrue(described.contains("thenDo((int[], Integer) -> ...)"), described);
    }

    /** {@code (Invocation inv)} on a void closure, and everything an Invocation exposes. */
    @Test
    void invocationExposesReceiverMethodAndArguments() {
        Calculator calculator = stubPartially(new Calculator());
        java.util.List< Object > seen = new java.util.ArrayList<>();
        when(() -> calculator.note(any())).thenDo((Invocation inv) -> {
            seen.add(inv.receiver());
            seen.add(inv.method().getName());
            seen.add(inv.args().length);
            seen.add(inv.arg(0));
            seen.add(inv.toString());
        });
        calculator.note("text");
        assertSame(calculator, seen.get(0));
        assertEquals("note", seen.get(1));
        assertEquals(1, seen.get(2));
        assertEquals("text", seen.get(3));
        assertTrue(seen.get(4).toString().startsWith("Calculator.note(String) on Calculator@"), seen.get(4).toString());
    }

    @Test
    void invocationOfAStaticMethodHasNoReceiver() {
        when(() -> Tools.version()).thenDo((Invocation inv) -> inv.receiver() + "/" + inv);
        assertEquals("null/Tools.version() on static", Tools.version());
    }

    /** What the original throws comes out of {@code callOriginal()} as it is, not wrapped by reflection. */
    @Test
    void callOriginalRethrowsWhatTheOriginalThrew() {
        Calculator calculator = stubPartially(new Calculator());
        when(() -> calculator.note(any())).thenDo((Invocation inv) -> inv.callOriginal());
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> calculator.note("x"));
        assertEquals("real", e.getMessage());
    }

    @Test
    void callOriginalOnAnInstanceMockHasNoOriginal() {
        org.openbrod.stuntmock.fakes.PriceService prices = stubProxy(org.openbrod.stuntmock.fakes.PriceService.class);
        when(() -> prices.rateFor(any())).thenDo((Invocation inv) -> inv.callOriginal());
        StuntException e = assertThrows(StuntException.class, () -> prices.rateFor("DE"));
        assertEquals("PriceService.rateFor: an instance mock has no original code to call", e.getMessage());
        when(() -> prices.currency()).thenDo((Invocation inv) -> inv.callOriginal());
        assertThrows(StuntException.class, prices::currency, "a default method of the interface has none either");
    }
}
