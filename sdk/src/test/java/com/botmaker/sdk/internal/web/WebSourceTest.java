// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.web;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

/** The run's website, its browser never started. */
class WebSourceTest {

    private static final long MOST_MS = 5_000;

    /** A website closed while the run asks for another one: both end. */
    @Test
    void aSourceClosesWhileAnotherWebsiteIsAskedFor() throws InterruptedException {
        WebSource first = WebSource.over("https://one.example/");
        CountDownLatch held = new CountDownLatch(1);
        Thread other = Thread.ofPlatform().daemon().unstarted(() -> WebSource.over("https://two.example/"));
        Thread closing = Thread.ofPlatform().daemon().start(() -> {
            synchronized (first) {
                held.countDown();
                // Closed only once the other one waits for this source.
                while (other.getState() != Thread.State.BLOCKED) Thread.onSpinWait();
                first.close();
            }
        });
        held.await();
        other.start();

        closing.join(MOST_MS);
        other.join(MOST_MS);

        assertFalse(closing.isAlive(), "the close ends");
        assertFalse(other.isAlive(), "the other website is given");
        WebSource second = WebSource.over("https://two.example/");
        assertNotSame(first, second);
        assertSame(second, WebSource.over("https://two.example/"), "the one made is kept");
        second.close();
    }
}
