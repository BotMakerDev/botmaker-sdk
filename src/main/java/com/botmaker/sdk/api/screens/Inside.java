// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;
import com.botmaker.sdk.api.vision.ImageTemplate;

/**
 * Where a part of a {@link Screen} sits in the content of one of its {@link Scrolling} areas, held by the area
 * (2026-11-28): {@code list.places(List.of(Inside.of(Elements.ABOUT_PHONE, 0.5, 2.7, 0.96, 0.08)))}, the centre of
 * About phone half the list's box across and 2.7 boxes down its whole content, the row 0.96 of the box wide and 0.08
 * tall.
 *
 * <p>The place names what finds the part, its element or its picture, never the part's field: a field of a screen
 * naming another of the same screen reads it before the screen is built. Every input of the screen found by that
 * finder sits there, a row's button and a readout of its text alike.
 *
 * <p>The numbers are in the area's own box, never pixels, so a place holds at any density. A walk scrolls the area by
 * the difference between where its view is and this place, then presses the part once its finder shows it. A tool
 * writes them from where the part's picture matches on the area's stitched content; nobody types them. The size is
 * what the map draws; a place without one ({@link #of(Element, double, double)}, written before 2026-11-28) is drawn
 * as a mark at its centre.
 *
 * <p>In an area surveyed as views (2026-12-08) the place names its view, {@link #column} and {@link #row}, and its
 * numbers are in that view's box: a walk jumps to the view, then presses the part there.
 *
 * @param element what finds the part in the screen's tree; null for a part found by its picture
 * @param picture what finds the part on a frame; null for a part found by its element
 * @param across  how many of the box's widths the part's centre is from the content's left edge; zero or more
 * @param down    how many of the box's heights the part's centre is from the content's top edge; zero or more
 * @param wide    how many of the box's widths the part is wide; zero when its size is not known
 * @param tall    how many of the box's heights the part is tall; zero when its size is not known
 * @param column  the column of the view it sits in, when its area is surveyed as views (2026-12-08); −1 for a place in
 *                a stitched content
 * @param row     the row of that view; −1 for a place in a stitched content
 */
public record Inside(Element element, ImageTemplate picture, double across, double down, double wide, double tall,
                     int column, int row) {

    public Inside {
        if (column < -1 || row < -1) {
            throw new IllegalArgumentException("A place's view is zero or more each way, not " + column + ", " + row);
        }
        if (column >= 0 && row >= 0 && (across > 1 || down > 1)) {
            throw new IllegalArgumentException("A place in a view is within its box, not " + across + ", " + down);
        }
        if ((element == null) == (picture == null)) {
            throw new IllegalArgumentException("A place names what finds its part: its element or its picture, one");
        }
        if (!(across >= 0) || !(down >= 0) || !Double.isFinite(across) || !Double.isFinite(down)) {
            throw new IllegalArgumentException("A place in an area's content is zero or more each way, not " + across
                    + ", " + down);
        }
        if (!(wide >= 0) || !(tall >= 0) || !Double.isFinite(wide) || !Double.isFinite(tall)) {
            throw new IllegalArgumentException("A part's size in an area is zero or more each way, not " + wide + ", "
                    + tall);
        }
    }

    /** The place {@code across, down} boxes into the content of the part {@code element} finds, size unknown. */
    public static Inside of(Element element, double across, double down) {
        return of(element, across, down, 0, 0);
    }

    /** The place {@code across, down} boxes into the content of the part {@code element} finds, {@code wide, tall}. */
    public static Inside of(Element element, double across, double down, double wide, double tall) {
        if (element == null) throw new IllegalArgumentException("A place names what finds its part");
        return new Inside(element, null, across, down, wide, tall, -1, -1);
    }

    /** The place {@code across, down} boxes into the content of the part {@code picture} finds, size unknown. */
    public static Inside of(ImageTemplate picture, double across, double down) {
        return of(picture, across, down, 0, 0);
    }

    /** The place {@code across, down} boxes into the content of the part {@code picture} finds, {@code wide, tall}. */
    public static Inside of(ImageTemplate picture, double across, double down, double wide, double tall) {
        if (picture == null) throw new IllegalArgumentException("A place names what finds its part");
        return new Inside(null, picture, across, down, wide, tall, -1, -1);
    }

    /** Whether this is the place of a part found by {@code element} or {@code picture}: pictures by their ids. */
    public boolean finds(Element element, ImageTemplate picture) {
        if (this.element != null) return this.element.equals(element);
        return picture != null && this.picture.id().equals(picture.id());
    }

    /** Whether the part's size is known: both {@link #wide} and {@link #tall} above zero. */
    public boolean sized() {
        return wide > 0 && tall > 0;
    }

    /** This place moved to {@code across, down}, its finder and size kept. */
    public Inside at(double across, double down) {
        return new Inside(element, picture, across, down, wide, tall, column, row);
    }

    /** This place, in the view of column {@code n} of its area. */
    @Link
    public Inside column(int n) {
        return new Inside(element, picture, across, down, wide, tall, n, row);
    }

    /** This place, in the view of row {@code n} of its area. */
    @Link
    public Inside row(int n) {
        return new Inside(element, picture, across, down, wide, tall, column, n);
    }

    /** Whether it names its view: its area is surveyed as views, and its numbers are within that view's box. */
    public boolean inView() {
        return column >= 0 && row >= 0;
    }
}
