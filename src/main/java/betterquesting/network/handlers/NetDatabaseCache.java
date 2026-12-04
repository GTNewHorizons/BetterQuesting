package betterquesting.network.handlers;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import com.google.common.hash.Hashing;

import betterquesting.api.network.QuestingPacket;
import betterquesting.api.storage.BQ_Settings;
import betterquesting.api2.utils.BQThreadedIO;
import betterquesting.client.QuestDatabaseCache;
import betterquesting.core.BetterQuesting;
import betterquesting.network.PacketTypeRegistry;
import betterquesting.questing.QuestDatabase;
import betterquesting.questing.QuestLineDatabase;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * Synchronizes quest and chapter definitions on login.
 * <p>
 * The server offers the hash of the active definitions. The client confirms a matching copy or requests the
 * definitions. The server sends player progress separately.
 */
public class NetDatabaseCache {

    private static final ResourceLocation ID_NAME = new ResourceLocation("betterquesting:db_cache");

    private static final String TAG_HASH = "hash";
    private static final String TAG_DATA = "data";
    private static final String TAG_QUESTS = "quests";
    private static final String TAG_CHAPTERS = "chapters";

    private static ServerSnapshot serverSnapshot;

    public static void registerHandler() {
        if (BetterQuesting.proxy.isClient()) {
            PacketTypeRegistry.INSTANCE.registerClientHandler(ID_NAME, NetDatabaseCache::onClient);
        }
    }

    static NBTTagCompound snapshotDefinitions() {
        NBTTagCompound snapshot = new NBTTagCompound();
        snapshot.setTag(TAG_QUESTS, NetQuestSync.buildPayload(null, null, true, false, false));
        snapshot.setTag(TAG_CHAPTERS, NetChapterSync.buildPayload(null));
        // Task writers can attach their own mutable NBT tags to the payload
        return (NBTTagCompound) snapshot.copy();
    }

    public static synchronized void invalidateServerSnapshot() {
        serverSnapshot = null;
    }

    /**
     * Captures one revision on the server thread. Serialization and packet creation use the same network queue.
     */
    static synchronized ServerSnapshot getServerSnapshot() {
        boolean noRewards = BQ_Settings.noRewards;
        if (serverSnapshot == null || !serverSnapshot.matchesDefinitions(noRewards)) {
            NBTTagCompound definitions;
            try {
                definitions = snapshotDefinitions();
            } catch (RuntimeException failure) {
                BetterQuesting.logger.error("Could not capture quest definitions for login sync", failure);
                serverSnapshot = null;
                return new ServerSnapshot(noRewards);
            }
            ServerSnapshot snapshot = new ServerSnapshot(noRewards);
            BQThreadedIO.INSTANCE.enqueue(() -> snapshot.encode(definitions));
            serverSnapshot = snapshot;
        }
        return serverSnapshot;
    }

    public static String hash(byte[] data) {
        return Hashing.sha256()
            .hashBytes(data)
            .toString();
    }

    @SideOnly(Side.CLIENT)
    private static void onClient(NBTTagCompound message) {
        String hash = message.getString(TAG_HASH);
        byte[] data;

        boolean received = message.hasKey(TAG_DATA, Constants.NBT.TAG_BYTE_ARRAY);
        if (received) {
            data = message.getByteArray(TAG_DATA);
            if (!hash.equals(hash(data))) {
                BetterQuesting.logger
                    .warn("Received quest database snapshot does not match its hash, requesting a full sync");
                NetBulkSync.requestSync(null);
                return;
            }
        } else {
            if (!BQ_Settings.loginDatabaseCache) {
                NetBulkSync.requestSync(null);
                return;
            }
            data = QuestDatabaseCache.load(hash);
            if (data == null) {
                // Request a fresh snapshot if the local copy is unavailable
                BetterQuesting.logger.warn("Cached quest database {} is unavailable, requesting a full sync", hash);
                NetBulkSync.requestSync("");
                return;
            }
        }

        NBTTagCompound snapshot;
        try {
            snapshot = readSnapshot(data);
        } catch (IOException | RuntimeException e) {
            BetterQuesting.logger.error("Unable to read quest database snapshot, requesting a full sync", e);
            NetBulkSync.requestSync(received ? null : "");
            return;
        }

        NetQuestSync.onClient(snapshot.getCompoundTag(TAG_QUESTS));
        NetChapterSync.onClient(snapshot.getCompoundTag(TAG_CHAPTERS));
        if (received && BQ_Settings.loginDatabaseCache) QuestDatabaseCache.store(hash, data);
        BetterQuesting.logger.info(
            "Quest database {} {}: {} quests, {} chapters",
            hash,
            received ? "received" : "loaded from cache",
            QuestDatabase.INSTANCE.size(),
            QuestLineDatabase.INSTANCE.size());
    }

