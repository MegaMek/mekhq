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
package mekhq.campaign.universe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static testUtilities.universe.TestStarSystems.addToStarMap;
import static testUtilities.universe.TestStarSystems.system;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * {@link Systems#getShoppingSystems} picks the worlds the daily Planetary Acquisition search tries, and the order it
 * tries them in: inhabited worlds within the jump range, fewest jumps first, then the shortest trip to the jump point.
 */
class PlanetaryAcquisitionSearchAreaTest {
    private static final LocalDate TODAY = LocalDate.of(3067, 1, 1);
    private static final String OWNER = "FS";
    private static final String WORKABLE = "C-C-C-C-C";

    private final TestSystems starMap = new TestSystems();

    private List<String> searchOrder(PlanetarySystem origin, int maximumJumps) {
        return starMap.getShoppingSystems(origin, maximumJumps, TODAY).stream().map(PlanetarySystem::getId).toList();
    }

    @Test
    void theRangeIsThirtyLightYearsPerJumpWithTheEdgeIncluded() {
        PlanetarySystem home = system("Home", 0, 0, "G2V", OWNER, WORKABLE);
        addToStarMap(starMap, home,
              system("At Sixty", 60, 0, "G2V", OWNER, WORKABLE),
              system("Past Sixty", 61, 0, "G2V", OWNER, WORKABLE));

        assertEquals(List.of("Home", "At Sixty"), searchOrder(home, 2));
        assertEquals(List.of("Home"), searchOrder(home, 0), "a range of 0 jumps is the force's own system");
    }

    /**
     * A force on an abandoned world must still shop on the worlds around it, and the search must not waste its time
     * on worlds no one lives on.
     */
    @Test
    void uninhabitedWorldsAreLeftOutIncludingTheForcesOwn() {
        PlanetarySystem abandonedHome = system("Abandoned Home", 0, 0, "G2V", null, "X-X-X-X-X");
        addToStarMap(starMap, abandonedHome,
              system("Empty Neighbor", 10, 0, "G2V", null, "X-X-X-X-X"),
              system("Inhabited Neighbor", 20, 0, "G2V", OWNER, WORKABLE));

        assertEquals(List.of("Inhabited Neighbor"), searchOrder(abandonedHome, 1));
    }

    /**
     * Within the same number of jumps, the world with the shortest trip from its jump point is tried first, even when
     * it is further away in light years. More jumps always come later.
     */
    @Test
    void worldsAreTriedByJumpsThenByTheTripToTheirJumpPoint() {
        PlanetarySystem home = system("Home", 0, 0, "G2V", OWNER, WORKABLE);
        PlanetarySystem massiveStar = system("Massive Star", 5, 0, "B0V", OWNER, WORKABLE);
        PlanetarySystem redDwarf = system("Red Dwarf", 25, 0, "M5V", OWNER, WORKABLE);
        addToStarMap(starMap, home, massiveStar, redDwarf, system("Two Jumps", 45, 0, "M5V", OWNER, WORKABLE));
        assertTrue(redDwarf.getTimeToJumpPoint(1.0) < massiveStar.getTimeToJumpPoint(1.0),
              "a red dwarf's jump point is closer than a B star's");

        assertEquals(List.of("Home", "Red Dwarf", "Massive Star", "Two Jumps"), searchOrder(home, 2));
    }
}
