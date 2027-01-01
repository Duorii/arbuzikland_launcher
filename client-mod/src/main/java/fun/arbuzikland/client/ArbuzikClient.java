package fun.arbuzikland.client;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.RankStyles;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.data.SessionStats;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.hud.ArbuzHud;
import fun.arbuzikland.client.net.FriendsPayload;
import fun.arbuzikland.client.net.GiftsPanelPayload;
import fun.arbuzikland.client.net.HudActionPayload;
import fun.arbuzikland.client.net.HudPayload;
import fun.arbuzikland.client.net.ChatGlyphsPayload;
import fun.arbuzikland.client.net.BarmanGlyphsPayload;
import fun.arbuzikland.client.net.RtpGlyphsPayload;
import fun.arbuzikland.client.net.CafeActionPayload;
import fun.arbuzikland.client.net.CafeGlyphsPayload;
import fun.arbuzikland.client.net.CafeStatePayload;
import fun.arbuzikland.client.net.FishingMenuGlyphsPayload;
import fun.arbuzikland.client.net.HelpGlyphsPayload;
import fun.arbuzikland.client.net.NavGlyphsPayload;
import fun.arbuzikland.client.net.HoloNeonPayload;
import fun.arbuzikland.client.net.MusicGlyphsPayload;
import fun.arbuzikland.client.net.MenuStatePayload;
import fun.arbuzikland.client.net.RanksPayload;
import fun.arbuzikland.client.net.RestartPayload;
import fun.arbuzikland.client.render.MagicCircle;
import fun.arbuzikland.client.render.RankTrail;
import fun.arbuzikland.client.hud.RestartToast;
import fun.arbuzikland.client.hud.CombatHud;
import fun.arbuzikland.client.net.PvpPayload;
import fun.arbuzikland.client.net.QuestsActionPayload;
import fun.arbuzikland.client.net.QuestsStatePayload;
import fun.arbuzikland.client.screen.CafeScreen;
import fun.arbuzikland.client.screen.FriendsScreen;
import fun.arbuzikland.client.screen.QuestsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Arbuzik Land Client — интерфейс сервера: арбузное меню паузы (первый этап),
 * дальше — настройки, экраны загрузки/отключения, меню сервера и HUD.
 *
 * Мод только про интерфейс: никаких игровых преимуществ, всё честно для всех.
 */
