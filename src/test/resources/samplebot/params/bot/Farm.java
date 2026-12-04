package samplebot.params.bot;

import com.botmaker.bot.params.Param;
import com.botmaker.bot.secrets.Secret;
import samplebot.Login;

/** The game account a run plays: one run alone plays this one, several are each dealt one by {@link FarmPools}. */
@Param
public class Farm {

    @SampleBotParam(SampleBotParam.Id.ACCOUNT)
    public String account() { return "account-1@example.com"; }

    /** The game's password, a secret this PC keeps: the bot names it, BotMaker types it. */
    @SampleBotParam(SampleBotParam.Id.PASSWORD)
    public Secret password() { return Secret.of("farm password"); }

    /** The login a sign-in screen types, its parts named by the record's methods. */
    @SampleBotParam(SampleBotParam.Id.LOGIN)
    public Login login() { return new Login("farm@example.com", Secret.of("farm password"), Secret.of("")); }
}
