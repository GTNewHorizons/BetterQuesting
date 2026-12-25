package betterquesting.network.handlers;

import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;

import org.apache.logging.log4j.MarkerManager;

import betterquesting.api.api.QuestingAPI;
import betterquesting.api.network.QuestingPacket;
import betterquesting.api.questing.IQuest;
import betterquesting.api.questing.tasks.ITask;
import betterquesting.api.utils.NBTConverter;
import betterquesting.api2.utils.Tuple2;
import betterquesting.blocks.TileSubmitStation;
import betterquesting.client.gui2.inventory.ContainerSubmitStation;
import betterquesting.core.BetterQuesting;
import betterquesting.handlers.SaveLoadHandler;
import betterquesting.network.PacketSender;
import betterquesting.network.PacketTypeRegistry;
import betterquesting.questing.QuestDatabase;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

public class NetStationEdit {

    private static final ResourceLocation ID_NAME = new ResourceLocation("betterquesting:station_edit");

    private static final int ACTION_RESET = 0;
    private static final int ACTION_SETUP = 1;

    private static final String TAG_ACTION = "action";
    private static final String TAG_TASK_ID = "taskID";

    public static void registerHandler() {
        PacketTypeRegistry.INSTANCE.registerServerHandler(ID_NAME, NetStationEdit::onServer);
    }

    @SideOnly(Side.CLIENT)
    public static void resetStation() {
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger(TAG_ACTION, ACTION_RESET);
        PacketSender.INSTANCE.sendToServer(new QuestingPacket(ID_NAME, payload));
    }

    @SideOnly(Side.CLIENT)
    public static void setupStation(UUID questID, int taskID) {
        NBTTagCompound payload = new NBTTagCompound();
        payload.setInteger(TAG_ACTION, ACTION_SETUP);
        NBTConverter.UuidValueType.QUEST.writeId(questID, payload);
        payload.setInteger(TAG_TASK_ID, taskID);
        PacketSender.INSTANCE.sendToServer(new QuestingPacket(ID_NAME, payload));
    }

    private static void onServer(Tuple2<NBTTagCompound, EntityPlayerMP> message) {
        NBTTagCompound payload = message.getFirst();
        EntityPlayerMP sender = message.getSecond();

        // Only sent from the station's own screen
        if (!(sender.openContainer instanceof ContainerSubmitStation container)) return;
        TileSubmitStation oss = container.getTile();
        if (!oss.isUseableByPlayer(sender)) return;

        switch (payload.getInteger(TAG_ACTION)) {
            case ACTION_RESET -> oss.reset();
            case ACTION_SETUP -> {
                UUID senderId = QuestingAPI.getQuestingUUID(sender);
                IQuest quest = QuestDatabase.INSTANCE.get(NBTConverter.UuidValueType.QUEST.readId(payload));
                ITask task = quest == null ? null
                    : quest.getTasks()
                        .getValue(payload.getInteger(TAG_TASK_ID));

                if (quest != null && task != null && SaveLoadHandler.INSTANCE.canUseQuestProgress(quest)) {
                    if (!quest.isUnlocked(senderId) || !task.isComplete(senderId)) {
                        BetterQuesting.logger.warn(
                            MarkerManager.getMarker("SuspiciousPackets"),
                            "Player {} tried to set task to completed or not yet unlocked one.",
                            sender.getGameProfile());
                    }
                    oss.setupTask(senderId, quest, task);
                }
            }
        }
    }
}
