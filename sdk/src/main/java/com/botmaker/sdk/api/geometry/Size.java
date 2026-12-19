// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.geometry;



/**
 * A width and height in pixels.
 *
 * <p><b>Integers, deliberately.</b> Every {@code Size} in this API is a pixel extent — a capture
 * resolution, a template's dimensions, a region's span — and there is no producer of a fractional one:
 * the previous {@code double} fields were a vestige of the OpenCV type this class was copied from, and
 * every consumer cast them straight back to {@code int}, {@link #toString()} included.
 *
 * <p><b>Curated for the palette</b> (see the SDK plugin's {@code SdkPalette}): everything is offered, as for {@link Point} and
 * {@link Rect} and for the same reason — nothing here is a second spelling of anything else.
 *
 * @param width  pixels across
 * @param height pixels down
 */
// The generated Activities declares one per size variable, rebuilt from the two stored numbers.
public record Size(int width, int height) {

    /** {@code 0 × 0} — what a value-typed variable defaults to before it is set. */
    public Size() {
        this(0, 0);
    }

    /** {@code width × height}. {@code long} because two screen dimensions can exceed an {@code int}. */
    public long area() {
        return (long) width * height;
    }

    /** Whether either dimension is zero or negative, so the size encloses nothing. */
    public boolean empty() {
        return width <= 0 || height <= 0;
    }

    @Override
    public String toString() {
        return width + "x" + height;
    }
}
