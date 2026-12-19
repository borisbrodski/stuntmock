package org.openbrod.stuntmock.internal;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The classes whose method bodies can execute for an instance of a declared class: the class, its superclasses
 * and their interfaces (for default methods). JDK types are excluded unless the declared type itself is one, so
 * that declaring an entity never instruments {@code java.lang.Object} or {@code java.util.AbstractList}.
 * Internal.
 */
final class Hierarchy {

    private static final ClassLoader PLATFORM_LOADER = ClassLoader.getPlatformClassLoader();

    private Hierarchy() {
    }

    static List< Class< ? > > of(Class< ? > type) {
        Set< Class< ? > > result = new LinkedHashSet<>();
        if (isJdk(type)) {
            result.add(type);
            return new ArrayList<>(result);
        }
        Class< ? > current = type;
        while (current != null && !isJdk(current)) {
            result.add(current);
            for (Class< ? > iface : current.getInterfaces()) {
                addInterface(iface, result);
            }
            current = current.getSuperclass();
        }
        return new ArrayList<>(result);
    }

    private static void addInterface(Class< ? > iface, Set< Class< ? > > result) {
        if (isJdk(iface) || result.contains(iface)) {
            return;
        }
        result.add(iface);
        for (Class< ? > parent : iface.getInterfaces()) {
            addInterface(parent, result);
        }
    }

    /**
     * Whether the type belongs to the JDK, told by its class loader (bootstrap or platform) rather than by its
     * name: {@code javax.persistence} or {@code javax.inject} classes come from libraries on the class path and
     * are ordinary classes to Stunt, while {@code javax.sql} is part of the JDK.
     */
    static boolean isJdk(Class< ? > type) {
        ClassLoader loader = type.getClassLoader();
        return loader == null || loader == PLATFORM_LOADER;
    }
}
