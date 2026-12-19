/*
 * Copyright (C) 2020-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.gui;

import static megamek.client.ui.util.UIUtil.scaleForGUI;
import static mekhq.campaign.enums.DailyReportType.*;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.ResourceBundle;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;

import jakarta.annotation.Nullable;
import megamek.client.ui.util.ClickableLabel;
import megamek.client.ui.util.UIUtil;
import megamek.common.enums.SkillLevel;
import megamek.common.event.Subscribe;
import megamek.common.ui.EnhancedTabbedPane;
import megamek.common.ui.FastJScrollPane;
import megamek.utilities.ImageUtilities;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.CampaignSummary;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.dailyReportLog.DailyReportLog;
import mekhq.campaign.enums.DailyReportType;
import mekhq.campaign.events.AcquisitionEvent;
import mekhq.campaign.events.BulkGenerationCompletedEvent;
import mekhq.campaign.events.NewDayEvent;
import mekhq.campaign.events.OptionsChangedEvent;
import mekhq.campaign.events.ProcurementEvent;
import mekhq.campaign.events.ReportEvent;
import mekhq.campaign.events.TransitCompleteEvent;
import mekhq.campaign.events.assets.AssetEvent;
import mekhq.campaign.events.loans.LoanEvent;
import mekhq.campaign.events.missions.MissionEvent;
import mekhq.campaign.events.persons.PersonEvent;
import mekhq.campaign.events.scenarios.ScenarioEvent;
import mekhq.campaign.events.transactions.TransactionEvent;
import mekhq.campaign.events.units.UnitEvent;
import mekhq.campaign.events.units.UnitRefitEvent;
import mekhq.campaign.finances.FinancialReport;
import mekhq.campaign.finances.Money;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.report.CargoReport;
import mekhq.campaign.report.HangarReport;
import mekhq.campaign.report.PersonnelReport;
import mekhq.campaign.report.TransportReport;
import mekhq.campaign.reputation.chaosReputation.ChaosReputation;
import mekhq.campaign.work.IAcquisitionWork;
import mekhq.gui.adapter.ProcurementTableMouseAdapter;
import mekhq.gui.baseComponents.roundedComponents.RoundedJButton;
import mekhq.gui.baseComponents.roundedComponents.RoundedLineBorder;
import mekhq.gui.dialog.AcquisitionsDialog;
import mekhq.gui.dialog.DiplomacyReport;
import mekhq.gui.dialog.PartsReportDialog;
import mekhq.gui.dialog.ShoppingListPriorityDialog;
import mekhq.gui.dialog.factionStanding.FactionStandingReport;
import mekhq.gui.dialog.reportDialogs.CargoReportDialog;
import mekhq.gui.dialog.reportDialogs.ChaosReputationReportDialog;
import mekhq.gui.dialog.reportDialogs.HangarReportDialog;
import mekhq.gui.dialog.reportDialogs.PersonnelReportDialog;
import mekhq.gui.dialog.reportDialogs.ReputationReportDialog;
import mekhq.gui.dialog.reportDialogs.TransportReportDialog;
import mekhq.gui.enums.MHQTabType;
import mekhq.gui.model.ProcurementTableModel;
import mekhq.gui.panels.TutorialHyperlinkPanel;
import mekhq.gui.sorter.FormattedNumberSorter;
import mekhq.gui.sorter.TargetSorter;
import mekhq.service.mrms.MRMSService;
import mekhq.utilities.ReportingUtilities;

/**
 * Collates important information about the campaign and displays it, along with some actionable buttons
 */
public final class CommandCenterTab extends CampaignGuiTab {

    // basic info panel
    private JPanel panInfo;
    private ClickableLabel lblRating;
    private JLabel lblExperience;
    private JLabel lblUnitWeight;
    private ClickableLabel lblPersonnel;
    private JLabel lblHRCapacity;
    private JLabel lblMissionSuccess;
    private ClickableLabel lblComposition;
    private JLabel lblRepairStatus;
    private ClickableLabel lblTransportCapacity;
    private ClickableLabel lblCargoSummary;
    private JLabel lblFacilityCapacities;

    // faction panel
    private JPanel panFaction;

    // objectives panel
    private JPanel panObjectives;
    JList<String> listObjectives;

    // daily report
    private EnhancedTabbedPane tabLogs;
    private DailyReportLogPanel pnlGeneralLog;
    private DailyReportLogPanel pnlSkillLog;
    private DailyReportLogPanel pnlBattleLog;
    private DailyReportLogPanel pnlPoliticsLog;
    private DailyReportLogPanel pnlPersonnelLog;
    private DailyReportLogPanel pnlMedicalLog;
    private DailyReportLogPanel pnlFinancesLog;
    private DailyReportLogPanel pnlAcquisitionsLog;
    private DailyReportLogPanel pnlTechnicalLog;
    private DailyReportLogPanel pnlAggregateLog;

    private boolean logNagActiveGeneral = false;
    private boolean logNagActiveBattle = false;
    private boolean logNagActivePolitics = false;
    private boolean logNagActivePersonnel = false;
    private boolean logNagActiveMedical = false;
    private boolean logNagActiveFinances = false;
    private boolean logNagActiveAcquisitions = false;
    private boolean logNagActiveTechnical = false;
    private boolean logNagActiveSkillChecks = false;
    private boolean logNagActiveAggregateChecks = false;

    // procurement table
    private JPanel panProcurement;
    private JTable procurementTable;
    private JLabel procurementTotalCostLabel;
    private ProcurementTableModel procurementModel;
    private RoundedJButton btnChangePriority;
    private RoundedJButton btnPauseProcurement;
    private RoundedJButton btnResumeProcurement;
    private RoundedJButton btnMRMSInstant;

    private JLabel lblIcon;

