/*
 * Copyright (C) 2022-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.personnel.marriage;

import static mekhq.campaign.enums.DailyReportType.PERSONNEL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import megamek.common.enums.Gender;
import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.MergingSurnameStyle;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.enums.RandomMarriageMethod;
import mekhq.campaign.personnel.familyTree.Genealogy;
import mekhq.campaign.personnel.ranks.RankSystem;
import mekhq.campaign.randomEvents.prisoners.PrisonerStatus;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.PlanetarySystem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Answers;
import org.mockito.Mock;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(value = MockitoExtension.class)
public class AbstractMarriageTest {
    @Mock(answer = Answers.RETURNS_DEEP_STUBS)
    private Campaign mockCampaign;

    @Mock
    private CampaignOptions mockCampaignOptions;

    @Mock
    private AbstractMarriage mockMarriage;

    @BeforeEach
    public void beforeEach() {
        lenient().when(mockCampaign.getCampaignOptions()).thenReturn(mockCampaignOptions);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_PRISONER_MARRIAGES)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_CLAN_PERSONNEL_MARRIAGES)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_PRISONER_MARRIAGES)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_CLAN_PERSONNEL_MARRIAGES)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.RANDOM_MARRIAGE_DICE_SIZE)).thenReturn(0);
        lenient().when(mockCampaignOptions.get(CampaignOption.USE_LOYALTY_MODIFIERS)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.IS_ENABLE_SALVAGE_FLAG_BY_DEFAULT)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.CHECK_MUTUAL_ANCESTORS_DEPTH)).thenReturn(0);
        lenient().when(mockCampaignOptions.get(CampaignOption.TECHS_USE_ADMINISTRATION)).thenReturn(false);
        lenient().when(mockCampaignOptions.get(CampaignOption.RANDOM_NEW_DEPENDENT_MARRIAGE)).thenReturn(0);
    }

    //region Getters/Setters
    @Test
    public void testGettersAndSetters() {
        when(mockCampaignOptions.get(CampaignOption.USE_CLAN_PERSONNEL_MARRIAGES)).thenReturn(false);
        when(mockCampaignOptions.get(CampaignOption.USE_PRISONER_MARRIAGES)).thenReturn(false);
        when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_CLAN_PERSONNEL_MARRIAGES)).thenReturn(false);
        when(mockCampaignOptions.get(CampaignOption.USE_RANDOM_PRISONER_MARRIAGES)).thenReturn(false);

        final AbstractMarriage disabledMarriage = new DisabledRandomMarriage(mockCampaignOptions);

        assertEquals(RandomMarriageMethod.NONE, disabledMarriage.getMethod());
        assertFalse(disabledMarriage.isUseClanPersonnelMarriages());
        assertFalse(disabledMarriage.isUsePrisonerMarriages());
        assertFalse(disabledMarriage.isUseRandomClanPersonnelMarriages());
        assertFalse(disabledMarriage.isUseRandomPrisonerMarriages());
    }
    //endregion Getters/Setters

    @Test
    public void testNotMarriageable() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);

        when(person.isMarriageable()).thenReturn(false);

        // Act
        String result = marriage.canMarry(date, person, false);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testAlreadyMarried() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(true);

        // Act
        String result = marriage.canMarry(date, person, false);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testInactiveStatus() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.STUDENT);

        // Act
        String result = marriage.canMarry(date, person, false);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testDeployed() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(true);

        // Act
        String result = marriage.canMarry(date, person, false);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testUnderage() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(false);
        when(person.isChild(date, true)).thenReturn(true);

        // Act
        String result = marriage.canMarry(date, person, false);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testClanPersonnelMarriageDisabled() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);
        marriage.setUseClanPersonnelMarriages(false);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(false);
        when(person.isChild(date, true)).thenReturn(false);
        when(person.isClanPersonnel()).thenReturn(true);

        // Act
        String result = marriage.canMarry(date, person, false);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testPrisonerMarriageDisabled() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);
        marriage.setUsePrisonerMarriages(false);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(false);
        when(person.isChild(date, true)).thenReturn(false);
        when(person.isClanPersonnel()).thenReturn(false);
        when(person.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER);

        // Act
        String result = marriage.canMarry(date, person, false);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testPrisonerMarriageDisabledBondsman() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);
        marriage.setUsePrisonerMarriages(false);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(false);
        when(person.isChild(date, true)).thenReturn(false);
        when(person.isClanPersonnel()).thenReturn(false);
        when(person.getPrisonerStatus()).thenReturn(PrisonerStatus.BONDSMAN);

        // Act
        String result = marriage.canMarry(date, person, false);

        // Assert
        assertNull(result);
    }

    @Test
    public void testRandomClanMarriageDisabled() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);
        marriage.setUseClanPersonnelMarriages(true);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(false);
        when(person.isChild(date, true)).thenReturn(false);
        when(person.isClanPersonnel()).thenReturn(true);
        when(person.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);

        // Act
        String result = marriage.canMarry(date, person, true);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testRandomPrisonerMarriageDisabled() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);
        marriage.setUsePrisonerMarriages(true);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(false);
        when(person.isChild(date, true)).thenReturn(false);
        when(person.isClanPersonnel()).thenReturn(false);
        when(person.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER);

        // Act
        String result = marriage.canMarry(date, person, true);

        // Assert
        assertNotNull(result);
    }

    @Test
    public void testRandomPrisonerMarriageDisabledBondsman() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);
        marriage.setUsePrisonerMarriages(true);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(false);
        when(person.isChild(date, true)).thenReturn(false);
        when(person.isClanPersonnel()).thenReturn(false);
        when(person.getPrisonerStatus()).thenReturn(PrisonerStatus.BONDSMAN);

        // Act
        String result = marriage.canMarry(date, person, true);

        // Assert
        assertNull(result);
    }

    @Test
    public void testNoBlockers() {
        // Arrange
        AbstractMarriage marriage = new RandomMarriage(mockCampaignOptions);
        marriage.setUseClanPersonnelMarriages(true);
        marriage.setUseRandomClanPersonnelMarriages(true);
        marriage.setUsePrisonerMarriages(true);
        marriage.setUseRandomPrisonerMarriages(true);

        Person person = mock(Person.class);
        LocalDate date = LocalDate.of(3025, 1, 1);
        Genealogy genealogy = mock(Genealogy.class);

        when(person.isMarriageable()).thenReturn(true);
        when(person.getGenealogy()).thenReturn(genealogy);
        when(genealogy.hasSpouse()).thenReturn(false);
        when(person.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(person.isDeployed()).thenReturn(false);
        when(person.isChild(date, true)).thenReturn(false);

        // Act
        String result = marriage.canMarry(date, person, true);

        // Assert
        assertNull(result);
    }


    @Test
    public void testSafeSpouse() {
        doCallRealMethod().when(mockMarriage).safeSpouse(any(), any(), any(), any(), anyBoolean());

        final Genealogy mockGenealogy = mock(Genealogy.class);

        final Person mockPerson = mock(Person.class);
        when(mockPerson.getGenealogy()).thenReturn(mockGenealogy);

        final Person mockSpouse = mock(Person.class);

        // Can't marry yourself
        assertFalse(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockPerson, false));

        // Need to be able to marry
        when(mockMarriage.canMarry(any(), any(), anyBoolean())).thenReturn("Married");
        assertFalse(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, false));

        // Can't be closely related
        when(mockMarriage.canMarry(any(), any(), anyBoolean())).thenReturn(null);
        when(mockGenealogy.checkMutualAncestors(any(), anyInt())).thenReturn(true);
        assertFalse(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, false));

        when(mockGenealogy.checkMutualAncestors(any(), anyInt())).thenReturn(false);

        // Random Marriages require both to be current prisoners or both to not be current prisoners
        // Free - Free
        when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        when(mockSpouse.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        assertTrue(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, true));

        // Prisoner - Free
        when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER);
        when(mockSpouse.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        assertFalse(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, true));

        // Free - Prisoner
        when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        when(mockSpouse.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER);
        assertFalse(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, true));

        // Prisoner - Prisoner
        when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER);
        when(mockSpouse.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER_DEFECTOR);
        assertTrue(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, true));

        // Otherwise, you can manually marry a prisoner to anyone, but a free person can't manually
        // marry a prisoner
        // Free - Free
        when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        when(mockSpouse.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        assertTrue(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, false));

        // Free - Prisoner
        when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        when(mockSpouse.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER);
        assertFalse(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, false));

        // Prisoner - Free
        when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER);
        when(mockSpouse.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        assertTrue(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, false));

        // Prisoner - Prisoner
        when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER_DEFECTOR);
        when(mockSpouse.getPrisonerStatus()).thenReturn(PrisonerStatus.PRISONER);
        assertTrue(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, mockSpouse, false));
    }

    @Test
    public void testMarry() {
        doCallRealMethod().when(mockMarriage).marry(any(), any(), any(), any(), any(), anyBoolean());
        Faction campaignFaction = mock(Faction.class);
        when(mockCampaign.getPlayerForce().getFaction()).thenReturn(campaignFaction);
        when(campaignFaction.getShortName()).thenReturn("MERC");

        when(mockCampaign.getPlayerForce().getRankSystem()).thenReturn(mock(RankSystem.class));
        doNothing().when(mockCampaign).addReport(eq(PERSONNEL), any());

        final Person origin = new Person("Origin", "Origin", mockCampaign);
        origin.setJoinedCampaign(LocalDate.ofYearDay(3025, 1));

        final Person spouse = new Person("Spouse", "Spouse", mockCampaign);
        spouse.setJoinedCampaign(LocalDate.ofYearDay(3025, 1));

        final MergingSurnameStyle mockMergingSurnameStyle = mock(MergingSurnameStyle.class);
        doNothing().when(mockMergingSurnameStyle).apply(any(), any(), any(), any());

        mockMarriage.marry(mockCampaign, LocalDate.ofYearDay(3025, 1), origin, null, mockMergingSurnameStyle, false);
        assertNull(origin.getMaidenName());
        assertFalse(origin.getGenealogy().hasSpouse());

        mockMarriage.marry(mockCampaign, LocalDate.ofYearDay(3025, 1), origin, spouse, mockMergingSurnameStyle, false);
        assertEquals("Origin", origin.getMaidenName());
        assertEquals("Spouse", spouse.getMaidenName());
        assertEquals(origin, spouse.getGenealogy().getSpouse());
        assertEquals(spouse, origin.getGenealogy().getSpouse());
        verify(mockMergingSurnameStyle, times(1)).apply(any(), any(), any(), any());
    }

    @Test
    public void testSafeSpouse_randomMarriageNeedsTheSamePlace() {
        doCallRealMethod().when(mockMarriage).safeSpouse(any(), any(), any(), any(), anyBoolean());
        when(mockMarriage.canMarry(any(), any(), anyBoolean())).thenReturn(null);

        final Genealogy mockGenealogy = mock(Genealogy.class);
        when(mockGenealogy.checkMutualAncestors(any(), anyInt())).thenReturn(false);
        final Person mockPerson = mock(Person.class);
        when(mockPerson.getGenealogy()).thenReturn(mockGenealogy);
        lenient().when(mockPerson.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        final Person spouseAtABase = mock(Person.class);
        lenient().when(spouseAtABase.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        PlayerBase base = new PlayerBase(new FixedLocation(mock(PlanetarySystem.class)));
        when(spouseAtABase.getLocationNode()).thenReturn(base.getBasePersonnel().getLocationNode());

        assertFalse(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, spouseAtABase,
              true));
        // A manual marriage can still bring them together
        assertTrue(mockMarriage.safeSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, spouseAtABase,
              false));
    }

    @Test
    public void testMarry_newSpouseJoinsTheirPartnerAtABase() {
        doCallRealMethod().when(mockMarriage).marry(any(), any(), any(), any(), any(), anyBoolean());
        Faction campaignFaction = mock(Faction.class);
        lenient().when(mockCampaign.getPlayerForce().getFaction()).thenReturn(campaignFaction);
        lenient().when(campaignFaction.getShortName()).thenReturn("MERC");
        lenient().when(mockCampaign.getPlayerForce().getRankSystem()).thenReturn(mock(RankSystem.class));

        final Person origin = new Person("Origin", "Origin", mockCampaign);
        origin.setJoinedCampaign(LocalDate.ofYearDay(3025, 1));
        PlayerBase base = new PlayerBase(new FixedLocation(mock(PlanetarySystem.class)));
        origin.setParent(base.getBasePersonnel());

        final Person newSpouse = new Person("Spouse", "Spouse", mockCampaign);

        final MergingSurnameStyle mockMergingSurnameStyle = mock(MergingSurnameStyle.class);
        mockMarriage.marry(mockCampaign, LocalDate.ofYearDay(3025, 1), origin, newSpouse, mockMergingSurnameStyle,
              false);

        assertSame(base, LocationUtils.findEffectivePlace(newSpouse));
    }

    //region New Week
    @Test
    public void testProcessNewWeek() {
        doCallRealMethod().when(mockMarriage).processNewWeek(any(), any(), any());
        doNothing().when(mockMarriage).marryRandomSpouse(any(), any(), any(), anyBoolean(), eq(false));

        final Person mockPerson = mock(Person.class);

        when(mockMarriage.canMarry(any(), any(), anyBoolean())).thenReturn("Married");
        mockMarriage.processNewWeek(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson);
        verify(mockMarriage, times(0)).randomMarriage();
        verify(mockMarriage, times(0)).marryRandomSpouse(any(), any(), any(), anyBoolean(), anyBoolean());

        when(mockMarriage.canMarry(any(), any(), anyBoolean())).thenReturn(null);
        when(mockMarriage.randomMarriage()).thenReturn(true);
        mockMarriage.processNewWeek(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson);
        verify(mockMarriage, times(1)).randomMarriage();
        verify(mockMarriage, times(1)).marryRandomSpouse(any(), any(), any(), anyBoolean(), anyBoolean());
    }


    //region Random Marriage
    @Test
    public void testMarryRandomSpouse_NoPotentialSpouses() {
        doCallRealMethod().when(mockMarriage).marryRandomSpouse(any(), any(), any(), eq(true), eq(true));

        final Person mockPerson = mock(Person.class);
        final List<Person> mockPersonnel = new ArrayList<>();
        when(mockCampaign.getPlayerForce()
                   .getHumanResources()
                   .getActivePersonnel(true, true)).thenReturn(mockPersonnel);

        mockMarriage.marryRandomSpouse(mockCampaign, LocalDate.ofYearDay(3025, 1), mockPerson, true, true);

        // Verify marry was never called since no potential spouses exist
        verify(mockMarriage, never()).marry(any(), any(), any(), any(), any(), anyBoolean());
    }

    @ParameterizedTest(name = "[{index}] origin={0} (men={1}, women={2}) | spouse={3} (men={4}, women={5}) => {6}")
    @MethodSource("allGenderAndPreferenceCombinations")
    void isGenderCompatible_allCombinations(Gender originGender, boolean originPrefersMen, boolean originPrefersWomen,
          Gender spouseGender, boolean spousePrefersMen, boolean spousePrefersWomen, boolean expected) {
        Person origin = mock(Person.class, invocation ->
                                                 answerPerson(invocation,
                                                       originGender,
                                                       originPrefersMen,
                                                       originPrefersWomen));

        Person potentialSpouse = mock(Person.class, invocation ->
                                                          answerPerson(invocation,
                                                                spouseGender,
                                                                spousePrefersMen,
                                                                spousePrefersWomen));

        boolean actual = AbstractMarriage.isGenderCompatible(origin, potentialSpouse);

        assertEquals(expected, actual);
    }

    private static Object answerPerson(InvocationOnMock invocation, Gender gender, boolean prefersMen,
          boolean prefersWomen) throws Throwable {
        return switch (invocation.getMethod().getName()) {
            case "getGender" -> gender;
            case "isPrefersMen" -> prefersMen;
            case "isPrefersWomen" -> prefersWomen;
            default -> Answers.RETURNS_DEFAULTS.answer(invocation);
        };
    }

    static Stream<Arguments> allGenderAndPreferenceCombinations() {
        Stream.Builder<Arguments> args = Stream.builder();

        for (Gender originGender : Gender.values()) {
            for (boolean originPrefersMen : new boolean[] { false, true }) {
                for (boolean originPrefersWomen : new boolean[] { false, true }) {

                    for (Gender spouseGender : Gender.values()) {
                        for (boolean spousePrefersMen : new boolean[] { false, true }) {
                            for (boolean spousePrefersWomen : new boolean[] { false, true }) {

                                boolean expected = likes(originPrefersMen, originPrefersWomen, spouseGender)
                                                         && likes(spousePrefersMen, spousePrefersWomen, originGender);

                                args.add(Arguments.of(
                                      originGender, originPrefersMen, originPrefersWomen,
                                      spouseGender, spousePrefersMen, spousePrefersWomen,
                                      expected
                                ));
                            }
                        }
                    }
                }
            }
        }

        return args.build();
    }

    private static boolean likes(boolean prefersMen, boolean prefersWomen, Gender otherGender) {
        return (prefersMen && otherGender.isMale())
                     || (prefersWomen && otherGender.isFemale());
    }
}
