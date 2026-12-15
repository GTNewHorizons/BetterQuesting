package betterquesting.client;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayer;

import betterquesting.api.api.ApiReference;
import betterquesting.api.api.QuestingAPI;
import betterquesting.api.enums.EnumQuestVisibility;
import betterquesting.api.properties.NativeProps;
import betterquesting.api.questing.IQuest;
import betterquesting.api.questing.IQuestLine;
import betterquesting.api.storage.BQ_Settings;
import betterquesting.questing.QuestDatabase;
import betterquesting.questing.QuestLineDatabase;

public final class QuestBookProgress {

    private final UUID playerId;
    private final Set<UUID> seen = new HashSet<>();
    private int completed;
    private int total;

    public QuestBookProgress(UUID playerId) {
        this.playerId = playerId;
    }

    public static QuestBookProgress forPlayer(EntityPlayer player) {
        UUID playerId = QuestingAPI.getQuestingUUID(player);
        boolean canEdit = QuestingAPI.getAPI(ApiReference.SETTINGS)
            .canUserEdit(player);
        QuestBookProgress progress = new QuestBookProgress(playerId);
        for (var entry : QuestLineDatabase.INSTANCE.getOrderedEntries()) {
            IQuestLine chapter = entry.getValue();
            if (includesChapter(chapter, playerId, canEdit)) progress.addChapter(chapter);
        }
        return progress;
    }

    public static boolean includesChapter(IQuestLine chapter, UUID playerId, boolean canEdit) {
        if (canEdit) return true;
        EnumQuestVisibility visibility = chapter.getProperty(NativeProps.VISIBILITY);
        if (visibility == EnumQuestVisibility.HIDDEN) return false;
        if (visibility == EnumQuestVisibility.UNLOCKED && BQ_Settings.viewModeAllQuestLine) return true;
        if (visibility != EnumQuestVisibility.UNLOCKED && visibility != EnumQuestVisibility.COMPLETED) return true;

        for (UUID id : chapter.keySet()) {
            IQuest quest = QuestDatabase.INSTANCE.get(id);
            if (quest == null) continue;
            if (visibility == EnumQuestVisibility.UNLOCKED ? quest.isUnlocked(playerId) : quest.isComplete(playerId)) {
                return true;
            }
        }
        return false;
    }

    public void addChapter(IQuestLine chapter) {
        for (UUID id : chapter.keySet()) {
            if (!seen.add(id)) continue;
            IQuest quest = QuestingAPI.getAPI(ApiReference.QUEST_DB)
                .get(id);
            if (quest == null || !quest.getProperty(NativeProps.COUNT_AS_QUEST)) continue;
            EnumQuestVisibility visibility = quest.getProperty(NativeProps.VISIBILITY);
            if (visibility == EnumQuestVisibility.HIDDEN || visibility == EnumQuestVisibility.SECRET) continue;
            total++;
            if (quest.isComplete(playerId) || !quest.isUnlockable(playerId)) completed++;
        }
    }

    public int completed() {
        return completed;
    }

    public int total() {
        return total;
    }
}
