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
package mekhq.gui.dialog.crewAssignment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import mekhq.campaign.personnel.Person;
import mekhq.gui.dialog.crewAssignment.CrewAssignmentState.SelectionGesture;
import org.junit.jupiter.api.Test;

/**
 * Tests how {@link CrewAssignmentState} selects people in the list: one at a time with a plain click, several with
 * Ctrl-click and Shift-click.
 *
 * @author Illiani
 * @since 0.51.01
 */
class CrewAssignmentStateSelectionTest {
    private static Person person() {
        Person person = mock(Person.class);
        when(person.getId()).thenReturn(UUID.randomUUID());
        return person;
    }

    @Test
    void aPlainClickSelectsOnlyThatPerson() {
        CrewAssignmentState state = new CrewAssignmentState();
        Person first = person();
        Person second = person();
        List<Person> listed = List.of(first, second);

        state.choosePerson(first, listed, SelectionGesture.REPLACE);
        state.choosePerson(second, listed, SelectionGesture.REPLACE);

        assertEquals(1, state.selectedCount());
        assertEquals(second, state.selectedPerson());
        assertFalse(state.isSelected(first));
    }

    @Test
    void aPlainClickOnTheOnlyPersonSelectedClearsIt() {
        CrewAssignmentState state = new CrewAssignmentState();
        Person person = person();
        List<Person> listed = List.of(person);

        state.choosePerson(person, listed, SelectionGesture.REPLACE);
        state.choosePerson(person, listed, SelectionGesture.REPLACE);

        assertEquals(0, state.selectedCount());
    }

    @Test
    void aPlainClickOnOneOfSeveralSelectedKeepsOnlyThem() {
        CrewAssignmentState state = new CrewAssignmentState();
        Person first = person();
        Person second = person();
        List<Person> listed = List.of(first, second);
        state.select(listed);

        state.choosePerson(first, listed, SelectionGesture.REPLACE);

        assertEquals(first, state.selectedPerson());
    }

    @Test
    void aToggleAddsAndRemovesWithoutTouchingTheRest() {
        CrewAssignmentState state = new CrewAssignmentState();
        Person first = person();
        Person second = person();
        List<Person> listed = List.of(first, second);

        state.choosePerson(first, listed, SelectionGesture.TOGGLE);
        state.choosePerson(second, listed, SelectionGesture.TOGGLE);

        assertTrue(state.isGroupSelected());
        // With several selected, nothing acts on one person alone
        assertNull(state.selectedPerson());

        state.choosePerson(first, listed, SelectionGesture.TOGGLE);

        assertEquals(second, state.selectedPerson());
    }

    @Test
    void aRangeAddsEveryRowFromTheLastOneClicked() {
        CrewAssignmentState state = new CrewAssignmentState();
        List<Person> listed = List.of(person(), person(), person(), person());
        state.choosePerson(listed.get(3), listed, SelectionGesture.REPLACE);

        state.choosePerson(listed.get(1), listed, SelectionGesture.RANGE);

        assertEquals(List.of(listed.get(1), listed.get(2), listed.get(3)), state.selectedInListOrder(listed));
    }

    @Test
    void aRangeWithNothingToStartFromSelectsJustThatRow() {
        CrewAssignmentState state = new CrewAssignmentState();
        List<Person> listed = List.of(person(), person(), person());

        state.choosePerson(listed.get(1), listed, SelectionGesture.RANGE);
        state.choosePerson(listed.get(2), listed, SelectionGesture.RANGE);

        assertEquals(List.of(listed.get(1), listed.get(2)), state.selectedInListOrder(listed));
    }

    @Test
    void theSelectionIsGivenInListOrderWithHiddenPeopleLast() {
        CrewAssignmentState state = new CrewAssignmentState();
        Person hidden = person();
        Person first = person();
        Person second = person();
        state.select(List.of(hidden, second, first));

        assertEquals(List.of(first, second, hidden), state.selectedInListOrder(List.of(first, second)));
    }

    @Test
    void keepingOnlySomeLetsTheRestGo() {
        CrewAssignmentState state = new CrewAssignmentState();
        Person tech = person();
        when(tech.isTech()).thenReturn(true);
        Person pilot = person();
        state.select(List.of(tech, pilot));

        state.keepSelectedOnly(Person::isTech);

        assertEquals(tech, state.selectedPerson());
    }

    @Test
    void deselectingThoseSeatedKeepsTheRest() {
        CrewAssignmentState state = new CrewAssignmentState();
        Person seated = person();
        Person left = person();
        state.select(List.of(seated, left));

        state.deselect(List.of(seated));

        assertEquals(left, state.selectedPerson());
    }
}
