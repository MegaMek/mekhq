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
package mekhq.campaign.personnel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import megamek.client.ui.tileset.MMStaticDirectoryManager;
import megamek.common.icons.Portrait;
import megamek.common.icons.portrait.BuiltPortraits;
import megamek.common.util.fileUtils.DirectoryItems;
import megamek.common.util.fileUtils.ImageFileFactory;
import mekhq.MHQStaticDirectoryManager;
import mekhq.campaign.storyArc.StoryPortrait;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

/**
 * A portrait whose image isn't installed must be treated like a default portrait for display, so people fall back to
 * their faction logo, while keeping its reference so the portrait shows again once the image is installed.
 */
class PersonPortraitImageTest {
    @TempDir
    Path portraitsRoot;

    @TempDir
    Path storyPortraitsRoot;

    @Test
    void installedPortraitHasImage() throws IOException {
        Person person = personWithPortrait("Male/MekWarrior/", "MW_M_1.png");

        assertTrue(hasPortraitImage(person, portraitDirectoryWith("Male/MekWarrior/MW_M_1.png")));
    }

    @Test
    void missingPortraitHasNoImageButKeepsItsReference() throws IOException {
        Person person = personWithPortrait("Male/MekWarrior/", "MW_M_1.png");

        assertFalse(hasPortraitImage(person, portraitDirectoryWith("Female/MekWarrior/MW_F_1.png")));
        assertEquals("MW_M_1.png", person.getPortrait().getFilename());
    }

    @Test
    void portraitHasNoImageWithoutAPortraitDirectory() {
        Person person = personWithPortrait("Male/MekWarrior/", "MW_M_1.png");

        assertFalse(hasPortraitImage(person, null));
    }

    @Test
    void builtPortraitHasAnImageWithoutAFileWhenThePartsAreInstalled() {
        Person person = personWithPortrait(BuiltPortraits.CATEGORY,
              "1_m-one_crew_black_blue_none_none_lighter_pilot_hangar");

        try (MockedStatic<BuiltPortraits> builtPortraits = mockStatic(BuiltPortraits.class, CALLS_REAL_METHODS)) {
            builtPortraits.when(BuiltPortraits::isAvailable).thenReturn(true);
            assertTrue(hasPortraitImage(person, null));
            builtPortraits.when(BuiltPortraits::isAvailable).thenReturn(false);
            assertFalse(hasPortraitImage(person, null));
        }
    }

    @Test
    void defaultPortraitHasNoImageEvenWhenInstalled() throws IOException {
        Person person = personWithPortrait("", Portrait.DEFAULT_PORTRAIT_FILENAME);

        assertFalse(hasPortraitImage(person, portraitDirectoryWith(Portrait.DEFAULT_PORTRAIT_FILENAME)));
    }

    @Test
    void storyArcImageOnlyCountsForStoryPortraits() throws IOException {
        DirectoryItems portraits = portraitDirectoryWith("Female/MekWarrior/MW_F_1.png");
        DirectoryItems storyPortraits = directoryWith(storyPortraitsRoot, "Story/Commander.png");
        Person person = personWithPortrait("Story/", "Commander.png");

        assertFalse(hasPortraitImage(person, portraits, storyPortraits));

        person.setPortrait(new StoryPortrait("Story/", "Commander.png"));
        assertTrue(hasPortraitImage(person, portraits, storyPortraits));
    }

    private static Person personWithPortrait(String category, String filename) {
        Person person = new Person("First", "Last", null, "MERC");
        person.setPortrait(new Portrait(category, filename));
        return person;
    }

    private DirectoryItems portraitDirectoryWith(String relativePath) throws IOException {
        return directoryWith(portraitsRoot, relativePath);
    }

    private static DirectoryItems directoryWith(Path root, String relativePath) throws IOException {
        Path file = root.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.createFile(file);
        return new DirectoryItems(root.toFile(), new ImageFileFactory());
    }

    private static boolean hasPortraitImage(Person person, DirectoryItems portraits) {
        return hasPortraitImage(person, portraits, null);
    }

    private static boolean hasPortraitImage(Person person, DirectoryItems portraits, DirectoryItems storyPortraits) {
        try (MockedStatic<MMStaticDirectoryManager> directories = mockStatic(MMStaticDirectoryManager.class);
              MockedStatic<MHQStaticDirectoryManager> mhqDirectories = mockStatic(MHQStaticDirectoryManager.class)) {
            directories.when(MMStaticDirectoryManager::getPortraits).thenReturn(portraits);
            mhqDirectories.when(MHQStaticDirectoryManager::getUserStoryPortraits).thenReturn(storyPortraits);
            return person.hasPortraitImage();
        }
    }
}
