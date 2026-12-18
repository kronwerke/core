package de.kronwerke.core.event.voice;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import de.kronwerke.core.event.EventVoice;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.CreateGroupEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.JoinGroupEvent;
import de.maxhenkel.voicechat.api.events.LeaveGroupEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;
import net.minecraft.server.level.ServerPlayer;

/**
 * The hunt's side of Simple Voice Chat, found and loaded by the voice chat itself (so this class
 * and the voice chat's API are only ever touched where the voice chat is installed). Each box
 * and each train is an isolated group: who is in it hears only the others in it, and players
 * neither leave it nor get into another one by themselves. The team (operators) sees all of them
 * in the voice chat's own panel and goes in and out as it likes. A
 * commentator who listens to a group is not in it: what its members say is passed on to them
 * alone, so the group neither sees nor hears them.
 */
@ForgeVoicechatPlugin
public final class EventVoicePlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return KronwerkeCore.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration r) {
        r.registerEvent(VoicechatServerStartedEvent.class, e -> EventVoice.groups(new Groups(e.getVoicechat())));
        r.registerEvent(VoicechatServerStoppedEvent.class, e -> EventVoice.groups(null));
        r.registerEvent(MicrophonePacketEvent.class, EventVoicePlugin::passOn);
        r.registerEvent(LeaveGroupEvent.class, EventVoicePlugin::leave);
        r.registerEvent(JoinGroupEvent.class, EventVoicePlugin::join);
        r.registerEvent(CreateGroupEvent.class, EventVoicePlugin::create);
    }

    /** The hunt itself moves somebody: its own steps are never stopped. All of it happens on the server's thread. */
    private static boolean moving;
    /** The groups running now, for the events. */
    private static Groups running;

    private static ServerPlayer player(VoicechatConnection c) {
        return c != null && c.getPlayer().getPlayer() instanceof ServerPlayer p ? p : null;
    }

    /** Somebody of the team: goes where they like. */
    private static boolean team(ServerPlayer p) {
        return p.hasPermissions(2);
    }

    /** A player stays in the group of their station or train. */
    private static void leave(LeaveGroupEvent e) {
        ServerPlayer p = player(e.getConnection());
        if (moving || p == null || running == null) return;
        if (!team(p) && EventVoice.groupOf(p.getUUID()) != null) {
            e.cancel();
            p.sendSystemMessage(Text.t("event.voice.stay", "Du bleibst bei deinem Partner im Sprachchat, bis ihr fertig seid."));
            return;
        }
        running.guests.remove(p.getUUID());
    }

    /** Into a group of the hunt goes nobody by themselves but the team; and who is in one goes into no other. */
    private static void join(JoinGroupEvent e) {
        ServerPlayer p = player(e.getConnection());
        if (moving || p == null || running == null || e.getGroup() == null) return;
        boolean ours = running.ours(e.getGroup().getId());
        if (team(p)) {
            if (ours) running.guests.put(p.getUUID(), e.getGroup().getId());
            else running.guests.remove(p.getUUID());
            return;
        }
        if (!ours && EventVoice.groupOf(p.getUUID()) == null) return;
        e.cancel();
        p.sendSystemMessage(Text.t("event.voice.theirs", "In die Gruppen der Jagd kommst du nur mit deinem Partner."));
    }

    private static void create(CreateGroupEvent e) {
        ServerPlayer p = player(e.getConnection());
        if (moving || p == null || running == null) return;
        if (!team(p) && EventVoice.groupOf(p.getUUID()) != null) e.cancel();
    }

    /** A member of a group speaks: the commentators who listen to the group hear it too, as a voice without a place. */
    private static void passOn(MicrophonePacketEvent e) {
        VoicechatConnection from = e.getSenderConnection();
        if (from == null) return;
        UUID speaker = from.getPlayer().getUuid();
        List<UUID> to = EventVoice.listenersOf(speaker);
        if (to.isEmpty()) return;
        StaticSoundPacket packet = null;
        for (UUID id : to) {
            if (id.equals(speaker)) continue;
            VoicechatConnection c = e.getVoicechat().getConnectionOf(id);
            if (c == null || !c.isConnected() || c.isDisabled()) continue;
            // a guest in the same group hears them anyway
            if (c.getGroup() != null && from.getGroup() != null && c.getGroup().getId().equals(from.getGroup().getId())) continue;
            if (packet == null) packet = e.getPacket().toStaticSoundPacket();
            e.getVoicechat().sendStaticSoundPacketTo(c, packet);
        }
    }

    private static final class Groups implements EventVoice.Groups {
        private final VoicechatServerApi api;
        private final Map<String, Group> made = new HashMap<>();

        /** The team's members in a group of the hunt: when it ends, they are let out. */
        private final Map<UUID, UUID> guests = new HashMap<>();

        Groups(VoicechatServerApi api) {
            this.api = api;
            running = this;
        }

        boolean ours(UUID group) {
            for (Group g : made.values()) if (g.getId().equals(group)) return true;
            return false;
        }

        private void move(VoicechatConnection c, Group g) {
            moving = true;
            try {
                c.setGroup(g);
            } finally {
                moving = false;
            }
        }

        /** A group ends: the guests in it go out, so that nobody is left alone in it, then it is taken off the panel. */
        private void end(Group g) {
            guests.entrySet().removeIf(x -> {
                if (!x.getValue().equals(g.getId())) return false;
                VoicechatConnection c = api.getConnectionOf(x.getKey());
                if (c != null && c.getGroup() != null && c.getGroup().getId().equals(g.getId())) move(c, null);
                return true;
            });
            api.removeGroup(g.getId());
        }

        @Override
        public void put(UUID player, String key, String name) {
            VoicechatConnection c = api.getConnectionOf(player);
            if (c == null) return;
            guests.remove(player);
            if (key == null) {
                Group g = c.getGroup();
                if (g != null && ours(g.getId())) move(c, null);
                return;
            }
            Group g = made.computeIfAbsent(key, k -> api.groupBuilder().setName(name).setHidden(false).setPersistent(false).setType(Group.Type.ISOLATED).build());
            if (c.getGroup() == null || !c.getGroup().getId().equals(g.getId())) {
                UUID before = c.getGroup() == null ? null : c.getGroup().getId();
                move(c, g);
                // from the train to the station: a guest goes along with them
                for (var x : guests.entrySet()) {
                    if (!x.getValue().equals(before)) continue;
                    VoicechatConnection guest = api.getConnectionOf(x.getKey());
                    if (guest == null) continue;
                    move(guest, g);
                    x.setValue(g.getId());
                }
            }
        }

        @Override
        public void tidy(Set<String> used) {
            made.entrySet().removeIf(e -> {
                if (used.contains(e.getKey())) return false;
                end(e.getValue());
                return true;
            });
        }

        @Override
        public void clear() {
            for (Group g : List.copyOf(made.values())) end(g);
            made.clear();
            guests.clear();
        }
    }
}
