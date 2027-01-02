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
package mekhq.campaign.personnel.enums;

import static mekhq.utilities.MHQInternationalization.getTextAt;

import megamek.logging.MMLogger;

/** Where random portraits come from. */
public enum RandomPortraitSource {
    /** Faces put together from parts to suit the person's age, name and profession. */
    BUILT_FACES,
    /** Pictures the player has installed, picked by folder. */
    INSTALLED_PICTURES;

    private static final MMLogger LOGGER = MMLogger.create(RandomPortraitSource.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.Personnel";

    public boolean isBuiltFaces() {
        return this == BUILT_FACES;
    }

    /**
     * @param text the name of a constant, as written to a saved campaign
     *
     * @return the constant, or {@link #BUILT_FACES} if the name is not known
     */
    public static RandomPortraitSource fromString(String text) {
        for (RandomPortraitSource source : values()) {
            if (source.name().equals(text.trim())) {
                return source;
            }
        }
        LOGGER.warn("Unknown random portrait source {}, using {}", text, BUILT_FACES);
        return BUILT_FACES;
    }

    @Override
    public String toString() {
        return getTextAt(RESOURCE_BUNDLE, "RandomPortraitSource." + name() + ".text");
    }
}
