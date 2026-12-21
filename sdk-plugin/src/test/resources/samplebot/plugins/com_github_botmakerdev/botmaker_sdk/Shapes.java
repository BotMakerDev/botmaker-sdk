package samplebot.plugins.com_github_botmakerdev.botmaker_sdk;

import com.botmaker.sdk.api.values.SdkValue;

/** The shapes of the user's own data the app shows, each a record a readout reads row by row. */
@SdkValue(SdkValue.Id.SHAPES)
public final class Shapes {

    /** One recently opened app: its name and when it was last opened. */
    public record RecentApp(String name, String lastOpened) {}

    private Shapes() {}
}
