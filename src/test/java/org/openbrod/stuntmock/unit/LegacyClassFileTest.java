package org.openbrod.stuntmock.unit;

import static org.openbrod.stuntmock.Stunt.*;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.openbrod.stuntmock.StuntExtension;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.ClassFileVersion;
import net.bytebuddy.description.modifier.Ownership;
import net.bytebuddy.description.modifier.Visibility;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.FixedValue;

/**
 * Legacy code bases carry jars compiled long ago. A class file of any version the JVM still loads can be
 * declared: versions before Java 6 have no stack map frames and versions before Java 5 no class constants, and
 * the inlined advice needs neither. The classes are generated here, one per class file version.
 */
@ExtendWith(StuntExtension.class)
class LegacyClassFileTest {

    private static Class< ? > compiledFor(ClassFileVersion version) {
        return new ByteBuddy(version)
            .subclass(Object.class)
            .name("org.openbrod.stuntmock.unit.generated.LegacyServiceV" + version.getMajorVersion())
            .defineMethod("answer", String.class, Visibility.PUBLIC).intercept(FixedValue.value("real"))
            .defineMethod("count", int.class, Visibility.PUBLIC, Ownership.STATIC).intercept(FixedValue.value(42))
            .make()
            .load(LegacyClassFileTest.class.getClassLoader(), ClassLoadingStrategy.Default.WRAPPER)
            .getLoaded();
    }

    private static void canBeDeclaredAndMapped(ClassFileVersion version) throws Exception {
        Class< ? > legacy = compiledFor(version);
        Object instance = legacy.getDeclaredConstructor().newInstance();
        Method answer = legacy.getMethod("answer");
        Method count = legacy.getMethod("count");
        assertEquals("real", answer.invoke(instance));

        stubPartially(legacy);
        assertEquals("real", answer.invoke(instance), "unmapped: the original code");
        when(legacy, "answer").thenReturn("stubbed");
        when(legacy, "count").thenReturn(7);
        assertEquals("stubbed", answer.invoke(instance));
        assertEquals(7, count.invoke(null));
        assertTrue(dump().contains("LegacyServiceV" + version.getMajorVersion()), dump());
    }

    @Test
    void java2ClassFile() throws Exception {
        canBeDeclaredAndMapped(ClassFileVersion.JAVA_V2);
    }

    @Test
    void java4ClassFile() throws Exception {
        canBeDeclaredAndMapped(ClassFileVersion.JAVA_V4);
    }

    @Test
    void java5ClassFile() throws Exception {
        canBeDeclaredAndMapped(ClassFileVersion.JAVA_V5);
    }

    @Test
    void java6ClassFile() throws Exception {
        canBeDeclaredAndMapped(ClassFileVersion.JAVA_V6);
    }

    @Test
    void java8ClassFile() throws Exception {
        canBeDeclaredAndMapped(ClassFileVersion.JAVA_V8);
    }

    /** The newest class file version the running JVM defines. */
    @Test
    void currentClassFile() throws Exception {
        canBeDeclaredAndMapped(ClassFileVersion.ofThisVm());
    }
}
