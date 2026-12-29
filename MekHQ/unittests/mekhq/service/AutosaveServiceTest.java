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
package mekhq.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

import mekhq.MHQOptions;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.force.PlayerForce;
import mekhq.gui.utilities.ObservableString;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

class AutosaveServiceTest {
    @TempDir
    Path directory;

    private final Campaign campaign = mock(Campaign.class);

    @BeforeEach
    void writeOriginalName() {
        doAnswer(invocation -> {
            PrintWriter writer = invocation.getArgument(0);
            writer.print(campaign.getPlayerForce().getName());
            return null;
        }).when(campaign).writeToXML(any(), eq(false));
    }

    private void autosave(String name, int limit) {
        PlayerForce force = mock(PlayerForce.class);
        when(force.getName()).thenReturn(name);
        when(campaign.getPlayerForce()).thenReturn(force);
        when(campaign.getLocalDate()).thenReturn(LocalDate.of(3050, 3, 7));
        MHQOptions options = mock(MHQOptions.class);
        when(options.getAutosaveDailyValue()).thenReturn(true);
        when(options.getDateLocale()).thenReturn(Locale.US);
        when(options.getMaximumNumberOfAutoSavesValue()).thenReturn(limit);
        try (MockedStatic<MekHQ> mekHQ = mockStatic(MekHQ.class)) {
            mekHQ.when(MekHQ::getMHQOptions).thenReturn(options);
            mekHQ.when(MekHQ::getCampaignsDirectory).thenReturn(new ObservableString("saves", directory.toString()));
            new AutosaveService().requestDayAdvanceAutosave(campaign);
        }
    }

