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
package mekhq.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Set;
import javax.swing.SwingUtilities;

import mekhq.campaign.Campaign;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;
import mekhq.campaign.universe.enums.CapitalType;
import org.junit.jupiter.api.Test;

class InterstellarMapPanelExportTest {
    private static final Color FACTION_COLOR = new Color(255, 0, 255);
    /** Above the render-layer cache budget, so the export paints its layers directly as the 8192 px export does. */
    private static final int EXPORT_SIZE = 4200;
    private static final int NORTH_WEST = 0;
    private static final int NORTH_EAST = 1;
    private static final int SOUTH_WEST = 2;
    private static final int SOUTH_EAST = 3;

    @Test
    void exportCentersEveryLayerOnTheEnlargedCanvas() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Faction faction = mock(Faction.class);
            when(faction.getShortName()).thenReturn("TST");
            when(faction.getColor()).thenReturn(FACTION_COLOR);
            ArrayList<PlanetarySystem> systems = new ArrayList<>();
            systems.add(systemAt("nw", -150.0, 150.0, faction));
            systems.add(systemAt("ne", 150.0, 150.0, faction));
            systems.add(systemAt("sw", -150.0, -150.0, faction));
            systems.add(systemAt("se", 150.0, -150.0, faction));
            Systems territorySystems = mock(Systems.class);
            when(territorySystems.getNearbySystems(anyDouble(), anyDouble(), anyInt())).thenAnswer(invocation -> {
                double centerX = invocation.getArgument(0);
                double centerY = invocation.getArgument(1);
                int distance = invocation.getArgument(2);
                return systems.stream()
                      .filter(system -> Math.hypot(system.getX() - centerX, system.getY() - centerY) <= distance)
                      .toList();
            });
            Systems originalSystems = Systems.getInstance();
            Systems.setInstance(territorySystems);
            Campaign campaign = mock(Campaign.class, RETURNS_DEEP_STUBS);
            when(campaign.getSystems()).thenReturn(systems);
            when(campaign.getLocalDate()).thenReturn(LocalDate.of(3025, 1, 1));
            when(campaign.getPlayerForce().getForceDetachment().getCurrentLocation().getJumpPath()).thenReturn(null);
            when(campaign.getCurrentSystem()).thenReturn(null);
            InterstellarMapPanel panel = new InterstellarMapPanel(campaign,
                  mock(CampaignGUI.class, RETURNS_DEEP_STUBS));
            panel.setSize(300, 200);

            BufferedImage image;
            try {
                image = panel.renderStarMapImage(EXPORT_SIZE);
            } finally {
                Systems.setInstance(originalSystems);
            }

            QuadrantPixels markers = new QuadrantPixels();
            QuadrantPixels territory = new QuadrantPixels();
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int rgb = image.getRGB(x, y);
                    if (isMarker(rgb)) {
                        markers.add(x, y);
                    } else if (isFactionTinted(rgb)) {
                        territory.add(x, y);
                    }
                }
            }

            double center = EXPORT_SIZE / 2.0;
            for (int quadrant = 0; quadrant < 4; quadrant++) {
                assertTrue(markers.counts[quadrant] > 0, "every system marker must be drawn, none culled");
                assertTrue(territory.counts[quadrant] > 0, "every system's territory must be drawn");
            }
            // The systems are placed symmetrically around the view center, so their markers must mirror each other
            // around the export's center; an offset projection breaks the symmetry.
            assertEquals(center, (markers.centroidX(NORTH_WEST) + markers.centroidX(NORTH_EAST)) / 2.0, 2.0);
            assertEquals(center, (markers.centroidX(SOUTH_WEST) + markers.centroidX(SOUTH_EAST)) / 2.0, 2.0);
            assertEquals(center, (markers.centroidY(NORTH_WEST) + markers.centroidY(SOUTH_WEST)) / 2.0, 2.0);
            assertEquals(center, (markers.centroidY(NORTH_EAST) + markers.centroidY(SOUTH_EAST)) / 2.0, 2.0);
            assertEquals(center, territory.centroidX(), 8.0);
            assertEquals(center, territory.centroidY(), 8.0);
        });
    }

    private static boolean isMarker(int rgb) {
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        return (red > 150) && (blue > 150) && (green < 80);
    }

    private static boolean isFactionTinted(int rgb) {
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        return (red > green + 20) && (blue > green + 20);
    }

    private static final class QuadrantPixels {
        private final long[] counts = new long[4];
        private final double[] sumsX = new double[4];
        private final double[] sumsY = new double[4];

        void add(int x, int y) {
            int quadrant = ((y < EXPORT_SIZE / 2) ? NORTH_WEST : SOUTH_WEST) + ((x < EXPORT_SIZE / 2) ? 0 : 1);
            counts[quadrant]++;
            sumsX[quadrant] += x;
            sumsY[quadrant] += y;
        }

        double centroidX(int quadrant) {
            return sumsX[quadrant] / counts[quadrant];
        }

        double centroidY(int quadrant) {
            return sumsY[quadrant] / counts[quadrant];
        }

        double centroidX() {
            return Arrays.stream(sumsX).sum() / Arrays.stream(counts).sum();
        }

        double centroidY() {
            return Arrays.stream(sumsY).sum() / Arrays.stream(counts).sum();
        }
    }
    private static PlanetarySystem systemAt(String id, double x, double y, Faction faction) {
        PlanetarySystem system = mock(PlanetarySystem.class);
        when(system.getId()).thenReturn(id);
        when(system.getX()).thenReturn(x);
        when(system.getY()).thenReturn(y);
        when(system.getFactionSet(any())).thenReturn(Set.of(faction));
        when(system.getCapitalType(any())).thenReturn(CapitalType.NONE);
        return system;
    }
}
