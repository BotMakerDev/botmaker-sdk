package samplebot.params.bot;

import com.botmaker.bot.params.Facts;
import com.botmaker.bot.params.Param;
import samplebot.plugins.com_github_botmakerdev.botmaker_sdk.Shapes;

import java.util.List;

/** What the game showed, kept between runs: each kind of fact once, read where the map's readouts say. */
@Param
@Facts
public class Progress {

    @SampleBotParam(SampleBotParam.Id.GOLD)
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public int gold() { return 0; }

    @SampleBotParam(SampleBotParam.Id.PLAYER)
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public String player() { return ""; }

    /** Every recent app a row showed, first seen first: what the Parameters window offers for Choices::apps. */
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public List<String> seenApps() { return List.of(); }

    /** The player kept the first time NAMED_KEPT held; no readout feeds it. */
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public String keptPlayer() { return ""; }

    @SampleBotParam(SampleBotParam.Id.SOUND_SHOWN)
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public boolean soundShown() { return false; }

    @SampleBotParam(SampleBotParam.Id.RESTED)
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public boolean rested() { return false; }

    /** The user's own: each recent app, its row read whole. */
    @SampleBotParam(SampleBotParam.Id.RECENT_APPS)
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public List<Shapes.RecentApp> recentApps() { return List.of(); }
}
