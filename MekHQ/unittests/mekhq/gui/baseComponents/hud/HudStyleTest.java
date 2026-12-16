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
package mekhq.gui.baseComponents.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Font;

import org.junit.jupiter.api.Test;

/** HUD fonts stay at whole point sizes so Windows doesn't leave gaps after wide letters ("m atch"). */
class HudStyleTest {
    private static final Font BASE = new Font(Font.DIALOG, Font.PLAIN, 12);

    @Test
    void wholePointFontRoundsTheScaledSizeAndAppliesTheStyle() {
        Font font = HudStyle.wholePointFont(BASE, Font.BOLD, 0.82f);

        assertEquals(10.0f, font.getSize2D());
        assertEquals(Font.BOLD, font.getStyle());
    }

    @Test
    void wholePointFontNeverDropsBelowOnePoint() {
        assertEquals(1.0f, HudStyle.wholePointFont(BASE, Font.PLAIN, 0.01f).getSize2D());
    }

    @Test
    void hudFontKeepsWholePointSizesWithTracking() {
        float size = HudStyle.hudFont(Font.BOLD, 0.72f, 0.12f).getSize2D();

        assertEquals(Math.round(size), size);
    }
}
