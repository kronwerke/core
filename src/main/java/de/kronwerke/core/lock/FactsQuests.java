package de.kronwerke.core.lock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.loot.RewardTable;
import dev.ftb.mods.ftbquests.quest.loot.WeightedReward;
import dev.ftb.mods.ftbquests.quest.reward.ItemReward;
import dev.ftb.mods.ftbquests.quest.reward.RandomReward;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.ftb.mods.ftbquests.quest.task.ItemTask;
import dev.ftb.mods.ftbquests.quest.task.Task;

/**
 * The quest book for the facts dump: what every quest asks for and what it gives. A reward is
 * a way to an item that no recipe shows. Only loaded when FTB Quests is there.
 */
final class FactsQuests {
    private FactsQuests() {
    }

    /** Writes quests.json and answers how many quests it holds, or -1 when the book is not loaded. */
    static int write(Path folder, FactsScan scan) throws IOException {
        ServerQuestFile file = ServerQuestFile.INSTANCE;
        if (file == null) return -1;
        JsonArray quests = new JsonArray();
        file.forAllQuests(q -> {
            JsonObject o = new JsonObject();
            o.addProperty("id", q.getCodeString());
            o.addProperty("chapter", q.getChapter().getPath().map(p -> p.getFileName().toString()).orElse(q.getChapter().getCodeString()));
            o.addProperty("chapter_title", q.getChapter().getRawTitle());
            o.addProperty("title", q.getRawTitle());
            JsonArray deps = new JsonArray();
            q.streamDependencies().forEach(d -> deps.add(d.getCodeString()));
            if (!deps.isEmpty()) o.add("after", deps);
            JsonArray tasks = new JsonArray();
            for (Task t : q.getTasks()) {
                JsonObject task = new JsonObject();
                task.addProperty("kind", t.getClass().getSimpleName());
                if (t instanceof ItemTask item && !item.getItemStack().isEmpty()) {
                    task.add("item", scan.stack(item.getItemStack(), ""));
                    task.addProperty("count", item.getMaxProgress());
                }
                tasks.add(task);
            }
            o.add("tasks", tasks);
            JsonArray rewards = new JsonArray();
            for (Reward r : q.getRewards()) rewards.add(reward(r, scan));
            o.add("rewards", rewards);
            quests.add(o);
        });
        JsonObject tables = new JsonObject();
        for (RewardTable table : file.getRewardTables()) {
            JsonObject o = new JsonObject();
            o.addProperty("title", table.getRawTitle());
            JsonArray rewards = new JsonArray();
            for (WeightedReward w : table.getWeightedRewards()) rewards.add(reward(w.getReward(), scan));
            o.add("rewards", rewards);
            tables.add(table.getCodeString(), o);
        }
        JsonObject root = new JsonObject();
        root.add("quests", quests);
        root.add("tables", tables);
        Files.writeString(folder.resolve("quests.json"), root.toString(), StandardCharsets.UTF_8);
        return quests.size();
    }

    private static JsonObject reward(Reward r, FactsScan scan) {
        JsonObject o = new JsonObject();
        o.addProperty("kind", r.getClass().getSimpleName());
        if (r instanceof ItemReward item && !item.getItem().isEmpty()) {
            o.add("item", scan.stack(item.getItem(), ""));
            o.addProperty("count", item.getCount());
        } else if (r instanceof RandomReward random && random.getTable() != null) {
            o.addProperty("table", random.getTable().getCodeString());
        }
        return o;
    }
}
