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
package mekhq.campaign.personnel;

import static mekhq.campaign.personnel.skills.SkillType.S_TECH_AERO;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_BA;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_MECHANICAL;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_MEK;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_VEHICLE;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_VESSEL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import megamek.common.battleArmor.BattleArmor;
import megamek.common.equipment.HandheldWeapon;
import megamek.common.units.*;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.parts.AeroHeatSink;
import mekhq.campaign.parts.Avionics;
import mekhq.campaign.parts.LandingGear;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.QuadVeeGear;
import mekhq.campaign.parts.meks.MekActuator;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.work.IPartWork;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Tests the single source of truth mapping a unit type to the whole-unit "global" technician skill used by maintenance
 * and refit routing, and the campaign option that forces part repairs onto that same global skill.
 */
class PersonTechSkillRoutingTest {

    @BeforeAll
    static void beforeAll() {
        SkillType.initializeTypes();
    }

    private static Unit unitOf(Entity entity) {
        Unit unit = mock(Unit.class);
        when(unit.getEntity()).thenReturn(entity);
        return unit;
    }

    @Test
    void meksProtoMeksAndHandheldWeaponsAreMaintainedByMekTechs() {
        assertEquals(S_TECH_MEK, Person.getGlobalTechSkillNameFor(unitOf(new BipedMek())));
        assertEquals(S_TECH_MEK, Person.getGlobalTechSkillNameFor(unitOf(new ProtoMek())));
        assertEquals(S_TECH_MEK, Person.getGlobalTechSkillNameFor(unitOf(new HandheldWeapon())));
    }

    @Test
    void battleArmorIsMaintainedByBattleArmorTechs() {
        assertEquals(S_TECH_BA, Person.getGlobalTechSkillNameFor(unitOf(new BattleArmor())));
    }

    @Test
    void aerospaceFightersAreMaintainedByAeroTechs() {
        assertEquals(S_TECH_AERO, Person.getGlobalTechSkillNameFor(unitOf(new AeroSpaceFighter())));
    }

    @Test
    void conventionalFightersAndSmallCraftAreMaintainedByAeroTechs() {
        assertEquals(S_TECH_AERO, Person.getGlobalTechSkillNameFor(unitOf(new ConvFighter())));
        assertEquals(S_TECH_AERO, Person.getGlobalTechSkillNameFor(unitOf(new SmallCraft())));
    }

    @Test
    void largeCraftAreMaintainedByVesselCrews() {
        assertEquals(S_TECH_VESSEL, Person.getGlobalTechSkillNameFor(unitOf(new Dropship())));
        assertEquals(S_TECH_VESSEL, Person.getGlobalTechSkillNameFor(unitOf(new Jumpship())));
    }

    @Test
    void tanksAndInfantryAreMaintainedByMechanics() {
        assertEquals(S_TECH_VEHICLE, Person.getGlobalTechSkillNameFor(unitOf(new Tank())));
        assertEquals(S_TECH_VEHICLE, Person.getGlobalTechSkillNameFor(unitOf(new ConvInfantry())));
    }

    @Test
    void aNullUnitOrEntityMapsToNoSkill() {
        assertNull(Person.getGlobalTechSkillNameFor(null));
        assertNull(Person.getGlobalTechSkillNameFor(unitOf(null)));
    }

    /** A Mek tech who also holds the granular Tech/Mechanical specialist skill. */
    private static Person mekTechWithSpecialist() {
        Person person = new Person("Test", "Tech", null, "MERC");
        person.addSkill(S_TECH_MEK, 5, 0);
        person.addSkill(S_TECH_MECHANICAL, 5, 0);
        return person;
    }

    /** A Mek unit whose campaign reports the given "use global tech skills only" setting. */
    private static Unit mekUnitWithGlobalOnly(boolean globalOnly) {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions options = new CampaignOptions();
        options.set(CampaignOption.USE_GLOBAL_TECH_SKILLS_ONLY, globalOnly);
        when(campaign.getCampaignOptions()).thenReturn(options);

        Unit unit = unitOf(new BipedMek());
        when(unit.getCampaign()).thenReturn(campaign);
        return unit;
    }

    /** A part on the given unit that accepts only the granular Tech/Mechanical specialist skill. */
    private static IPartWork mechanicalPartOn(Unit unit) {
        IPartWork part = mock(IPartWork.class);
        when(part.getUnit()).thenReturn(unit);
        when(part.isRightTechType(S_TECH_MECHANICAL)).thenReturn(true);
        return part;
    }

    @Test
    void byDefaultPartRepairUsesTheGranularSpecialistSkill() {
        Person tech = mekTechWithSpecialist();
        IPartWork part = mechanicalPartOn(mekUnitWithGlobalOnly(false));

        Skill skill = tech.getSkillForWorkingOn(part);
        assertNotNull(skill);
        assertEquals(S_TECH_MECHANICAL, skill.getType().getName(),
              "with the option off, the granular specialist skill the part accepts should be used");
    }

    @Test
    void withGlobalTechSkillsOnlyPartRepairUsesTheGlobalSkill() {
        Person tech = mekTechWithSpecialist();
        IPartWork part = mechanicalPartOn(mekUnitWithGlobalOnly(true));

        Skill skill = tech.getSkillForWorkingOn(part);
        assertNotNull(skill);
        assertEquals(S_TECH_MEK, skill.getType().getName(),
              "with the option on, the whole-unit global tech skill should be used instead of the specialist skill");
    }

