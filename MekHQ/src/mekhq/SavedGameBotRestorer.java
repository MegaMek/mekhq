/*
 * Copyright (C) 2026 The MegaMek Team. All Rights Reserved.
 *
 * This file is part of MekHQ.
 *
 * MekHQ is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License (GPL),
 * version 3 or (at your option) any later version,
 * as published by the Free Software Foundation.
 *
 * MekHQ is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty
 * of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * A copy of the GPL should have been included with this project;
 * if not, see <https://www.gnu.org/licenses/>.
 *
 * NOTICE: The MegaMek organization is a non-profit group of volunteers
 * creating free software for the BattleTech community.
 *
 * MechWarrior, BattleMech, `Mech and AeroTech are registered trademarks
 * of The Topps Company, Inc. All Rights Reserved.
 *
 * Catalyst Game Labs and the Catalyst Game Labs logo are trademarks of
 * InMediaRes Productions, LLC.
 *
 * MechWarrior Copyright Microsoft Corporation. MekHQ was created under
 * Microsoft's "Game Content Usage Rules"
 * <https://www.xbox.com/en-US/developers/rules> and it is not endorsed by or
 * affiliated with Microsoft.
 */
package mekhq;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.annotation.Nullable;
import megamek.client.AbstractClient;
import megamek.client.Client;
import megamek.client.bot.AIType;
import megamek.client.bot.BotClient;
import megamek.client.bot.princess.BehaviorSettings;
import megamek.client.bot.princess.BehaviorSettingsFactory;
import megamek.client.bot.princess.PrincessException;
import megamek.common.Player;
import megamek.common.game.Game;
import megamek.common.util.AddBotUtil;
import megamek.logging.MMLogger;
import mekhq.campaign.mission.scenarios.BotForce;
import mekhq.campaign.mission.scenarios.Scenario;

/**
 * Puts the bots back in a battle that MekHQ resumed from a save.
 *
 * <p>A save loaded mid-battle skips the lobby, which is the only place the game threads start bots. Only the human
 * player reconnects, and every bot seat comes back as a disconnected ("ghost") player. The game then waits for good on
 * the first bot turn, which players read as a hung bot (MegaMek/megamek#9951). This class does for each such seat what
 * Game &gt; Edit Bots would: it starts a bot of the kind the save remembers in that seat.</p>
 *
 * <p>Which bot: the AI type the save recorded for the seat. A CASPAR seat gets Princess when CASPAR is switched off in
 * the client preferences, the same rule Edit Bots applies, and so does a seat whose type was never recorded, because
 * MekHQ starts every scenario bot as Princess. Which settings: the seat's saved behavior settings, else those of the
 * scenario bot force with the same name, else the default behavior.</p>
 *
 * <p>Only players saved as bots are filled. A disconnected human player is left alone.</p>
 */
class SavedGameBotRestorer {
    private static final MMLogger LOGGER = MMLogger.create(SavedGameBotRestorer.class);

    private static final String LOG_TAG = "[SavedGameBots]";

    private final AddBotUtil addBotUtil;
    private final boolean casparEnabled;
    private final int settingsWaitAttempts;
    private final long settingsWaitDelayMillis;

    /**
     * @param addBotUtil              stands a bot up in a disconnected player's seat
     * @param casparEnabled           whether the player has CASPAR switched on in the client preferences
     * @param settingsWaitAttempts    how many times to check for the saved bot settings before going on without them
     * @param settingsWaitDelayMillis how long to wait between those checks
     */
    SavedGameBotRestorer(AddBotUtil addBotUtil, boolean casparEnabled, int settingsWaitAttempts,
          long settingsWaitDelayMillis) {
        this.addBotUtil = addBotUtil;
        this.casparEnabled = casparEnabled;
        this.settingsWaitAttempts = settingsWaitAttempts;
        this.settingsWaitDelayMillis = settingsWaitDelayMillis;
    }

    /**
     * Starts a bot in every seat of the client's game that was saved as a bot and has no one connected to it.
     *
     * @param client    the player's connected client, whose game was loaded from a save
     * @param localBots the game window's local bots; each bot started here is added, so Edit Bots and the bot
     *                  commands can reach it
     * @param scenario  the scenario being fought, for bot settings the save lacks, or {@code null} for none
     *
     * @return the names of the seats a bot was started in; empty when there was nothing to fill
     *
     * @throws InterruptedException if interrupted while waiting for the saved bot settings to arrive
     */
    List<String> restoreBots(Client client, Map<String, AbstractClient> localBots, @Nullable Scenario scenario)
          throws InterruptedException {
        List<String> restored = new ArrayList<>();
        Game game = client.getGame();
        if (game == null) {
            LOGGER.warn("{} No game on the client, so no bots can be restored", LOG_TAG);
            return restored;
        }

        List<Player> emptyBotSeats = findEmptyBotSeats(game);
        if (emptyBotSeats.isEmpty()) {
            LOGGER.info("{} Game resumed in phase {}: no bot seats to fill", LOG_TAG, game.getPhase());
            return restored;
        }

        waitForSavedBotSettings(game, emptyBotSeats);

        for (Player seat : emptyBotSeats) {
            String seatName = seat.getName();
            AIType aiType = chooseAIType(game, seatName);
            BehaviorSettings behavior = chooseBehavior(game, seatName, scenario);
            StringBuilder message = new StringBuilder();
            BotClient botClient = startBot(aiType, behavior, seatName, client, message);
            if (botClient == null) {
                LOGGER.warn("{} Could not start a bot for {}: {} Use Game > Edit Bots to fill the seat by hand.",
                      LOG_TAG, seatName, message.toString().trim());
                continue;
            }
            localBots.put(seatName, botClient);
            restored.add(seatName);
            LOGGER.info("{} Started {} for {} with behavior '{}'", LOG_TAG, botClient.getAIType(), seatName,
                  behavior.getDescription());
        }
        return restored;
    }

