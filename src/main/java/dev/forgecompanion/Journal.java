package dev.forgecompanion;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import javax.swing.Box;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import okhttp3.OkHttpClient;
import static dev.forgecompanion.ForgeData.number;
import static dev.forgecompanion.ForgePanel.*;

final class Journal
{
    static final Set<String> EXTRA = Set.of("Shilo Village", "Death on the Isle", "The Blood Moon Rises");
    static final Map<Integer, String> MATERIALS = Map.of(
        8778, "oak planks", 8780, "teak planks", 8782, "mahogany planks",
        1623, "uncut sapphires", 1617, "uncut diamonds", 1775, "molten glass",
        1391, "battlestaves", 573, "air orbs", 2509, "black d’hide leather", 3142, "raw karambwan");
    private static final Skill[] SKILLS = {Skill.CONSTRUCTION, Skill.CRAFTING, Skill.COOKING,
        Skill.FISHING, Skill.MINING, Skill.WOODCUTTING};

    private final ForgePanel panel;
    private OkHttpClient client;
    private Executor executor;
    private net.runelite.client.game.ItemManager itemManager;
    private final Map<String, Integer> samples = new HashMap<>();
    private final Map<Integer, Integer> used = new HashMap<>();
    private final Map<Integer, String> checks = new HashMap<>();
    private final Timer expiry = new Timer(1000, e -> expire());
    boolean rendered;
    Market market;
    private boolean busy, iron;
    private int token, page, target, pace = 85, income, cap = 8, units = 1, goal = 100000;
    private int budget = 100000000, floor = 1000000;
    private long lastFetch, lastHistory;
    private String status = "", search = "", error = "";
    private Skill skill = Skill.CONSTRUCTION;
    private Method detail;
    private JPanel results;
    private long deadline;

    Journal(ForgePanel panel) { this.panel = panel; }

    void connect(OkHttpClient client, Executor executor, net.runelite.client.game.ItemManager itemManager)
    {
        this.itemManager = itemManager;
        this.client = client;
        this.executor = executor;
    }

    void reset()
    {
        token++;
        expiry.stop();
        busy = rendered = iron = false;
        detail = null;
        skill = Skill.CONSTRUCTION;
        market = null;
        results = null;
        samples.clear();
        checks.clear();
        used.clear();
        status = search = error = "";
        target = page = income = 0;
        pace = 85;
        budget = 100000000;
        floor = 1000000;
        goal = 100000;
        units = 1;
        cap = 8;
    }

    private static long now() { return System.currentTimeMillis() / 1000; }

    private void expire()
    {
        if (!rendered)
        {
            expiry.stop();
            return;
        }
        if (results == null || now() < deadline) return;
        expiry.stop();
        results.removeAll();
        note(results, "Recheck prices and levels to keep estimates current.", GOLD);
        results.add(button("Recheck", this::redraw));
        results.revalidate();
        results.repaint();
    }

    private void redraw()
    {
        if (panel.view >= 3 && panel.data != null) panel.showView(panel.view);
    }

    private void request(Market.Lot lot)
    {
        if (busy || executor == null) return;
        if (lot != null && (market == null || !market.ready(now())))
        {
            status = "Refresh prices first.";
            redraw();
            return;
        }
        long wait = (lot == null ? lastFetch + 60 : lastHistory + 5) - now();
        if (wait > 0)
        {
            status = "Please wait " + wait + "s before retrying.";
            redraw();
            return;
        }
        if (lot == null) lastFetch = now();
        else lastHistory = now();
        int session = token;
        Market previous = market;
        busy = true;
        status = lot == null ? "Loading Wiki quotes…" : "Checking hourly history…";
        redraw();
        executor.execute(() -> {
            try
            {
                Market fresh = lot == null ? Market.fetch(client, previous == null ? null : previous.names) : previous;
                String history = lot == null ? "" : Market.history(client, lot);
                SwingUtilities.invokeLater(() -> {
                    if (token != session) return;
                    busy = false;
                    market = fresh;
                    if (lot == null) checks.clear();
                    else checks.put(lot.id, history);
                    status = lot == null ? "Wiki prices loaded." : "History checked for " + lot.name;
                    redraw();
                });
            }
            catch (Exception failure)
            {
                SwingUtilities.invokeLater(() -> {
                    if (token != session) return;
                    busy = false;
                    if (lot == null) market = null;
                    status = "Wiki request failed. Check connection and retry.";
                    redraw();
                });
            }
        });
    }

