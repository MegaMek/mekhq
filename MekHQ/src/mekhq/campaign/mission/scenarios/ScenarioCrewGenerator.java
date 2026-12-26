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
package mekhq.campaign.mission.scenarios;

import java.util.HashMap;
import java.util.Map;

import megamek.client.generator.RandomGenderGenerator;
import megamek.client.generator.RandomNameGenerator;
import megamek.codeUtilities.StringUtility;
import megamek.common.compute.Compute;
import megamek.common.enums.Gender;
import megamek.common.enums.SkillLevel;
import megamek.common.units.Crew;
import megamek.common.units.CrewType;
import megamek.common.units.Entity;
import megamek.common.units.Mek;
import megamek.common.units.UnitType;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.personnel.Bloodname;
import mekhq.campaign.personnel.enums.Phenotype;
import mekhq.campaign.universe.Faction;

/** Builds a new scenario crew using the skill level and ratings selected by the force generator. */
final class ScenarioCrewGenerator {
    private static final int COMMANDER_SLOT = 1;
    private static final int MAX_NAME_RETRIES = 5;

    private ScenarioCrewGenerator() {
    }

    static Crew generate(Entity entity, Faction faction, Campaign campaign, SkillLevel level, int[] skills) {
        int bloodnameThreshold = 6 - level.ordinal() + skills[0] + skills[1];
        Identity pilot = generateIdentity(entity, faction, campaign, bloodnameThreshold);
        boolean gunneryAptitude = Crew.rollNaturalAptitude(level);
        boolean pilotingAptitude = Crew.rollNaturalAptitude(level);
        boolean artilleryAptitude = campaign.getCampaignOptions().get(CampaignOption.USE_ARTILLERY)
                                          ? Crew.rollNaturalAptitude(level) : gunneryAptitude;

        Crew crew = new Crew(entity.getCrew().getCrewType(), pilot.name(), Compute.getFullCrewSize(entity),
              skills[0], gunneryAptitude, artilleryAptitude, skills[1], pilotingAptitude, pilot.gender(),
              faction.isClan(), null);
        crew.setExtraDataForCrewMember(0, pilot.data());

        // Crew seeds every slot with the pilot's name, but only the first slot has a gender and name data.
        if ((entity instanceof Mek) && (crew.getCrewType() == CrewType.COMMAND_CONSOLE)) {
            Identity commander = generateIdentity(entity, faction, campaign, bloodnameThreshold);
            // Missing or very small name pools can keep returning the same name.
            for (int retry = 0; (retry < MAX_NAME_RETRIES) && commander.name().equals(pilot.name()); retry++) {
                commander = generateIdentity(entity, faction, campaign, bloodnameThreshold);
            }
            crew.setName(commander.name(), COMMANDER_SLOT);
            crew.setGender(commander.gender(), COMMANDER_SLOT);
            crew.setExtraDataForCrewMember(COMMANDER_SLOT, commander.data());
        }
        return crew;
    }

    private record Identity(String name, Gender gender, Map<String, String> data) {}

    private static Identity generateIdentity(Entity entity, Faction faction, Campaign campaign, int bloodnameThreshold) {
        int nonBinaryDiceSize = campaign.getCampaignOptions().get(CampaignOption.NON_BINARY_DICE_SIZE);
        Gender gender = (nonBinaryDiceSize > 0) && (Compute.randomInt(nonBinaryDiceSize) == 0)
                              ? RandomGenderGenerator.generateOther() : RandomGenderGenerator.generate();
        String[] parts = RandomNameGenerator.getInstance()
                               .generateGivenNameSurnameSplit(gender, faction.isClan(), faction.getNameGenerator());
        String name = parts[0];
        Map<String, String> data = new HashMap<>();
        data.put(Crew.MAP_GIVEN_NAME, parts[0]);
        // The MUL reader cannot decode an empty "surname=" entry for Clan personnel.
        if (!StringUtility.isNullOrBlank(parts[1])) {
            name += ' ' + parts[1];
            data.put(Crew.MAP_SURNAME, parts[1]);
        }

        if (faction.isClan() && (Compute.d6(2) > bloodnameThreshold)) {
            String clan = faction.getShortName();
            Phenotype phenotype = getPhenotype(entity.getUnitType(), clan);
            if (!phenotype.isNone()) {
                Bloodname bloodname = Bloodname.randomBloodname(clan, phenotype, campaign.getGameYear());
                if (bloodname != null) {
                    name += ' ' + bloodname.getName();
                    data.put(Crew.MAP_BLOOD_NAME, bloodname.getName());
                    data.put(Crew.MAP_PHENOTYPE, phenotype.name());
                }
            }
        }
        return new Identity(name, gender, data);
    }

    private static Phenotype getPhenotype(int unitType, String clan) {
        return switch (unitType) {
            case UnitType.MEK -> Phenotype.MEKWARRIOR;
            case UnitType.TANK, UnitType.VTOL -> "CHH".equals(clan) ? Phenotype.VEHICLE : Phenotype.NONE;
            case UnitType.BATTLE_ARMOR -> Phenotype.ELEMENTAL;
            case UnitType.AEROSPACE_FIGHTER, UnitType.CONV_FIGHTER -> Phenotype.AEROSPACE;
            case UnitType.PROTOMEK -> Phenotype.PROTOMEK;
            case UnitType.SMALL_CRAFT, UnitType.DROPSHIP, UnitType.JUMPSHIP, UnitType.WARSHIP ->
                  ("CSR".equals(clan) || "RA".equals(clan)) ? Phenotype.NAVAL : Phenotype.NONE;
            default -> Phenotype.NONE;
        };
    }
}
