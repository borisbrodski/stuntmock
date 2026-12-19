package javax.stuntfakes;

/** Fake library class in a {@code javax} package: on the class path, not part of the JDK. */
public class LibraryService extends LibraryBase {

    public String own() {
        return "real-own";
    }
}
