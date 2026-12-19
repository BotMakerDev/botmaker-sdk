// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.run;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

/**
 * Paints a run's marks on a picture of it, as the desktop overlay ({@link SdkRunOverlay}) draws them, in its colours:
 * what a recorded video with its boxes shows (2026-12-15). Strokes and labels grow with the picture, so a phone's
 * 1080×1920 frame reads as well as a small window's.
 */
public final class MarkPainter {

    private static final Color FOUND = new Color(0x3f, 0xb9, 0x50);
    private static final Color FOUND_LABEL = new Color(31, 111, 46, 217);
    private static final Color CLICK = new Color(0xf0, 0x88, 0x3e);
    private static final Color READ = new Color(0x58, 0xa6, 0xff);

    private MarkPainter() {
    }

    /** Paints {@code boxes}, in the picture's pixels, on a picture {@code width}×{@code height} pixels. */
    public static void paint(Graphics2D on, List<RunBoxes.Box> boxes, int width, int height) {
        if (boxes.isEmpty()) return;
        Graphics2D g = (Graphics2D) on.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            float unit = Math.max(1f, Math.min(width, height) / 360f);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.round(11 * unit)));
            Composite opaque = g.getComposite();
            for (RunBoxes.Box box : boxes) {
                g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,
                        (float) Math.clamp(box.opacity(), 0, 1)));
                mark(g, box, unit);
                g.setComposite(opaque);
            }
        } finally {
            g.dispose();
        }
    }

    private static void mark(Graphics2D g, RunBoxes.Box box, float unit) {
        switch (box.kind()) {
            case FOUND -> {
                g.setColor(FOUND);
                g.setStroke(new BasicStroke(3 * unit));
                g.draw(new Rectangle2D.Double(box.x(), box.y(), box.width(), box.height()));
                label(g, box, unit);
            }
            case CLICK -> {
                double r = 9 * unit;
                Ellipse2D dot = new Ellipse2D.Double(box.x() - r, box.y() - r, 2 * r, 2 * r);
                g.setColor(new Color(CLICK.getRed(), CLICK.getGreen(), CLICK.getBlue(), 153));
                g.fill(dot);
                g.setColor(CLICK);
                g.setStroke(new BasicStroke(2 * unit));
                g.draw(dot);
            }
            case READ -> {
                g.setColor(READ);
                g.setStroke(new BasicStroke(2 * unit, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10,
                        new float[]{6 * unit, 4 * unit}, 0));
                g.draw(new Rectangle2D.Double(box.x(), box.y(), box.width(), box.height()));
            }
            case SWIPE -> {
                g.setColor(CLICK);
                g.setStroke(new BasicStroke(3 * unit, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(box.x(), box.y(), box.x() + box.width(), box.y() + box.height()));
            }
        }
    }

    /** The found picture's label inside the box's top-left corner: above it could be off the top of the picture. */
    private static void label(Graphics2D g, RunBoxes.Box box, float unit) {
        if (box.label() == null || box.label().isBlank()) return;
        FontMetrics metrics = g.getFontMetrics();
        double pad = 3 * unit;
        double w = metrics.stringWidth(box.label()) + 2 * pad;
        double h = metrics.getHeight();
        Stroke kept = g.getStroke();
        g.setColor(FOUND_LABEL);
        g.fill(new Rectangle2D.Double(box.x(), box.y(), w, h));
        g.setColor(Color.WHITE);
        g.drawString(box.label(), (float) (box.x() + pad), (float) (box.y() + metrics.getAscent()));
        g.setStroke(kept);
    }
}
