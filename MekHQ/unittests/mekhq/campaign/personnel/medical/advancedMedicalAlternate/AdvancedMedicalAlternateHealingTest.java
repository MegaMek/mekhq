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
package mekhq.campaign.personnel.medical.advancedMedicalAlternate;

import static mekhq.campaign.personnel.PersonnelOptions.ATOW_FIT;
import static mekhq.campaign.personnel.PersonnelOptions.ATOW_TOUGHNESS;
import static mekhq.campaign.personnel.PersonnelOptions.EDGE_MEDICAL;
import static mekhq.campaign.personnel.PersonnelOptions.UNOFFICIAL_HOLISTIC_CARE;
import static mekhq.campaign.personnel.PersonnelOptions.UNOFFICIAL_HYPOCHONDRIAC;
import static mekhq.campaign.personnel.PersonnelOptions.UNOFFICIAL_PATHOLOGIC_INSIGHT;
import static mekhq.campaign.personnel.PersonnelOptions.UNOFFICIAL_PROTHESIS_TECHNICIAN;
import static mekhq.campaign.personnel.PersonnelOptions.UNOFFICIAL_TRAUMA_SURGEON;
import static mekhq.campaign.personnel.medical.BodyLocation.GENERIC;
import static mekhq.campaign.personnel.medical.BodyLocation.LEFT_HAND;
import static mekhq.campaign.personnel.medical.BodyLocation.RIBS;
import static mekhq.campaign.personnel.medical.BodyLocation.RIGHT_FOREARM;
import static mekhq.campaign.personnel.medical.BodyLocation.RIGHT_HAND;
import static mekhq.campaign.personnel.medical.MedicalController.ACADEMY_MEDICAL_CARE_TARGET_NUMBER;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.InjurySubType.DISEASE_GENERIC;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.InjurySubType.NORMAL;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.InjurySubType.PROSTHETIC_GENERIC;
import static mekhq.campaign.personnel.skills.SkillType.S_SURGERY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.RETURNS_SELF;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import megamek.common.TargetRollModifier;
import megamek.common.compute.Compute;
import megamek.common.enums.Gender;
import megamek.common.rolls.TargetRoll;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.enums.DailyReportType;
import mekhq.campaign.log.MedicalLogger;
import mekhq.campaign.log.PatientLogger;
import mekhq.campaign.personnel.Injury;
import mekhq.campaign.personnel.InjuryType;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.medical.BodyLocation;
import mekhq.campaign.personnel.medical.advancedMedical.InjuryUtil;
import mekhq.campaign.personnel.skills.ActionCheckResult;
import mekhq.campaign.personnel.skills.ActionCheckRoll;
import mekhq.campaign.personnel.skills.AttributeCheck;
import mekhq.campaign.personnel.skills.SkillCheck;
import mekhq.campaign.personnel.skills.enums.SkillAttribute;
import mekhq.campaign.personnel.turnoverAndRetention.Fatigue;
import mekhq.campaign.randomEvents.prisoners.PrisonerStatus;
import mekhq.utilities.MHQInternationalization;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

class AdvancedMedicalAlternateHealingTest {
    private static final LocalDate MONDAY = LocalDate.of(2026, 6, 22);
    private static final LocalDate TUESDAY = LocalDate.of(2026, 6, 23);

    @Test
    @DisplayName("getSPAModifiers returns one modifier for each enabled healing SPA")
    void getSPAModifiers_returnsEnabledSPAModifiers() {
        Person patient = mock(Person.class);
        PersonnelOptions options = mock(PersonnelOptions.class);
        when(patient.getOptions()).thenReturn(options);
        when(options.booleanOption(ATOW_FIT)).thenReturn(true);
        when(options.booleanOption(ATOW_TOUGHNESS)).thenReturn(true);

        List<TargetRollModifier> modifiers = AdvancedMedicalAlternateHealing.getSPAModifiers(patient);

        assertEquals(2, modifiers.size());
        assertEquals(-1, modifiers.get(0).value());
        assertEquals("Fit SPA", modifiers.get(0).getDesc());
        assertEquals(-1, modifiers.get(1).value());
        assertEquals("Toughness SPA", modifiers.get(1).getDesc());
    }

    @Test
    @DisplayName("HealingSPAOptions.from reads doctor and patient flags from the correct source")
    void healingSPAOptions_fromReadsDoctorAndPatientOptions() {
        Person doctor = mock(Person.class);
        Person patient = mock(Person.class);
        PersonnelOptions doctorOptions = mock(PersonnelOptions.class);
        PersonnelOptions patientOptions = mock(PersonnelOptions.class);
        when(doctor.getOptions()).thenReturn(doctorOptions);
        when(patient.getOptions()).thenReturn(patientOptions);

        when(doctorOptions.booleanOption(EDGE_MEDICAL)).thenReturn(true);
        when(doctorOptions.booleanOption(UNOFFICIAL_HOLISTIC_CARE)).thenReturn(true);
        when(doctorOptions.booleanOption(UNOFFICIAL_TRAUMA_SURGEON)).thenReturn(false);
        when(doctorOptions.booleanOption(UNOFFICIAL_PROTHESIS_TECHNICIAN)).thenReturn(true);
        when(doctorOptions.booleanOption(UNOFFICIAL_PATHOLOGIC_INSIGHT)).thenReturn(false);
        when(patientOptions.booleanOption(UNOFFICIAL_HYPOCHONDRIAC)).thenReturn(true);

        Object options = invokeHealingSPAOptionsFrom(doctor, patient);

        assertTrue(invokeBooleanRecordAccessor(options, "hasMedicalEdge"));
        assertTrue(invokeBooleanRecordAccessor(options, "hasHolisticCareSPA"));
        assertFalse(invokeBooleanRecordAccessor(options, "hasTraumaSurgeon"));
        assertTrue(invokeBooleanRecordAccessor(options, "hasProthesisTechnician"));
        assertFalse(invokeBooleanRecordAccessor(options, "hasPathologicInsight"));
        assertTrue(invokeBooleanRecordAccessor(options, "hasHypochondriac"));
    }

