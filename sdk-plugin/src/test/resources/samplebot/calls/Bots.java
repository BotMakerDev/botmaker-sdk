package samplebot.calls;

import com.botmaker.bot.calls.CalledBot;

/** The bots this bot calls, as the host writes them from the pom's links. */
public final class Bots {

    private Bots() {}

    public static final CalledBot GOOGLE_CHOOSE_ACCOUNT = CalledBot.from("com.github.botmakerdev:GoogleChooseAccount:0.1.0");
}
