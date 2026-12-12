package betterquesting.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;

import com.gitlab.cdagaming.craftpresence.CraftPresence;

import betterquesting.api2.utils.QuestTranslation;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public class DiscordQuestProgress {

    private static final int REFRESH_INTERVAL_TICKS = 10 * 20;
    private static NetHandlerPlayClient syncedConnection;

    private volatile String progress = "";
    private boolean registered;
    private int refreshDelay;

    public static void markSynced() {
        if (!Loader.isModLoaded("craftpresence")) return;
        syncedConnection = Minecraft.getMinecraft()
            .getNetHandler();
    }

    public static void clearSync() {
        syncedConnection = null;
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !CraftPresence.isDataLoaded) return;
        if (!registered) {
            CraftPresence.SCHEDULER.TICK_LOCK.lock();
            try {
                CraftPresence.CLIENT.syncArgument("betterquesting.progress", () -> progress, true);
                registered = true;
            } finally {
                CraftPresence.SCHEDULER.TICK_LOCK.unlock();
            }
        }

        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || syncedConnection == null || mc.getNetHandler() != syncedConnection) {
            progress = "";
            refreshDelay = 0;
            if (mc.getNetHandler() != syncedConnection) clearSync();
            return;
        }

        if (refreshDelay-- > 0) return;
        refreshDelay = REFRESH_INTERVAL_TICKS - 1;
        QuestBookProgress counts = QuestBookProgress.forPlayer(mc.thePlayer);
        progress = counts.total() == 0 ? ""
            : QuestTranslation.translate("betterquesting.discord.progress", counts.completed(), counts.total());
    }
}
