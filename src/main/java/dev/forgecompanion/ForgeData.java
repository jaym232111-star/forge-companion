package dev.forgecompanion;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.runelite.api.Skill;

final class ForgeData
{
    final String name;
    // Sidebar only. Never added to the snapshot.
    final Map<String, String> unlocks = new LinkedHashMap<>();
    final Map<Integer, Integer> supplies = new LinkedHashMap<>();
    final Map<Integer, Integer> bank = new LinkedHashMap<>();
    final Map<String, String> quests = new LinkedHashMap<>();
    final Map<Skill, Integer> levels = new LinkedHashMap<>();
    final Map<Skill, Integer> experience = new LinkedHashMap<>();
    final List<Offer> offers = new ArrayList<>();
    boolean bankSeen;
    long bankAt;

    ForgeData(String name)
    {
        this.name = name;
    }

    static final class Offer
    {
        final int slot;
        final String item;
        final String state;
        final int filled;
        final int total;
        final long price;

        Offer(int slot, String item, String state, int filled, int total, long price)
        {
            this.slot = slot;
            this.item = item;
            this.state = state;
            this.filled = filled;
            this.total = total;
            this.price = price;
        }
    }

    static String number(long n)
    {
        return NumberFormat.getIntegerInstance(Locale.US).format(n);
    }

    int count(int id)
    {
        return bank.getOrDefault(id, 0);
    }

    void add(int id, int quantity)
    {
        if (quantity > 0 && PlannerScope.ITEMS.contains(id))
        {
            bank.merge(id, quantity, (a,b) -> (int)Math.min(Integer.MAX_VALUE, (long)a + b));
        }
    }

    int prayers()
    {
        long bases = count(99) + Math.min((long)count(257) + count(207), count(227));
        return (int)Math.min(bases, count(231));
    }

    int steel()
    {
        return Math.min(count(440), count(453) / 2);
    }

    int glass()
    {
        return count(1775);
    }

    int finished()
    {
        return (int)quests.values().stream().filter("FINISHED"::equals).count();
    }

    long committed()
    {
        long gp = 0;
        for (Offer o : offers)
        {
            if ("BUYING".equals(o.state))
            {
                gp += Math.max(0, o.total - o.filled) * o.price;
            }
        }
        return gp;
    }

    // Explicit schema. No GE history, chat, inventory, account hash or world.
    String snapshot(long timestamp)
    {
        JsonObject root = new JsonObject();
        root.addProperty("source", "forge-companion");
        root.addProperty("schemaVersion", 1);
        root.addProperty("rsn", name);
        root.addProperty("timestamp", timestamp);
        JsonObject skills = new JsonObject();
        levels.forEach((skill, level) -> {
            JsonObject row = new JsonObject();
            row.addProperty("level", level);
            row.addProperty("xp", experience.get(skill));
            skills.add(skill.getName(), row);
        });
        root.add("skills", skills);
        JsonArray entries = new JsonArray();
        quests.forEach((quest, state) -> {
            JsonObject row = new JsonObject();
            row.addProperty("name", quest);
            row.addProperty("state", state);
            entries.add(row);
        });
        root.add("quests", entries);
        if (bankSeen)
        {
            JsonObject container = new JsonObject();
            JsonArray items = new JsonArray();
            bank.forEach((id, quantity) -> {
                JsonObject row = new JsonObject();
                row.addProperty("id", id);
                row.addProperty("quantity", quantity);
                items.add(row);
            });
            container.addProperty("loaded", true);
            container.addProperty("lastSeenTimestamp", bankAt);
            container.add("items", items);
            root.add("bank", container);
        }
        return root.toString();
    }
}
