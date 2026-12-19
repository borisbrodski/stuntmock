package org.openbrod.stuntmock.internal;

import java.io.File;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.security.ProtectionDomain;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.openbrod.stuntmock.StuntException;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.agent.ByteBuddyAgent;
import net.bytebuddy.asm.Advice;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.dynamic.loading.ClassInjector;
import net.bytebuddy.dynamic.scaffold.MethodGraph;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.matcher.ElementMatcher;
import net.bytebuddy.matcher.ElementMatchers;
import net.bytebuddy.pool.TypePool;

/**
 * Installs the agent once per JVM, injects the bootstrap dispatcher, and instruments declared classes on demand.
 * Instrumentation is permanent for the JVM's lifetime; the inlined advice is a no-op while no scope is open.
 * Internal.
 */
public final class Engine {

    private static final String DISPATCH_PACKAGE = "org.openbrod.stuntmock.dispatch.";
    private static final List< String > DISPATCH_CLASSES = Arrays.asList(DISPATCH_PACKAGE + "StuntResult",
        DISPATCH_PACKAGE + "StuntHandler", DISPATCH_PACKAGE + "StuntDispatcher");

    /** Every method with a body the compiler wrote: no constructors, no bridges, no lambda bodies. */
    private static final ElementMatcher< MethodDescription > INTERCEPTED = ElementMatchers.isMethod()
        .and(ElementMatchers.not(ElementMatchers.isAbstract()))
        .and(ElementMatchers.not(ElementMatchers.isNative()))
        .and(ElementMatchers.not(ElementMatchers.isSynthetic()));

    /** The names the transformer acts on; the JVM offers it every class it loads, on any thread. */
    private static final Set< String > INSTRUMENTED_NAMES = ConcurrentHashMap.newKeySet();
    /** The JVM swallows what a class file transformer throws; the transformer leaves it here for {@link #instrument}. */
    private static final Map< String, Throwable > TRANSFORM_ERRORS = new ConcurrentHashMap<>();
    private static final Set< Class< ? > > INSTRUMENTED = new HashSet<>();
    private static Instrumentation instrumentation;
    private static boolean installed;

    private Engine() {
    }

    public static synchronized void install() {
        if (installed) {
            return;
        }
        instrumentation = ByteBuddyAgent.install();
        injectDispatcher();
        registerHandler();
        instrumentation.addTransformer(new AdviceInliner(), true);
        installed = true;
    }

    /** Instruments the class and every class of its hierarchy whose method bodies can run for it. */
    public static synchronized void instrument(Class< ? > type) {
        String refusal = Undeclarable.reason(type);
        if (refusal != null) {
            throw new StuntException(refusal); // before the agent is even installed
        }
        install();
        for (Class< ? > c : Hierarchy.of(type)) {
            if (INSTRUMENTED.contains(c)) {
                continue;
            }
            if (c != type && Undeclarable.reason(c) != null) {
                continue; // a superclass from the test machinery: its methods simply stay real
            }
            if (!instrumentation.isModifiableClass(c)) {
                throw new StuntException(c.getName() + " cannot be instrumented (not modifiable by the JVM)");
            }
            INSTRUMENTED_NAMES.add(c.getName());
            TRANSFORM_ERRORS.remove(c.getName());
            Throwable failure;
            try {
                instrumentation.retransformClasses(c);
                failure = TRANSFORM_ERRORS.remove(c.getName());
            }
            catch (UnmodifiableClassException | RuntimeException | LinkageError e) {
                failure = e;
            }
            if (failure != null) {
                INSTRUMENTED_NAMES.remove(c.getName());
                throw new StuntException("Could not instrument " + c.getName() + ": " + failure, failure);
            }
            INSTRUMENTED.add(c);
        }
    }

    public static synchronized boolean isInstrumented(Class< ? > type) {
        return INSTRUMENTED.contains(type);
    }

    // ---------------------------------------------------------------- the transformer

