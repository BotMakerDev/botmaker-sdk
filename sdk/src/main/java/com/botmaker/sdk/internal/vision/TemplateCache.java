// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.botmaker.shared.opencv.OpenCvNative;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.MatOfByte;
import org.opencv.imgcodecs.Imgcodecs;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Pictures decoded once: each file's pixels are kept by its place and its modified time and size, so a template
 * opened again (the assistant's look builds every picture anew on each call) is a copy of memory, not a read and
 * a PNG decode. A file that changed on disk is read again; one on the classpath is read once per class loader. The least recently used are dropped past {@value #MAX_BYTES} bytes.
 *
 * <p>Each caller gets its own copy and releases it; the kept pixels are released only here, so an evicted
 * picture never pulls the pixels from under a template still matching with them.
 */
public final class TemplateCache {

    static final long MAX_BYTES = 64L << 20;

    /**
     * What a kept picture was decoded from: a file's modified time, size and identity (a picture replaced by a
     * new file within the same tick at the same size is still told apart), or nothing for the classpath.
     */
    private record Stamp(long modified, long size, Object fileKey) {
        static final Stamp CLASSPATH = new Stamp(-1, -1, null);
    }

    /**
     * Where a picture is read from and what is there now: two are equal only while the file is unchanged. Its stamp is
     * null when the file could not be asked, and then nothing read from it is kept.
     */
    record Source(String at, Stamp stamp) {
        boolean onDisk() {
            return stamp != Stamp.CLASSPATH;
        }

        boolean stamped() {
            return stamp != null;
        }
    }

    private record Kept(Mat mat, Stamp stamp) {
        long bytes() {
            return mat.total() * mat.elemSize();
        }
    }

    private static final LinkedHashMap<String, Kept> KEPT = new LinkedHashMap<>(64, 0.75f, true);
    private static long bytes;

    static {
        OpenCvNative.ensureLoaded();
    }

    private TemplateCache() {
    }

    /**
     * The picture at {@code path} (as {@link TemplateSource} finds it, relative to the working directory),
     * decoded with its alpha channel; the caller owns the copy and releases it.
     *
     * @throws RuntimeException naming every place looked at when there is no such picture or it is no image
     */
    public static Mat load(String path) {
        return load(path, Path.of("").toAbsolutePath(), contextLoader());
    }

    static Mat load(String path, Path workingDirectory, ClassLoader loader) {
        Source source = source(path, workingDirectory, loader);
        synchronized (KEPT) {
            Kept kept = KEPT.get(source.at());
            if (kept != null && kept.stamp().equals(source.stamp())) return kept.mat().clone();
        }
        Mat decoded = decode(path, workingDirectory, loader);
        if (source.stamped()) keep(source.at(), decoded, source.stamp());
        return decoded;
    }

    /** What {@link #load(String)} would read for {@code path} now. */
    static Source source(String path) {
        return source(path, Path.of("").toAbsolutePath(), contextLoader());
    }

    private static Source source(String path, Path workingDirectory, ClassLoader loader) {
        Path file = TemplateSource.file(path, workingDirectory).orElse(null);
        // Per class loader: Studio's warm JVM loads a rebuilt bot through a new one.
        if (file == null) return new Source("classpath:" + System.identityHashCode(loader) + ":" + path, Stamp.CLASSPATH);
        try {
            BasicFileAttributes seen = Files.readAttributes(file, BasicFileAttributes.class);
            return new Source(file.toString(),
                    new Stamp(seen.lastModifiedTime().toMillis(), seen.size(), seen.fileKey()));
        } catch (IOException e) {
            return new Source(file.toString(), null);
        }
    }

    /**
     * Keeps a copy of {@code decoded} under {@code key}, unless a caller that missed at the same time kept the same
     * file first: the matcher's pool asks for many pictures at once, and each first ask decodes. The decode is paid
     * twice then, never the keep.
     */
    private static void keep(String key, Mat decoded, Stamp stamp) {
        synchronized (KEPT) {
            Kept there = KEPT.get(key);
            if (there != null && there.stamp().equals(stamp)) return;
            Kept kept = new Kept(decoded.clone(), stamp);
            Kept old = KEPT.put(key, kept);
            if (old != null) {
                bytes -= old.bytes();
                old.mat().release();
            }
            bytes += kept.bytes();
            Iterator<Map.Entry<String, Kept>> eldest = KEPT.entrySet().iterator();
            while (bytes > MAX_BYTES && KEPT.size() > 1 && eldest.hasNext()) {
                Kept dropped = eldest.next().getValue();
                eldest.remove();
                bytes -= dropped.bytes();
                dropped.mat().release();
            }
        }
    }

    private static Mat decode(String path, Path workingDirectory, ClassLoader loader) {
        List<String> tried = new ArrayList<>();
        TemplateSource.Found found = TemplateSource.read(path, workingDirectory, loader, tried).orElseThrow(() ->
                new RuntimeException("Failed to load image template \"" + path + "\". Looked in: "
                        + String.join("; ", tried) + " (working directory " + workingDirectory + ")"));
        // IMREAD_UNCHANGED keeps a transparent PNG's alpha channel (4-channel BGRA) so the matcher can
        // use it as a mask (ignoring transparent pixels); opaque PNGs still load as 3-channel BGR.
        MatOfByte encoded = new MatOfByte(found.bytes());
        Mat mat;
        try {
            mat = Imgcodecs.imdecode(encoded, Imgcodecs.IMREAD_UNCHANGED);
        } finally {
            encoded.release();                      // native memory; the decoded Mat is a copy
        }
        if (mat.empty()) {
            throw new RuntimeException("Failed to load image template \"" + path + "\": "
                    + found.where() + " is not an image OpenCV can decode");
        }
        // A PNG of 16 bits a channel keeps them, and a frame has 8: the matcher compares only two of one depth.
        if (mat.depth() == CvType.CV_16U) mat.convertTo(mat, CvType.CV_8U, 255.0 / 65535);
        return masked(path, mat, workingDirectory, loader);
    }

    /**
     * {@code mat} with the mask saved beside {@code path} as its alpha ({@link ShotMask}), so the matcher compares only
     * what the mask keeps; {@code mat} as it is when there is none or it does not decode. The mask is written with its
     * shot, so the shot's stamp covers both.
     */
    private static Mat masked(String path, Mat mat, Path workingDirectory, ClassLoader loader) {
        if (ShotMask.isMask(path)) return mat;
        Optional<TemplateSource.Found> found = TemplateSource.read(ShotMask.maskOf(path), workingDirectory, loader,
                new ArrayList<>());
        if (found.isEmpty()) return mat;
        MatOfByte encoded = new MatOfByte(found.get().bytes());
        Mat mask = Imgcodecs.imdecode(encoded, Imgcodecs.IMREAD_GRAYSCALE);
        encoded.release();
        try {
            // a mask that keeps almost nothing would match anywhere: the shot is matched whole instead
            if (mask.empty() || Core.countNonZero(mask) < ShotMask.LEAST_KEPT * mask.total()) return mat;
            Mat merged = ShotMask.withMask(mat, mask);
            if (merged != mat) mat.release();
            return merged;
        } finally {
            mask.release();
        }
    }

    /** {@code mat}'s pixels, one, three or four channels as decoded (grey, BGR, BGRA), as ARGB. */
    public static BufferedImage image(Mat mat) {
        int channels = mat.channels();
        byte[] data = new byte[(int) mat.total() * channels];
        mat.get(0, 0, data);
        BufferedImage image = new BufferedImage(mat.cols(), mat.rows(), BufferedImage.TYPE_INT_ARGB);
        for (int i = 0, p = 0; p < mat.total(); p++, i += channels) {
            int b = data[i] & 0xFF;
            int g = channels == 1 ? b : data[i + 1] & 0xFF;
            int r = channels == 1 ? b : data[i + 2] & 0xFF;
            int a = channels == 4 ? data[i + 3] & 0xFF : 0xFF;
            image.setRGB(p % mat.cols(), p / mat.cols(), a << 24 | r << 16 | g << 8 | b);
        }
        return image;
    }

    private static ClassLoader contextLoader() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        return loader != null ? loader : TemplateCache.class.getClassLoader();
    }
}
