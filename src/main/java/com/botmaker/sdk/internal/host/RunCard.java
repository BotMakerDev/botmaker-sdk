// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.host;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * How the run goes, as its user sees it ({@link RunHost#status}): a headline, the goals met of all, a few named facts,
 * a few stills and whether it waits on its user. The host cuts long words; a picture it would drop is dropped here
 * already ({@link #MAX_PICTURE_BYTES}), so the run can tell a cut that did not fit and send a still instead.
 */
public record RunCard(String headline, int done, int total, List<Fact> facts, List<Picture> pictures,
                      boolean waiting) {

    /** At most this many facts; one more is dropped. */
    public static final int MAX_FACTS = 6;
    /** At most this many pictures; one more is dropped. */
    public static final int MAX_PICTURES = 6;
    /** A picture over this many bytes is dropped: the host's limit. */
    public static final int MAX_PICTURE_BYTES = 512 * 1024;

    /** A named value the card shows: the screen, the place. */
    public record Fact(String name, String value) {
        public Fact {
            Objects.requireNonNull(name, "name");
            value = value == null ? "" : value;
        }
    }

    /** A still, PNG or JPEG bytes, and what it shows; equal by its bytes. */
    public record Picture(byte[] bytes, String caption) {
        public Picture {
            Objects.requireNonNull(bytes, "bytes");
            caption = caption == null ? "" : caption;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Picture picture && Arrays.equals(bytes, picture.bytes)
                    && caption.equals(picture.caption);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(bytes) + caption.hashCode();
        }

        @Override
        public String toString() {
            return "Picture[" + bytes.length + " bytes, " + caption + "]";
        }
    }

    public RunCard {
        if (headline == null || headline.isBlank()) throw new IllegalArgumentException("A run card needs a headline");
        facts = List.copyOf(facts);
        pictures = List.copyOf(pictures);
    }

    /** A card saying {@code headline}, nothing else. */
    public static RunCard of(String headline) {
        return new RunCard(headline.strip(), 0, 0, List.of(), List.of(), false);
    }

    /** A copy with {@code done} of {@code total}; none when {@code total} is not positive. */
    public RunCard progress(int done, int total) {
        if (total <= 0) return new RunCard(headline, 0, 0, facts, pictures, waiting);
        return new RunCard(headline, Math.clamp(done, 0, total), total, facts, pictures, waiting);
    }

    /** A copy with one more fact, unless it has {@value #MAX_FACTS}. */
    public RunCard fact(String name, String value) {
        if (facts.size() >= MAX_FACTS) return this;
        return new RunCard(headline, done, total, added(facts, new Fact(name, value)), pictures, waiting);
    }

    /** {@link #picture(byte[], String)} with no caption. */
    public RunCard picture(byte[] image) {
        return picture(image, "");
    }

    /** A copy with one more still, unless it has {@value #MAX_PICTURES} or the still is over the host's limit. */
    public RunCard picture(byte[] image, String caption) {
        if (image == null || image.length == 0) throw new IllegalArgumentException("A run card picture is empty");
        if (pictures.size() >= MAX_PICTURES || image.length > MAX_PICTURE_BYTES) return this;
        return new RunCard(headline, done, total, facts, added(pictures, new Picture(image.clone(), caption)),
                waiting);
    }

    /** A copy that waits on its user. */
    public RunCard waitsOnYou() {
        return new RunCard(headline, done, total, facts, pictures, true);
    }

    /** Whether it waits on its user. */
    public boolean isWaiting() {
        return waiting;
    }

    private static <T> List<T> added(List<T> list, T one) {
        List<T> more = new ArrayList<>(list);
        more.add(one);
        return more;
    }
}
