package dev.forgecompanion;

import java.io.IOException;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.ScheduledExecutorService;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Player;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GrandExchangeOfferChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.Filepath;

@PluginDescriptor(
    name = "Forge Companion",
    internalName = "forge-companion",
    description = "Compare training methods, inspect GE spreads and track supplies, offers and runs",
    tags = {"ironman", "bank", "timers", "exchange"}
)
public class ForgePlugin extends Plugin
{
    @Inject private okhttp3.OkHttpClient http;
    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private ClientToolbar toolbar;
    @Inject private ItemManager itemManager;
    @Inject private SkillIconManager skillIcons;
    @Inject private ScheduledExecutorService executor;

    private NavigationButton nav;
    private volatile ForgePanel panel;
    private ForgeData current;
    private boolean dirty;
    private boolean questsDirty;
    private boolean bankDirty;
    private long lastQuestCheck;
    private long lastWrite;
    private boolean writing;
    private String syncPlayer;
    private boolean savePending;
    // Keep this across relogs and toggles. A new client also waits a full hour.
    private long autoCooldownStart = System.nanoTime();
    private volatile int generation;

    @Override
    protected void startUp()
    {
        panel = new ForgePanel(skillIcons, () -> clientThread.invokeLater(this::exportNow),
            enabled -> clientThread.invokeLater(() -> {
                syncPlayer = enabled && current != null ? current.name : null;
                savePending = false;
            }));
        panel.journal.connect(http, executor, itemManager);
        nav = NavigationButton.builder()
            .tooltip("Forge Companion")
            .icon(ForgePanel.anvil())
            .priority(6)
            .panel(panel)
            .build();
        toolbar.addNavigation(nav);
        clientThread.invokeLater(() -> {
            if (panel != null)
            {
                reset();
                bankDirty = client.getItemContainer(InventoryID.BANK) != null;
            }
        });
    }

    @Override
    protected void shutDown()
    {
        generation++;
        toolbar.removeNavigation(nav);
        panel.dispose();
        panel = null;
        current = null;
    }

    private void reset()
    {
        generation++;
        current = null;
        dirty = true;
        questsDirty = true;
        bankDirty = false;
        writing = false;
        lastWrite = 0;
        syncPlayer = null;
        savePending = false;
        update(null, null);
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        switch (event.getGameState())
        {
            case LOGIN_SCREEN:
            case HOPPING:
            case CONNECTION_LOST:
                reset();
                break;
            case LOGGED_IN:
                dirty = true;
                questsDirty = true;
                break;
            default:
                break;
        }
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event)
    {
        if (event.getContainerId() == InventoryID.BANK)
        {
            bankDirty = true;
            dirty = true;
        }
    }

    @Subscribe
    public void onGrandExchangeOfferChanged(GrandExchangeOfferChanged event)
    {
        dirty = true;
    }

    @Subscribe
    public void onStatChanged(StatChanged event)
    {
        dirty = true;
    }

    @Subscribe
    public void onWidgetClosed(WidgetClosed event)
    {
        if (event.getGroupId() == InterfaceID.BANKMAIN && syncPlayer != null)
        {
            savePending = true;
        }
    }

    static boolean autoSaveDue(long startNanos, long nowNanos)
    {
        return nowNanos - startNanos >= java.util.concurrent.TimeUnit.HOURS.toNanos(1);
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        if (client.getGameState() != GameState.LOGGED_IN || panel == null)
        {
            return;
        }
        Player player = client.getLocalPlayer();
        String name = player == null ? null : player.getName();
        if (name == null || name.isBlank())
        {
            return;
        }
        if (current != null && !name.equals(current.name))
        {
            reset();
        }
        if (current == null || dirty || System.currentTimeMillis() - lastQuestCheck >= 60000)
        {
            collect(name, false);
        }
        long nowNanos = System.nanoTime();
        if (savePending && !writing && name.equals(syncPlayer) && current.bankSeen
            && autoSaveDue(autoCooldownStart, nowNanos))
        {
            autoCooldownStart = nowNanos;
            savePending = false;
            exportNow();
        }
    }

