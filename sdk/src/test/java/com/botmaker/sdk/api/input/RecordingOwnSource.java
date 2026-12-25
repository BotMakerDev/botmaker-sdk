// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.input;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.internal.capture.OwnInput;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * A 200 by 100 source with an input of its own, as an emulator or a website is one, that writes down what reaches it.
 * It has one key, Enter; {@code gestures} is false for a website.
 */
record RecordingOwnSource(boolean gestures,List<String> events) implements CaptureSource, OwnInput {

    static RecordingOwnSource emulator() {
        return new RecordingOwnSource(true, new ArrayList<>());
    }

    static RecordingOwnSource website() {
        return new RecordingOwnSource(false, new ArrayList<>());
    }

    @Override
    public BufferedImage capture() {
        return new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
    }

    @Override
    public Point origin() {
        return new Point(0, 0);
    }

    @Override
    public void click(Point p) {
        events.add("click " + at(p));
    }

    @Override
    public void drag(Point from, Point to, long durationMs) {
        events.add("drag " + at(from) + " " + at(to) + " " + durationMs);
    }

    @Override
    public void scroll(Point at, int notches) {
        events.add("scroll " + at(at) + " " + notches);
    }

    @Override
    public boolean press(Combo combo) {
        if (!combo.keys().equals(List.of(Key.ENTER))) return false;
        events.add("press Enter");
        return true;
    }

    @Override
    public void text(String text) {
        events.add("text " + text);
    }

    @Override
    public String toString() {
        return "the recorder";
    }

    private static String at(Point p) {
        return p.x() + "," + p.y();
    }
}
