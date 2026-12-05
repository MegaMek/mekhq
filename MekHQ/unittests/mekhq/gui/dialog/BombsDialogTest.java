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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import megamek.common.equipment.AmmoType;
import megamek.common.equipment.EquipmentType;
import megamek.common.equipment.enums.BombType.BombTypeEnum;
import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.GroundTransitLocation;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.parts.AmmoStorage;
import mekhq.campaign.universe.PlanetarySystem;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;

/**
 * Bombs sent to a base are filed in its warehouse while still on their way, so the bomb dialog only offers the ones
 * already there.
 */
class BombsDialogTest {
    @Test
    void bombsOnTheirWayToTheBaseAreNotOffered() {
        Campaign campaign = PartsScenario.create().getCampaign();
        PlayerBase base = new PlayerBase(new FixedLocation(mock(PlanetarySystem.class)));
        campaign.getCampaignLocationManager().addPlayerBase(base);
        AmmoType highExplosiveBomb = (AmmoType) EquipmentType.get(BombTypeEnum.HE.getInternalName());
        AmmoStorage bombsAtTheBase = new AmmoStorage(0, highExplosiveBomb, 2, campaign);
        assertTrue(bombsAtTheBase.setParent(base), "the bombs should be kept at the base");
        AmmoStorage bombsOnTheWay = new AmmoStorage(0, highExplosiveBomb, 2, campaign);
        GroundTransitLocation wayToTheBase = new GroundTransitLocation(mock(PlanetarySystem.class), 2d);
        assertTrue(wayToTheBase.setParent(base), "the journey should hang under the base");
        assertTrue(bombsOnTheWay.setParent(wayToTheBase), "the bombs should be on their way");

        assertTrue(BombsDialog.isBombAmmoStorage(bombsAtTheBase));
        assertFalse(BombsDialog.isBombAmmoStorage(bombsOnTheWay));
    }
}
