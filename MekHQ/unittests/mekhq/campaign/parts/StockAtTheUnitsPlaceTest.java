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
package mekhq.campaign.parts;

import static mekhq.campaign.parts.AmmoUtilities.getAmmoType;
import static mekhq.campaign.parts.AmmoUtilities.getInfantryWeapon;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.ArrayList;

import megamek.common.equipment.AmmoType;
import megamek.common.equipment.BombLoadout;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.EquipmentTypeLookup;
import megamek.common.equipment.enums.BombType.BombTypeEnum;
import megamek.common.units.IBomber;
import megamek.common.weapons.infantry.InfantryWeapon;
import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.ForceQuartermaster;
import mekhq.campaign.GroundTransitLocation;
import mekhq.campaign.LocalWarehouse;
import mekhq.campaign.UnitPartsTransfer;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.parts.equipment.AmmoBin;
import mekhq.campaign.parts.equipment.InfantryAmmoBin;
import mekhq.campaign.unit.BombRearmer;
import mekhq.campaign.unit.BombUnloader;
import mekhq.campaign.unit.PreferredBombLoadout;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.work.IAcquisitionWork;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

/**
 * A unit at a base draws its ammunition, bombs and parts from the base's warehouse and puts them back there, never
 * reaching into the main force's stock on another planet.
 */
class StockAtTheUnitsPlaceTest {
    private PartsScenario scenario;
    private Campaign campaign;
    private ForceQuartermaster quartermaster;
    private LocalWarehouse mainWarehouse;
    private PlayerBase base;
    private LocalWarehouse baseWarehouse;

    @BeforeEach
    void setUp() {
        scenario = PartsScenario.create();
        campaign = scenario.getCampaign();
        quartermaster = campaign.getQuartermaster();
        campaign.getCampaignOptions().set(CampaignOption.PAY_FOR_PARTS, true);
        campaign.getPlayerForce().getFinances().credit(TransactionType.STARTING_CAPITAL, campaign.getLocalDate(),
              Money.of(10_000_000), "Test funds");
        mainWarehouse = campaign.getPlayerForce().getWarehouse();
        base = new PlayerBase(new FixedLocation(mock(PlanetarySystem.class)));
        campaign.getCampaignLocationManager().addPlayerBase(base);
        baseWarehouse = base.getBaseWarehouse();
    }

    private Unit atTheBase(UnitFixture fixture) {
        Unit unit = scenario.withUnit(fixture);
        campaign.getPlayerForce().getHangar().removeUnit(unit.getId());
        base.getBaseHangar().addUnit(unit);
        UnitPartsTransfer.moveUnitParts(campaign, unit, baseWarehouse);
        return unit;
    }

    private static int spareShots(LocalWarehouse warehouse, AmmoType ammoType) {
        int shots = 0;
        for (Part part : warehouse.getParts()) {
            boolean isSpareOfThisType = (part instanceof AmmoStorage ammo) && (part.getUnit() == null)
                                              && !part.isReservedForRefit()
                                              && ammo.getType().getInternalName().equals(ammoType.getInternalName());
            if (isSpareOfThisType) {
                shots += ((AmmoStorage) part).getShots();
            }
        }
        return shots;
    }

    private static AmmoBin ammoBin(Unit unit, String weaponName) {
        for (AmmoBin ammoBin : PartsScenario.unitParts(unit, AmmoBin.class)) {
            if (ammoBin.getName().startsWith(weaponName + " Ammo")) {
                return ammoBin;
            }
        }
        throw new IllegalStateException("No " + weaponName + " ammo bin on " + unit.getName());
    }

    private int ordersFor(String acquisitionName) {
        int quantity = 0;
        for (IAcquisitionWork order : campaign.getPlayerForce().getShoppingList().getShoppingList()) {
            if (acquisitionName.equals(order.getAcquisitionName())) {
                quantity += order.getQuantity();
            }
        }
        return quantity;
    }

    /** Starts a custom refit at the base of a Wolverine WVR-6M into the WVR-6R, which adds an AC/5 and its bin. */
    private Unit beginCustomRefitAtTheBase(AmmoType autocannonAmmo, int mainShots, int baseShots) throws Exception {
        Unit donor = scenario.withUnit(UnitFixture.WOLVERINE_WVR_6R);
        Unit wolverine = atTheBase(UnitFixture.WOLVERINE_WVR_6M);
        for (Part part : new ArrayList<>(donor.getParts())) {
            if ("AC/5".equals(part.getName())) {
                quartermaster.addPart(part.clone(), 0, false, baseWarehouse);
            }
        }
        quartermaster.addAmmo(mainWarehouse, autocannonAmmo, mainShots);
        quartermaster.addAmmo(baseWarehouse, autocannonAmmo, baseShots);
        Refit refit = new Refit(wolverine, UnitFixture.WOLVERINE_WVR_6R.loadEntity(), true, false, false);
        refit.begin();
        return wolverine;
    }