    @Test
    @DisplayName("getProstheticPenalties records permanent modifications on their primary body location")
    void getProstheticPenalties_collectsPrimaryLocationsOnly() throws Exception {
        Injury prosthetic = mock(Injury.class);
        when(prosthetic.getSubType()).thenReturn(PROSTHETIC_GENERIC);
        when(prosthetic.getLocation()).thenReturn(RIGHT_FOREARM);

        Injury ignored = mock(Injury.class);
        when(ignored.getSubType()).thenReturn(NORMAL);
        when(ignored.getLocation()).thenReturn(GENERIC);

        Injury skipped = mock(Injury.class);
        when(skipped.getSubType()).thenReturn(PROSTHETIC_GENERIC);
        when(skipped.getLocation()).thenReturn(GENERIC);

        Person patient = mock(Person.class);
        when(patient.getPermanentInjuries()).thenReturn(List.of(prosthetic, ignored, skipped));

        Set<BodyLocation> penalties = invokePrivateStatic("getProstheticPenalties",
              new Class<?>[] { Person.class }, patient);

        assertEquals(Set.of(RIGHT_HAND), penalties);
    }

    @Test
    @DisplayName("getProstheticPenalties ignores cloned limbs")
    void getProstheticPenalties_ignoresClonedLimbs() throws Exception {
        Injury clonedHand = mock(Injury.class);
        when(clonedHand.getType()).thenReturn(AlternateInjuries.CLONED_HAND);
        when(clonedHand.getSubType()).thenReturn(PROSTHETIC_GENERIC);
        when(clonedHand.getLocation()).thenReturn(LEFT_HAND);

        Injury prostheticHand = mock(Injury.class);
        when(prostheticHand.getType()).thenReturn(AlternateInjuries.PROSTHETIC_HAND);
        when(prostheticHand.getSubType()).thenReturn(PROSTHETIC_GENERIC);
        when(prostheticHand.getLocation()).thenReturn(RIGHT_HAND);

        Person patient = mock(Person.class);
        when(patient.getPermanentInjuries()).thenReturn(List.of(clonedHand, prostheticHand));

        Set<BodyLocation> penalties = invokePrivateStatic("getProstheticPenalties",
              new Class<?>[] { Person.class }, patient);

        assertEquals(Set.of(RIGHT_HAND), penalties);
    }

    @Test
    @DisplayName("getProstheticPenalties ignores cosmetic surgery and fracture repair")
    void getProstheticPenalties_ignoresCosmeticSurgeryAndFractureRepair() throws Exception {
        Injury cosmeticSurgery = mock(Injury.class);
        when(cosmeticSurgery.getType()).thenReturn(AlternateInjuries.COSMETIC_SURGERY);
        when(cosmeticSurgery.getSubType()).thenReturn(PROSTHETIC_GENERIC);
        when(cosmeticSurgery.getLocation()).thenReturn(LEFT_HAND);

        Injury fractureRepair = mock(Injury.class);
        when(fractureRepair.getType()).thenReturn(AlternateInjuries.FRACTURE_REPAIR);
        when(fractureRepair.getSubType()).thenReturn(PROSTHETIC_GENERIC);
        when(fractureRepair.getLocation()).thenReturn(RIBS);

        Injury prostheticHand = mock(Injury.class);
        when(prostheticHand.getType()).thenReturn(AlternateInjuries.PROSTHETIC_HAND);
        when(prostheticHand.getSubType()).thenReturn(PROSTHETIC_GENERIC);
        when(prostheticHand.getLocation()).thenReturn(RIGHT_HAND);

        Person patient = mock(Person.class);
        when(patient.getPermanentInjuries()).thenReturn(List.of(cosmeticSurgery, fractureRepair, prostheticHand));

        Set<BodyLocation> penalties = invokePrivateStatic("getProstheticPenalties",
              new Class<?>[] { Person.class }, patient);

        assertEquals(Set.of(RIGHT_HAND), penalties);
    }

    @Test
    @DisplayName("getConcurrentInjuryPenalty ignores the injury being treated")
    void getConcurrentInjuryPenalty_ignoresTreatedInjury() {
        Injury injury = mock(Injury.class);
        when(injury.getHits()).thenReturn(1);

        Person singleInjuryPatient = mock(Person.class);
        when(singleInjuryPatient.getTotalInjurySeverity()).thenReturn(1);
        when(singleInjuryPatient.getAdjustedToughness()).thenReturn(0);
        assertEquals(0, AdvancedMedicalAlternateHealing.getConcurrentInjuryPenalty(singleInjuryPatient, injury, 0));

        Person multipleInjuryPatient = mock(Person.class);
        when(multipleInjuryPatient.getTotalInjurySeverity()).thenReturn(4);
        when(multipleInjuryPatient.getAdjustedToughness()).thenReturn(1);
        assertEquals(2, AdvancedMedicalAlternateHealing.getConcurrentInjuryPenalty(multipleInjuryPatient, injury, 0));

        Person toughPatient = mock(Person.class);
        when(toughPatient.getTotalInjurySeverity()).thenReturn(2);
        when(toughPatient.getAdjustedToughness()).thenReturn(3);
        assertEquals(0, AdvancedMedicalAlternateHealing.getConcurrentInjuryPenalty(toughPatient, injury, 0));
    }

