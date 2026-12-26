package libv2ray;

/** Stand-in for the core library, which has no build for the JVM. Test classes come before the AAR on the class path. */
public abstract class Libv2ray {
    public static void touch() {
    }

    public static String checkVersionX() {
        return "test";
    }

    public static void initCoreEnv(String assetPath, String key) {
    }

    public static CoreController newCoreController(CoreCallbackHandler handler) {
        return new CoreController(handler);
    }

    public static void reconcileBrowserDialer(String address) {
    }

    public static long measureOutboundDelay(String config, String url) {
        throw new UnsupportedOperationException();
    }

    public static String fetchQuicCertSha256(String config) {
        throw new UnsupportedOperationException();
    }

    public static String fetchTlsCertSha256(String config) {
        throw new UnsupportedOperationException();
    }
}
