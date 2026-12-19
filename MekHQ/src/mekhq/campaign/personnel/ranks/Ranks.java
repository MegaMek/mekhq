/*
 * Copyright (c) 2009 - Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
 * Copyright (C) 2013-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.personnel.ranks;

import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.common.preference.PreferenceManager;
import megamek.logging.MMLogger;
import mekhq.MHQConstants;
import mekhq.campaign.Campaign;
import mekhq.campaign.personnel.enums.RankSystemType;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Ranks keeps track of all data-file loaded rank systems. It does not include the campaign rank system, if there is a
 * custom one there.
 */
public class Ranks {
    /**
     * The bundle holding the MegaMek Data licence header written above exported rank systems.
     *
     * <p>Shared with the Life Path exporter. It used to be a bundle of its own, and when that file was renamed the
     * key here moved but this name did not, so every export threw on the lookup after the XML declaration had gone out
     * and left the user's file with nothing else in it.</p>
     */
    private static final String RESOURCE_BUNDLE = "mekhq.resources.Legal";
    private static final MMLogger LOGGER = MMLogger.create(Ranks.class);

    // region Variable Declarations
    public static final String DEFAULT_SYSTEM_CODE = "SSLDF";

    private static Map<String, RankSystem> rankSystems;
    // endregion Variable Declarations

    // region Constructors
    private Ranks() {
        // This Class should never be constructed
    }
    // endregion Constructors

    // region Getters/Setters
    public static Map<String, RankSystem> getRankSystems() {
        return rankSystems;
    }

    protected static void setRankSystems(final Map<String, RankSystem> rankSystems) {
        Ranks.rankSystems = rankSystems;
    }

    public static @Nullable RankSystem getRankSystemFromCode(final String code) {
        final RankSystem ranks = getRankSystems().get(code);
        return (ranks == null) ? getRankSystems().get(DEFAULT_SYSTEM_CODE) : ranks;
    }

    /**
     * Finds a rank system by code, checking the campaign's own rank system first.
     *
     * <p>A rank system imported through Campaign Options is stored only on the campaign, never in the global list
     * that {@link #getRankSystemFromCode(String)} searches. Looked up there, its code misses and falls back to the
     * default system, so a person told to use the campaign's custom system would land on the default one instead.</p>
     *
     * @param code               the rank system code to find
     * @param campaignRankSystem the campaign's rank system, or {@code null} to search only the global list
     *
     * @return the campaign's rank system when the code is its code; otherwise the global system with that code, or
     *       the default system when no global system has it
     */
    public static @Nullable RankSystem getRankSystemFromCode(final String code,
          final @Nullable RankSystem campaignRankSystem) {
        if ((campaignRankSystem != null) && campaignRankSystem.getCode().equals(code)) {
            return campaignRankSystem;
        }
        return getRankSystemFromCode(code);
    }
    // endregion Getters/Setters

    // region File I/O
    public static void exportRankSystemsToFile(final @Nullable File file, final RankSystem rankSystem) {
        if (file == null) {
            return;
        }

        final List<RankSystem> rankSystems = new ArrayList<>(getRankSystems().values());
        if (!getRankSystems().containsKey(rankSystem.getCode())) {
            rankSystems.add(rankSystem);
        }
        exportRankSystemsToFile(file, rankSystems);
    }

    public static void exportRankSystemsToFile(@Nullable File file,
          final Collection<RankSystem> rankSystems) {
        if (file == null) {
            return;
        }
        String path = file.getPath();
        if (!path.endsWith(".xml")) {
            path += ".xml";
            file = new File(path);
        }
        // Everything that can fail is resolved before the file is opened for writing. Opening it first truncates
        // it, and a failure part-way through then leaves the user with an empty rank systems file.
        String year = String.valueOf(LocalDate.now().getYear());
        String legalStatement = getFormattedTextAt(RESOURCE_BUNDLE, "Legal.legalStatement", year).trim();

        // The suite release ships without MekHQ's userdata folders, so the user data rank systems file is often
        // written into a folder that does not exist yet. Opening it then fails, the user's custom rank systems are
        // never saved, and on reload the campaign falls back to the default rank system.
        File parentDirectory = file.getAbsoluteFile().getParentFile();
        if ((parentDirectory != null) && !parentDirectory.isDirectory() && !parentDirectory.mkdirs()) {
            LOGGER.error("Unable to create the folder for {} to export rank systems into", file.getName());
            return;
        }

        int indent = 0;
        try (OutputStream fileOutputStream = new FileOutputStream(file);
              OutputStream outputStream = new BufferedOutputStream(fileOutputStream);
              OutputStreamWriter osw = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8);
              PrintWriter writer = new PrintWriter(osw)) {
            // Then save it out to that file.
            writer.println("<?xml version=\"1.0\" encoding=\"UTF-8\"?>");
            writer.println(legalStatement);

            MHQXMLUtility.writeSimpleXMLOpenTag(writer, indent++, "rankSystems", "version", MHQConstants.VERSION);
            for (final RankSystem rankSystem : rankSystems) {
                rankSystem.writeToXML(writer, indent, true);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(writer, --indent, "rankSystems");
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }
    }

