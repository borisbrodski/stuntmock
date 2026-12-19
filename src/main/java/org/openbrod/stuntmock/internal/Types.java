package org.openbrod.stuntmock.internal;

import java.lang.reflect.Array;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.openbrod.stuntmock.StuntException;

/** Type helpers: boxing, default values, formatting. Internal. */
public final class Types {

    /**
     * The longest rendering of one value in a message, in characters. Every intercepted call is rendered into the
     * call trace, so an unbounded rendering of a large argument (a document, a byte array, a result list) would
     * cost memory in proportion to the number of calls.
     */
    static final int MAX_VALUE_LENGTH = 200;

    /** The number of elements of an array, collection or map a message shows before it summarizes the rest. */
    static final int MAX_ELEMENTS = 10;

    private static final Map< Class< ? >, Class< ? > > BOXES = new IdentityHashMap<>();
    private static final Map< Class< ? >, Object > ZEROS = new IdentityHashMap<>();

    static {
        register(boolean.class, Boolean.class, Boolean.FALSE);
        register(char.class, Character.class, '\0');
        register(byte.class, Byte.class, (byte) 0);
        register(short.class, Short.class, (short) 0);
        register(int.class, Integer.class, 0);
        register(long.class, Long.class, 0L);
        register(float.class, Float.class, 0f);
        register(double.class, Double.class, 0d);
        BOXES.put(void.class, Void.class);
    }

    private Types() {
    }

    private static void register(Class< ? > primitive, Class< ? > box, Object zero) {
        BOXES.put(primitive, box);
        ZEROS.put(primitive, zero);
        ZEROS.put(box, zero);
    }

    /** The wrapper class of a primitive type; any other type as it is. */
    public static Class< ? > box(Class< ? > type) {
        Class< ? > box = BOXES.get(type);
        return box != null ? box : type;
    }

    /**
     * The zero of a primitive type or of its wrapper class, {@code null} for every other type: what a matcher
     * returns into a closure so that it can stand for a primitive parameter without a
     * {@code NullPointerException} at unboxing.
     */
    public static Object zeroOf(Class< ? > type) {
        return ZEROS.get(type);
    }

    /** The value an unmapped call on a {@code @Stub} class returns. */
    public static Object defaultValue(Class< ? > returnType) {
        if (returnType.isPrimitive()) {
            return ZEROS.get(returnType); // null for void
        }
        if (returnType == List.class || returnType == Collection.class || returnType == Iterable.class) {
            return Collections.emptyList();
        }
        if (returnType == Set.class) {
            return Collections.emptySet();
        }
        if (returnType == Map.class) {
            return Collections.emptyMap();
        }
        if (returnType == Optional.class) {
            return Optional.empty();
        }
        if (returnType == Stream.class) {
            return Stream.empty();
        }
        if (returnType.isArray()) {
            return Array.newInstance(returnType.getComponentType(), 0);
        }
        return null;
    }

    /**
     * Coerces a stub result to the method's return type: numeric widening ({@code thenReturn(1)} on a
     * {@code long} method), or a {@code ClassCastException}-free type check with a readable message.
     */
    public static Object coerce(Object value, Class< ? > returnType, String what) {
        if (returnType == void.class) {
            throw new StuntException(what + ": the method is void and cannot return " + format(value));
        }
        if (value == null) {
            if (returnType.isPrimitive()) {
                throw new StuntException(what + ": null cannot be returned from a method returning "
                    + returnType.getName());
            }
            return null;
        }
        Class< ? > boxed = box(returnType);
        if (boxed.isInstance(value)) {
            return value;
        }
        if (value instanceof Number && Number.class.isAssignableFrom(boxed)) {
            Object widened = widen((Number) value, boxed);
            if (widened != null) {
                return widened;
            }
        }
        throw new StuntException(what + ": " + format(value) + " of type " + value.getClass().getName()
            + " cannot be returned from a method returning " + returnType.getName());
    }

