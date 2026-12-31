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

package mekhq.campaign.unit;

import static mekhq.campaign.personnel.quartermaster.ArmorKitCatalog.DEFAULT_ARMOR_KIT_NAME;
import static mekhq.campaign.personnel.quartermaster.ArmorKitCatalog.KIT_AEROSPACE_PILOT;
import static mekhq.campaign.personnel.quartermaster.ArmorKitCatalog.KIT_MEKWARRIOR_ADVANCED;
import static mekhq.campaign.personnel.quartermaster.ArmorKitCatalog.KIT_MEKWARRIOR_BASIC;
import static mekhq.campaign.personnel.quartermaster.ArmorKitCatalog.KIT_MEKWARRIOR_CLAN;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

import megamek.Version;
import megamek.common.equipment.EquipmentType;
import megamek.common.units.AeroSpaceFighter;
import megamek.common.units.BipedMek;
import megamek.common.units.ConvFighter;
import megamek.common.units.Entity;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.utilities.MHQXMLUtility;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.MHQTestUtilities;

/**
 * Coverage for the armor-kit deployment requirements in {@link Unit#checkCrewArmorKits}: Meks need every crew member
 * in a MekWarrior kit, aerospace fighters need every crew member in the Aerospace Fighter Pilot Kit, and each rule
 * only applies to its own unit type and only when its campaign option is on.
 */
class UnitCrewArmorKitsTest {
    private CampaignOptions options;

    @BeforeAll
    static void beforeAll() {
        EquipmentType.initializeTypes();
        SkillType.initializeTypes();
    }

    @BeforeEach
    void beforeEach() {
        options = new CampaignOptions();
    }

    private static Person wearing(String kit) {
        Person person = mock(Person.class);
        when(person.getArmorKitName()).thenReturn(kit);
        return person;
    }

    // region MekWarrior requirement
    @Test
    void meksDeployFreelyWhenTheMekWarriorRequirementIsOff() {
        assertNull(Unit.checkCrewArmorKits(new BipedMek(), List.of(wearing(DEFAULT_ARMOR_KIT_NAME)), options));
    }

    @Test
    void aMekDeploysWhenEveryCrewMemberWearsAnyMekWarriorKit() {
        options.set(CampaignOption.REQUIRE_MEKWARRIOR_KIT_TO_DEPLOY, true);
        List<Person> crew = List.of(wearing(KIT_MEKWARRIOR_BASIC), wearing(KIT_MEKWARRIOR_ADVANCED),
              wearing(KIT_MEKWARRIOR_CLAN));

        assertNull(Unit.checkCrewArmorKits(new BipedMek(), crew, options));
    }

    @Test
    void aMekIsBlockedWhenAnyCrewMemberLacksAMekWarriorKit() {
        options.set(CampaignOption.REQUIRE_MEKWARRIOR_KIT_TO_DEPLOY, true);
        List<Person> crew = List.of(wearing(KIT_MEKWARRIOR_BASIC), wearing(KIT_AEROSPACE_PILOT));

        assertNotNull(Unit.checkCrewArmorKits(new BipedMek(), crew, options));
    }

    @Test
    void theMekWarriorRequirementDoesNotApplyToFighters() {
        options.set(CampaignOption.REQUIRE_MEKWARRIOR_KIT_TO_DEPLOY, true);
        assertNull(Unit.checkCrewArmorKits(new AeroSpaceFighter(), List.of(wearing(DEFAULT_ARMOR_KIT_NAME)), options));
    }
    // endregion MekWarrior requirement

