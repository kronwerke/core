package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import de.kronwerke.core.village.VillageNet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The journal: an open book (JournalBook) with a register tab for every villager the player
 * knows. The left page is the villager's (who it is, its quests, what it can open for the
 * player, the player's points, unlocks and lasting effects at the foot), the right page the
 * chosen quest's (its tasks and how far each is, what it gives, the button that puts it on the
 * screen's edge). Choosing another villager or quest turns a page (PageTurn): forward when it
 * comes later in the book, back when it comes earlier. Nobody met yet: a title page.
 *
 * It shows what the server last said (ClientVillage.view) and is drawn anew from it every
 * frame, so it changes while it is open. The book is laid at whole GUI pixels and never
 * scaled, so it is as sharp as the game's interface at every GUI scale.
 */
public final class JournalScreen extends Screen {
    /** The villager asked for (its kind), or empty for the followed quest's. */
    private final String request;
    private String villager = "", quest = "";
    private boolean picked;
    private int listScroll, pageScroll;
    private JournalBook book;
    private PageTurn turn;
    private final PageTurn.Faces faces = new PageTurn.Faces();
    /** What the last frame found under the mouse and how far its columns go. */
    private List<JournalPages.Spot> spots = List.of();
    private int[] listArea, pageArea;
    private int listMax, pageMax;

    /** At a villager's page (its kind), or with an empty name at the followed quest. */
    public JournalScreen(String villager) {
        super(Component.translatableWithFallback("kronwerke.village.journal", "Tagebuch"));
        this.request = villager;
    }

    @Override
    protected void init() {
        book = JournalBook.of(width, height);
        // a turn half done in a window of another size would not fit it
        turn = null;
    }