    /**
     * Inlines {@link StuntAdvice} into the methods of the declared classes and leaves every other class alone.
     * The shape of a class never changes (no members are added), so classes that are already loaded, and their
     * existing objects, can be retransformed.
     */
    private static final class AdviceInliner implements ClassFileTransformer {

        private final ByteBuddy byteBuddy = new ByteBuddy()
            .with(Implementation.Context.Disabled.Factory.INSTANCE)
            .with(MethodGraph.Compiler.ForDeclaredMethods.INSTANCE);
        private final ClassFileLocator adviceLocator = ClassFileLocator.ForClassLoader.of(StuntAdvice.class.getClassLoader());

        @Override
        public byte[] transform(ClassLoader loader, String internalName, Class< ? > classBeingRedefined,
                                ProtectionDomain protectionDomain, byte[] classFile) {
            if (internalName == null) {
                return null;
            }
            String name = internalName.replace('/', '.');
            if (!INSTRUMENTED_NAMES.contains(name)) {
                return null;
            }
            try {
                // described from the class file at hand, not through reflection: nothing is loaded while the JVM
                // is in the middle of (re)defining this class
                ClassFileLocator locator = new ClassFileLocator.Compound(ClassFileLocator.Simple.of(name, classFile),
                    ClassFileLocator.ForClassLoader.of(loader));
                TypeDescription type = TypePool.Default.of(locator).describe(name).resolve();
                byte[] instrumented = byteBuddy.decorate(type, locator)
                    .visit(Advice.to(StuntAdvice.class, adviceLocator).on(INTERCEPTED))
                    .make()
                    .getBytes();
                Log.debug(() -> "instrumented " + name);
                return instrumented;
            }
            catch (Throwable t) {
                TRANSFORM_ERRORS.put(name, t);
                Log.warn("Instrumentation of " + name + " failed: " + t, t);
                return null;
            }
        }
    }

    // ---------------------------------------------------------------- bootstrap dispatcher

    private static void injectDispatcher() {
        ClassLoader own = Engine.class.getClassLoader();
        if (loadedByBootstrap(DISPATCH_CLASSES.get(2))) {
            return;
        }
        Map< String, byte[] > types = new HashMap<>();
        ClassFileLocator locator = ClassFileLocator.ForClassLoader.of(own);
        try {
            for (String name : DISPATCH_CLASSES) {
                types.put(name, locator.locate(name).resolve());
            }
            File temp = Files.createTempDirectory("stunt-dispatch").toFile();
            temp.deleteOnExit();
            ClassInjector.UsingInstrumentation.of(temp, ClassInjector.UsingInstrumentation.Target.BOOTSTRAP,
                instrumentation).injectRaw(types);
            File[] jars = temp.listFiles();
            if (jars != null) {
                for (File jar : jars) {
                    jar.deleteOnExit(); // registered after the directory, hence deleted before it
                }
            }
        }
        catch (Exception e) {
            throw new StuntException("Could not inject the Stunt dispatcher into the bootstrap class loader", e);
        }
        for (String name : DISPATCH_CLASSES) {
            Class< ? > seenByApp;
            try {
                seenByApp = Class.forName(name, false, own);
            }
            catch (ClassNotFoundException e) {
                throw new StuntException("Dispatcher class " + name + " is not visible after injection", e);
            }
            if (seenByApp.getClassLoader() != null) {
                throw new StuntException(name + " was loaded by the application class loader before Stunt was"
                    + " installed. Nothing may reference the package " + DISPATCH_PACKAGE + " directly; make sure"
                    + " Stunt is installed by its JUnit extension before any such reference");
            }
        }
    }

    private static boolean loadedByBootstrap(String name) {
        try {
            return Class.forName(name, false, null).getClassLoader() == null;
        }
        catch (ClassNotFoundException e) {
            return false;
        }
    }

    private static void registerHandler() {
        try {
            Class< ? > dispatcher = Class.forName(DISPATCH_CLASSES.get(2), true, null);
            Field handler = dispatcher.getField("handler");
            handler.set(null, new Dispatch());
        }
        catch (ReflectiveOperationException e) {
            throw new StuntException("Could not register the Stunt handler", e);
        }
    }
}