    @Test
    @DisplayName("getHealingReport notes whether a roll decides the outcome or only delays recovery")
    void getHealingReport_notesWhatTheRollMeans() {
        ActionCheckResult success = new ActionCheckResult(new ActionCheckRoll(9, List.of(4, 5)), 1, false, "success");
        ActionCheckResult failure = new ActionCheckResult(new ActionCheckRoll(5, List.of(2, 3)), -3, false, "failure");

        try (MockedStatic<MHQInternationalization> i18n = mockStatic(MHQInternationalization.class)) {
            i18n.when(() -> MHQInternationalization.getTextAt(anyString(), anyString()))
                  .thenAnswer(invocation -> invocation.getArgument(1));

            assertEquals(failure.getReport() + " AdvancedMedicalAlternateHealing.check.final",
                  AdvancedMedicalAlternateHealing.getHealingReport(failure, true));
            assertEquals(success.getReport() + " AdvancedMedicalAlternateHealing.check.progress",
                  AdvancedMedicalAlternateHealing.getHealingReport(success, false));
            assertEquals(failure.getReport() + " AdvancedMedicalAlternateHealing.check.delayed",
                  AdvancedMedicalAlternateHealing.getHealingReport(failure, false));
        }
    }

    @Test
    @DisplayName("getConcurrentInjuryPenalty reduces the injury penalty by 1 per MedTech level, to a minimum of 0")
    void getConcurrentInjuryPenalty_reducedByMedTech() {
        Injury injury = mock(Injury.class);
        when(injury.getHits()).thenReturn(1);

        Person patient = mock(Person.class);
        when(patient.getTotalInjurySeverity()).thenReturn(5);
        when(patient.getAdjustedToughness()).thenReturn(1);

        assertEquals(3, AdvancedMedicalAlternateHealing.getConcurrentInjuryPenalty(patient, injury, 0));
        assertEquals(1, AdvancedMedicalAlternateHealing.getConcurrentInjuryPenalty(patient, injury, 2));
        assertEquals(0, AdvancedMedicalAlternateHealing.getConcurrentInjuryPenalty(patient, injury, 5));
        assertEquals(3, AdvancedMedicalAlternateHealing.getConcurrentInjuryPenalty(patient, injury, -2));
    }

    @Test
    @DisplayName("getMiscPenalty applies trauma surgeon, prosthetic, and prosthetic technician modifiers")
    void getMiscPenalty_appliesAllRelevantModifiers() throws Exception {
        Set<BodyLocation> prostheticPenalties = Set.of(RIGHT_HAND);

        int plainPenalty = invokeMiscPenalty(2, prostheticPenalties, 0, false, false);
        int traumaPenalty = invokeMiscPenalty(2, prostheticPenalties, 0, true, false);
        int technicanPenalty = invokeMiscPenalty(0, prostheticPenalties, 0, false, true);

        assertEquals(6, plainPenalty);
        assertEquals(5, traumaPenalty);
        assertEquals(3, technicanPenalty);
    }

    @Test
    @DisplayName("getMiscPenalty reduces the prosthetic penalty by 1 per Tech/Cybernetics level, to a minimum of 0")
    void getMiscPenalty_cyberneticsReducesProstheticPenalty() throws Exception {
        Set<BodyLocation> prostheticPenalties = Set.of(RIGHT_HAND);

        assertEquals(4, invokeMiscPenalty(2, prostheticPenalties, 2, false, false));
        assertEquals(3, invokeMiscPenalty(2, prostheticPenalties, 2, false, true));
        assertEquals(2, invokeMiscPenalty(2, prostheticPenalties, 4, false, false));
        assertEquals(2, invokeMiscPenalty(2, prostheticPenalties, 10, false, true));
    }

    @Test
    @DisplayName("getMiscPenalty ignores Tech/Cybernetics when no prosthetic penalty applies")
    void getMiscPenalty_cyberneticsDoesNotReduceInjuryPenalty() throws Exception {
        assertEquals(2, invokeMiscPenalty(2, Set.of(), 5, false, false));
    }

    private static int invokeMiscPenalty(int injuryPenalty, Set<BodyLocation> prostheticPenalties,
          int cyberneticsLevel, boolean hasTraumaSurgeon, boolean hasProthesisTechnician) throws Exception {
        return invokePrivateStatic("getMiscPenalty",
              new Class<?>[] { int.class, Set.class, BodyLocation.class, int.class, boolean.class, boolean.class },
              injuryPenalty, prostheticPenalties, RIGHT_FOREARM, cyberneticsLevel, hasTraumaSurgeon,
              hasProthesisTechnician);
    }

    @Test
    @DisplayName("processNewDay uses the unassisted healing modifier and processes an injury on Monday")
    void processNewDay_unassistedHealingAddsModifierAndHeals() {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);
        AttributeCheck attributeCheck = mock(AttributeCheck.class);
        ActionCheckRoll actionCheckRoll = new ActionCheckRoll(8, List.of(6, 2));
        ActionCheckResult result = new ActionCheckResult(actionCheckRoll, 3, false, "success");
        PersonnelOptions options = mock(PersonnelOptions.class);