    /** A Mek tech who holds only the whole-unit global skill, not the granular specialist skill. */
    private static Person mekTechGlobalOnly() {
        Person person = new Person("Test", "Tech", null, "MERC");
        person.addSkill(S_TECH_MEK, 5, 0);
        return person;
    }

    @Test
    void byDefaultATechLackingTheSpecialistSkillIsTheWrongTypeForASpecialistPart() {
        Person tech = mekTechGlobalOnly();
        IPartWork part = mechanicalPartOn(mekUnitWithGlobalOnly(false));

        assertFalse(tech.isRightTechTypeFor(part),
              "with the option off, a tech without the specialist skill the part accepts is the wrong type");
    }

    @Test
    void withGlobalTechSkillsOnlyATechWithTheGlobalSkillIsTheRightTypeForASpecialistPart() {
        Person tech = mekTechGlobalOnly();
        IPartWork part = mechanicalPartOn(mekUnitWithGlobalOnly(true));

        assertTrue(tech.isRightTechTypeFor(part),
              "with the option on, a tech holding the unit's global skill is the right type even for a part that " +
                    "maps only to a specialist skill, so no wrong-tech-type warning should fire");
    }

    @Test
    void withGlobalTechSkillsOnlyATechLackingTheGlobalSkillFallsBackToTheSpecialistCheck() {
        // A tech with only the specialist skill and no matching global skill: the global branch does not apply, so
        // correctness falls through to whether the part accepts a skill they hold.
        Person tech = new Person("Test", "Tech", null, "MERC");
        tech.addSkill(S_TECH_MECHANICAL, 5, 0);
        IPartWork part = mechanicalPartOn(mekUnitWithGlobalOnly(true));

        assertTrue(tech.isRightTechTypeFor(part),
              "when the tech lacks the global skill, the specialist check still applies");
    }

    /**
     * A spare part of the given type with no unit, in a campaign with the given setting, that accepts only
     * Tech/Mechanical.
     */
    private static <T extends Part> T sparePart(Class<T> partType, boolean globalOnly) {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions options = new CampaignOptions();
        options.set(CampaignOption.USE_GLOBAL_TECH_SKILLS_ONLY, globalOnly);
        when(campaign.getCampaignOptions()).thenReturn(options);

        T part = mock(partType);
        when(part.getCampaign()).thenReturn(campaign);
        when(part.isRightTechType(S_TECH_MECHANICAL)).thenReturn(true);
        return part;
    }

    private static Person vehicleTech() {
        Person tech = new Person("Test", "Tech", null, "MERC");
        tech.addSkill(S_TECH_VEHICLE, 5, 0);
        return tech;
    }

    @Test
    void byDefaultATechLackingTheSpecialistSkillIsTheWrongTypeForASparePart() {
        assertFalse(mekTechGlobalOnly().isRightTechTypeFor(sparePart(Part.class, false)));
    }

    @Test
    void withGlobalTechSkillsOnlyATechWithAnyGlobalSkillCanRepairGenericSpareEquipment() {
        Person tech = vehicleTech();
        Part part = sparePart(Part.class, true);

        assertTrue(tech.isRightTechTypeFor(part), "generic equipment fits any unit, so any global skill qualifies");
        Skill skill = tech.getSkillForWorkingOn(part);
        assertNotNull(skill);
        assertEquals(S_TECH_VEHICLE, skill.getType().getName());
    }

    @Test
    void withGlobalTechSkillsOnlyASpareMekPartNeedsTechMek() {
        MekActuator actuator = sparePart(MekActuator.class, true);

        assertTrue(mekTechGlobalOnly().isRightTechTypeFor(actuator));
        assertFalse(vehicleTech().isRightTechTypeFor(actuator),
              "a Mek actuator only fits a Mek, so Tech/Vehicle should not qualify");
    }

    @Test
    void withGlobalTechSkillsOnlySparePartsSharedAcrossUnitTypesAcceptEachOwnersSkill() {
        assertTrue(mekTechGlobalOnly().isRightTechTypeFor(sparePart(Avionics.class, true)),
              "Land-Air Meks have avionics, so Tech/Mek should qualify");
        assertTrue(mekTechGlobalOnly().isRightTechTypeFor(sparePart(LandingGear.class, true)),
              "Land-Air Meks have landing gear, so Tech/Mek should qualify");

        Person vesselTech = new Person("Test", "Tech", null, "MERC");
        vesselTech.addSkill(S_TECH_VESSEL, 5, 0);
        assertTrue(vesselTech.isRightTechTypeFor(sparePart(AeroHeatSink.class, true)),
              "DropShip and JumpShip cooling systems use aero heat sinks, so Tech/Vessel should qualify");
    }

    @Test
    void withGlobalTechSkillsOnlySpareQuadVeeGearNeedsTechMek() {
        assertFalse(vehicleTech().isRightTechTypeFor(sparePart(QuadVeeGear.class, true)),
              "QuadVee gear only fits a QuadVee, which is a Mek");
    }

    @Test
    void withGlobalTechSkillsOnlyASparePartUsesTheGlobalSkillOverTheSpecialistSkill() {
        Skill skill = mekTechWithSpecialist().getSkillForWorkingOn(sparePart(MekActuator.class, true));

        assertNotNull(skill);
        assertEquals(S_TECH_MEK, skill.getType().getName());
    }
}
