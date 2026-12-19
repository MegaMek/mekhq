/*
 * Copyright (C) 2025 The MegaMek Team. All Rights Reserved.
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
package mekhq.gui.dialog;

import static java.lang.Math.max;
import static java.lang.Math.round;
import static megamek.client.ui.util.UIUtil.scaleForGUI;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;

import jakarta.annotation.Nullable;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.JumpPath;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.mission.contract.contractGeneration.ChaosContractDeterminationScale;
import mekhq.campaign.mission.utilities.TransportCostCalculations;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogNotification;

/**
 * Dialog showing what the force's jumps cost and why: the cost of one jump for a force of its Scale, how much of its
 * transport it has to hire, and the transport it lacks.
 *
 * @author Illiani
 * @since 0.50.10
 */
public class JumpCostsSummary {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.TransportCostCalculations";
    private static final int PADDING = scaleForGUI(10);
    private static final Color SECTION_DIVIDER = new Color(35, 66, 82);

    private final TransportCostCalculations calculations;

    /**
     * Shows the jump cost summary for the given calculations.
     *
     * @param campaign     the campaign that owns the immersive dialog
     * @param calculations the transport calculations for the traveling force
     * @param path         the route being planned or travelled, used to show its total cost; may be {@code null}
     *
     * @author Illiani
     * @since 0.50.10
     */
    public JumpCostsSummary(Campaign campaign, TransportCostCalculations calculations, @Nullable JumpPath path) {
        this.calculations = calculations;
        calculations.calculateRequirements();

        JPanel report = new JPanel();
        report.setLayout(new BoxLayout(report, BoxLayout.Y_AXIS));
        report.setOpaque(false);
        report.add(getJumpCostSummary(campaign, path));
        report.add(getCargoAndPassengersSummary());
        JPanel unitsSummary = getUnitsSummary();
        if (unitsSummary != null) {
            report.add(unitsSummary);
        }
        report.add(getDropShipSummary());

        JPanel mainPanel = new JPanel(new BorderLayout());
        mainPanel.setOpaque(false);
        mainPanel.add(report, BorderLayout.CENTER);

        new ImmersiveDialogNotification(campaign,
              getTextAt(RESOURCE_BUNDLE, "TransportCostCalculations.report.message"),
              null,
              mainPanel,
              true);
    }

    /**
     * @return the section working out the cost of a jump: the travel Scale, the cost of one jump for a force that owns
     *       no transport, the transport need, the resulting cost of one jump, the flat fee paid once per journey and the
     *       cost of the route
     */
    private JPanel getJumpCostSummary(Campaign campaign, @Nullable JumpPath path) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        JPanel summary = createSection(getTextAt(RESOURCE_BUNDLE, "TransportCostCalculations.report.header.all"));

        boolean useFractionalScale = campaignOptions.get(CampaignOption.USE_FRACTIONAL_SCALE);
        String travelScale = ChaosContractDeterminationScale.formatScale(calculations.getTravelScale(campaignOptions),
              useFractionalScale);
        addEntry(summary, "TransportCostCalculations.report.entry.travelScale", travelScale);
        addEntry(summary, "TransportCostCalculations.report.entry.baseCostPerJump",
              calculations.getBaseCostPerJump(campaignOptions).toAmountString());
        addEntry(summary, "TransportCostCalculations.report.entry.transportNeed",
              (int) round(calculations.getTransportNeed() * 100));
        addEntry(summary, "TransportCostCalculations.report.entry.costPerJump",
              calculations.getCostPerJump(campaignOptions).toAmountString());
        addEntry(summary, "TransportCostCalculations.report.entry.journeyFee",
              calculations.getJourneyFee(campaignOptions).toAmountString());

        int jumps = (path == null) ? 0 : path.getJumps();
        if (jumps > 0) {
            if (isActiveRoute(campaign, path)) {
                // The journey fee was paid when the force set out
                addEntry(summary, "TransportCostCalculations.report.entry.remainingRouteCost", jumps,
                      calculations.calculateRemainingJourneyCost(campaignOptions, jumps).toAmountString());
            } else {
                addEntry(summary, "TransportCostCalculations.report.entry.routeCost", jumps,
                      calculations.calculateJourneyCost(campaignOptions, jumps).toAmountString());
            }
        }

