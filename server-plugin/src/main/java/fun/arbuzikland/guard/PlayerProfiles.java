package fun.arbuzikland.guard;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import fr.xephi.authme.api.v3.AuthMeApi;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Statistic;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.plugin.Plugin;
import org.bukkit.profile.PlayerTextures;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Игрок таким, каким его видит сервер: статистика, ранг, баланс, скин, броня и предмет в руке.
 * Отсюда берёт данные профиль в лаунчере, поэтому числа и персонаж в нём те же, что в Esc на сервере.
 *
 * Снимок игрока в сети делается раз в минуту и при выходе и хранится в profiles/&lt;uuid&gt;.json,
 * чтобы профиль открывался и когда игрок не в игре. Числа отдаём «сырыми» (тики, сантиметры),
 * подписи и единицы — дело лаунчера.
 */
final class PlayerProfiles implements Listener {
    private static final long REFRESH_MS = 60_000;

    /** Как «Пройдено» в моде arbuzik-client (ArbuzStatsScreen.DISTANCE): числа обязаны совпадать. */
    private static final List<Statistic> DISTANCE = List.of(
            Statistic.WALK_ONE_CM, Statistic.SPRINT_ONE_CM, Statistic.CROUCH_ONE_CM, Statistic.SWIM_ONE_CM,
            Statistic.WALK_ON_WATER_ONE_CM, Statistic.WALK_UNDER_WATER_ONE_CM, Statistic.CLIMB_ONE_CM,
            Statistic.BOAT_ONE_CM, Statistic.HORSE_ONE_CM, Statistic.MINECART_ONE_CM, Statistic.AVIATE_ONE_CM,
            Statistic.PIG_ONE_CM, Statistic.STRIDER_ONE_CM, Statistic.HAPPY_GHAST_ONE_CM, Statistic.NAUTILUS_ONE_CM);
    /** Имя в ответе → счётчик. Те же плитки, что на экране «Статистика» в Esc. */
    private static final Map<String, Statistic> SINGLE = Map.of(
            "playtime", Statistic.PLAY_ONE_MINUTE, // несмотря на имя — тики
            "jumps", Statistic.JUMP,
            "deaths", Statistic.DEATHS,
            "mobKills", Statistic.MOB_KILLS,
            "playerKills", Statistic.PLAYER_KILLS,
            "damageDealt", Statistic.DAMAGE_DEALT,
            "damageTaken", Statistic.DAMAGE_TAKEN,
            "fish", Statistic.FISH_CAUGHT,
            "trades", Statistic.TRADED_WITH_VILLAGER);
    private static final Map<EquipmentSlot, String> SLOTS = Map.of(
            EquipmentSlot.HEAD, "head", EquipmentSlot.CHEST, "chest", EquipmentSlot.LEGS, "legs",
            EquipmentSlot.FEET, "feet", EquipmentSlot.HAND, "hand", EquipmentSlot.OFF_HAND, "offhand");

    private final Plugin plugin;
    private final Path folder;
    /** Куда ещё отдать свежий снимок: на боевом сервере — бэкенду. */
    private final Consumer<JsonObject> sink;
    private final ServerInfo info = new ServerInfo();
    /** Последние снимки тех, кто в сети. */
    private final Map<UUID, JsonObject> captured = new HashMap<>();
    private final ExecutorService disk = Executors.newSingleThreadExecutor(r -> new Thread(r, "ArbuzikGuard-profiles"));
    private final Material[] blocks = Arrays.stream(Material.values()).filter(m -> !m.isLegacy() && m.isBlock()).toArray(Material[]::new);
    private final Material[] items = Arrays.stream(Material.values()).filter(m -> !m.isLegacy() && m.isItem()).toArray(Material[]::new);

    PlayerProfiles(Plugin plugin, Consumer<JsonObject> sink) throws IOException {
        this.plugin = plugin;
        this.sink = sink;
        this.folder = Files.createDirectories(plugin.getDataFolder().toPath().resolve("profiles"));
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // Не больше одного игрока за раз: подсчёт добытых блоков перебирает все виды блоков.
        Bukkit.getScheduler().runTaskTimer(plugin, this::refreshNext, 100L, 5L);
    }

    /** Сервер останавливается: событий выхода уже не будет. */
    void stop() {
        for (Player p : Bukkit.getOnlinePlayers()) save(p, false);
        disk.shutdown();
        try {
            if (!disk.awaitTermination(5, TimeUnit.SECONDS)) plugin.getLogger().warning("Не все профили игроков успели сохраниться");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---------------- снимки ----------------

    private void refreshNext() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            JsonObject last = captured.get(p.getUniqueId());
            if (last != null && now - last.get("updatedAt").getAsLong() < REFRESH_MS || !entered(p)) continue;
            save(p, true);
            return;
        }
    }