    @Test
    void aRefitAtABaseOrdersAmmoTheMainForceHasAndLeavesTheMainStockAlone() throws Exception {
        AmmoType autocannonAmmo = ammoBin(scenario.withUnit(UnitFixture.WOLVERINE_WVR_6R), "AC/5").getType();
        Unit wolverine = beginCustomRefitAtTheBase(autocannonAmmo, 20, 0);
        Refit refit = wolverine.getRefit();

        assertEquals(1, ordersFor("AC/5 Ammo"), "The base has no AC/5 rounds, so a ton is ordered");
        assertEquals(20, refit.getAmmoRoundsToBuy().get(autocannonAmmo), "The main force's rounds are not counted");
        assertTrue(refit.acquireParts());
        refit.succeed();

        assertEquals(20, spareShots(mainWarehouse, autocannonAmmo), "The main force's rounds are not touched");
        assertEquals(0, ammoBin(wolverine, "AC/5").getFullShots() - ammoBin(wolverine, "AC/5").getShotsNeeded());
    }

    @Test
    void aRefitAtABaseLoadsItsNewBinFromTheBasesStock() throws Exception {
        AmmoType autocannonAmmo = ammoBin(scenario.withUnit(UnitFixture.WOLVERINE_WVR_6R), "AC/5").getType();
        Unit wolverine = beginCustomRefitAtTheBase(autocannonAmmo, 0, 20);
        Refit refit = wolverine.getRefit();

        assertEquals(0, ordersFor("AC/5 Ammo"), "The base's rounds cover the new bin");
        assertTrue(refit.acquireParts());
        refit.succeed();

        AmmoBin autocannonBin = ammoBin(wolverine, "AC/5");
        assertEquals(20, autocannonBin.getFullShots() - autocannonBin.getShotsNeeded());
        assertEquals(0, spareShots(baseWarehouse, autocannonAmmo), "The base's 20 rounds were used once");
        assertEquals(0, spareShots(mainWarehouse, autocannonAmmo), "Nothing turns up in the main force");
    }

    @Test
    void aRefitAtABaseUsesOnlyTheSparePartsAtTheBase() throws Exception {
        Unit donor = scenario.withUnit(UnitFixture.WOLVERINE_WVR_6R);
        AmmoType autocannonAmmo = ammoBin(donor, "AC/5").getType();
        Part donorAutocannon = null;
        for (Part part : donor.getParts()) {
            if ("AC/5".equals(part.getName())) {
                donorAutocannon = part;
            }
        }
        assertTrue(donorAutocannon != null, "The WVR-6R carries an AC/5");
        Unit wolverine = atTheBase(UnitFixture.WOLVERINE_WVR_6M);
        Part mainAutocannon = donorAutocannon.clone();
        quartermaster.addPart(mainAutocannon, 0, false, mainWarehouse);
        quartermaster.addAmmo(baseWarehouse, autocannonAmmo, 20);
        Refit refit = new Refit(wolverine, UnitFixture.WOLVERINE_WVR_6R.loadEntity(), true, false, false);
        refit.begin();

        assertFalse(mainAutocannon.isReservedForRefit(), "The main force's AC/5 is on another planet");
        assertFalse(refit.acquireParts(), "The refit waits for an AC/5 at the base");
        assertFalse(mainAutocannon.isReservedForRefit());

        Part deliveredAutocannon = donorAutocannon.clone();
        quartermaster.addPart(deliveredAutocannon, 0, false, baseWarehouse);

        assertTrue(refit.acquireParts());
        assertTrue(deliveredAutocannon.isReservedForRefit(), "The AC/5 delivered to the base goes into the refit");
        assertFalse(mainAutocannon.isReservedForRefit());
    }

    @Test
    void partsOrderedAheadCountOnlyWhenTheyAreAtTheUnitsPlace() {
        Unit wolverine = atTheBase(UnitFixture.WOLVERINE_WVR_6M);
        Part orderedAhead = ammoBin(scenario.withUnit(UnitFixture.WOLVERINE_WVR_6R), "AC/5").getNewPart();
        orderedAhead.setOrderedAheadForUnitId(wolverine.getId());
        quartermaster.addPart(orderedAhead, 0, false, mainWarehouse);

        assertFalse(RefitPartOrders.isEverythingOrderedAheadHere(campaign, wolverine),
              "A part in the main force's warehouse is not at the base");

        mainWarehouse.removePart(orderedAhead);
        quartermaster.addPart(orderedAhead, 0, false, baseWarehouse);

        assertTrue(RefitPartOrders.isEverythingOrderedAheadHere(campaign, wolverine));
    }

