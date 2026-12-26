// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.Pills;
import com.botmaker.plugin.toolkit.Modals;
import com.botmaker.plugin.toolkit.Slots;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.plugin.screen.CaptureLabels;
import com.botmaker.sdk.plugin.source.SourcePicker;
import com.botmaker.sdk.plugin.exprs.ValueExprs;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;

import java.awt.Rectangle;
import java.util.List;

/**
 * The editor for a {@code CaptureSource} — what a bot reads pixels from — in a slot and a Parameters row: a
 * pill naming the source that opens the Choose capture source window ({@code SourcePicker}), its Automatic tab
 * included, since {@code CaptureSource.automatic()} is a value like any other.
 *
 * <p>Values in, values out: the host writes {@code window("G").region(r)} through {@code CaptureTypes}. A value
 * the host could not read (a variable, {@code Sdk.captureSource}) is shown as written and replaced only by a
 * pick.
 */
public final class CaptureSourceEditors {

    private CaptureSourceEditors() {}

    public static Node source(ValueContext ctx) {
        CaptureSource current = ctx.value(CaptureSource.class).orElse(null);
        MenuButton pill = Pills.bare(current != null
                ? SourcePicker.label(ctx.services(), current) : Slots.sourceOr(ctx, "Choose…"));
        Pills.onOpen(pill, () -> List.of(Pills.item("Choose a capture source…", () ->
                new SourcePicker(ctx.services(), Modals.owner(ctx.services()))
                        .preselect(ctx.value(CaptureSource.class).orElse(null))
                        .showAndWait()
                        .ifPresent(selection -> pick(ctx, pill, valueOf(selection))))));
        return pill;
    }

    /** Writes the source picked; the pill keeps the one the bot holds when the host refuses it. */
    static void pick(ValueContext ctx, MenuButton pill, CaptureSource picked) {
        if (ctx.set(ValueExprs.captureSource(picked)).isPresent()) return;
        pill.setText(SourcePicker.label(ctx.services(), picked));
    }

    /** The source's name beside a declared choice, or {@code null} for the plain label. */
    public static Node preview(ValueContext ctx) {
        return ctx.value(CaptureSource.class).map(source -> (Node) new Label(label(source))).orElse(null);
    }

    /** What a pick writes: the source, or the source narrowed to the rectangle. */
    public static CaptureSource valueOf(SourcePicker.Selection selection) {
        SourcePicker.Selection.Concrete concrete = (SourcePicker.Selection.Concrete) selection;
        Rectangle r = concrete.region();
        return r == null ? concrete.target() : concrete.target().region(new Rect(r.x, r.y, r.width, r.height));
    }

    /** The pill's words, {@link CaptureLabels#shortLabel}: the project default and a region included. */
    public static String label(CaptureSource source) {
        return CaptureLabels.shortLabel(source);
    }
}
