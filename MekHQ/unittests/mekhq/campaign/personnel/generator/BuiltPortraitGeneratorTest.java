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
package mekhq.campaign.personnel.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import megamek.common.enums.Gender;
import megamek.common.icons.Portrait;
import megamek.common.icons.portrait.BuiltPortraits;
import megamek.common.icons.portrait.PortraitImplantKind;
import megamek.common.icons.portrait.PortraitRecipe;
import megamek.common.icons.portrait.PortraitRole;
import megamek.common.icons.portrait.PortraitSubject;
import megamek.common.options.OptionsConstants;
import mekhq.campaign.Campaign;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Injury;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.FamilialRelationshipType;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.RandomPortraitSource;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.ProstheticType;
import mekhq.campaign.personnel.ranks.Rank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

/** Which people get a face built for them, and what happens to it when their role changes. */
class BuiltPortraitGeneratorTest {
    private static final LocalDate TODAY = LocalDate.of(3050, 1, 1);
    private static final Portrait BUILT = new Portrait(BuiltPortraits.CATEGORY,
          "1_m-one_crew_black_blue_none_none_lighter_pilot_hangar");
    private static final Portrait DRESSED = new Portrait(BuiltPortraits.CATEGORY,
          "1_m-one_crew_black_blue_none_none_lighter_doctor_clinic");
    private static final Portrait PICTURE = new Portrait("Male/MekWarrior/", "MW_M_1.png");

    private MockedStatic<BuiltPortraits> builtPortraits;
    private MockedStatic<RandomPortraitGenerator> installedPortraits;
    private Campaign campaign;
    private CampaignOptions options;
    private ForceHumanResources humanResources;

    @BeforeEach
    void setUp() {
        builtPortraits = mockStatic(BuiltPortraits.class, CALLS_REAL_METHODS);
        builtPortraits.when(BuiltPortraits::isAvailable).thenReturn(true);
        builtPortraits.when(() -> BuiltPortraits.createRandom(any())).thenReturn(BUILT);
        builtPortraits.when(() -> BuiltPortraits.dressForRole(BUILT, PortraitRole.DOCTOR)).thenReturn(DRESSED);
        builtPortraits.clearInvocations();
        installedPortraits = mockStatic(RandomPortraitGenerator.class);
        installedPortraits.when(() -> RandomPortraitGenerator.generate(any(), any(), anyBoolean(), anyBoolean()))
              .thenReturn(PICTURE);
        options = new CampaignOptions();
        campaign = mock(Campaign.class);
        when(campaign.getCampaignOptions()).thenReturn(options);
        when(campaign.getLocalDate()).thenReturn(TODAY);
        humanResources = new ForceHumanResources();
    }

    @AfterEach
    void tearDown() {
        installedPortraits.close();
        builtPortraits.close();
    }

    private static Person personAged(int age) {
        Person person = new Person("First", "Last", null, "MERC");
        person.setGender(Gender.FEMALE);
        person.setDateOfBirth(TODAY.minusYears(age));
        person.setPrimaryRoleDirect(PersonnelRole.DOCTOR);
        return person;
    }

    private static Rank rank(boolean isOfficer) {
        Rank rank = mock(Rank.class);
        when(rank.isOfficer()).thenReturn(isOfficer);
        return rank;
    }

    @Test
    void faceSuitsGenderAgeAndRole() {
        assertSame(BUILT, BuiltPortraitGenerator.generate(personAged(45), options, TODAY, "FS"));

        ArgumentCaptor<PortraitSubject> subject = ArgumentCaptor.forClass(PortraitSubject.class);
        builtPortraits.verify(() -> BuiltPortraits.createRandom(subject.capture()));
        assertTrue(subject.getValue().isFemale());
        assertEquals(45, subject.getValue().age());
        assertEquals(PortraitRole.DOCTOR, subject.getValue().role());
    }

    @Test
    void faceFollowsTheRealAgeAndStaysTheSamePerson() {
        Person person = personAged(47);
        person.setPortrait(BUILT);
        assertTrue(BuiltPortraitGenerator.changeAgeToMatch(person, options, TODAY));
        assertEquals(BUILT.getFilename() + "_none_47", person.getPortrait().getFilename());
        assertFalse(BuiltPortraitGenerator.changeAgeToMatch(person, options, TODAY));

        assertTrue(BuiltPortraitGenerator.changeAgeToMatch(person, options, TODAY.plusYears(1)));
        assertEquals(BUILT.getFilename() + "_none_48", person.getPortrait().getFilename());
    }

