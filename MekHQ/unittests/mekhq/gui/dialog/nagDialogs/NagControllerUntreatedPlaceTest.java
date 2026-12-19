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
package mekhq.gui.dialog.nagDialogs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.FixedLocation;
import mekhq.campaign.GroundTransitLocation;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.force.PlayerForce;
import mekhq.campaign.location.LocationNode;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.universe.PlanetarySystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Doctors only treat the patients at their own place, and the MASH theatres only serve the main force, so the
 * untreated personnel nag weighs each place on its own. It used to pool everyone, so a base with patients and no
 * doctor went unnoticed, and a base's patients counted against the main force's theatres.
 */
class NagControllerUntreatedPlaceTest {
    private static final int BEDS_PER_DOCTOR = 25;

    private Campaign campaign;
    private PlayerBase base;
    private LocationNode basePersonnelNode;
    private boolean wasOptimizingMedicalAssignments;

    @BeforeEach
    void setUp() {
        campaign = mock(Campaign.class);
        when(campaign.getPlayerForce()).thenReturn(mock(PlayerForce.class));
        base = new PlayerBase(new FixedLocation(mock(PlanetarySystem.class)));
        basePersonnelNode = base.getBasePersonnel().getLocationNode();

        // Weighs patients against doctor capacity, rather than nagging about any unassigned patient
        wasOptimizingMedicalAssignments = MekHQ.getMHQOptions().getNewDayOptimizeMedicalAssignments();
        MekHQ.getMHQOptions().setNewDayOptimizeMedicalAssignments(true);
    }

    @AfterEach
    void tearDown() {
        MekHQ.getMHQOptions().setNewDayOptimizeMedicalAssignments(wasOptimizingMedicalAssignments);
    }

    @Test
    void aBaseWithPatientsAndNoDoctorIsNagged() {
        Person doctorWithTheMainForce = doctor();
        Person patientAtTheBase = atTheBase(patient());

        assertTrue(NagController.hasUntreatedPersonnel(campaign, List.of(doctorWithTheMainForce, patientAtTheBase),
              BEDS_PER_DOCTOR, false, Integer.MAX_VALUE));
    }

    @Test
    void aBasesPatientsDoNotFillTheMainForcesTheatres() {
        Person doctorWithTheMainForce = doctor();
        Person patientWithTheMainForce = patient();
        Person doctorAtTheBase = atTheBase(doctor());
        Person firstPatientAtTheBase = atTheBase(patient());
        Person secondPatientAtTheBase = atTheBase(patient());

        assertFalse(NagController.hasUntreatedPersonnel(campaign,
              List.of(doctorWithTheMainForce, patientWithTheMainForce, doctorAtTheBase, firstPatientAtTheBase,
                    secondPatientAtTheBase),
              BEDS_PER_DOCTOR, false, 1));
    }

    @Test
    void fullTheatresWithTheMainForceAreNagged() {
        Person doctorWithTheMainForce = doctor();
        Person firstPatient = patient();
        Person secondPatient = patient();

        assertTrue(NagController.hasUntreatedPersonnel(campaign,
              List.of(doctorWithTheMainForce, firstPatient, secondPatient), BEDS_PER_DOCTOR, false, 1));
    }

    @Test
    void aDoctorOnTheWayToABaseCannotTreatItsPatients() {
        GroundTransitLocation wayToTheBase = new GroundTransitLocation(mock(PlanetarySystem.class), 2d);
        assertTrue(wayToTheBase.setParent(base), "the journey should hang under the base");
        Person doctorOnTheWay = spy(new Person("Travelling", "Doctor", null, "MERC"));
        assertTrue(doctorOnTheWay.setParent(wayToTheBase), "the doctor should be on the way");
        doReturn(true).when(doctorOnTheWay).isDoctor();
        doReturn(BEDS_PER_DOCTOR).when(doctorOnTheWay).getDoctorMedicalCapacity(anyBoolean(), anyInt());
        Person patientAtTheBase = atTheBase(patient());

        assertTrue(NagController.hasUntreatedPersonnel(campaign, List.of(doctorOnTheWay, patientAtTheBase),
              BEDS_PER_DOCTOR, false, Integer.MAX_VALUE));
    }

    private Person atTheBase(Person person) {
        when(person.getLocationNode()).thenReturn(basePersonnelNode);
        return person;
    }

    private static Person doctor() {
        Person doctor = mock(Person.class);
        when(doctor.getId()).thenReturn(UUID.randomUUID());
        when(doctor.isDoctor()).thenReturn(true);
        when(doctor.getDoctorMedicalCapacity(anyBoolean(), anyInt())).thenReturn(BEDS_PER_DOCTOR);
        return doctor;
    }

    private static Person patient() {
        Person patient = mock(Person.class);
        when(patient.getId()).thenReturn(UUID.randomUUID());
        when(patient.needsFixing()).thenReturn(true);
        return patient;
    }
}
