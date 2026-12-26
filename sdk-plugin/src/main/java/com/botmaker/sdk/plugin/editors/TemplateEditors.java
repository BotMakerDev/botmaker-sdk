// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.SlotContext;
import com.botmaker.plugin.api.slot.SlotRun;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.plugin.toolkit.Modals;
import com.botmaker.plugin.toolkit.Pills;
import com.botmaker.plugin.toolkit.Slots;
import com.botmaker.plugin.toolkit.Styles;
import com.botmaker.plugin.toolkit.Values;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.api.vision.ImageTemplateGroup;
import com.botmaker.sdk.internal.vision.TemplateNames;
import com.botmaker.sdk.plugin.pictures.ChooserSelection;
import com.botmaker.sdk.plugin.pictures.FrameViews;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.TemplateGalleryDialog;
import com.botmaker.sdk.plugin.pictures.TemplateLibrary;
import com.botmaker.sdk.plugin.pictures.TemplateUses;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The editors for a <b>named picture</b> — this plugin's {@code ImageTemplate}, in both places the host edits
 * one, plus the tile shown beside a declared choice.
 *
 * <p>It replaces two controls that had drifted apart in the way this whole platform exists to stop. A block's
 * slot got a thumbnail button opening Studio's own gallery; a Parameters row got a different thumbnail button
 * opening the same gallery through a different dialog, with its own idea of what a missing file looks like.
 * Both of the host's dispatch arms are gone — the {@code PickerRegistry} entry and the {@code IMAGE_TEMPLATE}
 * case — because <b>a type the host answers is a type no plugin is ever offered</b>.
 *
 * <p><b>It reads and writes {@link ImageTemplate} values, never Java.</b> The host reads
 * {@code new ImageTemplate("…")} and a constant of the bot's {@code @SdkValue} pictures class alike, and writes
 * a picked picture back as that constant when the bot has one.
 *
 * <p>The pictures come from {@link TemplateLibrary} over {@link StudioServices#resourcesDir()} — the folder is
 * this plugin's, and the one thing only the host could tell it is which project is open. Nothing here reaches
 * the contract for a picture, which is what the deletion of {@code StudioServices.assets()} was about.
 */
public final class TemplateEditors {

    /** The frame a picture is shown in on a block, and twice that is what is decoded for it. */
    static final double CHIP = 34;
    /** The tile beside a declared choice — smaller, because it sits in a list of them. */
    private static final double TILE = 48;

    /** {@code ImageTemplateGroup.of(List)}, named apart from its varargs overload. */
    private static final Ref.Of1<List<ImageTemplate>, ImageTemplateGroup> GROUP_OF = ImageTemplateGroup::of;

    private TemplateEditors() {}

    /**
     * A pill naming the current picture, with its thumbnail, that opens the project's gallery — on the current
     * picture, so what is picked now is in view.
     *
     * <p>A value the host could not read (a variable, a call) is shown as written and changed only by an
     * explicit pick. <em>Use the placeholder</em> goes back to what a fresh block holds: a picture that
     * exists. There is no <em>Clear</em>: an empty picture is {@code images/.png}, a file that never exists, so
     * the bot would fail to load it at run time.
     */
    public static Node template(ValueContext ctx) {
        String current = nameOf(ctx);
        MenuButton pill = Pills.bare(current.isEmpty() ? Slots.sourceOr(ctx, "Choose a picture…") : current);
        ImageView thumb = new ImageView();
        thumb.setFitWidth(CHIP);
        thumb.setFitHeight(CHIP);
        thumb.setPreserveRatio(true);
        pill.setGraphic(thumb);
        showPicture(pill, thumb, ctx.services(), current, CHIP);

        Pills.onOpen(pill, () -> List.of(
                Pills.item("Choose a picture…", () -> choose(ctx, List.of(nameOf(ctx)),
                        picked -> pick(ctx, pill, thumb, picked))),
                Pills.separator(),
                Pills.item("Use the placeholder picture", () -> pick(ctx, pill, thumb,
                        TemplateLibrary.DEFAULT_TEMPLATE_NAME))));
        return pill;
    }

    /** Writes the picture picked; the pill keeps the one the bot holds when the host refuses it. */
    private static void pick(ValueContext ctx, MenuButton pill, ImageView thumb, String picked) {
        if (!commit(ctx, picked)) return;
        pill.setText(label(picked));
        showPicture(pill, thumb, ctx.services(), picked, CHIP);
    }

    /**
     * The picture itself, beside a declared choice — the host's {@code preview} hook.
     *
     * <p>A choice of this type is stored as a name, and a name is not a picture: listing what an author picked
     * from a gallery as raw text puts the decoding back on the person the choices exist for. A name that no
     * longer resolves falls back to {@code null}, which the host draws as the plain label — the honest reading
     * of "this picture was deleted", and the same answer the pill above gives.
     */
    public static Node preview(ValueContext ctx) {
        ImageView view = thumbnail(ctx.services(), nameOf(ctx), TILE);
        return view == null ? null : Styles.on(new HBox(view), Styles.TILE);
    }

    /**
     * {@code template}'s thumbnail fitted in {@code size}, or {@code null} when its file is gone: what another editor
     * shows beside its own words, as the area pill shows its anchor.
     */
    static ImageView thumbnail(StudioServices services, ImageTemplate template, double size) {
        return thumbnail(services, baseNameOf(template.filePath()), size);
    }

    /** The picture called {@code name} fitted in {@code size}, its first frame for a moving one; {@code null} for none. */
    private static ImageView thumbnail(StudioServices services, String name, double size) {
        int frames = FrameViews.frames(services, name);
        Image picture = picture(services, name, size, frames);
        if (picture == null) return null;
        ImageView view = FrameViews.firstFrame(new ImageView(picture), frames);
        view.setFitWidth(size);
        view.setFitHeight(size);
        view.setPreserveRatio(true);
        return view;
    }

    // ── several pictures ────────────────────────────────────────────────────────────────────────────────

    /**
     * A row of picture chips standing in for <b>several</b> pictures — the multi-picture counterpart of
     * {@link #template}, and the editor the contract's {@link SlotRun} was added for.
     *
     * <p>It draws the same row over two different shapes, which is the whole reason it is one editor:
     *
     * <ul>
     *   <li><b>An {@code ImageTemplateGroup} slot.</b> One slot holding {@code ImageTemplateGroup.of(a, b)},
     *       read as the group value and written back as a new one. No {@code SlotRun} involved: the slot is
     *       one slot.</li>
     *   <li><b>A run of {@code ImageTemplate} arguments.</b> {@code found.hasAny(coin, gem)} and a
     *       {@code Matches} case are several sibling slots, and only the host can say so — which is what
     *       {@link SlotContext#run()} answers.</li>
     * </ul>
     *
     * <p>Before this, a varargs slot rendered one single-picture picker per argument that already existed, so
     * {@code found.hasAny(coin)} could never become {@code found.hasAny(coin, gem)}: each picker worked, and
     * there was simply no affordance that added a second one. Handing back the whole list is what fixes that,
     * and it is why {@code SlotRun.replace} takes a list rather than an index.
     */
    public static Node group(ValueContext ctx) {
        HBox row = new HBox(4);
        row.setAlignment(Pos.CENTER_LEFT);
        rebuild(row, ctx);
        return row;
    }

    /**
     * Redraws the whole row from the value.
     *
     * <p>Rebuilding rather than patching: every edit rewrites the source, the source is re-read, and a chip
     * holding an index into the old list would be pointing at the wrong picture after a removal. The same
     * reasoning that makes {@code HostSlotContext} resolve its slot on every call.
     */
    private static void rebuild(HBox row, ValueContext ctx) {
        List<SlotRun.Element> elements = elementsOf(ctx);
        SlotRun run = runOf(ctx);
        int floor = run == null ? 0 : run.minimum();

        row.getChildren().clear();
        for (int i = 0; i < elements.size(); i++) {
            row.getChildren().add(chip(row, ctx, elements, i, floor));
        }
        row.getChildren().add(addButton(row, ctx, elements));
    }

    /** One picture: its thumbnail and name, with a menu to change or remove it. */
    private static MenuButton chip(HBox row, ValueContext ctx, List<SlotRun.Element> elements, int index,
                                   int floor) {
        SlotRun.Element element = elements.get(index);
        String name = nameOf(element);
        MenuButton pill = Pills.bare(Values.labelOr(name, Values.labelOr(element.source(), "?")));
        ImageView thumb = new ImageView();
        thumb.setFitWidth(24);
        thumb.setFitHeight(24);
        thumb.setPreserveRatio(true);
        pill.setGraphic(thumb);
        showPicture(pill, thumb, ctx.services(), name, 24);

        Pills.onOpen(pill, () -> {
            MenuItem change = Pills.item("Change…", () -> choose(ctx, List.of(name), picked -> {
                declare(ctx.services(), picked);
                write(row, ctx, replace(elements, index, templateFor(picked)));
            }));
            // Disabled rather than absent at the floor: the row still shows that removal exists, and the
            // label says why this one cannot go. Silently omitting it reads as a missing feature.
            MenuItem remove = elements.size() <= floor
                    ? disabled("Remove (this branch needs at least " + floor
                               + (floor == 1 ? " picture)" : " pictures)"))
                    : Pills.item("Remove", () -> write(row, ctx, without(elements, index)));
            return List.of(change, remove);
        });
        return pill;
    }

    /** A menu entry that says what it would do and why it cannot. */
    private static MenuItem disabled(String label) {
        MenuItem item = new MenuItem(label);
        item.setDisable(true);
        return item;
    }

    /** The trailing add button — {@code Choose pictures…} while the row is empty, {@code ＋} after that. */
    private static Node addButton(HBox row, ValueContext ctx, List<SlotRun.Element> elements) {
        return Pills.button(elements.isEmpty() ? "Choose pictures…" : "＋",
                () -> choose(ctx, true, List.of(), picked -> {
                    List<Object> next = new ArrayList<>(elements);
                    for (String name : picked) {
                        declare(ctx.services(), name);
                        next.add(templateFor(name));
                    }
                    write(row, ctx, next);
                }));
    }

    /**
     * Writes the whole list back — through the run when there is one, as one group value when there is not.
     *
     * <p>An element this editor could not read goes back as the {@link SlotRun.Element} it came as, which the
     * host keeps exactly as written.
     */
    private static void write(HBox row, ValueContext ctx, List<Object> elements) {
        SlotRun run = runOf(ctx);
        if (run != null) {
            run.replace(elements);
        } else {
            List<Expr<ImageTemplate>> templates = new ArrayList<>();
            for (Object element : elements) {
                ImageTemplate template = element instanceof SlotRun.Element e
                        ? e.value(ImageTemplate.class).orElse(null)
                        : element instanceof ImageTemplate t ? t : null;
                // A group read as a value holds only values, so this cannot miss; refusing beats a partial list.
                if (template == null) return;
                templates.add(SdkExprs.picture(ctx.services(), template.id()));
            }
            ctx.set(Expr.call(GROUP_OF, Expr.list(templates))).ifPresent(why -> status(ctx, why));
        }
        rebuild(row, ctx);
    }

    /**
     * The pictures the value currently holds.
     *
     * <p>From the run when there is one. Otherwise from the group value, and none when the host could not read
     * the group — the editor then offers to start one, and never rewrites what it cannot read element by
     * element, since a group is written whole.
     */
    static List<SlotRun.Element> elementsOf(ValueContext ctx) {
        SlotRun run = runOf(ctx);
        if (run != null) return run.elements();
        return ctx.value(ImageTemplateGroup.class)
                .map(group -> group.templates().stream()
                        .map(t -> SlotRun.Element.of(t, t.filePath())).toList())
                .orElse(List.of());
    }

    /** This slot's run, or {@code null} — the question only a host can answer. */
    private static SlotRun runOf(ValueContext ctx) {
        return ctx.slot().flatMap(SlotContext::siblingRun).orElse(null);
    }

    /** Whether this is one argument of a run of pictures, which is what makes {@link #group} claim it. */
    public static boolean isRunOfPictures(ValueContext ctx) {
        return ctx.type().is(ImageTemplate.class) && runOf(ctx) != null;
    }

    private static List<Object> replace(List<SlotRun.Element> base, int index, Object element) {
        List<Object> copy = new ArrayList<>(base);
        copy.set(index, element);
        return copy;
    }

    private static List<Object> without(List<SlotRun.Element> base, int index) {
        List<Object> copy = new ArrayList<>(base);
        copy.remove(index);
        return copy;
    }

    // ── the gallery ─────────────────────────────────────────────────────────────────────────────────────

    /** Opens the project's pictures on {@code current} and hands back the base name of the one chosen. */
    private static void choose(ValueContext ctx, List<String> current, Consumer<String> onPicked) {
        choose(ctx, false, current, picked -> onPicked.accept(picked.get(picked.size() - 1)));
    }

    /**
     * Opens the project's pictures — the Resource Manager's gallery with Capture new… — with {@code current}
     * selected, and hands back the base names chosen: one, or several when {@code multi}.
     *
     * <p>A {@code Matches} case can only ever test pictures its enclosing find call was given, so offering
     * the whole library there lets somebody write a branch that is dead by construction. The host works the
     * set out from the code around the run and hands it over as values; the gallery offers only those.
     */
    private static void choose(ValueContext ctx, boolean multi, List<String> current,
                               Consumer<List<String>> onPicked) {
        StudioServices services = ctx.services();
        SlotRun run = runOf(ctx);
        List<String> only = run == null ? null : namesOf(run.allowed().orElse(null));
        TemplateGalleryDialog.Options options = TemplateGalleryDialog.Options
                .pickOne(multi ? "Choose pictures" : "Choose a picture")
                .withCapture()
                .withSelected(current);
        if (multi) options = options.multi();
        if (only != null) {
            options = options
                    .withFilter(file -> ChooserSelection.pickable(TemplateLibrary.baseName(file), only))
                    .withNote(only.isEmpty()
                            ? "This branch can only test pictures its find call was given, and none of them "
                              + "can be read from the code around it."
                            : "This branch can only test pictures its find call was given; a picture "
                              + "captured here is saved but cannot be picked for it.");
        }
        TemplateGalleryDialog.open(services, Modals.owner(services), options,
                files -> onPicked.accept(files.stream().map(TemplateLibrary::baseName).toList()));
    }

    /** The allowed values as the picture names they are, dropping any that is not a picture. */
    private static List<String> namesOf(List<Object> values) {
        if (values == null) return null;
        List<String> names = new ArrayList<>();
        for (Object value : values) {
            if (value instanceof ImageTemplate template) names.add(baseNameOf(template.filePath()));
        }
        return names;
    }


    // ── reading and writing the value ───────────────────────────────────────────────────────────────────

    /**
     * The base name of the picture the value holds, or {@code ""} when the host could not read one — a
     * variable or a call, which the editor must not overwrite silently.
     */
    static String nameOf(ValueContext ctx) {
        return ctx.value(ImageTemplate.class).map(t -> baseNameOf(t.filePath())).orElse("");
    }

    /** {@link #nameOf} for one element of a run. */
    static String nameOf(SlotRun.Element element) {
        return element.value(ImageTemplate.class).map(t -> baseNameOf(t.filePath())).orElse("");
    }

    /**
     * Writes the picture called {@code baseName}; the host writes it as the bot's constant. A picture with no
     * constant yet — one named before pictures had constants, or dropped into the folder by hand — is declared
     * first, so the block reads {@code Pictures.ORE} and follows a later rename, rather than holding the path.
     * Answers whether the host wrote it.
     */
    static boolean commit(ValueContext ctx, String baseName) {
        declare(ctx.services(), baseName);
        Optional<String> refused = ctx.set(SdkExprs.picture(ctx.services(), baseName));
        refused.ifPresent(why -> status(ctx, why));
        return refused.isEmpty();
    }

    private static void status(ValueContext ctx, String why) {
        if (ctx.services() != null) ctx.services().status(why);
    }

    /** Declares {@code baseName}'s {@code Pictures} constant when it can have one and has none; best-effort. */
    private static void declare(StudioServices services, String baseName) {
        if (services == null || baseName == null || baseName.isBlank()) return;
        if (TemplateLibrary.DEFAULT_TEMPLATE_NAME.equals(baseName) && services.resourcesDir() != null) {
            try {
                TemplateLibrary.ensurePlaceholder(services.resourcesDir());
            } catch (java.io.IOException ignored) {
                // an unwritable folder: the value is still written, and the run says the file is missing
            }
        }
        TemplateUses.declare(services.pluginValues(), baseName).ifPresent(services::status);
    }

    /** The picture called {@code baseName}, in the project's images folder. */
    static ImageTemplate templateFor(String baseName) {
        return new ImageTemplate(baseName == null || baseName.isBlank()
                ? TemplateNames.pathFor("") : TemplateLibrary.pathForName(baseName));
    }

    /** The base name in a stored path, whatever folder it names — {@code images/gold.png} is {@code gold}. */
    static String baseNameOf(String path) {
        String p = path == null ? "" : path.trim();
        int slash = p.lastIndexOf('/');
        String file = slash < 0 ? p : p.substring(slash + 1);
        int dot = file.lastIndexOf('.');
        return dot <= 0 ? file : file.substring(0, dot);
    }

    // ── pictures ────────────────────────────────────────────────────────────────────────────────────────

    private static String label(String baseName) {
        return Values.labelOr(baseName, "Choose a picture…");
    }

    /**
     * Points {@code view} at the picture for {@code baseName}, or hides it when there is none to show — and
     * says so on {@code pill}, since a name with no thumbnail is otherwise the same as one still loading.
     */
    private static void showPicture(Control pill, ImageView view, StudioServices services, String baseName,
                                    double size) {
        int frames = FrameViews.frames(services, baseName);
        Image picture = picture(services, baseName, size, frames);
        view.setImage(picture);
        FrameViews.firstFrame(view, frames);
        view.setVisible(picture != null);
        view.setManaged(picture != null);
        pill.setTooltip(picture == null && baseName != null && !baseName.isBlank()
                ? new Tooltip("No picture file called " + baseName + " — it was deleted, or never captured. "
                        + "The bot will fail to load it.")
                : null);
    }

    /**
     * The picture for {@code baseName}, or {@code null}.
     *
     * <p>{@code null} for a name nothing resolves — a picture the user deleted, or a value written before it
     * was captured. Every caller shows the name alone in that case rather than a broken frame, because "this
     * picture is gone" is information and an empty box is not.
     */
    private static Image picture(StudioServices services, String baseName, double size, int frames) {
        Path resources = resourcesDir(services);
        if (resources == null || baseName == null || baseName.isBlank()) return null;
        return decode(TemplateLibrary.fileForName(resources, baseName), size, frames);
    }

    private static Image decode(Path file, double size, int frames) {
        try {
            if (file == null || !Files.exists(file)) return null;
            return FrameViews.load(file, size * 2, size * 2, frames, false);
        } catch (RuntimeException e) {
            // A file that is not a picture at all, or one deleted between the listing and the decode. Both are
            // ordinary; neither is worth losing the editor over. (Rule 2: nothing throws while building a node.)
            return null;
        }
    }

    private static Path resourcesDir(StudioServices services) {
        try {
            return services == null ? null : services.resourcesDir();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
