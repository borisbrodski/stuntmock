package org.openbrod.stuntmock.internal;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.InvocationHandler;

import org.objenesis.Objenesis;
import org.objenesis.ObjenesisStd;
import org.openbrod.stuntmock.StuntException;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.dynamic.DynamicType;
import net.bytebuddy.dynamic.loading.ClassLoadingStrategy;
import net.bytebuddy.implementation.InvocationHandlerAdapter;
import net.bytebuddy.matcher.ElementMatchers;

/** Creation of handles: uninitialized instances of concrete classes, proxies for unresolvable interfaces. Internal. */
final class Handles {

    static final String PROXY_SUFFIX = "$StuntProxy";
    private static final String PROXY_PACKAGE = "org.openbrod.stuntmock.proxies.";
    private static final Objenesis OBJENESIS = new ObjenesisStd(true);

    /** Every proxy call is dispatched like an intercepted one; the handler has no state, so all proxy classes share it. */
    private static final InvocationHandler HANDLER = (proxy, method, args) -> Dispatch.onProxyCall(proxy, method,
        args == null ? new Object[0] : args);

    /** One proxy class per proxied type for the lifetime of the JVM; every declaration gets its own instance of it. */
    private static final ClassValue< Class< ? > > PROXY_CLASSES = new ClassValue< Class< ? > >() {
        @Override
        protected Class< ? > computeValue(Class< ? > type) {
            return defineProxyClass(type);
        }
    };

    private Handles() {
    }

    /** An instance created without running any constructor; only meant for {@code when}/{@code verify} closures. */
    static Object uninitialized(Class< ? > type) {
        return OBJENESIS.newInstance(type);
    }

    /** An instance-scoped proxy for an interface or abstract class. */
    static Object proxy(Class< ? > type) {
        return OBJENESIS.newInstance(PROXY_CLASSES.get(type));
    }

    /** The interface or abstract class a proxy stands for, or {@code null} if the class is not a Stunt proxy. */
    static Class< ? > proxiedType(Class< ? > proxyClass) {
        if (!proxyClass.getName().endsWith(PROXY_SUFFIX)) {
            return null;
        }
        Class< ? > superclass = proxyClass.getSuperclass();
        return superclass != Object.class ? superclass : proxyClass.getInterfaces()[0];
    }

    /**
     * The simple names of the classes a sealed type permits, or {@code null} if the type is not sealed. Sealed
     * types exist since Java 17 and this code runs on Java 11, hence the reflection.
     */
    private static String permittedSubclasses(Class< ? > type) {
        try {
            if (!(Boolean) Class.class.getMethod("isSealed").invoke(type)) {
                return null;
            }
            StringBuilder names = new StringBuilder();
            for (Class< ? > subclass : (Class< ? >[]) Class.class.getMethod("getPermittedSubclasses").invoke(type)) {
                names.append(names.length() == 0 ? "" : ", ").append(subclass.getSimpleName());
            }
            return names.toString();
        }
        catch (ReflectiveOperationException e) {
            return null; // before Java 17: nothing is sealed
        }
    }

    private static Class< ? > defineProxyClass(Class< ? > type) {
        String permitted = permittedSubclasses(type);
        if (permitted != null) {
            throw new StuntException(type.getName() + " is sealed: only " + permitted + " may extend it, so an"
                + " instance mock is not possible. Declare one of those classes instead");
        }
        // A type of the application gets its proxy in its own package and class loader, so that a type that is
        // not public, or has package-private abstract methods, can be implemented at all. A JDK type (Runnable,
        // Comparator, ...) is public by nature, and nothing may be defined in its package.
        boolean samePackage = !Hierarchy.isJdk(type);
        try {
            DynamicType.Unloaded< ? > proxy = new ByteBuddy()
                .subclass(type)
                .name(samePackage ? type.getName() + PROXY_SUFFIX : PROXY_PACKAGE + type.getSimpleName() + PROXY_SUFFIX)
                .method(ElementMatchers.not(ElementMatchers.isFinalizer()))
                .intercept(InvocationHandlerAdapter.of(HANDLER))
                .make();
            if (samePackage) {
                return proxy.load(type.getClassLoader(), ClassLoadingStrategy.UsingLookup.of(
                    MethodHandles.privateLookupIn(type, MethodHandles.lookup()))).getLoaded();
            }
            return proxy.load(Handles.class.getClassLoader(), ClassLoadingStrategy.Default.WRAPPER).getLoaded();
        }
        catch (IllegalAccessException | RuntimeException | LinkageError e) {
            throw new StuntException("Cannot create an instance mock of " + type.getName() + ": " + e
                + (type.getModule().isNamed() ? ". Its module " + type.getModule().getName() + " must open the package "
                + type.getPackageName() + " to Stunt (opens ... in module-info.java, or --add-opens)" : ""), e);
        }
    }
}