    @Test
    void picturesChildrenAndCampaignsWithoutAgingStayAsTheyAre() {
        Person withPicture = personAged(47);
        withPicture.setPortrait(PICTURE);
        assertFalse(BuiltPortraitGenerator.changeAgeToMatch(withPicture, options, TODAY));
        assertEquals(PICTURE, withPicture.getPortrait());

        Person child = personAged(15);
        child.setPortrait(BUILT);
        assertFalse(BuiltPortraitGenerator.changeAgeToMatch(child, options, TODAY));

        options.set(CampaignOption.AGE_BUILT_PORTRAITS, false);
        Person person = personAged(47);
        person.setPortrait(BUILT);
        assertFalse(BuiltPortraitGenerator.changeAgeToMatch(person, options, TODAY));
        assertEquals(BUILT, person.getPortrait());
    }

    @Test
    void childrenGetNoBuiltFace() {
        assertNull(BuiltPortraitGenerator.generate(personAged(15), options, TODAY, "FS"));
        assertNotNull(BuiltPortraitGenerator.generate(personAged(16), options, TODAY, "FS"));
    }

    @Test
    void noBuiltFaceCanBePickedForAGroupWithAChildInIt() {
        Person adult = personAged(40);
        Person justSixteen = personAged(16);
        Person child = personAged(15);
        assertTrue(BuiltPortraitGenerator.canAllHaveBuiltFace(List.of(adult, justSixteen), TODAY));
        assertFalse(BuiltPortraitGenerator.canAllHaveBuiltFace(List.of(child), TODAY));
        assertFalse(BuiltPortraitGenerator.canAllHaveBuiltFace(List.of(adult, child), TODAY));
    }

    @Test
    void everyMilitaryRoleHasItsOwnClothes() {
        Person person = personAged(30);
        Set<PortraitRole> found = EnumSet.noneOf(PortraitRole.class);
        for (PersonnelRole role : PersonnelRole.values()) {
            person.setPrimaryRoleDirect(role);
            PortraitRole portraitRole = BuiltPortraitGenerator.getPortraitRole(person);
            found.add(portraitRole);
            assertEquals(role.isCivilian(), portraitRole == PortraitRole.CIVILIAN, role::name);
        }
        person.setPrimaryRoleDirect(PersonnelRole.BATTLE_ARMOUR);
        person.setClanPersonnel(true);
        found.add(BuiltPortraitGenerator.getPortraitRole(person));
        assertEquals(EnumSet.allOf(PortraitRole.class), found);
    }

    @Test
    void randomPortraitIsBuiltUnlessInstalledPicturesAreChosen() {
        Person person = personAged(30);
        options.set(CampaignOption.RANDOM_PORTRAIT_SOURCE, RandomPortraitSource.INSTALLED_PICTURES);
        humanResources.assignRandomPortraitFor(campaign, person);
        builtPortraits.verify(() -> BuiltPortraits.createRandom(any()), never());
        assertEquals(PICTURE, person.getPortrait());

        options.set(CampaignOption.RANDOM_PORTRAIT_SOURCE, RandomPortraitSource.BUILT_FACES);
        humanResources.assignRandomPortraitFor(campaign, person);
        assertEquals(BUILT, person.getPortrait());
    }

    @Test
    void roleChangeKeepsTheFaceOnlyWhenTheOptionIsOn() {
        Person person = personAged(30);
        person.setPortrait(BUILT);
        humanResources.updatePortraitOnRoleChange(campaign, person);
        assertEquals(BUILT, person.getPortrait());

        options.set(CampaignOption.ASSIGN_PORTRAIT_ON_ROLE_CHANGE, true);
        humanResources.updatePortraitOnRoleChange(campaign, person);
        assertEquals(DRESSED, person.getPortrait());
    }

    @Test
    void installedPictureIsNeverChangedByARoleChange() {
        options.set(CampaignOption.ASSIGN_PORTRAIT_ON_ROLE_CHANGE, true);
        Person person = personAged(30);
        person.setPortrait(PICTURE);
        humanResources.updatePortraitOnRoleChange(campaign, person);
        assertEquals(PICTURE, person.getPortrait());
        assertFalse(BuiltPortraitGenerator.changeUniformToMatchRole(person));
    }

