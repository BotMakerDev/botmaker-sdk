// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.Async;
import com.botmaker.plugin.toolkit.Modals;
import com.botmaker.plugin.toolkit.Pills;
import com.botmaker.plugin.toolkit.Slots;
import com.botmaker.plugin.toolkit.Styles;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.LaunchChoice;
import com.botmaker.sdk.api.bot.Launcher;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.session.SessionBootstrap;
import com.botmaker.sdk.plugin.launch.GameButton;
import com.botmaker.sdk.plugin.launch.GameCatalog;
import com.botmaker.sdk.plugin.launch.GameDialog;
import com.botmaker.sdk.plugin.launch.QuickLaunch;
import com.botmaker.sdk.plugin.launch.ReadinessPrompt;
import com.botmaker.sdk.plugin.screen.CaptureValue;
import com.botmaker.sdk.plugin.settings.SettingsValue;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;
import com.botmaker.sdk.plugin.exprs.ValueExprs;
import com.botmaker.shared.launch.GameReadiness;
import com.botmaker.shared.launch.LaunchSpec;
import com.botmaker.shared.platform.Os;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The editors for the bot's game: a {@link Launcher} — one of the games its author lists — and the
 * {@link LaunchChoice} the person running it picks among them. Each is a pill naming the game, and ▶ Launch, which
 * starts that game without running the bot so its window can be picked as the capture source (2026-10-13).
 *
 * <p>A {@code Launcher} is picked from every game on this computer (🎮 Game, {@link GameDialog#pick}); a
 * {@code LaunchChoice} only from the author's list, those whose system is another hidden, and those this computer
 * lacks or the bot's "Run the game in" can't start greyed (2026-10-19). Either hands the pick back as a value; a runner's pick of an emulator or phone app also
 * points capture at its device ({@link CaptureValue#follow}).
 */
public final class LauncherEditors {

    private static final String FIRST_AVAILABLE = "First available here";

    /** A command line is cut in its middle past this: its start and its end tell two apart. */
    private static final double COMMAND_WIDTH = 420;

    private LauncherEditors() {}

    public static Node launcher(ValueContext ctx) {
        Launcher current = ctx.value(Launcher.class).orElse(null);
        MenuButton pill = Pills.bare(current != null ? label(ctx.services(), current.spec())
                : Slots.sourceOr(ctx, "Choose a game…"));
        HBox row = new HBox(4, pill, launchButton(ctx.services(), current == null ? null : current.spec()));
        Pills.onOpen(pill, () -> List.of(Pills.item("Choose a game…", () ->
                GameDialog.pick(ctx.services(), Modals.owner(ctx.services()), spec -> pick(ctx, pill, row, spec)))));
        return row;
    }

    /** Writes the game picked; the pill and ▶ Launch keep the one the bot holds when the host refuses it. */
    static void pick(ValueContext ctx, MenuButton pill, HBox row, String spec) {
        if (ctx.set(ValueExprs.launcher(spec)).isPresent()) return;
        Launcher picked = Launcher.of(spec);
        pill.setText(label(ctx.services(), picked.spec()));
        // A new button rather than the old one re-pointed: launchButton says for each game why it cannot start here.
        row.getChildren().set(1, launchButton(ctx.services(), picked.spec()));
    }

    /** The game's name beside a declared choice, or {@code null} for the plain label. */
    public static Node preview(ValueContext ctx) {
        return ctx.value(Launcher.class).map(launcher -> (Node) new Label(label(ctx.services(), launcher.spec())))
                .orElse(null);
    }

    /**
     * The runner's pick: a pill listing {@link #FIRST_AVAILABLE} and the author's games this computer's system can
     * start, one this computer lacks greyed, and ▶ Launch for what the pick launches. Whether a game is here is the
     * last game scan's answer, started now when none ran: until it lands every game is offered.
     */
    public static Node choice(ValueContext ctx) {
        StudioServices services = ctx.services();
        String chosen = ctx.value(LaunchChoice.class).map(LaunchChoice::spec).orElse("");
        MenuButton pill = Pills.bare(choiceLabel(services, chosen));
        HBox row = new HBox(4, pill, launchButton(services, launches(services, chosen)));
        GameCatalog.scanOnce();
        Pills.onOpen(pill, () -> {
            List<MenuItem> items = new ArrayList<>();
            items.add(Pills.item(FIRST_AVAILABLE, () -> choose(ctx, pill, row, "")));
            Os os = Os.current();
            BotSettings.Where place = place(services);
            boolean any = false;
            for (String spec : LaunchTargetValue.all(services)) {
                LaunchSpec parsed = LaunchSpec.parse(spec);
                if (parsed == null) continue;
                // A launcher this system retired (Heroic on Linux) is shown, greyed, saying what to do instead.
                Optional<String> retired = parsed.kind().retiredOn(os);
                if (retired.isPresent()) {
                    MenuItem item = line(services, spec, " (use Lutris)", null);
                    item.setDisable(true);
                    items.add(item);
                    continue;
                }
                if (!parsed.runsOn(os)) continue;
                any = true;
                boolean missing = GameCatalog.installed(spec).map(has -> !has).orElse(false);
                boolean refused = !missing && SessionBootstrap.placeRefusal(parsed, place).isPresent();
                // A game Steam can install is offered to install instead: Steam shows its own dialog.
                boolean installable = missing && GameReadiness.installLink(parsed).isPresent();
                MenuItem item = line(services, spec, installable ? " (not installed: install in Steam…)"
                        : missing ? " (not installed)" : refused ? " (can't run in " + placeName(place) + ")" : "",
                        installable ? () -> Async.load("game-install", () -> ReadinessPrompt.install(parsed),
                                said -> pill.setTooltip(new Tooltip(said)), why -> { })
                                : () -> choose(ctx, pill, row, spec));
                item.setDisable(!installable && (missing || refused));
                items.add(item);
            }
            if (!any) {
                MenuItem none = new MenuItem("The bot lists no game " + os.displayName() + " can start");
                none.setDisable(true);
                items.add(none);
            }
            return items;
        });
        return row;
    }

    /** Where Studio's launches put the game for the bot's settings: what a run here asks of each game. */
    private static BotSettings.Where place(StudioServices services) {
        BotSettings settings = SettingsValue.current(services);
        return SessionBootstrap.wantsVm(settings) ? BotSettings.Where.VM
                : SessionBootstrap.wantsPrivateDisplay(settings) ? BotSettings.Where.PRIVATE_DISPLAY
                : BotSettings.Where.MY_DESKTOP;
    }

    private static String placeName(BotSettings.Where place) {
        return switch (place) {
            case PRIVATE_DISPLAY -> "a private display";
            case VM -> "the game VM";
            case MY_DESKTOP -> "this desktop";
        };
    }

    /** The runner's pick beside a declared choice. */
    public static Node choicePreview(ValueContext ctx) {
        return ctx.value(LaunchChoice.class).map(choice -> (Node) new Label(choiceLabel(ctx.services(),
                choice.spec()))).orElse(null);
    }

    private static void choose(ValueContext ctx, MenuButton pill, HBox row, String spec) {
        Optional<String> refused = ctx.set(ValueExprs.launchChoice(spec));
        if (refused.isPresent()) {
            if (ctx.services() != null) ctx.services().status(refused.get());
            return;
        }
        pill.setText(choiceLabel(ctx.services(), spec));
        String launched = launches(ctx.services(), spec);
        row.getChildren().set(1, launchButton(ctx.services(), launched));
        if (ctx.services() != null) CaptureValue.follow(ctx.services(), launched);
    }

    /** What a run here launches with {@code chosen} picked: it, or the first of the bot's games this system starts. */
    private static String launches(StudioServices services, String chosen) {
        return services == null ? null : InstalledGame.pick(LaunchTargetValue.all(services), chosen, Os.current());
    }

    /**
     * The pick's game, or what the first available is now. A pick the bot no longer lists, or this system cannot
     * start, is said to be passed over, so the pill names what ▶ Launch and a run start.
     */
    private static String choiceLabel(StudioServices services, String chosen) {
        String launched = launches(services, chosen);
        String wanted = InstalledGame.canonical(chosen);
        if (!wanted.isEmpty() && launched != null && InstalledGame.canonical(launched).equals(wanted)) {
            return label(services, chosen);
        }
        String first = launched == null ? FIRST_AVAILABLE
                : FIRST_AVAILABLE + ": " + GameButton.nameOf(services, launched);
        return wanted.isEmpty() ? first : first + " (" + GameButton.nameOf(services, chosen) + " is not available here)";
    }

    /**
     * ▶ Launch for {@code spec}'s own game, reporting on the host's status line; disabled, saying why, when
     * there is none, no project to launch it for, or this computer's system cannot start it.
     */
    private static Button launchButton(StudioServices services, String launcher) {
        Button launch = Styles.on(new Button("▶ Launch"), Styles.PILL);
        // Whole beside a long pill, which gives way instead (2026-10-25: the Run window showed "...").
        launch.setMinWidth(Region.USE_PREF_SIZE);
        LaunchSpec spec = launcher == null || services == null ? null : LaunchSpec.parse(launcher);
        Os os = Os.current();
        Optional<String> notHere = spec == null ? Optional.empty() : spec.notHere(os);
        if (notHere.isPresent()) {
            launch.setDisable(true);
            launch.setTooltip(new Tooltip(notHere.get()));
            return launch;
        }
        QuickLaunch.bind(launch, spec, services, (ok, message) -> services.status(message));
        return launch;
    }

    /**
     * What the game is and where it launches from — "Hades II · Steam game 1145350"; a command line's name alone, and
     * "No game" for none.
     */
    private static String label(StudioServices services, String spec) {
        if (spec == null || spec.isEmpty()) return "No game";
        return GameButton.command(spec).isPresent() ? GameButton.nameOf(services, spec)
                : GameButton.caption(services, spec);
    }

    /** The list's line for {@code spec}: its label, and under a command line's name the command, smaller. */
    static MenuItem line(StudioServices services, String spec, String after, Runnable onChosen) {
        String label = label(services, spec) + after;
        Optional<LaunchSpec> command = GameButton.command(spec);
        if (command.isEmpty()) return Pills.item(label, onChosen);
        Label words = Styles.on(new Label(command.get().token()), Styles.MUTED_TEXT, Styles.SMALL_TEXT);
        words.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        words.setMaxWidth(COMMAND_WIDTH);
        // Not a picture beside an empty text: a menu starts every line's text after its widest picture.
        MenuItem item = new CustomMenuItem(new VBox(new Label(label), words));
        if (onChosen != null) item.setOnAction(chosen -> onChosen.run());
        return item;
    }
}