    void draw()
    {
        rendered = true;
        expiry.stop();
        JPanel head = panel.card(panel.view == 3 ? "Training journal" : "Low-limit trades", panel.view == 3 ? skill : null);
        if (panel.view == 4 || !iron)
        {
            note(head, "Optional OSRS Wiki prices. History sends the item ID. No player data.", MUTED);
            if (!busy) head.add(button(market == null ? "Load Wiki prices" : "Refresh prices", () -> request(null)));
            if (!status.isEmpty()) note(head, status, GOLD);
            if (market != null) note(head, "Fetched " + java.time.Instant.ofEpochSecond(market.fetched)
                .atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                + " local", PAPER);
        }
        results = new JPanel();
        results.setBackground(panel.content.getBackground());
        results.setLayout(new javax.swing.BoxLayout(results, javax.swing.BoxLayout.Y_AXIS));
        results.setAlignmentX(Component.LEFT_ALIGNMENT);
        if (!error.isEmpty()) note(head, error, GOLD);
        error = "";
        if (panel.view == 3) train(head);
        else merch(head);
        panel.content.add(results);
        if (market != null && panel.view == 4 && market.ready(now()))
        {
            deadline = now() + 60;
            deadline = Math.min(deadline, Math.min(market.fetched + 601,
                Math.min(Market.num(market.hour, "timestamp") + 10801, Market.num(market.pulse, "timestamp") + 901)));
            expiry.start();
        }
    }

    private JPanel card(String title)
    {
        JPanel block = new JPanel();
        block.setBackground(OAK);
        block.setBorder(javax.swing.BorderFactory.createCompoundBorder(
            javax.swing.BorderFactory.createMatteBorder(0, 2, 0, 0, new java.awt.Color(0xb87e3c)),
            javax.swing.BorderFactory.createEmptyBorder(5, 8, 8, 6)));
        block.setLayout(new javax.swing.BoxLayout(block, javax.swing.BoxLayout.Y_AXIS));
        block.setAlignmentX(Component.LEFT_ALIGNMENT);
        note(block, title, GOLD);
        results.add(block);
        results.add(Box.createVerticalStrut(7));
        return block;
    }

    private static JTextField field(JPanel box, String label, Object value)
    {
        note(box, label, MUTED);
        JTextField input = new JTextField(value instanceof Integer ? number((Integer)value) : value.toString(), 10);
        input.setBackground(new java.awt.Color(0x251f1b));
        input.setForeground(PAPER);
        input.setCaretColor(GOLD);
        input.setBorder(javax.swing.BorderFactory.createCompoundBorder(
            javax.swing.BorderFactory.createLineBorder(new java.awt.Color(0x876644)),
            javax.swing.BorderFactory.createEmptyBorder(3, 5, 3, 5)));
        input.getAccessibleContext().setAccessibleName(label);
        input.setAlignmentX(Component.LEFT_ALIGNMENT);
        input.setMaximumSize(new Dimension(172, 26));
        box.add(input);
        return input;
    }

    private static int read(JTextField input, int min, int max)
    {
        int n = Integer.parseInt(input.getText().replace(",", "").trim());
        if (n < min || n > max) throw new NumberFormatException();
        return n;
    }

    private static String hours(double h) { return String.format(Locale.US, "%.2f h", h); }