    @Override
    public void removed() {
        faces.close();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private JournalPages.Spread spread() {
        return new JournalPages.Spread(villager, quest, listScroll, pageScroll);
    }

    /** The quest a villager's page opens at: the followed one, else the first running, else the first. */
    private static String firstQuest(ClientVillage.Villager v, String followed) {
        String first = "";
        for (ClientVillage.Quest q : v.quests()) if (q.id().equals(followed)) return q.id();
        for (ClientVillage.Quest q : v.quests()) if (!q.done()) return q.id();
        for (ClientVillage.Quest q : v.quests()) return q.id();
        return first;
    }

    /** What is shown: until the player picks something, what was asked for; and never a villager or quest the server no longer names. */
    private void choose(ClientVillage.View view) {
        if (!picked) {
            String want = request;
            if (want.isEmpty()) {
                ClientVillage.Villager f = ClientVillage.villagerOf(view.followed());
                want = f != null ? f.kind() : view.villagers().isEmpty() ? "" : view.villagers().get(0).kind();
            }
            ClientVillage.Villager v = JournalPages.villager(view, want);
            if (v == null && !view.villagers().isEmpty()) v = view.villagers().get(0);
            villager = v == null ? "" : v.kind();
            quest = v == null ? "" : firstQuest(v, view.followed());
            return;
        }
        ClientVillage.Villager v = JournalPages.villager(view, villager);
        if (v == null) {
            v = view.villagers().isEmpty() ? null : view.villagers().get(0);
            villager = v == null ? "" : v.kind();
            quest = v == null ? "" : firstQuest(v, view.followed());
        } else if (JournalPages.quest(v, quest) == null) {
            quest = firstQuest(v, view.followed());
        }
    }

    private static List<String> kinds(ClientVillage.View view) {
        List<String> out = new ArrayList<>();
        for (ClientVillage.Villager v : view.villagers()) out.add(v.kind());
        return out;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderTransparentBackground(g);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        ClientVillage.View view = ClientVillage.view();
        choose(view);
        if (turn != null && turn.over()) turn = null;
        // the turning page's faces are drawn into their pictures before anything of the frame is on the screen
        if (turn != null) turn.paint(g, faces, book, font, view);
        renderBackground(g, mouseX, mouseY, partial);
        List<String> kinds = kinds(view);
        boolean live = turn == null;
        // the tab of the new spread comes to the front when the page passes the middle
        String chosen = live ? villager : turn.progress() < 0.5f ? turn.from.villager() : turn.to.villager();
        int hoverTab = live ? book.tabAt(kinds, chosen, mouseX, mouseY) : -1;
        book.drawBase(g, kinds, chosen, hoverTab);
        JournalPages pages = new JournalPages(font, book, view, JournalPages.SCREEN, mouseX, mouseY, live);
        if (live) {
            JournalPages.Spread now = spread();
            pages.left(g, now);
            pages.right(g, now);
        } else {
            // under the turning page: forward the old left page and the new right one, back the other way round
            pages.left(g, turn.forward ? turn.from : turn.to);
            pages.right(g, turn.forward ? turn.to : turn.from);
        }
        boolean closeHover = live && book.overClose(mouseX, mouseY);
        book.drawTop(g, closeHover);
        if (!live) {
            turn.draw(g, faces, book);
            return;
        }
        spots = List.copyOf(pages.spots);
        listArea = pages.listArea;
        pageArea = pages.pageArea;
        listMax = pages.listMax;
        pageMax = pages.pageMax;
        listScroll = Math.min(listScroll, listMax);
        pageScroll = Math.min(pageScroll, pageMax);
        List<Component> tip = new ArrayList<>(pages.tip);
        if (closeHover) tip = List.of(de.kronwerke.core.Text.t("ui.close", "Schließen (Esc)"));
        else if (hoverTab >= 0) {
            ClientVillage.Villager v = JournalPages.villager(view, kinds.get(hoverTab));
            if (v != null) tip = List.of(Component.literal(v.name()));
        }
        if (!tip.isEmpty()) g.renderComponentTooltip(font, tip, mouseX, mouseY);
    }

    // ---- turning to another spread ----

    private void open(String kind, String questId, boolean forward) {
        if (kind.equals(villager) && questId.equals(quest)) return;
        JournalPages.Spread from = spread();
        if (!kind.equals(villager)) listScroll = 0;
        pageScroll = 0;
        villager = kind;
        quest = questId;
        picked = true;
        turn = new PageTurn(from, spread(), forward);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
    }

    private void openVillager(String kind) {
        ClientVillage.View view = ClientVillage.view();
        ClientVillage.Villager v = JournalPages.villager(view, kind);
        if (v == null || kind.equals(villager)) return;
        List<String> kinds = kinds(view);
        open(kind, firstQuest(v, view.followed()), kinds.indexOf(kind) > kinds.indexOf(villager));
    }

    private void openQuest(String id) {
        ClientVillage.Villager v = JournalPages.villager(ClientVillage.view(), villager);
        if (v == null || id.equals(quest)) return;
        int at = -1, now = -1;
        for (int i = 0; i < v.quests().size(); i++) {
            if (v.quests().get(i).id().equals(id)) at = i;
            if (v.quests().get(i).id().equals(quest)) now = i;
        }
        open(villager, id, at > now);
    }

    /** The next or the previous of a list, or nothing at its end. */
    private static <T> T step(List<T> list, T now, int by) {
        int i = list.indexOf(now) + by;
        return i >= 0 && i < list.size() && list.indexOf(now) >= 0 ? list.get(i) : null;
    }

    private void follow(String questId) {
        boolean follows = questId.equals(ClientVillage.view().followed());
        PacketDistributor.sendToServer(new VillageNet.Act(0, VillageNet.Act.FOLLOW, 0, follows ? "" : questId));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    // ---- the mouse and the keys ----

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        int x = (int) Math.floor(mx), y = (int) Math.floor(my);
        if (book.overClose(x, y)) {
            onClose();
            return true;
        }
        ClientVillage.View view = ClientVillage.view();
        List<String> kinds = kinds(view);
        int tab = book.tabAt(kinds, villager, x, y);
        if (tab >= 0) {
            // a tab clicked while a page turns: that turn is cut short, the next one starts
            turn = null;
            openVillager(kinds.get(tab));
            return true;
        }
        // what lies on the pages is known again when they lie still
        if (turn != null) return true;
        for (JournalPages.Spot s : spots) {
            if (!s.in(x, y)) continue;
            if (s.action().equals("follow")) follow(s.quest());
            else if (s.action().equals("quest")) openQuest(s.quest());
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int x = (int) Math.floor(mx), y = (int) Math.floor(my);
        if (in(listArea, x, y)) listScroll = Math.max(0, Math.min(listMax, listScroll - (int) Math.round(dy * 13)));
        else if (in(pageArea, x, y)) pageScroll = Math.max(0, Math.min(pageMax, pageScroll - (int) Math.round(dy * 12)));
        return true;
    }

    private static boolean in(int[] a, int x, int y) {
        return a != null && x >= a[0] && x < a[2] && y >= a[1] && y < a[3];
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (ClientVillage.JOURNAL.matches(key, scan)) {
            onClose();
            return true;
        }
        ClientVillage.View view = ClientVillage.view();
        // the arrows leaf through the book: left and right from villager to villager, up and down through the quests
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            String next = step(kinds(view), villager, key == GLFW.GLFW_KEY_RIGHT ? 1 : -1);
            if (next != null) {
                turn = null;
                openVillager(next);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            ClientVillage.Villager v = JournalPages.villager(view, villager);
            if (v != null) {
                List<String> ids = new ArrayList<>();
                for (ClientVillage.Quest q : v.quests()) ids.add(q.id());
                String next = step(ids, quest, key == GLFW.GLFW_KEY_DOWN ? 1 : -1);
                if (next != null) {
                    turn = null;
                    openQuest(next);
                }
            }
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