    @Test
    void partsOrderedAheadStillOnTheirWayToTheBaseAreNotHereYet() {
        Unit wolverine = atTheBase(UnitFixture.WOLVERINE_WVR_6M);
        Part orderedAhead = ammoBin(scenario.withUnit(UnitFixture.WOLVERINE_WVR_6R), "AC/5").getNewPart();
        orderedAhead.setOrderedAheadForUnitId(wolverine.getId());
        quartermaster.addPart(orderedAhead, 0, false, baseWarehouse);
        GroundTransitLocation wayToTheBase = new GroundTransitLocation(mock(PlanetarySystem.class), 2d);
        assertTrue(wayToTheBase.setParent(base), "the journey should hang under the base");
        assertTrue(orderedAhead.setParent(wayToTheBase), "the part should be on its way");

        assertTrue(baseWarehouse.getParts().contains(orderedAhead), "the part is filed at the base while travelling");
        assertFalse(RefitPartOrders.isEverythingOrderedAheadHere(campaign, wolverine),
              "A part on its way to the base is not there yet");
    }

    @Test
    void anInfantryBinAtABaseDoesNotCountTheMainForcesAmmo() {
        Unit platoon = atTheBase(UnitFixture.FOOT_PLATOON_MG);
        AmmoType infantryAmmo = getAmmoType(EquipmentTypeLookup.INFANTRY_AMMO);
        InfantryWeapon assaultRifle = getInfantryWeapon(EquipmentTypeLookup.INFANTRY_ASSAULT_RIFLE);
        int clip = assaultRifle.getShots();
        InfantryAmmoBin bin = new InfantryAmmoBin(0, infantryAmmo, -1, clip, assaultRifle, 1, false, campaign);
        bin.setUnit(platoon);
        quartermaster.addAmmo(mainWarehouse, infantryAmmo, assaultRifle, clip * 2);

        assertEquals(0, bin.getAmountAvailable(), "The main force's ammo is on another planet");

        quartermaster.addAmmo(baseWarehouse, infantryAmmo, assaultRifle, clip);

        assertEquals(clip, bin.getAmountAvailable());
    }

    @Test
    void bombsUnloadedAtABaseGoIntoTheBasesWarehouse() {
        Unit batu = atTheBase(UnitFixture.BATU_PRIME);
        BombLoadout loadout = new BombLoadout();
        loadout.put(BombTypeEnum.HE, 2);
        ((IBomber) batu.getEntity()).setBombChoices(loadout);
        AmmoType highExplosiveBomb = (AmmoType) EquipmentType.get(BombTypeEnum.HE.getInternalName());

        BombUnloader.unloadAll(campaign, batu);

        assertEquals(2, spareShots(baseWarehouse, highExplosiveBomb));
        assertEquals(0, spareShots(mainWarehouse, highExplosiveBomb));
    }

    @Test
    void anAircraftAtABaseRearmsFromTheBasesBombsOnly() {
        Unit shilone = atTheBase(UnitFixture.SHILONE_SL_17);
        IBomber bomber = (IBomber) shilone.getEntity();
        BombLoadout preferred = new BombLoadout();
        preferred.addBombs(BombTypeEnum.HE, 4);
        shilone.setPreferredBombLoadout(new PreferredBombLoadout(new BombLoadout(), preferred));
        AmmoType highExplosiveBomb = (AmmoType) EquipmentType.get(BombTypeEnum.HE.getInternalName());
        quartermaster.addAmmo(mainWarehouse, highExplosiveBomb, 10);
        quartermaster.addAmmo(baseWarehouse, highExplosiveBomb, 1);

        BombRearmer.rearmAfterScenario(campaign, shilone);

        assertEquals(1, bomber.getExtBombChoices().getCount(BombTypeEnum.HE), "Only the base's one bomb is loaded");
        assertEquals(10, spareShots(mainWarehouse, highExplosiveBomb), "The main force's bombs stay put");
        assertEquals(0, spareShots(baseWarehouse, highExplosiveBomb));
    }

    @Test
    void aPartTakenOutOfItsPodAtABaseStaysAtTheBase() {
        Unit omni = atTheBase(UnitFixture.EPONA_PURSUIT_TANK_PRIME);
        Part podded = null;
        for (Part part : omni.getParts()) {
            if (part.isOmniPodded() && (part.getLocation() >= 0) && !(part instanceof AmmoBin)) {
                podded = part.clone();
                break;
            }
        }
        assertTrue((podded != null) && podded.isOmniPodded(), "The Epona has a pod-mounted part to copy");
        quartermaster.addPart(podded, 0, false, baseWarehouse);
        int mainPartsBefore = mainWarehouse.getParts().size();

        quartermaster.remotePartFromPod(podded, 1);

        assertEquals(mainPartsBefore, mainWarehouse.getParts().size(), "Nothing is added to the main force");
        boolean hasThePod = false;
        boolean hasThePart = false;
        for (Part part : baseWarehouse.getParts()) {
            if (part.getUnit() != null) {
                continue;
            }
            hasThePod |= part instanceof OmniPod;
            hasThePart |= !part.isOmniPodded() && part.getName().equals(podded.getName());
        }
        assertTrue(hasThePod, "The empty pod stays at the base");
        assertTrue(hasThePart, "The part stays at the base");
    }
}
