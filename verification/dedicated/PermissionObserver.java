package tt;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Test-only observer. Use on a disposable dedicated server with a fresh LP database. */
public final class PermissionObserver implements DedicatedServerModInitializer {
    private String previous = "";
    private int ticks;

    @Override public void onInitializeServer() {
        if (!Boolean.getBoolean("tt.observePermissions")) return;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++ticks % 10 != 0 || Titles.active == null) return;
            for (var player : server.getPlayerList().getPlayers()) {
                if (!player.getScoreboardName().equals("TTCheckLP")) continue;
                var source = player.createCommandSourceStack();
                var root = server.getCommands().getDispatcher().getRoot().getChild("tt");
                var cfg = Titles.active.config.features.permissions;
                var display = DisplayRules.state(Titles.active,player);
                String result = "enabled=" + cfg.enabled + " opFallback=" + cfg.opFallback
                        + " adminNode=" + LuckBridge.permission(player.getUUID(),cfg.prefix+".admin.validate")
                        + " validate=" + root.getChild("validate").canUse(source)
                        + " playerNode=" + LuckBridge.permission(player.getUUID(),cfg.prefix+".player.layout")
                        + " layout=" + root.getChild("layout").canUse(source)
                        + " locks=" + ((display.bits()>>>8)&127);
                if (!result.equals(previous)) {
                    System.out.println("TT PERMISSION " + result);
                    previous = result;
                }
            }
        });
    }
}
