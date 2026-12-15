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

    /** From the game: an answer, the hint asked for, "are we done", on without the solution. */
    public record Act(int what, String text) implements CustomPacketPayload {
        public static final int ANSWER = 0, HINT = 1, CHECK = 2, SKIP = 3;
        public static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "hunt_act"));
        public static final StreamCodec<ByteBuf, Act> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Act::what, ByteBufCodecs.stringUtf8(120), Act::text, Act::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** To a commentator (event/EventCast), about once a second: every group of the hunt, where it is and how long, and whom they follow. */
    public record Cast(byte[] json) implements CustomPacketPayload {
        public static final Type<Cast> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "hunt_cast"));
        public static final StreamCodec<ByteBuf, Cast> CODEC = StreamCodec.composite(ByteBufCodecs.byteArray(MAX), Cast::json, Cast::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** From a commentator's game: a key of the commentator mode (the next or the previous player, the free camera, listening). */
    public record CastKey(int what) implements CustomPacketPayload {
        public static final int NEXT = 0, PREV = 1, FREE = 2, LISTEN = 3;
        public static final Type<CastKey> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "hunt_cast_key"));
        public static final StreamCodec<ByteBuf, CastKey> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, CastKey::what, CastKey::new);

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
        r.playToClient(Cast.TYPE, Cast.CODEC, (p, ctx) -> {
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.event.Caster.overview(VillageNet.unpack(p.json()));
        });
        r.playToServer(CastKey.TYPE, CastKey.CODEC, (k, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p) EventCast.key(p, k.what());
        });
        r.playToServer(Act.TYPE, Act.CODEC, (a, ctx) -> {
            if (ctx.player() instanceof ServerPlayer p) EventMode.act(p, a);
        });
    }
}
