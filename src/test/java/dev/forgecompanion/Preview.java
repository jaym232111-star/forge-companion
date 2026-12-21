package dev.forgecompanion;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import net.runelite.client.game.SkillIconManager;

public final class Preview
{
    private static void layout(Container c)
    {
        c.doLayout();
        for (Component child : c.getComponents())
        {
            if (child instanceof Container)
            {
                layout((Container)child);
            }
        }
    }

    public static void main(String[] args) throws Exception
    {
        Path dir = Files.createDirectories(Path.of("build", "preview"));
        ForgeData model = ForgePluginTest.fixture();
        Files.writeString(dir.resolve("sample.json"), model.snapshot(System.currentTimeMillis()));
        ImageIO.write(ForgePanel.anvil(), "png", dir.resolve("icon.png").toFile());
        SwingUtilities.invokeAndWait(() -> {
            ForgePanel panel = new ForgePanel(new SkillIconManager(), () -> {}, enabled -> {});
            panel.refresh(model, null);
            model.levels.put(net.runelite.api.Skill.CONSTRUCTION, 80);
            model.experience.put(net.runelite.api.Skill.CONSTRUCTION, net.runelite.api.Experience.getXpForLevel(80));
            panel.journal.market = JournalTest.example(System.currentTimeMillis() / 1000);
            for (int i = 0; i < 5; i++)
            {
                panel.showView(i);
                panel.setSize(225, panel.getPreferredSize().height);
                layout(panel);
                BufferedImage image = new BufferedImage(225, panel.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = image.createGraphics();
                panel.printAll(g);
                g.dispose();
                try
                {
                    ImageIO.write(image, "png", dir.resolve("view" + i + ".png").toFile());
                }
                catch (Exception ex)
                {
                    throw new IllegalStateException(ex);
                }
            }
            panel.dispose();
        });
    }
}