    @Test
    void someoneWhoTurnsOutToBeAChildGetsAnInstalledPictureInsteadOfAnAdultFace() {
        Person child = personAged(2);
        child.setPortrait(BUILT);
        humanResources.replaceOutdatedBuiltPortrait(campaign, child);
        assertEquals(PICTURE, child.getPortrait());
    }

    @Test
    void anAgeEditThatMakesSomeoneAChildReplacesTheirAdultFace() {
        Person person = personAged(15);
        person.setPortrait(BUILT);
        humanResources.updatePortraitOnAgeEdit(campaign, person);
        assertEquals(PICTURE, person.getPortrait());

        Person adult = personAged(47);
        adult.setPortrait(BUILT);
        humanResources.updatePortraitOnAgeEdit(campaign, adult);
        assertEquals(BUILT.getFilename() + "_none_47", adult.getPortrait().getFilename());
    }

    @Test
    void officersOnlyGetTheirFaceOnceTheyHaveTheirRank() {
        options.set(CampaignOption.RANDOM_PORTRAITS_FOR_OFFICERS_ONLY, true);
        options.setUsePortraitForRole(PersonnelRole.DOCTOR.ordinal(), true);
        Person recruit = spy(personAged(30));
        doReturn(rank(false)).when(recruit).getRank();
        humanResources.assignRandomPortraitOnRankChange(campaign, recruit);
        assertTrue(recruit.getPortrait().hasDefaultFilename());

        doReturn(rank(true)).when(recruit).getRank();
        humanResources.assignRandomPortraitOnRankChange(campaign, recruit);
        assertEquals(BUILT, recruit.getPortrait());
    }

    @Test
    void newRankNeverReplacesAPortrait() {
        options.set(CampaignOption.RANDOM_PORTRAITS_FOR_OFFICERS_ONLY, true);
        options.setUsePortraitForRole(PersonnelRole.DOCTOR.ordinal(), true);
        Person recruit = spy(personAged(30));
        recruit.setPortrait(PICTURE);
        doReturn(rank(true)).when(recruit).getRank();
        humanResources.assignRandomPortraitOnRankChange(campaign, recruit);
        assertEquals(PICTURE, recruit.getPortrait());
    }

    private void expectImplantChange(Portrait expected, Set<PortraitImplantKind> before,
          Set<PortraitImplantKind> after) {
        builtPortraits.when(() -> BuiltPortraits.changeImplants(BUILT, before, after)).thenReturn(expected);
    }

    private static Injury implantIn(Person person, ProstheticType prosthetic) {
        Injury implant = mock(Injury.class);
        when(implant.getType()).thenReturn(prosthetic.getInjuryType());
        when(implant.getSubType()).thenReturn(prosthetic.getInjuryType().getSubType());
        person.addInjury(implant);
        return implant;
    }

    @Test
    void grantedImplantsShowOnlyWhileTheCampaignUsesImplants() {
        Person person = personAged(30);
        assertEquals(Set.of(), BuiltPortraitGenerator.getImplantsToShow(person, options));
        person.getOptions().getOption(OptionsConstants.MD_VDNI).setValue(true);
        options.set(CampaignOption.USE_IMPLANTS, false);
        assertEquals(Set.of(), BuiltPortraitGenerator.getImplantsToShow(person, options));
        options.set(CampaignOption.USE_IMPLANTS, true);
        assertEquals(Set.of(PortraitImplantKind.SOCKETS), BuiltPortraitGenerator.getImplantsToShow(person, options));
        assertEquals(Set.of(PortraitImplantKind.SOCKETS),
              BuiltPortraitGenerator.describe(person, options, TODAY, "FS").implants());
    }

    @Test
    void surgeryShowsAndTakingTheImplantOutHidesItAgain() {
        options.set(CampaignOption.USE_IMPLANTS, false);
        Person person = personAged(30);
        implantIn(person, ProstheticType.BIONIC_EYE);
        assertEquals(Set.of(), BuiltPortraitGenerator.getImplantsToShow(person, options));
        Injury lens = implantIn(person, ProstheticType.CYBERNETIC_EYE_LASER);
        Set<PortraitImplantKind> eye = Set.of(PortraitImplantKind.EYE);
        assertEquals(eye, BuiltPortraitGenerator.getImplantsToShow(person, options));
        person.removeInjury(lens, TODAY);

        expectImplantChange(DRESSED, Set.of(), eye);
        expectImplantChange(DRESSED, eye, Set.of());
        person.setPortrait(BUILT);
        lens = implantIn(person, ProstheticType.CYBERNETIC_EYE_LASER);
        assertEquals(DRESSED, person.getPortrait());

        person.setPortrait(BUILT);
        person.removeInjury(lens, TODAY);
        assertEquals(DRESSED, person.getPortrait());
        assertEquals(Set.of(), BuiltPortraitGenerator.getImplantsToShow(person, options));
    }

