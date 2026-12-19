package samplebot.params.bot;

import com.botmaker.bot.params.Choice;

/** Where a list parameter's entries are picked from: the rows a run saw. Named in full: this package has a Choices. */
@com.botmaker.bot.params.Choices
public class Offered {

    public Choice<String> apps() {
        return Choice.from(Progress::seenApps).ranks(Choices::apps);
    }
}
