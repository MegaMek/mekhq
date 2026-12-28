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
package mekhq.campaign.digitalGM.stratCon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityIntel;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacility.FacilityType;
import mekhq.campaign.digitalGM.stratCon.facility.StratConFacilitySupply;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.ScenarioForceTemplate.ForceAlignment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/**
 * Tests that a side with facilities in a sector but no source of supply there is given one when its contract is
 * accepted, or when a sector saved before that was done is loaded.
 *
 * <p>The sector is a mainland down its left side and a two-hex island that no supply route can reach.</p>
 *
 * @author Illiani
 * @since 0.51.01
 */
class StratConMissingSupplySourceTest {
    private static final int SIZE = 10;
    private static final int MAINLAND_WIDTH = 5;
    private static final int SCALE = 5;
    private static final StratConCoords ISLAND = new StratConCoords(7, 4);
    private static final StratConCoords ISLAND_NEIGHBOR = new StratConCoords(7, 5);
    private static final StratConCoords MAINLAND = new StratConCoords(2, 2);
    private static final StratConCoords OTHER_MAINLAND = new StratConCoords(3, 7);

    private StratConTrackState track;
    private Campaign campaign;
    private CampaignOptions options;
    private AbstractContract contract;
    private MockedStatic<StratConContractDefinition> contractDefinitions;

    @BeforeAll
    static void loadStratConData() {
        StratConTestData.install();
    }

