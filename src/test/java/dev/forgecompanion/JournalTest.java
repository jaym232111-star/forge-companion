package dev.forgecompanion;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.Test;
import static org.junit.Assert.*;

public class JournalTest
{
    static Market example(long now)
    {
        JsonParser parser = new JsonParser();
        JsonArray mapping = parser.parse("[{id:20101,name:'Ankou gloves',limit:4}]").getAsJsonArray();
        JsonObject latest = parser.parse("{20101:{low:2675000,high:2902817,lowTime:" + now + ",highTime:" + now
            + "},8778:{high:450,highTime:" + now + "},8782:{high:1700,highTime:" + now + "}}").getAsJsonObject();
        JsonObject hour = parser.parse("{timestamp:" + now + ",data:{20101:{avgLowPrice:2675000,"
            + "avgHighPrice:2902817,lowPriceVolume:1,highPriceVolume:3}}}").getAsJsonObject();
        return new Market(mapping, latest, hour, hour, now);
    }

    private List<Market.Lot> lots(Market m, long now, int used)
    {
        return m.scan(now, 10000000, 1000000, 4, 100000, 4, "gloves", ForgePluginTest.fixture(), Map.of(20101, used));
    }

    private static java.awt.Component find(java.awt.Container parent, String key)
    {
        for (java.awt.Component child : parent.getComponents())
        {
            if (child instanceof javax.swing.JButton && key.equals(((javax.swing.JButton)child).getText())) return child;
            if (child instanceof javax.swing.JTextField && key.equals(child.getAccessibleContext().getAccessibleName())) return child;
            if (!key.contains("(") && !key.equals("Already bought in 4h") && child instanceof javax.swing.JLabel && ((javax.swing.JLabel)child).getText().contains(key)) return child;
            if (child instanceof java.awt.Container)
            {
                java.awt.Component hit = find((java.awt.Container)child, key);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    @Test
    public void interactiveJournal() throws Exception
    {
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            ForgePanel p = new ForgePanel(new net.runelite.client.game.SkillIconManager(), () -> {}, v -> {});
            try
            {
                p.refresh(ForgePluginTest.fixture(), null);
                p.journal.market = example(System.currentTimeMillis() / 1000);
                p.showView(3);
                ((javax.swing.JButton)find(p, "Guide & pace")).doClick();
                ((javax.swing.JTextField)find(p, "XP in 5 min (0 resets)")).setText("5000");
                ((javax.swing.JButton)find(p, "Set my pace")).doClick();
                assertNotNull(find(p, "measured pace"));
                ((javax.swing.JTextField)find(p, "Target level (up to 99)")).setText("1");
                ((javax.swing.JButton)find(p, "Compare methods")).doClick();
                assertNotNull(find(p, "higher target"));
                p.showView(4);
                assertNotNull(find(p, "Watch only"));
                ((javax.swing.JTextField)find(p, "Already bought in 4h")).setText("4");
                ((javax.swing.JButton)find(p, "Apply used units")).doClick();
                assertNotNull(find(p, "No matches"));
                ((javax.swing.JButton)find(p, "Reset used limits")).doClick();
                assertNotNull(find(p, "Ankou gloves"));
                p.refresh(null, null);
                assertNull(p.journal.market);
                assertNull(find(p, "Ankou gloves"));
            }
            finally { p.dispose(); }
        });
    }

    @Test
    public void thinTradeAndLimit()
    {
        Market m = example(100000);
        Market.Lot t = lots(m, 100000, 0).get(0);
        assertEquals(2675001, t.buy);
        assertEquals(2902816, t.sell);
        assertEquals(169759, t.net);
        assertEquals(141311, t.down);
        assertEquals(1, t.rank());
        assertEquals(1, t.qty);
        assertEquals(5000000, Market.tax(1500000000));
        assertTrue(lots(m, 100000, 4).isEmpty());
        assertTrue(lots(m, 100601, 0).isEmpty());
        assertFalse(m.ready(99939));
        assertEquals(0, m.price(8778, true, 121601));
    }

    @Test
    public void hourlyWindows()
    {
        Market.Lot t = lots(example(100000), 100000, 0).get(0);
        JsonArray rows = new JsonParser().parse("[{timestamp:100000,avgLowPrice:2675000,lowPriceVolume:1},"
            + "{timestamp:121600,avgHighPrice:2902816,highPriceVolume:2}]").getAsJsonArray();
        assertTrue(Market.compare(rows, t, 121600).startsWith("1 of 1"));
        assertTrue(Market.compare(rows, t, 144000).contains("unavailable"));
        t.sell++;
        assertTrue(Market.compare(rows, t, 121600).startsWith("0 of 1"));
    }

    @Test
    public void catalogAndRates()
    {
        assertEquals(30, Methods.ALL.length);
        for (Method m : Methods.ALL)
        {
            assertTrue(m.rate(m.min) > 0);
            for (int i = 0; i < m.inputs.length; i += 2) assertTrue(Journal.MATERIALS.containsKey(m.inputs[i]));
        }
        int start = Experience.getXpForLevel(80);
        Method oak = Methods.ALL[0];
        Method.Estimate slow = oak.estimate(80, start, 85, 85, 0, example(100000), 100000);
        Method.Estimate fast = Methods.ALL[4].estimate(80, start, 85, 85, 0, example(100000), 100000);
        assertEquals(1.73, slow.hours - fast.hours, .01);
        assertTrue(fast.cost > slow.cost);
        Market expensiveOak = example(100000);
        expensiveOak.latest.getAsJsonObject("8778").addProperty("high", 740);
        assertTrue(fast.cost < oak.estimate(80, start, 85, 85, 0, expensiveOak, 100000).cost);
        assertTrue(slow.wages > 0);
        assertEquals(1.0, oak.estimate(80, Experience.getXpForLevel(81) - 12000, 81, 85, 1000, null, 0).hours, .001);
        assertFalse(Methods.ALL[12].gate(ForgePluginTest.fixture(), 80).isEmpty());
    }
}
