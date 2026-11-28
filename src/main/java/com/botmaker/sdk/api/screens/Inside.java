// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.vision.ImageTemplate;

/**
 * Where a part of a {@link Screen} sits in the content of one of its {@link Scrolling} areas, held by the area
 * (2026-11-28): {@code list.places(List.of(Inside.of(Elements.ABOUT_PHONE, 0.5, 2.7)))}, the centre of About phone
 * half the list's box across and 2.7 boxes down its whole content.
 *
 * <p>The place names what finds the part, its element or its picture, never the part's field: a field of a screen
 * naming another of the same screen reads it before the screen is built. Every input of the screen found by that
 * finder sits there, a row's button and a readout of its text alike.
 *
 * <p>The numbers are in the area's own box, never pixels, so a place holds at any density. A walk scrolls the area by
 * the difference between where its view is and this place, then presses the part once its finder shows it. A tool
 * writes them from where the part's picture matches on the area's stitched content; nobody types them.
 *
 * @param element what finds the part in the screen's tree; null for a part found by its picture
 * @param picture what finds the part on a frame; null for a part found by its element
 * @param across  how many of the box's widths the part's centre is from the content's left edge; zero or more
 * @param down    how many of the box's heights the part's centre is from the content's top edge; zero or more
 */
public record Inside(Element element, ImageTemplate picture, double across, double down) {

    public Inside {
        if ((element == null) == (picture == null)) {
            throw new IllegalArgumentException("A place names what finds its part: its element or its picture, one");
        }
        if (!(across >= 0) || !(down >= 0) || !Double.isFinite(across) || !Double.isFinite(down)) {
            throw new IllegalArgumentException("A place in an area's content is zero or more each way, not " + across
                    + ", " + down);
        }
    }

    /** The place {@code across, down} boxes into the area's content of the part {@code element} finds. */
    public static Inside of(Element element, double across, double down) {
        if (element == null) throw new IllegalArgumentException("A place names what finds its part");
        return new Inside(element, null, across, down);
    }

    /** The place {@code across, down} boxes into the area's content of the part {@code picture} finds. */
    public static Inside of(ImageTemplate picture, double across, double down) {
        if (picture == null) throw new IllegalArgumentException("A place names what finds its part");
        return new Inside(null, picture, across, down);
    }

    /** Whether this is the place of a part found by {@code element} or {@code picture}: pictures by their ids. */
    public boolean finds(Element element, ImageTemplate picture) {
        if (this.element != null) return this.element.equals(element);
        return picture != null && this.picture.id().equals(picture.id());
    }

    /** This place moved to {@code across, down}, its finder kept. */
    public Inside at(double across, double down) {
        return new Inside(element, picture, across, down);
    }
}
