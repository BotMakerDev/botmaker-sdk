// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.calls.Ending;
import com.botmaker.bot.pools.Rests;
import com.botmaker.sdk.internal.host.RunCard;
import com.botmaker.sdk.api.bot.Bot;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.console.Debug;
import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Navigate;
import com.botmaker.sdk.api.screens.Pressed;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.signin.Refusal;
import com.botmaker.sdk.api.time.Wait;
import com.botmaker.sdk.internal.bot.BotStuckException;
import com.botmaker.sdk.internal.bot.Watchdog;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.config.ParamGroups;
import com.botmaker.sdk.internal.emulator.GameUpdate;
import com.botmaker.sdk.internal.emulator.GameVersions;
import com.botmaker.sdk.internal.observe.Bots;
import com.botmaker.sdk.internal.params.RunFacts;
import com.botmaker.sdk.internal.plan.Round.Step;
import com.botmaker.sdk.internal.screens.Cover;
import com.botmaker.sdk.internal.screens.ElementMatch;
import com.botmaker.sdk.internal.screens.Reach;
import com.botmaker.sdk.internal.screens.RestTime;
import com.botmaker.sdk.internal.screens.RunReach;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import com.botmaker.sdk.internal.screens.ScreenWalk;
import com.botmaker.sdk.internal.screens.UnknownPages;
import com.botmaker.sdk.internal.signin.SignInClient;
import com.botmaker.sdk.internal.trace.Say;
import com.botmaker.sdk.internal.trace.SdkRun;
import com.botmaker.shared.emulator.tree.Trait;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Duration;
import java.time.Instant;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** A {@link PlanRun}'s {@link PlanRun.Game} on the running bot's game: the map's walk and presses, its facts. */
public final class RunGame implements PlanRun.Game {

    /** The longest a wait sleeps at once, so a stop asked meanwhile ends it soon. */
    private static final long NAP_MS = 1_000;

    private final ScreenGraph map;

    private RunGame(ScreenGraph map) {
        this.map = map;
    }

    /**
     * The body that runs {@code plan} on the game, over the installed map and the bot's done-records; its goals are
     * named by the constants that hold them in the classes beside {@code holders}. One run of the plan for every time
     * the run's recovery calls the body again, so what it left be stays left be. Every goal met ends the run as a
     * flow's end does; a plan that cannot go on ends it failed ({@link Ending#fail}), its words the run's end.
     */
    public static Runnable body(Plan plan, Class<?>... holders) {
        ScreenGraph map = ScreenMaps.installed();
        Map<Goal, String> names = names(holders);
        PlanRun run = new PlanRun(plan, map, DoneRecords.run(), new RunGame(map), names::get,
                BotSettings.current().stuckAfter());
        return () -> {
            PlanRun.End end;
            try {
                end = run.run();
            } catch (BotStuckException stuck) {
                // Stuck, the game gone or a screen unknown: the plan may be met by what led there. Read before the
                // recovery restarts a game whose work is done.
                if (!run.metNow()) throw stuck;
                Say.info("Stuck (" + stuck.getMessage() + "), but every goal of the plan is met: the plan is done.");
                end = PlanRun.End.MET;
            }
            switch (end) {
                case MET -> {
                    // Met on a game newer than the map's range with no screen said: the map held, the range may widen.
                    GameVersions.ended();
                    Bot.stop();
                }
                // Ended failed, its words the run's end: a caller of this bot gets them as its call's.
                case STUCK -> throw Ending.fail("The plan cannot go on: a goal of its tier has nothing that can be"
                        + " done for it. Give the goal an action, or move it to a tier below.");
                case TOO_DEEP -> throw Ending.fail("The plan needs goals nested more than " + Planner.DEEPEST
                        + " deep. Have the action need a goal nearer the plan.");
            }
        };
    }

    /** The game the run plays, as a plan run acts on it over {@code map} (the setup walk's, 2026-12-07). */
    static PlanRun.Game on(ScreenGraph map) {
        return new RunGame(map);
    }

