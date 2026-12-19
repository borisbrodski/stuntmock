package javax.stuntfakes;

/** Fake base class of a library that happens to live in a {@code javax} package, like JPA or CDI. */
public class LibraryBase {

    public String inherited() {
        return "real-inherited";
    }
}
