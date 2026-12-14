package de.kronwerke.core.event.voice;

import java.util.HashMap;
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
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;

/**
 * The hunt's side of Simple Voice Chat, found and loaded by the voice chat itself (so this class
 * and the voice chat's API are only ever touched where the voice chat is installed). Each box
 * and each train is a hidden, isolated group: who is in it hears only the others in it.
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
