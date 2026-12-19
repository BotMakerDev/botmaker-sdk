// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.shared.opencv.OpenCvNative;
import com.botmaker.shared.opencv.OpencvManager;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;

import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

/**
 * DINOv2-small run by ONNX Runtime (spec {@code 2026-12-08-relit-shade-design.md}): an image's vector and its patch
 * vectors, each L2-normalised, which still agree where the game re-lights a screen and colour no longer does. OpenCV
 * 4.9's DNN refuses the model's dynamic shapes and its int8 operators (2026-12-08), so ONNX Runtime runs it.
 *
 * <p>The preprocessing is the probe's ({@code reference.py}): the image resized by area to the size asked, RGB, scaled
 * to {@code [0, 1]}, then ImageNet's mean and deviation per channel, NCHW. A size is a multiple of {@link #PATCH}; each
 * patch is that square of the resized image. One session runs one image at a time: {@link #tokens} is synchronized.
 */
public final class Features implements Patches, AutoCloseable {

    /** The side of one patch, in pixels of the resized image. */
    public static final int PATCH = 14;

    private static final float[] MEAN = {0.485f, 0.456f, 0.406f};
    private static final float[] STD = {0.229f, 0.224f, 0.225f};
    private static final String INPUT = "pixel_values";
    private static final String OUTPUT = "last_hidden_state";

    private final OrtEnvironment environment;
    private final OrtSession.SessionOptions options;
    private final OrtSession session;

    private Features(OrtEnvironment environment, OrtSession.SessionOptions options, OrtSession session) {
        this.environment = environment;
        this.options = options;
        this.session = session;
    }

    /** The image's vector and its patches', in rows of {@code columns}: {@code patches[row * columns + col]}. */
    public record Tokens(int columns, int rows, float[] image, float[][] patches) {

        public float[] patch(int column, int row) {
            return patches[row * columns + column];
        }
    }

    /** The model at {@code model}, or empty when it cannot be read or run, said once on the run's log. */
    public static Optional<Features> load(Path model) {
        return load(model, false);
    }

    /**
     * The model at {@code model} on the GPU through ONNX Runtime's WebGPU provider ({@link GpuRuntime}), or empty,
     * the refusal remembered, when it cannot run there.
     */
    static Optional<Features> loadOnGpu(Path model) {
        return load(model, true);
    }

    private static Optional<Features> load(Path model, boolean gpu) {
        if (!Files.isRegularFile(model)) return Optional.empty();
        OrtSession.SessionOptions options = null;
        OrtSession session = null;
        try {
            OpenCvNative.ensureLoaded();
            OrtEnvironment environment = OrtEnvironment.getEnvironment();
            options = new OrtSession.SessionOptions();
            options.setIntraOpNumThreads(threads(Runtime.getRuntime().availableProcessors()));
            options.setInterOpNumThreads(1);
            if (gpu) options.addWebGPU(Map.of());
            session = environment.createSession(model.toString(), options);
            Features features = new Features(environment, options, session);
            features.tokens(new BufferedImage(PATCH, PATCH, BufferedImage.TYPE_INT_RGB), PATCH, PATCH);
            return Optional.of(features);
        } catch (OrtException | RuntimeException | LinkageError failed) {
            // A native library that cannot be unpacked fails ORT's static setup: a LinkageError, not an exception.
            try {
                if (session != null) session.close();
            } catch (OrtException ignored) {
                // The session is dropped either way.
            }
            if (options != null) options.close();
            if (gpu) {
                // A library loaded by another classloader is this JVM's, not the machine's: a core that loaded ONNX
                // Runtime before its plugin was reloaded fails so (2026-12-09), and a restart runs the GPU again.
                if (GpuRuntime.loadedElsewhere(failed)) {
                    GpuRuntime.notInThisProcess(String.valueOf(failed.getMessage()));
                } else {
                    GpuRuntime.refused(String.valueOf(failed.getMessage()));
                }
                return Optional.empty();
            }
            Say.warn("The picture recogniser at " + model + " cannot run, so pictures are found by colour only: "
                    + failed.getMessage());
            return Optional.empty();
        }
    }

    /** The threads the model runs on: half the processors, at most 4, at least 1. */
    static int threads(int processors) {
        return Math.max(1, Math.min(4, processors / 2));
    }

    /** {@code image} resized to {@code width} by {@code height}, both multiples of {@link #PATCH}, and run. */
    @Override
    public synchronized Tokens tokens(BufferedImage image, int width, int height) {
        if (width <= 0 || height <= 0 || width % PATCH != 0 || height % PATCH != 0) {
            throw new IllegalArgumentException(width + "×" + height + " is not a multiple of " + PATCH);
        }
        float[] input = normalised(image, width, height);
        try (OnnxTensor tensor = OnnxTensor.createTensor(environment, FloatBuffer.wrap(input),
                new long[]{1, 3, height, width});
             OrtSession.Result result = session.run(Map.of(INPUT, tensor))) {
            OnnxTensor out = (OnnxTensor) result.get(OUTPUT)
                    .orElseThrow(() -> new IllegalStateException("the model has no " + OUTPUT));
            long[] shape = out.getInfo().getShape();
            if (shape.length != 3) throw new IllegalStateException(OUTPUT + " has " + shape.length + " dimensions");
            int count = (int) shape[1];
            int depth = (int) shape[2];
            int columns = width / PATCH;
            int rows = height / PATCH;
            if (count != 1 + columns * rows) {
                throw new IllegalStateException(count + " tokens for " + columns + "×" + rows + " patches");
            }
            float[] all = new float[count * depth];
            out.getFloatBuffer().get(all);
            float[] first = unit(all, 0, depth);
            float[][] patches = new float[count - 1][];
            for (int i = 1; i < count; i++) patches[i - 1] = unit(all, i * depth, depth);
            return new Tokens(columns, rows, first, patches);
        } catch (OrtException failed) {
            throw new IllegalStateException("The picture recogniser failed: " + failed.getMessage(), failed);
        }
    }

    /** The cosine of two vectors already of length 1: their dot product. */
    public static double cosine(float[] a, float[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) sum += a[i] * b[i];
        return sum;
    }

    private static float[] normalised(BufferedImage image, int width, int height) {
        Mat bgr = OpencvManager.bufferedImageToMat(image);
        Mat sized = new Mat();
        try {
            Imgproc.resize(bgr, sized, new Size(width, height), 0, 0, Imgproc.INTER_AREA);
            byte[] pixels = new byte[width * height * 3];
            sized.get(0, 0, pixels);
            int plane = width * height;
            float[] chw = new float[3 * plane];
            for (int i = 0; i < plane; i++) {
                for (int c = 0; c < 3; c++) {
                    float value = (pixels[i * 3 + 2 - c] & 0xff) / 255f;
                    chw[c * plane + i] = (value - MEAN[c]) / STD[c];
                }
            }
            return chw;
        } finally {
            bgr.release();
            sized.release();
        }
    }

    private static float[] unit(float[] all, int from, int length) {
        double sum = 0;
        for (int i = 0; i < length; i++) sum += all[from + i] * all[from + i];
        float norm = (float) Math.sqrt(sum);
        float[] vector = new float[length];
        for (int i = 0; i < length; i++) vector[i] = norm == 0 ? 0 : all[from + i] / norm;
        return vector;
    }

    @Override
    public synchronized void close() {
        try {
            session.close();
        } catch (OrtException ignored) {
            // Closing frees native memory; a failure leaves nothing for the run to do.
        }
        options.close();
    }
}
