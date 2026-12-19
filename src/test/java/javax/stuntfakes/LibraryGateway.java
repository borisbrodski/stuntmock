package javax.stuntfakes;

/** Fake library interface in a {@code javax} package, resolved to {@link LibraryService} by a test's resolver. */
public interface LibraryGateway {

    String call();

    /** The implementation a resolver hands out. */
    final class Impl implements LibraryGateway {
        @Override
        public String call() {
            return "real-call";
        }
    }
}
