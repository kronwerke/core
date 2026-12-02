package de.kronwerke.core.net;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * What the client needs to draw the tab list itself (client/TabOverlay): who has which rank
 * and is in which world, and the lines around the list. The players themselves, their names,
 * heads and game modes, come the usual way.
 */
public final class TabPayloads {
    private TabPayloads() {
    }

    /**
     * One player of the list, here or on another server.
     *
     * @param rank  a tag id of de.kronwerke.core.tab.Tags, or "streamer"
     * @param where the world's picture: overworld, mining, nether, end, aether or other
     * @param order where the rank stands in the list, lowest first
     */
    public record Entry(UUID id, String rank, String where, int order) {
    }

    /** Everyone the list shows. Sent on joining and whenever it changes. */
    public record Players(List<Entry> list) implements CustomPacketPayload {
        public static final Type<Players> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "tab_players"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Players> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeVarInt(p.list().size());
            for (Entry e : p.list()) {
                buf.writeUUID(e.id());
                buf.writeUtf(e.rank(), 32);
                buf.writeUtf(e.where(), 32);
                buf.writeVarInt(e.order());
            }
        }, buf -> {
            int n = buf.readVarInt();
            List<Entry> list = new ArrayList<>(Math.min(n, 512));
            for (int i = 0; i < n; i++) list.add(new Entry(buf.readUUID(), buf.readUtf(32), buf.readUtf(32), buf.readVarInt()));
            return new Players(list);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * The lines around the list, every two seconds.
     *
     * @param line    the line under the logos
     * @param goal    the running goal's id, or empty
     * @param title   its title in German, shown where the client has no translation
     * @param percent how far it is, 0 to 100; -1 when this server does not know
     * @param held    it waits for its event
     * @param stage   which of the five stages it is, from 0; -1 when unknown
     */
    public record Info(String line, float tps, float mspt, String goal, String title, int percent, boolean held, int stage) implements CustomPacketPayload {
        public static final Type<Info> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "tab_info"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Info> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUtf(p.line(), 128);
            buf.writeFloat(p.tps());
            buf.writeFloat(p.mspt());
            buf.writeUtf(p.goal(), 64);
            buf.writeUtf(p.title(), 128);
            buf.writeVarInt(p.percent() + 1);
            buf.writeBoolean(p.held());
            buf.writeVarInt(p.stage() + 1);
        }, buf -> new Info(buf.readUtf(128), buf.readFloat(), buf.readFloat(), buf.readUtf(64), buf.readUtf(128), buf.readVarInt() - 1, buf.readBoolean(), buf.readVarInt() - 1));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
