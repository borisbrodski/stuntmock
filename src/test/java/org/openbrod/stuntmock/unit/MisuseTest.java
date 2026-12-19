package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.Stub;
import org.openbrod.stuntmock.StubPartially;
import org.openbrod.stuntmock.Stubbing;
import org.openbrod.stuntmock.StuntException;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.Greeter;
import org.openbrod.stuntmock.fakes.PriceService;
import org.openbrod.stuntmock.fakes.Tools;

/** Every misuse Stunt detects while a test declares or maps, one test per message. */
@ExtendWith(StuntExtension.class)
@StubPartially({Tools.class, Greeter.class})
class MisuseTest {

    private static String messageOf(org.junit.jupiter.api.function.Executable executable) {
        return assertThrows(StuntException.class, executable).getMessage();
    }

    @Test
    void whenOutsideAnyScope() throws InterruptedException {
        AtomicReference< Throwable > error = new AtomicReference<>();
        Thread other = new Thread(() -> {
            try {
                when(() -> Tools.version());
            }
            catch (Throwable t) {
                error.set(t);
            }
        });
        other.start();
        other.join();
        assertNotNull(error.get());
        assertTrue(error.get().getMessage().contains("No Stunt scope is open"), error.get().getMessage());
    }

    @Test
    void closureWithoutACall() {
        String m = messageOf(() -> when(() -> {
        }));
        assertTrue(m.contains("does not call any method"), m);
    }

    @Test
    void closureThrowingBeforeTheCall() {
        String m = messageOf(() -> when(() -> Tools.doubled(Integer.parseInt("not a number"))));
        assertTrue(m.contains("closure threw"), m);
        assertTrue(m.contains("before the call Tools.doubled"), m);
    }

    @Test
    void closureCallingAnotherClassThanTheGivenOne() {
        String m = messageOf(() -> when(Greeter.class, g -> Tools.version()));
        assertTrue(m.contains("calls Tools.version instead of a method of Greeter"), m);
    }

    @Test
    void thenReturnWithWrongType() {
        String m = messageOf(() -> when(() -> Tools.doubled(1)).thenReturn("text"));
        assertTrue(m.contains("cannot be returned from a method returning int"), m);
    }

    @Test
    void thenReturnNullForPrimitive() {
        String m = messageOf(() -> when(() -> Tools.doubled(1)).thenReturn((Object) null));
        assertTrue(m.contains("null cannot be returned from a method returning int"), m);
    }

    @Test
    void thenReturnOnVoidMethod() {
        String m = messageOf(() -> when(() -> Tools.reset()).thenReturn("x"));
        assertTrue(m.contains("the method is void"), m);
    }

    @Test
    void thenCallOriginalOnAbstractMethod(@Stub(proxy = true) PriceService prices) {
        String m = messageOf(() -> when(() -> prices.rateFor("DE")).thenCallOriginal());
        assertTrue(m.contains("is abstract"), m);
    }

    @Test
    void negativeCount() {
        String m = messageOf(() -> verify(() -> Tools.version()).times(-1));
        assertTrue(m.contains("must not be negative"), m);
        Tools.version();
    }

    @Test
    void thenReturnsWithLazyIterableInVerify() {
        Iterable< String > lazy = () -> List.of("a").iterator();
        String m = messageOf(() -> verify(() -> Tools.version()).thenReturns(lazy));
        assertTrue(m.contains("needs a Collection"), m);
        Tools.version();
    }

    @Test
    void thenReturnsCombinedWithADifferentCount() {
        String m = messageOf(() -> when(() -> Tools.version()).thenReturns(List.of("a", "b")).times(3));
        assertTrue(m.contains("2 values cannot be combined with times(3)"), m);
    }

    @Test
    void chainChangedAfterFirstUse() {
        Stubbing chain = when(() -> Tools.version()).thenReturn("a");
        Tools.version();
        String m = messageOf(() -> chain.thenReturn("b"));
        assertTrue(m.contains("cannot be changed after the test started using it"), m);
    }

    @Test
    void matchersWithAMethodReference() {
        String m = messageOf(() -> {
            arg.anyInt();
            when(Tools::version);
        });
        assertTrue(m.contains("matchers cannot be combined with a method reference"), m);
    }

    @Test
    void closureWhoseCallIsNotIntercepted() {
        // the receiver is a subclass instance whose overriding method body is not instrumented
        Greeter anonymous = new Greeter() {
            @Override
            public String greet(String name) {
                return "anon";
            }
        };
        String m = messageOf(() -> when(() -> anonymous.greet("x")));
        assertTrue(m.contains("was not intercepted"), m);
    }

    /** A native method has no bytecode to instrument; mapping it says so instead of blaming the declaration. */
    @Test
    void nativeMethodCannotBeMapped() {
        stubPartially(System.class);
        String m = messageOf(() -> when(() -> System.currentTimeMillis()));
        assertEquals("when: System.currentTimeMillis() is a native method; it has no bytecode Stunt could intercept."
            + " Wrap the call in a method of your own and map that", m);
    }

    // ---------------------------------------------------------------- declaring

    @Test
    void nullCannotBeDeclared() {
        Greeter nothing = null;
        assertEquals("Cannot declare null as @Stub", messageOf(() -> stub(nothing)));
        assertEquals("Cannot declare null as @StubPartially", messageOf(() -> stubPartially(nothing)));
        assertEquals("Cannot verify null", messageOf(() -> verify(nothing)));
        assertEquals("Cannot audit null", messageOf(() -> audit(nothing)));
    }

