package samplebot.plugins.com_github_botmakerdev.botmaker_sdk;

import samplebot.Login;
import samplebot.SampleBot;
import samplebot.calls.Bots;
import samplebot.params.bot.Choices;
import samplebot.params.bot.Progress;

import com.botmaker.sdk.api.values.SdkValue;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.plan.Reset;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Axes;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Caption;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Gesture;
import com.botmaker.sdk.api.screens.Group;
import com.botmaker.sdk.api.screens.GroupSetup;
import com.botmaker.sdk.api.screens.Inside;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Place;
import com.botmaker.sdk.api.screens.NeedsYou;
import com.botmaker.sdk.api.screens.Readout;
import com.botmaker.sdk.api.screens.Retry;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Scroll;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.ShapeField;
import com.botmaker.sdk.api.screens.State;
import com.botmaker.sdk.api.signin.Refusal;
import com.botmaker.sdk.api.text.DigitSet;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/**
 * The game's screens, one class and one constant each, kept by <i>🗺 Screens</i>: one use of each kind of input,
 * readout and setup the map has, so a change to any of them is checked against a bot.
 */
@SdkValue(SdkValue.Id.SCREEN_MAP)
public final class Screens {

    public static final class Home extends Screen {
        public final Button collect = Button.of(Pictures.COLLECT).tried().free().occasional()
                .looks(List.of(Look.of(Pictures.COLLECT_BADGE, States.Presses.BADGE)));
        public final Button battle = Button.of(Pictures.BATTLE).tried().free().gesture(Gesture.DOUBLE).marking();
        public final TextField search = TextField.of(Pictures.SEARCH).types(Texts.GUILD).free().clearing().submitting();
        public final TextField email = TextField.of(Pictures.SEARCH).typesParameter(Login::email).free().submitting();
        public final TextField password = TextField.of(Pictures.SEARCH).typesSecret(Login::password).free().submitting()
                .when(Need.when(Login::password).isSet());
        public final Button avatar = Button.beside(Pictures.GOLD_ICON, -1.5, 0).free().hold(Duration.ofMillis(900));
        public final Custom solve = Custom.of(SampleBot::solvePuzzle).free().occasional();
        public final Do claim = Do.press(collect).serves(Goals.CLAIMED_TODAY).first()
                .daily(Reset.daily(LocalTime.of(5, 0)).in(ZoneId.of("Europe/Paris"))).checks(Condition.of(SampleBot::shopOpen)).onFail(Retry.again(2))
                .takes(Duration.ofSeconds(3));
        public final Do solved = Do.press(solve).needs(Goals.SHOP_OPEN)
                .needs(Condition.of(SampleBot::shopOpen)).last().over(() -> Screens.HOME.claim).once()
                .until(Condition.of(SampleBot::shopOpen));
        public final Do glance = Do.press(avatar).onSight().every(Duration.ofMinutes(10));
        public final Do signIn = Do.press(email).once().then(Bots.GOOGLE_CHOOSE_ACCOUNT)
                .ifShown(Texts.SOUND).answeredBy(Bots.GOOGLE_CHOOSE_ACCOUNT);
        public final Button shop = Button.of(Caption.of(Texts.SHOP, Area.of(Pictures.GOLD_ICON, 2, -0.5, 6, 2))).tried()
                .free().when(Condition.of(SampleBot::shopOpen));
        public final Readout gold = Readout.digits(Area.of(Pictures.GOLD_ICON, 1.2, 0, 3, 1),
                new DigitSet("src/main/resources/digits/gold")).subject().into(Progress::gold)
                .staleAfter(Duration.ofMinutes(30));
        public final Readout title = Readout.text(Area.of(Pictures.GOLD_ICON, 0, 1.5, 7.5, 1)).into(Progress::player);

        @Override
        public Setup setup() {
            return Setup.named("Home").ready();
        }
    }

    public static final class Shop extends Screen {
        public final Button item = Button.of(Pictures.ITEM).dragsOnto(Pictures.BAG).dragTime(Duration.ofMillis(500))
                .free();
        public final Button buy = Button.of(Pictures.BUY).place(Place.below(Pictures.ITEM)).repeated()
                .spends(Progress::gold).when(Need.when(Progress::gold).atLeast(5))
                .looks(List.of(Look.of(Pictures.BUY_MAXED, States.Blocks.MAXED)));
        public final Button itemsTab = Button.of(Pictures.ITEMS_TAB).tried().free().unlike(List.of(Pictures.BUY));
        public final Button info = Button.of(Pictures.GOLD_ICON).tried().free();
        public final Mark bag = Mark.of(Pictures.BAG);
        public final Mark title = Mark.of(Caption.of(Texts.SHOP, Area.of(Pictures.ITEMS_TAB, -3, 0, 2.5, 1)));
        public final Mark noBattle = Mark.of(Pictures.BATTLE).absent();

