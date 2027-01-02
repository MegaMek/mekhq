/*
 * Copyright (c) 2011 Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
 * Copyright (C) 2013-2025 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign;

import java.io.PrintWriter;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.common.units.Entity;
import megamek.common.units.KillCredit;
import megamek.logging.MMLogger;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * A kill record
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class Kill {
    private UUID pilotId;
    private LocalDate date;
    private String killed;
    private int victimId = Entity.NONE;
    private String killer;
    private UUID missionId;
    private int scenarioId = 0;
    private int forceId = 0;
    private long unitType = 0;

    private static final MMLogger logger = MMLogger.create(Kill.class);

    public Kill() {
    }

    public Kill(UUID id, String kill, String killer, LocalDate d, UUID missionId, int scenarioId, int forceId,
          long unitType) {
        pilotId = id;
        this.killed = kill;
        this.killer = killer;
        date = d;
        this.missionId = missionId;
        this.scenarioId = scenarioId;
        this.forceId = forceId;
        this.unitType = unitType;
    }

    Kill(UUID pilotId, KillCredit credit, String killer, LocalDate date, @Nullable UUID missionId, int scenarioId,
          int forceId, long unitType) {
        this(pilotId, credit.victimName(), killer, date, missionId, scenarioId, forceId, unitType);
        victimId = credit.victimId();
    }

    public UUID getPilotId() {
        return pilotId;
    }

    public void setPilotId(UUID id) {
        pilotId = id;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate d) {
        date = d;
    }

    public String getWhatKilled() {
        return killed;
    }

    public void setWhatKilled(String s) {
        killed = s;
    }

    public String getKilledByWhat() {
        return killer;
    }

    public void setKilledByWhat(String s) {
        killer = s;
    }

    public @Nullable UUID getMissionId() {
        return missionId;
    }

    public void setMissionId(@Nullable UUID id) {
        missionId = id;
    }

    public int getScenarioId() {
        return scenarioId;
    }

    public void setScenarioId(int id) {
        scenarioId = id;
    }

    public int getForceId() {
        return forceId;
    }

    public void setForceId(final int id) {
        forceId = id;
    }

    /**
     * A destroyed unit counts once for its formation, even when every crew member gets a kill entry. Game IDs are
     * unique only within a battle. Manual entries and older saves without a victim ID retain the name-based key.
     *
     * @return the shared key for all crew credits for this victory
     */
    public String getAwardIdentifier() {
        if (victimId != Entity.NONE) {
            return missionId + ":" + scenarioId + ":" + victimId;
        }
        return killed + missionId + scenarioId + forceId + unitType;
    }

    /**
     * @return the long corresponding to the Entity type killed, or -1 if the kill does not have a unit type logged
     */

    public long getUnitType() {
        return unitType;
    }

    public void setUnitType(final long type) {
        unitType = type;
    }

    public static Kill generateInstanceFromXML(Node wn, Version version) {
        Kill retVal = null;
        try {
            retVal = new Kill();
            NodeList nl = wn.getChildNodes();

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);
                if (wn2.getNodeName().equalsIgnoreCase("killed")) {
                    retVal.killed = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("pilotId")) {
                    retVal.pilotId = UUID.fromString(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("killer")) {
                    retVal.killer = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("date")) {
                    retVal.date = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("missionId")) {
                    retVal.missionId = parseMissionId(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("scenarioId")) {
                    retVal.scenarioId = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("unitType")) {
                    retVal.unitType = Long.parseLong(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("forceId")) {
                    retVal.forceId = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("victimId")) {
                    retVal.victimId = Integer.parseInt(wn2.getTextContent().trim());
                }
            }
        } catch (Exception ex) {
            // apparently either the class name was invalid...
            // Or the listed name doesn't exist.
            // Doh!
            logger.error("", ex);
        }
        return retVal;
    }

    /**
     * Parses a kill's mission id for backward compatibility.
     *
     * <p>Missions are now identified by {@link UUID}. Saves written before that change stored the mission id as a
     * plain integer, which is not a valid {@link UUID}. Rather than throwing (and aborting the rest of the kill's
     * parse), a non-UUID value yields {@code null} here; the campaign loader detects that and re-hooks the kill to the
     * contract the legacy mission was converted into, so no linkage is lost.</p>
     *
     * @param text the raw {@code missionId} element text
     *
     * @return the parsed {@link UUID}, or {@code null} for a blank or legacy integer value (to be re-hooked on load)
     */
    private static @Nullable UUID parseMissionId(final String text) {
        if ((text == null) || text.isBlank()) {
            return null;
        }

        try {
            return UUID.fromString(text.trim());
        } catch (IllegalArgumentException ex) {
            // Legacy integer id; the loader re-hooks it to the converted contract. Not logged here to avoid per-kill
            // noise - the loader reports a single re-hook summary instead.
            return null;
        }
    }

    public void writeToXML(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "kill");
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "pilotId", pilotId);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "killed", killed);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "killer", killer);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "date", date);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "missionId", missionId);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "scenarioId", scenarioId);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "forceId", forceId);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "unitType", unitType);
        if (victimId != Entity.NONE) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "victimId", victimId);
        }
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "kill");
    }

    @Override
    public Kill clone() {
        Kill copy = new Kill(pilotId, killed, killer, date, missionId, scenarioId, forceId, unitType);
        copy.victimId = victimId;
        return copy;
    }
}
