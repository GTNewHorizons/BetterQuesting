package betterquesting.questing.party;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.common.util.FakePlayer;

import betterquesting.api.api.QuestingAPI;
import betterquesting.api.enums.EnumPartyStatus;
import betterquesting.api.properties.NativeProps;
import betterquesting.api.questing.IQuest;
import betterquesting.api.questing.party.IParty;
import betterquesting.api.questing.party.IPartyDatabase;
import betterquesting.api2.cache.QuestCache;
import betterquesting.api2.storage.DBEntry;
import betterquesting.api2.storage.SimpleDatabase;
import betterquesting.core.BetterQuesting;
import betterquesting.handlers.SaveLoadHandler;
import betterquesting.questing.QuestDatabase;
import betterquesting.storage.NameCache;
import betterquesting.storage.QuestSettings;
import drethic.questbook.config.QBConfig;

public class PartyManager extends SimpleDatabase<IParty> implements IPartyDatabase {

    public static final PartyManager INSTANCE = new PartyManager();

    public List<UUID> getRewardClaimants(EntityPlayer player) {
        UUID id = QuestingAPI.getQuestingUUID(player);
        if (QBConfig.syncQuestRewards && !(player instanceof FakePlayer)) {
            DBEntry<IParty> party = getParty(id);
            if (party != null) return party.getValue()
                .getMembers();
        }
        return Collections.singletonList(id);
    }

    public static void SyncPartyQuests(IParty party, UUID targetPlayer, boolean markClaimed) {
        if (!SaveLoadHandler.INSTANCE.ensurePlayerProgressLoaded(targetPlayer)) return;
        syncPartyQuests(
            SaveLoadHandler.INSTANCE.loadReadablePlayerProgress(party.getMembers()),
            Collections.singletonList(targetPlayer),
            markClaimed);
    }

    public static void SyncPartyQuests(IParty party, boolean markClaimed) {
        List<UUID> members = SaveLoadHandler.INSTANCE.loadReadablePlayerProgress(party.getMembers());
        syncPartyQuests(members, members, markClaimed);
    }

    private static void syncPartyQuests(List<UUID> partyMembers, List<UUID> targetUUIDs, boolean markClaimed) {
        if (partyMembers.isEmpty()) return;

        new Thread(() -> {
            BetterQuesting.logger.info("Start force party quest sync");

            List<SyncPlayerContainer> targetPlayers = targetUUIDs.stream()
                .map(SyncPlayerContainer::new)
                .collect(Collectors.toList());

            for (Map.Entry<UUID, IQuest> questEntry : QuestDatabase.INSTANCE.entrySet()) {
                IQuest quest = questEntry.getValue();
                if (quest.getProperty(NativeProps.GLOBAL) && !SaveLoadHandler.INSTANCE.globalProgressReady(quest))
                    continue;
                long completionTime = -1;

                for (UUID member : partyMembers) {
                    NBTTagCompound completionInfo = quest.getCompletionInfo(member);
                    if (completionInfo != null) {
                        completionTime = completionInfo.getLong("timestamp");
                        break;
                    }
                }

                if (completionTime == -1) {
                    continue;
                }

                for (SyncPlayerContainer target : targetPlayers) {
                    if (quest.isComplete(target.uuid)) continue;
                    quest.setComplete(target.uuid, completionTime);
                    if (markClaimed) {
                        quest.setClaimed(target.uuid, completionTime);
                    }
                    if (target.isPlayerOnline()) {
                        target.questCache.markQuestDirty(questEntry.getKey());
                    }
                    target.questsCompleted += 1;
                }
            }

            for (SyncPlayerContainer syncPlayerContainer : targetPlayers) {
                if (syncPlayerContainer.questsCompleted == 0) continue;
                BetterQuesting.logger.info(
                    "Force party quest sync: completed {} quests for {}",
                    syncPlayerContainer.questsCompleted,
                    syncPlayerContainer.playerName);
            }
        }).start();
    }

    private final HashMap<UUID, Integer> partyCache = new HashMap<>();

    @Override
    public synchronized IParty createNew(int id) {
        IParty party = new PartyInstance();
        if (id >= 0) this.add(id, party);
        return party;
    }

    @Nullable
    @Override
    public synchronized DBEntry<IParty> getParty(@Nonnull UUID uuid) {
        // We're merely preventing access. Not erasing data
        if (!QuestSettings.INSTANCE.getProperty(NativeProps.PARTY_ENABLE)) return null;

        Integer cachedID = partyCache.get(uuid);
        IParty cachedParty = cachedID == null ? null : getValue(cachedID);

        if (cachedID != null && cachedParty == null) { // Disbanded party
            partyCache.remove(uuid);
        } else if (cachedParty != null) { // Active party. Check validity...
            EnumPartyStatus status = cachedParty.getStatus(uuid);
            if (status != null) return new DBEntry<>(cachedID, cachedParty);
            partyCache.remove(uuid); // User isn't a party member anymore
        }

        // NOTE: A server with a lot of solo players may still hammer this loop. Optimize further?
        for (DBEntry<IParty> entry : getEntries()) {
            EnumPartyStatus status = entry.getValue()
                .getStatus(uuid);

            if (status != null) {
                partyCache.put(uuid, entry.getID());
                return entry;
            }
        }

        return null;
    }

    @Override
    public NBTTagList writeToNBT(NBTTagList json, @Nullable List<Integer> subset) {
        for (DBEntry<IParty> entry : getEntries()) {
            if (subset != null && !subset.contains(entry.getID())) continue;
            NBTTagCompound jp = entry.getValue()
                .writeToNBT(new NBTTagCompound());
            jp.setInteger("partyID", entry.getID());
            json.appendTag(jp);
        }

        return json;
    }

    @Override
    public void readFromNBT(NBTTagList json, boolean merge) {
        if (!merge) reset();

        for (int i = 0; i < json.tagCount(); i++) {
            NBTTagCompound jp = json.getCompoundTagAt(i);

            int partyID = jp.hasKey("partyID", Constants.NBT.TAG_ANY_NUMERIC) ? jp.getInteger("partyID") : -1;
            if (partyID < 0) continue;

            IParty party = new PartyInstance();
            party.readFromNBT(jp);

            if (party.getMembers()
                .size() > 0) {
                add(partyID, party);
            }
        }
    }

    @Override
    public synchronized void reset() {
        super.reset();
        partyCache.clear();
    }

    private static final class SyncPlayerContainer {

        public final UUID uuid;
        public final EntityPlayerMP player;
        public final QuestCache questCache;
        public final String playerName;
        public int questsCompleted = 0;

        public SyncPlayerContainer(UUID uuid) {
            this.uuid = uuid;
            this.player = QuestingAPI.getPlayer(uuid);
            this.questCache = player != null
                ? (QuestCache) player.getExtendedProperties(QuestCache.LOC_QUEST_CACHE.toString())
                : null;
            this.playerName = player != null ? player.getDisplayName()
                : String.format("%s (%s)", uuid.toString(), NameCache.INSTANCE.getName(uuid));
        }

        public boolean isPlayerOnline() {
            return player != null;
        }
    }
}
