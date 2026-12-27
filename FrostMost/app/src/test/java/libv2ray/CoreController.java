package libv2ray;

import android.os.Looper;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Stand-in for the core. Like the real one it holds one lock for the whole length of a start or a stop, and a question
 * about its state waits for that lock.
 */
public final class CoreController {
    /** "start", "up" and "stop" in the order they happened, "overlap" for a start of a running core. */
    public static final List<String> events = Collections.synchronizedList(new ArrayList<>());

    /** Holds every start until it is opened, for half a minute at most: a broken test must fail, not hang. */
    public static volatile CountDownLatch gate = new CountDownLatch(0);
    public static volatile boolean rejects;
    public static volatile int created;
    /** The core was started, stopped or waited for on the main thread. */
    public static volatile boolean blockedMain;
    /** What the core counted since the last question, in its own format. */
    public static volatile String stats = "";
    private static volatile boolean up;

    public CoreController(CoreCallbackHandler handler) {
        created++;
    }

    public static void reset() {
        events.clear();
        gate = new CountDownLatch(0);
        rejects = false;
        blockedMain = false;
        stats = "";
        up = false;
    }

    public static boolean isUp() {
        return up;
    }

    private static boolean onMain() {
        return Thread.currentThread() == Looper.getMainLooper().getThread();
    }

    public boolean getIsRunning() {
        if (onMain() && gate.getCount() > 0 && !events.isEmpty() && events.get(events.size() - 1).equals("start")) {
            blockedMain = true;
            return false;
        }
        synchronized (this) {
            return up;
        }
    }

    public synchronized void startLoop(String config, int tunFd) throws Exception {
        if (onMain()) blockedMain = true;
        if (up) events.add("overlap");
        events.add("start");
        gate.await(30, TimeUnit.SECONDS);
        if (rejects) throw new Exception("rejected");
        up = true;
        events.add("up");
    }

    public synchronized void stopLoop() {
        if (onMain()) blockedMain = true;
        up = false;
        events.add("stop");
    }

    public void registerProcessFinder(ProcessFinder finder) {
    }

    public long measureDelay(String url) {
        return 1;
    }

    public String queryAllOutboundTrafficStats() {
        return stats;
    }
}
