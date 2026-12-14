package de.kronwerke.core.event;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.village.VillageNet;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * What the hunt tells a game and what a game answers. The view (packed JSON, sent when it
 * changes) is everything the book and the corner of the screen show, and in a train which
 * scenery passes its windows; the tunnel darkens the view while the train jumps. A game
 * without them is not refused: the hunt then speaks through the chat alone.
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

    /** The train drives into a tunnel: the game darkens its view now, and the jump comes after so many ticks. */
    public record Tunnel(int ticks) implements CustomPacketPayload {
        public static final Type<Tunnel> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "hunt_tunnel"));
        public static final StreamCodec<ByteBuf, Tunnel> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Tunnel::ticks, Tunnel::new);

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
        r.playToClient(Tunnel.TYPE, Tunnel.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.event.TrainFx.tunnel(p.ticks());
        });
        r.playToServer(Act.TYPE, Act.CODEC, (a, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p) EventMode.act(p, a);
        });
    }
}
