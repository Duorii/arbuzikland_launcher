package fun.arbuzikland.guard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ArbuzikGuard — серверная часть проверки клиента.
 *
 * Поток: игрок вошёл → сервер шлёт одноразовый nonce в канал arbuzik:guard_challenge →
 * мод arbuzik-guard отвечает в arbuzik:guard_report отчётом (моды + SHA-256), подписанным
 * HMAC-ключом игровой сессии → плагин отправляет отчёт на бэкенд (/api/internal/guard/verify),
 * бэкенд проверяет подпись, nonce, время и сверяет моды с эталоном из подписанного manifest.json.
 * Нет ответа за timeout-seconds или отчёт не прошёл → kick. До проверки игрок «заморожен».
 *
 * Это дополнительный барьер. Основа — online-mode=true через наш Yggdrasil (authlib-injector)
 * и серверный античит (например, Grim). Клиентские проверки можно обойти.
 */
public final class ArbuzikGuardPlugin extends JavaPlugin implements Listener, PluginMessageListener {
    static final String CH_CHALLENGE = "arbuzik:guard_challenge";
    static final String CH_REPORT = "arbuzik:guard_report";

    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    private final MiniMessage mm = MiniMessage.miniMessage();
    private HttpClient http;

    private static final class Pending {
        final String nonce;
        volatile boolean challengeSent;
        volatile boolean reportReceived;
        BukkitTask timeout;

        Pending(String nonce) {
            this.nonce = nonce;
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        getServer().getMessenger().registerOutgoingPluginChannel(this, CH_CHALLENGE);
        getServer().getMessenger().registerIncomingPluginChannel(this, CH_REPORT, this);
        getServer().getPluginManager().registerEvents(this, this);
        if ("CHANGE_ME".equals(getConfig().getString("api-secret"))) {
            getLogger().severe("api-secret не настроен в config.yml — все игроки будут кикнуты!");
        }
        if (!Bukkit.getOnlineMode()) {
            getLogger().severe("online-mode=false! Без authlib-injector + online-mode проверка клиента не защищает от входа под чужим ником.");
        }
    }

    @Override
    public void onDisable() {
        pending.values().forEach(p -> {
            if (p.timeout != null) p.timeout.cancel();
        });
        pending.clear();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage(Component.text("ArbuzikGuard: конфиг перезагружен"));
            return true;
        }
        return false;
    }

    // ---------------- вход / выход ----------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (p.hasPermission("arbuzikguard.bypass")) return;
        byte[] nonceBytes = new byte[24];
        random.nextBytes(nonceBytes);
        Pending st = new Pending(HexFormat.of().formatHex(nonceBytes));
        pending.put(p.getUniqueId(), st);
        p.sendActionBar(msg("messages.verifying"));

        int timeout = Math.max(5, getConfig().getInt("timeout-seconds", 15));
        st.timeout = Bukkit.getScheduler().runTaskLater(this, () -> {
            if (pending.get(p.getUniqueId()) == st && p.isOnline()) {
                getLogger().warning(p.getName() + ": нет отчёта arbuzik-guard за " + timeout + " с (challengeSent=" + st.challengeSent + ")");
                p.kick(msg("messages.no-mod"));
            }
        }, timeout * 20L);

