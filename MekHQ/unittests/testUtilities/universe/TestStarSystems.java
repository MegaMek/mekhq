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
package testUtilities.universe;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;

import jakarta.annotation.Nullable;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.PlanetarySystemYamlIO;
import mekhq.campaign.universe.TestSystems;

/**
 * Builds small, fictional star systems for tests that need real distances, jump points, owners and socio-industrial
 * ratings, such as Planetary Acquisition. Each system has one world, settled (or not) since 3000.
 */
public final class TestStarSystems {
    private TestStarSystems() {}

    /**
     * @param id              the system's id, also used as its world's name
     * @param x               the x coordinate, in light years
     * @param y               the y coordinate, in light years
     * @param spectralType    the star, such as {@code G2V}; it sets how far the jump point is
     * @param owner           the faction code holding the world, or {@code null} for an uninhabited world
     * @param socioIndustrial the world's ratings, such as {@code C-C-C-C-C}
     *
     * @return the system
     */
    public static PlanetarySystem system(String id, double x, double y, String spectralType, @Nullable String owner,
          String socioIndustrial) {
        String ownership = (owner == null) ? "" : String.format(Locale.ROOT, """
                      faction:
                        source: test
                        value:
                          - %s
                      population: 1000000
              """, owner);
        String yaml = String.format(Locale.ROOT, """
              id: %1$s
              xcood: %2$s
              ycood: %3$s
              spectralType:
                source: test
                value: %4$s
              primarySlot: 1
              planet:
                - name: %1$s
                  type: TERRESTRIAL
                  orbitalDist: 1.0
                  sysPos: 1
                  pressure: STANDARD
                  atmosphere: BREATHABLE
                  gravity: 1.0
                  diameter: 12000
                  density: 5.5
                  dayLength: 24
                  yearLength: 1.0
                  temperature: 20
                  water: 70
                  event:
                    - date: '3000-01-01'
              %5$s        socioIndustrial:
                        source: test
                        value: %6$s
              """, id, x, y, spectralType, ownership, socioIndustrial);
        try {
            return PlanetarySystemYamlIO.read(yaml);
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not build test system " + id, exception);
        }
    }

    /**
     * Adds {@code systems} to {@code starMap} and indexes it, so nearby-system lookups find them.
     *
     * @param starMap the star map, usually the test campaign's {@link TestSystems#getInstance()}
     * @param systems the systems to add
     */
    public static void addToStarMap(TestSystems starMap, PlanetarySystem... systems) {
        for (PlanetarySystem system : systems) {
            starMap.getSystems().put(system.getId(), system);
        }
        starMap.indexLoadedSystems();
    }
}