    private void collect(String name, boolean force)
    {
        long now = System.currentTimeMillis();
        ForgeData next = new ForgeData(name);
        for (Skill skill : Skill.values())
        {
            if (skill.ordinal() >= client.getRealSkillLevels().length || "Overall".equals(skill.getName()))
            {
                continue;
            }
            int level = client.getRealSkillLevel(skill);
            if (level > 0)
            {
                next.levels.put(skill, level);
                next.experience.put(skill, client.getSkillExperience(skill));
            }
        }
        if (current == null || force || questsDirty || now - lastQuestCheck >= 60000)
        {
            for (Quest quest : Quest.values())
            {
                if (Journal.EXTRA.contains(quest.getName()))
                {
                    next.unlocks.put(quest.getName(), quest.getState(client).name());
                }
                if (PlannerScope.QUESTS.contains(quest.getName()))
                {
                    next.quests.put(quest.getName(), quest.getState(client).name());
                }
            }
            lastQuestCheck = now;
        }
        else
        {
            next.quests.putAll(current.quests);
            next.unlocks.putAll(current.unlocks);
        }
        ItemContainer container = client.getItemContainer(InventoryID.BANK);
        if (bankDirty && container != null)
        {
            for (Item item : container.getItems())
            {
                if (item != null && item.getId() > 0 && item.getQuantity() > 0)
                {
                    next.add(item.getId(), item.getQuantity());
                    if (Journal.MATERIALS.containsKey(item.getId()))
                    {
                        next.supplies.put(item.getId(), item.getQuantity());
                    }
                }
            }
            next.bankSeen = true;
            next.bankAt = now;
        }
        else if (current != null)
        {
            next.bank.putAll(current.bank);
            next.supplies.putAll(current.supplies);
            next.bankSeen = current.bankSeen;
            next.bankAt = current.bankAt;
        }
        GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
        for (int i = 0; i < offers.length; i++)
        {
            GrandExchangeOffer o = offers[i];
            if (o != null && o.getState() != GrandExchangeOfferState.EMPTY && o.getItemId() > 0)
            {
                String item = itemManager.getItemComposition(o.getItemId()).getName();
                next.offers.add(new ForgeData.Offer(i + 1, item, o.getState().name(),
                    o.getQuantitySold(), o.getTotalQuantity(), o.getPrice()));
            }
        }
        dirty = false;
        questsDirty = false;
        bankDirty = false;
        current = next;
        update(next, null);
    }

    private void update(ForgeData model, String status)
    {
        int token = generation;
        SwingUtilities.invokeLater(() -> {
            if (panel != null && token == generation)
            {
                panel.refresh(model, status);
            }
        });
    }

    private void exportNow()
    {
        if (panel == null || writing)
        {
            return;
        }
        Player player = client.getLocalPlayer();
        if (client.getGameState() != GameState.LOGGED_IN || current == null ||
            player == null || !current.name.equals(player.getName()))
        {
            update(null, "Log in and try again.");
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastWrite < 30000)
        {
            update(current, "Please wait 30 seconds between saves.");
            return;
        }
        collect(current.name, true);
        if (!current.bankSeen || current.levels.isEmpty())
        {
            update(current, "Open your bank before saving.");
            return;
        }
        savePending = false;
        int token = generation;
        ForgeData captured = current;
        writing = true;
        update(current, "Saving locally…");
        executor.execute(() -> {
            boolean saved = false;
            try
            {
                saved = writeSnapshot(captured, now, token);
            }
            catch (IOException | RuntimeException ex)
            {
                saved = false;
            }
            boolean success = saved;
            clientThread.invokeLater(() -> {
                if (token != generation || panel == null)
                {
                    return;
                }
                writing = false;
                if (success)
                {
                    lastWrite = now;
                    autoCooldownStart = System.nanoTime();
                }
                update(current, success ? "Saved latest.json for " + captured.name :
                    "Save failed. Check file access and retry.");
            });
        });
    }

    boolean writeSnapshot(ForgeData captured, long now, int token) throws IOException
    {
        Filepath dir = getPluginDirectory();
        dir.createDirectories();
        Filepath temp = dir.createTempFile("forge-", ".tmp");
        try
        {
            temp.write(captured.snapshot(now));
            if (token == generation)
            {
                temp.moveTo(dir.join("latest.json"), StandardCopyOption.REPLACE_EXISTING);
                return true;
            }
        }
        finally
        {
            temp.deleteIfExists();
        }
        return false;
    }
}