    /** Each {@code public static final Goal} of the classes beside {@code holders}, by its field's name. */
    static Map<Goal, String> names(Class<?>... holders) {
        Map<Goal, String> names = new IdentityHashMap<>();
        for (Class<?> type : ParamGroups.besideHolders(holders)) {
            try {
                for (Field field : type.getDeclaredFields()) {
                    int mods = field.getModifiers();
                    if (!Modifier.isStatic(mods) || !Modifier.isPublic(mods) || !Goal.class.isAssignableFrom(field.getType())) {
                        continue;
                    }
                    if (field.get(null) instanceof Goal goal) names.putIfAbsent(goal, field.getName());
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unreadable) {
                // a class whose goals cannot be read names none
            }
        }
        return names;
    }

    @Override
    public Optional<String> where() {
        return Navigate.where().flatMap(map::constantOf);
    }

    @Override
    public boolean walk(String screen) {
        // A screen not in the map walks nowhere: no earlier walk's end is read as this one's.
        ScreenMaps.walked(null);
        return map.instance(screen).map(Navigate::to).orElse(false);
    }

    @Override
    public boolean walkNeedsYou() {
        return ScreenMaps.lastWalk().filter(ScreenWalk.Outcome.NEEDS_YOU::equals).isPresent();
    }

    /**
     * The field of {@code step}'s screen holding the input its action presses. The step is named by the {@code Do}'s
     * own field ({@code claim}), the walk presses inputs ({@code collect}): the two differ in every map but one whose
     * {@code Do} shares its input's name. The step's own field when the screen holds no such input.
     */
    static String inputField(ScreenGraph map, Step step) {
        return Optional.ofNullable(map.screens().get(step.screen()))
                .flatMap(screen -> screen.fieldOf(step.action().input()))
                .orElse(step.field());
    }

    /**
     * Presses {@code step}; when the game then shows no screen of the map, what covers it is cleared
     * ({@link ScreenWalk#uncover}), so the facts the run reads next are read off a screen it knows.
     *
     * @throws Ending.Failed when a window the map lacks stays over the game
     */
    @Override
    public Pressed.Result press(Step step) {
        return press(step.screen(), inputField(map, step), step.action());
    }

    /** {@link #press(Step)} of {@code screen}'s input {@code field}, or of the way a ranked {@code action} picks. */
    private Pressed.Result press(String screen, String field, Do action) {
        RunReach reach = new RunReach();
        // Its own record is the run's to write, once the facts it changed are read again.
        ScreenWalk walk = new ScreenWalk(map, reach, ScreenWalk.STEP_MS, null).uncovering()
                .holding(ScreenMaps.held());
        // The plan chose this action for a goal it serves: an input never for exploring is pressed too.
        ScreenWalk.Press press = action != null && action.ranked() != null ? walk.pressFirst(screen, action)
                : action != null && action.saying() != null ? walk.pressFirstSaying(screen, action)
                : walk.pressChosen(screen, field);
        if (press.result() != Pressed.Result.DONE) Debug.log(press.why());
        String at = press.at();
        if (at == null) {
            switch (reach.look().map(frame -> walk.uncover(frame, screen, reach.lastPress()))
                    .orElseGet(Cover.Clear::new)) {
                case Cover.Uncovered cleared -> {
                    at = cleared.at();
                    Say.warn(walk.covered(screen, cleared));
                }
                case Cover.Left(String why) -> throw Ending.fail(why);
                // It may have waited for the game to load: where it is now is looked at again.
                case Cover.Clear() -> at = reach.look().flatMap(frame -> walk.placeOn(frame, screen)).orElse(null);
            }
        }
        if (at != null) {
            if (!at.equals(ScreenMaps.at())) Bots.fireScreen(at, map.shown(at));
            ScreenMaps.seen(at);
        }
        return press.result();
    }

    @Override
    public Pressed.Result resend(String screen, Input input) {
        Optional<String> field = Optional.ofNullable(map.screens().get(screen)).flatMap(s -> s.fieldOf(input));
        if (field.isEmpty()) {
            Debug.log(map.shown(screen) + " holds no input its resend names: nothing pressed.");
            return Pressed.Result.ABSENT;
        }
        return press(screen, field.get(), null);
    }

    @Override
    public void readAgain(String screen, Set<Method> facts) {
        RunFacts.readAgain(screen, facts);
    }

    @Override
    public List<String> screensOf(Method fact) {
        return RunFacts.screensOf(fact);
    }

    @Override
    public boolean fresh(Method fact) {
        return RunFacts.fresh(fact);
    }

    @Override
    public Optional<Instant> readAt(Method fact) {
        return RunFacts.readAt(fact);
    }

    @Override
    public Optional<BufferedImage> frame() {
        return new RunReach().look();
    }

    @Override
    public boolean look() {
        Instant since = Instant.now();
        // Telling where the game is reads what is stale there; the rest is read once more after it.
        Optional<String> at = where();
        if (at.isEmpty()) return false;
        RunFacts.readEvery(at.get(), since);
        return new ScreenWalk(map, new RunReach(), ScreenWalk.STEP_MS, null).holding(ScreenMaps.held())
                .doing(DoneRecords.run()).doOnSightSettled(at.get());
    }

    @Override
    public void idle(Duration time) {
        long left = time.toMillis();
        while (left > 0) {
            long nap = Math.min(left, NAP_MS);
            Wait.milliseconds((int) nap);
            if (Thread.currentThread().isInterrupted()) Bot.stop();
            // A game that died meanwhile is restarted now, not when the wait ends.
            Watchdog.owedRestart();
            left -= nap;
        }
    }

    @Override
    public void say(String line, Map<String, String> values) {
        Say.info(line, values);
    }

    @Override
    public void checkpoint() {
        Watchdog.checkpoint();
    }

    /** Told through this PC's sign-in door, naming the instance; a run no door serves tells only its status. */
    @Override
    public void needsYou(NeedsYou where, String says, String shows) {
        SignInClient.instance().ifPresent(instance ->
                SignInClient.door().ifPresent(door -> door.needsYou(where, says, shows, instance)));
    }

    /** Told to the host the run goes in: the Runs window's card, a notification, the phone. */
    @Override
    public void tell(RunCard status) {
        if (status.headline().equals(PlanRun.UNKNOWN_PAGE)) UnknownPages.now();
        SdkRun.channel().status(status);
    }

    @Override
    public Optional<byte[]> still() {
        RunReach reach = new RunReach();
        try {
            return reach.look().filter(frame -> !secretFocused(reach, frame))
                    .flatMap(frame -> Stills.png(Stills.scaled(frame, PlanRun.STILL_WIDTH)));
        } catch (RuntimeException unread) {
            // A frame that does not read leaves the card without its still; the run goes on.
            return Optional.empty();
        }
    }

    @Override
    public Optional<byte[]> crop(Element element) {
        RunReach reach = new RunReach();
        try {
            return reach.look().filter(frame -> !secretFocused(reach, frame)).flatMap(frame ->
                    reach.treeOn(frame).flatMap(tree -> tree.matches(element).stream().findFirst())
                            .flatMap(node -> Stills.cut(frame, ElementMatch.place(node))).flatMap(Stills::png));
        } catch (RuntimeException uncut) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<String> place() {
        return SignInClient.instance();
    }

    /**
     * Whether a field of the frame's tree that hides what is typed (a password) has focus: no picture is sent then, nor
     * when the game is read by its tree and this frame's did not read.
     */
    static boolean secretFocused(Reach reach, BufferedImage frame) {
        return reach.readsTrees() && reach.treeOn(frame).map(tree -> tree.nodes().stream()
                .anyMatch(node -> node.has(Trait.FOCUSED) && node.has(Trait.PASSWORD))).orElse(true);
    }

    /** Read off a fresh frame as a readout of the element; a reading that fails reads nothing. */
    @Override
    public Optional<String> words(Element element) {
        RunReach reach = new RunReach();
        try {
            return reach.look().flatMap(frame -> reach.readout(Readout.element(element), frame))
                    .map(String::strip).filter(words -> !words.isEmpty());
        } catch (RuntimeException unread) {
            // Words that do not read leave the user told without them; a run waiting on its user never ends for it.
            return Optional.empty();
        }
    }

    @Override
    public void refused(Refusal why) {
        SignInClient.instance().ifPresent(instance ->
                SignInClient.door().ifPresent(door -> door.refused(why, instance)));
    }

    @Override
    public String rest(Duration time, String why) {
        // The host knows the run's identity and what it was dealt; the run only asks.
        return Rests.restIdentity(time, why)
                ? "Rested the run's account for " + RestTime.words(time) + "."
                : "Nothing rested: the run's error stream says why.";
    }

    @Override
    public String updateGame() {
        return GameUpdate.forced(InstalledGame.launchTarget());
    }
}