        @Override
        public Setup setup() {
            return Setup.named("Shop")
                    .from(HOME.shop)
                    .takes(Duration.ofSeconds(2));
        }
    }

    /** An item's window, over the shop: {@link Shop#info} opens it, and it closes back to what it covers. */
    public static final class ItemInfo extends Screen {
        public final Button close = Button.of(Pictures.COLLECT).tried().free();
        public final Mark buy = Mark.of(Pictures.BUY_MAXED);

        @Override
        public Setup setup() {
            return Setup.named("Item info").overlay().from(SHOP.info).back(ITEM_INFO.close);
        }
    }

    public static final class Items extends Screen {
        public final Mark item = Mark.of(Pictures.ITEM);

        @Override
        public Setup setup() {
            return Setup.named("Items").from(SHOP.itemsTab).tab();
        }
    }

    public static final class Settings extends Screen {
        public final Scrolling apps = Scrolling.of(Area.ofFrame(0, 0.15, 1, 0.85), Scroll.wheel(-3))
                .axes(Axes.VERTICAL).tall(2.5).element(Elements.SETTINGS_LIST)
                .places(List.of(Inside.of(Elements.VOLUME, 0.5, 1.2), Inside.of(Elements.RECENT_APP, 0.5, 1.8, 0.96, 0.08)));
        public final Button sound = Button.of(Elements.SOUND).tried().free();
        public final Readout volume = Readout.element(Elements.VOLUME).into(Progress::soundShown);
        public final Button recentApp = Button.of(Elements.RECENT_APP).free().repeated();
        public final Do openApp = Do.pressFirstSaying(Choices::apps, recentApp);
        public final Readout recent = Readout.element(Elements.RECENT_APP)
                .fields(ShapeField.of(Shapes.RecentApp::name, Readout.element(Elements.APP_NAME)),
                        ShapeField.of(Shapes.RecentApp::lastOpened, Readout.element(Elements.APP_SUMMARY)))
                .into(Progress::recentApps);
        public final Mark list = Mark.of(Elements.SETTINGS_LIST);

        @Override
        public Setup setup() {
            return Setup.named("Settings").from(HOME.collect).allCut().has(List.of(NAV_BAR)).selected(NAV_BAR.home);
        }
    }

    /** A reward the game shows over any screen: no input opens it. */
    public static final class Reward extends Screen {
        public final Button take = Button.of(Pictures.COLLECT).tried().free().marking();

        @Override
        public Setup setup() {
            return Setup.named("Reward").overlay().back(REWARD.take);
        }
    }

    public static final class NavBar extends Group {
        public final Button home = Button.of(Pictures.GOLD_ICON)
                .looks(List.of(Look.of(Pictures.COLLECT_BADGE, State.SELECTED)));
        public final Mark bar = Mark.of(Pictures.BAG);

        @Override
        public GroupSetup setup() {
            return GroupSetup.named("Nav bar").back(NAV_BAR.home).notes("Shown under every page.");
        }
    }

    public static final class CheckPhone extends Screen {
        @Override
        public Setup setup() {
            return Setup.named("Check your phone").from(HOME.email).needsYou(NeedsYou.ELSEWHERE)
                    .says("Tap the number on your phone");
        }
    }

    public static final class WrongPassword extends Screen {
        @Override
        public Setup setup() {
            return Setup.named("Wrong password").from(HOME.password).refuses(Refusal.WRONG_PASSWORD);
        }
    }

    public static final Home HOME = new Home();
    public static final Shop SHOP = new Shop();
    public static final ItemInfo ITEM_INFO = new ItemInfo();
    public static final Items ITEMS = new Items();
    public static final Settings SETTINGS = new Settings();
    public static final Reward REWARD = new Reward();
    public static final NavBar NAV_BAR = new NavBar();
    public static final CheckPhone CHECK_PHONE = new CheckPhone();
    public static final WrongPassword WRONG_PASSWORD = new WrongPassword();

    private Screens() {}
}
