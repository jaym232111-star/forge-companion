# Forge Companion

[Install free from the RuneLite Plugin Hub](https://runelite.net/plugin-hub/show/forge-companion) · Independent fan project, unaffiliated with Jagex.

**How many steel bars can you make before you run out of coal?** Open your bank to check supplies for steel bars, prayer potions and unpowered orbs. Switch tabs to review GE fills or start a birdhouse timer.

In RuneLite, open **Configuration → Plugin Hub**, search **Forge Companion** by **jaym232111-star** and select **Install**. No separate account, subscription or manual JAR download is required.

![Plan preview](docs/plan.png) ![Exchange preview](docs/offers.png) ![Run timers](docs/runs.png)

Previews use fictional data and the Java Swing renderer. RuneLite theme and scaling can change the appearance.

## Using the sidebar

- **Plan** — open a bank. See how many prayer potions, standard-furnace steel bars or unpowered orbs your supplies cover. Estimates exclude prep XP and assume required tools and unlocks. The quest card counts the tracked route quests exposed by the installed RuneLite API.
- **Offers** — see each reported GE offer, its fill count, unit price and the GP reserved by outstanding purchases. This is read-only. It never places an offer or modifies the game.
- **Runs** — start, restart or clear reminders for birdhouses, giant seaweed, herbs or Miscellania. These are independent session timers. World hops, disconnects and logout clear them. Forge desktop timers and Discord settings are separate.

## Local development

Use a JDK such as 17 or 21. Gradle 8.13 builds Java 11 bytecode. The default dependency is RuneLite 1.13.10. The first build downloads public dependencies.

On Windows, extract the complete source archive and double-click **Run-Forge.cmd**. For other platforms run `./gradlew test run`. The launcher runs the tests and starts a separate development client with the plugin loaded. Find Forge Companion in RuneLite settings and select the anvil icon. Do not put the development JAR in a live RuneLite installation. This is not a Plugin Hub listing. Jagex account authentication may require separate developer setup. No passwords or tokens belong in this repository.

Run `./gradlew clean test jar preview` for the automated checks and synthetic screenshots. Test output stays under build/. Before a release, test login, logout, banking, world hops, offers and the sidebar with a real client. Developer mode does not confer Plugin Hub approval.

## Optional local link

1. Log in, open your bank and select **Save Forge snapshot**. The first save creates the plugin folder. Later saves replace the file.
2. In Forge desktop, open Ironman → RuneLite imports → Link Forge Companion in Chrome or Edge. Choose `%USERPROFILE%\.runelite\plugin-data\forge-companion\latest.json` on Windows or `~/.runelite/plugin-data/forge-companion/latest.json` elsewhere.
3. Confirm the player and preview before applying. If the browser lacks local file linking, choose the file through the ordinary JSON importer.
4. Enable **Save after banking** only if you want later updates. Bank closes queue a local save, at most once per hour. The first automatic save waits one hour from plugin startup. Any successful save restarts the hour. Relogging or toggling this option cannot shorten the wait. Manual saves have a 30-second cooldown. The Forge browser tab checks the selected file every 15 seconds while Ironman is visible. Reloading ends the link. A different player requires a fresh preview.

The plugin works without Forge desktop or any paid service. It makes no network requests. Saving shares your display name, base levels, XP, timestamps, quest states and quantities for a fixed set of planner item IDs. See PlannerScope.java for the allowlist. No chat, world, location, credentials, account hash, GE orders, equipment or unrelated bank items are included. The local file is plain text. Do not publish it. Each save replaces the previous character's file. To stop, uncheck automatic saves, unlink the browser and delete the file if desired. Use Remove imports in Forge to clear the browser's bank and quest snapshot separately. Item images and Hiscores in the separate desktop app use their own online services.

## Release checks

Run the tests with the Gradle wrapper. The snapshot test uses an isolated test home. Never attach a real snapshot, account configuration or login details to a bug report.

Before submitting a new version, verify these actions in a development client.

- Confirm all three tabs render after login. Open and close a bank and check a recipe count by hand.
- Inspect an existing GE offer without changing it. Check the remaining buy cost.
- Start and clear a field timer. Check that switching accounts or hopping clears the prior session.
- Save a snapshot, inspect the scoped output, then verify that auto-save stays off until explicitly enabled. Check the cooldown and disable the plugin to confirm the sidebar is removed.

## Distribution

The repository contains a standard Java Plugin Hub descriptor. The plugin requires a source review and acceptance by RuneLite maintainers. Review the [Plugin Hub guide](https://github.com/runelite/plugin-hub) and [review policies](https://github.com/runelite/runelite/wiki/Rejected-or-Rolled-Back-Features) before submitting. In particular, the scope and frequency of snapshots remain subject to review.