    private void train(JPanel head)
    {
        ForgeData data = panel.data;
        int level = data.levels.getOrDefault(skill, 1);
        JComboBox<Skill> choice = new JComboBox<>(SKILLS);
        choice.setSelectedItem(skill);
        choice.setBackground(OAK);
        choice.setForeground(PAPER);
        choice.setAlignmentX(Component.LEFT_ALIGNMENT);
        choice.getAccessibleContext().setAccessibleName("Training skill");
        choice.setMaximumSize(new Dimension(172, 28));
        choice.addActionListener(e -> {
            skill = (Skill)choice.getSelectedItem();
            detail = null;
            target = 0;
            redraw();
        });
        head.add(choice);
        if (level >= 99)
        {
            note(head, "Level 99 reached. Pick another skill.", LEAF);
            return;
        }
        int base = Math.max(Experience.getXpForLevel(level), data.experience.getOrDefault(skill, 0));
        if (target <= level) target = Math.min(99, level + 5);
        int gap = Experience.getXpForLevel(target) - base;
        note(head, "Level " + level + " to " + target + "  •  " + number(gap) + " XP", LEAF);
        JTextField end = field(head, "Target level (up to 99)", target);
        JTextField speed = field(head, "Guide pace (1–150%)", pace);
        JTextField worth = field(head, "Earning rate (gp/h)", income);
        JCheckBox own = new JCheckBox("Self-supply", iron);
        own.setBackground(OAK);
        own.setForeground(PAPER);
        own.setAlignmentX(Component.LEFT_ALIGNMENT);
        head.add(own);
        head.add(button("Compare methods", () -> {
            try
            {
                int t = read(end, level + 1, 99);
                int p = read(speed, 1, 150);
                income = read(worth, 0, Integer.MAX_VALUE);
                target = t;
                pace = p;
                iron = own.isSelected();
            }
            catch (NumberFormatException ex) { error = "Use whole numbers and a higher target level."; }
            redraw();
        }));
        List<Method.Estimate> options = new ArrayList<>();
        for (Method m : Methods.ALL)
        {
            if (m.skill == skill) options.add(m.estimate(level, base, target, pace,
                samples.getOrDefault(m.name, 0), iron ? null : market, now()));
        }
        options.sort(Comparator.comparingDouble(e -> e.method.gate(data, level).isEmpty() ? e.hours : Double.MAX_VALUE));
        Method.Estimate fast = options.get(0);
        List<Method.Estimate> priced = new ArrayList<>();
        for (Method.Estimate e : options)
        {
            if (e.method.gate(data, level).isEmpty() && e.cost != null) priced.add(e);
        }
        if (!priced.isEmpty())
        {
            Method.Estimate cheap = priced.stream().min(Comparator.comparingLong(e -> e.cost)).get();
            Method.Estimate best = priced.stream().min(Comparator.comparingDouble(e -> e.cost + e.hours * income)).get();
            JPanel bestCard = card("Time & supplies");
            note(bestCard, best.method.name + " wins at " + number(income) + " gp/h among priced methods.", LEAF);
            if (fast.cost != null && cheap.hours > fast.hours)
            {
                double saved = cheap.hours - fast.hours;
                note(bestCard, fast.method.name + " saves " + hours(saved) + " over " + cheap.method.name
                    + " at " + number(Math.round((fast.cost - cheap.cost) / saved)) + " gp per hour saved.", PAPER);
            }
            note(bestCard, "Input highs less after-tax output lows. Quotes expire after 6h.", MUTED);
        }
        for (Method.Estimate e : options)
        {
            Method m = e.method;
            JPanel box = card(m.name);
            String gate = m.gate(data, level);
            if (!gate.isEmpty()) note(box, "Needs " + gate, GOLD);
            else
            {
                note(box, hours(e.hours) + "  •  " + number(Math.round(gap / e.hours)) + " XP/h"
                    + (samples.containsKey(m.name) ? " · measured pace" : " · estimate"), LEAF);
                if (e.cost != null) note(box, number(e.cost) + " gp net cost", PAPER);
                else if (m.xp > 0 && !iron) note(box, "Cost needs fresh quotes.", MUTED);
                for (int j = 0; j < m.inputs.length; j += 2)
                {
                    int id = m.inputs[j];
                    long need = e.sets * m.inputs[j + 1];
                    note(box, number(need) + " " + MATERIALS.get(id) + (data.bankSeen
                        ? " · " + number(Math.max(0, need - data.supplies.getOrDefault(id, 0))) + " short" : ""), PAPER);
                }
                if (e.wages > 0) note(box, "Butler " + number(e.wages) + " gp", MUTED);
            }
            box.add(button(detail == m ? "Close guide" : "Guide & pace", () -> {
                detail = detail == m ? null : m;
                redraw();
            }));
            if (detail == m)
            {
                note(box, m.guide, PAPER);
                if (gate.isEmpty())
                {
                    JTextField sample = field(box, "XP in 5 min (0 resets)", samples.getOrDefault(m.name, 0));
                    box.add(button("Set my pace", () -> {
                        try
                        {
                            int xp = read(sample, 0, 500000);
                            if (xp == 0) samples.remove(m.name);
                            else samples.put(m.name, xp);
                        }
                        catch (NumberFormatException ex) { error = "Enter 0–500,000 XP."; }
                        redraw();
                    }));
                }
            }
        }
        note(results, "Refresh estimates with Compare after gaining XP. Guides assume listed gear and unlocks. Check diaries separately.", MUTED);
    }

