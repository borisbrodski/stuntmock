package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StuntException;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.internal.Scope;

/**
 * The classes Stunt refuses to declare, and the message for each kind. Intercepting a class that the dispatcher,
 * the JVM's class loading or the test engine depend on would recurse or break the run far from the declaration,
 * so the declaration itself is rejected; nothing is instrumented by any test in this class but the last three.
 */
@ExtendWith(StuntExtension.class)
class UndeclarableTypeTest {

    private static String refusal(Class< ? > type) {
        return assertThrows(StuntException.class, () -> stubPartially(type)).getMessage();
    }

    @Test
    void coreJavaLangClassesAreRefused() {
        for (Class< ? > type : new Class< ? >[] {Object.class, String.class, Class.class, Thread.class,
            ThreadLocal.class, Integer.class, StringBuilder.class, Math.class, Runtime.Version.class}) {
            String m = refusal(type);
            assertTrue(m.startsWith(type.getName() + " is a core JDK class"), m);
            assertTrue(m.contains("wrap the call in a method of your own"), m);
            assertTrue(m.contains("java.time.LocalDate"), m);
        }
    }

    @Test
    void collectionsAndTheirUtilitiesAreRefused() {
        for (Class< ? > type : new Class< ? >[] {ArrayList.class, HashMap.class, Collections.class, Optional.class,
            ConcurrentHashMap.class, AtomicInteger.class, java.util.stream.Collectors.class,
            java.lang.reflect.Method.class}) {
            String m = refusal(type);
            assertTrue(m.startsWith(type.getName() + " is a core JDK class"), m);
        }
    }

    @Test
    void anInstanceOfACoreClassIsRefusedToo() {
        String m = assertThrows(StuntException.class, () -> stub(new ArrayList< String >())).getMessage();
        assertTrue(m.startsWith("java.util.ArrayList is a core JDK class"), m);
    }

    @Test
    void primitivesAndArraysAreRefused() {
        String primitive = assertThrows(StuntException.class, () -> stub(int.class)).getMessage();
        assertEquals("int is a primitive type; only classes and interfaces can be declared", primitive);
        String array = assertThrows(StuntException.class, () -> stub(String[].class)).getMessage();
        assertEquals("java.lang.String[] is an array type; only classes and interfaces can be declared", array);
    }

    @Test
    void theMachineryOfTheTestRunIsRefused() {
        for (Class< ? > type : new Class< ? >[] {Scope.class, net.bytebuddy.ByteBuddy.class,
            org.junit.jupiter.api.Assertions.class}) {
            String m = refusal(type);
            assertTrue(m.startsWith(type.getName() + " belongs to the machinery this test run executes on"), m);
        }
    }

    /** A lambda's class is hidden from instrumentation by the JVM; the message says so instead of failing later. */
    @Test
    void aLambdaInstanceCannotBeDeclared() {
        Runnable lambda = () -> { };
        String m = assertThrows(StuntException.class, () -> stub(lambda)).getMessage();
        assertTrue(m.contains("cannot be instrumented (not modifiable by the JVM)"), m);
    }

    // ---------------------------------------------------------------- what stays possible

    /** An instance mock of a JDK interface instruments nothing and is therefore always possible. */
    @Test
    void instanceMocksOfCoreInterfacesAreFine() {
        Runnable runnable = stubProxy(Runnable.class);
        verify(() -> runnable.run());
        runnable.run();

        @SuppressWarnings("unchecked")
        Comparator< String > comparator = stubProxy(Comparator.class);
        when(() -> comparator.compare(any(), any())).thenReturn(-1);
        assertEquals(-1, comparator.compare("b", "a"));
    }

    @Test
    void systemIsOneOfTheFewDeclarableClassesOfJavaLang() {
        stubPartially(System.class);
        when(() -> System.getProperty("stunt.undeclarable.test")).thenReturn("stubbed");
        assertEquals("stubbed", System.getProperty("stunt.undeclarable.test"));
        assertNotNull(System.getProperty("java.version"));
    }

    @Test
    void jdkClassesOutsideTheCoreCanBeDeclared() {
        stubPartially(Random.class);
        when(Random.class, r -> r.nextInt(anyInt())).thenReturn(3);
        assertEquals(3, new Random().nextInt(10));

        stubPartially(UUID.class);
        UUID fixed = new UUID(1, 2);
        when(() -> UUID.randomUUID()).thenReturn(fixed);
        assertSame(fixed, UUID.randomUUID());
    }
}
