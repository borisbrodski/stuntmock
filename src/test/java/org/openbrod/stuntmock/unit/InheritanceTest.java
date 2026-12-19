package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StubPartially;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.fakes.AbstractGreeter;
import org.openbrod.stuntmock.fakes.Greeter;
import org.openbrod.stuntmock.fakes.Greeting;

/**
 * Declaring a class covers the methods it inherits: instance methods of the superclass, default methods of its
 * interfaces, and inherited statics. Calls are attributed to the declared class by the receiver.
 */
@ExtendWith(StuntExtension.class)
@StubPartially(Greeter.class)
class InheritanceTest {

    @Test
    void inheritedInstanceMethodIsIntercepted() {
        when(Greeter.class, g -> g.inherited()).thenReturn("stubbed");
        assertEquals("stubbed", new Greeter().inherited());
    }

    @Test
    void interfaceDefaultMethodIsIntercepted() {
        when(Greeter.class, g -> g.politely("Bob")).thenReturn("stubbed");
        assertEquals("stubbed", new Greeter().politely("Bob"));
        assertEquals("Dear Hello, Ann!", new Greeter().politely("Ann"));
    }

    /** A default method calling an overridden method: the inner call is dispatched on the same receiver. */
    @Test
    void defaultMethodReachesOverriddenMethod() {
        when(Greeter.class, g -> g.greet("Bob")).thenReturn("Yo Bob");
        assertEquals("Dear Yo Bob", new Greeter().politely("Bob"));
    }

    @Test
    void inheritedStaticIsIntercepted() {
        when(() -> AbstractGreeter.staticInherited()).thenReturn("stubbed");
        assertEquals("stubbed", AbstractGreeter.staticInherited());
    }

    /** The interface type can be used in the closure when the receiver is a declared class instance. */
    @Test
    void closureThroughInterfaceType() {
        Greeting g = new Greeter();
        when(() -> g.greet("Bob")).thenReturn("via interface");
        assertEquals("via interface", g.greet("Bob"));
    }

    // ---------------------------------------------------------------- a default method shadowed by a superclass

    /** Fake: an interface whose default method the implementing class inherits from its superclass instead. */
    interface Named {
        default String name() {
            return "from-interface";
        }
    }

    static class NamedBase {
        public String name() {
            return "from-superclass";
        }
    }

    static class NamedThing extends NamedBase implements Named {
    }

    /**
     * The JVM selects the superclass's method over an interface's default method of the same signature, and so
     * does Stunt: the method belongs to {@code NamedBase}, for {@code mtd.declaredIn} and for messages alike.
     */
    @Test
    void superclassMethodWinsOverInterfaceDefault() {
        stubPartially(NamedThing.class);
        assertEquals("from-superclass", new NamedThing().name());

        String described = verify(NamedThing.class, mtd.declaredIn(NamedBase.class)).times(1).toString();
        assertTrue(described.startsWith("verify(NamedThing.<declaredIn(NamedBase)>)"), described);
        org.openbrod.stuntmock.StuntException e = assertThrows(org.openbrod.stuntmock.StuntException.class,
            () -> when(NamedThing.class, mtd.declaredIn(Named.class)));
        assertTrue(e.getMessage().contains("no method of NamedThing matches"), e.getMessage());
        new NamedThing().name();
    }
}
