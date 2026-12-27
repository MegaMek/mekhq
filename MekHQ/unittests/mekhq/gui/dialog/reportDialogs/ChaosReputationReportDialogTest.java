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
package mekhq.gui.dialog.reportDialogs;

import static mekhq.campaign.personnel.skills.SkillType.EXP_ELITE;
import static mekhq.campaign.personnel.skills.SkillType.EXP_HEROIC;
import static mekhq.campaign.personnel.skills.SkillType.EXP_LEGENDARY;
import static mekhq.campaign.personnel.skills.SkillType.EXP_NONE;
import static mekhq.campaign.personnel.skills.SkillType.EXP_REGULAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import megamek.common.enums.SkillLevel;
import mekhq.campaign.Campaign;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.reputation.chaosReputation.ChaosReputation;
import mekhq.gui.dialog.reportDialogs.ChaosReputationReportDialog.Breakdown;
import mekhq.gui.dialog.reportDialogs.ChaosReputationReportDialog.DistributionRow;
import org.junit.jupiter.api.Test;

class ChaosReputationReportDialogTest {
    private static final LocalDate DATE = LocalDate.of(3151, 1, 1);
    private final CampaignOptions options = new CampaignOptions();
    private final PlayerForce force = mock(PlayerForce.class);

    private Person employee(PersonnelRole role, int level, int reputation) {
        Person person = mock(Person.class);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isEmployed()).thenReturn(true);
        when(person.getOptions()).thenReturn(mock(PersonnelOptions.class));
        when(person.getPrimaryRole()).thenReturn(role);
        when(person.getSecondaryRole()).thenReturn(PersonnelRole.NONE);
        when(person.isCivilian()).thenCallRealMethod();
        when(person.getExperienceLevel(options, false, DATE, false, true)).thenReturn(level);
        when(person.getAdjustedReputation(false, false, DATE, false)).thenReturn(reputation);
        return person;
    }

    private Breakdown report(Person... personnel) {
        Campaign campaign = mock(Campaign.class);
        when(campaign.getLocalDate()).thenReturn(DATE);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(campaign.getPlayerForce()).thenReturn(force);
        when(force.getHumanResources()).thenReturn(mock(ForceHumanResources.class));
        when(force.getFinances()).thenReturn(mock(Finances.class));
        when(force.allPersonnel()).thenReturn(List.of(personnel));

        ChaosReputation.processChaosCampaignReputationChanges(options, force, DATE);
        Breakdown report = Breakdown.of(campaign);
        assertEquals(ChaosReputation.getAverageSkillLevel(options, false, DATE, force.allPersonnel()),
              report.averageSkillLevel());
        if (options.get(CampaignOption.CAMPAIGN_LEVEL_CHAOS_REPUTATION)) {
            verify(force, never()).setChaosCampaignReputation(anyInt());
            assertEquals(ChaosReputation.getEffectiveCampaignLevelReputation(force, options, DATE), report.total());
        } else {
            verify(force).setChaosCampaignReputation(report.total());
        }
        return report;
    }

    @Test
    void personnelReputationIncludesSupportButNotCiviliansOrChildren() {
        Person technician = employee(PersonnelRole.MEK_TECH, EXP_HEROIC, 7);
        when(technician.getOptions().booleanOption(PersonnelOptions.BIG_PERSONALITY)).thenReturn(true);
        Person pilot = employee(PersonnelRole.MEKWARRIOR, EXP_REGULAR, 1);
        when(pilot.getSecondaryRole()).thenReturn(PersonnelRole.MEK_TECH);
        when(pilot.getExperienceLevel(options, false, DATE, true, true)).thenReturn(EXP_HEROIC);
        Person child = employee(PersonnelRole.SOLDIER, EXP_ELITE, 20);
        when(child.isChild(DATE, false)).thenReturn(true);
        Person dependent = employee(PersonnelRole.DEPENDENT, EXP_NONE, 20);

        Breakdown report = report(technician, pilot, child, dependent);

        assertEquals(3, report.personnelCount());
        assertEquals(5, report.base());
        assertEquals(List.of(2, 1), report.reputationRows().stream().map(DistributionRow::count).toList());
        assertEquals(2, report.roleCount());
        assertEquals(EXP_REGULAR + EXP_ELITE, report.totalExperience());
        assertEquals(SkillLevel.VETERAN, report.averageSkillLevel());
    }

    @Test
    void campaignReputationKeepsStoredBaseAndCountsEachExperienceContributorOnceBeforeWeighting() {
        options.set(CampaignOption.CAMPAIGN_LEVEL_CHAOS_REPUTATION, true);
        options.set(CampaignOption.MANUAL_UNIT_RATING_MODIFIER, 1);
        when(force.getChaosCampaignReputation()).thenReturn(7);
        Person dual = employee(PersonnelRole.MEKWARRIOR, EXP_ELITE, 1);
        when(dual.getOptions().booleanOption(PersonnelOptions.BIG_PERSONALITY)).thenReturn(true);
        when(dual.getSecondaryRole()).thenReturn(PersonnelRole.SOLDIER);
        when(dual.getExperienceLevel(options, false, DATE, true, true)).thenReturn(EXP_REGULAR);
        Person technician = employee(PersonnelRole.MEK_TECH, EXP_HEROIC, 2);
        when(technician.getSecondaryRole()).thenReturn(PersonnelRole.MEKWARRIOR);
        when(technician.getExperienceLevel(options, false, DATE, true, true)).thenReturn(EXP_REGULAR);

        Breakdown report = report(dual, technician, employee(PersonnelRole.MEK_TECH, EXP_HEROIC, 2),
              employee(PersonnelRole.SOLDIER, EXP_NONE, 3));

        assertEquals(7, report.base());
        assertEquals(8, report.total());
        assertTrue(report.reputationRows().isEmpty());
        assertEquals(3, report.personnelCount());
        assertEquals(5, report.roleCount());
        assertEquals(List.of(2, 3), report.experienceRows().stream().map(DistributionRow::count).toList());
        assertEquals(2 * EXP_ELITE + 3 * EXP_REGULAR, report.totalExperience());
        assertEquals(SkillLevel.VETERAN, report.averageSkillLevel());
    }

    @Test
    void nonEmptyRosterCanHaveNoContributors() {
        Person campFollower = employee(PersonnelRole.MEKWARRIOR, EXP_LEGENDARY, 10);
        when(campFollower.getStatus()).thenReturn(PersonnelStatus.CAMP_FOLLOWER);
        when(campFollower.isEmployed()).thenReturn(false);
        Person unrecorded = employee(PersonnelRole.SOLDIER, EXP_ELITE, 10);
        when(unrecorded.getOptions().booleanOption(PersonnelOptions.REDACTED)).thenReturn(true);

        Breakdown report = report(campFollower, unrecorded, employee(PersonnelRole.DEPENDENT, EXP_NONE, 10));

        assertEquals(0, report.base());
        assertEquals(0, report.personnelCount());
        assertEquals(0, report.roleCount());
        assertTrue(report.reputationRows().isEmpty());
        assertTrue(report.experienceRows().isEmpty());
        assertEquals(SkillLevel.NONE, report.averageSkillLevel());
    }
}
