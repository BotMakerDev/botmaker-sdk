package samplebot.params.bot;

import com.botmaker.bot.params.Param;
import com.botmaker.sdk.api.signin.GoogleAccount;

/** The Google account a run signs in with: several runs at once are each dealt one of this PC's book's. */
@Param
public class Google {

    @SampleBotParam(SampleBotParam.Id.GOOGLE_ACCOUNT)
    public GoogleAccount account() { return GoogleAccount.of("farm@gmail.com"); }
}