        // Клиент мог зарегистрировать канал ещё до входа (configuration phase) — тогда шлём сразу.
        Bukkit.getScheduler().runTaskLater(this, () -> trySendChallenge(p), 2L);
    }

    @EventHandler
    public void onRegisterChannel(PlayerRegisterChannelEvent e) {
        if (CH_CHALLENGE.equals(e.getChannel())) Bukkit.getScheduler().runTask(this, () -> trySendChallenge(e.getPlayer()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Pending st = pending.remove(e.getPlayer().getUniqueId());
        if (st != null && st.timeout != null) st.timeout.cancel();
    }

    private void trySendChallenge(Player p) {
        Pending st = pending.get(p.getUniqueId());
        if (st == null || st.challengeSent || !p.isOnline()) return;
        if (!p.getListeningPluginChannels().contains(CH_CHALLENGE)) return; // мод ещё не объявил канал (или его нет)
        st.challengeSent = true;
        p.sendPluginMessage(this, CH_CHALLENGE, writeString(st.nonce));
    }

    // ---------------- отчёт ----------------

    @Override
    public void onPluginMessageReceived(@NotNull String channel, @NotNull Player player, byte @NotNull [] message) {
        if (!CH_REPORT.equals(channel)) return;
        Pending st = pending.get(player.getUniqueId());
        if (st == null || !st.challengeSent || st.reportReceived) return; // ответ без запроса или повтор — игнор
        st.reportReceived = true;

        String payload;
        String mac;
        try {
            ByteBuffer buf = ByteBuffer.wrap(message);
            payload = readString(buf, 200_000);
            mac = readString(buf, 128);
        } catch (RuntimeException ex) {
            kick(player, st, "bad_packet");
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("uuid", player.getUniqueId().toString().replace("-", ""));
        body.addProperty("nonce", st.nonce);
        body.addProperty("payload", payload);
        body.addProperty("mac", mac);

        HttpRequest req = HttpRequest.newBuilder(URI.create(getConfig().getString("api-url", "") + "/internal/guard/verify"))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json")
                .header("X-Server-Secret", getConfig().getString("api-secret", ""))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        http.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) ->
                Bukkit.getScheduler().runTask(this, () -> {
                    if (!player.isOnline() || pending.get(player.getUniqueId()) != st) return;
                    if (err != null || res.statusCode() != 200) {
                        getLogger().severe("Бэкенд недоступен: " + (err != null ? err.getMessage() : "HTTP " + res.statusCode()));
                        if (st.timeout != null) st.timeout.cancel();
                        pending.remove(player.getUniqueId());
                        player.kick(msg("messages.backend-down"));
                        return;
                    }
                    JsonObject r = JsonParser.parseString(res.body()).getAsJsonObject();
                    if (r.has("valid") && r.get("valid").getAsBoolean()) {
                        if (st.timeout != null) st.timeout.cancel();
                        pending.remove(player.getUniqueId());
                        getLogger().info(player.getName() + ": клиент проверен");
                    } else {
                        kick(player, st, r.has("reason") ? r.get("reason").getAsString() : "unknown");
                    }
                }));
    }

    private void kick(Player p, Pending st, String reason) {
        if (st.timeout != null) st.timeout.cancel();
        pending.remove(p.getUniqueId());
        getLogger().warning(p.getName() + " кикнут ArbuzikGuard: " + reason);
        p.kick(mm.deserialize(getConfig().getString("messages.rejected", "<red>rejected"), Placeholder.unparsed("reason", reason)));
    }

    private Component msg(String path) {
        return mm.deserialize(getConfig().getString(path, path));
    }

    // ---------------- заморозка до проверки ----------------

    private boolean frozen(Player p) {
        return getConfig().getBoolean("freeze-until-verified", true) && pending.containsKey(p.getUniqueId());
    }

    private void block(Player p, Cancellable e) {
        if (frozen(p)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (frozen(e.getPlayer()) && e.hasChangedPosition()) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    @SuppressWarnings("deprecation")
    public void onChat(AsyncPlayerChatEvent e) {
        block(e.getPlayer(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        block(e.getPlayer(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        block(e.getPlayer(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        block(e.getPlayer(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        block(e.getPlayer(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        block(e.getPlayer(), e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventory(InventoryClickEvent e) {
        if (e.getWhoClicked() instanceof Player p) block(p, e);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p) block(p, e);
    }

    // ---------------- формат строк, как у Minecraft (VarInt длина + UTF-8) ----------------

    static byte[] writeString(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length + 5);
        int v = data.length;
        while ((v & ~0x7F) != 0) {
            out.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write(v);
        out.writeBytes(data);
        return out.toByteArray();
    }

    static String readString(ByteBuffer buf, int maxBytes) {
        int len = 0;
        for (int i = 0; ; i++) {
            if (i >= 5) throw new IllegalArgumentException("VarInt too long");
            byte b = buf.get();
            len |= (b & 0x7F) << (7 * i);
            if ((b & 0x80) == 0) break;
        }
        if (len < 0 || len > maxBytes || len > buf.remaining()) throw new IllegalArgumentException("bad string length");
        byte[] data = new byte[len];
        buf.get(data);
        return new String(data, StandardCharsets.UTF_8);
    }
}
