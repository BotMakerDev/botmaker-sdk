package samplebot.plugins.com_github_botmakerdev.botmaker_sdk;

import com.botmaker.sdk.api.values.SdkValue;
import com.botmaker.sdk.api.text.Words;

/** The texts this bot types or reads, one constant each, as {@link Pictures} holds its pictures. */
@SdkValue(SdkValue.Id.TEXTS)
public final class Texts {

    public static final Words GUILD = Words.of("Guild");
    public static final Words SHOP = Words.of("Shop");
    public static final Words SOUND = Words.of("Sound");

    private Texts() {}
}