    private void merch(JPanel head)
    {
        if (market == null)
        {
            note(results, "Load prices to scan. Results exclude active offers.", GOLD);
            return;
        }
        JTextField query = field(head, "Item contains", search);
        JTextField gp = field(head, "Free budget (gp)", budget);
        JTextField min = field(head, "Min. price (500K+)", floor);
        JTextField limit = field(head, "4h limit up to (1–10)", cap);
        JTextField gain = field(head, "Net goal each (gp)", goal);
        JTextField size = field(head, "Units per offer (1–4)", units);
        head.add(button("Find trades", () -> {
            try
            {
                int b = read(gp, 1, Integer.MAX_VALUE);
                int f = read(min, 500000, Integer.MAX_VALUE);
                int c = read(limit, 1, 10);
                int g = read(gain, 1, Integer.MAX_VALUE);
                int u = read(size, 1, 4);
                budget = b;
                floor = f;
                cap = c;
                goal = g;
                units = u;
                search = query.getText().trim();
                page = 0;
                checks.clear();
            }
            catch (NumberFormatException ex) { error = "Check ranges. Use positive whole GP amounts."; }
            redraw();
        }));
        if (!used.isEmpty()) head.add(button("Reset used limits", () -> { used.clear(); redraw(); }));
        if (!market.ready(now()))
        {
            note(results, "Quotes expired or delayed. Refresh prices to retry.", GOLD);
            return;
        }
        List<Market.Lot> lots = market.scan(now(), budget, floor, cap, goal, units, search, panel.data, used);
        if (lots.isEmpty())
        {
            note(results, "No matches. Check free GP, limits and item spelling.", GOLD);
            return;
        }
        page = Math.min(page, (lots.size() - 1) / 3);
        note(results, lots.size() + (lots.size() == 1 ? " match · page " : " matches · page ") + (page + 1) + " of " + ((lots.size() + 2) / 3)
            + ". Verify remaining limits in game. Enter used units manually each session.", MUTED);
        for (Market.Lot t : lots.subList(page * 3, Math.min(page * 3 + 3, lots.size())))
        {
            JPanel box = card(t.name);
            if (itemManager != null)
            {
                javax.swing.JLabel sprite = new javax.swing.JLabel();
                sprite.setAlignmentX(Component.LEFT_ALIGNMENT);
                sprite.setPreferredSize(new Dimension(36, 32));
                itemManager.getImage(t.id).addTo(sprite);
                box.add(sprite, 0);
            }
            note(box, t.gap > 0 ? "Wait for bid · " + number(t.gap) + " below entry"
                : t.flags.isEmpty() ? "Test one first" : "Watch only", t.rank() == 0 ? LEAF : GOLD);
            note(box, "Bid  " + number(t.buy) + " gp", PAPER);
            note(box, "Exit  " + number(t.sell) + " gp", PAPER);
            note(box, "Tax " + number(Market.tax(t.sell)) + " · Net " + number(t.net) + " each", LEAF);
            note(box, "Exit down 1%  ·  " + number(t.down) + " each", t.down <= 0 ? GOLD : MUTED);
            note(box, t.qty + " ×  ·  " + number(t.net * t.qty) + " gp net batch", PAPER);
            note(box, "Hourly low/high volume " + t.low + "/" + t.high + " · " + t.remaining + "/" + t.limit + " left", MUTED);
            if (!t.flags.isEmpty()) note(box, String.join(" · ", t.flags), GOLD);
            if (checks.containsKey(t.id)) note(box, checks.get(t.id), PAPER);
            else if (!busy) box.add(button("Check 7 days", () -> request(t)));
            JTextField spent = field(box, "Already bought in 4h", t.limit - t.remaining);
            box.add(button("Apply used units", () -> {
                try { used.put(t.id, read(spent, 0, t.limit)); }
                catch (NumberFormatException ex) { error = "Use 0 to " + t.limit + " units."; }
                redraw();
            }));
        }
        JPanel nav = new JPanel(new GridLayout(1, 2, 3, 0));
        nav.setAlignmentX(Component.LEFT_ALIGNMENT);
        nav.setBackground(panel.content.getBackground());
        if (page > 0) nav.add(button("Previous", () -> { page--; redraw(); }));
        if ((page + 1) * 3 < lots.size()) nav.add(button("Next", () -> { page++; redraw(); }));
        results.add(nav);
        note(results, "Uses latest, hourly and available 5m prices. Bids capped to your goal. No guaranteed fills. Clear used units when limits reset.", MUTED);
    }
}
