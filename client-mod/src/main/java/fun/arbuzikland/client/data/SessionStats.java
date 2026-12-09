package fun.arbuzikland.client.data;

import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.packet.c2s.play.ClientStatusC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.stat.StatHandler;
import net.minecraft.stat.Stats;
import net.minecraft.util.Identifier;

/**
 * Статистика «за эту сессию» — без серверного плагина, из ванильной статистики игрока.
 * При входе запрашиваем статистику; первый ответ — точка отсчёта, дальше показываем разницу.
 */
public final class SessionStats {
    private SessionStats() {}

    public record Snapshot(int mobKills, int playerKills, int deaths, int mined, long distanceCm) {}

    private static final Identifier[] DISTANCE = {
            Stats.WALK_ONE_CM, Stats.SPRINT_ONE_CM, Stats.CROUCH_ONE_CM, Stats.SWIM_ONE_CM,
            Stats.WALK_ON_WATER_ONE_CM, Stats.WALK_UNDER_WATER_ONE_CM, Stats.CLIMB_ONE_CM,
            Stats.BOAT_ONE_CM, Stats.HORSE_ONE_CM, Stats.MINECART_ONE_CM, Stats.AVIATE_ONE_CM,
            Stats.PIG_ONE_CM, Stats.STRIDER_ONE_CM, Stats.HAPPY_GHAST_ONE_CM, Stats.NAUTILUS_ONE_CM
    };

    private static Snapshot baseline = null;
    private static Snapshot latest = null;
    public static long joinedAt = 0;

    public static void onJoin() {
        baseline = null;
        latest = null;
        joinedAt = System.currentTimeMillis();
        request();
    }

    public static void request() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new ClientStatusC2SPacket(ClientStatusC2SPacket.Mode.REQUEST_STATS));
        }
    }

    /** Вызывается миксином после пакета статистики (главный поток). */
    public static void onStatsReceived() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        Snapshot s = read(mc.player.getStatHandler());
        if (baseline == null) baseline = s;
        latest = s;
    }

    private static Snapshot read(StatHandler h) {
        int mined = 0;
        for (Block b : Registries.BLOCK) mined += h.getStat(Stats.MINED, b);
        long dist = 0;
        for (Identifier id : DISTANCE) dist += h.getStat(Stats.CUSTOM.getOrCreateStat(id));
        return new Snapshot(
                h.getStat(Stats.CUSTOM.getOrCreateStat(Stats.MOB_KILLS)),
                h.getStat(Stats.CUSTOM.getOrCreateStat(Stats.PLAYER_KILLS)),
                h.getStat(Stats.CUSTOM.getOrCreateStat(Stats.DEATHS)),
                mined, dist);
    }

    /** Разница с началом сессии; null — сервер ещё не ответил. */
    public static Snapshot session() {
        if (baseline == null || latest == null) return null;
        return new Snapshot(latest.mobKills - baseline.mobKills, latest.playerKills - baseline.playerKills,
                latest.deaths - baseline.deaths, latest.mined - baseline.mined, latest.distanceCm - baseline.distanceCm);
    }

    public static long sessionMillis() {
        return joinedAt == 0 ? 0 : System.currentTimeMillis() - joinedAt;
    }
}