    @BeforeEach
    void setUp() {
        track = new StratConTrackState();
        track.setDisplayableName("Sector Test");
        track.setWidth(SIZE);
        track.setHeight(SIZE);
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                track.setTerrainTile(new StratConCoords(x, y), (x < MAINLAND_WIDTH) ? "Plains" : "Sea");
            }
        }
        track.setTerrainTile(ISLAND, "Plains");
        track.setTerrainTile(ISLAND_NEIGHBOR, "Plains");

        options = new CampaignOptions();
        options.set(CampaignOption.USE_SUPPLY_LINES, true);
        options.set(CampaignOption.USE_STRAT_CON_ALTERNATE_SECTOR_TERRAIN, true);
        options.set(CampaignOption.USE_CHAOS_SCALE_SUPPORT_POINT_CONVERSION, false);
        campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(campaign.getLocalDate()).thenReturn(LocalDate.of(3050, 3, 1));

        contract = mock(AbstractContract.class);
        when(contract.getScale()).thenReturn(SCALE);

        // No contract definition, so no facility profile: the new source's tier follows the contract's scale alone.
        contractDefinitions = mockStatic(StratConContractDefinition.class);
    }

    @AfterEach
    void tearDown() {
        contractDefinitions.close();
    }

    private StratConFacility place(StratConCoords coords, ForceAlignment owner, FacilityType facilityType) {
        StratConFacility facility = StratConTestData.facility(owner, facilityType);
        track.addFacility(coords, facility);
        return facility;
    }

    /** @return the facilities added to the sector since the given ones were placed */
    private List<Map.Entry<StratConCoords, StratConFacility>> addedFacilities(List<StratConFacility> placed) {
        List<Map.Entry<StratConCoords, StratConFacility>> added = new ArrayList<>();
        for (Map.Entry<StratConCoords, StratConFacility> entry : track.getFacilities().entrySet()) {
            if (!placed.contains(entry.getValue())) {
                added.add(entry);
            }
        }
        return added;
    }

    @Test
    void aSideWithFacilitiesButNoSourceIsGivenOne() {
        StratConFacility base = place(MAINLAND, ForceAlignment.Opposing, FacilityType.MekBase);

        assertTrue(StratConContractInitializer.addMissingSupplySources(track, contract, campaign));

        List<Map.Entry<StratConCoords, StratConFacility>> added = addedFacilities(List.of(base));
        assertEquals(1, added.size(), "the player's side has no facilities, so it is given no source");
        StratConFacility source = added.getFirst().getValue();
        assertEquals(ForceAlignment.Opposing, source.getOwner());
        assertTrue(StratConContractInitializer.SUPPLY_SOURCE_TYPES.contains(source.getFacilityType()));
        assertEquals(StratConContractInitializer.getFacilityTier(SCALE, false, false), source.getTier());
        assertEquals(source.getGarrisonMaximum(), source.getGarrison());
        assertTrue(added.getFirst().getKey().getX() < MAINLAND_WIDTH, "it stands where its side can be supplied");
        assertTrue(StratConFacilitySupply.hasSource(track, false));
        assertTrue(track.isSupplySourcesChecked());
    }

    @Test
    void eachSideWithoutASourceIsGivenOneOfItsOwn() {
        place(MAINLAND, ForceAlignment.Opposing, FacilityType.MekBase);
        place(OTHER_MAINLAND, ForceAlignment.Allied, FacilityType.TankBase);

        StratConContractInitializer.addMissingSupplySources(track, contract, campaign);

        assertTrue(StratConFacilitySupply.hasSource(track, false));
        assertTrue(StratConFacilitySupply.hasSource(track, true));
        assertEquals(4, track.getFacilities().size());
    }

    @Test
    void thePlayersSideIsGivenASourceHeldByTheEmployer() {
        StratConFacility base = place(MAINLAND, ForceAlignment.Allied, FacilityType.TankBase);

        StratConContractInitializer.addMissingSupplySources(track, contract, campaign);

        assertEquals(ForceAlignment.Allied, addedFacilities(List.of(base)).getFirst().getValue().getOwner());
    }

    @Test
    void aSideThatHoldsASourceIsGivenNoOther() {
        place(MAINLAND, ForceAlignment.Opposing, FacilityType.MekBase);
        place(OTHER_MAINLAND, ForceAlignment.Opposing, FacilityType.SpacePort);

        assertFalse(StratConContractInitializer.addMissingSupplySources(track, contract, campaign));
        assertEquals(2, track.getFacilities().size());
    }

    @Test
    void aSideWithNoFacilitiesIsGivenNoSource() {
        assertFalse(StratConContractInitializer.addMissingSupplySources(track, contract, campaign));
        assertTrue(track.getFacilities().isEmpty());
        assertTrue(track.isSupplySourcesChecked());
    }

    @Test
    void theSourceStandsWhereSupplyRoutesCanReachItsSidesFacilities() {
        place(ISLAND, ForceAlignment.Opposing, FacilityType.MekBase);

        StratConContractInitializer.addMissingSupplySources(track, contract, campaign);

        // The island's other hex is the only one a route from the base can reach.
        assertNotNull(track.getFacility(ISLAND_NEIGHBOR));
        assertTrue(StratConFacilitySupply.isSupplySource(track, ISLAND_NEIGHBOR));
    }

    @Test
    void theSourceIsAddedEvenToASectorAtItsFacilityCap() {
        for (int x = 0; StratConContractInitializer.hasRoomForFacility(track); x++) {
            place(new StratConCoords(x % MAINLAND_WIDTH, x / MAINLAND_WIDTH), ForceAlignment.Opposing,
                  FacilityType.MekBase);
        }
        int facilityCount = track.getFacilities().size();

        assertTrue(StratConContractInitializer.addMissingSupplySources(track, contract, campaign));
        assertEquals(facilityCount + 1, track.getFacilities().size());
    }

    @Test
    void itIsDoneOnceSoASourceLostLaterIsNotReplaced() {
        place(MAINLAND, ForceAlignment.Opposing, FacilityType.MekBase);
        StratConContractInitializer.addMissingSupplySources(track, contract, campaign);
        List<StratConCoords> sourceHexes = new ArrayList<>();
        for (StratConCoords coords : track.getFacilities().keySet()) {
            if (StratConFacilitySupply.isSupplySource(track, coords)) {
                sourceHexes.add(coords);
            }
        }
        sourceHexes.forEach(track::removeFacility);

        assertFalse(StratConContractInitializer.addMissingSupplySources(track, contract, campaign));
        assertFalse(StratConFacilitySupply.hasSource(track, false));
    }

    @Test
    void withSupplyLinesOffNoSourceIsAddedAndTheSectorIsLeftToCheckLater() {
        options.set(CampaignOption.USE_SUPPLY_LINES, false);
        place(MAINLAND, ForceAlignment.Opposing, FacilityType.MekBase);

        assertFalse(StratConContractInitializer.addMissingSupplySources(track, contract, campaign));
        assertEquals(1, track.getFacilities().size());
        assertFalse(track.isSupplySourcesChecked());
    }

    /** Puts the sector in a contract the campaign has under way. */
    private void underWay() {
        StratConCampaignState campaignState = new StratConCampaignState();
        campaignState.addTrack(track);
        when(contract.getStratConCampaignState()).thenReturn(campaignState);
        when(campaign.getActiveContracts(true)).thenReturn(List.of(contract));
    }

    @Test
    void anOldSaveIsGivenTheSourcesItLacksWhenLoaded() {
        underWay();
        // Saved while a road out of the sector still supplied it.
        track.getRoadExits().add(new StratConCoords(0, 2));
        place(MAINLAND, ForceAlignment.Opposing, FacilityType.MekBase);
        track.getEnemySupplyNetwork().replaceRoots(List.of(new StratConCoords(0, 2)));
        track.getEnemySupplyNetwork().addLink(MAINLAND, new StratConCoords(1, 2));
        track.getEnemySupplyNetwork().addLink(new StratConCoords(1, 2), new StratConCoords(0, 2));

        StratConContractInitializer.addMissingSupplySourcesOnLoad(campaign);

        assertTrue(StratConFacilitySupply.hasSource(track, false));
        for (StratConCoords root : track.getEnemySupplyNetwork().getRoots()) {
            assertTrue(StratConFacilitySupply.isSupplySource(track, root), "only a source facility roots a route");
        }
        assertTrue(track.getEnemySupplyNetwork().isRouted(MAINLAND));
        assertTrue(track.getCutOffFacilities().isEmpty());
        assertTrue(track.isSupplySourcesChecked());
    }

    @Test
    void aNewSourceInheritsScoutingButExistingFacilitiesKeepTheirIntel() {
        underWay();
        StratConFacility base = place(ISLAND, ForceAlignment.Opposing, FacilityType.MekBase);
        track.getRevealedCoords().add(ISLAND);
        track.getRevealedCoords().add(ISLAND_NEIGHBOR);

        StratConContractInitializer.addMissingSupplySourcesOnLoad(campaign);

        assertEquals(FacilityIntel.SCOUTED, track.getFacility(ISLAND_NEIGHBOR).getIntel());
        assertEquals(FacilityIntel.UNKNOWN, base.getIntel());
    }

    @Test
    void aGmRevealDoesNotScoutANewSource() {
        underWay();
        place(ISLAND, ForceAlignment.Opposing, FacilityType.MekBase);
        track.setGmRevealed(true);

        StratConContractInitializer.addMissingSupplySourcesOnLoad(campaign);

        assertEquals(FacilityIntel.UNKNOWN, track.getFacility(ISLAND_NEIGHBOR).getIntel());
    }

    @Test
    void aSectorAlreadyCheckedIsLeftAloneWhenLoaded() {
        underWay();
        track.setSupplySourcesChecked(true);
        place(MAINLAND, ForceAlignment.Opposing, FacilityType.MekBase);

        StratConContractInitializer.addMissingSupplySourcesOnLoad(campaign);

        assertEquals(1, track.getFacilities().size());
    }

    @Test
    void nothingIsAddedOnLoadWhileSupplyLinesAreOff() {
        underWay();
        options.set(CampaignOption.USE_SUPPLY_LINES, false);
        place(MAINLAND, ForceAlignment.Opposing, FacilityType.MekBase);

        StratConContractInitializer.addMissingSupplySourcesOnLoad(campaign);

        assertEquals(1, track.getFacilities().size());
        assertFalse(track.isSupplySourcesChecked());
    }
}
