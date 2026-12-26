package go;

/** Stand-in for the Go runtime of the core library, which has no build for the JVM. */
public final class Seq {
    private Seq() {
    }

    public static void setContext(Object context) {
    }

    public static void setContext(android.content.Context context) {
    }
}