        when(campaign.getLocalDate()).thenReturn(MONDAY);
        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)).thenReturn(false);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_EDGE)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_FATIGUE)).thenReturn(false);
        when(patient.getOptions()).thenReturn(options);
        when(options.booleanOption(ATOW_FIT)).thenReturn(false);
        when(options.booleanOption(ATOW_TOUGHNESS)).thenReturn(false);
        when(patient.getPermanentInjuries()).thenReturn(List.of());
        when(patient.getTotalInjurySeverity()).thenReturn(0);
        when(patient.getAdjustedToughness()).thenReturn(0);
        when(injury.isPermanent()).thenReturn(false);
        when(injury.isDisease()).thenReturn(false);
        when(injury.getSubType()).thenReturn(NORMAL);
        when(injury.getLocation()).thenReturn(GENERIC);
        when(injury.getTime()).thenReturn(0); // Timer already elapsed; ready to resolve
        when(injury.getOriginalTime()).thenReturn(1);
        when(injury.getName()).thenReturn("Broken arm");
        when(patient.checkAttribute(SkillAttribute.BODY)).thenReturn(attributeCheck);
        when(attributeCheck.withMiscModifier(anyInt())).thenReturn(attributeCheck);
        when(attributeCheck.withExternalModifiers(any())).thenReturn(attributeCheck);
        when(attributeCheck.resolve(anyBoolean(), any())).thenReturn(result);

        AtomicBoolean removed = new AtomicBoolean(false);
        doAnswer(invocation -> {
            removed.set(true);
            return null;
        }).when(patient).removeInjury(eq(injury), eq(MONDAY));
        when(patient.getInjuries()).thenAnswer(invocation -> removed.get() ? List.of() : List.of(injury));

        try (MockedStatic<Compute> compute = mockStatic(Compute.class);
              MockedStatic<MHQInternationalization> i18n = mockStatic(MHQInternationalization.class);
              MockedStatic<PatientLogger> patientLogger = mockStatic(PatientLogger.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class)) {
            compute.when(() -> Compute.randomInt(20)).thenReturn(1);
            i18n.when(() -> MHQInternationalization.getTextAt(anyString(), anyString())).thenAnswer(invocation ->
                                                                                                          invocation.getArgument(
                                                                                                                1));

            AdvancedMedicalAlternateHealing.processNewDay(campaign, patient, null);

            ArgumentCaptor<List<TargetRollModifier>> modifiersCaptor = ArgumentCaptor.forClass(List.class);
            verify(attributeCheck).withMiscModifier(0);
            verify(attributeCheck).withExternalModifiers(modifiersCaptor.capture());
            assertEquals(List.of(new TargetRollModifier(-3, "Unassisted Healing")), modifiersCaptor.getValue());
            verify(patient).removeInjury(eq(injury), eq(MONDAY));
            verify(patient).setDoctorId(null, 1);
            verify(patient).changeNTasks(1);
            patientLogger.verify(() ->
                                       PatientLogger.successfullyTreatedOwnInjuryAltAdvancedMedical(patient,
                                             MONDAY,
                                             "Broken arm"));
        }
    }

    @Test
    @DisplayName("processNewDay skips unassisted healing on non-Mondays")
    void processNewDay_unassistedHealingSkipsNonMonday() {
        Campaign campaign = mock(Campaign.class);
        Person patient = mock(Person.class);
        PersonnelOptions options = mock(PersonnelOptions.class);

        when(campaign.getLocalDate()).thenReturn(TUESDAY);
        when(patient.getOptions()).thenReturn(options);
        when(options.booleanOption(ATOW_FIT)).thenReturn(false);
        when(options.booleanOption(ATOW_TOUGHNESS)).thenReturn(false);
        when(patient.getPermanentInjuries()).thenReturn(List.of());
        when(patient.getInjuries()).thenReturn(List.of(mock(Injury.class)));

        AdvancedMedicalAlternateHealing.processNewDay(campaign, patient, null);

        verify(patient, never()).checkSkill(anyString(), any(Campaign.class));
    }

    @Test
    @DisplayName("processNewDay with a doctor applies pathologic insight and assisted healing logs")
    void processNewDay_assistedHealingAppliesPathologicInsight() {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        Person doctor = mock(Person.class);
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);
        Injury permanentMod = mock(Injury.class);
        SkillCheck skillCheck = mock(SkillCheck.class);
        ActionCheckRoll actionCheckRoll = new ActionCheckRoll(10, List.of(6, 4));
        ActionCheckResult result = new ActionCheckResult(actionCheckRoll, 2, false, "success");
        PersonnelOptions doctorOptions = mock(PersonnelOptions.class);
        PersonnelOptions patientOptions = mock(PersonnelOptions.class);

        when(campaign.getLocalDate()).thenReturn(MONDAY);
        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)).thenReturn(false);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_EDGE)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_FATIGUE)).thenReturn(false);
        when(doctor.getOptions()).thenReturn(doctorOptions);
        when(patient.getOptions()).thenReturn(patientOptions);
        when(doctorOptions.booleanOption(EDGE_MEDICAL)).thenReturn(false);
        when(doctorOptions.booleanOption(UNOFFICIAL_HOLISTIC_CARE)).thenReturn(false);
        when(doctorOptions.booleanOption(UNOFFICIAL_TRAUMA_SURGEON)).thenReturn(false);
        when(doctorOptions.booleanOption(UNOFFICIAL_PROTHESIS_TECHNICIAN)).thenReturn(false);
        when(doctorOptions.booleanOption(UNOFFICIAL_PATHOLOGIC_INSIGHT)).thenReturn(true);
        when(patientOptions.booleanOption(UNOFFICIAL_HYPOCHONDRIAC)).thenReturn(false);
        when(patient.getPermanentInjuries()).thenReturn(List.of(permanentMod));
        when(permanentMod.getSubType()).thenReturn(PROSTHETIC_GENERIC);
        when(permanentMod.getLocation()).thenReturn(RIGHT_FOREARM);
        when(patient.getTotalInjurySeverity()).thenReturn(0);
        when(patient.getAdjustedToughness()).thenReturn(0);
        when(injury.isPermanent()).thenReturn(false);
        when(injury.isDisease()).thenReturn(true);
        when(injury.getSubType()).thenReturn(DISEASE_GENERIC);
        when(injury.getLocation()).thenReturn(RIGHT_FOREARM);
        when(injury.getOriginalTime()).thenReturn(1);
        when(injury.getOriginalTime()).thenReturn(1);
        when(injury.getName()).thenReturn("Illness");
        when(doctor.checkSkill(S_SURGERY, campaign)).thenReturn(skillCheck);
        when(skillCheck.withMiscModifier(anyInt())).thenReturn(skillCheck);
        when(skillCheck.withExternalModifiers(any())).thenReturn(skillCheck);
        when(skillCheck.resolve(anyBoolean(), any())).thenReturn(result);
        when(patient.getDoctorId()).thenReturn(null);

        AtomicBoolean removed = new AtomicBoolean(false);
        doAnswer(invocation -> {
            removed.set(true);
            return null;
        }).when(patient).removeInjury(eq(injury), eq(MONDAY));
        when(patient.getInjuries()).thenAnswer(invocation -> removed.get() ? List.of() : List.of(injury));

        try (MockedStatic<Compute> compute = mockStatic(Compute.class);
              MockedStatic<MHQInternationalization> i18n = mockStatic(MHQInternationalization.class);
              MockedStatic<PatientLogger> patientLogger = mockStatic(PatientLogger.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class)) {
            compute.when(() -> Compute.randomInt(20)).thenReturn(1);
            i18n.when(() -> MHQInternationalization.getTextAt(anyString(), anyString())).thenAnswer(invocation ->
                                                                                                          invocation.getArgument(
                                                                                                                1));

            AdvancedMedicalAlternateHealing.processNewDay(campaign, patient, doctor);

            ArgumentCaptor<List<TargetRollModifier>> modifiersCaptor = ArgumentCaptor.forClass(List.class);
            verify(skillCheck).withMiscModifier(4);
            verify(skillCheck).withExternalModifiers(modifiersCaptor.capture());
            assertTrue(modifiersCaptor.getValue().stream()
                             .anyMatch(modifier -> modifier.equals(new TargetRollModifier(-2, "Pathologic Insight"))));
            verify(doctor).changeNTasks(1);
            verify(patient).setDoctorId(null, 1);
            patientLogger.verify(() ->
                                       PatientLogger.successfullyTreatedAltAdvancedMedical(doctor,
                                             patient,
                                             MONDAY,
                                             "Illness"));
        }
    }

    @Test
    @DisplayName("processNewDay heals a delayed injury without another final check once its extra time runs out")
    void processNewDay_delayedInjuryHealsWithoutAnotherFinalCheck() {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        Person doctor = mock(Person.class);
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);
        PersonnelOptions options = mock(PersonnelOptions.class);

        when(campaign.getLocalDate()).thenReturn(TUESDAY);
        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES))
              .thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_FATIGUE)).thenReturn(true);
        when(campaignOptions.get(CampaignOption.FATIGUE_RATE)).thenReturn(2);
        when(doctor.getOptions()).thenReturn(options);
        when(patient.getOptions()).thenReturn(options);
        when(patient.getPermanentInjuries()).thenReturn(List.of());
        when(patient.getInjuries()).thenReturn(List.of(injury));
        when(injury.getSubType()).thenReturn(NORMAL);
        when(injury.getLocation()).thenReturn(GENERIC);
        when(injury.getTime()).thenReturn(0);
        when(injury.getExtended()).thenReturn(true);
        when(injury.getName()).thenReturn("Broken arm");

        try (MockedStatic<PatientLogger> patientLogger = mockStatic(PatientLogger.class);
              MockedStatic<MedicalLogger> ignoredMedicalLogger = mockStatic(MedicalLogger.class)) {
            AdvancedMedicalAlternateHealing.processNewDay(campaign, patient, doctor);

            patientLogger.verify(() -> PatientLogger.successfullyTreatedAltAdvancedMedical(doctor, patient, TUESDAY,
                  "Broken arm"));
        }

        verify(doctor, never()).checkSkill(anyString(), any());
        verify(patient).removeInjury(injury, TUESDAY);
        verify(patient).changeFatigue(0);
        verify(doctor).changeNTasks(1);
    }

    @Test
    @DisplayName("processNewDayUnderAcademyCare heals at the assisted pace against the flat academy target number")
    void processNewDayUnderAcademyCare_healsAgainstFlatTargetNumber() {
        Campaign campaign = mock(Campaign.class);
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);
        stubAcademyCarePatient(campaign, patient, injury, 0);

        AtomicBoolean removed = new AtomicBoolean(false);
        doAnswer(invocation -> {
            removed.set(true);
            return null;
        }).when(patient).removeInjury(eq(injury), eq(TUESDAY));
        when(patient.getInjuries()).thenAnswer(invocation -> removed.get() ? List.of() : List.of(injury));

        int[] targetNumber = new int[1];
        try (MockedStatic<MHQInternationalization> i18n = mockStatic(MHQInternationalization.class);
              MockedStatic<PatientLogger> patientLogger = mockStatic(PatientLogger.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class);
              MockedConstruction<SkillCheck> skillChecks = mockConstruction(SkillCheck.class,
                    withSettings().defaultAnswer(RETURNS_SELF),
                    (skillCheck, context) -> {
                        targetNumber[0] = ((TargetRoll) context.arguments().get(2)).getValue();
                        when(skillCheck.resolve(anyBoolean(), any())).thenReturn(
                              new ActionCheckResult(new ActionCheckRoll(11, List.of(6, 5)), 3, false, "success"));
                    })) {
            i18n.when(() -> MHQInternationalization.getTextAt(anyString(), anyString()))
                  .thenAnswer(invocation -> invocation.getArgument(1));

            // Tuesday: unassisted healing would be skipped, but academy care heals at the assisted pace
            AdvancedMedicalAlternateHealing.processNewDayUnderAcademyCare(campaign, patient);

            assertEquals(1, skillChecks.constructed().size());
            verify(skillChecks.constructed().get(0)).withRollType(ActionCheckRoll.RollType.NORMAL);
            medicalLogger.verify(() -> MedicalLogger.injuryHealed(patient, TUESDAY, injury));
            patientLogger.verifyNoInteractions();
        }

        assertEquals(ACADEMY_MEDICAL_CARE_TARGET_NUMBER, targetNumber[0]);
        verify(patient).removeInjury(injury, TUESDAY);
        verify(patient, never()).changeNTasks(anyInt());
    }

    @Test
    @DisplayName("processNewDayUnderAcademyCare undoes the day's progress on a failed check before resolution")
    void processNewDayUnderAcademyCare_failedCheckStallsProgress() {
        Campaign campaign = mock(Campaign.class);
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);
        stubAcademyCarePatient(campaign, patient, injury, 3);
        when(patient.getInjuries()).thenReturn(List.of(injury));

        try (MockedStatic<MHQInternationalization> i18n = mockStatic(MHQInternationalization.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class);
              MockedConstruction<SkillCheck> skillChecks = mockConstruction(SkillCheck.class,
                    withSettings().defaultAnswer(RETURNS_SELF),
                    (skillCheck, context) -> when(skillCheck.resolve(anyBoolean(), any())).thenReturn(
                          new ActionCheckResult(new ActionCheckRoll(6, List.of(3, 3)), -2, false, "failure")))) {
            i18n.when(() -> MHQInternationalization.getTextAt(anyString(), anyString()))
                  .thenAnswer(invocation -> invocation.getArgument(1));

            AdvancedMedicalAlternateHealing.processNewDayUnderAcademyCare(campaign, patient);

            medicalLogger.verifyNoInteractions();
        }

        verify(campaign).addReport(eq(DailyReportType.SKILL_CHECKS),
              endsWith(" AdvancedMedicalAlternateHealing.check.delayed"));
        verify(injury).changeTime(-1);
        verify(injury).changeTime(1);
        verify(injury, never()).setPermanent(anyBoolean());
        verify(patient, never()).removeInjury(any(), any());
    }

    @Test
    @DisplayName("getMarginOfSuccessForHealing rerolls with edge when the first result would cause a permanent injury")
    void getMarginOfSuccessForHealing_usesEdgeReroll() throws Exception {
        Campaign campaign = mock(Campaign.class);
        Person doctor = mock(Person.class);
        Person patient = mock(Person.class);
        SkillCheck skillCheck = mock(SkillCheck.class);
        ActionCheckRoll firstActionCheckRoll = new ActionCheckRoll(2, List.of(1, 1));
        ActionCheckResult first = new ActionCheckResult(firstActionCheckRoll, -4, false, "first");
        ActionCheckRoll secondActionCheckRoll = new ActionCheckRoll(11, List.of(6, 5));
        ActionCheckResult second = new ActionCheckResult(secondActionCheckRoll, 1, true, "second");

        when(doctor.checkSkill(S_SURGERY, campaign)).thenReturn(skillCheck);
        when(skillCheck.withMiscModifier(6)).thenReturn(skillCheck);
        when(skillCheck.withExternalModifiers(any())).thenReturn(skillCheck);
        when(skillCheck.resolve(anyBoolean(), anyString())).thenReturn(first, second);
        when(doctor.getCurrentEdge()).thenReturn(1);

        try (MockedStatic<MHQInternationalization> i18n = mockStatic(MHQInternationalization.class)) {
            i18n.when(() -> MHQInternationalization.getTextAt(anyString(), anyString())).thenAnswer(invocation ->
                                                                                                          invocation.getArgument(
                                                                                                                1));
            i18n.when(() -> MHQInternationalization.getFormattedTextAt(anyString(), anyString(), any()))
                  .thenAnswer(invocation -> invocation.getArgument(1));

            int margin = invokePrivateStatic("getMarginOfSuccessForHealing",
                  new Class<?>[] {
                        Person.class,
                        Person.class,
                        Campaign.class,
                        List.class,
                        int.class,
                        boolean.class,
                        boolean.class,
                        boolean.class,
                        boolean.class
                  },
                  doctor,
                  patient,
                  campaign,
                  List.of(),
                  6,
                  true,
                  false,
                  false,
                  true);

            assertEquals(1, margin);
            verify(doctor).spendEdge();
            verify(skillCheck, times(2)).resolve(anyBoolean(), anyString());
        }
    }

    @Test
    @DisplayName("processHealingEffects heals, clears the infirmary assignment, and applies fatigue")
    void processHealingEffects_healsAndDismissesWhenLastInjury() throws Exception {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);

        when(campaign.getLocalDate()).thenReturn(MONDAY);
        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)).thenReturn(false);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_FATIGUE)).thenReturn(true);
        when(campaignOptions.get(CampaignOption.FATIGUE_RATE)).thenReturn(2);
        when(patient.getInjuries()).thenAnswer(invocation -> List.of());
        when(patient.getDoctorId()).thenReturn(UUID.randomUUID());
        when(patient.getPrisonerStatus()).thenReturn(PrisonerStatus.FREE);
        when(injury.getName()).thenReturn("Broken arm");

        try (MockedStatic<Compute> compute = mockStatic(Compute.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class)) {
            compute.when(() -> Compute.d6(1)).thenReturn(4);
            HealingMarginOfSuccessEffects effect = invokePrivateStatic("processHealingEffects",
                  new Class<?>[] { Campaign.class, Person.class, Injury.class, int.class },
                  campaign, patient, injury, 3);

            assertSame(HealingMarginOfSuccessEffects.RECOVERY, effect);
            verify(patient).removeInjury(injury, MONDAY);
            verify(patient).setDoctorId(null, 1);
            verify(patient).changeFatigue(0);
            medicalLogger.verify(() -> MedicalLogger.dismissedFromInfirmary(patient, campaign));
        }
    }

    @Test
    @DisplayName("processHealingEffects delays non-healed injuries and applies fatigue")
    void processHealingEffects_delaysAndAppliesFatigue() throws Exception {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);

        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)).thenReturn(false);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_FATIGUE)).thenReturn(true);
        when(campaignOptions.get(CampaignOption.FATIGUE_RATE)).thenReturn(3);
        when(patient.getInjuries()).thenReturn(List.of(injury));
        when(patient.getStatus()).thenReturn(PersonnelStatus.ACTIVE);
        when(injury.getOriginalTime()).thenReturn(7);
        when(injury.getName()).thenReturn("Burn");

        try (MockedStatic<Compute> compute = mockStatic(Compute.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class);
              MockedStatic<Fatigue> fatigue = mockStatic(Fatigue.class)) {
            compute.when(() -> Compute.d6(1)).thenReturn(5);
            HealingMarginOfSuccessEffects effect = invokePrivateStatic("processHealingEffects",
                  new Class<?>[] { Campaign.class, Person.class, Injury.class, int.class },
                  campaign, patient, injury, -1);

            assertSame(HealingMarginOfSuccessEffects.RECOVERY_DELAYED, effect);
            verify(injury).changeTime(5);
            verify(injury).setExtended(true);
            verify(patient).changeFatigue(15);
            fatigue.verify(() -> Fatigue.processFatigueActions(campaign, patient));
            medicalLogger.verifyNoInteractions();
        }
    }

    @Test
    @DisplayName("processHealingEffects marks an injury permanent and adds a complication injury")
    void processHealingEffects_marksPermanentAndAddsComplication() throws Exception {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);
        PersonnelOptions patientOptions = mock(PersonnelOptions.class);

        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)).thenReturn(false);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_FATIGUE)).thenReturn(false);
        when(campaign.getLocalDate()).thenReturn(MONDAY);
        when(patient.getOptions()).thenReturn(patientOptions);
        when(patientOptions.booleanOption(anyString())).thenReturn(false);
        when(patient.getGender()).thenReturn(Gender.MALE);
        when(patient.getInjuries()).thenReturn(List.of(injury));
        when(injury.getName()).thenReturn("Crush injury");

        try (MockedStatic<InjuryUtil> injuryUtil = mockStatic(InjuryUtil.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class)) {
            Object medicalComplication = Class.forName(
                        "mekhq.campaign.personnel.medical.advancedMedicalAlternate.AlternateInjuries")
                                               .getField("MEDICAL_COMPLICATION")
                                               .get(null);
            injuryUtil.when(() -> InjuryUtil.genHealingTime(campaign, patient, (InjuryType) medicalComplication, 1))
                  .thenReturn(1);
            HealingMarginOfSuccessEffects effect = invokePrivateStatic("processHealingEffects",
                  new Class<?>[] { Campaign.class, Person.class, Injury.class, int.class },
                  campaign, patient, injury, -6);

            assertTrue(effect.isPermanent());
            verify(injury).setPermanent(true);
            verify(patient).addInjury(any(Injury.class));
            medicalLogger.verifyNoInteractions();
        }
    }

    /**
     * Runs a healing attempt that makes the injury permanent and adds a medical complication, with fatigue enabled,
     * and returns the order in which the complication and fatigue actions happened.
     */
    private static List<String> runComplicationWithFatigue(Person patient) throws Exception {
        Campaign campaign = mock(Campaign.class);
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        Injury injury = mock(Injury.class);
        PersonnelOptions patientOptions = mock(PersonnelOptions.class);

        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)).thenReturn(false);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES)).thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_FATIGUE)).thenReturn(true);
        when(campaignOptions.get(CampaignOption.FATIGUE_RATE)).thenReturn(1);
        when(campaign.getLocalDate()).thenReturn(MONDAY);
        when(patient.getOptions()).thenReturn(patientOptions);
        when(patientOptions.booleanOption(anyString())).thenReturn(false);
        when(patient.getGender()).thenReturn(Gender.MALE);
        when(patient.getInjuries()).thenReturn(List.of(injury));
        when(injury.getName()).thenReturn("Crush injury");

        List<String> events = new ArrayList<>();
        doAnswer(invocation -> {
            events.add("complication");
            return null;
        }).when(patient).addInjury(any(Injury.class));

        try (MockedStatic<InjuryUtil> injuryUtil = mockStatic(InjuryUtil.class);
              MockedStatic<MedicalLogger> ignoredMedicalLogger = mockStatic(MedicalLogger.class);
              MockedStatic<Compute> compute = mockStatic(Compute.class);
              MockedStatic<Fatigue> fatigue = mockStatic(Fatigue.class)) {
            Object medicalComplication = Class.forName(
                        "mekhq.campaign.personnel.medical.advancedMedicalAlternate.AlternateInjuries")
                                               .getField("MEDICAL_COMPLICATION")
                                               .get(null);
            injuryUtil.when(() -> InjuryUtil.genHealingTime(campaign, patient, (InjuryType) medicalComplication, 1))
                  .thenReturn(1);
            compute.when(() -> Compute.d6(1)).thenReturn(5);
            fatigue.when(() -> Fatigue.processFatigueActions(campaign, patient)).thenAnswer(invocation -> {
                events.add("fatigue");
                return null;
            });

            invokePrivateStatic("processHealingEffects",
                  new Class<?>[] { Campaign.class, Person.class, Injury.class, int.class },
                  campaign, patient, injury, -6);
        }

        return events;
    }

    @Test
    @DisplayName("processHealingEffects processes fatigue actions after adding a medical complication")
    void processHealingEffects_processesFatigueAfterComplication() throws Exception {
        Person patient = mock(Person.class);
        when(patient.getStatus()).thenReturn(PersonnelStatus.ACTIVE);

        // If fatigue were processed first, the leave check could miss the complication and send the patient on leave
        assertEquals(List.of("complication", "fatigue"), runComplicationWithFatigue(patient));
    }

    @Test
    @DisplayName("processHealingEffects skips fatigue actions when the complication kills the patient")
    void processHealingEffects_skipsFatigueWhenComplicationKills() throws Exception {
        Person patient = mock(Person.class);
        when(patient.getTotalInjurySeverity()).thenReturn(100);
        when(patient.getStatus()).thenReturn(PersonnelStatus.MEDICAL_COMPLICATIONS);

        assertEquals(List.of("complication"), runComplicationWithFatigue(patient));
        verify(patient).changeStatus(any(Campaign.class), eq(MONDAY), eq(PersonnelStatus.MEDICAL_COMPLICATIONS));
    }

    @Test
    @DisplayName("processTaskAwardsAndPersonnelLogUpdates increments the doctor task count and logs success")
    void processTaskAwardsAndPersonnelLogUpdates_awardsDoctorTask() throws Exception {
        LocalDate today = MONDAY;
        Person patient = mock(Person.class);
        Person doctor = mock(Person.class);
        Injury injury = mock(Injury.class);
        when(injury.getName()).thenReturn("Broken arm");

        try (MockedStatic<PatientLogger> patientLogger = mockStatic(PatientLogger.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class)) {
            invokePrivateStatic("processTaskAwardsAndPersonnelLogUpdates",
                  new Class<?>[] { LocalDate.class, Person.class, Person.class, Injury.class,
                                   HealingMarginOfSuccessEffects.class },
                  today, patient, doctor, injury, HealingMarginOfSuccessEffects.RECOVERY);

            verify(doctor).changeNTasks(1);
            patientLogger.verify(() ->
                                       PatientLogger.successfullyTreatedAltAdvancedMedical(doctor,
                                             patient,
                                             today,
                                             "Broken arm"));
            medicalLogger.verifyNoInteractions();
        }
    }

    @Test
    @DisplayName("processTaskAwardsAndPersonnelLogUpdates logs permanent injuries and complications")
    void processTaskAwardsAndPersonnelLogUpdates_logsPermanentAndComplication() throws Exception {
        LocalDate today = MONDAY;
        Person patient = mock(Person.class);
        Injury injury = mock(Injury.class);
        when(injury.getName()).thenReturn("Broken arm");

        try (MockedStatic<PatientLogger> patientLogger = mockStatic(PatientLogger.class);
              MockedStatic<MedicalLogger> medicalLogger = mockStatic(MedicalLogger.class)) {
            invokePrivateStatic("processTaskAwardsAndPersonnelLogUpdates",
                  new Class<?>[] { LocalDate.class, Person.class, Person.class, Injury.class,
                                   HealingMarginOfSuccessEffects.class },
                  today, patient, null, injury, HealingMarginOfSuccessEffects.getEffectFromHealingAttempt(-6, false));

            verify(patient, never()).changeNTasks(anyInt());
            patientLogger.verifyNoInteractions();
            medicalLogger.verify(() -> MedicalLogger.permanentInjuryAltAdvancedMedical(patient, today, "Broken arm"));
            medicalLogger.verify(() -> {
                try {
                    Method method = MedicalLogger.class.getMethod("medicalComplicationAltAdvancedMedical",
                          Person.class, LocalDate.class, String.class);
                    method.invoke(null, patient, today, "Broken arm");
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        }
    }

    /**
     * Stubs a patient with a single ordinary injury, and no healing SPAs, for academy care on {@link #TUESDAY}.
     *
     * @param injuryTime the injury's remaining recovery time, as seen after the day's progress is applied
     */
    private static void stubAcademyCarePatient(Campaign campaign, Person patient, Injury injury, int injuryTime) {
        CampaignOptions campaignOptions = mock(CampaignOptions.class);
        PersonnelOptions options = mock(PersonnelOptions.class);

        when(campaign.getLocalDate()).thenReturn(TUESDAY);
        when(campaign.getCampaignOptions()).thenReturn(campaignOptions);
        lenient().when(campaignOptions.get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL_FEWER_PERMANENT_INJURIES))
              .thenReturn(false);
        when(campaignOptions.get(CampaignOption.USE_EDGE)).thenReturn(false);
        lenient().when(campaignOptions.get(CampaignOption.USE_FATIGUE)).thenReturn(false);
        when(patient.getOptions()).thenReturn(options);
        when(options.booleanOption(anyString())).thenReturn(false);
        when(patient.getPermanentInjuries()).thenReturn(List.of());
        when(patient.getTotalInjurySeverity()).thenReturn(0);
        when(patient.getAdjustedToughness()).thenReturn(0);
        when(injury.isPermanent()).thenReturn(false);
        when(injury.isDisease()).thenReturn(false);
        when(injury.getSubType()).thenReturn(NORMAL);
        when(injury.getLocation()).thenReturn(GENERIC);
        when(injury.getTime()).thenReturn(injuryTime);
        when(injury.getOriginalTime()).thenReturn(1);
        when(injury.getName()).thenReturn("Broken arm");
    }

    private static <T> T invokePrivateStatic(String methodName, Class<?>[] parameterTypes, Object... args)
          throws Exception {
        Method method = AdvancedMedicalAlternateHealing.class.getDeclaredMethod(methodName, parameterTypes);
        method.setAccessible(true);
        @SuppressWarnings("unchecked")
        T result = (T) method.invoke(null, args);
        return result;
    }

    private static Object invokeHealingSPAOptionsFrom(Person doctor, Person patient) {
        try {
            Class<?> clazz = Class.forName(
                  "mekhq.campaign.personnel.medical.advancedMedicalAlternate.HealingSPAOptions");
            Method from = clazz.getDeclaredMethod("from", Person.class, Person.class);
            from.setAccessible(true);
            return from.invoke(null, doctor, patient);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    private static boolean invokeBooleanRecordAccessor(Object record, String accessor) {
        try {
            return (boolean) record.getClass().getMethod(accessor).invoke(record);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

}