    /** Widening primitive conversion as the Java language defines it, or {@code null} if there is none. */
    private static Object widen(Number number, Class< ? > target) {
        boolean integral = number instanceof Integer || number instanceof Long || number instanceof Short
            || number instanceof Byte;
        if (target == Long.class && integral) {
            return number.longValue();
        }
        if (target == Integer.class && (number instanceof Short || number instanceof Byte)) {
            return number.intValue();
        }
        if (target == Short.class && number instanceof Byte) {
            return number.shortValue();
        }
        if (target == Double.class && (integral || number instanceof Float)) {
            return number.doubleValue();
        }
        if (target == Float.class && integral) {
            return number.floatValue();
        }
        return null;
    }

    // ---------------------------------------------------------------- formatting

    /**
     * Formats a value for messages, bounded in length; user {@code toString} implementations run outside of
     * dispatch, and one that throws is replaced by the object's identity.
     */
    public static String format(Object value) {
        if (value == null) {
            return "null";
        }
        Scope.enterFramework();
        try {
            return doFormat(value);
        }
        catch (RuntimeException | StackOverflowError e) {
            return identity(value);
        }
        finally {
            Scope.exitFramework();
        }
    }

    private static String doFormat(Object value) {
        if (value instanceof String) {
            String s = (String) value;
            return s.length() <= MAX_VALUE_LENGTH ? '"' + s + '"'
                : '"' + s.substring(0, MAX_VALUE_LENGTH) + "\"... (" + s.length() + " chars)";
        }
        if (value instanceof Character) {
            return "'" + value + "'";
        }
        if (value instanceof Class< ? >) {
            return ((Class< ? >) value).getSimpleName() + ".class";
        }
        if (value.getClass().isArray()) {
            return formatArray(value);
        }
        if (value instanceof Collection< ? > && ((Collection< ? >) value).size() > MAX_ELEMENTS) {
            Collection< ? > collection = (Collection< ? >) value;
            return formatElements(collection.iterator(), collection.size());
        }
        if (value instanceof Map< ?, ? > && ((Map< ?, ? >) value).size() > MAX_ELEMENTS) {
            Map< ?, ? > map = (Map< ?, ? >) value;
            String entries = formatElements(map.entrySet().iterator(), map.size());
            return "{" + entries.substring(1, entries.length() - 1) + "}";
        }
        return abbreviate(String.valueOf(value));
    }

    private static String formatArray(Object array) {
        int length = Array.getLength(array);
        boolean primitives = array.getClass().getComponentType().isPrimitive();
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < Math.min(length, MAX_ELEMENTS); i++) {
            Object element = Array.get(array, i);
            sb.append(i == 0 ? "" : ", ")
                .append(element == null ? "null" : primitives ? String.valueOf(element) : doFormat(element));
        }
        return sb.append(length > MAX_ELEMENTS ? ", ... (" + length + " elements)]" : "]").toString();
    }

    /** The first elements as a collection prints them, then the total; only for more than {@link #MAX_ELEMENTS}. */
    private static String formatElements(Iterator< ? > elements, int size) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < MAX_ELEMENTS && elements.hasNext(); i++) {
            sb.append(i == 0 ? "" : ", ").append(abbreviate(String.valueOf(elements.next())));
        }
        return sb.append(", ... (").append(size).append(" elements)]").toString();
    }

    private static String abbreviate(String text) {
        return text.length() <= MAX_VALUE_LENGTH ? text
            : text.substring(0, MAX_VALUE_LENGTH) + "... (" + text.length() + " chars)";
    }

    public static String formatArgs(Object[] args) {
        if (args == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            sb.append(i == 0 ? "" : ", ").append(format(args[i]));
        }
        return sb.toString();
    }

    /** {@code SimpleName@hash}, the way a message names one particular object. */
    public static String identity(Object value) {
        Class< ? > proxied = Handles.proxiedType(value.getClass());
        String name = proxied != null ? proxied.getSimpleName() + Handles.PROXY_SUFFIX : value.getClass().getSimpleName();
        return name + "@" + Integer.toHexString(System.identityHashCode(value));
    }
}
