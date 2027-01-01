/*
 * Copyright (C) 2027 The MegaMek Team. All Rights Reserved.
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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static testUtilities.MHQTestUtilities.mockCampaign;

import java.util.List;

import megamek.client.Client;
import megamek.client.bot.AIType;
import megamek.client.bot.BotClient;
import megamek.client.bot.princess.BehaviorSettings;
import megamek.client.bot.princess.BehaviorSettingsFactory;
import megamek.client.bot.princess.Princess;
import megamek.common.Player;
import megamek.common.units.Entity;
import mekhq.campaign.Campaign;
import mekhq.campaign.mission.scenarios.AtBScenario;
import mekhq.campaign.mission.scenarios.Scenario;
import org.junit.jupiter.api.Test;

/**
 * Which bot plays the player's side under Auto Resolve. The Commander window lets the player order their units with
 * the mouse, and only CASPAR follows unit orders, so that window's side is CASPAR; the full game window keeps Princess.
 */
class CommanderAutoResolveBotTest {

    private static MekHQ appFor(Campaign campaign) {
        MekHQ app = mock(MekHQ.class);
        when(app.getCampaign()).thenReturn(campaign);
        return app;
    }

    @Test
    void theCommanderWindowsSideIsPlayedByCaspar() {
        AtBGameThread commanderGame = new AtBGameThread("Player", "", mock(Client.class), appFor(mockCampaign()),
              List.of(), mock(AtBScenario.class), mock(BehaviorSettings.class), true, true);

        assertEquals(AIType.CASPAR, commanderGame.autoResolveBotType());
    }

    @Test
    void theFullGameWindowKeepsPrincess() {
        AtBGameThread fullGame = new AtBGameThread("Player", "", mock(Client.class), appFor(mockCampaign()),
              List.of(), mock(AtBScenario.class), mock(BehaviorSettings.class), false, true);
        GameThread plainGame = new GameThread("Player", "", mock(Client.class), appFor(mockCampaign()), List.of(),
              mock(Scenario.class), true, mock(BehaviorSettings.class));

        assertEquals(AIType.PRINCESS, fullGame.autoResolveBotType());
        assertEquals(AIType.PRINCESS, plainGame.autoResolveBotType());
    }

    private static Client clientFor(Player player) {
        Client client = mock(Client.class);
        when(client.getHost()).thenReturn("localhost");
        when(client.getPort()).thenReturn(0);
        when(client.getLocalPlayer()).thenReturn(player);
        return client;
    }

    @Test
    void eachWindowsBotIsMadeByTheBotFactoryWithThePlayersBehavior() throws Exception {
        BehaviorSettings behavior = BehaviorSettingsFactory.getInstance().DEFAULT_BEHAVIOR;
        Client client = clientFor(new Player(1, "Player"));
        AtBGameThread commanderGame = new AtBGameThread("Player", "", client, appFor(mockCampaign()), List.of(),
              mock(AtBScenario.class), behavior, true, true);
        GameThread plainGame = new GameThread("Player", "", client, appFor(mockCampaign()), List.of(),
              mock(Scenario.class), true, behavior);

        BotClient caspar = commanderGame.createAutoResolveBot("Player@AI");
        BotClient princess = plainGame.createAutoResolveBot("Player@AI");
        try {
            assertEquals(AIType.CASPAR, assertInstanceOf(Princess.class, caspar).getAIType(),
                  "the Commander window's side follows unit orders");
            assertEquals(AIType.PRINCESS, assertInstanceOf(Princess.class, princess).getAIType());
            assertEquals("Player@AI", caspar.getName());
        } finally {
            caspar.die();
            princess.die();
        }
    }

    @Test
    void theBotTakesThePlayersSideAndThePlayerHandsItTheirUnits() throws Exception {
        Player player = new Player(1, "Player");
        player.setTeam(1);
        Client client = clientFor(player);
        Entity unit = mock(Entity.class);
        when(unit.getOwnerId()).thenReturn(1);
        when(client.getEntitiesVector()).thenReturn(List.of(unit));
        BotClient bot = mock(BotClient.class);
        Player botPlayer = new Player(2, "Player@AI");
        when(bot.getLocalPlayer()).thenReturn(botPlayer);
        // the bot itself, as the factory makes it, is checked above: here a stand-in, as no server runs
        GameThread game = new GameThread("Player", "", client, appFor(mockCampaign()), List.of(),
              mock(Scenario.class), true, BehaviorSettingsFactory.getInstance().DEFAULT_BEHAVIOR) {
            @Override
            protected BotClient createAutoResolveBot(String botName) {
                return bot;
            }
        };

        assertSame(bot, game.setupPlayerBotForAutoResolve(player));

        verify(bot).connect();
        verify(bot).sendPlayerInfo();
        assertEquals("Player@AI", botPlayer.getName());
        assertEquals(1, botPlayer.getTeam(), "on the player's team");
        verify(client).sendChangeOwner(List.of(unit), 2);
    }
}
