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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import megamek.client.AbstractClient;
import megamek.client.Client;
import megamek.client.bot.AIType;
import megamek.client.bot.BotClient;
import megamek.client.bot.princess.BehaviorSettings;
import megamek.client.bot.princess.PrincessException;
import megamek.common.Player;
import megamek.common.enums.GamePhase;
import megamek.common.game.Game;
import megamek.common.util.AddBotUtil;
import mekhq.campaign.mission.scenarios.BotForce;
import mekhq.campaign.mission.scenarios.Scenario;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * A battle MekHQ resumes from a save comes back with every bot seat empty, because only the lobby starts bots. The
 * game then waits for good on the first bot turn (MegaMek/megamek#9951). These tests cover which seats get a bot, which
 * kind of bot (Princess or CASPAR), and which behavior settings it gets.
 */
class SavedGameBotRestorerTest {

    private static final String OPFOR = "Lyran Commonwealth OpFor";

    private AddBotUtil addBotUtil;
    private Client client;
    private Game game;
    private Map<String, BehaviorSettings> savedSettings;
    private Map<String, AIType> savedTypes;
    private Map<String, AbstractClient> localBots;

    @BeforeEach
    void setUp() {
        addBotUtil = mock(AddBotUtil.class);
        client = mock(Client.class);
        game = mock(Game.class);
        savedSettings = new HashMap<>();
        savedTypes = new HashMap<>();
        localBots = new HashMap<>();
        when(client.getGame()).thenReturn(game);
        when(game.getPhase()).thenReturn(GamePhase.MOVEMENT);
        when(game.getBotSettings()).thenReturn(savedSettings);
        when(game.getBotTypes()).thenReturn(savedTypes);
    }

    private static Player player(int id, String name, boolean isBot, boolean isGhost) {
        Player player = new Player(id, name);
        player.setBot(isBot);
        player.setGhost(isGhost);
        return player;
    }

    private static BehaviorSettings behavior(String description) throws PrincessException {
        BehaviorSettings behavior = new BehaviorSettings();
        behavior.setDescription(description);
        return behavior;
    }

    private SavedGameBotRestorer restorer(boolean casparEnabled) {
        return new SavedGameBotRestorer(addBotUtil, casparEnabled, 0, 0);
    }

    /** Makes the given AI type start successfully for the OpFor seat, returning the bot it starts. */
    private BotClient botStartsAs(AIType aiType) {
        BotClient botClient = mock(BotClient.class);
        when(botClient.getAIType()).thenReturn(aiType);
        when(addBotUtil.replaceGhostWithBot(eq(aiType), any(), eq(OPFOR), eq(client), any())).thenReturn(botClient);
        return botClient;
    }

    @Test
    void fillsOnlyTheDisconnectedBotSeat() throws Exception {
        when(game.getPlayersList()).thenReturn(List.of(
              player(0, "Helena's Valkyries", false, false),
              player(1, OPFOR, true, true),
              player(2, "Disconnected Human", false, true),
              player(3, "Connected Ally Bot", true, false)));
        savedSettings.put(OPFOR, behavior("Saved OpFor"));
        savedTypes.put(OPFOR, AIType.PRINCESS);
        BotClient princess = botStartsAs(AIType.PRINCESS);

        List<String> restored = restorer(false).restoreBots(client, localBots, null);

        assertEquals(List.of(OPFOR), restored);
        assertSame(princess, localBots.get(OPFOR));
        verify(addBotUtil, never()).replaceGhostWithBot(any(), any(), eq("Disconnected Human"), any(), any());
        verify(addBotUtil, never()).replaceGhostWithBot(any(), any(), eq("Connected Ally Bot"), any(), any());
    }

    @Test
    void aSeatSavedAsCasparGetsCasparBack() throws Exception {
        when(game.getPlayersList()).thenReturn(List.of(player(1, OPFOR, true, true)));
        savedSettings.put(OPFOR, behavior("Saved OpFor"));
        savedTypes.put(OPFOR, AIType.CASPAR);
        BotClient caspar = botStartsAs(AIType.CASPAR);

        restorer(true).restoreBots(client, localBots, null);

        assertSame(caspar, localBots.get(OPFOR));
        verify(addBotUtil, never()).replaceGhostWithBot(eq(AIType.PRINCESS), any(), any(), any(), any());
    }

    @Test
    void aCasparSeatGetsPrincessWhenCasparIsSwitchedOff() throws Exception {
        when(game.getPlayersList()).thenReturn(List.of(player(1, OPFOR, true, true)));
        savedSettings.put(OPFOR, behavior("Saved OpFor"));
        savedTypes.put(OPFOR, AIType.CASPAR);
        BotClient princess = botStartsAs(AIType.PRINCESS);

        restorer(false).restoreBots(client, localBots, null);

        assertSame(princess, localBots.get(OPFOR));
        verify(addBotUtil, never()).replaceGhostWithBot(eq(AIType.CASPAR), any(), any(), any(), any());
    }

    @Test
    void aSeatWithNoSavedTypeGetsPrincess() throws Exception {
        // Saves from before the AI type was recorded; MekHQ starts every scenario bot as Princess
        when(game.getPlayersList()).thenReturn(List.of(player(1, OPFOR, true, true)));
        savedSettings.put(OPFOR, behavior("Saved OpFor"));
        BotClient princess = botStartsAs(AIType.PRINCESS);

        restorer(true).restoreBots(client, localBots, null);

        assertSame(princess, localBots.get(OPFOR));
    }

    @Test
    void aCasparThatFailsToStartFallsBackToPrincess() throws Exception {
        when(game.getPlayersList()).thenReturn(List.of(player(1, OPFOR, true, true)));
        savedSettings.put(OPFOR, behavior("Saved OpFor"));
        savedTypes.put(OPFOR, AIType.CASPAR);
        when(addBotUtil.replaceGhostWithBot(eq(AIType.CASPAR), any(), eq(OPFOR), eq(client), any()))
              .thenReturn(null);
        BotClient princess = botStartsAs(AIType.PRINCESS);

        List<String> restored = restorer(true).restoreBots(client, localBots, null);

        assertEquals(List.of(OPFOR), restored);
        assertSame(princess, localBots.get(OPFOR));
    }

    @Test
    void aSeatNoBotCouldTakeIsLeftEmpty() throws Exception {
        when(game.getPlayersList()).thenReturn(List.of(player(1, OPFOR, true, true)));
        savedSettings.put(OPFOR, behavior("Saved OpFor"));
        when(addBotUtil.replaceGhostWithBot(any(), any(), any(), any(), any())).thenReturn(null);

        List<String> restored = restorer(false).restoreBots(client, localBots, null);

        assertTrue(restored.isEmpty());
        assertTrue(localBots.isEmpty());
    }

    @Test
    void theBotGetsTheSeatsSavedSettings() throws Exception {
        when(game.getPlayersList()).thenReturn(List.of(player(1, OPFOR, true, true)));
        savedSettings.put(OPFOR, behavior("Saved OpFor"));
        botStartsAs(AIType.PRINCESS);

        restorer(false).restoreBots(client, localBots, null);

        assertEquals("Saved OpFor", startedBehavior().getDescription());
    }

    @Test
    void withoutSavedSettingsTheScenarioBotForcesAreUsed() throws Exception {
        when(game.getPlayersList()).thenReturn(List.of(player(1, OPFOR, true, true)));
        BotForce botForce = new BotForce();
        botForce.setName(OPFOR);
        botForce.setBehaviorSettings(behavior("Scenario OpFor"));
        Scenario scenario = mock(Scenario.class);
        when(scenario.getBotForces()).thenReturn(List.of(botForce));
        botStartsAs(AIType.PRINCESS);

        restorer(false).restoreBots(client, localBots, scenario);

        assertEquals("Scenario OpFor", startedBehavior().getDescription());
    }

    @Test
    void aGameWithNoEmptyBotSeatsStartsNoBots() throws Exception {
        when(game.getPlayersList()).thenReturn(List.of(player(0, "Helena's Valkyries", false, false)));

        List<String> restored = restorer(true).restoreBots(client, localBots, null);

        assertTrue(restored.isEmpty());
        verify(addBotUtil, never()).replaceGhostWithBot(any(), any(), any(), any(), any());
    }

    private BehaviorSettings startedBehavior() {
        ArgumentCaptor<BehaviorSettings> captor = ArgumentCaptor.forClass(BehaviorSettings.class);
        verify(addBotUtil).replaceGhostWithBot(any(AIType.class), captor.capture(), eq(OPFOR), eq(client), any());
        return captor.getValue();
    }
}