    @Test
    void switchingImplantsOffOrOnUpdatesThePortraitsOfThoseWhoWereGivenOne() {
        Set<PortraitImplantKind> sockets = Set.of(PortraitImplantKind.SOCKETS);
        expectImplantChange(DRESSED, sockets, Set.of());
        builtPortraits.when(() -> BuiltPortraits.changeImplants(DRESSED, Set.of(), sockets)).thenReturn(BUILT);
        Person withSockets = personAged(30);
        withSockets.getOptions().getOption(OptionsConstants.MD_VDNI).setValue(true);
        withSockets.setPortrait(BUILT);
        Person withPicture = personAged(30);
        withPicture.getOptions().getOption(OptionsConstants.MD_VDNI).setValue(true);
        withPicture.setPortrait(PICTURE);
        Person withoutImplants = personAged(30);
        withoutImplants.setPortrait(BUILT);
        ForceHumanResources staff = spy(humanResources);
        doReturn(List.of(withSockets, withPicture, withoutImplants)).when(staff).getPersonnel();
        doNothing().when(staff).personUpdated(any(), any());

        options.set(CampaignOption.USE_IMPLANTS, false);
        staff.updatePortraitsOnImplantOption(campaign, false);
        assertEquals(BUILT, withSockets.getPortrait());

        staff.updatePortraitsOnImplantOption(campaign, true);
        assertEquals(DRESSED, withSockets.getPortrait());
        assertEquals(PICTURE, withPicture.getPortrait());
        assertEquals(BUILT, withoutImplants.getPortrait());

        options.set(CampaignOption.USE_IMPLANTS, true);
        staff.updatePortraitsOnImplantOption(campaign, false);
        assertEquals(BUILT, withSockets.getPortrait());
        verify(staff, times(2)).personUpdated(campaign, withSockets);
        verify(staff, never()).personUpdated(campaign, withPicture);
        verify(staff, never()).personUpdated(campaign, withoutImplants);
    }

    @Test
    void someoneElsesPortraitShowsThePersonsOwnImplants() {
        options.set(CampaignOption.USE_IMPLANTS, true);
        Set<PortraitImplantKind> sockets = Set.of(PortraitImplantKind.SOCKETS);
        Person withSockets = personAged(30);
        withSockets.getOptions().getOption(OptionsConstants.MD_VDNI).setValue(true);
        Person withoutImplants = personAged(30);

        withoutImplants.setPortrait(BUILT);
        expectImplantChange(DRESSED, sockets, Set.of());
        assertTrue(BuiltPortraitGenerator.fitImplantsFrom(withoutImplants, withSockets, options));
        assertEquals(DRESSED, withoutImplants.getPortrait());

        withSockets.setPortrait(BUILT);
        expectImplantChange(DRESSED, Set.of(), sockets);
        assertTrue(BuiltPortraitGenerator.fitImplantsFrom(withSockets, withoutImplants, options));
        assertEquals(DRESSED, withSockets.getPortrait());

        // the player may have hidden their own sockets
        withSockets.setPortrait(BUILT);
        assertFalse(BuiltPortraitGenerator.fitImplantsFrom(withSockets, withSockets, options));
        assertEquals(BUILT, withSockets.getPortrait());
    }

    @Test
    void switchingAgingOnUpdatesEveryonesPortraitAtOnce() {
        Person person = personAged(47);
        person.setPortrait(BUILT);
        Person withPicture = personAged(47);
        withPicture.setPortrait(PICTURE);
        ForceHumanResources staff = spy(humanResources);
        doReturn(List.of(person, withPicture)).when(staff).getPersonnel();
        doNothing().when(staff).personUpdated(any(), any());

        options.set(CampaignOption.AGE_BUILT_PORTRAITS, false);
        staff.updatePortraitsOnAgeOption(campaign, true);
        assertEquals(BUILT, person.getPortrait());

        options.set(CampaignOption.AGE_BUILT_PORTRAITS, true);
        staff.updatePortraitsOnAgeOption(campaign, false);
        assertEquals(BUILT.getFilename() + "_none_47", person.getPortrait().getFilename());
        assertEquals(PICTURE, withPicture.getPortrait());
        verify(staff, times(1)).personUpdated(campaign, person);
        verify(staff, never()).personUpdated(campaign, withPicture);
    }

