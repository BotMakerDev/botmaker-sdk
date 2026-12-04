package samplebot.params.bot;

import com.botmaker.bot.params.Param;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The id of each of the bot's own parameters: one constant per parameter, kept when its method is renamed. */
@Param.Marker
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface SampleBotParam {

    Id value();

    enum Id {
        ACCOUNT,
        PASSWORD,
        LOGIN,
        GOOGLE_ACCOUNT,
        APP,
        GOLD,
        PLAYER,
        SOUND_SHOWN,
        RESTED,
        RECENT_APPS
    }
}