    /** LOWEST: другие плагины забывают игрока при выходе, а нам нужен его ранг. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent e) {
        save(e.getPlayer(), false);
        captured.remove(e.getPlayer().getUniqueId());
    }

    private void save(Player p, boolean online) {
        if (!entered(p)) return;
        JsonObject snapshot = capture(p, online);
        // При остановке сервера плагины рангов и денег выключаются раньше нас: берём их данные из прошлого снимка.
        JsonObject last = captured.put(p.getUniqueId(), snapshot);
        if (last != null) {
            for (String key : ServerInfo.KEYS) if (!snapshot.has(key) && last.has(key)) snapshot.add(key, last.get(key));
        }
        disk.execute(() -> write(p.getUniqueId(), snapshot));
        sink.accept(snapshot);
    }

    /** Пока пароль не введён, за этим ником может быть кто угодно, а инвентарь AuthMe прячет. */
    private static boolean entered(Player p) {
        return AuthMeApi.getInstance().isAuthenticated(p);
    }

    private JsonObject capture(Player p, boolean online) {
        JsonObject o = new JsonObject();
        o.addProperty("name", p.getName());
        o.addProperty("uuid", p.getUniqueId().toString());
        o.addProperty("online", online);
        o.addProperty("updatedAt", System.currentTimeMillis());
        o.addProperty("world", worldId());
        if (info.available()) info.addTo(o, p.getUniqueId());
        o.add("skin", skin(p));

        JsonObject equipment = new JsonObject();
        SLOTS.forEach((slot, name) -> {
            ItemStack item = p.getInventory().getItem(slot);
            if (!item.isEmpty()) equipment.add(name, item(item));
        });
        o.add("equipment", equipment);
        o.add("stats", stats(p));
        return o;
    }

    private static JsonObject skin(Player p) {
        PlayerTextures textures = p.getPlayerProfile().getTextures();
        if (textures.getSkin() == null) return null;
        JsonObject o = new JsonObject();
        o.addProperty("url", textures.getSkin().toString());
        o.addProperty("slim", textures.getSkinModel() == PlayerTextures.SkinModel.SLIM);
        if (textures.getCape() != null) o.addProperty("cape", textures.getCape().toString());
        return o;
    }

