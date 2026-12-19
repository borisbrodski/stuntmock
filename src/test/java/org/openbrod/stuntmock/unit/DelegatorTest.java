package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.unit.OtherLibrary.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.WithStunt;
import org.openbrod.stuntmock.StubPartially;
import org.openbrod.stuntmock.Stunt;
import org.openbrod.stuntmock.StuntExtension;
import org.openbrod.stuntmock.StuntSettings;
import org.openbrod.stuntmock.fakes.Greeter;

/**
 * Through {@link WithStunt}, Stunt is usable with no static import, and the {@code arg}/{@code mtd}
 * namespaces keep the matcher names out of the class scope: {@code startsWith} below is another library's,
 * statically imported, and resolves to it, while Stunt's is {@code arg.startsWith}. Only {@code any()} and
 * {@code eq()} are members on purpose, because they are used so often; those two do shadow a static import.
 */
@ExtendWith(StuntExtension.class)
@StubPartially(Greeter.class)
class DelegatorTest implements WithStunt {

    static {
        StuntSettings.ignoreCallSites(WithStunt.class);
    }

    @Test
    void noImportsAndNoCollision() {
        Greeter greeter = new Greeter();
        when(() -> greeter.greet(arg.startsWith("B"))).thenReturn("stunt");
        when(greeter, mtd.named("getGreeting")).thenDoNothing();

        assertEquals("stunt", greeter.greet("Bob"));
        assertEquals("other:B", startsWith("B"));          // the other library's, not shadowed
        assertNull(greeter.getGreeting());
    }

    @Test
    void anyAndEqAreMembersForConvenience() {
        Greeter greeter = new Greeter();
        when(() -> greeter.greet(any())).thenReturn("anyone");
        when(() -> greeter.greet(eq("Ann"))).thenReturn("Ann");
        assertEquals("Ann", greeter.greet("Ann"));
        assertEquals("anyone", greeter.greet("Bob"));
    }

    @Test
    void instanceVerificationThroughTheDelegator() {
        Greeter greeter = verify(stubPartially(new Greeter()));
        when(greeter, mtd.getters()).anyTimes();
        verify(() -> greeter.setGreeting(arg.any()));
        greeter.setGreeting("x");
        assertEquals("x", greeter.getGreeting());
    }

    @Test
    void callSiteIsTheTestLine() {
        Greeter greeter = new Greeter();
        when(() -> greeter.greet("x")).thenReturn("y");
        String dump = dump();
        assertEquals(true, dump.contains("DelegatorTest.callSiteIsTheTestLine(DelegatorTest.java:"), dump);
    }

    // ---------------------------------------------------------------- the delegator is complete

    private static Set< String > signatures(Class< ? > type, Predicate< Method > which) {
        Set< String > result = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (which.test(method) && !method.isSynthetic()) {
                result.add(method.getGenericReturnType().getTypeName() + " " + method.getName()
                    + Arrays.toString(method.getGenericParameterTypes()));
            }
        }
        return result;
    }

    /**
     * {@link WithStunt} offers exactly the public static methods of {@link Stunt}, with the same signatures, and
     * the same two namespace objects. A method added to one and forgotten in the other fails here.
     */
    @Test
    void withStuntMirrorsEveryPublicMethodOfStunt() {
        Set< String > statics = signatures(Stunt.class,
            m -> Modifier.isStatic(m.getModifiers()) && Modifier.isPublic(m.getModifiers()));
        Set< String > defaults = signatures(WithStunt.class, Method::isDefault);
        assertEquals(statics, defaults);
        assertSame(Stunt.arg, WithStunt.arg);
        assertSame(Stunt.mtd, WithStunt.mtd);
    }
}
