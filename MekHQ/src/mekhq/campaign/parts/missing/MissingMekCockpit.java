/*
 * Copyright (c) 2009 Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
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
package mekhq.campaign.parts.missing;

import java.io.PrintWriter;

import jakarta.annotation.Nullable;
import megamek.common.CriticalSlot;
import megamek.common.TechAdvancement;
import megamek.common.units.Entity;
import megamek.common.units.Mek;
import megamek.logging.MMLogger;
import mekhq.campaign.Campaign;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.enums.PartRepairType;
import mekhq.campaign.parts.meks.MekCockpit;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class MissingMekCockpit extends MissingPart {
    private static final MMLogger LOGGER = MMLogger.create(MissingMekCockpit.class);

    private int type;
    protected boolean isClan;

    public MissingMekCockpit() {
        this(0, Mek.COCKPIT_STANDARD, false, null);
    }

    public MissingMekCockpit(int tonnage, int t, boolean isClan, Campaign c) {
        super(tonnage, c);
        this.type = t;
        this.isClan = isClan;
        this.name = Mek.getCockpitDisplayString(type);
    }

    @Override
    public int getBaseTime() {
        return 300;
    }

    @Override
    public int getDifficulty() {
        return 0;
    }

    @Override
    public double getTonnage() {
        return switch (type) {
            case Mek.COCKPIT_SMALL -> 2.0;
            case Mek.COCKPIT_TORSO_MOUNTED,
                 Mek.COCKPIT_DUAL,
                 Mek.COCKPIT_SUPERHEAVY,
                 Mek.COCKPIT_SUPERHEAVY_INDUSTRIAL,
                 Mek.COCKPIT_TRIPOD,
                 Mek.COCKPIT_TRIPOD_INDUSTRIAL,
                 Mek.COCKPIT_INTERFACE,
                 Mek.COCKPIT_QUADVEE -> 4.0;
            case Mek.COCKPIT_PRIMITIVE,
                 Mek.COCKPIT_PRIMITIVE_INDUSTRIAL,
                 Mek.COCKPIT_SUPERHEAVY_TRIPOD,
                 Mek.COCKPIT_SUPERHEAVY_TRIPOD_INDUSTRIAL,
                 Mek.COCKPIT_SMALL_COMMAND_CONSOLE -> 5.0;
            case Mek.COCKPIT_COMMAND_CONSOLE -> 6.0;
            case Mek.COCKPIT_SUPERHEAVY_COMMAND_CONSOLE -> 7.0;
            default -> 3.0;
        };
    }

    @Override
    public void writeToXML(final PrintWriter pw, int indent) {
        indent = writeToXMLBegin(pw, indent);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "type", type);
        writeToXMLEnd(pw, indent);
    }

    @Override
    protected void loadFieldsFromXmlNode(Node wn) {
        NodeList nl = wn.getChildNodes();

        for (int x = 0; x < nl.getLength(); x++) {
            Node wn2 = nl.item(x);

            try {
                // The type is saved as "type"; it was read from "small", so a missing cockpit of any other type came
                // back from a save as a standard one. "small" is still read in case an older save wrote it.
                boolean isTypeNode = wn2.getNodeName().equalsIgnoreCase("type")
                      || wn2.getNodeName().equalsIgnoreCase("small");
                if (isTypeNode) {
                    type = Integer.parseInt(wn2.getTextContent());
                }
            } catch (Exception exception) {
                LOGGER.error("", exception);
            }
        }
    }

    @Override
    public boolean isAcceptableReplacement(Part part, boolean refit) {
        return part instanceof MekCockpit && ((MekCockpit) part).getType() == type;
    }

    public int getType() {
        return type;
    }

    @Override
    public boolean isClan() {
        return isClan;
    }

    @Override
    public @Nullable String checkFixable() {
        if (null == unit) {
            return null;
        }
        final Entity entity = unit.getEntity();
        if (entity == null) {
            return null;
        }
        for (int location = 0; location < entity.locations(); location++) {
            if (entity.getNumberOfCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.SYSTEM_COCKPIT, location) > 0) {
                if (unit.isLocationBreached(location)) {
                    return entity.getLocationName(location) + " is breached.";
                } else if (unit.isLocationDestroyed(location)) {
                    return entity.getLocationName(location) + " is destroyed.";
                } else if (unit.isLocationBlownOff(location)) {
                    return entity.getLocationName(location) + " is blown off.";
                }
            }
        }
        return null;
    }

    @Override
    public Part getNewPart() {
        return new MekCockpit(getUnitTonnage(), type, isClan, campaign);
    }

    @Override
    public void updateConditionFromPart() {
        if (null != unit) {
            unit.destroySystem(CriticalSlot.TYPE_SYSTEM, Mek.SYSTEM_COCKPIT);
        }
    }

    @Override
    public String getLocationName() {
        return null;
    }

    @Override
    public int getLocation() {
        if (type == Mek.COCKPIT_TORSO_MOUNTED) {
            return Mek.LOC_CENTER_TORSO;
        } else {
            return Mek.LOC_HEAD;
        }
    }

    @Override
    public TechAdvancement getTechAdvancement() {
        return Mek.getCockpitTechAdvancement(type);
    }

    @Override
    public PartRepairType getMRMSOptionType() {
        return PartRepairType.ELECTRONICS;
    }
}
