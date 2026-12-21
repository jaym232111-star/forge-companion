package dev.forgecompanion;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.image.BufferedImage;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JCheckBox;
import java.util.function.Consumer;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.Timer;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.PluginPanel;

final class ForgePanel extends PluginPanel
{
    private static final Color INK = new Color(0x211c19);
    static final Color OAK = new Color(0x3c322a);
    static final Color GOLD = new Color(0xffce73);
    static final Color PAPER = new Color(0xf2e5ce);
    static final Color MUTED = new Color(0xc6b497);
    static final Color LEAF = new Color(0xb9e18b);
    private static final String[] RUNS = {"Birdhouses", "Giant seaweed", "Herb run", "Miscellania"};
    private static final int[] MINUTES = {50, 40, 80, 1440};
    private final long[] ends = new long[RUNS.length];
    private final JLabel[] countdown = new JLabel[RUNS.length];
    final Journal journal = new Journal(this);
    private final JButton[] tabs = new JButton[5];
    final JPanel content = column(INK);
    private final JLabel user = text("Waiting for login", MUTED, 12);
    private final Timer ticker = new Timer(1000, event -> tick());
    private final SkillIconManager icons;
    private final Runnable save;
    private final JCheckBox auto = new JCheckBox("Save after banking");
    ForgeData data;
    int view;
    private String message = "";

    ForgePanel(SkillIconManager icons, Runnable save, Consumer<Boolean> sync)
    {
        this.icons = icons;
        this.save = save;
        auto.setAlignmentX(LEFT_ALIGNMENT);
        auto.setBackground(INK);
        auto.setForeground(GOLD);
        auto.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        auto.addActionListener(event -> sync.accept(auto.isSelected()));
        setLayout(new BorderLayout());
        setBackground(INK);
        setBorder(BorderFactory.createEmptyBorder(9, 7, 10, 7));
        JPanel top = column(INK);
        JLabel banner = text(" FORGE", GOLD, 21);
        banner.setFont(new Font(Font.SERIF, Font.BOLD, 21));
        banner.setIcon(new ImageIcon(anvil()));
        top.add(banner);
        top.add(user);
        top.add(Box.createVerticalStrut(10));
        JPanel strip = new JPanel(new GridLayout(1, 3, 3, 0));
        JPanel books = new JPanel(new GridLayout(1, 2, 3, 0));
        books.setAlignmentX(LEFT_ALIGNMENT);
        books.setBackground(INK);
        strip.setBackground(INK);
        strip.setAlignmentX(LEFT_ALIGNMENT);
        String[] labels = {"Plan", "Offers", "Runs", "Train", "Merch"};
        for (int i = 0; i < labels.length; i++)
        {
            final int index = i;
            tabs[i] = button(labels[i], () -> showView(index));
            (i < 3 ? strip : books).add(tabs[i]);
        }
        top.add(strip);
        top.add(Box.createVerticalStrut(3));
        top.add(books);
        top.add(Box.createVerticalStrut(10));
        add(top, BorderLayout.NORTH);
        add(content, BorderLayout.CENTER);
        showView(0);
    }

    static BufferedImage anvil()
    {
        BufferedImage image = new BufferedImage(28, 28, BufferedImage.TYPE_INT_ARGB);
        Graphics g = image.createGraphics();
        g.setColor(GOLD);
        for (int[] point : new int[][]{{5, 4}, {11, 1}, {16, 4}, {20, 2}})
        {
            g.fillRect(point[0], point[1], 3, 3);
        }
        g.setColor(new Color(0xffe3a7));
        g.fillRect(1, 9, 26, 3);
        g.setColor(new Color(0xafa598));
        g.fillRect(4, 12, 21, 3);
        g.fillRect(8, 15, 13, 3);
        g.fillRect(11, 18, 7, 4);
        g.fillRect(6, 23, 18, 3);
        g.setColor(new Color(0x695d52));
        g.fillRect(9, 21, 12, 2);
        g.dispose();
        return image;
    }

