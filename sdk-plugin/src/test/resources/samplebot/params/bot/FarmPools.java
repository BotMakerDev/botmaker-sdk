package samplebot.params.bot;

import com.botmaker.bot.pools.Pool;
import com.botmaker.bot.pools.Pools;

/** What several runs at once are dealt from: each run its own account. */
@Pools
public class FarmPools {

    public Pool<String> accounts() {
        return Pool.of("account-1@example.com", "account-2@example.com").fills(Farm::account);
    }
}
