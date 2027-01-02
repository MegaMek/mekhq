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
package mekhq.gui.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import javax.swing.JComboBox;

import megamek.common.units.Entity;
import megamek.common.units.KillCredit;
import mekhq.campaign.ResolveScenarioTracker;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests that each kill goes to the unit shown in its dropdown, with a unit that can't be offered first in the list and
 * two victims that share a name.
 */
class ScenarioKillsPanelTest {
    private final ResolveScenarioTracker tracker = mock(ResolveScenarioTracker.class);
    private final Unit alpha = unit("Alpha");
    private final Unit bravo = unit("Bravo");
    private final KillCredit first = new KillCredit(1, "Panther PNT-9R", alpha.getId().toString());
    private final KillCredit second = new KillCredit(2, "Panther PNT-9R", bravo.getId().toString());

    @BeforeEach
    void setUp() {
        Unit crewless = unit(null);
        when(tracker.getUnits()).thenReturn(List.of(crewless, alpha, bravo));
        when(tracker.getKillCredits()).thenReturn(List.of(first, second));
    }

    @Test
    void unchangedDropdownsKeepTheOriginalKillers() {
        ScenarioKillsPanel panel = new ScenarioKillsPanel(tracker);

        assertEquals(List.of("Alpha, Griffin", "Bravo, Griffin"),
              dropdowns(panel).stream().map(JComboBox::getSelectedItem).toList());
        panel.updateKillCredits();

        verify(tracker).setKiller(first, alpha);
        verify(tracker).setKiller(second, bravo);
    }

    @Test
    void changedDropdownsReassignOnlyTheirOwnKill() {
        ScenarioKillsPanel panel = new ScenarioKillsPanel(tracker);

        dropdowns(panel).get(0).setSelectedItem("Bravo, Griffin");
        dropdowns(panel).get(1).setSelectedIndex(0);
        panel.updateKillCredits();

        verify(tracker).setKiller(first, bravo);
        verify(tracker).setKiller(second, null);
    }

    private static List<JComboBox<?>> dropdowns(ScenarioKillsPanel panel) {
        return Arrays.stream(panel.getComponents())
                     .filter(JComboBox.class::isInstance)
                     .<JComboBox<?>>map(JComboBox.class::cast)
                     .toList();
    }

    private static Unit unit(String commanderName) {
        Unit unit = mock(Unit.class);
        when(unit.getId()).thenReturn(UUID.randomUUID());
        when(unit.getName()).thenReturn("Griffin");
        when(unit.getEntity()).thenReturn(mock(Entity.class));
        if (commanderName != null) {
            Person commander = mock(Person.class);
            when(commander.getFullTitle()).thenReturn(commanderName);
            when(unit.hasCommander()).thenReturn(true);
            when(unit.getCommander()).thenReturn(commander);
        }
        return unit;
    }
}
