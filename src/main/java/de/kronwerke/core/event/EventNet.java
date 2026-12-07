package de.kronwerke.core.event;

import java.util.ArrayList;
import java.util.List;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.village.VillageNet;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * What the hunt tells a game and what a game answers. The view (packed JSON, sent when it
 * changes) is everything the book and the corner of the screen show; the marks (every second)
 * are where the arrow points and where the partners are. A game without them is not refused:
 * the hunt then speaks through the chat alone.
 */
public final class EventNet {
    private static final int MAX = 1 << 18;

    public record View(byte[] json) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "hunt_view"));
        public static final StreamCodec<ByteBuf, View> CODEC = StreamCodec.composite(ByteBufCodecs.byteArray(MAX), View::json, View::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** A partner on the map: name and where, in which dimension. */
    public record Mark(String name, String dim, double x, double y, double z) {
    }

    /**
     * Where the arrow points (dim empty for nowhere), how warm a little task's search is (0 for
     * none, 1 cold to 5 hot; then there is no arrow), and the partners.
     */
    public record Marks(String dim, double x, double y, double z, int heat, List<Mark> partners) implements CustomPacketPayload {
        public static final Type<Marks> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "hunt_marks"));
        public static final StreamCodec<FriendlyByteBuf, Marks> CODEC = StreamCodec.of((buf, m) -> {
            buf.writeUtf(m.dim(), 128);
            buf.writeDouble(m.x());
            buf.writeDouble(m.y());
            buf.writeDouble(m.z());
            buf.writeVarInt(m.heat());
            buf.writeVarInt(m.partners().size());
            for (Mark p : m.partners()) {
                buf.writeUtf(p.name(), 32);
                buf.writeUtf(p.dim(), 128);
                buf.writeDouble(p.x());
                buf.writeDouble(p.y());
                buf.writeDouble(p.z());
            }
        }, buf -> {
            String dim = buf.readUtf(128);
            double x = buf.readDouble(), y = buf.readDouble(), z = buf.readDouble();
            int heat = buf.readVarInt();
            int n = Math.min(8, buf.readVarInt());
            List<Mark> ps = new ArrayList<>();
            for (int i = 0; i < n; i++) ps.add(new Mark(buf.readUtf(32), buf.readUtf(128), buf.readDouble(), buf.readDouble(), buf.readDouble()));
            return new Marks(dim, x, y, z, heat, ps);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** From the game: an answer, the hint asked for. */
    public record Act(int what, String text) implements CustomPacketPayload {
        public static final int ANSWER = 0, HINT = 1;
        public static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "hunt_act"));
        public static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::what, ByteBufCodecs.stringUtf8(120), Act::text, Act::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private EventNet() {
    }

    public static void register(RegisterPayloadHandlersEvent e) {
        var r = e.registrar("1").optional();
        r.playToClient(View.TYPE, View.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.village.ClientHunt.view(VillageNet.unpack(p.json()));
        });
        r.playToClient(Marks.TYPE, Marks.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.village.ClientHunt.marks(p);
        });
        r.playToServer(Act.TYPE, Act.CODEC, (a, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p) EventMode.act(p, a);
        });
    }
}
