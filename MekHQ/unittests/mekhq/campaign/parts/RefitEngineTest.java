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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import megamek.common.equipment.Engine;
import megamek.common.units.Entity;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.parts.missing.MissingEnginePart;
import mekhq.campaign.unit.Unit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import testUtilities.parts.PartsScenario;
import testUtilities.parts.UnitFixture;

class RefitEngineTest {
    private final PartsScenario scenario = PartsScenario.create();

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void standardFusionKeepsTheInstalledEngineOrItsMissingPlaceholder(boolean missing) {
        Unit fighter = scenario.withUnit(UnitFixture.SHILONE_SL_17);
        EnginePart engine = PartsScenario.unitParts(fighter, EnginePart.class).getFirst();
        EnginePart original = engine.clone();
        // A saved engine can have the Clan flag even though neither design sets it (issue #11537).
        engine.fixClanFlag();
        assertFalse(engine.isSamePartType(original), "The warehouse still distinguishes the two names");
        assertTrue(engine.getMissingPart().isAcceptableReplacement(original, false));
        Part expected = engine;
        if (missing) {
            engine.remove(false);
            expected = PartsScenario.unitParts(fighter, MissingEnginePart.class).getFirst();
        }

        Refit refit = new Refit(fighter, UnitFixture.SHILONE_SL_17AC.loadEntity(), false, false, false);

        assertTrue(refit.getNewUnitParts().contains(expected));
        assertTrue(refit.getShoppingList().stream().noneMatch(MissingEnginePart.class::isInstance));
    }

    @ParameterizedTest
    @ValueSource(ints = { Engine.XL_ENGINE, Engine.XXL_ENGINE })
    void clanAndInnerSphereEnginesWithDifferentTechAreNotInterchangeable(int type) {
        Entity original = UnitFixture.WOLVERINE_WVR_6R.loadEntity();
        original.setEngine(new Engine(275, type, Engine.CLAN_ENGINE));
        Unit mek = scenario.getCampaign().addNewUnit(original, false, 0, PartQuality.QUALITY_D);
        EnginePart installed = PartsScenario.unitParts(mek, EnginePart.class).getFirst();
        Entity target = UnitFixture.WOLVERINE_WVR_6M.loadEntity();
        target.setEngine(new Engine(275, type, 0));

        Refit refit = new Refit(mek, target, false, false, false);

        assertFalse(refit.getNewUnitParts().contains(installed));
        assertTrue(refit.getShoppingList().stream().anyMatch(MissingEnginePart.class::isInstance));
    }

    @Test
    void aRefitDistinguishesVehicleEnginesEvenWhenTheirWeightsMatch() {
        EnginePart vehicle = new EnginePart(55, new Engine(150, Engine.COMBUSTION_ENGINE, Engine.TANK_ENGINE),
              scenario.getCampaign(), false);
        EnginePart mek = new EnginePart(55, new Engine(150, Engine.COMBUSTION_ENGINE, 0),
              scenario.getCampaign(), false);

        assertTrue(vehicle.getMissingPart().isAcceptableReplacement(mek, false), "Ordinary repair is unchanged");
        assertFalse(vehicle.getMissingPart().isAcceptableReplacement(mek, true));
    }
}
