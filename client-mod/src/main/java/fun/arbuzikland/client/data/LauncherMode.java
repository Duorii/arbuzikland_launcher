package fun.arbuzikland.client.data;

import net.minecraft.client.network.ServerAddress;

/**
 * Игра запущена из лаунчера Arbuzik Land: главного меню, одиночной игры и чужих серверов в ней нет
 * (см. MinecraftClientMixin, ConnectScreenMixin и screen/ServerScreen).
 *
 * Лаунчер передаёт адрес сервера в переменной окружения ARBUZIK_ONLY_SERVER. В любом другом лаунчере её нет,
 * и мод ничего не ограничивает: там это обычная сборка игрока со своими мирами и серверами.
 */
public final class LauncherMode {
    private LauncherMode() {}

    private static volatile String server = clean(System.getenv("ARBUZIK_ONLY_SERVER"));

    public static boolean active() {
        return server != null;
    }

    /** Адрес единственного сервера («хост:порт») или null, если игра запущена не из нашего лаунчера. */
    public static String server() {
        return server;
    }

    public static boolean allows(ServerAddress address) {
        if (server == null) return true;
        ServerAddress ours = ServerAddress.parse(server);
        return ours.getPort() == address.getPort() && ours.getAddress().equalsIgnoreCase(address.getAddress());
    }

    /** Для тестов: включить ограничение с этим адресом; null — выключить. */
    public static void override(String address) {
        server = clean(address);
    }

    private static String clean(String s) {
        return s == null || s.isBlank() || !ServerAddress.isValid(s.trim()) ? null : s.trim();
    }
}
