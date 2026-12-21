package dev.forgecompanion;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Arrays;
import java.util.stream.Collectors;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import org.junit.Test;
import static org.junit.Assert.*;

public class ForgePluginTest
{
    public static void main(String[] args) throws Exception
    {
        ExternalPluginManager.loadBuiltin(ForgePlugin.class);
        RuneLite.main(args);
    }

    @Test
    public void automaticSavesWaitAFullHour()
    {
        long start = 987654321L;
        long hour = 3_600_000_000_000L;
        assertFalse(ForgePlugin.autoSaveDue(start, start + hour / 12));
        assertFalse(ForgePlugin.autoSaveDue(start, start + hour - 1));
        assertTrue(ForgePlugin.autoSaveDue(start, start + hour));
        assertFalse(ForgePlugin.autoSaveDue(start + hour, start + hour + 1));
    }

    static ForgeData fixture()
    {
        ForgeData d = new ForgeData("Forge Demo");
        d.bankSeen = true;
        d.bankAt = System.currentTimeMillis();
        d.add(440, 145);
        d.add(453, 240);
        d.add(99, 12);
        d.add(231, 8);
        d.add(1775, 320);
        d.add(11832, 9);
        d.add(4151, 0);
        d.quests.put("Druidic Ritual", "FINISHED");
        d.quests.put("Bone Voyage", "IN_PROGRESS");
        d.quests.put("Lunar Diplomacy", "NOT_STARTED");
        for (Skill skill : Skill.values())
        {
            if (skill.ordinal() >= 24)
            {
                continue;
            }
            d.levels.put(skill, 50);
            d.experience.put(skill, 105000);
        }
        d.offers.add(new ForgeData.Offer(1, "Law rune", "BUYING", 600, 1000, 135));
        d.offers.add(new ForgeData.Offer(3, "Rune crossbow", "SELLING", 1, 4, 9200));
        d.offers.add(new ForgeData.Offer(5, "Shark", "BOUGHT", 200, 200, 750));
        return d;
    }

    @Test
    public void limitsAndRecipes()
    {
        ForgeData d = fixture();
        assertEquals(120, d.steel());
        assertEquals(8, d.prayers());
        assertEquals(320, d.glass());
        assertEquals(1, d.finished());
        assertEquals(54000, d.committed());
        d.add(231, 30);
        d.add(207, 7);
        d.add(227, 4);
        assertEquals(16, d.prayers());
    }

    @Test
    public void noAccountLeakage()
    {
        ForgeData d = fixture();
        assertEquals(0, d.count(11832));
        String json = d.snapshot(123);
        JsonObject root = new JsonParser().parse(json).getAsJsonObject();
        assertFalse(json.contains("Law rune"));
        assertFalse(json.contains("11832"));
        assertEquals(5, root.getAsJsonObject("bank").getAsJsonArray("items").size());
        assertEquals(24, root.getAsJsonObject("skills").size());
        assertFalse(new ForgeData("Next").snapshot(456).contains("bank"));
    }

    @Test
    public void largeQuantities()
    {
        ForgeData d = new ForgeData("Sample");
        d.add(440, Integer.MAX_VALUE);
        d.add(440, 30);
        assertEquals(Integer.MAX_VALUE, d.count(440));
        d.offers.add(new ForgeData.Offer(1, "Sample", "BUYING", 0, 50000, 100000));
        assertEquals(5000000000L, d.committed());
    }

    @Test
    public void supportedQuests()
    {
        var names = Arrays.stream(Quest.values()).map(Quest::getName).collect(Collectors.toSet());
        assertTrue(names.contains("Druidic Ritual"));
        assertTrue(names.contains("Bone Voyage"));
        assertTrue(PlannerScope.QUESTS.stream().filter(names::contains).count() >= 48);
    }

    @Test
    public void localSnapshotLifecycle() throws Exception
    {
        java.nio.file.Path home = java.nio.file.Path.of(System.getProperty("user.home"));
        assertEquals("test-home", home.getFileName().toString());
        ForgePlugin plugin = new ForgePlugin();
        ForgeData d = fixture();
        java.nio.file.Path file = home.resolve(".runelite/plugin-data/forge-companion/latest.json");
        assertTrue(plugin.writeSnapshot(d, 100, 0));
        assertEquals(d.snapshot(100), java.nio.file.Files.readString(file));
        assertFalse(plugin.writeSnapshot(d, 150, 1));
        assertEquals(d.snapshot(100), java.nio.file.Files.readString(file));
        assertTrue(plugin.writeSnapshot(d, 200, 0));
        assertEquals(d.snapshot(200), java.nio.file.Files.readString(file));
    }

    @Test
    public void panelTransitions() throws Exception
    {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            ForgePanel p = new ForgePanel(new net.runelite.client.game.SkillIconManager(), () -> {}, v -> {});
            p.refresh(fixture(), null);
            for (int i = 0; i < 5; i++)
            {
                p.showView(i);
                assertEquals(225, p.getPreferredSize().width);
                assertTrue(p.getPreferredSize().height > 100);
            }
            p.refresh(null, null);
            p.dispose();
        });
    }

    @Test
    public void hubDescriptorMatchesEntryPoint() throws Exception
    {
        var properties = new java.util.Properties();
        try (var reader = java.nio.file.Files.newBufferedReader(java.nio.file.Path.of("runelite-plugin.properties")))
        {
            properties.load(reader);
        }
        assertEquals(ForgePlugin.class.getName(), properties.getProperty("plugins"));
        assertEquals("standard", properties.getProperty("build"));
        assertEquals("Forge Companion", properties.getProperty("displayName"));
        assertFalse(properties.getProperty("author").isBlank());
        try (var input = java.nio.file.Files.newInputStream(java.nio.file.Path.of("icon.png")))
        {
            var icon = javax.imageio.ImageIO.read(input);
            assertNotNull(icon);
            assertTrue(icon.getWidth() <= 48 && icon.getHeight() <= 72);
        }
    }

    @Test
    public void snapshotFieldsAreExplicit()
    {
        JsonObject root = new JsonParser().parse(fixture().snapshot(100)).getAsJsonObject();
        assertEquals(java.util.Set.of("source", "schemaVersion", "rsn", "timestamp",
            "skills", "quests", "bank"), root.keySet());
        for (var item : root.getAsJsonObject("bank").getAsJsonArray("items"))
        {
            assertEquals(java.util.Set.of("id", "quantity"), item.getAsJsonObject().keySet());
        }
    }
}
