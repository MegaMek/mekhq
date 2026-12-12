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
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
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
package mekhq.gui.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.time.LocalDate;
import java.util.List;

import mekhq.campaign.universe.Planet.PlanetaryEvent;
import mekhq.campaign.universe.SourceableValue;
import mekhq.campaign.universe.enums.HPGRating;
import mekhq.campaign.universe.enums.HiringHallLevel;
import org.junit.jupiter.api.Test;

class PlanetarySystemEditorDialogTest {
    private static final LocalDate EVENT_DATE = LocalDate.of(3025, 1, 1);
    private static final String CANON_SOURCE = "Handbook: House Davion";
    private static final String HIRING_HALL_SOURCE = "Merc Supplemental 2";

    @Test
    void updatingAnEventKeepsFieldsTheFormDoesNotShowAndUntouchedSources() {
        PlanetaryEvent original = originalEvent();
        PlanetaryEvent form = formEvent(CANON_SOURCE, HPGRating.C, HiringHallLevel.MINOR);

        PlanetaryEvent merged = PlanetarySystemEditorDialog.mergeWithUneditedFields(original, form);

        assertEquals("New Avalon", merged.name.getValue());
        assertEquals(List.of("FS"), merged.administration.getValue());
        assertEquals(HPGRating.C, merged.hpg.getValue());
        assertEquals(CANON_SOURCE, merged.hpg.getSource());
        assertSame(original.hiringHall, merged.hiringHall);
    }

    @Test
    void clearingTheHiringHallRemovesItFromTheEvent() {
        PlanetaryEvent original = originalEvent();
        PlanetaryEvent form = formEvent(CANON_SOURCE, HPGRating.B, null);

        PlanetaryEvent merged = PlanetarySystemEditorDialog.mergeWithUneditedFields(original, form);

        assertNull(merged.hiringHall);
        assertEquals("New Avalon", merged.name.getValue());
    }

    @Test
    void addingAHiringHallWithItsOwnSourceKeepsTheSourceOfUntouchedValues() {
        PlanetaryEvent original = originalEvent();
        original.hiringHall = null;
        PlanetaryEvent form = formEvent(HIRING_HALL_SOURCE, HPGRating.B, HiringHallLevel.STANDARD);

        PlanetaryEvent merged = PlanetarySystemEditorDialog.mergeWithUneditedFields(original, form);

        assertSame(original.hpg, merged.hpg);
        assertEquals(HiringHallLevel.STANDARD, merged.hiringHall.getValue());
        assertEquals(HIRING_HALL_SOURCE, merged.hiringHall.getSource());
    }

    @Test
    void changingOnlyTheSourceAppliesItToEveryValue() {
        PlanetaryEvent original = originalEvent();
        original.hiringHall = null;
        PlanetaryEvent form = formEvent(HIRING_HALL_SOURCE, HPGRating.B, null);

        PlanetaryEvent merged = PlanetarySystemEditorDialog.mergeWithUneditedFields(original, form);

        assertEquals(HPGRating.B, merged.hpg.getValue());
        assertEquals(HIRING_HALL_SOURCE, merged.hpg.getSource());
    }

    private static PlanetaryEvent originalEvent() {
        PlanetaryEvent event = new PlanetaryEvent();
        event.date = EVENT_DATE;
        event.name = SourceableValue.of(CANON_SOURCE, null, "New Avalon");
        event.administration = SourceableValue.of(CANON_SOURCE, null, List.of("FS"));
        event.hpg = SourceableValue.of(CANON_SOURCE, null, HPGRating.B);
        event.hiringHall = SourceableValue.of(HIRING_HALL_SOURCE, null, HiringHallLevel.MINOR);
        return event;
    }

    /** Mirrors the form, which applies one source to every value it shows. */
    private static PlanetaryEvent formEvent(String source, HPGRating hpg, HiringHallLevel hiringHall) {
        PlanetaryEvent event = new PlanetaryEvent();
        event.date = EVENT_DATE;
        event.hpg = SourceableValue.of(source, null, hpg);
        event.hiringHall = (hiringHall == null) ? null : SourceableValue.of(source, null, hiringHall);
        return event;
    }
}
