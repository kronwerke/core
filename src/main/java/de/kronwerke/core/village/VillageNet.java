package de.kronwerke.core.village;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.KronwerkeCore;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * What the village tells a game and what a game answers (docs/VILLAGE.md, "What a game is
 * told"). The three packets to the game carry JSON, packed: what they hold grows with the
 * data on the server, and a game that does not know a field leaves it.
 */
public final class VillageNet {
    private static final int MAX = 1 << 20;

    /** Every lock and the player's unlocks. */
    public record Locks(byte[] json) implements CustomPacketPayload {
        public static final Type<Locks> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "village_locks"));
        public static final StreamCodec<ByteBuf, Locks> CODEC = StreamCodec.composite(ByteBufCodecs.byteArray(MAX), Locks::json, Locks::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** What the journal and the tracker show. */
    public record View(byte[] json) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "village_view"));
        public static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.composite(ByteBufCodecs.byteArray(MAX), View::json, View::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** A conversation's line with its choices. */
    public record Say(byte[] json) implements CustomPacketPayload {
        public static final Type<Say> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "village_say"));
        public static final StreamCodec<ByteBuf, Say> CODEC = StreamCodec.composite(ByteBufCodecs.byteArray(MAX), Say::json, Say::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The conversation with this number is over; journal names a villager whose page the journal opens at, or is empty. */
    public record End(int serial, String journal) implements CustomPacketPayload {
        public static final Type<End> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "village_end"));
        public static final StreamCodec<ByteBuf, End> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, End::serial, ByteBufCodecs.stringUtf8(64), End::journal, End::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** From the game: what the player did. In a conversation (serial is its number): go on, a choice, leave. In the journal: follow a quest (text is its id, empty for none). */
    public record Act(int serial, int what, int index, String text) implements CustomPacketPayload {
        public static final int NEXT = 0, CHOOSE = 1, LEAVE = 2, FOLLOW = 3;
        public static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "village_act"));
        public static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::serial, ByteBufCodecs.VAR_INT, Act::what, ByteBufCodecs.VAR_INT,
                Act::index, ByteBufCodecs.stringUtf8(200), Act::text, Act::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private VillageNet() {
    }

    static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1");
        r.playToClient(Locks.TYPE, Locks.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.lock.ClientUnlocks.told(unpack(p.json()));
        });
        r.playToClient(View.TYPE, View.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.village.ClientVillage.view(unpack(p.json()));
        });
        r.playToClient(Say.TYPE, Say.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.village.ClientVillage.say(unpack(p.json()));
        });
        r.playToClient(End.TYPE, End.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.village.ClientVillage.end(p);
        });
        r.playToServer(Act.TYPE, Act.CODEC, (a, ctx) -> {
            if (!(ctx.player() instanceof ServerPlayer p)) return;
            if (a.what() == Act.FOLLOW) Quests.follow(p, a.text());
            else Talks.act(p, a);
        });
    }

    public static byte[] pack(JsonObject o) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
                gz.write(o.toString().getBytes(StandardCharsets.UTF_8));
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The JSON of a packet, or an empty object when it does not read. */
    public static JsonObject unpack(byte[] bytes) {
        try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            return JsonParser.parseString(new String(gz.readNBytes(16 << 20), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            KronwerkeCore.LOGGER.warn("village: a packet that does not read: {}", e.toString());
            return new JsonObject();
        }
    }
}
