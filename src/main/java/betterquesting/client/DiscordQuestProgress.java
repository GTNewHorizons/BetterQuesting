package betterquesting.client;

import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;

import com.gitlab.cdagaming.craftpresence.CraftPresence;

import betterquesting.api.api.QuestingAPI;
import betterquesting.api.enums.EnumQuestVisibility;
import betterquesting.api.properties.NativeProps;
import betterquesting.api.questing.IQuest;
import betterquesting.api2.utils.QuestTranslation;
import betterquesting.questing.QuestDatabase;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public class DiscordQuestProgress {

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
        refreshDelay = 19;
        UUID playerId = QuestingAPI.getQuestingUUID(mc.thePlayer);
        int completed = 0;
        int total = 0;
        for (IQuest quest : QuestDatabase.INSTANCE.values()) {
            if (quest == null) continue;
            EnumQuestVisibility visibility = quest.getProperty(NativeProps.VISIBILITY);
            if (visibility == EnumQuestVisibility.HIDDEN || visibility == EnumQuestVisibility.SECRET
                || !quest.getProperty(NativeProps.COUNT_AS_QUEST)) continue;
            total++;
            if (quest.isComplete(playerId)) completed++;
        }
        progress = total == 0 ? "" : QuestTranslation.translate("betterquesting.discord.progress", completed, total);
    }
}