    private static NBTTagCompound readSnapshot(byte[] data) throws IOException {
        NBTTagCompound snapshot = CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(data)));
        if (!snapshot.hasKey(TAG_QUESTS, Constants.NBT.TAG_COMPOUND)
            || !snapshot.hasKey(TAG_CHAPTERS, Constants.NBT.TAG_COMPOUND)) {
            throw new IOException("Missing quest or chapter definitions in snapshot");
        }
        return snapshot;
    }

    /**
     * The network queue encodes the snapshot before creating packets. Queued packets keep the captured revision.
     */
    static final class ServerSnapshot {

        private final boolean noRewards;
        private final long questRevision = QuestDatabase.INSTANCE.getDefinitionRevision();
        private final long chapterRevision = QuestLineDatabase.INSTANCE.getDefinitionRevision();
        private final List<UUID> chapterOrder = new ArrayList<>(QuestLineDatabase.INSTANCE.getStoredOrder());
        private final Map<UUID, ?> quests = new HashMap<>(QuestDatabase.INSTANCE);
        private final Map<UUID, ?> chapters = new HashMap<>(QuestLineDatabase.INSTANCE);
        private byte[] data;
        private String hash;

        private ServerSnapshot(boolean noRewards) {
            this.noRewards = noRewards;
        }

        private boolean matchesDefinitions(boolean noRewards) {
            return this.noRewards == noRewards && questRevision == QuestDatabase.INSTANCE.getDefinitionRevision()
                && chapterRevision == QuestLineDatabase.INSTANCE.getDefinitionRevision()
                && chapterOrder.equals(QuestLineDatabase.INSTANCE.getStoredOrder())
                && sameEntries(quests, QuestDatabase.INSTANCE)
                && sameEntries(chapters, QuestLineDatabase.INSTANCE);
        }

        // Add-ons can replace entries through the public BiMap and its mutable views
        private static boolean sameEntries(Map<UUID, ?> captured, Map<UUID, ?> live) {
            if (captured.size() != live.size()) return false;
            for (Map.Entry<UUID, ?> entry : captured.entrySet()) {
                if (live.get(entry.getKey()) != entry.getValue()) return false;
            }
            return true;
        }

        private void encode(NBTTagCompound definitions) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try {
                CompressedStreamTools.write(definitions, new DataOutputStream(out));
                data = out.toByteArray();
                hash = NetDatabaseCache.hash(data);
            } catch (IOException | RuntimeException failure) {
                BetterQuesting.logger.error("Could not serialize quest definitions for login sync", failure);
                invalidateFailedSnapshot(this);
            }
        }

        @Nullable
        String hash() {
            return hash;
        }

        QuestingPacket createSyncPacket(String cachedHash) {
            // Encoding can fail after the client has already answered an earlier hash offer
            if (hash == null) return NetBulkSync.createResetPacket(false, true, null);
            NBTTagCompound payload = new NBTTagCompound();
            payload.setString(TAG_HASH, hash);
            if (!hash.equals(cachedHash)) payload.setByteArray(TAG_DATA, data);
            return new QuestingPacket(ID_NAME, payload);
        }
    }

    private static synchronized void invalidateFailedSnapshot(ServerSnapshot failed) {
        if (serverSnapshot == failed) serverSnapshot = null;
    }
}
