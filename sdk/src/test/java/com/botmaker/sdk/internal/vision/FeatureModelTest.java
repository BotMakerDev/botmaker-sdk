// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** No test reaches the network: the downloader is a fake that serves {@link #GOOD}. */
class FeatureModelTest {

    private static final byte[] GOOD = "a model".getBytes(StandardCharsets.UTF_8);
    private static final URI FROM = URI.create("https://example.invalid/model.onnx");

    @TempDir
    Path folder;

    private FeatureModel.Store store(FeatureModel.Downloader downloader) throws Exception {
        Path sample = folder.resolve("sample");
        Files.write(sample, GOOD);
        String sha = FeatureModel.sha256(sample);
        Files.delete(sample);
        return new FeatureModel.Store(folder.resolve("models/model_int8.onnx"), GOOD.length, sha, FROM, downloader);
    }

    @Test
    void aCorruptModelIsRefetchedAndARunWithoutOneUsesColour() throws Exception {
        AtomicInteger downloads = new AtomicInteger();
        FeatureModel.Store store = store((from, to) -> {
            downloads.incrementAndGet();
            Files.write(to, GOOD);
        });
        Files.createDirectories(store.file().getParent());
        Files.write(store.file(), "a model!".getBytes(StandardCharsets.UTF_8));

        assertFalse(store.ready());
        assertTrue(store.features().isEmpty());

        assertTrue(store.fetch().get(5, TimeUnit.SECONDS));
        assertEquals(1, downloads.get());
        assertTrue(store.ready());
        assertFalse(store.fetchFailed());
        assertFalse(Files.exists(store.file().resolveSibling("model_int8.onnx.part")));
    }

    @Test
    void aBadDownloadIsDeletedAndSaid() throws Exception {
        FeatureModel.Store store = store((from, to) -> Files.write(to, "not it!".getBytes(StandardCharsets.UTF_8)));

        assertFalse(store.fetch().get(5, TimeUnit.SECONDS));
        assertTrue(store.fetchFailed());
        assertFalse(store.ready());
        assertFalse(Files.exists(store.file()));
        assertFalse(Files.exists(store.file().resolveSibling("model_int8.onnx.part")));
    }

    @Test
    void twoFetchesAtOnceDownloadOnce() throws Exception {
        AtomicInteger downloads = new AtomicInteger();
        CountDownLatch release = new CountDownLatch(1);
        FeatureModel.Store store = store((from, to) -> {
            downloads.incrementAndGet();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            Files.write(to, GOOD);
        });

        CompletableFuture<Boolean> first = store.fetch();
        CompletableFuture<Boolean> second = store.fetch();
        release.countDown();

        assertSame(first, second);
        assertTrue(first.get(5, TimeUnit.SECONDS));
        assertTrue(store.fetch().get(5, TimeUnit.SECONDS));
        assertEquals(1, downloads.get());
    }

    @Test
    void theModelIsPinnedUnderTheCache() {
        assertTrue(FeatureModel.file().endsWith(Path.of("models/dinov2-small", FeatureModel.REVISION,
                "model_int8.onnx")));
    }
}