    /**
     * @return the players saved as bots that have no one connected to their seat
     */
    static List<Player> findEmptyBotSeats(Game game) {
        List<Player> emptyBotSeats = new ArrayList<>();
        for (Player player : game.getPlayersList()) {
            if (player.isGhost() && player.isBot()) {
                emptyBotSeats.add(player);
            }
        }
        return emptyBotSeats;
    }

    /**
     * The server sends the saved bot settings and types just after the phase, so they can arrive a moment after the
     * game thread starts looking. Waits until every empty seat has its settings, or the attempts run out.
     */
    private void waitForSavedBotSettings(Game game, List<Player> emptyBotSeats) throws InterruptedException {
        for (int attempt = 0; attempt < settingsWaitAttempts; attempt++) {
            if (hasSavedSettingsForAll(game, emptyBotSeats)) {
                return;
            }
            Thread.sleep(settingsWaitDelayMillis);
        }
        if (!hasSavedSettingsForAll(game, emptyBotSeats)) {
            LOGGER.warn("{} The saved bot settings did not arrive for every seat; using scenario or default settings",
                  LOG_TAG);
        }
    }

    private static boolean hasSavedSettingsForAll(Game game, List<Player> emptyBotSeats) {
        Map<String, BehaviorSettings> savedSettings = game.getBotSettings();
        if (savedSettings == null) {
            return false;
        }
        for (Player seat : emptyBotSeats) {
            if (!savedSettings.containsKey(seat.getName())) {
                return false;
            }
        }
        return true;
    }

    /**
     * @return the AI type to start in the named seat: the one the save recorded, unless that is CASPAR and CASPAR is
     *       switched off, or none was recorded; Princess in those cases
     */
    AIType chooseAIType(Game game, String seatName) {
        AIType savedType = game.getBotTypes().get(seatName);
        if (savedType == null) {
            LOGGER.info("{} No AI type saved for {}; using Princess", LOG_TAG, seatName);
            return AIType.PRINCESS;
        }
        if ((savedType == AIType.CASPAR) && !casparEnabled) {
            LOGGER.info("{} {} was CASPAR, but CASPAR is switched off in the client options; using Princess",
                  LOG_TAG, seatName);
            return AIType.PRINCESS;
        }
        return savedType;
    }

    /**
     * @return a copy of the behavior to give the named seat: its saved settings, else the scenario bot force of the
     *       same name, else the default behavior
     */
    static BehaviorSettings chooseBehavior(Game game, String seatName, @Nullable Scenario scenario) {
        Map<String, BehaviorSettings> savedSettings = game.getBotSettings();
        if ((savedSettings != null) && (savedSettings.get(seatName) != null)) {
            return copyOf(savedSettings.get(seatName));
        }
        BotForce botForce = findBotForce(scenario, seatName);
        if ((botForce != null) && (botForce.getBehaviorSettings() != null)) {
            LOGGER.info("{} No saved settings for {}; using the scenario bot force's", LOG_TAG, seatName);
            return copyOf(botForce.getBehaviorSettings());
        }
        LOGGER.info("{} No saved or scenario settings for {}; using the default behavior", LOG_TAG, seatName);
        return copyOf(BehaviorSettingsFactory.getInstance().DEFAULT_BEHAVIOR);
    }

    private static @Nullable BotForce findBotForce(@Nullable Scenario scenario, String seatName) {
        if (scenario == null) {
            return null;
        }
        for (BotForce botForce : scenario.getBotForces()) {
            if (seatName.equals(botForce.getName())) {
                return botForce;
            }
        }
        return null;
    }

    /** Copies the settings so the new bot cannot change the saved or scenario copy. */
    private static BehaviorSettings copyOf(BehaviorSettings behavior) {
        try {
            return behavior.getCopy();
        } catch (PrincessException exception) {
            LOGGER.warn(exception, "{} Could not copy behavior '{}'; using it as is", LOG_TAG,
                  behavior.getDescription());
            return behavior;
        }
    }

    /**
     * Starts the bot, falling back to Princess when another AI type fails to start, as Edit Bots does: the seat was a
     * bot, so a working bot is better than an empty seat.
     */
    private @Nullable BotClient startBot(AIType aiType, BehaviorSettings behavior, String seatName, Client client,
          StringBuilder message) {
        BotClient botClient = tryStartBot(aiType, behavior, seatName, client, message);
        if ((botClient == null) && (aiType != AIType.PRINCESS)) {
            LOGGER.warn("{} {} failed to start for {} ({}); falling back to Princess", LOG_TAG, aiType, seatName,
                  message.toString().trim());
            message.setLength(0);
            botClient = tryStartBot(AIType.PRINCESS, behavior, seatName, client, message);
        }
        return botClient;
    }

    private @Nullable BotClient tryStartBot(AIType aiType, BehaviorSettings behavior, String seatName, Client client,
          StringBuilder message) {
        try {
            return addBotUtil.replaceGhostWithBot(aiType, behavior, seatName, client, message);
        } catch (Exception exception) {
            LOGGER.error(exception, "{} Starting {} for {} threw", LOG_TAG, aiType, seatName);
            message.append(exception.getMessage());
            return null;
        }
    }
}
