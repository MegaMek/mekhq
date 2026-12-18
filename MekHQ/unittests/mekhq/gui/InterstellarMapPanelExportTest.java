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
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;

import mekhq.campaign.Campaign;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.Systems;
import mekhq.gui.InterstellarMapPanel.MapQueryBounds;
import mekhq.gui.InterstellarMapPanel.RenderViewKey;
import org.junit.jupiter.api.Test;

/**
 * The image export enlarges only the map canvas, not the panel around it. These tests check, without painting, that
 * system markers, territory and off-screen culling all project onto that enlarged canvas the same way.
 */
class InterstellarMapPanelExportTest {
    private static final int EXPORT_SIZE = 8192;
    private static final double TOLERANCE = 1.0e-6;
    private static final double[][] MAP_POINTS = { { -150.0, 150.0 }, { 150.0, 150.0 }, { -150.0, -150.0 },
                                                   { 150.0, -150.0 }, { 0.0, 0.0 } };

    @Test
    void exportProjectsMarkersTerritoryAndCullingOntoTheEnlargedCanvas() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Systems originalSystems = Systems.getInstance();
            Systems emptySystems = mock(Systems.class);
            when(emptySystems.getNearbySystems(anyDouble(), anyDouble(), anyInt())).thenReturn(List.of());
            Systems.setInstance(emptySystems);
            try {
                InterstellarMapPanel panel = createPanel();
                RenderViewKey screenView = panel.getMapCanvasViewKey(1.0);
                List<double[]> markerPositions = new ArrayList<>();
                RenderViewKey[] exportView = new RenderViewKey[1];
                double[] cullingEdges = new double[4];

                panel.withExportCanvas(EXPORT_SIZE, () -> {
                    exportView[0] = panel.getMapCanvasViewKey(1.0);
                    for (double[] point : MAP_POINTS) {
                        markerPositions.add(new double[] { panel.map2scrX(point[0]), panel.map2scrY(point[1]) });
                    }
                    cullingEdges[0] = panel.scr2mapX(0);
                    cullingEdges[1] = panel.scr2mapY(EXPORT_SIZE);
                    cullingEdges[2] = panel.scr2mapX(EXPORT_SIZE);
                    cullingEdges[3] = panel.scr2mapY(0);
                });

                RenderViewKey territoryView = exportView[0];
                assertEquals(EXPORT_SIZE, territoryView.width());
                assertEquals(EXPORT_SIZE, territoryView.height());
                assertEquals(screenView.centerX(), territoryView.centerX(), "the export must not move the camera");
                assertEquals(screenView.centerY(), territoryView.centerY(), "the export must not move the camera");
                assertEquals(screenView.scale(), territoryView.scale());
                assertEquals(EXPORT_SIZE / 2.0, territoryView.screenX(-territoryView.centerX()), TOLERANCE,
                      "the current view must stay centered in the export");
                assertEquals(EXPORT_SIZE / 2.0, territoryView.screenY(territoryView.centerY()), TOLERANCE,
                      "the current view must stay centered in the export");

                for (int index = 0; index < MAP_POINTS.length; index++) {
                    double[] point = MAP_POINTS[index];
                    assertEquals(territoryView.screenX(point[0]), markerPositions.get(index)[0], TOLERANCE,
                          "markers must line up with territory");
                    assertEquals(territoryView.screenY(point[1]), markerPositions.get(index)[1], TOLERANCE,
                          "markers must line up with territory");
                }

                MapQueryBounds viewportBounds = InterstellarMapPanel.viewportSystemQueryBounds(territoryView, 0.0,
                      0.0);
                assertEquals(viewportBounds.minX(), cullingEdges[0], TOLERANCE, "markers culled outside the export");
                assertEquals(viewportBounds.minY(), cullingEdges[1], TOLERANCE, "markers culled outside the export");
                assertEquals(viewportBounds.maxX(), cullingEdges[2], TOLERANCE, "markers culled outside the export");
                assertEquals(viewportBounds.maxY(), cullingEdges[3], TOLERANCE, "markers culled outside the export");

                assertEquals(screenView, panel.getMapCanvasViewKey(1.0), "the canvas must return to its size");
            } finally {
                Systems.setInstance(originalSystems);
            }
        });
    }

    private static InterstellarMapPanel createPanel() {
        Campaign campaign = mock(Campaign.class, RETURNS_DEEP_STUBS);
        when(campaign.getSystems()).thenReturn(new ArrayList<PlanetarySystem>());
        when(campaign.getLocalDate()).thenReturn(LocalDate.of(3025, 1, 1));
        when(campaign.getPlayerForce().getForceDetachment().getCurrentLocation().getJumpPath()).thenReturn(null);
        when(campaign.getCurrentSystem()).thenReturn(null);
        InterstellarMapPanel panel = new InterstellarMapPanel(campaign, mock(CampaignGUI.class, RETURNS_DEEP_STUBS));
        panel.setSize(300, 200);
        panel.doLayout();
        return panel;
    }
}
