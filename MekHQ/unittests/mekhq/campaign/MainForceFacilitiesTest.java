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
package mekhq.campaign;

import static mekhq.campaign.personnel.skills.SkillType.S_SURGERY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.turnoverAndRetention.Fatigue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import testUtilities.parts.PartsScenario;

/**
 * The MASH theatres, field kitchens and temporary medics travel with the main force, and medics only help the doctors
 * at their own place. People at a base used to fill the main force's theatres and kitchens, and the main force's
 * medics used to help the doctors at a base.
 */
class MainForceFacilitiesTest {
    private Campaign campaign;
    private PlayerBase base;

    @BeforeEach
    void setUp() {
        if (SkillType.lookupHash == null) {
            SkillType.initializeTypes();
        }
        campaign = PartsScenario.create().getCampaign();
        campaign.getCampaignOptions().set(CampaignOption.USE_USEFUL_MEDICS, false);
        base = new PlayerBase(new FixedLocation(campaign.getCurrentSystem()));
        campaign.getCampaignLocationManager().addPlayerBase(base);
    }

    @Test
    void eachDoctorSharesOnlyTheMedicsAtTheirOwnPlace() {
        Person doctorWithTheMainForce = recruit(PersonnelRole.DOCTOR);
        recruit(PersonnelRole.MEDIC);
        Person doctorAtTheBase = atTheBase(recruit(PersonnelRole.DOCTOR));
        atTheBase(recruit(PersonnelRole.MEDIC));
        campaign.getPlayerForce().getHumanResources().setMedicPool(2);

        // The temporary medics stay with the main force, so only its doctor gets them
        assertEquals(3, campaign.getMedicsPerDoctor(doctorWithTheMainForce));
        assertEquals(1, campaign.getMedicsPerDoctor(doctorAtTheBase));
    }

    @Test
    void aDoctorAtABaseWithNoMedicsThereHasNone() {
        recruit(PersonnelRole.DOCTOR);
        recruit(PersonnelRole.MEDIC);
        Person doctorAtTheBase = atTheBase(recruit(PersonnelRole.DOCTOR));

        assertEquals(0, campaign.getMedicsPerDoctor(doctorAtTheBase));
    }

    @Test
    void patientsAtABaseDoNotFillTheMashTheatres() {
        Person doctor = recruit(PersonnelRole.DOCTOR);
        Person patientAtTheBase = atTheBase(recruit(PersonnelRole.MEKWARRIOR));
        patientAtTheBase.setHits(1);
        patientAtTheBase.setDoctorId(doctor.getId(), 1);

        // With no MASH units the theatres hold no one, so only a patient with the main force overflows them
        assertTrue(campaign.getPlayerForce().getMashTheatresWithinCapacity(onContract()));

        Person patientWithTheMainForce = recruit(PersonnelRole.MEKWARRIOR);
        patientWithTheMainForce.setHits(1);
        patientWithTheMainForce.setDoctorId(doctor.getId(), 1);

        assertFalse(campaign.getPlayerForce().getMashTheatresWithinCapacity(onContract()));
    }

    @Test
    void theFieldKitchensOnlyFeedThePeopleWithTheMainForce() {
        Person withTheMainForce = recruit(PersonnelRole.MEKWARRIOR);
        Person atTheBase = atTheBase(recruit(PersonnelRole.MEKWARRIOR));

        assertEquals(1, Fatigue.checkFieldKitchenUsage(List.of(withTheMainForce, atTheBase), false, campaign));
    }

    private Person recruit(PersonnelRole role) {
        Person person = new Person("Test", role.name(), campaign);
        person.setPrimaryRoleDirect(role);
        if (role.isDoctor()) {
            person.addSkill(S_SURGERY, 5, 0);
        }
        campaign.importPerson(person);
        return person;
    }

    private Person atTheBase(Person person) {
        person.setParent(base.getBasePersonnel());
        return person;
    }

    /**
     * @return a stand-in for the campaign that is on a contract and planetside, so the MASH theatres cap the patients
     */
    private Campaign onContract() {
        Campaign onContract = mock(Campaign.class);
        PlayerForce playerForce = campaign.getPlayerForce();
        when(onContract.getPlayerForce()).thenReturn(playerForce);
        when(onContract.getCampaignOptions()).thenReturn(campaign.getCampaignOptions());
        when(onContract.isOnContractAndPlanetside()).thenReturn(true);
        return onContract;
    }
}
