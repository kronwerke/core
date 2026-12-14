package de.kronwerke.core.event.voice;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.event.EventVoice;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;

/**
 * The hunt's side of Simple Voice Chat, found and loaded by the voice chat itself (so this class
 * and the voice chat's API are only ever touched where the voice chat is installed). Each box
 * and each train is a hidden, isolated group: who is in it hears only the others in it. A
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
            if (packet == null) packet = e.getPacket().toStaticSoundPacket();
            e.getVoicechat().sendStaticSoundPacketTo(c, packet);
        }
    }

    private static final class Groups implements EventVoice.Groups {
        private final VoicechatServerApi api;
        private final Map<String, Group> made = new HashMap<>();

        Groups(VoicechatServerApi api) {
            this.api = api;
        }

        @Override
        public void put(UUID player, String key) {
            VoicechatConnection c = api.getConnectionOf(player);
            if (c == null) return;
            if (key == null) {
                Group g = c.getGroup();
                if (g != null && made.values().stream().anyMatch(x -> x.getId().equals(g.getId()))) c.setGroup(null);
                return;
            }
            Group g = made.computeIfAbsent(key, k -> api.groupBuilder().setName("Jagd " + k).setHidden(true).setPersistent(false).setType(Group.Type.ISOLATED).build());
            if (c.getGroup() == null || !c.getGroup().getId().equals(g.getId())) c.setGroup(g);
        }

        @Override
        public void tidy(Set<String> used) {
            made.entrySet().removeIf(e -> {
                if (used.contains(e.getKey())) return false;
                api.removeGroup(e.getValue().getId());
                return true;
            });
        }

        @Override
        public void clear() {
            for (Group g : made.values()) api.removeGroup(g.getId());
            made.clear();
        }
    }
}