    private String readSave(String fileName) throws IOException {
        try (GZIPInputStream input = new GZIPInputStream(Files.newInputStream(directory.resolve(fileName)))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void replacesOnlyIllegalCharactersInTheGeneratedName() throws IOException {
        String name = "A Co., \"Fox\"/..\\B:C*D?E<F>G|H\tI";
        autosave(name, 2);

        assertEquals(name, readSave("Autosave-1-A Co., _Fox__.._B_C_D_E_F_G_H_I-30500307.cpnx.gz"));
    }

    @Test
    void preservesLegalPunctuationAndTheConfiguredDirectory() throws IOException {
        directory = Files.createDirectory(directory.resolve("My Campaigns"));
        autosave("Kestrel's Lancers (A Co.)", 1);

        assertEquals("Kestrel's Lancers (A Co.)", readSave("Autosave-1-Kestrel's Lancers (A Co.)-30500307.cpnx.gz"));
    }

    @Test
    void leavesRoomForTheDateAndExtensionWithoutSplittingACharacter() throws IOException {
        String prefix = "Autosave-1-";
        String suffix = "-30500307.cpnx.gz";
        String fits = "A".repeat(255 - prefix.length() - suffix.length() - 1);
        String name = fits + "\uD83D\uDE80 Company";
        autosave(name, 1);

        assertEquals(name, readSave(prefix + fits + suffix));
    }

    @Test
    void limitsUtf8BytesEvenWhenTheAutosaveNumberGrows() throws IOException {
        String stem = "\u754C".repeat(75);
        String name = stem + "\u00E9" + "\u754C".repeat(125);
        String suffix = "-30500307.cpnx.gz";
        for (int i = 1; i <= 10; i++) {
            autosave(name, 10);
        }

        String ninth = "Autosave-9-" + stem + "\u00E9" + suffix;
        assertEquals(255, ninth.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(name, readSave(ninth));
        assertEquals(name, readSave("Autosave-10-" + stem + suffix));
    }

    @Test
    void rotatesAutosavesWithUnicodeLineBreaksInTheName() throws IOException {
        String name = "A\u0085B\u2028C\u2029D";
        autosave(name, 1);
        String first = "Autosave-1-" + name + "-30500307.cpnx.gz";
        assertEquals(name, readSave(first));

        autosave(name, 1);

        assertFalse(Files.exists(directory.resolve(first)));
        assertEquals(name, readSave("Autosave-2-" + name + "-30500307.cpnx.gz"));
    }

    @Test
    void numbersCollidingNamesAndRotatesOnlyTheOldestSave() throws IOException {
        Path oldest = Files.writeString(directory.resolve("Autosave-1-Old-30491231.cpnx.gz"), "old");
        Files.setLastModifiedTime(oldest, FileTime.fromMillis(1000));
        Path existing = Files.writeString(directory.resolve("Autosave-1-FOX_A-30500307.cpnx.gz"), "existing");
        Path manual = Files.writeString(directory.resolve("Autosave-backup.cpnx.gz"), "manual");

        autosave("Fox/A", 2);

        assertFalse(Files.exists(oldest));
        assertEquals("existing", Files.readString(existing));
        assertEquals("manual", Files.readString(manual));
        assertEquals("Fox/A", readSave("Autosave-2-Fox_A-30500307.cpnx.gz"));
    }

    @Test
    void removesOnlyOldMekHQTemporaryFilesBeforeWriting() throws IOException {
        Path stale = Files.createTempFile(directory, "mekhq-autosave-", ".tmp");
        Path recent = Files.createTempFile(directory, "mekhq-autosave-", ".tmp");
        Path manual = Files.writeString(directory.resolve("mekhq-autosave-backup.tmp"), "player");
        Path generic = Files.writeString(directory.resolve("autosave-123456789.tmp"), "other");
        Path finished = Files.writeString(directory.resolve("Autosave-1-Fox-30500306.cpnx.gz"), "finished");
        Path folder = Files.createDirectory(directory.resolve("mekhq-autosave-123.tmp"));
        for (Path path : new Path[] { stale, manual, generic, finished, folder }) {
            Files.setLastModifiedTime(path, FileTime.fromMillis(1000));
        }
        doAnswer(invocation -> {
            assertFalse(Files.exists(stale));
            PrintWriter writer = invocation.getArgument(0);
            writer.print("Fox");
            return null;
        }).when(campaign).writeToXML(any(), eq(false));

        autosave("Fox", 2);

        assertTrue(Files.exists(recent));
        assertTrue(Files.isDirectory(folder));
        assertEquals("player", Files.readString(manual));
        assertEquals("other", Files.readString(generic));
        assertEquals("finished", Files.readString(finished));
        assertEquals("Fox", readSave("Autosave-1-Fox-30500307.cpnx.gz"));
    }

    @Test
    void locksTheTemporaryFileWhileSerializingTheCampaign() throws IOException {
        doAnswer(invocation -> {
            try (var entries = Files.list(directory)) {
                Path temporary = entries.findFirst().orElseThrow();
                assertTrue(temporary.getFileName().toString().matches("mekhq-autosave-\\d+\\.tmp"));
                try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                    assertThrows(OverlappingFileLockException.class, channel::tryLock);
                }
            }
            PrintWriter writer = invocation.getArgument(0);
            writer.print("Fox");
            return null;
        }).when(campaign).writeToXML(any(), eq(false));

        autosave("Fox", 1);

        assertEquals("Fox", readSave("Autosave-1-Fox-30500307.cpnx.gz"));
    }

    @Test
    void stillSavesWhenTheFileSystemDoesNotSupportLocks() throws IOException {
        FileChannel channel = mock(FileChannel.class);
        when(channel.tryLock()).thenThrow(new IOException("Locks unavailable"));
        try (MockedStatic<FileChannel> channels = mockStatic(FileChannel.class)) {
            channels.when(() -> FileChannel.open(any(Path.class), eq(StandardOpenOption.WRITE),
                                eq(LinkOption.NOFOLLOW_LINKS)))
                  .thenReturn(channel);
            autosave("Fox", 1);
        }

        assertEquals("Fox", readSave("Autosave-1-Fox-30500307.cpnx.gz"));
        try (var entries = Files.list(directory)) {
            assertEquals(1, entries.count());
        }
    }

    @Test
    void skipsOldTemporaryFilesUntilTheWriterReleasesItsLock() throws IOException {
        Path active = Files.createTempFile(directory, "mekhq-autosave-", ".tmp");
        Files.setLastModifiedTime(active, FileTime.fromMillis(1000));
        try (FileChannel channel = FileChannel.open(active, StandardOpenOption.WRITE);
              FileLock lock = channel.lock()) {
            autosave("Fox", 2);

            assertTrue(lock.isValid());
            assertTrue(Files.exists(active));
            assertEquals("Fox", readSave("Autosave-1-Fox-30500307.cpnx.gz"));
        }

        autosave("Fox", 2);
        assertFalse(Files.exists(active));
        assertEquals("Fox", readSave("Autosave-2-Fox-30500307.cpnx.gz"));
    }

    @Test
    void leavesSymbolicLinksAndTheirTargetsAlone() throws IOException {
        Path playerFile = Files.writeString(directory.resolve("player.cpnx.gz"), "player");
        Files.setLastModifiedTime(playerFile, FileTime.fromMillis(1000));
        Path temporary = directory.resolve("mekhq-autosave-123.tmp");
        Path finished = directory.resolve("Autosave-1-Fox-30500306.cpnx.gz");
        try {
            Files.createSymbolicLink(temporary, playerFile);
            Files.createSymbolicLink(finished, playerFile);
        } catch (UnsupportedOperationException | IOException ex) {
            assumeTrue(false, "Symbolic links are not supported here");
        }

        autosave("Fox", 1);

        assertTrue(Files.isSymbolicLink(temporary));
        assertTrue(Files.isSymbolicLink(finished));
        assertEquals("player", Files.readString(playerFile));
        assertEquals("Fox", readSave("Autosave-1-Fox-30500307.cpnx.gz"));
    }

    @Test
    void cleanupFailureDoesNotPreventTheNextAutosave() throws IOException {
        Path denied = Files.createTempFile(directory, "mekhq-autosave-", ".tmp");
        Files.setLastModifiedTime(denied, FileTime.fromMillis(1000));
        try (MockedStatic<Files> files = mockStatic(Files.class, CALLS_REAL_METHODS)) {
            files.when(() -> Files.readAttributes(denied, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS))
                  .thenThrow(new AccessDeniedException(denied.toString()));
            autosave("Fox", 1);
        }

        assertTrue(Files.exists(denied));
        assertEquals("Fox", readSave("Autosave-1-Fox-30500307.cpnx.gz"));
    }

    @Test
    void failedWriteKeepsThePreviousSaveAndLeavesNoPartialFile() throws IOException {
        Path previous = Files.writeString(directory.resolve("Autosave-1-Kestrel's Lancers-30500307.cpnx.gz"), "old");
        doAnswer(invocation -> {
            PrintWriter writer = invocation.getArgument(0);
            writer.print("partial");
            throw new IllegalStateException("Interrupted campaign serialization");
        }).when(campaign).writeToXML(any(), eq(false));

        autosave("Kestrel's Lancers", 1);

        assertEquals("old", Files.readString(previous));
        try (var entries = Files.list(directory)) {
            assertEquals(1, entries.count());
        }
    }

    @Test
    void aSuppressedWriterErrorDoesNotReplaceThePreviousSave() throws IOException {
        Path previous = Files.writeString(directory.resolve("Autosave-1-Fox-30500307.cpnx.gz"), "old");
        doAnswer(invocation -> {
            PrintWriter writer = invocation.getArgument(0);
            writer.close();
            writer.print("cannot be written");
            return null;
        }).when(campaign).writeToXML(any(), eq(false));

        autosave("Fox", 1);

        assertEquals("old", Files.readString(previous));
        assertFalse(Files.exists(directory.resolve("Autosave-2-Fox-30500307.cpnx.gz")));
    }
}
