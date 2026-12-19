// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.sdk.api.geometry.Rect;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Optional;

/** The pictures a run's status carries: a still of the frame made small, a part of it cut at full size, as PNG. */
final class Stills {

    private Stills() {}

    /** {@code frame} made {@code width} pixels wide, its ratio kept; a frame no wider is kept as it is. */
    static BufferedImage scaled(BufferedImage frame, int width) {
        if (frame.getWidth() <= width) return frame;
        int height = Math.max(1, Math.round(frame.getHeight() * (float) width / frame.getWidth()));
        BufferedImage small = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = small.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(frame, 0, 0, width, height, null);
        } finally {
            g.dispose();
        }
        return small;
    }

    /** {@code place} of {@code frame}, clipped to it; empty when nothing of it lies on the frame. */
    static Optional<BufferedImage> cut(BufferedImage frame, Rect place) {
        int x = Math.max(0, place.x());
        int y = Math.max(0, place.y());
        int right = Math.min(frame.getWidth(), place.x() + place.width());
        int bottom = Math.min(frame.getHeight(), place.y() + place.height());
        if (right <= x || bottom <= y) return Optional.empty();
        return Optional.of(frame.getSubimage(x, y, right - x, bottom - y));
    }

    /** {@code image} as PNG bytes; empty when it does not encode. */
    static Optional<byte[]> png(BufferedImage image) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            return ImageIO.write(image, "png", out) ? Optional.of(out.toByteArray()) : Optional.empty();
        } catch (IOException unwritten) {
            return Optional.empty();
        }
    }
}
