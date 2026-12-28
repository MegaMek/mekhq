/*
 * Copyright (C) 2019-2026 The MegaMek Team. All Rights Reserved.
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

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CoderResult;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.zip.GZIPOutputStream;

import megamek.codeUtilities.StringUtility;
import megamek.logging.MMLogger;
import megameklab.ui.util.MegaMekLabFileSaver;
import mekhq.MHQConstants;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;

public class AutosaveService implements IAutosaveService {
    private static final MMLogger LOGGER = MMLogger.create(AutosaveService.class);

    /** Where autosaves go when the saved campaigns directory no longer exists; MekHQ's own default for it. */
    private static final String DEFAULT_CAMPAIGNS_DIRECTORY = "./campaigns";
    private static final int MAX_FILENAME_BYTES = 255;
    private static final Pattern AUTOSAVE_NAME = Pattern.compile("Autosave-\\p{Nd}+-.*-\\d{8}\\.cpnx\\.gz",
          Pattern.DOTALL);
    private static final String TEMP_PREFIX = "mekhq-autosave-";
    private static final Pattern TEMP_NAME = Pattern.compile(TEMP_PREFIX + "\\d{1,20}\\.tmp");
    private static final Duration STALE_TEMP_AGE = Duration.ofDays(1);

    // region Constructors
    public AutosaveService() {

    }
    // endregion Constructors

    @Override
    public void requestDayAdvanceAutosave(final Campaign campaign) {
        Objects.requireNonNull(campaign);

        final LocalDate today = campaign.getLocalDate();
        if (MekHQ.getMHQOptions().getAutosaveDailyValue()) {
            performAutosave(campaign);
        } else if (MekHQ.getMHQOptions().getAutosaveWeeklyValue() && (today.getDayOfWeek() == DayOfWeek.SUNDAY)) {
            performAutosave(campaign);
        } else if (MekHQ.getMHQOptions().getAutosaveMonthlyValue() &&
                         (today.getDayOfMonth() == today.lengthOfMonth())) {
            performAutosave(campaign);
        } else if (MekHQ.getMHQOptions().getAutosaveYearlyValue() && (today.getDayOfYear() == today.lengthOfYear())) {
            performAutosave(campaign);
        }
    }

    @Override
    public void requestBeforeScenarioAutosave(final Campaign campaign) {
        Objects.requireNonNull(campaign);

        if (MekHQ.getMHQOptions().getAutosaveBeforeScenariosValue()) {
            performAutosave(campaign);
        }
    }

    @Override
    public void requestAfterScenarioAutosave(final Campaign campaign) {
        Objects.requireNonNull(campaign);

        if (MekHQ.getMHQOptions().getAutosaveAfterScenariosValue()) {
            performAutosave(campaign);
        }
    }

    @Override
    public void requestBeforeMissionEndAutosave(final Campaign campaign) {
        Objects.requireNonNull(campaign);

        if (MekHQ.getMHQOptions().getAutosaveBeforeMissionEndValue()) {
            performAutosave(campaign);
        }
    }

    private void performAutosave(final Campaign campaign) {
        try {
            Path directory = Path.of(getAutosaveDirectoryPath());
            File[] files = directory.toFile().listFiles();
            if (files == null) {
                LOGGER.error("Unable to read the autosave directory {}", directory);
                return;
            }

            cleanStaleAutosaves(files);
            Path target = directory.resolve(getAutosaveFilename(campaign, files));
            writeAutosave(campaign, target);
            rotateAutosaves(files);
        } catch (IOException | RuntimeException ex) {
            LOGGER.error(ex, "Unable to autosave the campaign");
        }
    }

    private void cleanStaleAutosaves(File[] files) {
        Instant cutoff = Instant.now().minus(STALE_TEMP_AGE);
        for (File file : files) {
            if (!TEMP_NAME.matcher(file.getName()).matches()) {
                continue;
            }
            Path path = file.toPath();
            try {
                if (!isStaleTemporaryFile(path, cutoff)) {
                    continue;
                }
                try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
                      FileLock lock = channel.tryLock()) {
                    if ((lock != null) && isStaleTemporaryFile(path, cutoff)) {
                        Files.deleteIfExists(path);
                    }
                }
            } catch (NoSuchFileException | OverlappingFileLockException ignored) {
                // Another autosave has moved the file or is still writing it in this JVM.
            } catch (IOException | SecurityException | UnsupportedOperationException ex) {
                LOGGER.warn(ex, "Unable to clean up stale temporary autosave {}", path);
            }
        }
    }

    private boolean isStaleTemporaryFile(Path path, Instant cutoff) throws IOException {
        BasicFileAttributes attributes = Files.readAttributes(path, BasicFileAttributes.class,
              LinkOption.NOFOLLOW_LINKS);
        return attributes.isRegularFile() && attributes.lastModifiedTime().toInstant().isBefore(cutoff);
    }

    private void writeAutosave(Campaign campaign, Path target) throws IOException {
        Path temporary = Files.createTempFile(target.getParent(), TEMP_PREFIX, ".tmp");
        try {
            if (!writeLockedAutosave(campaign, temporary)) {
                // On file systems without locks, keep the write out of the cleanup namespace.
                removeTemporaryFile(temporary);
                temporary = Files.createTempFile(target.getParent(), "autosave-", ".tmp");
                try (OutputStream output = Files.newOutputStream(temporary, LinkOption.NOFOLLOW_LINKS)) {
                    writeCampaign(campaign, output);
                }
            }
            Files.move(temporary, target);
        } catch (IOException | RuntimeException ex) {
            removeTemporaryFile(temporary);
            throw ex;
        }
    }

    private void removeTemporaryFile(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException | SecurityException | UnsupportedOperationException ex) {
            LOGGER.warn(ex, "Unable to remove temporary autosave {}", path);
        }
    }

    private boolean writeLockedAutosave(Campaign campaign, Path temporary) throws IOException {
        try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
            // Closing the channel releases the lock, including on a failed write.
            try {
                if (channel.tryLock() == null) {
                    return false;
                }
            } catch (IOException | UnsupportedOperationException ex) {
                LOGGER.warn(ex, "Cannot lock temporary autosave {}; using an untracked temporary file", temporary);
                return false;
            }
            writeCampaign(campaign, Channels.newOutputStream(channel));
            return true;
        }
    }

    private void writeCampaign(Campaign campaign, OutputStream output) throws IOException {
        PrintWriter writer = new PrintWriter(new GZIPOutputStream(output), false, StandardCharsets.UTF_8);
        try (writer) {
            campaign.writeToXML(writer, false);
        }
        // PrintWriter suppresses I/O errors, including failures while finishing the gzip stream.
        if (writer.checkError()) {
            throw new IOException("Failed to write the compressed campaign");
        }
    }

    /**
     * Finds the directory to autosave into: the saved campaigns directory, unless it no longer exists - such as after
     * loading a campaign from a folder that has since been deleted or moved - in which case the default campaigns
     * directory is used instead, created if need be, so autosaves are not silently lost.
     *
     * @return the path of the directory to autosave into
     *
     * @author Illiani
     * @since 0.51.01
     */
    private String getAutosaveDirectoryPath() {
        final String savesDirectoryPath = MekHQ.getCampaignsDirectory().getValue();
        if (!StringUtility.isNullOrBlank(savesDirectoryPath) && new File(savesDirectoryPath).isDirectory()) {
            return savesDirectoryPath;
        }

        final File defaultDirectory = new File(DEFAULT_CAMPAIGNS_DIRECTORY);
        if (!defaultDirectory.isDirectory() && !defaultDirectory.mkdirs()) {
            LOGGER.error("Unable to create the default campaigns directory {}", defaultDirectory.getAbsolutePath());
        }

        LOGGER.warn("The saved campaigns directory {} does not exist; autosaving to {} instead. Saving the campaign "
                          + "to an existing folder with Save As will set a new saved campaigns directory.",
              savesDirectoryPath,
              defaultDirectory.getAbsolutePath());
        return DEFAULT_CAMPAIGNS_DIRECTORY;
    }

    private String getAutosaveFilename(Campaign campaign, File[] files) throws CharacterCodingException {
        Set<String> existingNames = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (File file : files) {
            existingNames.add(file.getName());
        }

        String name = String.valueOf(campaign.getPlayerForce().getName());
        String forceName = MegaMekLabFileSaver.sanitizeFilename(name).replaceAll("[\\x00-\\x1F]", "_");
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(MHQConstants.FILENAME_DATE_FORMAT)
                                            .withLocale(MekHQ.getMHQOptions().getDateLocale());
        String suffix = "-" + campaign.getLocalDate().format(formatter) + ".cpnx.gz";
        int index = 1;
        String fileName;
        do {
            String prefix = String.format("Autosave-%d-", index++);
            int availableBytes = MAX_FILENAME_BYTES - (prefix + suffix).getBytes(StandardCharsets.UTF_8).length;
            fileName = prefix + truncateForceName(forceName, availableBytes) + suffix;
        } while (existingNames.contains(fileName));
        return fileName;
    }

    private String truncateForceName(String forceName, int availableBytes) throws CharacterCodingException {
        // The encoder stops before the first code point that does not fit, including surrogate pairs.
        CharBuffer input = CharBuffer.wrap(forceName);
        ByteBuffer output = ByteBuffer.allocate(availableBytes);
        CoderResult result = StandardCharsets.UTF_8.newEncoder().encode(input, output, true);
        if (result.isError()) {
            result.throwException();
        }
        return forceName.substring(0, input.position());
    }

    private void rotateAutosaves(File[] previousFiles) {
        List<File> autosaves = Arrays.stream(previousFiles)
                                     .filter(file -> AUTOSAVE_NAME.matcher(file.getName()).matches())
                                     .filter(file -> Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS))
                                     .sorted(Comparator.comparing(File::lastModified))
                                     .toList();
        int remaining = autosaves.size() + 1;
        int limit = MekHQ.getMHQOptions().getMaximumNumberOfAutoSavesValue();
        for (File file : autosaves) {
            if (remaining <= limit) {
                break;
            }
            if (file.delete()) {
                remaining--;
            } else {
                LOGGER.error("Unable to delete file {}", file.getName());
            }
        }
    }
}