    @Test
    void lamChecksThePilotBeforeTheKitWithoutRemovingAnExistingCrew() throws Exception {
        Campaign campaign = MHQTestUtilities.getTestCampaign();
        Unit lam = UnitTestUtilities.addAndGetUnit(campaign, UnitTestUtilities.getWaspLAMMk1());
        Person pilot = new Person("Test", "Pilot", campaign);
        pilot.setPrimaryRoleDirect(PersonnelRole.MEKWARRIOR);
        pilot.addSkill(SkillType.S_PILOT_MEK, 4, 0);
        pilot.addSkill(SkillType.S_GUN_MEK, 4, 0);
        pilot.setArmorKitName(KIT_MEKWARRIOR_ADVANCED);
        campaign.importPerson(pilot);
        lam.addPilotOrSoldier(pilot);
        assertNull(lam.getCommander());

        pilot.addSkill(SkillType.S_PILOT_AERO, 4, 0);
        pilot.addSkill(SkillType.S_GUN_AERO, 4, 0);
        pilot.setSecondaryRoleDirect(PersonnelRole.LAM_PILOT);
        lam.addPilotOrSoldier(pilot);
        assertSame(pilot, lam.getCommander());
        campaign.getCampaignOptions().set(CampaignOption.REQUIRE_MEKWARRIOR_KIT_TO_DEPLOY, true);
        campaign.getCampaignOptions().set(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY, false);
        pilot.setArmorKitName(DEFAULT_ARMOR_KIT_NAME);
        assertNull(lam.checkDeployment());
        pilot.setArmorKitName(KIT_MEKWARRIOR_ADVANCED);
        campaign.getCampaignOptions().set(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY, true);
        assertEquals(getTextAt("mekhq.resources.Unit", "Unit.checkDeployment.needsAerospaceKit"),
              lam.checkDeployment());
        pilot.setArmorKitName(KIT_AEROSPACE_PILOT);
        assertNull(lam.checkDeployment());

        // Recreate a crew that an older version allowed, then load it with the new assignment checks in place.
        pilot.setSecondaryRoleDirect(PersonnelRole.NONE);
        pilot.removeSkill(SkillType.S_PILOT_AERO);
        pilot.removeSkill(SkillType.S_GUN_AERO);
        pilot.setArmorKitName(KIT_MEKWARRIOR_ADVANCED);
        StringWriter xml = new StringWriter();
        try (PrintWriter writer = new PrintWriter(xml)) {
            lam.writeToXML(writer, 0);
        }
        var document = MHQXMLUtility.newSafeDocumentBuilder()
                             .parse(new ByteArrayInputStream(xml.toString().getBytes(StandardCharsets.UTF_8)));
        Unit loaded = Unit.generateInstanceFromXML(document.getDocumentElement(), new Version(), campaign);
        loaded.setCampaign(campaign);
        loaded.fixReferences(campaign);
        String problem = getFormattedTextAt("mekhq.resources.Unit", "Unit.needsLAMPilot",
              pilot.getFullName(), loaded.getName());
        assertEquals(problem, loaded.checkDeployment());
        campaign.getCampaignOptions().set(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY, false);
        assertEquals(problem, loaded.checkDeployment());
        assertSame(pilot, loaded.getCommander());
    }

    @Test
    void lamPilotCanOperateAnOrdinaryMekButNeedsItsKitWhenRequired() {
        Campaign campaign = MHQTestUtilities.getTestCampaign();
        Person pilot = new Person(campaign);
        pilot.setPrimaryRoleDirect(PersonnelRole.LAM_PILOT);
        for (String skill : PersonnelRole.LAM_PILOT.getSkillsForProfession()) {
            pilot.addSkill(skill, 4, 0);
        }
        Entity mek = new BipedMek();
        assertTrue(pilot.canDrive(mek, false, false));
        assertTrue(pilot.canGun(mek));
        options.set(CampaignOption.REQUIRE_MEKWARRIOR_KIT_TO_DEPLOY, true);
        pilot.setArmorKitName(KIT_AEROSPACE_PILOT);
        assertNotNull(Unit.checkCrewArmorKits(mek, List.of(pilot), options));
        pilot.setArmorKitName(KIT_MEKWARRIOR_BASIC);
        assertNull(Unit.checkCrewArmorKits(mek, List.of(pilot), options));
    }

    // region aerospace requirement
    @Test
    void fightersDeployFreelyWhenTheAerospaceRequirementIsOff() {
        assertNull(Unit.checkCrewArmorKits(new AeroSpaceFighter(), List.of(wearing(DEFAULT_ARMOR_KIT_NAME)),
              options));
    }

    @Test
    void anAerospaceFighterDeploysWhenEveryCrewMemberWearsThePilotKit() {
        options.set(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY, true);
        assertNull(Unit.checkCrewArmorKits(new AeroSpaceFighter(), List.of(wearing(KIT_AEROSPACE_PILOT)), options));
    }

    @Test
    void anAerospaceFighterIsBlockedWhenACrewMemberLacksThePilotKit() {
        options.set(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY, true);
        List<Person> crew = List.of(wearing(KIT_AEROSPACE_PILOT), wearing(KIT_MEKWARRIOR_BASIC));

        assertNotNull(Unit.checkCrewArmorKits(new AeroSpaceFighter(), crew, options));
    }

    @Test
    void conventionalFightersAreNotAffectedByTheAerospaceRequirement() {
        options.set(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY, true);
        assertNull(Unit.checkCrewArmorKits(new ConvFighter(), List.of(wearing(DEFAULT_ARMOR_KIT_NAME)), options));
    }

    @Test
    void theAerospaceRequirementDoesNotApplyToMeks() {
        options.set(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY, true);
        assertNull(Unit.checkCrewArmorKits(new BipedMek(), List.of(wearing(DEFAULT_ARMOR_KIT_NAME)), options));
    }
    // endregion aerospace requirement

    @Test
    void aNullEntityIsNeverBlocked() {
        options.set(CampaignOption.REQUIRE_MEKWARRIOR_KIT_TO_DEPLOY, true);
        options.set(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY, true);
        Entity noEntity = null;
        assertNull(Unit.checkCrewArmorKits(noEntity, List.of(wearing(DEFAULT_ARMOR_KIT_NAME)), options));
    }
}