        if (!campaignOptions.get(CampaignOption.PAY_FOR_TRANSPORT)) {
            summary.add(Box.createVerticalStrut(PADDING / 2));
            addEntry(summary, "TransportCostCalculations.report.entry.transportNotCharged");
        }
        return summary;
    }

    /**
     * @return whether {@code path} is the route the force is travelling now, rather than one being planned
     */
    private static boolean isActiveRoute(Campaign campaign, JumpPath path) {
        AbstractLocation currentLocation = campaign.getPlayerForce().getForceDetachment().getCurrentLocation();
        return (currentLocation != null) && (currentLocation.getJumpPath() == path);
    }

    private JPanel getCargoAndPassengersSummary() {
        JPanel summary = createSection(getTextAt(RESOURCE_BUNDLE, "TransportCostCalculations.report.header.cargo"));
        addEntry(summary, "TransportCostCalculations.report.entry.requiredSpace",
              (int) round(calculations.getAdditionalCargoSpaceRequired()));
        addEntry(summary, "TransportCostCalculations.report.entry.passengerBays",
              calculations.getAdditionalPassengerBaysRequired());
        return summary;
    }

    /**
     * @return the bays the force lacks for each kind of unit, or {@code null} if it lacks none
     */
    private @Nullable JPanel getUnitsSummary() {
        JPanel summary = createSection(getTextAt(RESOURCE_BUNDLE, "TransportCostCalculations.report.header.units"));
        boolean hasContents = addBaysEntry(summary, "smallCraft", calculations.getAdditionalSmallCraftBaysRequired());
        hasContents |= addBaysEntry(summary, "asf", calculations.getAdditionalASFBaysRequired());
        hasContents |= addBaysEntry(summary, "mek", calculations.getAdditionalMekBaysRequired());
        hasContents |= addBaysEntry(summary, "superHeavyVehicle",
              calculations.getAdditionalSuperHeavyVehicleBaysRequired());
        hasContents |= addBaysEntry(summary, "heavyVehicle", calculations.getAdditionalHeavyVehicleBaysRequired());
        hasContents |= addBaysEntry(summary, "lightVehicle", calculations.getAdditionalLightVehicleBaysRequired());
        hasContents |= addBaysEntry(summary, "protoMek", calculations.getAdditionalProtoMekBaysRequired());
        hasContents |= addBaysEntry(summary, "battleArmor", calculations.getAdditionalBattleArmorBaysRequired());
        hasContents |= addBaysEntry(summary, "infantry", calculations.getAdditionalInfantryBaysRequired());
        hasContents |= addBaysEntry(summary, "other", calculations.getOtherUnitCount());
        return hasContents ? summary : null;
    }

    private static boolean addBaysEntry(JPanel panel, String bayType, int requiredBays) {
        if (requiredBays <= 0) {
            return false;
        }
        addEntry(panel, "TransportCostCalculations.report.entry." + bayType, requiredBays);
        return true;
    }

    private JPanel getDropShipSummary() {
        JPanel summary = createSection(getTextAt(RESOURCE_BUNDLE,
              "TransportCostCalculations.report.header.dropShipHiring"));
        addEntry(summary, "TransportCostCalculations.report.entry.totalBays",
              calculations.getTotalAdditionalBaysRequired());

        int requiredCargoDropShips = calculations.getRequiredCargoDropShips();
        addEntry(summary, "TransportCostCalculations.report.entry.regularDropShips",
              max(0, calculations.getAdditionalDropShipsRequired() - requiredCargoDropShips));
        addEntry(summary, "TransportCostCalculations.report.entry.cargoDropShips", requiredCargoDropShips);
        addEntry(summary, "TransportCostCalculations.report.entry.collars",
              calculations.getAdditionalCollarsRequired());
        return summary;
    }

    private static void addEntry(JPanel panel, String key, Object... args) {
        JLabel label = new JLabel(getFormattedTextAt(RESOURCE_BUNDLE, key, args));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(label);
    }

    private static JPanel createSection(String title) {
        JPanel section = new JPanel();
        section.setLayout(new BoxLayout(section, BoxLayout.Y_AXIS));
        section.setOpaque(false);
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        section.setBorder(BorderFactory.createCompoundBorder(
              BorderFactory.createMatteBorder(1, 0, 0, 0, SECTION_DIVIDER),
              BorderFactory.createEmptyBorder(PADDING, 0, PADDING, 0)));
        JLabel heading = new JLabel(title);
        heading.setAlignmentX(Component.LEFT_ALIGNMENT);
        section.add(heading);
        section.add(Box.createVerticalStrut(PADDING / 2));
        return section;
    }
}