    /** Всё, что нужно лаунчеру, чтобы нарисовать предмет файлами самой игры. */
    @SuppressWarnings("UnstableApiUsage")
    private static JsonObject item(ItemStack item) {
        JsonObject o = new JsonObject();
        o.addProperty("id", item.getType().getKey().toString());
        o.addProperty("count", item.getAmount());
        Key model = item.getData(DataComponentTypes.ITEM_MODEL);
        if (model != null) o.addProperty("model", model.asString());
        var equippable = item.getData(DataComponentTypes.EQUIPPABLE);
        if (equippable != null && equippable.assetId() != null) o.addProperty("asset", equippable.assetId().asString());
        var dye = item.getData(DataComponentTypes.DYED_COLOR);
        if (dye != null) o.addProperty("color", dye.color().asRGB());
        var trim = item.getData(DataComponentTypes.TRIM);
        if (trim != null) {
            JsonObject t = new JsonObject();
            t.addProperty("pattern", key(RegistryKey.TRIM_PATTERN, trim.armorTrim().getPattern()));
            t.addProperty("material", key(RegistryKey.TRIM_MATERIAL, trim.armorTrim().getMaterial()));
            o.add("trim", t);
        }
        Boolean glint = item.getData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE);
        if (glint != null ? glint : !item.getEnchantments().isEmpty()) o.addProperty("glint", true);
        if (item.getItemMeta() instanceof Damageable d && d.hasDamage()) {
            int max = d.hasMaxDamage() ? d.getMaxDamage() : item.getType().getMaxDurability();
            if (max > 0) o.addProperty("durability", Math.max(0, 1 - d.getDamage() / (double) max));
        }
        // Обычное имя — ключом перевода: лаунчер покажет его на языке игрока.
        if (item.hasData(DataComponentTypes.CUSTOM_NAME) || item.isDataOverridden(DataComponentTypes.ITEM_NAME)) {
            o.addProperty("name", PlainTextComponentSerializer.plainText().serialize(item.effectiveName()));
        } else {
            o.addProperty("nameKey", item.translationKey());
        }
        return o;
    }

    private static <T extends Keyed> String key(RegistryKey<T> registry, T value) {
        return RegistryAccess.registryAccess().getRegistry(registry).getKeyOrThrow(value).asString();
    }

    private JsonObject stats(Player p) {
        JsonObject o = new JsonObject();
        SINGLE.forEach((name, stat) -> o.addProperty(name, p.getStatistic(stat)));
        long distance = 0;
        for (Statistic stat : DISTANCE) distance += p.getStatistic(stat);
        long mined = 0;
        for (Material m : blocks) mined += p.getStatistic(Statistic.MINE_BLOCK, m);
        long crafted = 0;
        for (Material m : items) crafted += p.getStatistic(Statistic.CRAFT_ITEM, m);
        o.addProperty("distance", distance);
        o.addProperty("mined", mined);
        o.addProperty("crafted", crafted);
        return o;
    }

    // ---------------- ответы лаунчеру ----------------

    /** Профиль по нику аккаунта: игрок в сети — прямо сейчас, иначе последний снимок. Не из главного потока. */
    JsonObject load(String name) throws Exception {
        return Bukkit.getScheduler().callSyncMethod(plugin, () -> {
            Player p = Bukkit.getPlayerExact(name);
            if (p != null && entered(p)) return new Answer(p.getUniqueId(), capture(p, true), null);
            UUID id = id(name);
            JsonObject now = new JsonObject();
            if (info.available()) info.addBalance(now, id);
            return new Answer(id, null, now);
        }).get(5, TimeUnit.SECONDS).resolve(this, name);
    }

    private record Answer(UUID id, JsonObject live, JsonObject balance) {
        JsonObject resolve(PlayerProfiles profiles, String name) throws IOException {
            if (live != null) return live;
            JsonObject o = profiles.read(id);
            if (o == null) {
                o = new JsonObject();
                o.addProperty("name", name);
                o.addProperty("uuid", id.toString());
            }
            o.addProperty("online", false);
            // Пока игрока не было, могли купить его лот или прийти ломтики с сайта.
            for (Map.Entry<String, JsonElement> e : balance.entrySet()) o.add(e.getKey(), e.getValue());
            if (!profiles.sameWorld(o)) {
                o.remove("equipment");
                o.remove("claims");
                o.add("stats", profiles.savedStats(id));
            }
            return o;
        }
    }

    /** Последний известный ранг — для карточки в меню лаунчера. Пустой объект, если игрок ещё не заходил. */
    JsonObject lastKnown(String name) {
        try {
            JsonObject o = read(id(name));
            return o == null ? new JsonObject() : o;
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Профиль " + name + " не прочитан", e);
            return new JsonObject();
        }
    }

    private static UUID id(String name) {
        OfflinePlayer known = Bukkit.getOfflinePlayerIfCached(name);
        if (known != null) return known.getUniqueId();
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static String worldId() {
        return Bukkit.getWorlds().getFirst().getUID().toString();
    }

    /** После вайпа мир новый: старые числа и вещи показывать нельзя. */
    private boolean sameWorld(JsonObject o) {
        return o.has("world") && o.get("world").getAsString().equals(worldId());
    }

    /** Игрок заходил, пока плагин ещё не делал снимков: берём файл статистики самого Minecraft. */
    private JsonObject savedStats(UUID id) throws IOException {
        JsonObject all = new JsonObject();
        Path file = Bukkit.getWorlds().getFirst().getWorldFolder().toPath().resolve("stats").resolve(id + ".json");
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (root.has("stats")) all = root.getAsJsonObject("stats");
        } catch (NoSuchFileException e) {
            // ещё не играл в этом сезоне — везде нули
        }
        JsonObject custom = group(all, "custom");
        JsonObject o = new JsonObject();
        SINGLE.forEach((name, stat) -> o.addProperty(name, count(custom, stat)));
        o.addProperty("distance", DISTANCE.stream().mapToLong(stat -> count(custom, stat)).sum());
        o.addProperty("mined", total(group(all, "mined")));
        o.addProperty("crafted", total(group(all, "crafted")));
        return o;
    }

    private static JsonObject group(JsonObject all, String name) {
        JsonObject g = all.getAsJsonObject(NamespacedKey.MINECRAFT + ":" + name);
        return g == null ? new JsonObject() : g;
    }

    private static long count(JsonObject group, Statistic stat) {
        String key = stat == Statistic.PLAY_ONE_MINUTE ? "play_time" : stat.getKey().getKey(); // в файле имя другое
        JsonPrimitive n = group.getAsJsonPrimitive(NamespacedKey.MINECRAFT + ":" + key);
        return n == null ? 0 : n.getAsLong();
    }

    private static long total(JsonObject group) {
        return group.asMap().values().stream().mapToLong(JsonElement::getAsLong).sum();
    }

    // ---------------- диск ----------------

    private JsonObject read(UUID id) throws IOException {
        try {
            return JsonParser.parseString(Files.readString(folder.resolve(id + ".json"))).getAsJsonObject();
        } catch (NoSuchFileException e) {
            return null;
        }
    }

    private void write(UUID id, JsonObject o) {
        Path file = folder.resolve(id + ".json");
        Path tmp = folder.resolve(id + ".tmp");
        try {
            Files.writeString(tmp, o.toString());
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Профиль " + id + " не сохранён", e);
        }
    }
}
