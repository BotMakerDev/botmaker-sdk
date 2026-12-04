package samplebot.params.bot;

import com.botmaker.bot.params.Param;

/** What the person running the bot chooses, and may change while it runs. */
@Param
public class Choices {

    /** The recent app to open, by the name its row shows: the user's own. */
    @SampleBotParam(SampleBotParam.Id.APP)
    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public String app() { return ""; }
}
