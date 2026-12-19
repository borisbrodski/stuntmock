package org.openbrod.stuntmock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.openbrod.stuntmock.internal.Types;

/**
 * Records the arguments passed at a mapped position: {@code when(() -> dao.save(captor.capture()))}. After the
 * production code ran, {@link #getValue()} is the last recorded argument and {@link #getValues()} all of them.
 * Created with {@code arg.captor(Foo.class)}.
 *
 * @param <T> the argument type
 */
public final class Captor< T > {

    private final Class< T > type;
    private final List< T > values = new ArrayList<>();

    @SuppressWarnings("unchecked")
    Captor(Class< T > type) {
        this.type = (Class< T >) Types.box(type); // arg.captor(int.class) records Integer values
    }

    /**
     * Use in place of the argument; matches any value of the captor's type and records it. Returns {@code null},
     * or zero for a captor of a primitive's type ({@code arg.captor(Integer.class)}, {@code arg.captor(int.class)}),
     * so that it can stand for a primitive parameter.
     */
    @SuppressWarnings("unchecked")
    public T capture() {
        Args.registerCaptor(this);
        return (T) Types.zeroOf(type);
    }

    /** The argument recorded by the most recent matching call. */
    public T getValue() {
        if (values.isEmpty()) {
            throw new StuntException("No argument captured yet for " + type.getSimpleName());
        }
        return values.get(values.size() - 1);
    }

    /** All recorded arguments, oldest first. */
    public List< T > getValues() {
        return Collections.unmodifiableList(values);
    }

    /** Internal: the captured type. */
    public Class< T > type() {
        return type;
    }

    /** Internal: records a value at dispatch time. */
    public void record(Object value) {
        values.add(type.cast(value));
    }

    @Override
    public String toString() {
        return "arg.captor(" + type.getSimpleName() + ")";
    }
}
