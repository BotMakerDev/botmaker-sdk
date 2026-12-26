// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.observe;

import com.botmaker.sdk.api.console.Debug;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Registry and dispatcher for {@link BotObserver}s. This is the one piece of static state in the public
 * facade layer — a deliberate exception to the SDK's "stateless dispatcher" style, unavoidable for observing
 * the static vision/interaction facades. It is kept tiny and side-effect-free: the fan-out short-circuits
 * when no observer is registered, so the instrumentation costs nothing on the hot path of a normal bot run.
 *
 * <p>The {@code fire*} methods are called by the SDK's own facades; user code only uses
 * {@link #addObserver}/{@link #removeObserver}.
 */
public final class Bots {

    private static final List<BotObserver> OBSERVERS = new CopyOnWriteArrayList<>();
    /** The observers already told of as failing. */
    private static final Set<BotObserver> FAILED = ConcurrentHashMap.newKeySet();

    private Bots() {}

    /** Registers an observer to receive vision/interaction events. No-op if {@code observer} is null. */
    public static void addObserver(BotObserver observer) {
        if (observer != null) OBSERVERS.add(observer);
    }

    /** Removes a previously-registered observer. */
    public static void removeObserver(BotObserver observer) {
        if (observer == null) return;
        OBSERVERS.remove(observer);
        FAILED.remove(observer);
    }

    /** True if at least one observer is registered — the guard the facades check before building events. */
    public static boolean hasObservers() {
        return !OBSERVERS.isEmpty();
    }

    /** Dispatches a match event to every observer; a misbehaving observer cannot break the bot. */
    public static void fireMatch(MatchEvent event) {
        each(observer -> observer.onMatch(event));
    }

    /** Dispatches a click event to every observer; a misbehaving observer cannot break the bot. */
    public static void fireClick(ClickEvent event) {
        each(observer -> observer.onClick(event));
    }

    /** Tells every observer the game shows the screen {@code constant} of the map, called {@code name}. */
    public static void fireScreen(String constant, String name) {
        each(observer -> observer.onScreen(constant, name));
    }

    /** Dispatches a swipe event to every observer; a misbehaving observer cannot break the bot. */
    public static void fireSwipe(SwipeEvent event) {
        each(observer -> observer.onSwipe(event));
    }

    /** Hands {@code event} to every observer. One that throws is told of once, not at each of a run's many events. */
    private static void each(Consumer<BotObserver> event) {
        for (BotObserver observer : OBSERVERS) {
            try {
                event.accept(observer);
            } catch (RuntimeException failed) {
                if (FAILED.add(observer)) {
                    Debug.error("What watches this run (" + observer.getClass().getName()
                            + ") failed, and may miss some of it: " + failed);
                }
            }
        }
    }
}
