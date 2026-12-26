// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.plugin.toolkit.ManagedHandle;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.emulator.BotReference;
import com.botmaker.sdk.internal.emulator.DeviceLook;
import com.botmaker.sdk.plugin.params.LaunchTargets;
import com.botmaker.session.display.SessionBackends;
import com.botmaker.shared.emulator.reference.ReferenceDevice;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The bot's screen size as the plugin's windows read and write it: {@code @SdkValue(SdkValue.Id.SCREEN)} in
 * {@code Sdk.java} (2026-10-11). The first picture cut sets it; every later one is written with {@code .in(Size)}
 * only when its frame differs; a private display Studio brings up is made at it.
 */
public final class ScreenSize {

    public static final ManagedHandle<Size> SCREEN = ManagedHandle.of(SdkValues.SCREEN);
    private static final ManagedHandle<ReferenceVersion> REFERENCE = ManagedHandle.of(SdkValues.REFERENCE_DEVICE);
    private static final ManagedHandle<Renderer> RENDERER = ManagedHandle.of(SdkValues.RENDERER);

    private ScreenSize() {}

    /** The reference device the bot names ({@code Sdk.referenceDevice()}), {@code NONE} when it names none. On the FX thread. */
    public static ReferenceVersion reference(StudioServices services) {
        return services == null ? BotReference.version()
                : REFERENCE.read(services).orElse(SdkValues.REFERENCE_DEVICE.initial());
    }

    /**
     * The recipe of the reference the bot names, drawn in software whatever its renderer: its screen and look only.
     * What boots or keeps a layer takes {@link #playsOn}, the AVD of the bot's renderer. Empty when it names none. On
     * the FX thread.
     */
    public static Optional<ReferenceDevice> recipe(StudioServices services) {
        return BotReference.recipeOf(reference(services));
    }

    /** The device the bot plays on: its reference drawn by its renderer; empty when it names none. On the FX thread. */
    public static Optional<ReferenceDevice> playsOn(StudioServices services) {
        Renderer renderer = services == null ? BotReference.renderer()
                : RENDERER.read(services).orElse(SdkValues.RENDERER.initial());
        return recipe(services).map(recipe -> recipe.drawnBy(BotReference.gpu(renderer)));
    }

    /**
     * The emulator look of the bot's reference device (2026-12-06), with the emulator apps of its launch targets;
     * empty when it names none, so the tools leave the device's look as it is. On the FX thread.
     */
    public static Optional<DeviceLook.Look> look(StudioServices services) {
        if (services == null) return DeviceLook.current();
        return recipe(services).map(recipe -> DeviceLook.Look.of(recipe, DeviceLook.appsOf(LaunchTargets.all(services))));
    }

    /** The size the bot names, when it names one ({@code 0×0} is none). On the FX thread. */
    public static Optional<Size> read(StudioServices services) {
        return services == null ? Optional.empty() : SCREEN.read(services).filter(size -> !size.empty());
    }

    /** The size a private display for this bot is made at, and whether it is the bot's or the default. */
    public static SessionBackends.DisplaySize display(StudioServices services) {
        return read(services).map(size -> SessionBackends.sizeFor(size.width(), size.height()))
                .orElseGet(() -> SessionBackends.sizeFor(0, 0));
    }

    private static final Ref.Of2<ImageTemplate, Rect, ImageTemplate> AT = ImageTemplate::at;
    private static final Ref.Of2<ImageTemplate, Integer, ImageTemplate> FRAMES = ImageTemplate::frames;
    private static final Ref.Of2<ImageTemplate, Size, ImageTemplate> IN = ImageTemplate::in;

    /**
     * {@code written}, a picture as the bot writes it, cut at {@code cut}: {@code .at(place)} when the box is known,
     * {@code .frames(n)} for several frames, and {@code .in(frame)} when the frame is not the bot's size; its path,
     * tags and other calls stay as written. A bot that names no size yet takes this frame's, so its first picture
     * needs no {@code .in}. On the FX thread, since it may write {@code Sdk.java}.
     */
    public static Expr<ImageTemplate> cut(StudioServices services, Expr<ImageTemplate> written, FrameCut cut) {
        Expr<ImageTemplate> placed = written.setOrRemove(AT, cut.place() == null ? null : Expr.of(cut.place()))
                .setOrRemove(FRAMES, cut.frames() > 1 ? Expr.of(cut.frames()) : null);
        Size frame = cut.frame();
        boolean own = frame == null || frame.empty() || adopt(services, frame).filter(frame::equals).isPresent();
        return placed.setOrRemove(IN, own ? null : Expr.of(frame));
    }