public final class ArbuzikClient implements ClientModInitializer {
    public static final String MOD_ID = "arbuzik-client";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);
    public static final String VERSION = FabricLoader.getInstance().getModContainer(MOD_ID)
            .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");

    public static final String SITE = "https://arbuzikland.fun";

    @Override
    public void onInitializeClient() {
        ClientConfig.load();

        PayloadTypeRegistry.playS2C().register(MenuStatePayload.ID, MenuStatePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(MenuStatePayload.ID, (payload, context) -> ServerState.applyServerJson(payload.json()));

        PayloadTypeRegistry.playS2C().register(HudPayload.ID, HudPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(HudActionPayload.ID, HudActionPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(HudPayload.ID, (payload, context) -> HudState.apply(payload.json()));
        PayloadTypeRegistry.playS2C().register(FriendsPayload.ID, FriendsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(FriendsPayload.ID, (payload, context) -> FriendsScreen.apply(payload.json()));
        ArbuzHud.register();

        // метка для плагина чата: у клиента есть глифы arbuzik-client:chat (см. ChatGlyphsPayload)
        PayloadTypeRegistry.playS2C().register(ChatGlyphsPayload.ID, ChatGlyphsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(ChatGlyphsPayload.ID, (payload, context) -> { });
        // и ещё одна: в шрифте чата есть плашка про подарки на спавне (см. GiftsPanelPayload)
        PayloadTypeRegistry.playS2C().register(GiftsPanelPayload.ID, GiftsPanelPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(GiftsPanelPayload.ID, (payload, context) -> { });

        // метка для плагина меню: есть рисунки окон /help и /recept (см. HelpGlyphsPayload)
        PayloadTypeRegistry.playS2C().register(HelpGlyphsPayload.ID, HelpGlyphsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(HelpGlyphsPayload.ID, (payload, context) -> { });
        // и ещё одна: есть карточки нового окна /menu (см. NavGlyphsPayload)
        PayloadTypeRegistry.playS2C().register(NavGlyphsPayload.ID, NavGlyphsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(NavGlyphsPayload.ID, (payload, context) -> { });
        // метка для плагина рыбалки: есть рисунки рыбного кафе (см. CafeGlyphsPayload)
        PayloadTypeRegistry.playS2C().register(CafeGlyphsPayload.ID, CafeGlyphsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CafeGlyphsPayload.ID, (payload, context) -> { });
        // ещё одна метка рыбалки: есть полупрозрачные окна и древо навыков (см. FishingMenuGlyphsPayload)
        PayloadTypeRegistry.playS2C().register(FishingMenuGlyphsPayload.ID, FishingMenuGlyphsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(FishingMenuGlyphsPayload.ID, (payload, context) -> { });
        // само кафе: сервер присылает заказы, мод рисует окно и сообщает о нажатиях (см. CafeScreen)
        PayloadTypeRegistry.playS2C().register(CafeStatePayload.ID, CafeStatePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(CafeActionPayload.ID, CafeActionPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(CafeStatePayload.ID, (payload, context) -> CafeScreen.apply(payload.json()));
        // задания Деда Арбузыча (ArbuzikLand_Quests): окно с картинками (см. QuestsScreen)
        PayloadTypeRegistry.playS2C().register(QuestsStatePayload.ID, QuestsStatePayload.CODEC);
        PayloadTypeRegistry.playC2S().register(QuestsActionPayload.ID, QuestsActionPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(QuestsStatePayload.ID, (payload, context) -> QuestsScreen.apply(payload.json()));
        // метка для плагина музыки: есть рисунки окна /music (см. MusicGlyphsPayload)
        PayloadTypeRegistry.playS2C().register(MusicGlyphsPayload.ID, MusicGlyphsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(MusicGlyphsPayload.ID, (payload, context) -> { });
        // метка для плагина бармена: есть рисунки стойки (см. BarmanGlyphsPayload)
        PayloadTypeRegistry.playS2C().register(BarmanGlyphsPayload.ID, BarmanGlyphsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(BarmanGlyphsPayload.ID, (payload, context) -> { });
        // метка для плагина телепорта: есть рисунки окна /rtp (см. RtpGlyphsPayload)
        PayloadTypeRegistry.playS2C().register(RtpGlyphsPayload.ID, RtpGlyphsPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(RtpGlyphsPayload.ID, (payload, context) -> { });
        // метка для ядра: есть рамки голограмм (см. HoloNeonPayload)
        PayloadTypeRegistry.playS2C().register(HoloNeonPayload.ID, HoloNeonPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(HoloNeonPayload.ID, (payload, context) -> { });

        PayloadTypeRegistry.playS2C().register(RestartPayload.ID, RestartPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(RestartPayload.ID, (payload, context) -> RestartToast.apply(payload.json()));
        RestartToast.register();

        // режим боя (ArbuzikLand_PvP): рисованный отсчёт сверху по центру
        PayloadTypeRegistry.playS2C().register(PvpPayload.ID, PvpPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(PvpPayload.ID, (payload, context) -> CombatHud.apply(payload.json()));
        CombatHud.register();

        // ранги (ArbuzikLand_Ranks): у кого какая походка, частицы и круг чар
        PayloadTypeRegistry.playS2C().register(RanksPayload.ID, RanksPayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(RanksPayload.ID, (payload, context) -> RankStyles.apply(payload.json()));
        MagicCircle.register();
        RankTrail.register();

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            SessionStats.onJoin();
            ServerState.refreshAsync();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ServerState.onDisconnect();
            HudState.onDisconnect();
            RestartToast.onDisconnect();
            CombatHud.onDisconnect();
            RankStyles.onDisconnect();
        });

        LOG.info("Arbuzik Land Client {} — арбузы на месте 🍉", VERSION);
    }
}
