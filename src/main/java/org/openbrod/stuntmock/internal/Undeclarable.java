package org.openbrod.stuntmock.internal;

import java.util.Arrays;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * The classes Stunt refuses to instrument, each with the reason. Instrumentation is permanent for the JVM and
 * runs a dispatcher at the top of every method, so a class that the dispatcher, the JVM's class loading or the
 * test engine itself depend on cannot be intercepted: the call would recurse or break the run, far from the
 * declaration that caused it. Refusing with a message at the declaration is the only useful behaviour.
 * Everything not listed here may be declared, JDK classes included ({@code java.time}, {@code java.util.Random},
 * {@code java.io.File}, …). Internal.
 */
final class Undeclarable {

    /** The few classes of {@code java.lang} that are safe and useful to intercept. */
    private static final Set< String > DECLARABLE_JAVA_LANG = new HashSet<>(Arrays.asList(
        "java.lang.System", "java.lang.Runtime", "java.lang.ProcessBuilder"));

    private static final String[] CORE_PACKAGES = {"java.lang.", "java.util.concurrent.", "java.util.function.",
        "java.util.stream.", "jdk.internal.", "sun."};

    private static final Set< String > CORE_UTILITIES = new HashSet<>(Arrays.asList("java.util.Arrays",
        "java.util.Collections", "java.util.Objects", "java.util.Optional", "java.util.ServiceLoader",
        "java.util.StringJoiner"));

    private static final String[] ENGINE_PACKAGES = {"org.openbrod.stuntmock.internal.", "org.openbrod.stuntmock.dispatch.",
        "net.bytebuddy.", "org.objenesis.", "org.junit."};

    private Undeclarable() {
    }

    /** Why {@code type} cannot be instrumented, or {@code null} if it can. */
    static String reason(Class< ? > type) {
        String name = type.getName();
        if (type.isPrimitive() || type.isArray()) {
            return name(type) + " is " + (type.isArray() ? "an array" : "a primitive") + " type; only classes and"
                + " interfaces can be declared";
        }
        for (String enginePackage : ENGINE_PACKAGES) {
            if (name.startsWith(enginePackage)) {
                return name + " belongs to the machinery this test run executes on (Stunt, ByteBuddy, Objenesis,"
                    + " JUnit) and cannot be declared";
            }
        }
        if (!Hierarchy.isJdk(type)) {
            return null;
        }
        if (isCore(type, name)) {
            return name + " is a core JDK class: Stunt's dispatcher and the JVM itself use it while a call is"
                + " intercepted, so intercepting it would recurse or break class loading. Declare the class of"
                + " yours that uses it, or wrap the call in a method of your own and declare that. JDK classes"
                + " outside java.lang and the collections can be declared, for example java.time.LocalDate,"
                + " java.util.Random, java.util.UUID or java.io.File";
        }
        return null;
    }

    private static boolean isCore(Class< ? > type, String name) {
        if (DECLARABLE_JAVA_LANG.contains(name)) {
            return false;
        }
        for (String corePackage : CORE_PACKAGES) {
            if (name.startsWith(corePackage)) {
                return true;
            }
        }
        return CORE_UTILITIES.contains(name) || Collection.class.isAssignableFrom(type)
            || Map.class.isAssignableFrom(type) || Iterator.class.isAssignableFrom(type)
            || Enumeration.class.isAssignableFrom(type);
    }

    private static String name(Class< ? > type) {
        return type.isArray() ? type.getComponentType().getName() + "[]" : type.getName();
    }
}
