package betterquesting.network;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;

import betterquesting.core.BetterQuesting;

public final class PacketAssembly {

    public static final PacketAssembly INSTANCE = new PacketAssembly();

    // TODO: Allow for simultaneous packet assembly (may not be necessary)
    // TODO: Implement PROPER thread safety that doesn't cause dirty read/writes
    // TODO: Add a scheduler to bulk up multiple data packets to send on the next tick (also may be unnecessary)
    // Player assigned packet buffers
    private final HashMap<UUID, ByteArrayOutputStream> buffer = new HashMap<>();

    // Internal server packet buffer (server to server or client side)
    private ByteArrayOutputStream serverBuf = null;
    // private int id = 0;

    private static final int bufSize = 20480; // 20KB

    public List<NBTTagCompound> splitPacket(NBTTagCompound tags) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            CompressedStreamTools.writeCompressed(tags, baos);
            baos.flush();
            byte[] data = baos.toByteArray();
            baos.close();
            int req = MathHelper.ceiling_float_int(data.length / (float) bufSize);
            List<NBTTagCompound> pkts = new ArrayList<>(req);

            for (int p = 0; p < req; p++) {
                int idx = p * bufSize;
                int s = Math.min(data.length - idx, bufSize);
                NBTTagCompound container = new NBTTagCompound();
                byte[] part = new byte[s];

                System.arraycopy(data, idx, part, 0, s);

                container.setInteger("size", data.length); // How big the whole message is
                container.setInteger("index", idx); // Where should this piece start writing too
                container.setBoolean("end", p == req - 1);
                container.setTag("data", new NBTTagByteArray(part)); // The raw byte data to write

                pkts.add(container);
            }

            return pkts;
        } catch (Exception e) {
            BetterQuesting.logger.error("Unable to split build packet!", e);
            return Collections.emptyList();
        }
    }

    /**
     * Appends a packet onto the buffer and returns an assembled NBTTagCompound when complete
     */
    public NBTTagCompound assemblePacket(UUID owner, NBTTagCompound tags) {
        return assemblePacket(owner, tags, Integer.MAX_VALUE);
    }

    /**
     * Appends a packet onto the buffer and returns an assembled NBTTagCompound when complete
     *
     * @param maxSize largest message to accept in bytes, both compressed and as NBT
     */
    public NBTTagCompound assemblePacket(UUID owner, NBTTagCompound tags, int maxSize) {
        int index = tags.getInteger("index");
        boolean end = tags.getBoolean("end");
        byte[] data = tags.getByteArray("data");

        // Parts are sent in order, so index 0 is always a new message
        if (index == 0) {
            clearBuffer(owner);
            setBuffer(owner, new ByteArrayOutputStream());
        }

        ByteArrayOutputStream tmp = getBuffer(owner);
        if (tmp == null) return null; // The rest of a message we dropped or never saw the start of

        if (index != tmp.size() || data.length > maxSize - index) {
            BetterQuesting.logger.error(
                "Dropped a BQ packet, got {} bytes at {} after {} of at most {}",
                data.length,
                index,
                tmp.size(),
                maxSize);
            clearBuffer(owner);
            return null;
        }

        tmp.write(data, 0, data.length);
        if (!end) return null;

        clearBuffer(owner);

        try {
            return CompressedStreamTools.func_152457_a(tmp.toByteArray(), new NBTSizeTracker(maxSize));
        } catch (Exception e) {
            throw new RuntimeException("Unable to assemble BQ packet", e);
        }
    }

    public ByteArrayOutputStream getBuffer(UUID owner) {
        if (owner == null) {
            return serverBuf;
        } else {
            synchronized (buffer) {
                return buffer.get(owner);
            }
        }
    }

    public void setBuffer(UUID owner, ByteArrayOutputStream value) {
        if (owner == null) {
            serverBuf = value;
        } else {
            synchronized (buffer) {
                if (buffer.containsKey(owner)) {
                    throw new IllegalStateException(
                        "Attepted to start more than one BQ packet assembly for UUID " + owner.toString());
                }

                buffer.put(owner, value);
            }
        }
    }

    public void clearBuffer(UUID owner) {
        if (owner == null) {
            serverBuf = null;
        } else {
            synchronized (buffer) {
                buffer.remove(owner);
            }
        }
    }
}
