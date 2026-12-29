// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.emulator;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.internal.capture.OwnInput;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.Platforms;
import com.botmaker.shared.emulator.QuietRun;
import com.botmaker.shared.emulator.config.AndroidState;
import com.botmaker.shared.emulator.tree.TreeReader;
import com.botmaker.shared.emulator.tree.TreeReaders;
import com.botmaker.shared.emulator.tree.UiTree;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * A {@link CaptureSource} that targets an emulator <em>by instance name</em>, connecting lazily on first use —
 * and dispatching a launch if the instance isn't running yet. This is what makes every configured emulator
 * selectable as a capture target without pre-launching it: a project whose {@code capture.source} is
 * {@code emulator:<name>} resolves to one of these.
 *
 * <p>Resolution is non-blocking and idempotent. While the named instance is down, the first
 * {@link #capture()} dispatches a launch (once) and returns {@code null}; the matcher treats that as "not
 * visible yet" and retries, and a later capture connects once the instance has booted. A dropped connection
 * re-resolves on the next call.
 */
public final class EmulatorSource implements CaptureSource, ReadableSource, OwnInput {

    /** How old a scan of the emulators may be to answer whether this one is up. */
    private static final Duration RECENT = Duration.ofSeconds(2);

    /** Android's {@code KEYCODE_ENTER}. */
    public static final int KEYCODE_ENTER = 66;

    private final String instanceName;

    /**
     * The tree reader of each instance, by its name, shared by every source naming it. Android grants one
     * UiAutomation at a time, and a reader's process holds it until the reader closes: Studio builds a new source
     * from {@code Sdk.java} for each tool call, so a reader per source left the last one holding it and the next read
     * failed until a collection closed it (measured on Waydroid, 2026-11-01).
     */
    private static final Map<String, TreeLease> READERS = new ConcurrentHashMap<>();

    /**
     * The connection to each instance, by its name, shared by every source naming it: Studio builds a new source for
     * each tool call, and one of its own each left every one of them open.
     */
    private static final Map<String, Connection> CONNECTIONS = new ConcurrentHashMap<>();

    /** Whether this source reached its instance: until then it answers for it by a scan. */
    private volatile boolean reached;
    private volatile boolean launchDispatched;

    public EmulatorSource(String instanceName) {
        this.instanceName = instanceName == null ? "" : instanceName.trim();
    }

    /** The emulator instance name this source targets. */
    public String instanceName() {
        return instanceName;
    }

    @Override
    public BufferedImage capture() {
        Emulator emu = resolve();
        if (emu == null) return null;
        // A run or a try answers Android's own dialogs over the game; Studio's look tools never do.
        if (SystemDialogs.answering()) SystemDialogs.watch(emu, () -> lease().read(emu, false));
        return ContentTop.raised(emu.capture(), top(emu));
    }

    /**
     * How many rows the status bar takes off the top of the frames this source hands out, read at most every
     * {@link ContentTop#FRESH}: a frame starts at the app's own top, so a picture cut on Waydroid, which draws no
     * status bar, is found at its place on an emulator that does (2026-12-05, the user's call). Input and the tree
     * are moved back by the same rows.
     */
    private final ContentTop contentTop = new ContentTop();

    private int top(Emulator emu) {
        return contentTop.of(() -> emu.device().statusBarHeight());
    }

    /** {@code p} of a frame this source handed out, on the device's own screen. */
    private Point onDevice(Emulator emu, Point p) {
        int top = contentTop.lastOr(() -> emu.device().statusBarHeight());
        return top == 0 ? p : new Point(p.x(), p.y() + top);
    }

    /** The connection this source shares with the others of its instance. */
    Connection connection() {
        return CONNECTIONS.computeIfAbsent(instanceName, name -> new Connection());
    }

    /** The emulator a capture has already connected to, or null: never connects or launches one. */
    Emulator connected() {
        Emulator cached = reached ? connection().last() : null;
        return cached != null && cached.isPresent() ? cached : null;
    }

    /** An emulator's captured pixels <em>are</em> its coordinate space, so the origin is always {@code (0,0)}. */
    @Override
    public Point origin() {
        return new Point(0, 0);
    }

    @Override
    public boolean isPresent() {
        Emulator emu = reached ? connection().last() : null;
        return emu != null ? emu.isPresent() : findRef(RECENT).map(EmulatorRef::running).orElse(false);
    }

    @Override
    public void click(Point p) {
        Emulator emu = resolve();
        if (emu != null) {
            emu.click(onDevice(emu, p));
        }
    }

    @Override
    public void drag(Point from, Point to, long durationMs) {
        Emulator emu = resolve();
        if (emu != null) emu.drag(onDevice(emu, from), onDevice(emu, to), durationMs);
    }

    /** {@link #drag}, quick and held still at its end so nothing flings on; false, nothing done, where it cannot. */
    public boolean dragHeld(Point from, Point to) {
        Emulator emu = resolve();
        return emu != null && emu.dragHeld(onDevice(emu, from), onDevice(emu, to));
    }

    @Override
    public void scroll(Point at, int notches) {
        Emulator emu = resolve();
        if (emu != null) emu.scroll(onDevice(emu, at), notches);
    }

    /** Empties the emulator's focused field: its text input has no select-all. */
    public void clearField() {
        Emulator emu = resolve();
        if (emu != null) emu.clearField();
    }

    /** Types {@code text} into the emulator's focused field. */
    @Override
    public void text(String text) {
        Emulator emu = resolve();
        if (emu != null) emu.text(text);
    }

    /** Whether Android has {@code combo}, known with no emulator connected, where nothing is sent. */
    @Override
    public boolean press(Combo combo) {
        OptionalInt code = AndroidKeys.single(combo);
        code.ifPresent(this::key);
        return code.isPresent();
    }

    /** Sends the Android key event {@code keyCode}: {@link #KEYCODE_ENTER} once a field's text is typed. */
    public void key(int keyCode) {
        Emulator emu = resolve();
        if (emu != null) emu.key(keyCode);
    }

    /** Presses Android's own Back: a popup or a dialog closes, a page goes back to the one it was opened from. */
    public void back() {
        Emulator emu = resolve();
        if (emu != null) emu.back();
    }

    /**
     * Brings {@code packageName}'s task back in front as its launcher icon would, where it was left, with no restart;
     * whether Android started its activity.
     */
    public boolean bringToFront(String packageName) {
        return bringToFront(packageName, null);
    }

    /** {@link #bringToFront(String)}, or {@code page} opened again when the app starts on one (2026-11-25). */
    public boolean bringToFront(String packageName, String page) {
        Emulator emu = resolve();
        return emu != null && emu.bringToFront(packageName, page);
    }

    /**
     * The package of the window in focus on the instance — a dialog's over the app while one is up — or {@code ""}
     * when it is not connected or none is known.
     */
    public String focusedPackage() {
        Emulator emu = resolve();
        return emu == null ? "" : emu.focusedPackage();
    }

    /** How Android's own dialog in focus says itself ("isn't responding"), or {@code ""} when none is up. */
    public String systemDialog() {
        Emulator emu = resolve();
        return emu == null ? "" : emu.systemDialog();
    }

    /** The window in focus over the app's page, a popup or a dialog, or {@code ""}: {@link Emulator#windowOverPage}. */
    public String windowOverPage() {
        Emulator emu = resolve();
        return emu == null ? "" : emu.windowOverPage();
    }

    /**
     * Keeps other apps off {@code packageName} for the rest of the run (the user's call, 2026-11-01): every
     * permission it asks for granted (2026-11-02), and Do Not Disturb on until this JVM ends, then put back as it
     * was. Once per instance whatever the restarts; the permissions again each time, which is cheap. A phone gets
     * only the Do Not Disturb, which is put back: {@link QuietRun} changes nothing on one for good.
     */
    public void quiet(String packageName) {
        Emulator emu = resolve();
        if (emu == null) return;
        QuietRun.grantRequested(emu.instance(), emu.device(), packageName);
        // The device asked outside the map's lock: a slow ADB must not hold up another instance's entry.
        if (QUIET.containsKey(instanceName)) return;
        // A run that joins a game already up never went through the launcher, which shuts the popups off.
        QuietRun.calm(emu.instance(), emu.device(), packageName);
        QuietRun.Was was = QuietRun.start(emu.device());
        if (QUIET.putIfAbsent(instanceName, was) != null) return;
        Debug.log("Do Not Disturb on " + instanceName + " while the bot runs");
        Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().unstarted(() -> {
            if (emu.isPresent()) QuietRun.end(emu.device(), was);
        }));
    }

    /**
     * The Google accounts Android lists on the instance now, lower case; empty when it is not connected or does not
     * answer. What a run notes when it starts there ({@code GoogleReads}).
     */
    public Optional<Set<String>> googleAccounts() {
        try {
            Emulator emu = resolve();
            if (emu == null) return Optional.empty();
            return Optional.ofNullable(AndroidState.googleAccounts(emu.device().shell(AndroidState.ACCOUNTS)));
        } catch (RuntimeException | Error unread) {
            // dadb surfaces a gone instance as either
            return Optional.empty();
        }
    }

    /** Do Not Disturb as each instance had it before this run quieted it. */
    private static final Map<String, QuietRun.Was> QUIET = new ConcurrentHashMap<>();

    /**
     * The focused app's tree, read by the instance's one {@link TreeReader}, which a new connection closes; the
     * reader's process on the device ends with this JVM. The focused package is asked while the tree is read, so the
     * read takes no longer than the slower of the two.
     */
    @Override
    public Optional<UiTree> tree() {
        Emulator emu = resolve();
        if (emu == null) return Optional.empty();
        int top = contentTop.last();
        return lease().read(emu, true).map(tree -> tree.raised(top));
    }

    /**
     * Lets go of {@code instance}'s one UiAutomation, held by this JVM's tree reader, so another process can read the
     * screen: BotMaker's door, which reads that a password field has the focus before typing a secret into it, read
     * nothing while a run held it, and refused (2026-11-29). The next read here opens the reader again.
     */
    public static void releaseTree(String instance) {
        TreeLease lease = READERS.get(instance);
        if (lease != null) lease.release();
    }

    private TreeLease lease() {
        return READERS.computeIfAbsent(instanceName, name -> new TreeLease());
    }

    /**
     * One instance's tree reader and the connection it reads through; reads one at a time. The reader stays while its
     * connection is up, whichever source asks. Unread for {@link #IDLE}, it is closed: its process holds the device's
     * one UiAutomation, which a bot's run, another tool or {@code uiautomator dump} then could not get while Studio
     * stayed open (2026-11-01).
     */
    private static final class TreeLease {
        private static final Duration IDLE = Duration.ofSeconds(30);
        private static final ScheduledExecutorService CLOSER = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().daemon().name("tree-reader-idle").factory());

        private TreeReader reader;
        private Emulator of;
        private long readAt;

        /** {@code app}: only the focused app's windows; else the whole tree, Android's own dialogs and all. */
        synchronized Optional<UiTree> read(Emulator emu, boolean app) {
            if (reader == null || !of.isPresent()) {
                if (reader != null) reader.close();
                reader = TreeReaders.open(emu.device());
                of = emu;
            }
            long now = System.nanoTime();
            readAt = now;
            CLOSER.schedule(() -> closeIfIdleSince(now), IDLE.toMillis(), TimeUnit.MILLISECONDS);
            if (!app) return reader.read();
            Emulator through = of;
            try (ExecutorService both = Executors.newVirtualThreadPerTaskExecutor()) {
                Future<Optional<String>> focused = both.submit(() -> through.device().focusedPackage());
                Optional<UiTree> tree = reader.read();
                Optional<String> focusedApp = focused.get();
                return tree.map(read -> focusedApp.map(read::app).orElse(read));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            } catch (ExecutionException e) {
                return Optional.empty();
            }
        }

        /** Closes the reader now; the next read opens one again. */
        synchronized void release() {
            if (reader != null) reader.close();
            reader = null;
        }

        /** Closes the reader when no read came after the one at {@code since}; the next read opens one again. */
        private synchronized void closeIfIdleSince(long since) {
            if (readAt != since || reader == null) return;
            reader.close();
            reader = null;
        }
    }

    /**
     * One instance's connection, whichever source asks: opened by the first that needs it, and closed before another
     * takes its place once it has dropped. A healthy one is asked for outside the lock, so its sources wait on each
     * other only while it is opened.
     */
    static final class Connection {
        private volatile Emulator live;

        /** The emulator last reached, which may have dropped since; null when none was, or it went down. */
        Emulator last() {
            return live;
        }

        /** Closes the connection when it is to another address than {@code endpoint}, where the instance is now. */
        synchronized void only(String endpoint) {
            Emulator had = live;
            if (had == null || had.instance().endpoint().equals(endpoint)) return;
            live = null;
            had.disconnect();
        }

        /** The emulator, reached again by {@code opens} (null: it cannot be) when none is or it dropped. */
        Emulator reach(Supplier<Emulator> opens) {
            Emulator had = live;
            if (had != null && had.isPresent()) return had;
            synchronized (this) {
                // Another source may have reached it while this one waited, or it was only slow to answer: closing it
                // would fail what others read through it.
                if (live != null && live.isPresent()) return live;
                if (live != null) live.disconnect();
                live = null;
                live = opens.get();
                return live;
            }
        }
    }

    /**
     * The emulator, connected now when it runs; null when it is down. Never launches one: {@link EmulatorSize#holdAt}
     * runs on tool calls that only ask where the look tools read, which a launch would answer wrongly.
     */
    Emulator reachedIfUp() {
        if (!reached) {
            // What answers at the kept connection's address may be another instance started since.
            Optional<EmulatorRef> ref = findRef(RECENT).filter(EmulatorRef::running);
            if (ref.isEmpty()) return null;
            connection().only(ref.get().endpoint());
        }
        Emulator emu = connection().reach(this::open);
        if (emu != null) reached = true;
        return emu;
    }

    /** A new connection to the instance; null when it is down or does not take one. */
    private Emulator open() {
        Optional<EmulatorRef> ref = findRef(RECENT);
        if (ref.isEmpty() || !ref.get().running()) return null;
        try {
            return ref.get().connect();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * The live emulator, or {@code null} while it isn't reachable yet. Reuses a healthy connection; otherwise looks the
     * instance up, connects if it's running, or dispatches a one-time launch if it isn't.
     */
    private Emulator resolve() {
        Emulator emu = reachedIfUp();
        if (emu == null && !launchDispatched && findRef(RECENT).filter(ref -> !ref.running()).isPresent()) {
            dispatchLaunch();
        }
        return emu;
    }

    /**
     * Launches the instance when a fresh scan still finds it down; once, whichever capture thread gets here first. A
     * scan a second old can miss an instance that has just come up, and a second launch of it is not harmless on every
     * product.
     */
    private synchronized void dispatchLaunch() {
        if (launchDispatched) return;
        Optional<EmulatorRef> now = findRef(Duration.ZERO);
        if (now.isPresent() && !now.get().running()) {
            launchDispatched = true;
            now.get().launch();
        }
    }

    /**
     * The discovered instance this source names, or empty: by its reference first — a phone's serial, which a
     * picker writes since 2026-10-19 — then by name, which a phone that was saved before still matches. From a scan
     * at most {@code maxAge} old ({@link Platforms#recent}): a capture loop waiting on a booting emulator asks several
     * times a second, and each scan runs every product's tools.
     */
    private Optional<EmulatorRef> findRef(Duration maxAge) {
        if (instanceName.isEmpty()) {
            return Optional.empty();
        }
        List<EmulatorInstance> all = Platforms.recent(maxAge);
        return all.stream().filter(instance -> instanceName.equals(instance.reference())).findFirst()
                .or(() -> all.stream().filter(instance -> instanceName.equals(instance.name())).findFirst())
                .map(EmulatorRef::new);
    }

    @Override
    public String toString() {
        return "EmulatorSource[" + instanceName + "]";
    }
}
