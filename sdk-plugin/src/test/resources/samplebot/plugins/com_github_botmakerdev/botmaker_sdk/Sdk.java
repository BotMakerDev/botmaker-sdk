package samplebot.plugins.com_github_botmakerdev.botmaker_sdk;

import com.botmaker.sdk.api.bot.GameUpdates;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.bot.GameVm;
import com.botmaker.sdk.api.bot.Launcher;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.api.bot.Renderer;
import com.botmaker.sdk.api.values.SdkValue;
import com.botmaker.sdk.api.bot.Run;
import com.botmaker.sdk.api.plan.Plan;
import com.botmaker.sdk.api.screens.Shade;
import com.botmaker.sdk.api.screens.Shades;
import com.botmaker.sdk.api.screens.State;

import java.util.List;

/** The BotMaker SDK's values for this bot, each an {@code @SdkValue} the SDK reads off this class. */
public final class Sdk {

    @SdkValue(SdkValue.Id.LAUNCH_TARGETS)
    public static List<Launcher> launchTargets() {
        return List.of(Launcher.of("steam:1145350"));
    }

    @SdkValue(SdkValue.Id.REFERENCE_DEVICE)
    public static ReferenceVersion referenceDevice() {
        return ReferenceVersion.NONE;
    }

    @SdkValue(SdkValue.Id.RENDERER)
    public static Renderer renderer() {
        return Renderer.EXACT;
    }

    @SdkValue(SdkValue.Id.KEEPS_STATE)
    public static boolean keepsState() {
        return false;
    }

    @SdkValue(SdkValue.Id.MAPPED_ON)
    public static List<GameVersion> mappedOn() {
        return List.of(GameVersion.of("com.example.game", 41, "1.4.1").upTo(43).upToName("1.4.3")
                .signedBy("0f0eb7c9a2056e9a2bf02c6f2e606d27bf7fc77db0535554388c4bec38bbaee7"));
    }

    @SdkValue(SdkValue.Id.GAME_UPDATES)
    public static GameUpdates gameUpdates() {
        return GameUpdates.FOLLOWS_LATEST;
    }

    @SdkValue(SdkValue.Id.VM)
    public static GameVm vm() {
        return GameVm.of("");
    }

    @SdkValue(SdkValue.Id.RUN)
    public static Run run() {
        return Run.of().notes("Gold is the yellow coin; never press Reset.");
    }

    @SdkValue(SdkValue.Id.SETUP_PLAN)
    public static Plan setupPlan() {
        return Plan.NONE;
    }

    @SdkValue(SdkValue.Id.SHADES)
    public static Shades shades() {
        return Shades.of(new Shade(Shade.Kind.DIM, new Shade.Channels(0.45, 0.45, 0.45), new Shade.Channels(0, 0, 0),
                0.08, Shade.Cause.GAME, State.DISABLED, new Shade.Geometry(0, 1.0, 1.0, 0, 0)),
                new Shade(Shade.Kind.SCALE, new Shade.Channels(1, 1, 1), new Shade.Channels(0, 0, 0), 0.04,
                        Shade.Cause.HOVER, State.NORMAL, new Shade.Geometry(0, 1.1, 1.1, 0, 0)));
    }

    private Sdk() {}
}
