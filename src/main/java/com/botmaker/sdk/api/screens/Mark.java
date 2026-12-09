// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;
import com.botmaker.sdk.api.vision.ImageTemplate;

/**
 * A sign on a {@link Screen} that tells it and is never pressed: its title, a frame, words, an app's element. A field
 * of its screen beside its inputs and readouts, {@code public final Mark title = Mark.of(Pictures.SHOP_TITLE);}
 * (2026-11-02).
 *
 * <p>The game shows a screen when every part of it that tells it shows and none it is told apart by does: its marks,
 * and its inputs and readouts that are {@code .marking()} or {@code .absent()}. A part may be shared with other
 * screens, a window's frame with each of its tabs, as long as the set is the screen's own; one screen whose set holds
 * another's is told apart by a part {@link #isAbsent} from it.
 *
 * <p>It holds one {@link Finder} (2026-11-30); {@link #picture}, {@link #caption} and {@link #element} are views of it
 * that answer null for what it is not found by.
 *
 * @param by       how it is found
 * @param isAbsent whether it never shows while the game shows its screen, telling it apart from one alike
 */
public record Mark(Finder by, boolean isAbsent) implements ScreenPart {

    public Mark {
        if (by == null) throw new IllegalArgumentException("A mark needs a way to be found");
    }

    /** {@code picture}, showing while the game shows the screen: {@code Mark.of(Pictures.SHOP_TITLE)}. */
    public static Mark of(ImageTemplate picture) {
        if (picture == null) throw new IllegalArgumentException("A mark of a picture needs the picture");
        return new Mark(new Finder.Picture(picture), false);
    }

    /** {@code caption}'s words, read in their area while the game shows the screen. */
    public static Mark of(Caption caption) {
        if (caption == null) throw new IllegalArgumentException("A mark of words needs the caption");
        if (caption.isSaying()) {
            throw new IllegalArgumentException("Words saying a parameter change from run to run: they tell no screen");
        }
        return new Mark(new Finder.Words(caption), false);
    }

    /** {@code element}, in the app's tree while it shows the screen. */
    public static Mark of(Element element) {
        if (element == null) throw new IllegalArgumentException("A mark of an element needs the element");
        return new Mark(new Finder.Query(element), false);
    }

    /** {@code finder}, whichever way it finds. */
    public static Mark of(Finder finder) {
        return new Mark(finder, false);
    }

    /** This mark, telling its screen apart from one alike by never showing on it. */
    @Link
    public Mark absent() {
        return new Mark(by, true);
    }

    /** Whether it tells its screen by showing: every mark that is not {@link #absent}. */
    public boolean isMarking() {
        return !isAbsent;
    }

    /** The picture that shows, looked for near where it was cut; null for words or an element. */
    public ImageTemplate picture() {
        return by instanceof Finder.Picture(ImageTemplate picture) ? picture : null;
    }

    /** The words read in their area; null for a picture or an element. */
    public Caption caption() {
        return by instanceof Finder.Words(Caption caption) ? caption : null;
    }

    /** The element the app's tree holds; null for a picture or words. */
    public Element element() {
        return by instanceof Finder.Query(Element element) ? element : null;
    }

    /** What a window or a tool calls it: {@code shop_title}, {@code "Shop"} or {@code element "Battery"}, then {@code , absent}. */
    public String label() {
        String what = switch (by) {
            case Finder.Picture(ImageTemplate picture) -> picture.id();
            case Finder.Words(Caption caption) -> caption.said();
            case Finder.Query(Element element) -> "element " + element.shown();
            default -> "?";
        };
        return what + (isAbsent ? ", absent" : "");
    }
}
