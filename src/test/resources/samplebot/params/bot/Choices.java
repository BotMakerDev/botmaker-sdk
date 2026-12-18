package samplebot.params.bot;

import com.botmaker.bot.params.Param;

import java.util.List;

/** What the person running the bot chooses, and may change while it runs. */
@Param
public class Choices {

    /** The recent app to open, by the name its row shows: the user's own. */
    @SampleBotParam(SampleBotParam.Id.APP)
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public String app() { return ""; }

    /** The recent apps to open, by the words their rows show, first first; the run asks when none is shown. */
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public List<String> apps() { return List.of(); }
}