    private static final ManagedSet<ImageTemplate> PICTURES = ManagedSet.of(SdkValues.PICTURES);
    private static final ManagedSet<DigitSet> DIGITS = ManagedSet.of(SdkValues.DIGITS);

    /**
     * What {@link #change} did: the size before, and the constants written by hand, which it could not mark as cut
     * at that size.
     */
    public record Changed(Optional<Size> before, List<String> unmarked) {}

    /**
     * Sets the bot's screen size to {@code size} (the user's call, 2026-11-02: a size is set, not only taken from the
     * first cut). Every picture and digit set cut at the old size is written {@code .in(old)} first, so it still
     * scales from the frame it was cut from. One step: a write refused leaves them all and the size as they were. On
     * the FX thread.
     *
     * @throws IllegalStateException with the host's sentence when nothing was changed
     */
    public static Changed change(StudioServices services, Size size) {
        if (size == null || size.empty()) throw new IllegalArgumentException("a size is a width and a height above 0");
        if (handWritten(services)) {
            throw new IllegalStateException("Sdk.screen() is written by hand, so it is left as you wrote it.");
        }
        Optional<Size> before = read(services);
        List<String> unmarked = new ArrayList<>();
        Optional<String> refused = before.isEmpty() || before.get().equals(size) ? SCREEN.set(services, Expr.of(size))
                : Together.write(services, "Change the screen size", () -> marked(services.pluginValues(), before.get(),
                        unmarked).or(() -> SCREEN.set(services, Expr.of(size))));
        if (refused.isPresent()) throw new IllegalStateException(refused.get());
        return new Changed(before, unmarked);
    }

    /**
     * Every picture and digit set that names no frame written {@code .in(old)}, one written by hand added to
     * {@code unmarked}. The first refusal; empty when none was.
     */
    private static Optional<String> marked(PluginValues values, Size old, List<String> unmarked) {
        for (Member member : PICTURES.members(values)) {
            Optional<ValueContext> ctx = PICTURES.open(values, member);
            Optional<ImageTemplate> held = ctx.flatMap(PICTURES::read)
                    .filter(cut -> cut.frame() != null || SdkExprs.built(ctx.get().expression(ImageTemplate.class)));
            if (held.isEmpty()) unmarked.add("Pictures." + member.name());
            else if (held.get().frame() == null) {
                Optional<String> refused = ctx.get().set(ctx.get().expression(ImageTemplate.class)
                        .add(ImageTemplate::in, Expr.of(old)));
                if (refused.isPresent()) return refused;
            }
        }
        for (Member member : DIGITS.members(values)) {
            Optional<ValueContext> ctx = DIGITS.open(values, member);
            Optional<DigitSet> held = ctx.flatMap(DIGITS::read)
                    .filter(cut -> cut.frame() != null || SdkExprs.built(ctx.get().expression(DigitSet.class)));
            if (held.isEmpty()) unmarked.add("Digits." + member.name());
            else if (held.get().frame() == null) {
                Optional<String> refused = ctx.get().set(ctx.get().expression(DigitSet.class)
                        .add(DigitSet::in, Expr.of(old)));
                if (refused.isPresent()) return refused;
            }
        }
        return Optional.empty();
    }

    /** Whether {@code screen()} is written by hand, so its size cannot be read and it is never written. */
    public static boolean handWritten(StudioServices services) {
        return services != null && SCREEN.open(services).filter(ctx -> !SCREEN.readable(ctx)).isPresent();
    }

    /**
     * The bot's screen size, which becomes {@code frame} when the bot names none yet: what a picture cut from
     * {@code frame} is written against. Empty when the bot names none and it could not be written. On
     * the FX thread.
     */
    public static Optional<Size> adopt(StudioServices services, Size frame) {
        Optional<Size> screen = read(services);
        if (screen.isPresent() || frame == null || frame.empty()) return screen;
        // A screen() written by hand, which the grammar cannot read, is the user's: never overwritten.
        if (handWritten(services)) return Optional.empty();
        try {
            return SCREEN.set(services, Expr.of(frame)).isEmpty() ? Optional.of(frame) : Optional.empty();
        } catch (RuntimeException refused) {
            return Optional.empty();
        }
    }
}
