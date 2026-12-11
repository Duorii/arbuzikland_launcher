package fun.arbuzikland.client.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryOps;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Предпросмотр рыбалки (ArbuzikLand_Fishing): окна-сундуки 9×6 с рисованными фонами и предметами,
 * шкала подсечки над хотбаром и полоса улова. Описание — JSON (ARBUZIK_FISHING=путь,
 * генерирует tools/preview_screens.py плагина).
 */
public class FishingScreenshots implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String path = System.getenv("ARBUZIK_FISHING");
        if (path == null) return;
        JsonArray screens;
        try {
            screens = JsonParser.parseString(Files.readString(Path.of(path))).getAsJsonArray();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(4);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            ctx.getInput().resizeWindow(1920, 1080);
            sp.getServer().runCommand("time set 1000");
            sp.getServer().runCommand("give @a minecraft:fishing_rod");
            for (String g : new String[]{"string 1", "cod 3", "melon_slice 12"}) {
                sp.getServer().runCommand("give @a minecraft:" + g);
            }
            ctx.waitTicks(20);
            for (JsonElement el : screens) {
                JsonObject s = el.getAsJsonObject();
                String name = s.get("name").getAsString();
                ctx.runOnClient(mc -> mc.setScreen(null));
                ctx.waitTicks(2);
                ServerBossBar[] bar = new ServerBossBar[1];
                sp.getServer().runOnServer(server -> {
                    var ops = RegistryOps.of(JsonOps.INSTANCE, server.getRegistryManager());
                    ServerPlayerEntity pl = server.getPlayerManager().getPlayerList().get(0);
                    if (s.has("items")) {
                        Text title = TextCodecs.CODEC.parse(ops, s.get("title")).getOrThrow();
                        SimpleInventory inv = new SimpleInventory(54);
                        for (Map.Entry<String, JsonElement> e : s.getAsJsonObject("items").entrySet()) {
                            ItemStack st = ItemStack.CODEC.parse(ops, e.getValue()).getOrThrow();
                            inv.setStack(Integer.parseInt(e.getKey()), st);
                        }
                        pl.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                                (id, pinv, p) -> new GenericContainerScreenHandler(ScreenHandlerType.GENERIC_9X6, id, pinv, inv, 6), title));
                    } else {
                        Text ab = TextCodecs.CODEC.parse(ops, s.get("actionbar")).getOrThrow();
                        Text bt = TextCodecs.CODEC.parse(ops, s.get("bossbar")).getOrThrow();
                        bar[0] = new ServerBossBar(bt, BossBar.Color.valueOf(s.get("color").getAsString().toUpperCase(java.util.Locale.ROOT)), BossBar.Style.NOTCHED_10);
                        bar[0].setPercent(s.get("progress").getAsFloat());
                        bar[0].addPlayer(pl);
                        pl.sendMessage(ab, true);
                    }
                });
                ctx.waitTicks(4);
                ctx.runOnClient(mc -> {
                    mc.getToastManager().clear();
                    mc.inGameHud.getChatHud().clear(false);
                });
                if (s.has("hover")) {
                    JsonArray h = s.getAsJsonArray("hover");
                    ctx.getInput().setCursorPos(h.get(0).getAsDouble(), h.get(1).getAsDouble());
                } else {
                    ctx.getInput().setCursorPos(1900, 1060);
                }
                waitReal(ctx, 0.5);
                ctx.takeScreenshot("fishing-" + name);
                if (bar[0] != null) {
                    sp.getServer().runOnServer(server -> bar[0].clearPlayers());
                }
            }
        }
    }

    private static void waitReal(ClientGameTestContext ctx, double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