    private static PortraitRecipe recipeOf(Portrait portrait) {
        return BuiltPortraits.getRecipe(portrait.getCategory(), portrait.getFilename());
    }

    @Test
    void childrenTakeAfterTheParentsWhoHaveABuiltFace() {
        Person child = personAged(16);
        Person mother = personAged(45);
        mother.setPortrait(BUILT);
        Person father = personAged(45);
        father.setPortrait(PICTURE);
        assertEquals(List.of(), BuiltPortraitGenerator.describe(child, options, TODAY, "FS").parents());
        child.getGenealogy().addFamilyMember(FamilialRelationshipType.PARENT, mother);
        child.getGenealogy().addFamilyMember(FamilialRelationshipType.PARENT, father);
        assertEquals(List.of(recipeOf(BUILT)),
              BuiltPortraitGenerator.describe(child, options, TODAY, "FS").parents());

        child.getExtraData().set(BuiltPortraitGenerator.ADOPTED, true);
        assertEquals(List.of(), BuiltPortraitGenerator.describe(child, options, TODAY, "FS").parents());
    }

    @Test
    void grownChildrenTakeAfterParentsTheyAreNotLinkedToYet() {
        Person child = personAged(20);
        child.setPortrait(DRESSED);
        Person mother = personAged(45);
        mother.setPortrait(BUILT);
        humanResources.replaceOutdatedBuiltPortrait(campaign, child, Arrays.asList(mother, null));
        ArgumentCaptor<PortraitSubject> subject = ArgumentCaptor.forClass(PortraitSubject.class);
        builtPortraits.verify(() -> BuiltPortraits.createRandom(subject.capture()));
        assertEquals(List.of(recipeOf(BUILT)), subject.getValue().parents());
        assertEquals(BUILT, child.getPortrait());

        Person baby = personAged(1);
        baby.setPortrait(BUILT);
        humanResources.replaceOutdatedBuiltPortrait(campaign, baby, List.of(mother));
        assertEquals(PICTURE, baby.getPortrait());
    }

    private static Person relativeWithHead(String head) {
        Person person = personAged(50);
        person.setPortrait(new Portrait(BuiltPortraits.CATEGORY,
              "1_" + head + "_crew_black_blue_none_none_lighter_pilot_hangar"));
        return person;
    }

    private static void marry(Person one, Person other) {
        one.getGenealogy().setSpouse(other);
        other.getGenealogy().setSpouse(one);
    }

    private static void addChild(Person parent, Person child) {
        parent.getGenealogy().addFamilyMember(FamilialRelationshipType.CHILD, child);
        child.getGenealogy().addFamilyMember(FamilialRelationshipType.PARENT, parent);
    }

    @Test
    void nobodySharesAFaceWithTheirInLaws() {
        Person grandmother = relativeWithHead("f-grandmother");
        Person husband = relativeWithHead("m-husband");
        Person sisterInLaw = relativeWithHead("f-sister-in-law");
        Person niece = relativeWithHead("f-niece");
        addChild(grandmother, husband);
        addChild(grandmother, sisterInLaw);
        addChild(sisterInLaw, niece);
        Person wife = personAged(30);
        Set<String> family = Set.of("f-grandmother", "m-husband", "f-sister-in-law");

        // just before the wedding, when she is not in the family tree yet
        assertNotNull(BuiltPortraitGenerator.generateSpouse(wife, options, TODAY, "FS", husband));
        ArgumentCaptor<PortraitSubject> subject = ArgumentCaptor.forClass(PortraitSubject.class);
        builtPortraits.verify(() -> BuiltPortraits.createRandom(subject.capture()));
        assertEquals(family, subject.getValue().headsInFamily());

        // and after it; the niece is too far away to count
        marry(wife, husband);
        assertEquals(family, BuiltPortraitGenerator.describe(wife, options, TODAY, "FS").headsInFamily());
    }

    @Test
    void someoneWithoutAFamilyCanGetAnyFace() {
        assertEquals(Set.of(), BuiltPortraitGenerator.describe(personAged(30), options, TODAY, "FS").headsInFamily());
    }
}
