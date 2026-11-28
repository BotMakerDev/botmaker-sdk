// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

/**
 * Where a part of a {@link Screen} sits in the content of one of its {@link Scrolling} areas (2026-11-28): {@code
 * Button.of(Pictures.ABOUT_PHONE).in(Inside.of(list, 0.5, 2.7))}, the centre of About phone half the list's box
 * across and 2.7 boxes down its whole content.
 *
 * <p>The numbers are in the area's own box, never pixels, so a place holds at any density. A walk scrolls the area by
 * the difference between where its view is and this place, then presses the part once its finder shows it. A tool
 * writes them from where the part's picture matches on the area's stitched content; nobody types them.
 *
 * @param area   the screen's {@link Scrolling} field the part is in, declared above it
 * @param across how many of the box's widths the part's centre is from the content's left edge; zero or more
 * @param down   how many of the box's heights the part's centre is from the content's top edge; zero or more
 */
public record Inside(Input area, double across, double down) {

    public Inside {
        if (area == null) throw new IllegalArgumentException("A part is inside one of its screen's areas: name it");
        if (!(across >= 0) || !(down >= 0) || !Double.isFinite(across) || !Double.isFinite(down)) {
            throw new IllegalArgumentException("A place in an area's content is zero or more each way, not " + across
                    + ", " + down);
        }
    }

    /** The place {@code across, down} boxes into {@code area}'s content, one of the screen's {@link Scrolling} fields. */
    public static Inside of(Input area, double across, double down) {
        return new Inside(area, across, down);
    }
}