    private static JLabel text(String value, Color color, int size)
    {
        JLabel label = new JLabel(value);
        label.setForeground(color);
        label.setFont(new Font(Font.SANS_SERIF, Font.BOLD, size));
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private static JPanel column(Color color)
    {
        JPanel panel = new JPanel();
        panel.setBackground(color);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setAlignmentX(LEFT_ALIGNMENT);
        return panel;
    }

    static JButton button(String label, Runnable action)
    {
        JButton b = new JButton(label);
        b.setForeground(PAPER);
        b.setBackground(OAK);
        b.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(0x876644)),
            BorderFactory.createEmptyBorder(7, 3, 7, 3)));
        b.setAlignmentX(LEFT_ALIGNMENT);
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        b.addActionListener(event -> action.run());
        return b;
    }

    private static String safe(String s)
    {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static void note(JPanel parent, String value, Color color)
    {
        JLabel desc = text("<html><div style='width:133px'>" + safe(value) + "</div></html>", color, 11);
        desc.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        parent.add(Box.createVerticalStrut(4));
        parent.add(desc);
    }

    JPanel card(String title, Skill skill)
    {
        JPanel block = column(OAK);
        block.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 2, 0, 0, new Color(0xb87e3c)),
            BorderFactory.createEmptyBorder(8, 8, 8, 6)));
        JLabel heading = text(title, GOLD, 13);
        if (skill != null)
        {
            heading.setIcon(new ImageIcon(icons.getSkillImage(skill, true)));
        }
        block.add(heading);
        content.add(block);
        content.add(Box.createVerticalStrut(7));
        return block;
    }

    void refresh(ForgeData next, String status)
    {
        if (next == null || data == null || !next.name.equals(data.name))
        {
            message = "";
            auto.setSelected(false);
            journal.reset();
            tabs[2].setText("Runs");
            java.util.Arrays.fill(ends, 0);
            java.util.Arrays.fill(countdown, null);
            ticker.stop();
        }
        data = next;
        if (status != null)
        {
            message = status;
        }
        user.setText(data == null ? "Waiting for login" : data.name + "  •  " + data.levels.size() + " skills");
        if (view >= 3 && next != null && journal.rendered) return;
        if (view != 2 || next == null || countdown[0] == null)
        {
            showView(view);
        }
    }

    void showView(int index)
    {
        view = index;
        journal.rendered = false;
        content.removeAll();
        for (int i = 0; i < tabs.length; i++)
        {
            tabs[i].setBackground(i == view ? new Color(0x81371d) : OAK);
            tabs[i].setForeground(i == view ? GOLD : PAPER);
        }
        if (data == null)
        {
            note(card("Your field journal", null), "Log in, then open your bank to see matching supplies. Wiki prices are optional.", PAPER);
        }
        else if (view == 0)
        {
            plan();
        }
        else if (view == 1)
        {
            offers();
        }
        else if (view >= 3)
        {
            journal.draw();
        }
        else
        {
            runs();
        }
        content.revalidate();
        content.repaint();
    }

    private void recipe(Skill skill, String title, int level, int amount, double rate, String detail)
    {
        JPanel block = card(title, skill);
        int current = data.levels.getOrDefault(skill, 1);
        String line = current < level ? skill.getName() + " " + current + " → " + level :
            ForgeData.number(amount) + " sets  •  " + ForgeData.number((long)(amount * rate)) + " XP";
        block.add(Box.createVerticalStrut(5));
        block.add(text(line, current < level ? GOLD : LEAF, 12));
        note(block, detail, PAPER);
    }

    private void plan()
    {
        if (!data.bankSeen)
        {
            note(card("Open your bank", null), "Check your bank once this session to calculate supplies. Worn or carried items are excluded.", PAPER);
        }
        else
        {
            recipe(Skill.HERBLORE, "Prayer potions", 38, data.prayers(), 87.5,
                ForgeData.number(data.count(231)) + " snape grass • " + ForgeData.number(data.count(99)) +
                " unfinished. Also counts ranarr with water vials.");
            recipe(Skill.SMITHING, "Steel bars", 30, data.steel(), 17.5,
                ForgeData.number(data.count(440)) + " iron ore • " + ForgeData.number(data.count(453)) +
                " coal. Standard furnace.");
            recipe(Skill.CRAFTING, "Unpowered orbs", 46, data.glass(), 52.5,
                "One molten glass per orb. Bring a glassblowing pipe.");
        }
        JPanel quest = card("Route quests", null);
        note(quest, data.finished() + " of " + data.quests.size() + " tracked quests complete.", PAPER);
        String[] milestones = {"Druidic Ritual", "Bone Voyage", "Lunar Diplomacy", "Song of the Elves"};
        for (String name : milestones)
        {
            String status = data.quests.get(name);
            if (status != null && !"FINISHED".equals(status))
            {
                note(quest, ("IN_PROGRESS".equals(status) ? "Continue " : "Check ") + name, GOLD);
                break;
            }
        }
        content.add(auto);
        note(content, "Bank closes queue a save. Waits one hour after startup or any save.", MUTED);
        content.add(Box.createVerticalStrut(7));
        JButton publish = button("Save Forge snapshot", save);
        publish.setEnabled(data.bankSeen);
        content.add(publish);
        note(content, "Replaces latest.json locally. Includes name, levels, XP, route quests and planner items only. No GE data.", MUTED);
        if (!message.isEmpty())
        {
            note(content, message, LEAF);
        }
    }

    private void offers()
    {
        JPanel total = card("Pending purchases", null);
        total.add(text(ForgeData.number(data.committed()) + " gp", LEAF, 14));
        note(total, "Unfilled buy quantity at your offer price.", MUTED);
        if (data.offers.isEmpty())
        {
            note(content, "No offers reported. Open the Grand Exchange to refresh.", PAPER);
        }
        for (ForgeData.Offer offer : data.offers)
        {
            JPanel block = card("Slot " + offer.slot + "  ·  " + offer.state.toLowerCase(Locale.ROOT).replace('_', ' '), null);
            note(block, offer.item, PAPER);
            JProgressBar progress = new JProgressBar(0, Math.max(1, offer.total));
            progress.setValue(offer.filled);
            progress.setForeground(LEAF);
            progress.setAlignmentX(LEFT_ALIGNMENT);
            progress.setPreferredSize(new Dimension(175, 6));
            progress.setMaximumSize(new Dimension(200, 6));
            block.add(Box.createVerticalStrut(6));
            block.add(progress);
            note(block, ForgeData.number(offer.filled) + "/" + ForgeData.number(offer.total) +
                " at " + ForgeData.number(offer.price) + " gp", MUTED);
        }
    }

    private void runs()
    {
        for (int i = 0; i < RUNS.length; i++)
        {
            final int index = i;
            JPanel block = card(RUNS[i], i == 0 ? Skill.HUNTER : i == 3 ? null : Skill.FARMING);
            countdown[i] = text("", LEAF, 15);
            block.add(countdown[i]);
            JPanel buttons = new JPanel(new GridLayout(1, 2, 4, 0));
            buttons.setBackground(OAK);
            buttons.setAlignmentX(LEFT_ALIGNMENT);
            buttons.add(button(ends[i] == 0 ? "Start" : "Restart", () -> {
                ends[index] = System.currentTimeMillis() + MINUTES[index] * 60000L;
                ticker.start();
                showView(2);
            }));
            buttons.add(button("Clear", () -> {
                ends[index] = 0;
                showView(2);
            }));
            block.add(Box.createVerticalStrut(6));
            block.add(buttons);
        }
        note(content, "Session reminders only. Logout and world hopping clear timers. Growth times can vary.", MUTED);
        tick();
    }

    private void tick()
    {
        long now = System.currentTimeMillis();
        boolean active = false;
        boolean due = false;
        for (int i = 0; i < ends.length; i++)
        {
            long seconds = (ends[i] - now + 999) / 1000;
            boolean ready = ends[i] != 0 && seconds <= 0;
            active |= seconds > 0;
            due |= ready;
            if (countdown[i] != null)
            {
                countdown[i].setText(ends[i] == 0 ? (i == 3 ? "24 hours" : MINUTES[i] + " min") :
                    ready ? "Ready to check" : String.format(Locale.ROOT, "%02d:%02d:%02d",
                    seconds / 3600, (seconds / 60) % 60, seconds % 60));
            }
        }
        tabs[2].setText(due ? "Runs •" : "Runs");
        if (!active)
        {
            ticker.stop();
        }
    }

    void dispose()
    {
        journal.reset();
        ticker.stop();
    }
}