    /** A class held in an Object-typed variable means the class, not "an object of type Class". */
    @Test
    void aClassInAnObjectVariableIsTheClassForm() {
        Object type = org.openbrod.stuntmock.fakes.Counter.class;
        Object handle = stub(type);
        assertTrue(handle instanceof org.openbrod.stuntmock.fakes.Counter, String.valueOf(handle));
        assertEquals(0, new org.openbrod.stuntmock.fakes.Counter().next());
        assertSame(handle, verify(type), "verify(Object) with a class is verify(Class): the class becomes strict");
        assertThrows(org.openbrod.stuntmock.UnexpectedCallError.class, () -> new org.openbrod.stuntmock.fakes.Counter().next());
        TestSupport.clearRecordedFailures();
        Object partial = org.openbrod.stuntmock.fakes.Registry.class;
        assertNotNull(stubPartially(partial));
    }

    @Test
    void auditOfAStubbedObjectIsRejected() {
        Greeter greeter = stub(new Greeter());
        String m = messageOf(() -> audit(greeter));
        assertTrue(m.startsWith("audit(Greeter@"), m);
        assertTrue(m.contains("the object is already declared as @Stub (at "), m);
        assertTrue(m.endsWith("an audit runs the real code. Use verify(...) to make a stub strict"), m);
    }

    @Test
    void auditOfAStubbedClassIsRejected() {
        stub(org.openbrod.stuntmock.fakes.Counter.class);
        String m = messageOf(() -> audit(org.openbrod.stuntmock.fakes.Counter.class));
        assertTrue(m.startsWith("audit(Counter.class): Counter is already declared as @Stub (at "), m);
    }

    // ---------------------------------------------------------------- mapping what is not declared

    private static String undeclared(org.junit.jupiter.api.function.Executable mapping) {
        return assertThrows(org.openbrod.stuntmock.UndeclaredClassException.class, mapping).getMessage();
    }

    @Test
    void mappingAnUndeclaredClassNamesTheWaysToDeclareIt() {
        String byClosure = undeclared(() -> when(org.openbrod.stuntmock.fakes.Counter.class, c -> c.next()));
        assertTrue(byClosure.startsWith("org.openbrod.stuntmock.fakes.Counter is not declared in MisuseTest. Declare it"
            + " with @Stub, @Verify or @StubPartially"), byClosure);
        assertTrue(byClosure.contains("stub(Counter.class) / verify(...) / stubPartially(...) before this line"), byClosure);
        assertTrue(byClosure.contains("Stunt test scope MisuseTest"), "the dump follows: " + byClosure);

        String byName = undeclared(() -> when(org.openbrod.stuntmock.fakes.Counter.class, "next"));
        assertTrue(byName.startsWith("org.openbrod.stuntmock.fakes.Counter is not declared in MisuseTest"), byName);

        String ofStatic = undeclared(() -> when(() -> org.openbrod.stuntmock.fakes.Helper.help()));
        assertTrue(ofStatic.startsWith("org.openbrod.stuntmock.fakes.Helper is not declared in MisuseTest"), ofStatic);

        String group = undeclared(() -> when(org.openbrod.stuntmock.fakes.Counter.class, mtd.anyMethod()));
        assertEquals("when(Counter.class, mtd.anyMethod): org.openbrod.stuntmock.fakes.Counter is not declared", group);

        String objectGroup = undeclared(() -> when(new org.openbrod.stuntmock.fakes.Counter(), mtd.anyMethod()));
        assertTrue(objectGroup.endsWith("org.openbrod.stuntmock.fakes.Counter is not declared. Declare the class, or"
            + " the object with verify(obj) / stub(obj)"), objectGroup);
    }

    // ---------------------------------------------------------------- matchers in the wrong place

    @Test
    void matcherRegisteredBeforeTheClosure() {
        String registered = arg.anyString();
        String m = messageOf(() -> when(() -> Tools.version()));
        assertEquals("when: 1 matcher(s) [any(String)] were registered before the closure ran; matchers belong"
            + " inside the closure", m);
        assertNull(registered);
    }

    @Test
    void byNameFormChecksTheArguments() {
        String nullForPrimitive = messageOf(() -> when(Greeter.class, "add", null, 1));
        assertTrue(nullForPrimitive.startsWith("when(Greeter.class, \"add\", ...): no overload accepts the given"
            + " arguments. Candidates:"), nullForPrimitive);
        assertTrue(nullForPrimitive.contains("Greeter.add(int, int)"), nullForPrimitive);
        String wrongType = messageOf(() -> when(Greeter.class, "pick", 1.5));
        assertTrue(wrongType.contains("no overload accepts the given arguments"), wrongType);
        String wrongCount = messageOf(() -> when(Greeter.class, "add", 1));
        assertEquals("when(Greeter.class, \"add\", ...): no method add with 1 parameter(s) in Greeter or its"
            + " superclasses", wrongCount);
    }

    // ---------------------------------------------------------------- chains and groups

    @Test
    void sequenceLongerThanTheCountGivenBeforeIt() {
        String m = messageOf(() -> when(() -> Tools.version()).times(2).thenReturns(List.of("a", "b", "c")));
        assertEquals("when(Tools.version()): thenReturns(...) with 3 values cannot be combined with the count given"
            + " before it", m);
    }

    @Test
    void namedGroupNeedsAName() {
        assertEquals("mtd.named(): at least one name or pattern is needed", messageOf(() -> mtd.named()));
    }
}
