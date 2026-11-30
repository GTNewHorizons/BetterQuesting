package betterquesting.handlers;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.GZIPInputStream;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;

import betterquesting.api.utils.NBTConverter.UuidValueType;
import betterquesting.core.BetterQuesting;
import betterquesting.storage.PlayerProgressJson;

/** A disposable index of global quest completions in the world's per-player files. */
final class GlobalQuestIndex {

    private final Path directory;
    private final Path checkpoint;
    private Set<UUID> quests = new HashSet<>();
    private final Map<UUID, NBTTagCompound> files = new HashMap<>();

    GlobalQuestIndex(Path directory) {
        this.directory = directory;
        checkpoint = directory.resolveSibling("GlobalQuestProgress.dat");
        try {
            try (InputStream file = Files.newInputStream(checkpoint);
                DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(file)))) {
                NBTTagCompound root = CompressedStreamTools.read(in);
                if (in.read() != -1 || root.getInteger("version") != 1) throw new IOException("Invalid checkpoint");
                quests.addAll(UuidValueType.QUEST.readIds(root, "quests"));
                NBTTagList rows = root.getTagList("files", Constants.NBT.TAG_COMPOUND);
                for (int i = 0; i < rows.tagCount(); i++) {
                    NBTTagCompound row = rows.getCompoundTagAt(i);
                    files.put(UUID.fromString(row.getString("player")), row);
                }
            }
        } catch (NoSuchFileException absent) {
            return;
        } catch (IOException | RuntimeException e) {
            files.clear();
            quests.clear();
            BetterQuesting.logger.warn("Could not read global quest index; rebuilding from player files", e);
        }
        try {
            Files.delete(checkpoint);
        } catch (IOException e) {
            files.clear();
            quests.clear();
            BetterQuesting.logger
                .warn("Could not invalidate global quest index {}; rebuilding from player files", checkpoint, e);
        }
    }

    /** Collect first so a failed read cannot publish partial global progress. */
    void collect(Set<UUID> globals, Set<UUID> loaded, NBTTagList progress) throws IOException {
        if (!globals.equals(quests)) {
            files.clear();
            quests = new HashSet<>(globals);
        }
        Set<UUID> present = new HashSet<>();
        if (!globals.isEmpty() && !Files.notExists(directory)) {
            try (DirectoryStream<Path> paths = Files.newDirectoryStream(directory, "*.json")) {
                for (Path path : paths) {
                    UUID player = SaveLoadHandler.playerId(path);
                    if (player == null) continue;
                    present.add(player);
                    if (loaded.contains(player)) continue;
                    NBTTagCompound row;
                    try {
                        row = readFile(path, player);
                    } catch (IOException | RuntimeException e) {
                        throw new IOException("Could not index global quest progress in " + path, e);
                    }
                    if (progress != null) {
                        NBTTagList entries = row.getTagList("entries", Constants.NBT.TAG_COMPOUND);
                        for (int i = 0; i < entries.tagCount(); i++) progress.appendTag(entries.getCompoundTagAt(i));
                    }
                }
            }
        }
        files.keySet()
            .retainAll(present);
    }

    private NBTTagCompound readFile(Path path, UUID player) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class);
        long modified = attributes.lastModifiedTime()
            .toMillis();
        NBTTagCompound cached = files.get(player);
        if (cached != null && cached.getLong("size") == attributes.size() && cached.getLong("modified") == modified)
            return cached;

        NBTTagList entries = new NBTTagList();
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            NBTTagList progress = PlayerProgressJson.readRecord(reader, player)
                .progress();
            for (int i = 0; i < progress.tagCount(); i++) {
                NBTTagCompound quest = progress.getCompoundTagAt(i);
                UUID id = UuidValueType.QUEST.tryReadId(quest)
                    .orElse(null);
                NBTTagList completed = quest.getTagList("completed", Constants.NBT.TAG_COMPOUND);
                if (completed.tagCount() == 0 || !quests.contains(id)) continue;
                NBTTagCompound entry = UuidValueType.QUEST.writeId(id);
                entry.setTag("completed", completed);
                entries.appendTag(entry);
            }
        }
        NBTTagCompound row = new NBTTagCompound();
        row.setString("player", player.toString());
        row.setLong("size", attributes.size());
        row.setLong("modified", modified);
        row.setTag("entries", entries);
        files.put(player, row);
        return row;
    }

    void save(Set<UUID> loaded) throws IOException {
        if (quests.isEmpty()) return;
        // Loaded profiles may have changed even when an atomic rewrite preserved size and timestamp
        files.keySet()
            .removeAll(loaded);
        collect(quests, Collections.emptySet(), null);
        NBTTagCompound root = new NBTTagCompound();
        root.setInteger("version", 1);
        root.setTag("quests", UuidValueType.QUEST.writeIds(quests));
        NBTTagList rows = new NBTTagList();
        files.values()
            .forEach(rows::appendTag);
        root.setTag("files", rows);
        Files.createDirectories(checkpoint.getParent());
        Path temp = Files.createTempFile(checkpoint.getParent(), "GlobalQuestProgress-", ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) {
                CompressedStreamTools.writeCompressed(root, out);
            }
            Files.move(temp, checkpoint, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
