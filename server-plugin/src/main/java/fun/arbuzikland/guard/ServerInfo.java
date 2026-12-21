package fun.arbuzikland.guard;

import com.google.gson.JsonObject;
import fun.arbuzikland.api.ArbuzikApi;
import fun.arbuzikland.api.claim.ClaimsApi;
import fun.arbuzikland.api.economy.Currency;
import fun.arbuzikland.api.economy.EconomyApi;
import fun.arbuzikland.api.rank.RankInfo;
import fun.arbuzikland.api.rank.RanksApi;
import fun.arbuzikland.api.rank.RoleInfo;
import org.bukkit.Bukkit;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Ранг, монеты, ломтики и приваты из общего API плагинов (ArbuzikLand_Core). Ядра может не быть,
 * поэтому сначала available(): до него классы API не загружаются.
 */
final class ServerInfo {
    static final List<String> KEYS = List.of("rank", "rankColor", "rankIcon", "coins", "slices", "claims");

    boolean available() {
        return Bukkit.getPluginManager().isPluginEnabled("ArbuzikLand_Core");
    }

    void addTo(JsonObject o, UUID player) {
        if (ArbuzikApi.has(RanksApi.class)) {
            // Как в Esc и в TAB: роль (админ, ютубер…) важнее ранга.
            Optional<RoleInfo> role = ArbuzikApi.ranks().role(player);
            RankInfo rank = ArbuzikApi.ranks().rank(player);
            o.addProperty("rank", role.map(RoleInfo::name).orElse(rank.name()));
            o.addProperty("rankColor", role.map(RoleInfo::color).orElse(rank.color()));
            o.addProperty("rankIcon", role.map(RoleInfo::glyph).orElse(rank.glyph()));
        }
        addBalance(o, player);
        if (ArbuzikApi.has(ClaimsApi.class)) o.addProperty("claims", ArbuzikApi.claims().claimsOf(player).size());
    }

    void addBalance(JsonObject o, UUID player) {
        EconomyApi economy = ArbuzikApi.economy();
        if (economy.ready(Currency.COINS)) o.addProperty("coins", economy.balance(player, Currency.COINS));
        if (economy.ready(Currency.SLICES)) o.addProperty("slices", economy.balance(player, Currency.SLICES));
    }
}