    public static void initializeRankSystems() {
        LOGGER.info("Starting Rank Systems XML load...");
        setRankSystems(new HashMap<>());
        final RankValidator rankValidator = new RankValidator();
        for (final RankSystemType type : RankSystemType.values()) {
            if (type.isCampaign()) {
                continue;
            }
            final List<RankSystem> rankSystems = loadRankSystemsFromFile(new File(type.getFilePath()), type);
            if (type.isUserData()) {
                String userDir = PreferenceManager.getClientPreferences().getUserDir();
                if (!userDir.isBlank() && new File(userDir).isDirectory()) {
                    File userDirRanks = new File(userDir + "/" + MHQConstants.RANKS_FILE_PATH);
                    if (userDirRanks.exists()) {
                        rankSystems.addAll(
                              loadRankSystemsFromFile(new File(userDir + "/" + MHQConstants.RANKS_FILE_PATH), type));
                    }
                }
            }
            for (final RankSystem rankSystem : rankSystems) {
                if (rankValidator.validate(rankSystem, true)) {
                    getRankSystems().put(rankSystem.getCode(), rankSystem);
                }
            }
        }

        if (!getRankSystems().containsKey(DEFAULT_SYSTEM_CODE)) {
            LOGGER.error("Error: Unable to Load the default rank system {}. This is likely due to a missing ranks " +
                               "directory Please report to the MegaMek Team.", DEFAULT_SYSTEM_CODE);

            // In the event that we have failed to load any Rank Systems we're going to load in an empty placeholder
            // System. This ensures that we do not have a null RankSystems array and also don't have to deal with
            // adding null handlers across the entire mhq codebase. This placeholder was made necessary due to the
            // major data overhaul that occurred in 2025. - Illiani, Sep 25 2025
            getRankSystems().put(DEFAULT_SYSTEM_CODE,
                  new RankSystem(DEFAULT_SYSTEM_CODE, "Unknown", "", RankSystemType.DEFAULT));
            return;
        }

        LOGGER.info("Completed Rank System XML Load");
    }

    public static void reinitializeRankSystems(final Campaign campaign) {
        // Initialization is set up so that it will clear what exists
        initializeRankSystems();

        // Then, we need to check and fix any issues that may arise from the file load
        final RankValidator rankValidator = new RankValidator();
        rankValidator.checkAssignedRankSystems(campaign);
        campaign.getPlayerForce().getHumanResources().getPersonnel().forEach(rankValidator::checkPersonRank);
    }

    public static List<RankSystem> loadRankSystemsFromFile(final @Nullable File file,
          final RankSystemType type) {
        if (file == null) {
            return new ArrayList<>();
        }

        final Document xmlDoc;

        try (InputStream is = new FileInputStream(file)) {
            xmlDoc = MHQXMLUtility.newSafeDocumentBuilder().parse(is);
        } catch (Exception e) {
            LOGGER.error("", e);
            return new ArrayList<>();
        }

        final Element element = xmlDoc.getDocumentElement();
        element.normalize();
        final Version version = new Version(element.getAttribute("version"));
        final NodeList nl = element.getChildNodes();
        final List<RankSystem> rankSystems = new ArrayList<>();
        for (int x = 0; x < nl.getLength(); x++) {
            final Node wn = nl.item(x);

            if (!wn.getParentNode().equals(element) || (wn.getNodeType() != Node.ELEMENT_NODE)) {
                continue;
            }

            if (wn.getNodeName().equalsIgnoreCase("rankSystem") && wn.hasChildNodes()) {
                final RankSystem rankSystem = RankSystem.generateInstanceFromXML(wn.getChildNodes(), version, true,
                      type);
                if (rankSystem != null) {
                    rankSystems.add(rankSystem);
                }
            }
        }
        return rankSystems;
    }
    // endregion File I/O
}