    @Deprecated(since = "0.50.10", forRemoval = true)
    private static final ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.CampaignGUI",
          MekHQ.getMHQOptions().getLocale());

    private static final String RESOURCE_BUNDLE = "mekhq.resources.CampaignGUI";

    /**
     * @param gui  a {@link CampaignGUI} object that this tab is a component of
     * @param name a <code>String</code> giving the name of this tab
     */
    public CommandCenterTab(CampaignGUI gui, String name) {
        super(gui, name);
    }

    //region Getters/Setters
    public DailyReportLogPanel getGeneralLog() {
        return pnlGeneralLog;
    }

    public DailyReportLogPanel getSkillLog() {
        return pnlSkillLog;
    }

    public DailyReportLogPanel getBattleLog() {
        return pnlBattleLog;
    }

    public DailyReportLogPanel getPoliticsLog() {
        return pnlPoliticsLog;
    }

    public DailyReportLogPanel getPersonnelLog() {
        return pnlPersonnelLog;
    }

    public DailyReportLogPanel getMedicalLog() {
        return pnlMedicalLog;
    }

    public DailyReportLogPanel getFinancesLog() {
        return pnlFinancesLog;
    }

    public DailyReportLogPanel getAcquisitionsLog() {
        return pnlAcquisitionsLog;
    }

    public DailyReportLogPanel getTechnicalLog() {
        return pnlTechnicalLog;
    }

    public DailyReportLogPanel getAggregateLog() {
        return pnlAggregateLog;
    }
    //endregion Getters/Setters

    /**
     * initialize the contents and layout of the tab
     */
    @Override
    public void initTab() {
        JPanel panCommand = new JPanel(new GridBagLayout());

        initInfoPanel();
        initFactionPanel();
        initLogPanel();
        initProcurementPanel();
        initObjectivesPanel();

        /* Set overall layout */
        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridheight = 2;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 1.0;
        panCommand.add(tabLogs, gridBagConstraints);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridheight = 1;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        panCommand.add(panProcurement, gridBagConstraints);
        gridBagConstraints.gridx = 3;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.1;
        panCommand.add(panObjectives, gridBagConstraints);
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        panCommand.add(panInfo, gridBagConstraints);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        panCommand.add(panFaction, gridBagConstraints);

        JPanel pnlTutorial = new TutorialHyperlinkPanel("commandCenterTab.keyText");

        setLayout(new BorderLayout());
        add(panCommand, BorderLayout.CENTER);
        add(pnlTutorial, BorderLayout.SOUTH);
    }

    /**
     * Retrieves the campaign's main faction icon and scales it to a uniform display size.
     *
     * <p>This method obtains the image associated with the current campaign's faction and scales it proportionally
     * to a width or height of 150 pixels (whichever is larger), preserving aspect ratio, for consistent display in the
     * UI.</p>
     *
     * @return a {@link ImageIcon} representing the scaled campaign faction icon
     *
     * @author Illiani
     * @since 0.50.07
     */
    private ImageIcon getAndScaleCampaignIcon() {
        ImageIcon icon = getCampaign().getCampaignFactionIcon();
        icon = ImageUtilities.scaleImageIcon(icon, 150, true);
        return icon;
    }

    private void initInfoPanel() {
        panInfo = new JPanel(new GridBagLayout());
        GridBagConstraints gridBagConstraints;
        int y = 0;

        /* Unit Rating */
        JLabel lblRatingHead = new JLabel(resourceMap.getString("lblRating.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 1, 5);
        panInfo.add(lblRatingHead, gridBagConstraints);
        lblRating = new ClickableLabel(evt -> {
            if (getCampaignOptions().get(CampaignOption.USE_CHAOS_REPUTATION)) {
                new ChaosReputationReportDialog(getCampaignGui().getFrame(), getCampaign()).setVisible(true);
            } else {
                new ReputationReportDialog(getCampaignGui().getFrame(), getCampaign()).setVisible(true);
            }
        });
        lblRating.setHyperlinkMode(true);
        lblRatingHead.setLabelFor(lblRating);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblRating, gridBagConstraints);

        JLabel lblExperienceHead = new JLabel(resourceMap.getString("lblExperience.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(1, 5, 1, 5);
        panInfo.add(lblExperienceHead, gridBagConstraints);
        lblExperience = new JLabel();
        lblExperienceHead.setLabelFor(lblExperience);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblExperience, gridBagConstraints);

        JLabel lblUnitWeightHead = new JLabel(resourceMap.getString("lblUnitWeight.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(1, 5, 1, 5);
        panInfo.add(lblUnitWeightHead, gridBagConstraints);
        lblUnitWeight = new JLabel(getCampaign().getCampaignSummary().getUnitWeightReport());
        lblUnitWeightHead.setLabelFor(lblUnitWeight);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblUnitWeight, gridBagConstraints);

        JLabel lblMissionSuccessHead = new JLabel(resourceMap.getString("lblMissionSuccess.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(1, 5, 1, 5);
        panInfo.add(lblMissionSuccessHead, gridBagConstraints);
        lblMissionSuccess = new JLabel();
        lblMissionSuccessHead.setLabelFor(lblMissionSuccess);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblMissionSuccess, gridBagConstraints);

        JLabel lblPersonnelHead = new JLabel(resourceMap.getString("lblPersonnel.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(1, 5, 1, 5);
        panInfo.add(lblPersonnelHead, gridBagConstraints);
        lblPersonnel = new ClickableLabel(
              evt -> new PersonnelReportDialog(getCampaignGui().getFrame(),
                    new PersonnelReport(getCampaign())).setVisible(true));
        lblPersonnel.setHyperlinkMode(true);
        lblPersonnelHead.setLabelFor(lblPersonnel);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblPersonnel, gridBagConstraints);

        if ((getCampaign().getCampaignOptions().get(CampaignOption.USE_RANDOM_RETIREMENT)) &&
                  (getCampaign().getCampaignOptions().get(CampaignOption.USE_HR_STRAIN))) {
            JLabel lblHRCapacityHead = new JLabel(resourceMap.getString("lblHRCapacity.text"));
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.fill = GridBagConstraints.NONE;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.insets = new Insets(1, 5, 1, 5);
            panInfo.add(lblHRCapacityHead, gridBagConstraints);
            lblHRCapacity = new JLabel();
            lblHRCapacityHead.setLabelFor(lblHRCapacity);
            gridBagConstraints.gridx = 1;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            gridBagConstraints.weightx = 1.0;
            panInfo.add(lblHRCapacity, gridBagConstraints);
        }

        JLabel lblCompositionHead = new JLabel(resourceMap.getString("lblComposition.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(1, 5, 1, 5);
        panInfo.add(lblCompositionHead, gridBagConstraints);
        lblComposition = new ClickableLabel(
              evt -> new HangarReportDialog(getCampaignGui().getFrame(),
                    new HangarReport(getCampaign())).setVisible(true));
        lblComposition.setHyperlinkMode(true);
        lblCompositionHead.setLabelFor(lblComposition);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblComposition, gridBagConstraints);

        JLabel lblRepairStatusHead = new JLabel(resourceMap.getString("lblRepairStatus.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(1, 5, 1, 5);
        panInfo.add(lblRepairStatusHead, gridBagConstraints);
        lblRepairStatus = new JLabel();
        lblRepairStatusHead.setLabelFor(lblRepairStatus);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblRepairStatus, gridBagConstraints);

        JLabel lblTransportCapacityHead = new JLabel(resourceMap.getString("lblTransportCapacity.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(1, 5, 1, 5);
        panInfo.add(lblTransportCapacityHead, gridBagConstraints);
        lblTransportCapacity = new ClickableLabel(
              evt -> new TransportReportDialog(getCampaignGui().getFrame(),
                    new TransportReport(getCampaign())).setVisible(true));
        lblTransportCapacity.setHyperlinkMode(true);
        lblTransportCapacityHead.setLabelFor(lblTransportCapacity);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblTransportCapacity, gridBagConstraints);

        JLabel lblCargoSummaryHead = new JLabel(resourceMap.getString("lblCargoSummary.text"));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y++;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(1, 5, 1, 5);
        panInfo.add(lblCargoSummaryHead, gridBagConstraints);
        lblCargoSummary = new ClickableLabel(
              evt -> new CargoReportDialog(getCampaignGui().getFrame(),
                    new CargoReport(getCampaign())).setVisible(true));
        lblCargoSummary.setHyperlinkMode(true);
        lblCargoSummaryHead.setLabelFor(lblCargoSummary);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        panInfo.add(lblCargoSummary, gridBagConstraints);

        if ((getCampaignOptions().get(CampaignOption.USE_FATIGUE)) ||
                  (getCampaignOptions().isUseAdvancedMedical() ||
                         (!getCampaignOptions().get(CampaignOption.PRISONER_CAPTURE_STYLE).isNone()))) {
            JLabel lblFacilityCapacitiesHead = new JLabel(resourceMap.getString("lblFacilityCapacities.text"));
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.fill = GridBagConstraints.NONE;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.insets = new Insets(1, 5, 1, 5);
            panInfo.add(lblFacilityCapacitiesHead, gridBagConstraints);
            lblFacilityCapacities = new JLabel();
            lblFacilityCapacitiesHead.setLabelFor(lblFacilityCapacities);
            gridBagConstraints.gridx = 1;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            gridBagConstraints.weightx = 1.0;
            panInfo.add(lblFacilityCapacities, gridBagConstraints);
        }

        panInfo.setBorder(RoundedLineBorder.createRoundedLineBorder(getCampaign().getPlayerForce().getName()));
    }

    private void initFactionPanel() {
        lblIcon = new JLabel();
        lblIcon.getAccessibleContext().setAccessibleName("Player Camouflage");
        ImageIcon icon = getAndScaleCampaignIcon();
        lblIcon.setIcon(icon);
        lblIcon.setHorizontalAlignment(SwingConstants.CENTER);
        lblIcon.setAlignmentX(Component.CENTER_ALIGNMENT);
        lblIcon.setMaximumSize(new Dimension(Integer.MAX_VALUE, lblIcon.getPreferredSize().height));

        RoundedJButton btnGoRogue = new RoundedJButton(resourceMap.getString("btnGoRogue.text"));
        btnGoRogue.setMaximumSize(new Dimension(Integer.MAX_VALUE, btnGoRogue.getPreferredSize().height));
        btnGoRogue.addActionListener(e -> {
            mekhq.campaign.Campaign campaign = getCampaign();
            Campaign campaign1 = getCampaign();
            new mekhq.campaign.universe.factionStanding.GoingRogue(getCampaign(),
                  campaign.getPlayerForce().getHumanResources()
                        .getCommander(campaign.getCampaignOptions(),
                              campaign.getPlayerForce().isClanForce(),
                              campaign.getLocalDate()),
                  campaign1.getPlayerForce().getHumanResources()
                        .getSecondInCommand(campaign1.getCampaignOptions(),
                              campaign1.getPlayerForce().isClanForce(),
                              campaign1.getLocalDate()));
        });

        RoundedJButton btnFacStanding = new RoundedJButton(resourceMap.getString("btnFactionStanding.text"));
        btnFacStanding.setMaximumSize(new Dimension(Integer.MAX_VALUE, btnFacStanding.getPreferredSize().height));
        btnFacStanding.addActionListener(evt -> {
            FactionStandingReport factionStandingReport = new FactionStandingReport(getCampaignGui().getFrame(),
                  getCampaign());

            for (String report : factionStandingReport.getReports()) {
                if (report != null && !report.isBlank()) {
                    getCampaign().addReport(POLITICS, report);
                }
            }
        });

        RoundedJButton btnDiplomacy = new RoundedJButton(resourceMap.getString("btnDiplomacy.text"));
        btnDiplomacy.setMaximumSize(new Dimension(Integer.MAX_VALUE, btnDiplomacy.getPreferredSize().height));
        btnDiplomacy.addActionListener(evt -> new DiplomacyReport(getCampaignGui().getFrame(),
              getCampaign().getPlayerForce().isClanForce(),
              getCampaign().getLocalDate()));

        panFaction = new JPanel();
        panFaction.setLayout(new BoxLayout(panFaction, BoxLayout.Y_AXIS));

        btnGoRogue.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnFacStanding.setAlignmentX(Component.CENTER_ALIGNMENT);
        btnDiplomacy.setAlignmentX(Component.CENTER_ALIGNMENT);

        panFaction.add(lblIcon);
        panFaction.add(Box.createVerticalStrut(5));
        panFaction.add(btnGoRogue);
        panFaction.add(Box.createVerticalStrut(5));
        panFaction.add(btnFacStanding);
        panFaction.add(Box.createVerticalStrut(5));
        panFaction.add(btnDiplomacy);
    }

    /**
     * Initialize the panel for showing any objectives that might exist. Objectives might come from different play
     * modes.
     */
    private void initObjectivesPanel() {
        panObjectives = new JPanel(new BorderLayout());
        panObjectives.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panObjectives.title")));

        listObjectives = new JList<>();

        listObjectives.setModel(new DefaultListModel<>());
        refreshObjectives();

        panObjectives.add(new FastJScrollPane(listObjectives), BorderLayout.CENTER);
    }

    /**
     * Initialize the panel for displaying the daily report log
     */
    private void initLogPanel() {
        Dimension size = scaleForGUI(450, 100);

        pnlGeneralLog = new DailyReportLogPanel(getCampaignGui());
        pnlGeneralLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlGeneralLog.setMinimumSize(size);
        pnlGeneralLog.setPreferredSize(size);

        pnlSkillLog = new DailyReportLogPanel(getCampaignGui());
        pnlSkillLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlSkillLog.setMinimumSize(size);
        pnlSkillLog.setPreferredSize(size);

        pnlBattleLog = new DailyReportLogPanel(getCampaignGui());
        pnlBattleLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlBattleLog.setMinimumSize(size);
        pnlBattleLog.setPreferredSize(size);

        pnlPoliticsLog = new DailyReportLogPanel(getCampaignGui());
        pnlPoliticsLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlPoliticsLog.setMinimumSize(size);
        pnlPoliticsLog.setPreferredSize(size);

        pnlPersonnelLog = new DailyReportLogPanel(getCampaignGui());
        pnlPersonnelLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlPersonnelLog.setMinimumSize(size);
        pnlPersonnelLog.setPreferredSize(size);

        pnlMedicalLog = new DailyReportLogPanel(getCampaignGui());
        pnlMedicalLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlMedicalLog.setMinimumSize(size);
        pnlMedicalLog.setPreferredSize(size);

        pnlFinancesLog = new DailyReportLogPanel(getCampaignGui());
        pnlFinancesLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlFinancesLog.setMinimumSize(size);
        pnlFinancesLog.setPreferredSize(size);

        pnlAcquisitionsLog = new DailyReportLogPanel(getCampaignGui());
        pnlAcquisitionsLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlAcquisitionsLog.setMinimumSize(size);
        pnlAcquisitionsLog.setPreferredSize(size);

        pnlTechnicalLog = new DailyReportLogPanel(getCampaignGui());
        pnlTechnicalLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlTechnicalLog.setMinimumSize(size);
        pnlTechnicalLog.setPreferredSize(size);

        pnlAggregateLog = new DailyReportLogPanel(getCampaignGui());
        pnlAggregateLog.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString("panLog.title")));
        pnlAggregateLog.setMinimumSize(size);
        pnlAggregateLog.setPreferredSize(size);

        tabLogs = new EnhancedTabbedPane(true, true);
        tabLogs.setName("dailyReportTabs");
        addDailyReportTab(tabLogs, pnlGeneralLog, GENERAL);
        addDailyReportTab(tabLogs, pnlBattleLog, BATTLE);
        addDailyReportTab(tabLogs, pnlPersonnelLog, PERSONNEL);
        addDailyReportTab(tabLogs, pnlMedicalLog, MEDICAL);
        addDailyReportTab(tabLogs, pnlFinancesLog, FINANCES);
        addDailyReportTab(tabLogs, pnlAcquisitionsLog, ACQUISITIONS);
        addDailyReportTab(tabLogs, pnlTechnicalLog, TECHNICAL);
        addDailyReportTab(tabLogs, pnlPoliticsLog, POLITICS);
        addDailyReportTab(tabLogs, pnlSkillLog, SKILL_CHECKS);
        addDailyReportTab(tabLogs, pnlAggregateLog, AGGREGATE);

        tabLogs.addChangeListener(evt -> {
            DailyReportType selectedType = getTypeAtIndex(tabLogs.getSelectedIndex());
            if (selectedType != null) {
                clearDailyReportNag(selectedType);
            }
        });
    }

    /**
     * Sets a named {@link JLabel} as the tab component for the given {@link DailyReportType}, allowing it to be
     * retrieved and shown/hidden later via {@link JTabbedPane#getTabComponentAt(int)}.
     *
     * @param tabbedPane the tabbed pane to set the component on
     * @param panel      the {@link JPanel} associated with the tab
     * @param type       the {@link DailyReportType} whose tab should receive the component
     *
     * @author Illiani
     * @since 0.51.0
     */
    public static void addDailyReportTab(EnhancedTabbedPane tabbedPane, JPanel panel, DailyReportType type) {
        tabbedPane.addTab(type.getIconString(), panel);
        tabbedPane.setToolTipTextAt(type.getTabIndex(), type.getTooltip());

        JLabel label = new JLabel(type.getIconString());
        label.setName(type.name());
        tabbedPane.setTabComponentAt(type.getTabIndex(), label);
    }

    public void clearDailyReportNag(DailyReportType type) {
        int logIndex = getLogTabIndex(type);
        if (logIndex >= 0) {
            tabLogs.setBackgroundAt(logIndex, null);
        }
        setLogNagActive(type, false);
    }

    /**
     * Resolves the current position of a log tab by identity rather than by a fixed index, so it stays correct after
     * the user reorders or detaches tabs.
     *
     * <p>The lookup keys on the tab's <em>content</em> panel (the {@link DailyReportLogPanel}), which is a stable
     * reference that {@link EnhancedTabbedPane} preserves across reordering, detachment, and reattachment. (The tab's
     * label component is <em>not</em> a reliable key: reattaching a detached tab does not restore its custom tab
     * component.)</p>
     *
     * @param type the log type to locate
     *
     * @return the current tab index for the type, or {@code -1} if the tab is not present in {@link #tabLogs} (for
     *       example because it is currently detached into its own window)
     */
    public int getLogTabIndex(DailyReportType type) {
        return tabLogs.indexOfComponent(getLogPanel(type));
    }

    /**
     * The inverse of {@link #getLogTabIndex(DailyReportType)}: resolves which {@link DailyReportType} currently sits at
     * a live tab index, again by matching the content panel so it survives reordering and reattachment.
     *
     * @param tabIndex a live index into {@link #tabLogs}
     *
     * @return the type at that index, or {@code null} if the index is out of range or its content is not a recognized
     *       log panel
     */
    private @Nullable DailyReportType getTypeAtIndex(int tabIndex) {
        if ((tabIndex < 0) || (tabIndex >= tabLogs.getTabCount())) {
            return null;
        }

        Component content = tabLogs.getComponentAt(tabIndex);
        for (DailyReportType type : DailyReportType.values()) {
            if (getLogPanel(type) == content) {
                return type;
            }
        }
        return null;
    }

    /**
     * @param type the log type
     *
     * @return the {@link DailyReportLogPanel} that backs the given log type's tab
     */
    private DailyReportLogPanel getLogPanel(DailyReportType type) {
        return switch (type) {
            case GENERAL -> pnlGeneralLog;
            case BATTLE -> pnlBattleLog;
            case POLITICS -> pnlPoliticsLog;
            case PERSONNEL -> pnlPersonnelLog;
            case MEDICAL -> pnlMedicalLog;
            case FINANCES -> pnlFinancesLog;
            case ACQUISITIONS -> pnlAcquisitionsLog;
            case TECHNICAL -> pnlTechnicalLog;
            case SKILL_CHECKS -> pnlSkillLog;
            case AGGREGATE -> pnlAggregateLog;
        };
    }

    public EnhancedTabbedPane getTabLogs() {
        return tabLogs;
    }

    public boolean isLogNagActive(DailyReportType logType) {
        return switch (logType) {
            case GENERAL -> logNagActiveGeneral;
            case BATTLE -> logNagActiveBattle;
            case POLITICS -> logNagActivePolitics;
            case PERSONNEL -> logNagActivePersonnel;
            case MEDICAL -> logNagActiveMedical;
            case FINANCES -> logNagActiveFinances;
            case ACQUISITIONS -> logNagActiveAcquisitions;
            case TECHNICAL -> logNagActiveTechnical;
            case SKILL_CHECKS -> logNagActiveSkillChecks;
            case AGGREGATE -> logNagActiveAggregateChecks;
        };
    }

    public void setLogNagActive(DailyReportType logType, boolean isActive) {
        switch (logType) {
            case GENERAL -> logNagActiveGeneral = isActive;
            case BATTLE -> logNagActiveBattle = isActive;
            case POLITICS -> logNagActivePolitics = isActive;
            case PERSONNEL -> logNagActivePersonnel = isActive;
            case MEDICAL -> logNagActiveMedical = isActive;
            case FINANCES -> logNagActiveFinances = isActive;
            case ACQUISITIONS -> logNagActiveAcquisitions = isActive;
            case TECHNICAL -> logNagActiveTechnical = isActive;
            case SKILL_CHECKS -> logNagActiveSkillChecks = isActive;
            case AGGREGATE -> logNagActiveAggregateChecks = isActive;
        }
    }

    public void nagLogTab(DailyReportType type) {
        int logIndex = getLogTabIndex(type);
        if (logIndex >= 0) {
            tabLogs.setBackgroundAt(logIndex, UIUtil.uiDarkBlue());
        }
    }

    @Override
    public void updateUI() {
        super.updateUI();
        // Tab backgrounds are not reset by a theme change, so recolor active nags for the new theme
        if (tabLogs != null) {
            for (DailyReportType type : DailyReportType.values()) {
                if (isLogNagActive(type)) {
                    nagLogTab(type);
                }
            }
        }
    }

    /**
     * Initialize the panel for displaying procurement information
     */
    private void initProcurementPanel() {
        /* shopping buttons */
        JPanel panProcurementButtons = new JPanel(new GridLayout(8, 1, 0, 5));
        panProcurementButtons.getAccessibleContext().setAccessibleName("Procurement Actions");

        RoundedJButton btnPartsMarket = new RoundedJButton(resourceMap.getString("btnPartsMarket.manual"));
        btnPartsMarket.addActionListener(e -> getCampaignGui().showPartsMarket());
        panProcurementButtons.add(btnPartsMarket);

        RoundedJButton btnNeededParts = new RoundedJButton(resourceMap.getString("btnNeededParts.text"));
        btnNeededParts.setToolTipText(resourceMap.getString("btnNeededParts.toolTipText"));
        btnNeededParts.addActionListener(evt -> {
            AcquisitionsDialog acquisitionsDialog = new AcquisitionsDialog(getFrame(), true, getCampaignGui());
            acquisitionsDialog.setTitle(resourceMap.getString("btnNeededParts.text"));
            acquisitionsDialog.setVisible(true);
        });
        panProcurementButtons.add(btnNeededParts);

        RoundedJButton btnPartsReport = new RoundedJButton(resourceMap.getString("btnPartsReport.text"));
        btnPartsReport.setToolTipText(resourceMap.getString("btnPartsReport.toolTipText"));
        btnPartsReport.addActionListener(evt -> new PartsReportDialog(getCampaignGui(), true).setVisible(true));
        panProcurementButtons.add(btnPartsReport);

        btnChangePriority = new RoundedJButton(resourceMap.getString("btnChangePriority.text"));
        btnChangePriority.addActionListener(evt -> {
            new ShoppingListPriorityDialog(this.getFrame(), getCampaign());
            this.refreshProcurementList();
        });
        btnChangePriority.setEnabled(true);
        panProcurementButtons.add(btnChangePriority);

        btnPauseProcurement = new RoundedJButton(resourceMap.getString("btnPauseProcurement.text"));
        btnPauseProcurement.addActionListener(evt -> {
            btnPauseProcurement.setEnabled(false);
            btnResumeProcurement.setEnabled(true);
            getCampaign().setProcessProcurement(false);
        });
        btnPauseProcurement.setEnabled(getCampaign().isProcessProcurement());
        panProcurementButtons.add(btnPauseProcurement);

        btnResumeProcurement = new RoundedJButton(resourceMap.getString("btnResumeProcurement.text"));
        btnResumeProcurement.addActionListener(evt -> {
            btnResumeProcurement.setEnabled(false);
            btnPauseProcurement.setEnabled(true);
            getCampaign().setProcessProcurement(true);
        });
        btnResumeProcurement.setEnabled(!getCampaign().isProcessProcurement());
        panProcurementButtons.add(btnResumeProcurement);

        btnMRMSInstant = new RoundedJButton(getTextAt(RESOURCE_BUNDLE, "CommandCenterTab.button.mrms"));
        btnMRMSInstant.addActionListener(evt -> {
            MRMSService.mrmsAllUnits(getCampaign());
            JOptionPane.showMessageDialog(getCampaignGui().getFrame(),
                  getTextAt(RESOURCE_BUNDLE, "CommandCenterTab.button.mrms.report"),
                  getTextAt(RESOURCE_BUNDLE, "CommandCenterTab.button.mrms.title"),
                  JOptionPane.INFORMATION_MESSAGE);
        });
        panProcurementButtons.add(btnMRMSInstant);

        /* shopping table */
        procurementTotalCostLabel = new JLabel();
        refreshProcurementTotalCost();
        procurementModel = new ProcurementTableModel(getCampaign());
        procurementTable = new JTable(procurementModel);
        procurementTable.getAccessibleContext().setAccessibleName("Pending Procurements");
        TableRowSorter<ProcurementTableModel> shoppingSorter = new TableRowSorter<>(procurementModel);
        shoppingSorter.setComparator(ProcurementTableModel.COL_COST, new FormattedNumberSorter());
        shoppingSorter.setComparator(ProcurementTableModel.COL_TOTAL_COST, new FormattedNumberSorter());
        shoppingSorter.setComparator(ProcurementTableModel.COL_MODIFIERS, new TargetSorter());
        procurementTable.setRowSorter(shoppingSorter);
        TableColumn column;
        for (int i = 0; i < ProcurementTableModel.N_COL; i++) {
            column = procurementTable.getColumnModel().getColumn(i);
            column.setPreferredWidth(procurementModel.getColumnWidth(i));
            column.setCellRenderer(procurementModel.getRenderer());
        }
        procurementTable.setIntercellSpacing(new Dimension(0, 0));
        procurementTable.setShowGrid(false);
        ProcurementTableMouseAdapter.connect(getCampaignGui(), procurementTable, procurementModel);
        procurementTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);

        procurementTable.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "ADD");
        procurementTable.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_EQUALS, 0), "ADD");
        procurementTable.getInputMap(JComponent.WHEN_FOCUSED)
              .put(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), "REMOVE");
        procurementTable.getInputMap(JComponent.WHEN_FOCUSED)
              .put(KeyStroke.getKeyStroke(KeyEvent.VK_MINUS, 0), "REMOVE");

        procurementTable.getActionMap().put("ADD", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                for (final int row : procurementTable.getSelectedRows()) {
                    if (row >= 0) {
                        procurementModel.incrementItem(procurementTable.convertRowIndexToModel(row));
                    }
                }
                refreshProcurementTotalCost();
            }
        });

        procurementTable.getActionMap().put("REMOVE", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                for (final int rowIndex : procurementTable.getSelectedRows()) {
                    if (rowIndex < 0) {
                        continue;
                    }
                    final int row = procurementTable.convertRowIndexToModel(rowIndex);
                    if (procurementModel.getAcquisition(row).map(IAcquisitionWork::getQuantity).orElse(0) > 0) {
                        procurementModel.decrementItem(row);
                    }
                }
                refreshProcurementTotalCost();
            }
        });

        JScrollPane scrollProcurement = new FastJScrollPane(procurementTable);
        panProcurement = new JPanel(new GridBagLayout());
        panProcurement.setBorder(RoundedLineBorder.createRoundedLineBorder());
        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        gridBagConstraints.fill = GridBagConstraints.NONE;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        panProcurement.add(panProcurementButtons, gridBagConstraints);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        panProcurement.add(scrollProcurement, gridBagConstraints);
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 0.0;
        panProcurement.add(procurementTotalCostLabel, gridBagConstraints);
    }

    @Override
    public MHQTabType tabType() {
        return MHQTabType.COMMAND_CENTER;
    }

    /**
     * refresh all components
     */
    @Override
    public void refreshAll() {
        refreshBasicInfo();
        refreshProcurementList();
        refreshObjectives();

        refreshGeneralLog();
        refreshSkillLog();
        refreshBattleLog();
        refreshPoliticsLog();
        refreshPersonnelLog();
        refreshMedicalLog();
        refreshFinancesLog();
        refreshAcquisitionsLog();
        refreshTechnicalLog();
        refreshAggregateLog();
    }

    /**
     * refresh the basic info panel with campaign information
     */
    private void refreshBasicInfo() {
        final Campaign campaign = getCampaign();

        // While a bulk generation is adding units/parts off the EDT, skip this refresh: the summary
        // computation walks the campaign's hangar and location tree, which the worker is concurrently
        // mutating - reading it here threw ConcurrentModificationException from the modal progress
        // dialog's event pump. The generation fires a BulkGenerationCompletedEvent when it completes,
        // which reschedules this refresh against the finished, consistent campaign.
        if (campaign.isBulkGenerationInProgress()) {
            return;
        }

        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        final CampaignSummary campaignSummary = campaign.getCampaignSummary();

        if (panInfo.getBorder() instanceof TitledBorder titledBorder) {
            titledBorder.setTitle(getCampaign().getPlayerForce().getName());
            panInfo.repaint();
        }

        boolean isUseChaosReputation = getCampaignOptions().get(CampaignOption.USE_CHAOS_REPUTATION);
        SkillLevel averageSkillLevel = campaign.getPlayerForce()
                                             .getAverageSkillLevel(getCampaignOptions(), campaign.getLocalDate());
        String experienceString = "<html><b>" +
                                        SkillType.getColoredExperienceLevelName(averageSkillLevel) +
                                        "</b></html>";
        lblExperience.setText(experienceString);

        campaignSummary.updateInformation();
        lblRating.setText(campaign.getUnitRatingText());
        if (isUseChaosReputation && campaignOptions.get(CampaignOption.CAMPAIGN_LEVEL_CHAOS_REPUTATION)) {
            lblRating.setToolTipText(ChaosReputation.getCampaignLevelTooltip(campaign));
        } else {
            lblRating.setToolTipText(null);
        }

        lblUnitWeight.setText(campaignSummary.getUnitWeightReport());
        lblPersonnel.setText(campaignSummary.getPersonnelReport());
        lblMissionSuccess.setText(campaignSummary.getMissionSuccessReport());
        lblComposition.setText(campaignSummary.getForceCompositionReport());
        lblCargoSummary.setText(campaignSummary.getCargoCapacityReport());
        lblRepairStatus.setText(campaignSummary.getForceRepairReport());
        lblTransportCapacity.setText(campaignSummary.getTransportCapacity());

        if (campaignOptions.get(CampaignOption.USE_HR_STRAIN)) {
            try {
                lblHRCapacity.setText(campaignSummary.getHRCapacityReport(campaign));
            } catch (Exception ignored) {
            }
        }

        try {
            lblFacilityCapacities.setText(campaignSummary.getFacilityReport());
        } catch (Exception ignored) {
        }
    }

    private void refreshObjectives() {
        // Define the DefaultListModel
        DefaultListModel<String> model = new DefaultListModel<>();

        // Add items to the model
        if (getCampaign().getStoryArc() != null) {
            for (String objective : getCampaign().getCurrentObjectives()) {
                model.addElement(objective);
            }
        } else {
            for (String report : getAbridgedFinancialReport()) {
                model.addElement(String.format(report));
            }

            for (AbstractContract mission : getCampaign().getActiveContracts()) {
                List<Scenario> scenarios = mission.getScenarios();

                scenarios.sort(Comparator.comparing(Scenario::getDate,
                      Comparator.nullsFirst(Comparator.naturalOrder())));
                Collections.reverse(scenarios);

                if (!scenarios.isEmpty()) {
                    model.addElement(String.format("<html><b>" + mission.getName() + "</b></html>"));

                    for (Scenario scenario : scenarios) {
                        if (scenario.getStatus().isCurrent()) {
                            // StratCon facility contacts that haven't yet been discovered are stored as scenarios with null start dates
                            if (scenario.getDate() != null) {
                                model.addElement(String.format("<html><b>" +
                                                                     scenario.getName() +
                                                                     ":</b> " +
                                                                     "<font color='" +
                                                                     MekHQ.getMHQOptions()
                                                                           .getFontColorWarningHexColor() +
                                                                     "'>" +
                                                                     ChronoUnit.DAYS.between(getCampaign().getLocalDate(),
                                                                           scenario.getDate())) +
                                                       " days</font></html>");
                            }
                        }
                    }
                }
            }
        }

        // Set the model to the list
        listObjectives.setModel(model);
    }


    /**
     * @return a {@code List<String>} containing the abridged financial report entries.
     */
    public List<String> getAbridgedFinancialReport() {
        List<String> reportString = new ArrayList<>();

        FinancialReport report = FinancialReport.calculate(getCampaign());

        String formatted = "%ss";

        reportString.add("<html><b>Net Worth:</b> " +
                               String.format(formatted, report.getNetWorth().toAmountAndSymbolString()) +
                               "</html>");

        reportString.add("<html><b>Monthly Profit:</b> " +
                               String.format(formatted,
                                     report.getMonthlyIncome()
                                           .minus(report.getMonthlyExpenses())
                                           .toAmountAndSymbolString()) +
                               "</html>");

        reportString.add("<html><br></html>");

        return reportString;
    }

    /**
     * refresh the procurement list
     */
    private void refreshProcurementList() {
        procurementModel.setData(getCampaign().getPlayerForce().getShoppingList().getShoppingList());
        refreshProcurementTotalCost();
    }

    /**
     * refresh the total cost of procurement
     */
    private void refreshProcurementTotalCost() {

        String formatString, totalCostString;
        Money totalCost, funds;
        formatString = resourceMap.getString("lblProcurementTotalCost.text");
        totalCost = getCampaign().getPlayerForce().getShoppingList().getTotalBuyCost();
        funds = getCampaign().getPlayerForce().getFunds();
        if (funds.compareTo(totalCost) < 0) {
            String warningColor = ReportingUtilities.getWarningColor();
            String formatedString = "<b>" + totalCost.toAmountAndSymbolString() + "</b>";
            totalCostString = ReportingUtilities.messageSurroundedBySpanWithColor(warningColor, formatedString);
        } else {
            totalCostString = totalCost.toAmountAndSymbolString();
        }
        procurementTotalCostLabel.setText(String.format(formatString, totalCostString));
    }

    /**
     * Initialize a new daily log report
     */
    private void initLog() {
        DailyReportLog reportLog = getCampaign().getDailyReportLog();

        pnlGeneralLog.refreshLog(reportLog.getHtml(GENERAL));
        reportLog.fetchAndClearNew(GENERAL);

        pnlSkillLog.refreshLog(reportLog.getHtml(SKILL_CHECKS));
        reportLog.fetchAndClearNew(SKILL_CHECKS);

        pnlBattleLog.refreshLog(reportLog.getHtml(BATTLE));
        reportLog.fetchAndClearNew(BATTLE);

        pnlPoliticsLog.refreshLog(reportLog.getHtml(POLITICS));
        reportLog.fetchAndClearNew(POLITICS);

        pnlPersonnelLog.refreshLog(reportLog.getHtml(PERSONNEL));
        reportLog.fetchAndClearNew(PERSONNEL);

        pnlMedicalLog.refreshLog(reportLog.getHtml(MEDICAL));
        reportLog.fetchAndClearNew(MEDICAL);

        pnlFinancesLog.refreshLog(reportLog.getHtml(FINANCES));
        reportLog.fetchAndClearNew(FINANCES);

        pnlAcquisitionsLog.refreshLog(reportLog.getHtml(ACQUISITIONS));
        reportLog.fetchAndClearNew(ACQUISITIONS);

        pnlTechnicalLog.refreshLog(reportLog.getHtml(TECHNICAL));
        reportLog.fetchAndClearNew(TECHNICAL);

        pnlAggregateLog.refreshLog(reportLog.getHtml(AGGREGATE));
        reportLog.fetchAndClearNew(AGGREGATE);
    }

    /**
     * append new reports to the daily log report
     */
    synchronized private void refreshGeneralLog() {
        pnlGeneralLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(GENERAL), GENERAL);
    }

    synchronized private void refreshSkillLog() {
        pnlSkillLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(SKILL_CHECKS), SKILL_CHECKS);
    }

    synchronized private void refreshBattleLog() {
        pnlBattleLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(BATTLE), BATTLE);
    }

    synchronized private void refreshPoliticsLog() {
        pnlPoliticsLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(POLITICS), POLITICS);
    }

    synchronized private void refreshPersonnelLog() {
        pnlPersonnelLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(PERSONNEL), PERSONNEL);
    }

    synchronized private void refreshMedicalLog() {
        pnlMedicalLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(MEDICAL), MEDICAL);
    }

    synchronized private void refreshFinancesLog() {
        pnlFinancesLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(FINANCES), FINANCES);
    }

    synchronized private void refreshAcquisitionsLog() {
        pnlAcquisitionsLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(ACQUISITIONS), ACQUISITIONS);
    }

    synchronized private void refreshTechnicalLog() {
        pnlTechnicalLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(TECHNICAL), TECHNICAL);
    }

    synchronized private void refreshAggregateLog() {
        pnlAggregateLog.appendLog(getCampaign().getDailyReportLog().fetchAndClearNew(AGGREGATE), AGGREGATE);
    }

    private final ActionScheduler procurementListScheduler = new ActionScheduler(this::refreshProcurementList);
    private final ActionScheduler basicInfoScheduler = new ActionScheduler(this::refreshBasicInfo);
    private final ActionScheduler objectivesScheduler = new ActionScheduler(this::refreshObjectives);

    @Subscribe
    public void handle(UnitRefitEvent ev) {
        procurementListScheduler.schedule();
    }

    @Subscribe
    public void handle(AcquisitionEvent ev) {
        procurementListScheduler.schedule();
        basicInfoScheduler.schedule();
    }

    @Subscribe
    public void handle(ProcurementEvent ev) {
        procurementListScheduler.schedule();
    }

    @Subscribe
    public void handle(ReportEvent ev) {
        // Dispatch onto the EDT regardless of caller thread. The Daily Report log panels are
        // HTML-bearing JTextPanes; their appendLog path mutates the HTMLDocument and the JTextPane
        // caret. Off-EDT writes here deadlocked with a queued DefaultCaret repaint runnable when
        // the worker fired ReportEvent during force generation (EDT held AWTTreeLock and wanted
        // the document read-lock; worker held the document write-lock).
        SwingUtilities.invokeLater(() -> {
            refreshGeneralLog();
            refreshSkillLog();
            refreshBattleLog();
            refreshPoliticsLog();
            refreshPersonnelLog();
            refreshMedicalLog();
            refreshFinancesLog();
            refreshAcquisitionsLog();
            refreshTechnicalLog();
            refreshAggregateLog();
        });
    }

    @Subscribe
    public void handleNewDay(NewDayEvent evt) {
        procurementListScheduler.schedule();
        basicInfoScheduler.schedule();
        objectivesScheduler.schedule();
        initLog();
    }

    @Subscribe
    public void handle(MissionEvent evt) {
        // a contract's enemy changes where Planetary Acquisition can buy, so the shown odds are worked out again
        procurementListScheduler.schedule();
        basicInfoScheduler.schedule();
        objectivesScheduler.schedule();
    }

    @Subscribe
    public void handle(ScenarioEvent evt) {
        objectivesScheduler.schedule();
    }

    @Subscribe
    public void handle(TransitCompleteEvent evt) {
        objectivesScheduler.schedule();
    }

    @Subscribe
    public void handle(PersonEvent evt) {
        basicInfoScheduler.schedule();
    }

    @Subscribe
    public void handle(UnitEvent evt) {
        basicInfoScheduler.schedule();
    }

    @Subscribe
    public void handle(BulkGenerationCompletedEvent evt) {
        // Fired once after a bulk force generation completes; reschedules the
        // basic-info/cargo refresh that refreshBasicInfo skipped while the generation was in progress.
        basicInfoScheduler.schedule();
    }

    @Subscribe
    public void handle(final OptionsChangedEvent evt) {
        basicInfoScheduler.schedule();
        procurementListScheduler.schedule();
        ImageIcon icon = getAndScaleCampaignIcon();
        lblIcon.setIcon(icon);
        lblIcon.setMaximumSize(new Dimension(Integer.MAX_VALUE, lblIcon.getPreferredSize().height));
        panFaction.revalidate();
    }

    @Subscribe
    public void handle(TransactionEvent ev) {
        basicInfoScheduler.schedule();
    }

    @Subscribe
    public void handle(LoanEvent ev) {
        basicInfoScheduler.schedule();
    }

    @Subscribe
    public void handle(AssetEvent ev) {
        basicInfoScheduler.schedule();
    }
}
