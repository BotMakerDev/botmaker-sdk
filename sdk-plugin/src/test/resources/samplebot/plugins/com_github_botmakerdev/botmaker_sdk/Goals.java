package samplebot.plugins.com_github_botmakerdev.botmaker_sdk;

import com.botmaker.sdk.api.plan.Goal;
import com.botmaker.sdk.api.plan.Keep;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.signin.Accounts;
import samplebot.Login;
import samplebot.SampleBot;
import samplebot.params.bot.Choices;
import samplebot.params.bot.Progress;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;

/** What the bot wants, each kind of check once; {@code Plans} orders them. */
public final class Goals {

    public static final Goal ENOUGH_GOLD = Goal.of(Need.atLeast(Progress::gold, 100));
    public static final Goal SOME_GOLD = Goal.of(Need.above(Progress::gold, 0));
    public static final Goal NOT_TOO_RICH = Goal.of(Need.atMost(Progress::gold, 9000));
    public static final Goal POOR = Goal.of(Need.below(Progress::gold, 10));
    public static final Goal RESTED = Goal.of(Need.is(Progress::rested));
    public static final Goal SOUND_HIDDEN = Goal.of(Need.not(Progress::soundShown));
    public static final Goal NAMED = Goal.of(Need.equalTo(Progress::player, "Hero"));
    public static final Goal SHOP_OPEN = Goal.of(SampleBot::shopOpen);
    public static final Goal CLAIMED_TODAY = Goal.done(() -> Screens.HOME.claim)
            .since(Reset.daily(LocalTime.of(5, 0)).in(ZoneId.of("Europe/Paris")));
    public static final Goal GLANCED_LATELY = Goal.done(() -> Screens.HOME.glance).within(Duration.ofHours(4));
    public static final Goal SOLVED = Goal.done(() -> Screens.HOME.solved);
    public static final Goal SIGNED_IN = Goal.of(Accounts.signedIn(Login::email));
    public static final Goal APP_LISTED = Goal.of(Need.when(Progress::recentApps).has(Shapes.RecentApp::name,
            Choices::app));
    public static final Goal NAMED_KEPT = Goal.of(Need.when(Progress::player).isSet())
            .keeps(Keep.into(Progress::keptPlayer, Progress::player));
    public static final Goal SAME_PLAYER = Goal.of(Need.when(Progress::player).sameAs(Progress::keptPlayer));
    public static final Goal NOTHING_KEPT = Goal.of(Need.when(Progress::keptPlayer).isUnset());

    private Goals() {}
}
