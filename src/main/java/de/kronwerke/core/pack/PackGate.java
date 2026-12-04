package de.kronwerke.core.pack;

import java.util.function.Consumer;

import de.kronwerke.core.KronwerkeCore;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Nobody joins with another version of the pack than the server's.
 *
 * Until 1.0.0 a game with an older pack often still got in, as long as the mods happened to
 * agree, and then met recipes, quests or screens that did not fit. Now the server asks every
 * new connection, while it is still being set up, which pack it runs, and ends it with a plain
 * sentence if the answer is not its own version. A game that cannot even answer is older than
 * this question.
 *
 * A server without kronwerke/pack.json (a development setup) asks nothing.
 */
public final class PackGate {
    public static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type(KronwerkeCore.MOD_ID + ":pack");

    /** The server's question; it tells its own version along. */
    public record Ask(String version) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "pack_ask"));
        public static final StreamCodec<ByteBuf, Ask> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(64), Ask::version, Ask::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The game's answer. */
    public record Say(String version) implements CustomPacketPayload {
        public static final Type<Say> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "pack_say"));
        public static final StreamCodec<ByteBuf, Say> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(64), Say::version, Say::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private PackGate() {
    }

    public static void register(PayloadRegistrar r) {
        r.configurationToClient(Ask.TYPE, Ask.CODEC, (ask, ctx) -> {
            // a game that is behind will be turned away in a moment; it remembers for which version (client/PackUpdate)
            if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.PackUpdate.door(ask.version());
            ctx.reply(new Say(PackVersion.get()));
        });
        r.configurationToServer(Say.TYPE, Say.CODEC, PackGate::onSay);
    }

    public static void onTasks(RegisterConfigurationTasksEvent e) {
        if (PackVersion.get().isEmpty()) return;
        if (e.getListener() instanceof ServerConfigurationPacketListenerImpl impl) e.register(new Task(impl));
    }

    private record Task(ServerConfigurationPacketListenerImpl listener) implements ICustomConfigurationTask {
        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            String mine = PackVersion.get();
            if (!listener.hasChannel(Say.TYPE)) {
                KronwerkeCore.LOGGER.info("{} is turned away: a pack from before the version check (the server runs {})", listener.getOwner().getName(), mine);
                listener.disconnect(Component.literal("Dein Kronwerke-Pack ist zu alt. Der Server läuft mit Version " + mine + ".\nNeu installieren: kronwerke.com/installieren\n\n"
                        + "Your Kronwerke pack is too old. The server runs version " + mine + ".\nInstall it again: kronwerke.com/en/install"));
                return;
            }
            sender.accept(new Ask(mine));
        }

        @Override
        public Type type() {
            return TYPE;
        }
    }

    private static void onSay(Say say, IPayloadContext ctx) {
        String mine = PackVersion.get();
        if (mine.equals(say.version())) {
            ctx.finishCurrentTask(TYPE);
            return;
        }
        KronwerkeCore.LOGGER.info("A game with pack {} is turned away: the server runs {}", say.version().isEmpty() ? "unknown" : say.version(), mine);
        ctx.disconnect(Component.translatable("kronwerke.pack.behind", mine, say.version().isEmpty() ? "?" : say.version()));
    }
}
