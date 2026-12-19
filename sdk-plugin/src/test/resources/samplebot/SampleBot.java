package samplebot;

import samplebot.params.Parameters;
import samplebot.plugins.com_github_botmakerdev.botmaker_sdk.Sdk;
import com.botmaker.sdk.api.bot.Bot;

/**
 * A bot shaped as Studio writes one, compiled by {@code SampleBotCompileTest} against the SDK under test: an
 * {@code api.*} change that breaks a bot fails the SDK's own tests. Test data only; nothing ships it.
 *
 * <p>A plan of goals deciding what the run does next ({@code Plans.java} and {@code Goals.java} in {@code plugins/}),
 * the run's values ({@code Sdk.java} beside it), the pictures, texts and screens Studio keeps, the bot's own steps
 * ({@code Collect}, {@code Battle}, {@code Rest}), and the parameters.
 */
public final class SampleBot {

    private SampleBot() {}

    public static void main(String[] args) {
        Bot.run(Sdk.class);
    }

    /** Whether the shop is open today — the shop button's {@code .when(Condition.of(SampleBot::shopOpen))}. */
    public static boolean shopOpen() {
        return true;
    }

    /** The bot's own Java as an input — Home's {@code solve}, {@code Custom.of(SampleBot::solvePuzzle)}. */
    public static void solvePuzzle() {
    }

    /** Whether a step that has not got anywhere yet should keep trying, by {@link Parameters#maxAttempts}. */
    static boolean keepTrying(int attempt) {
        return attempt < Parameters.maxAttempts;
    }
}
