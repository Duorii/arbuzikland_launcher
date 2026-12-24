package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.LauncherMode;
import fun.arbuzikland.client.screen.ServerScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.CookieStorage;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Из нашего лаунчера подключаемся только к Arbuzik Land, кто бы ни попросил (в том числе другой мод). */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {
    @Inject(method = "connect(Lnet/minecraft/client/gui/screen/Screen;Lnet/minecraft/client/MinecraftClient;Lnet/minecraft/client/network/ServerAddress;Lnet/minecraft/client/network/ServerInfo;ZLnet/minecraft/client/network/CookieStorage;)V",
            at = @At("HEAD"), cancellable = true)
    private static void arbuzik$onlyOurServer(Screen screen, MinecraftClient client, ServerAddress address, ServerInfo info,
                                              boolean quickPlay, CookieStorage cookieStorage, CallbackInfo ci) {
        // cookieStorage есть только при переводе игрока самим сервером — это решает наш сервер
        if (cookieStorage != null || LauncherMode.allows(address)) return;
        ArbuzikClient.LOG.info("Подключение к {} отклонено: лаунчер Arbuzik Land играет только на своём сервере", address);
        if (client.world == null) client.setScreen(new ServerScreen());
        ci.cancel();
    }
}
