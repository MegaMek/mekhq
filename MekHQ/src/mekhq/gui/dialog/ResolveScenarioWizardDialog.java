/*
 * Copyright (c) 2009 - Jay Lawson (jaylawson39 at yahoo.com). All Rights Reserved.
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
package mekhq.gui.dialog;

import static java.lang.Math.round;
import static megamek.client.ui.util.UIUtil.scaleForGUI;
import static mekhq.MHQConstants.CONFIRMATION_RESOLVE_SCENARIO;
import static mekhq.campaign.enums.DailyReportType.FINANCES;
import static mekhq.campaign.enums.DailyReportType.GENERAL;
import static mekhq.campaign.mission.resupplyAndCaches.PerformResupply.RESUPPLY_LOOT_BOX_NAME;
import static mekhq.campaign.randomEvents.personalities.PersonalityController.writeInterviewersNotes;
import static mekhq.campaign.randomEvents.personalities.PersonalityController.writePersonalityDescription;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ItemEvent;
import java.awt.event.ItemListener;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.UUID;
import javax.swing.*;

import megamek.client.ui.Messages;
import megamek.client.ui.dialogs.UnitEditorDialog;
import megamek.client.ui.dialogs.unitSelectorDialogs.EntityReadoutDialog;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.client.ui.util.UIUtil;
import megamek.common.equipment.GunEmplacement;
import megamek.common.ui.FastJScrollPane;
import megamek.common.util.sorter.NaturalOrderComparator;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.ResolveScenarioTracker;
import mekhq.campaign.ResolveScenarioTracker.OppositionPersonnelStatus;
import mekhq.campaign.ResolveScenarioTracker.PersonStatus;
import mekhq.campaign.ResolveScenarioTracker.UnitStatus;
import mekhq.campaign.WindResolution.WindRemoval;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.digitalGM.stratCon.StratConRulesManager;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.mission.contract.contractSpecialRules.TwoConsecutiveTracks;
import mekhq.campaign.mission.contract.utilities.MHQMorale;
import mekhq.campaign.mission.contract.utilities.SalvageUtilities;
import mekhq.campaign.mission.scenarios.AtBScenario;
import mekhq.campaign.mission.scenarios.Loot;
import mekhq.campaign.mission.scenarios.ScenarioObjective;
import mekhq.campaign.mission.scenarios.ScenarioObjectiveProcessor;
import mekhq.campaign.mission.scenarios.ScenarioStatus;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.unit.TestUnit;
import mekhq.campaign.unit.Unit;
import mekhq.gui.baseComponents.DefaultMHQScrollablePanel;
import mekhq.gui.baseComponents.immersiveDialogs.ImmersiveDialogConfirmation;
import mekhq.gui.dialog.camOpsSalvage.SalvageRecoveryConsole;
import mekhq.gui.utilities.MarkdownEditorPanel;
import mekhq.gui.view.PersonViewPanel;
import mekhq.utilities.ReportingUtilities;

/**
 * @author Taharqa
 */
public class ResolveScenarioWizardDialog extends JDialog {
    private static final String RESOURCE_BUNDLE = "mekhq.resources.ResolveScenarioWizardDialog";
    // region Variable Declarations
    final static String UNITS_PANEL = "Your Units";
    final static String PILOT_PANEL = "Your Personnel";
    final static String SALVAGE_PANEL = "Salvage";
    final static String PRISONER_PANEL = "Captured Personnel";
    final static String KILLS_PANEL = "Assign Kills";
    final static String REWARD_PANEL = "Costs & Payouts";
    final static String OBJECTIVE_PANEL = "Objective Status";
    final static String PREVIEW_PANEL = "Preview";

    private final Campaign campaign;
    private final JFrame frame;

    private final ResolveScenarioTracker tracker;
    private final ScenarioObjectiveProcessor objectiveProcessor;

    private JButton btnNext;
    private JButton btnFinish;
    private JButton btnBack;

    private JTabbedPane tabMain;
    private JPanel windPanel;

    /*
     * Unit status panel components
     */
    private List<JCheckBox> checkboxesTotaled;
    private List<JButton> buttonsEditUnit;
    private List<UnitStatus> unitStatuses;
    private List<JLabel> labelsUnitName;
    private List<JCheckBox> chkReinforcements;
    private boolean reinforcementsSent = false;

    // maps objectives to list of associated entity checkboxes
    private Map<ScenarioObjective, List<ObjectiveCheckboxEntry>> objectiveCheckboxes;
    private Map<ScenarioObjective, JCheckBox> objectiveOverrideCheckboxes;

    /*
     * Pilot status panel components
     */
    private final List<JCheckBox> miaButtons = new ArrayList<>();
    private final List<JCheckBox> kiaButtons = new ArrayList<>();
    private final List<JSlider> hitSliders = new ArrayList<>();
    private final List<PersonStatus> personStatuses = new ArrayList<>();

    /*
     * Prisoner status panel components
     */
    private final List<JCheckBox> prisonerCapturedCheckboxes = new ArrayList<>();
    private final List<JCheckBox> prisonerKiaCheckboxes = new ArrayList<>();
    private final List<JSlider> pr_hitSliders = new ArrayList<>();
    private final List<OppositionPersonnelStatus> oppositionPersonnelStatuses = new ArrayList<>();

    // region Salvage Panel Components
    private List<JLabel> salvageUnitLabel;
    private List<JCheckBox> salvageBoxes;
    private List<JCheckBox> soldUnitBoxes;
    private List<JCheckBox> escapeBoxes;
    private List<JCheckBox> overrideUnsalvageableBoxes;
    private List<JButton> buttonsSalvageEditUnit;
    private final List<Unit> salvageableUnites;

    private JLabel lblSalvageValueUnit2;
    private JLabel lblSalvageValueEmployer2;
    private JLabel lblSalvagePct2;

    private Money salvageEmployer = Money.zero();
    private Money salvageUnit = Money.zero();
    private int currentSalvagePct;
    private int maxSalvagePct;
    // endregion Salvage Panel Components

    /*
     * Assign Kills components
     */
    private Hashtable<String, JComboBox<String>> killChoices;

    /*
     * Collect Rewards components
     */
    private List<JCheckBox> lootBoxes;
    private final List<Loot> loots;

    // region Preview Panel components
    private JScrollPane scrPreviewPanel;
    private JComboBox<ScenarioStatus> choiceStatus;
    private MarkdownEditorPanel txtReport;
    private JTextArea txtRecoveredUnits;
    private JTextArea txtRecoveredPilots;
    private JTextArea txtMissingUnits;
    private JTextArea txtMissingPilots;
    private JTextArea txtDeadPilots;
    private JTextArea txtSalvage;
    private JEditorPane txtRewards;
    // endregion Preview Panel components
    private boolean aborted = true;

    private final boolean isSalvageDeferred;

    private static final MMLogger logger = MMLogger.create(ResolveScenarioWizardDialog.class);

    private final transient ResourceBundle resourceMap = ResourceBundle.getBundle(
          RESOURCE_BUNDLE,
          MekHQ.getMHQOptions().getLocale());
    // endregion Variable Declarations

    public ResolveScenarioWizardDialog(Campaign campaign, JFrame parent, boolean modal, ResolveScenarioTracker t) {
        super(parent, modal);
        this.campaign = campaign;
        this.frame = parent;
        this.tracker = t;
        objectiveProcessor = new ScenarioObjectiveProcessor();
        loots = tracker.getPotentialLoot();
        salvageableUnites = new ArrayList<>();
        // Other than under Legacy rules, salvage is decided after the wizard, in the salvage recovery console
        isSalvageDeferred = !campaign.getCampaignOptions()
                                    .get(CampaignOption.SALVAGE_SYSTEM)
                                    .getSalvage()
                                    .isSalvageClaimedInResolveWizard();
        if (tracker.getMission() != null) {
            salvageEmployer = tracker.getMission().getSalvagedByEmployerValue();
            salvageUnit = tracker.getMission().getSalvagedByUnitValue();
            maxSalvagePct = (int) round(tracker.getMission().getSalvageRightsMultiplier() * 100);

            currentSalvagePct = SalvageUtilities.calculateSalvagePercentage(salvageUnit, salvageEmployer);
        }

        initComponents();
        setLocationRelativeTo(parent);
        setUserPreferences();
        pack();
    }

    /**
     * This initializes the dialog's components It currently uses the following Mnemonics: B, C, F, N, ESCAPE
     */
    private void initComponents() {
        GridBagConstraints gridBagConstraints;

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        getRootPane().registerKeyboardAction(e -> dispose(),
              KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
              JComponent.WHEN_IN_FOCUSED_WINDOW);

        setName("Form");

        getContentPane().setLayout(new GridBagLayout());

        setTitle(resourceMap.getString("title"));

        tabMain = new JTabbedPane();

        // region Make Tab Panels
        if (!tracker.getWindRemovals().isEmpty()) {
            windPanel = wrapWithInstructions(makeWindPanel(), null, getTextAt(RESOURCE_BUNDLE, "wind.instructions"));
            tabMain.addTab(getTextAt(RESOURCE_BUNDLE, "wind.title"), windPanel);
        }
        JPanel pnlUnitStatus = makeUnitStatusPanel();
        tabMain.add(wrapWithInstructions(pnlUnitStatus,
              null,
              resourceMap.getString("txtInstructions.text.missingunits")), UNITS_PANEL);

        JPanel pnlPilotStatus = makePilotStatusPanel();
        tabMain.add(wrapWithInstructions(pnlPilotStatus, null, resourceMap.getString("txtInstructions.text.personnel")),
              PILOT_PANEL);

        JPanel pnlSalvage = makeSalvagePanel();

        String report = resourceMap.getString("txtInstructions.text.salvage");
        if (tracker.isEmployerEvokingSpecialClause()) {
            String colorOpenWarning = spanOpeningWithCustomColor(ReportingUtilities.getWarningColor());
            String colorOpenNegative = spanOpeningWithCustomColor(ReportingUtilities.getNegativeColor());
            campaign.addReport(GENERAL, String.format(resourceMap.getString("txtInstructions.text.salvage.special"),
                  colorOpenWarning,
                  CLOSING_SPAN_TAG,
                  colorOpenNegative,
                  CLOSING_SPAN_TAG));

            report = resourceMap.getString("txtInstructions.text.salvage.special.unformatted");
        }
        tabMain.add(wrapWithInstructions(pnlSalvage, null, report), SALVAGE_PANEL);

        JPanel pnlPrisonerStatus = makePrisonerStatusPanel();
        tabMain.add(wrapWithInstructions(pnlPrisonerStatus,
              null,
              resourceMap.getString("txtInstructions.text.prisoners")), PRISONER_PANEL);

        JPanel pnlKills = makeKillsPanel();
        tabMain.add(wrapWithInstructions(pnlKills, null, resourceMap.getString("txtInstructions.text.kills")),
              KILLS_PANEL);

        JPanel pnlRewards = makeRewardsPanel();
        tabMain.add(wrapWithInstructions(pnlRewards, null, resourceMap.getString("txtInstructions.text.reward")),
              REWARD_PANEL);

        JPanel pnlObjectiveStatus = makeObjectiveStatusPanel();
        tabMain.add(wrapWithInstructions(pnlObjectiveStatus,
              null,
              resourceMap.getString("txtInstructions.text.objectives")), OBJECTIVE_PANEL);

        JPanel pnlPreview = makePreviewPanel();
        scrPreviewPanel = new FastJScrollPane();
        tabMain.add(wrapWithInstructions(pnlPreview,
              scrPreviewPanel,
              resourceMap.getString("txtInstructions.text.preview")), PREVIEW_PANEL);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        getContentPane().add(tabMain, gridBagConstraints);

        // region Button Panel
        JPanel panButtons = new JPanel();
        panButtons.setName("panButtons");
        panButtons.setLayout(new GridBagLayout());

        JButton btnCancel = new JButton(resourceMap.getString("btnCancel.text"));
        btnCancel.setName("btnClose");
        btnCancel.setMnemonic(KeyEvent.VK_C);
        btnCancel.addActionListener(evt -> cancel());

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.anchor = GridBagConstraints.EAST;
        gridBagConstraints.insets = new Insets(5, 0, 5, 5);
        panButtons.add(btnCancel, gridBagConstraints);

        btnBack = new JButton(resourceMap.getString("btnBack.text"));
        btnBack.setName("btnBack");
        btnBack.setMnemonic(KeyEvent.VK_B);
        btnBack.addActionListener(evt -> back());
        gridBagConstraints.gridx = 1;
        gridBagConstraints.weightx = 0.0;
        panButtons.add(btnBack, gridBagConstraints);

        btnNext = new JButton(resourceMap.getString("btnNext.text"));
        btnNext.setName("btnNext");
        btnNext.setMnemonic(KeyEvent.VK_N);
        btnNext.addActionListener(evt -> next());
        gridBagConstraints.gridx = 2;
        panButtons.add(btnNext, gridBagConstraints);

        btnFinish = new JButton(resourceMap.getString("btnFinish.text"));
        btnFinish.setName("btnFinish");
        btnFinish.setMnemonic(KeyEvent.VK_F);
        btnFinish.addActionListener(evt -> {
            if (!MekHQ.getMHQOptions().getNagDialogIgnore(CONFIRMATION_RESOLVE_SCENARIO)) {
                ImmersiveDialogConfirmation dialog = new ImmersiveDialogConfirmation(campaign,
                      CONFIRMATION_RESOLVE_SCENARIO);
                if (!dialog.wasConfirmed()) {
                    return;
                }
            }

            finish();
        });
        gridBagConstraints.gridx = 3;
        panButtons.add(btnFinish, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;

        getContentPane().add(panButtons, gridBagConstraints);

        tabMain.addChangeListener(evt -> tabChanged());
        setEnabledTabs();

        // Go to first enabled tab.
        for (int i = tabMain.getSelectedIndex(); i < tabMain.getTabCount(); i++) {
            if (tabMain.isEnabledAt(i)) {
                tabMain.setSelectedIndex(i);
                break;
            }
        }

        tabChanged(); // Make sure the right buttons are active.

        setMinimumSize(UIUtil.scaleForGUI(850, 600));
        setPreferredSize(UIUtil.scaleForGUI(850, 700));
    }

    private JPanel makeWindPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints row = new GridBagConstraints();
        int gap = scaleForGUI(8);
        row.insets = new Insets(gap, gap, 0, gap);
        row.anchor = GridBagConstraints.LINE_START;
        row.gridy = 0;
        for (WindRemoval removal : tracker.getWindRemovals()) {
            var entity = removal.getEntity();
            String side = getTextAt(RESOURCE_BUNDLE, removal.isFriendly() ? "wind.friendly" : "wind.enemy");
            String name = entity.getShortNameRaw();
            if (entity.getId() >= 0) {
                name = getFormattedTextAt(RESOURCE_BUNDLE, "wind.unit", Integer.toString(entity.getId()), name);
            }
            JLabel label = new JLabel(name);
            JComboBox<String> choice = new JComboBox<>(new String[] {
                  getTextAt(RESOURCE_BUNDLE, "wind.destroyed"), getTextAt(RESOURCE_BUNDLE, "wind.survived") });
            choice.setSelectedIndex(entity.isDestroyed() ? 0 : 1);
            choice.setToolTipText(getTextAt(RESOURCE_BUNDLE, "wind.outcome.tooltip"));
            choice.getAccessibleContext().setAccessibleName(side + " " + name);
            label.setLabelFor(choice);
            choice.addActionListener(event -> changeWindOutcome(removal, choice.getSelectedIndex() == 1));

            JButton view = new JButton(getTextAt(RESOURCE_BUNDLE, "wind.view"));
            view.addActionListener(event -> new EntityReadoutDialog(frame, true, entity).setVisible(true));
            row.gridx = 0;
            panel.add(new JLabel(side), row);
            row.gridx++;
            panel.add(label, row);
            row.gridx++;
            panel.add(choice, row);
            row.gridx++;
            panel.add(view, row);
            row.gridy++;
        }
        row.weighty = 1;
        panel.add(Box.createVerticalGlue(), row);
        return panel;
    }

    private void changeWindOutcome(WindRemoval removal, boolean survived) {
        tracker.setWindSurvival(removal, survived);
        for (int i = 0; i < unitStatuses.size(); i++) {
            UnitStatus status = unitStatuses.get(i);
            if (status.getEntity() == removal.getEntity()) {
                checkboxesTotaled.get(i).setSelected(status.isTotalLoss());
                labelsUnitName.get(i).setText(status.getDesc());
                updateWindReinforcement(i);
            }
        }
        for (int i = 0; i < personStatuses.size(); i++) {
            PersonStatus previous = personStatuses.get(i);
            PersonStatus current = tracker.getPeopleStatus().get(previous.getId());
            if (previous != current) {
                // Keep manual personnel edits with the ruling they were made under.
                savePersonStatus(i);
                personStatuses.set(i, current);
                hitSliders.get(i).setValue(Math.min(5, current.getHits()));
                miaButtons.get(i).setSelected(current.isMissing());
                kiaButtons.get(i).setSelected(current.isDead());
            }
        }
    }

    // region Make Unit Status

    /**
     * Sub-function of initComponents. Makes the Unit Status Panel.
     *
     * @return the Unit Status Panel.
     */
    private JPanel makeUnitStatusPanel() {
        GridBagConstraints gridBagConstraints;

        JPanel pnlUnitStatus = new JPanel(new GridBagLayout());

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.anchor = GridBagConstraints.CENTER;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlUnitStatus.add(new JLabel(resourceMap.getString("totaled")), gridBagConstraints);

        boolean possibleReinforcement = (tracker.getScenario().getLinkedScenario() != 0);
        if (possibleReinforcement) {
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 4;
            gridBagConstraints.gridy = 1;
            gridBagConstraints.anchor = GridBagConstraints.CENTER;
            gridBagConstraints.insets = new Insets(5, 5, 0, 0);
            String linkedScenario = tracker.getCampaign()
                                          .getScenario(tracker.getScenario().getLinkedScenario())
                                          .getName();
            pnlUnitStatus.add(new JLabel("<html><center>Continue to</center></br><b>" + linkedScenario + "</b></html>"),
                  gridBagConstraints);
        }

        checkboxesTotaled = new ArrayList<>();
        unitStatuses = new ArrayList<>();
        buttonsEditUnit = new ArrayList<>();
        labelsUnitName = new ArrayList<>();
        chkReinforcements = new ArrayList<>();

        JLabel nameLbl;
        JCheckBox chkTotaled;
        JButton btnViewUnit;
        JButton btnEditUnit;
        JCheckBox chkReinforced;

        int gridY = 2;
        int unitIndex = 0;

        for (Unit unit : tracker.getUnits()) {
            UnitStatus status = tracker.getUnitsStatus().get(unit.getId());
            unitStatuses.add(status);
            nameLbl = new JLabel(status.getDesc());
            labelsUnitName.add(nameLbl);

            chkTotaled = new JCheckBox("");
            chkTotaled.setName("chkTotaled");
            chkTotaled.getAccessibleContext().setAccessibleName(resourceMap.getString("totaled"));
            chkTotaled.setSelected(status.isTotalLoss());
            if (tracker.isWindRemoval(unit.getId())) {
                chkTotaled.setEnabled(false);
                chkTotaled.setToolTipText(getTextAt(RESOURCE_BUNDLE, "wind.totalLoss.tooltip"));
            }
            chkTotaled.setName(Integer.toString(unitIndex));
            chkTotaled.setActionCommand(unit.getId().toString());
            chkTotaled.addItemListener(new CheckTotalListener());
            checkboxesTotaled.add(chkTotaled);

            btnViewUnit = new JButton("View Unit");
            btnViewUnit.setActionCommand(unit.getId().toString());
            btnViewUnit.addActionListener(new ViewUnitListener(false));

            btnEditUnit = new JButton("Edit Unit");
            btnEditUnit.setEnabled(!status.isTotalLoss());
            btnEditUnit.setActionCommand(unit.getId().toString());
            btnEditUnit.setName(Integer.toString(unitIndex));
            btnEditUnit.addActionListener(new EditUnitListener());
            buttonsEditUnit.add(btnEditUnit);

            chkReinforced = new JCheckBox("");
            chkReinforced.setVisible(possibleReinforcement);
            chkReinforced.setEnabled(!status.isTotalLoss() && unit.isFunctional());
            chkReinforced.setName(Integer.toString(unitIndex));
            chkReinforced.setActionCommand(unit.getId().toString());
            chkReinforcements.add(chkReinforced);

            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = gridY;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.insets = new Insets(5, 5, 0, 0);
            gridBagConstraints.weightx = 0.0;
            if (unitIndex == tracker.getUnits().size() - 1) {
                gridBagConstraints.weighty = 1.0;
            }

            pnlUnitStatus.add(nameLbl, gridBagConstraints);
            gridBagConstraints.gridx = 1;
            pnlUnitStatus.add(chkTotaled, gridBagConstraints);
            gridBagConstraints.gridx = 2;
            pnlUnitStatus.add(btnViewUnit, gridBagConstraints);
            gridBagConstraints.gridx = 3;
            pnlUnitStatus.add(btnEditUnit, gridBagConstraints);
            gridBagConstraints.gridx = 4;
            gridBagConstraints.anchor = GridBagConstraints.NORTH;
            pnlUnitStatus.add(chkReinforced, gridBagConstraints);
            gridY++;
            unitIndex++;
        }

        return pnlUnitStatus;
    }

    // region Make Pilot Status

    /**
     * Sub-function of initComponents. Makes the Pilot Panel.
     *
     * @return the Pilot Panel
     */
    private JPanel makePilotStatusPanel() {
        JPanel pnlPilotStatus = new JPanel();
        pnlPilotStatus.setLayout(new GridBagLayout());

        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.CENTER;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPilotStatus.add(new JLabel(resourceMap.getString("hits")), gridBagConstraints);

        gridBagConstraints.gridx = 2;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        pnlPilotStatus.add(new JLabel(resourceMap.getString("mia")), gridBagConstraints);

        gridBagConstraints.gridx = 3;
        pnlPilotStatus.add(new JLabel(resourceMap.getString("kia")), gridBagConstraints);

        Hashtable<Integer, JLabel> labelTable = new Hashtable<>();
        labelTable.put(0, new JLabel("0"));
        labelTable.put(1, new JLabel("1"));
        labelTable.put(2, new JLabel("2"));
        labelTable.put(3, new JLabel("3"));
        labelTable.put(4, new JLabel("4"));
        labelTable.put(5, new JLabel("5"));

        int sortedPeopleIndex = 0;
        int gridY = 2;

        for (PersonStatus status : tracker.getSortedPeople()) {
            personStatuses.add(status);

            int gridx = 0;

            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = gridx++;
            gridBagConstraints.gridy = gridY++;
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.insets = new Insets(5, 5, 0, 0);
            gridBagConstraints.weightx = 0.0;
            if (sortedPeopleIndex == tracker.getPeopleStatus().size() - 1) {
                gridBagConstraints.weighty = 1.0;
            }

            JLabel nameLbl = new JLabel("<html>" +
                                              status.getName() +
                                              "<br><i> " +
                                              status.getUnitName() +
                                              "</i></html>");
            pnlPilotStatus.add(nameLbl, gridBagConstraints);

            JSlider hitSlider = new JSlider(JSlider.HORIZONTAL, 0, 5, Math.min(status.getHits(), 5));
            hitSlider.setName(Integer.toString(sortedPeopleIndex));
            hitSlider.setMajorTickSpacing(1);
            hitSlider.setPaintTicks(true);
            hitSlider.setLabelTable(labelTable);
            hitSlider.setPaintLabels(true);
            hitSlider.setSnapToTicks(true);
            hitSliders.add(hitSlider);
            gridBagConstraints.gridx = gridx++;
            pnlPilotStatus.add(hitSlider, gridBagConstraints);

            JCheckBox miaCheck = new JCheckBox("");
            miaCheck.setName("miaCheck");
            miaCheck.getAccessibleContext().setAccessibleName(resourceMap.getString("mia"));
            miaCheck.setSelected(status.isMissing());
            miaButtons.add(miaCheck);
            gridBagConstraints.gridx = gridx++;
            pnlPilotStatus.add(miaCheck, gridBagConstraints);

            JCheckBox kiaCheck = new JCheckBox("");
            kiaCheck.setName("kiaCheck");
            kiaCheck.getAccessibleContext().setAccessibleName(resourceMap.getString("kia"));
            kiaCheck.addItemListener(new CheckBoxKIAListener(hitSlider, miaCheck));
            kiaCheck.setSelected(status.isDead());
            kiaButtons.add(kiaCheck);
            gridBagConstraints.gridx = gridx++;
            pnlPilotStatus.add(kiaCheck, gridBagConstraints);

            JButton btnViewPilot = new JButton("View Personnel");
            btnViewPilot.addActionListener(evt -> showPerson(status, false));
            gridBagConstraints.gridx = gridx;
            pnlPilotStatus.add(btnViewPilot, gridBagConstraints);
            sortedPeopleIndex++;
        }

        return pnlPilotStatus;
    }

    // region Make Salvage

    /**
     * Sub-function of initComponents. Makes the Salvage Panel.
     *
     * @return the Salvage Panel
     */
    private JPanel makeSalvagePanel() {
        // Create the panel
        JPanel pnlSalvage = new JPanel();
        pnlSalvage.setLayout(new GridBagLayout());
        JPanel pnlSalvageValue = new JPanel(new GridBagLayout());

        int gridx = 0;
        int gridY = 0;
        GridBagConstraints gridBagConstraints;
        if (tracker.getMission() != null && !tracker.usesSalvageExchange()) {
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(5, 5, 0, 0);

            JLabel lblSalvageValueUnit1 = new JLabel(resourceMap.getString("lblSalvageValueUnit1.text"));
            lblSalvageValueUnit1.setVisible(!isSalvageDeferred); // We're using setVisible to avoid null objects
            gridBagConstraints.gridx = gridx++;
            gridBagConstraints.gridy = gridY++;
            pnlSalvageValue.add(lblSalvageValueUnit1, gridBagConstraints);

            lblSalvageValueUnit2 = new JLabel(salvageUnit.toAmountAndSymbolString());
            lblSalvageValueUnit2.setVisible(!isSalvageDeferred);
            gridBagConstraints.gridx = gridx--;
            pnlSalvageValue.add(lblSalvageValueUnit2, gridBagConstraints);

            JLabel lblSalvageValueEmployer1 = new JLabel(resourceMap.getString("lblSalvageValueEmployer1.text"));
            lblSalvageValueEmployer1.setVisible(!isSalvageDeferred);
            gridBagConstraints.gridx = gridx++;
            gridBagConstraints.gridy = gridY++;
            pnlSalvageValue.add(lblSalvageValueEmployer1, gridBagConstraints);

            lblSalvageValueEmployer2 = new JLabel(salvageEmployer.toAmountAndSymbolString());
            lblSalvageValueEmployer2.setVisible(!isSalvageDeferred);
            gridBagConstraints.gridx = gridx--;
            pnlSalvageValue.add(lblSalvageValueEmployer2, gridBagConstraints);

            JLabel lblSalvagePct1 = new JLabel(resourceMap.getString("lblSalvagePct1.text"));
            lblSalvagePct1.setVisible(!isSalvageDeferred);
            gridBagConstraints.gridx = gridx++;
            gridBagConstraints.gridy = gridY++;
            pnlSalvageValue.add(lblSalvagePct1, gridBagConstraints);

            String salvageUsed = "<html>" +
                                       ((currentSalvagePct <= maxSalvagePct) ?
                                              "" :
                                              ReportingUtilities.spanOpeningWithCustomColor(MekHQ.getMHQOptions()
                                                                                                  .getFontColorNegativeHexColor())) +
                                       currentSalvagePct +
                                       "%" +
                                       ((currentSalvagePct <= maxSalvagePct) ?
                                              "" :
                                              ReportingUtilities.CLOSING_SPAN_TAG) +
                                       "<span>(max " +
                                       maxSalvagePct +
                                       "%)</span></html>";
            lblSalvagePct2 = new JLabel(salvageUsed);
            lblSalvagePct2.setVisible(!isSalvageDeferred);
            gridBagConstraints.gridx = gridx;
            pnlSalvageValue.add(lblSalvagePct2, gridBagConstraints);

            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = 0;
            gridBagConstraints.gridwidth = 4;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.insets = new Insets(0, 0, 20, 0);
            pnlSalvage.add(pnlSalvageValue, gridBagConstraints);
        }

        // Update any indexing variables
        int salvageIndex = 0;
        gridx = 1;

        // Create the Title Line
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridy = gridY++;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.CENTER;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);

        gridBagConstraints.gridx = gridx++;

        pnlSalvage.add(new JLabel(resourceMap.getString(isSalvageDeferred ? "lblWreck.text" : "lblSalvage.text")),
              gridBagConstraints);

        gridBagConstraints.gridx = gridx++;
        pnlSalvage.add(new JLabel(isSalvageDeferred ? "" : resourceMap.getString("lblSell.text")),
              gridBagConstraints);

        gridBagConstraints.gridx = gridx++;
        pnlSalvage.add(new JLabel(resourceMap.getString("lblEscaped.text")), gridBagConstraints);

        gridBagConstraints.gridx = gridx;
        pnlSalvage.add(new JLabel(resourceMap.getString("lblOverrideUnsalvageable.text")), gridBagConstraints);

        // Initialize the tracking ArrayLists
        salvageUnitLabel = new ArrayList<>();
        salvageBoxes = new ArrayList<>();
        soldUnitBoxes = new ArrayList<>();
        escapeBoxes = new ArrayList<>();
        overrideUnsalvageableBoxes = new ArrayList<>();
        buttonsSalvageEditUnit = new ArrayList<>();

        // Create the GridBagConstraint to use for the buttons
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);

        for (TestUnit unit : tracker.getPotentialSalvage()) {
            // Initial variable work
            gridx = 0;
            salvageableUnites.add(unit);
            UnitStatus status = tracker.getSalvageStatus().get(unit.getId());

            // Initial update to the GridBagConstraints
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.gridy = gridY++;
            if (salvageIndex == tracker.getPotentialSalvage().size() - 1) {
                gridBagConstraints.weighty = 1.0;
            }

            // Now, we start creating the boxes
            boolean automaticallySelectSalvage = (isSalvageDeferred) ||
                                                       (!tracker.usesSalvageExchange() && maxSalvagePct >= 100);

            boolean unsalvageable = tracker.isUnsalvageable(unit);

            JLabel salvageUnit = new JLabel(getSalvageDescription(status, unsalvageable));
            salvageUnitLabel.add(salvageUnit);
            gridBagConstraints.gridx = gridx++;
            pnlSalvage.add(salvageUnit, gridBagConstraints);

            JCheckBox salvaged = new JCheckBox("");
            salvaged.setName("salvaged");
            salvaged.getAccessibleContext().setAccessibleName(resourceMap.getString("lblSalvage.text"));
            salvaged.setEnabled(!tracker.usesSalvageExchange() || isSalvageDeferred);
            salvaged.setSelected(automaticallySelectSalvage);
            salvaged.addItemListener(evt -> checkSalvageRights());
            salvageBoxes.add(salvaged);
            gridBagConstraints.anchor = GridBagConstraints.NORTH;
            gridBagConstraints.gridx = gridx++;
            pnlSalvage.add(salvaged, gridBagConstraints);

            JCheckBox sold = new JCheckBox("");
            sold.setName("sold");
            sold.getAccessibleContext().setAccessibleName(resourceMap.getString("lblSell.text"));
            sold.setEnabled(!tracker.usesSalvageExchange() && tracker.getCampaign().getCampaignOptions().get(CampaignOption.SELL_UNITS));
            sold.addItemListener(evt -> checkSalvageRights());
            sold.setVisible(!isSalvageDeferred);
            soldUnitBoxes.add(sold);
            gridBagConstraints.gridx = gridx++;
            pnlSalvage.add(sold, gridBagConstraints);

            JCheckBox escaped = new JCheckBox("");
            escaped.setName("escaped");
            escaped.getAccessibleContext().setAccessibleName(resourceMap.getString("lblEscaped.text"));
            escaped.setEnabled(!(unit.getEntity().isDestroyed() || unit.getEntity().isDoomed()));
            escaped.setSelected(!unsalvageable && !status.isLikelyCaptured());
            escaped.addItemListener(evt -> checkSalvageRights());
            escaped.setActionCommand(unit.getEntity().getExternalIdAsString());
            escapeBoxes.add(escaped);
            gridBagConstraints.gridx = gridx++;
            pnlSalvage.add(escaped, gridBagConstraints);

            // Units that are normally unsalvageable can have that status overridden. Every row gets a box, so the
            // list stays aligned with the others, but only the unsalvageable rows show it.
            JCheckBox overrideUnsalvageable = new JCheckBox("");
            overrideUnsalvageable.setName("overrideUnsalvageable");
            overrideUnsalvageable.getAccessibleContext()
                  .setAccessibleName(resourceMap.getString("lblOverrideUnsalvageable.text"));
            overrideUnsalvageable.setToolTipText(resourceMap.getString("overrideUnsalvageable.tooltip"));
            overrideUnsalvageable.setVisible(unsalvageable);
            int rowIndex = overrideUnsalvageableBoxes.size();
            overrideUnsalvageable.addItemListener(evt -> {
                if (overrideUnsalvageable.isSelected()) {
                    salvageBoxes.get(rowIndex).setSelected(automaticallySelectSalvage);
                }
                checkSalvageRights();
            });
            overrideUnsalvageableBoxes.add(overrideUnsalvageable);
            gridBagConstraints.gridx = gridx++;
            pnlSalvage.add(overrideUnsalvageable, gridBagConstraints);

            JButton btnSalvageViewUnit = new JButton("View Unit");
            btnSalvageViewUnit.setActionCommand(unit.getId().toString());
            btnSalvageViewUnit.addActionListener(new ViewUnitListener(true));
            gridBagConstraints.gridx = gridx++;
            pnlSalvage.add(btnSalvageViewUnit, gridBagConstraints);

            JButton btnSalvageEditUnit = new JButton("Edit Unit");
            btnSalvageEditUnit.setName(Integer.toString(salvageIndex++));
            btnSalvageEditUnit.setActionCommand(unit.getId().toString());
            btnSalvageEditUnit.addActionListener(new EditUnitListener(true));
            buttonsSalvageEditUnit.add(btnSalvageEditUnit);
            gridBagConstraints.gridx = gridx;
            pnlSalvage.add(btnSalvageEditUnit, gridBagConstraints);
        }

        checkSalvageRights();
        return pnlSalvage;
    }

    // region Make Prisoner

    /**
     * Sub-function of initComponents. Makes the Prisoner Panel.
     *
     * @return the Prisoner Panel
     */
    private JPanel makePrisonerStatusPanel() {
        JPanel pnlPrisonerStatus = new JPanel();
        pnlPrisonerStatus.setLayout(new GridBagLayout());

        int gridx = 1;

        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = gridx++;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.CENTER;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPrisonerStatus.add(new JLabel(resourceMap.getString("hits")), gridBagConstraints);

        gridBagConstraints.gridx = gridx++;
        pnlPrisonerStatus.add(new JLabel(resourceMap.getString("prisoner")), gridBagConstraints);

        gridBagConstraints.gridx = gridx;
        pnlPrisonerStatus.add(new JLabel(resourceMap.getString("kia")), gridBagConstraints);

        int prisonerIndex = 0;
        int gridY = 2;

        Hashtable<Integer, JLabel> labelTable = new Hashtable<>();
        labelTable.put(0, new JLabel("0"));
        labelTable.put(1, new JLabel("1"));
        labelTable.put(2, new JLabel("2"));
        labelTable.put(3, new JLabel("3"));
        labelTable.put(4, new JLabel("4"));
        labelTable.put(5, new JLabel("5"));

        for (OppositionPersonnelStatus status : tracker.getSortedPrisoners()) {
            oppositionPersonnelStatuses.add(status);

            gridx = 0;

            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = gridx++;
            gridBagConstraints.gridy = gridY++;
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.insets = new Insets(5, 5, 0, 0);
            gridBagConstraints.weightx = 0.0;
            if (prisonerIndex == tracker.getOppositionPersonnel().size() - 1) {
                gridBagConstraints.weighty = 1.0;
            }

            JLabel nameLbl = new JLabel("<html>" +
                                              status.getName() +
                                              "<br><i> " +
                                              status.getUnitName() +
                                              "</i></html>");
            pnlPrisonerStatus.add(nameLbl, gridBagConstraints);

            JSlider hitSlider = new JSlider(JSlider.HORIZONTAL, 0, 5, Math.min(status.getHits(), 5));
            hitSlider.setName(Integer.toString(prisonerIndex));
            hitSlider.setMajorTickSpacing(1);
            hitSlider.setPaintTicks(true);
            hitSlider.setLabelTable(labelTable);
            hitSlider.setPaintLabels(true);
            hitSlider.setSnapToTicks(true);
            pr_hitSliders.add(hitSlider);
            gridBagConstraints.anchor = GridBagConstraints.NORTH;
            gridBagConstraints.gridx = gridx++;
            pnlPrisonerStatus.add(hitSlider, gridBagConstraints);

            JCheckBox prisonerCapturedCheck = new JCheckBox("");
            prisonerCapturedCheck.setName("prisonerCapturedCheck");
            prisonerCapturedCheck.getAccessibleContext().setAccessibleName(resourceMap.getString("prisoner"));
            prisonerCapturedCheck.setSelected(status.isCaptured());
            prisonerCapturedCheck.addItemListener(evt -> checkPrisonerStatus());
            prisonerCapturedCheckboxes.add(prisonerCapturedCheck);
            gridBagConstraints.gridx = gridx++;
            pnlPrisonerStatus.add(prisonerCapturedCheck, gridBagConstraints);

            JCheckBox kiaCheck = new JCheckBox("");
            kiaCheck.setName("kiaCheck");
            kiaCheck.getAccessibleContext().setAccessibleName(resourceMap.getString("kia"));
            kiaCheck.addItemListener(evt -> checkPrisonerStatus());
            prisonerKiaCheckboxes.add(kiaCheck);
            gridBagConstraints.gridx = gridx++;
            pnlPrisonerStatus.add(kiaCheck, gridBagConstraints);

            JButton btnViewPrisoner = new JButton("View Personnel");
            btnViewPrisoner.addActionListener(evt -> showPerson(status, true));
            gridBagConstraints.gridx = gridx;
            pnlPrisonerStatus.add(btnViewPrisoner, gridBagConstraints);

            // if the person is dead, set the checkbox. Whether they were captured has already been rolled by the
            // tracker, and the captured checkbox reflects that; rolling again here would make capture harder.
            if ((status.getHits() > 5) || status.isDead()) {
                kiaCheck.setSelected(true);
            }

            // When generating NPC personnel, we use placeholder characters and then later
            // re-assign their details to match expected values.
            // This causes a disconnect between their name, at point of creation, and the
            // name presented to the user.
            // We therefore need to re-generate the personality description at this point,
            // as this is the earliest point in which that description is visible to the
            // user
            writePersonalityDescription(status.getPerson());
            writeInterviewersNotes(status.getPerson());
            prisonerIndex++;
        }

        return pnlPrisonerStatus;
    }

    // region Make Kills

    /**
     * Sub-function of initComponents. Makes the Kills Panel.
     *
     * @return the Kills Panel
     */
    private JPanel makeKillsPanel() {
        JPanel pnlKills = new JPanel();
        killChoices = new Hashtable<>();
        pnlKills.setLayout(new GridBagLayout());

        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlKills.add(new JLabel(resourceMap.getString("kill")), gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        gridBagConstraints.weightx = 1.0;
        pnlKills.add(new JLabel(resourceMap.getString("claim")), gridBagConstraints);

        JComboBox<String> comboAssign;
        DefaultComboBoxModel<String> assignModel;
        int gridY = 2;
        int killIndex = 0;

        List<String> sortedKillNames = new ArrayList<>(tracker.getKillCredits().keySet());
        sortedKillNames.sort(new NaturalOrderComparator());
        for (String killName : sortedKillNames) {
            JLabel nameLbl = new JLabel(killName);
            assignModel = new DefaultComboBoxModel<>();
            assignModel.addElement(resourceMap.getString("none"));
            int index = 0;
            int selected = 0;
            if (null == tracker.getKillCredits().get(killName)) {
                continue;
            }
            for (Unit unit : tracker.getUnits()) {
                if (unit.getEntity() instanceof GunEmplacement) {
                    index++;
                    assignModel.addElement("AutoTurret, " + unit.getName());
                    if (unit.getId().toString().equals(tracker.getKillCredits().get(killName))) {
                        selected = index;
                    }
                } else if (unit.hasCommander()) {
                    // If there's no commander we don't need to show anything because we only credit kills to personnel.
                    index++;
                    assignModel.addElement(unit.getCommander().getFullTitle() + ", " + unit.getName());
                    if (unit.getId().toString().equals(tracker.getKillCredits().get(killName))) {
                        selected = index;
                    }
                }
            }
            comboAssign = new JComboBox<>(assignModel);
            comboAssign.setSelectedIndex(selected);
            killChoices.put(killName, comboAssign);
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = gridY;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.insets = new Insets(5, 5, 0, 0);
            gridBagConstraints.weightx = 0.0;
            if (killIndex == tracker.getKillCredits().size() - 1) {
                gridBagConstraints.weighty = 1.0;
            }
            pnlKills.add(nameLbl, gridBagConstraints);
            gridBagConstraints.gridx = 1;
            pnlKills.add(comboAssign, gridBagConstraints);
            gridY++;
            killIndex++;
        }
        return pnlKills;
    }

    // region Make Rewards

    /**
     * Sub-function of initComponents. Makes the Rewards Panel.
     *
     * @return the Rewards Panel
     */
    private JPanel makeRewardsPanel() {
        JPanel pnlRewards = new JPanel();
        pnlRewards.setLayout(new GridBagLayout());
        lootBoxes = new ArrayList<>();
        int gridY = 0;
        int lootIndex = 0;
        GridBagConstraints gridBagConstraints;
        for (Loot loot : loots) {
            JCheckBox box = new JCheckBox(loot.getShortDescription());
            box.setSelected(true);
            lootBoxes.add(box);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = gridY;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            gridBagConstraints.weightx = 1.0;
            if (lootIndex == loots.size() - 1) {
                gridBagConstraints.weighty = 1.0;
            }
            gridBagConstraints.insets = new Insets(5, 5, 0, 0);
            pnlRewards.add(box, gridBagConstraints);
            gridY++;
            lootIndex++;
        }
        return pnlRewards;
    }

    // region Make Objective

    /**
     * Sub-function of initComponents. Makes the Objective Status panel.
     *
     * @return the Objective Status panel
     */
    private JPanel makeObjectiveStatusPanel() {
        JPanel pnlObjectiveStatus = new JPanel();
        pnlObjectiveStatus.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        gbc.insets = new Insets(5, 5, 0, 0);
        pnlObjectiveStatus.add(new JLabel("Objectives:"), gbc);
        objectiveCheckboxes = new HashMap<>();
        objectiveOverrideCheckboxes = new HashMap<>();

        objectiveProcessor.evaluateScenarioObjectives(tracker);

        Map<ScenarioObjective, Set<String>> potentialObjectiveUnits = objectiveProcessor.getPotentialObjectiveUnits();
        Map<ScenarioObjective, Set<String>> qualifyingObjectiveUnits = objectiveProcessor.getQualifyingObjectiveUnits();

        for (ScenarioObjective objective : tracker.getScenario().getScenarioObjectives()) {
            // first, we determine the list of units that are potentially associated with
            // the current objective
            List<String> currentObjectiveUnits = new ArrayList<>();
            for (String unitID : potentialObjectiveUnits.get(objective)) {
                UUID uuid = UUID.fromString(unitID);
                if (tracker.getAllInvolvedUnits().containsKey(uuid)) {
                    currentObjectiveUnits.add(unitID);
                }
            }

            // if it's a custom objective or there are no associated units, we display
            // a single line and an override
            if (currentObjectiveUnits.isEmpty()) {
                JCheckBox chkObjective = new JCheckBox();
                chkObjective.setText(objective.getDescription());
                chkObjective.setForeground(Color.RED);
                gbc.gridy++;
                pnlObjectiveStatus.add(chkObjective, gbc);
                objectiveOverrideCheckboxes.put(objective, chkObjective);

                chkObjective.addItemListener(e -> {
                    JCheckBox source = (JCheckBox) e.getSource();
                    source.setForeground(source.isSelected() ? Color.green.darker() : Color.RED);
                });

                continue;
            }

            // each "standard" objective has a list of units that determine whether it's
            // completed
            // the objective matrix contains a set of unit IDs that meet the objective
            JLabel lblObjective = new JLabel(objective.toShortString());
            gbc.gridy++;
            pnlObjectiveStatus.add(lblObjective, gbc);

            objectiveCheckboxes.put(objective, new ArrayList<>());

            for (String unitID : currentObjectiveUnits) {
                UUID uuid = UUID.fromString(unitID);

                JCheckBox chkItemState = new JCheckBox(tracker.getAllInvolvedUnits().get(uuid).getShortName());
                chkItemState.setSelected(qualifyingObjectiveUnits.get(objective).contains(unitID));
                chkItemState.setActionCommand(unitID);
                ObjectiveCheckboxEntry entry = new ObjectiveCheckboxEntry(chkItemState);
                chkItemState.addItemListener(e -> {
                    entry.manuallySet = true;
                    updateObjectiveDisplay(objective, lblObjective);
                });
                gbc.gridy++;
                pnlObjectiveStatus.add(chkItemState, gbc);
                objectiveCheckboxes.get(objective).add(entry);
            }

            updateObjectiveDisplay(objective, lblObjective);
        }
        // To push the objective list up to the top of the panel
        gbc.gridy++;
        gbc.weighty = 1.0;
        JLabel lblPlaceholder = new JLabel(" ");
        pnlObjectiveStatus.add(lblPlaceholder, gbc);
        return pnlObjectiveStatus;
    }

    // region Make Preview

    /**
     * Sub-function of initComponents. Makes the final panel.
     *
     * @return the preview panel
     */
    private JPanel makePreviewPanel() {
        JPanel pnlPreview = new DefaultMHQScrollablePanel(frame, "Test");
        choiceStatus = new JComboBox<>();
        txtReport = new MarkdownEditorPanel("After-Action Report");
        txtRecoveredUnits = new JTextArea();
        txtRecoveredPilots = new JTextArea();
        txtMissingUnits = new JTextArea();
        txtMissingPilots = new JTextArea();
        txtDeadPilots = new JTextArea();
        txtSalvage = new JTextArea();
        txtRewards = new JEditorPane();
        JLabel lblStatus = new JLabel();

        pnlPreview.setLayout(new GridBagLayout());

        JPanel pnlStatus = new JPanel();

        lblStatus.setText(resourceMap.getString("lblStatus.text"));
        DefaultComboBoxModel<ScenarioStatus> scenarioStatusModel = new DefaultComboBoxModel<>(ScenarioStatus.values());
        scenarioStatusModel.removeElement(ScenarioStatus.CURRENT);
        choiceStatus.setModel(scenarioStatusModel);
        choiceStatus.setName("choiceStatus");

        // dynamically update victory/defeat dropdown based on objective checkboxes
        ScenarioStatus scenarioStatus = objectiveProcessor.determineScenarioStatus(tracker.getScenario(),
              getObjectiveOverridesStatus(),
              getObjectiveUnitCounts());
        choiceStatus.setSelectedItem(scenarioStatus);

        pnlStatus.setLayout(new FlowLayout(FlowLayout.LEADING, 5, 5));
        pnlStatus.add(lblStatus);
        pnlStatus.add(choiceStatus);
        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPreview.add(pnlStatus, gridBagConstraints);

        txtRewards.setText(resourceMap.getString("none"));
        txtRewards.setContentType("text/html");
        txtRewards.setEditable(false);
        txtRewards.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "txtRewards.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.weightx = 1;
        gridBagConstraints.weighty = 0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPreview.add(txtRewards, gridBagConstraints);

        txtReport.setText("");
        txtReport.setPreferredSize(UIUtil.scaleForGUI(500, 300));
        txtReport.setMinimumSize(UIUtil.scaleForGUI(500, 300));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        pnlPreview.add(txtReport, gridBagConstraints);

        txtRecoveredUnits.setName("txtRecoveredUnits");
        txtRecoveredUnits.setText(resourceMap.getString("none"));
        txtRecoveredUnits.setEditable(false);
        txtRecoveredUnits.setLineWrap(true);
        txtRecoveredUnits.setWrapStyleWord(true);
        txtRecoveredUnits.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "txtRecoveredUnits.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 0.5;
        gridBagConstraints.weighty = 0.5;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPreview.add(txtRecoveredUnits, gridBagConstraints);

        txtRecoveredPilots.setName("txtRecoveredPilots");
        txtRecoveredPilots.setText(resourceMap.getString("none"));
        txtRecoveredPilots.setEditable(false);
        txtRecoveredPilots.setLineWrap(true);
        txtRecoveredPilots.setWrapStyleWord(true);
        txtRecoveredPilots.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "txtRecoveredPilots.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 0.5;
        gridBagConstraints.weighty = 0.5;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPreview.add(txtRecoveredPilots, gridBagConstraints);

        txtMissingUnits.setName("txtMissingUnits");
        txtMissingUnits.setText(resourceMap.getString("none"));
        txtMissingUnits.setEditable(false);
        txtMissingUnits.setLineWrap(true);
        txtMissingUnits.setWrapStyleWord(true);
        txtMissingUnits.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "txtMissingUnits.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 0.5;
        gridBagConstraints.weighty = 0.5;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPreview.add(txtMissingUnits, gridBagConstraints);

        txtMissingPilots.setName("txtMissingPilots");
        txtMissingPilots.setText(resourceMap.getString("none"));
        txtMissingPilots.setEditable(false);
        txtMissingPilots.setLineWrap(true);
        txtMissingPilots.setWrapStyleWord(true);
        txtMissingPilots.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "txtMissingPilots.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 0.5;
        gridBagConstraints.weighty = 0.5;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPreview.add(txtMissingPilots, gridBagConstraints);

        txtSalvage.setName("txtSalvage");
        txtSalvage.setText("None");
        txtSalvage.setEditable(false);
        txtSalvage.setLineWrap(true);
        txtSalvage.setWrapStyleWord(true);
        txtSalvage.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "txtSalvagedUnits.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 0.5;
        gridBagConstraints.weighty = 0.5;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPreview.add(txtSalvage, gridBagConstraints);

        txtDeadPilots.setName("txtDeadPilots");
        txtDeadPilots.setText(resourceMap.getString("none"));
        txtDeadPilots.setEditable(false);
        txtDeadPilots.setLineWrap(true);
        txtDeadPilots.setWrapStyleWord(true);
        txtDeadPilots.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "txtDeadPilots.title")), BorderFactory.createEmptyBorder(5, 5, 5, 5)));
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.weightx = 0.5;
        gridBagConstraints.weighty = 0.5;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        pnlPreview.add(txtDeadPilots, gridBagConstraints);

        return pnlPreview;
    }

    // region Misc

    /**
     * These need to be migrated to the Suite Constants / Suite Options Setup
     */
    private void setUserPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(ResolveScenarioWizardDialog.class);
            this.setName("dialog");
            preferences.manage(new JWindowPreference(this));
        } catch (Exception ex) {
            logger.error("Failed to set user preferences", ex);
        }
    }

    /**
     * @param toWrap          - A JPanel to work with
     * @param scrPane         - JScrollPane to use, or null, and we'll make a new one
     * @param instructionText - The text for the instruction box
     *
     * @return A new JPanel containing the instruction text box above toWrap
     */
    private JPanel wrapWithInstructions(JPanel toWrap, JScrollPane scrPane, String instructionText) {
        JTextArea instructions = new JTextArea();
        instructions.setText(instructionText);
        instructions.setEditable(false);
        instructions.setLineWrap(true);
        instructions.setWrapStyleWord(true);
        instructions.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(resourceMap.getString(
              "txtInstructions.title")), BorderFactory.createEmptyBorder(scaleForGUI(5), scaleForGUI(5),
              scaleForGUI(5), scaleForGUI(5))));
        // Before pack(), a wrapping text area with no width requests just one line on the first tab.
        instructions.setSize(scaleForGUI(800), instructions.getPreferredSize().height);

        JPanel container = new JPanel(new GridBagLayout());
        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = GridBagConstraints.NORTH;
        container.add(instructions, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTH;

        scrPane = null != scrPane ? scrPane : new FastJScrollPane();
        scrPane.setViewportView(toWrap);
        container.add(scrPane, gridBagConstraints);

        return container;
    }

    // region Inter-tab updates

    /**
     * Something changed on the Units panel, update objective panel based on current unit status.
     */
    private void updateFromUnitsTab() {
        for (JCheckBox box : checkboxesTotaled) {
            UUID id = UUID.fromString(box.getActionCommand());
            if (tracker.isWindRemoval(id)) {
                continue;
            }
            objectiveProcessor.updateObjectiveEntityState(tracker.getAllInvolvedUnits().get(id),
                  false,
                  box.isSelected(),
                  !tracker.playerHasBattlefieldControl());
        }
        for (WindRemoval removal : tracker.getWindRemovals()) {
            // A survivor goes home even if immobilized. It has not necessarily reached a map edge.
            objectiveProcessor.updateObjectiveEntityState(removal.getEntity(), false,
                  removal.getEntity().isDestroyed(), false);
        }
    }

    /**
     * Something changed on the Salvage panel, update objective panel based on current salvage status.
     */
    private void updateFromSalvageTab() {
        for (JCheckBox box : escapeBoxes) {
            UUID id = UUID.fromString(box.getActionCommand());
            objectiveProcessor.updateObjectiveEntityState(tracker.getAllInvolvedUnits().get(id),
                  box.isSelected(),
                  false,
                  tracker.playerHasBattlefieldControl());
        }
    }

    /**
     * Syncs the objective checkboxes with the current evaluation state of the objective processor. Called after unit or
     * salvage statuses are updated to keep the objectives panel current.
     */
    private void recheckObjectives() {
        Map<ScenarioObjective, Set<String>> qualifyingUnits = objectiveProcessor.getQualifyingObjectiveUnits();
        for (Map.Entry<ScenarioObjective, List<ObjectiveCheckboxEntry>> entry : objectiveCheckboxes.entrySet()) {
            ScenarioObjective objective = entry.getKey();
            Set<String> qualifying = qualifyingUnits.get(objective);
            if (qualifying == null) {
                continue;
            }
            for (ObjectiveCheckboxEntry checkboxEntry : entry.getValue()) {
                boolean autoValue = qualifying.contains(checkboxEntry.checkbox.getActionCommand());
                if (checkboxEntry.lastAutoValue == null || autoValue != checkboxEntry.lastAutoValue) {
                    // Auto-computed value changed (or first run) — underlying unit status changed,
                    // so discard any manual override and apply the new value.
                    checkboxEntry.manuallySet = false;
                    checkboxEntry.lastAutoValue = autoValue;
                    checkboxEntry.checkbox.setSelected(autoValue);
                } else if (!checkboxEntry.manuallySet) {
                    checkboxEntry.checkbox.setSelected(autoValue);
                }
                // else: auto value unchanged and user has manually overridden it — preserve their choice
            }
        }
    }

    /**
     * Updates the final panel with information taken from the other ones.
     */
    private void updatePreviewPanel() {
        // set victory/defeat status based on scenario objectives
        ScenarioStatus scenarioStatus = objectiveProcessor.determineScenarioStatus(tracker.getScenario(),
              getObjectiveOverridesStatus(),
              getObjectiveUnitCounts());
        choiceStatus.setSelectedItem(scenarioStatus);

        // do a "dry run" of the scenario objectives to output a report
        StringBuilder reportText = new StringBuilder();

        if (tracker.getScenario().hasObjectives()) {
            for (ScenarioObjective objective : tracker.getScenario().getScenarioObjectives()) {
                int qualifyingUnitCount = 0;

                if (objectiveCheckboxes.containsKey(objective)) {
                    for (ObjectiveCheckboxEntry entry : objectiveCheckboxes.get(objective)) {
                        if (entry.checkbox.isSelected()) {
                            qualifyingUnitCount++;
                        }
                    }
                }

                Boolean override = null;
                if (objectiveOverrideCheckboxes.containsKey(objective)) {
                    override = objectiveOverrideCheckboxes.get(objective).isSelected();
                }

                reportText.append(objectiveProcessor.processObjective(campaign,
                      objective,
                      qualifyingUnitCount,
                      override,
                      tracker,
                      true));
                reportText.append('\n');
            }

            txtReport.setText(reportText.toString());
        }

        // pilots first
        StringBuilder missingNames = new StringBuilder();
        StringBuilder kiaNames = new StringBuilder();
        StringBuilder recoverNames = new StringBuilder();
        for (int i = 0; i < personStatuses.size(); i++) {
            PersonStatus status = personStatuses.get(i);
            if (hitSliders.get(i).getValue() >= 6 || kiaButtons.get(i).isSelected()) {
                kiaNames.append(status.getName()).append('\n');
            } else if (miaButtons.get(i).isSelected()) {
                missingNames.append(status.getName()).append('\n');
            } else {
                recoverNames.append(status.getName()).append('\n');
            }
        }
        txtRecoveredPilots.setText(recoverNames.toString());
        txtMissingPilots.setText(missingNames.toString());
        txtDeadPilots.setText(kiaNames.toString());

        // now units
        StringBuilder recoverUnits = new StringBuilder();
        StringBuilder missUnits = new StringBuilder();
        for (int i = 0; i < checkboxesTotaled.size(); i++) {
            String name = unitStatuses.get(i).getName();
            if (checkboxesTotaled.get(i).isSelected()) {
                missUnits.append(name).append('\n');
            } else {
                recoverUnits.append(name).append('\n');
            }
        }
        txtRecoveredUnits.setText(recoverUnits.toString());
        txtMissingUnits.setText(missUnits.toString());

        // now salvage
        StringBuilder salvageUnits = new StringBuilder();
        for (int i = 0; i < salvageBoxes.size(); i++) {
            JCheckBox box = salvageBoxes.get(i);
            if (box.isSelected()) {
                salvageUnits.append(salvageableUnites.get(i).getName()).append('\n');
            }
        }
        txtSalvage.setText(salvageUnits.toString());

        // now rewards
        StringBuilder claimed = new StringBuilder();
        for (int i = 0; i < lootBoxes.size(); i++) {
            JCheckBox box = lootBoxes.get(i);
            if (box.isSelected()) {
                claimed.append(loots.get(i).getShortDescription()).append('\n');
            }
        }
        txtRewards.setText(claimed.toString());
        SwingUtilities.invokeLater(() -> scrPreviewPanel.getVerticalScrollBar().setValue(0));
    }

    // region Tab Movement

    /**
     * Go to next tab, if there is one. Button listener.
     */
    private void next() {
        for (int i = tabMain.getSelectedIndex() + 1; i < tabMain.getTabCount(); i++) {
            if (tabMain.isEnabledAt(i)) {
                tabMain.setSelectedIndex(i);
                break;
            }
        }
    }

    /**
     * Go to previous tab, if there is one. Button listener.
     */
    private void back() {
        for (int i = tabMain.getSelectedIndex() - 1; i >= 0; i--) {
            if (tabMain.isEnabledAt(i)) {
                tabMain.setSelectedIndex(i);
                break;
            }
        }
    }

    /**
     * Update buttons and status because the tab changed. Event Listener.
     */
    private void tabChanged() {
        int current = tabMain.getSelectedIndex();
        boolean nextEnable = false;
        boolean prevEnable = false;

        for (int i = current + 1; i < tabMain.getTabCount(); i++) {
            if (tabMain.isEnabledAt(i)) {
                nextEnable = true;
                break;
            }
        }

        for (int i = current - 1; i >= 0; i--) {
            if (tabMain.isEnabledAt(i)) {
                prevEnable = true;
                break;
            }
        }

        btnBack.setEnabled(prevEnable);
        btnNext.setEnabled(nextEnable);

        btnFinish.setEnabled(current == tabMain.getTabCount() - 1);
        // Let's just call these all on tab change for safety for now
        updateFromUnitsTab();
        updateFromSalvageTab();
        recheckObjectives();
        updatePreviewPanel();
    }

    // region Finish

    private void savePersonStatus(int index) {
        PersonStatus status = personStatuses.get(index);
        if (hitSliders.get(index).isEnabled()) {
            status.setHits(hitSliders.get(index).getValue());
        }
        status.setMissing(miaButtons.get(index).isSelected());
        status.setDead(kiaButtons.get(index).isSelected());
    }

    /**
     * End the wizard and update everything in the game that results from it.
     */
    private void finish() {
        // unit status
        for (JCheckBox box : checkboxesTotaled) {
            UUID id = UUID.fromString(box.getActionCommand());
            if (null == tracker.getUnitsStatus().get(id)) {
                continue;
            }
            tracker.getUnitsStatus().get(id).setTotalLoss(box.isSelected());
        }

        // now personnel
        for (int i = 0; i < personStatuses.size(); i++) {
            savePersonStatus(i);
        }

        // now prisoners
        for (int i = 0; i < oppositionPersonnelStatuses.size(); i++) {
            OppositionPersonnelStatus status = oppositionPersonnelStatuses.get(i);

            if (pr_hitSliders.get(i).isEnabled()) {
                status.setHits(pr_hitSliders.get(i).getValue());
            }
            status.setCaptured(prisonerCapturedCheckboxes.get(i).isSelected());
            status.setDead(prisonerKiaCheckboxes.get(i).isSelected());
        }

        // now salvage
        for (int i = 0; i < salvageBoxes.size(); i++) {
            JCheckBox salvaged = salvageBoxes.get(i);
            JCheckBox sold = soldUnitBoxes.get(i);
            JCheckBox escaped = escapeBoxes.get(i);
            if (isUnsalvageableAndNotOverridden(i)) {
                // Not recoverable, so it is neither salvaged, sold, nor left for the employer
                continue;
            }
            if (salvaged.isSelected()) {
                tracker.salvageUnit(i);
            } else if (sold.isSelected()) {
                tracker.sellUnit(i);
            } else if (!escaped.isSelected()) { // Only salvage if they don't escape
                tracker.doNotSalvageUnit(i);
            }
        }

        // now DropShip bonuses (if any)
        if (tracker.getDropShipBonus().isPositive()) {
            tracker.getCampaign().getPlayerForce().getFinances()
                  .credit(TransactionType.MISCELLANEOUS,
                        tracker.getCampaign().getLocalDate(),
                        tracker.getDropShipBonus(),
                        resourceMap.getString("dropShipBonus.text"));

            campaign.addReport(FINANCES, String.format(resourceMap.getString("dropShipBonus.report"),
                  tracker.getDropShipBonus().toAmountString()));
        }

        // now assign kills
        for (String killName : tracker.getKillCredits().keySet()) {
            if (killChoices.get(killName).getSelectedIndex() == 0) {
                tracker.getKillCredits().put(killName, "None");
            } else {
                Unit u = tracker.getUnits().get(killChoices.get(killName).getSelectedIndex() - 1);
                if (null != u) {
                    tracker.getKillCredits().put(killName, u.getId().toString());
                }
            }
        }

        tracker.assignKills();

        boolean isResupply = tracker.getScenario().getStratConScenarioType().isResupply();
        boolean isOverallVictory = ((ScenarioStatus) Objects.requireNonNull(choiceStatus.getSelectedItem())).isOverallVictory();
        if (isOverallVictory || isResupply) {
            for (int i = 0; i < lootBoxes.size(); i++) {
                JCheckBox box = lootBoxes.get(i);
                if (box.isSelected() && (!isResupply || loots.get(i).getName().equals(RESUPPLY_LOOT_BOX_NAME))) {
                    tracker.addLoot(loots.get(i));
                }
            }
        }

        // Collect forces and units selected as reinforcements
        HashMap<Integer, List<UUID>> linkedForces = new HashMap<>();

        for (JCheckBox box : chkReinforcements) {
            if (box.isSelected()) {
                UUID id = UUID.fromString(box.getActionCommand());

                if (!linkedForces.containsKey(campaign.getUnit(id).getFormationId())) {
                    List<UUID> unitList = new ArrayList<>();
                    linkedForces.put(campaign.getUnit(id).getFormationId(), unitList);
                    reinforcementsSent = true;
                }
                linkedForces.get(campaign.getUnit(id).getFormationId()).add(id);
            }
        }

        // now process
        tracker.resolveScenario((ScenarioStatus) choiceStatus.getSelectedItem(), txtReport.getText(),
              SalvageRecoveryConsole::showRecovery);

        if (tracker.getScenario().hasObjectives()) {
            // process objectives here
            for (ScenarioObjective objective : tracker.getScenario().getScenarioObjectives()) {
                int qualifyingUnitCount = 0;

                if (objectiveCheckboxes.containsKey(objective)) {
                    for (ObjectiveCheckboxEntry entry : objectiveCheckboxes.get(objective)) {
                        if (entry.checkbox.isSelected()) {
                            qualifyingUnitCount++;
                        }
                    }
                }

                Boolean override = null;
                if (objectiveOverrideCheckboxes.containsKey(objective)) {
                    override = objectiveOverrideCheckboxes.get(objective).isSelected();
                }

                objectiveProcessor.processObjective(campaign, objective, qualifyingUnitCount, override, tracker, false);
            }
        }

        // Runs before processScenarioCompletion so the Essential (strategic-objective) lookup can still resolve the
        // scenario against its StratCon track, which processScenarioCompletion removes it from.
        if (tracker.getScenario() instanceof AtBScenario preCompletionScenario) {
            TwoConsecutiveTracks.processScenarioResolution(campaign,
                  preCompletionScenario.getContract(campaign), preCompletionScenario);
        }

        StratConRulesManager.processScenarioCompletion(tracker);

        if (reinforcementsSent &&
                  tracker.getScenario().getStatus().isOverallVictory() &&
                  tracker.getScenario().getLinkedScenario() != 0) {

            StratConRulesManager.linkedScenarioProcessing(tracker, linkedForces);
        }

        aborted = false;
        this.setVisible(false);

        // Whether the outcome moves morale at all is decided inside, for every caller.
        if (tracker.getScenario() instanceof AtBScenario atBScenario) {
            MHQMorale.processMoraleChangeFromScenario(atBScenario.getContract(campaign),
                  atBScenario.getStatus(), atBScenario.getStratConScenarioType());
        }
    }

    private void cancel() {
        setVisible(false);
    }

    // region Misc II

    /**
     * Figures out which tabs should be enabled. Needs to be called after all tabs are generated.
     */
    private void setEnabledTabs() {
        for (int i = 0; i < tabMain.getTabCount(); i++) {
            boolean enable = switch (tabMain.getTitleAt(i)) {
                case UNITS_PANEL -> !tracker.getUnitsStatus().isEmpty();
                case OBJECTIVE_PANEL -> tracker.getScenario().hasObjectives();
                case PILOT_PANEL -> !tracker.getPeopleStatus().isEmpty();
                case PRISONER_PANEL -> !tracker.getOppositionPersonnel().isEmpty();
                case SALVAGE_PANEL -> !tracker.getPotentialSalvage().isEmpty() &&
                                            tracker.getMission() != null &&
                                            campaign.getCampaignOptions()
                                                  .get(CampaignOption.SALVAGE_SYSTEM)
                                                  .getSalvage()
                                                  .canRecoverSalvage(tracker.getMission());
                case KILLS_PANEL -> !tracker.getKillCredits().isEmpty();
                case REWARD_PANEL -> !loots.isEmpty();
                case PREVIEW_PANEL -> true;
                default -> tabMain.getComponentAt(i) == windPanel;
            };
            tabMain.setEnabledAt(i, enable);
        }
    }

    /**
     * Count up the selected objective checkboxes
     *
     * @return a mapping of selected objective checkboxes and their counts
     */
    private Map<ScenarioObjective, Integer> getObjectiveUnitCounts() {
        Map<ScenarioObjective, Integer> objectiveUnitCounts = new HashMap<>();

        if (objectiveCheckboxes == null) {
            return objectiveUnitCounts;
        }

        for (ScenarioObjective objective : objectiveCheckboxes.keySet()) {
            int qualifyingUnitCount = 0;

            for (ObjectiveCheckboxEntry entry : objectiveCheckboxes.get(objective)) {
                if (entry.checkbox.isSelected()) {
                    qualifyingUnitCount++;
                }
            }

            objectiveUnitCounts.put(objective, qualifyingUnitCount);
        }

        return objectiveUnitCounts;
    }

    /**
     * Determine the status of each custom objective checkbox
     *
     * @return the true/false condition of custom objective checkboxes
     */
    private Map<ScenarioObjective, Boolean> getObjectiveOverridesStatus() {
        Map<ScenarioObjective, Boolean> objectiveOverrides = new HashMap<>();

        if (objectiveOverrideCheckboxes == null) {
            return objectiveOverrides;
        }

        for (ScenarioObjective objective : objectiveOverrideCheckboxes.keySet()) {
            objectiveOverrides.put(objective, objectiveOverrideCheckboxes.get(objective).isSelected());
        }

        return objectiveOverrides;
    }

    /**
     * Event listener for changes to prisoner status.
     */
    private void checkPrisonerStatus() {
        for (int i = 0; i < prisonerCapturedCheckboxes.size(); i++) {
            JCheckBox captured = prisonerCapturedCheckboxes.get(i);
            JCheckBox kia = prisonerKiaCheckboxes.get(i);
            JSlider wounds = pr_hitSliders.get(i);
            if (kia.isSelected()) {
                captured.setSelected(false);
                captured.setEnabled(false);
                wounds.setEnabled(false);
            } else if (captured.isSelected()) {
                captured.setEnabled(true);
                kia.setSelected(false);
                wounds.setEnabled(true);
            } else {
                captured.setEnabled(true);
                wounds.setEnabled(true);
            }
        }
    }

    /**
     * Builds the text shown for a unit on the salvage panel, flagging it if it is normally unsalvageable.
     *
     * @param status        the unit's status
     * @param unsalvageable whether the unit is normally unsalvageable
     *
     * @return the HTML description of the unit
     */
    private String getSalvageDescription(UnitStatus status, boolean unsalvageable) {
        String description = status.getDesc(true);
        if (!unsalvageable) {
            return description;
        }

        String marker = "<br><b>" + resourceMap.getString("lblUnsalvageable.text") + "</b>";
        return description.replace("</html>", marker + "</html>");
    }

    /**
     * @param index the index of the unit on the salvage panel
     *
     * @return {@code true} if the unit is normally unsalvageable and the player has not overridden that
     */
    private boolean isUnsalvageableAndNotOverridden(int index) {
        return tracker.isUnsalvageable(salvageableUnites.get(index)) &&
                     !overrideUnsalvageableBoxes.get(index).isSelected();
    }

    /**
     * Updates the salvage percentages used and such. Event listener for salvage changes.
     */
    private void checkSalvageRights() {
        // Perform a little magic to make sure we aren't trying to do more than one of
        // these things
        for (int i = 0; i < escapeBoxes.size(); i++) {
            JCheckBox salvaged = salvageBoxes.get(i);
            JCheckBox sold = soldUnitBoxes.get(i);
            JCheckBox escaped = escapeBoxes.get(i);
            if (isUnsalvageableAndNotOverridden(i)) {
                salvaged.setSelected(false);
                salvaged.setEnabled(false);
                sold.setSelected(false);
                sold.setEnabled(false);
                continue;
            }
            if (sold.isSelected()) {
                salvaged.setSelected(false);
                salvaged.setEnabled(false);
                escaped.setSelected(false);
                escaped.setEnabled(false);
            } else if (escaped.isSelected()) {
                salvaged.setSelected(false);
                salvaged.setEnabled(false);
                sold.setSelected(false);
                sold.setEnabled(false);
                buttonsSalvageEditUnit.get(i).setEnabled(false);
            } else if (salvaged.isSelected()) {
                sold.setSelected(false);
                sold.setEnabled(false);
                escaped.setSelected(false);
                escaped.setEnabled(false);
            } else {
                salvaged.setEnabled(!tracker.usesSalvageExchange() || isSalvageDeferred);
                sold.setEnabled(!tracker.usesSalvageExchange() &&
                                      tracker.getCampaign().getCampaignOptions().get(CampaignOption.SELL_UNITS));
                escaped.setEnabled(true);
                buttonsSalvageEditUnit.get(i).setEnabled(true);
            }
        }

        if (tracker.getMission() == null || tracker.usesSalvageExchange()) {
            return;
        }
        salvageEmployer = tracker.getMission().getSalvagedByEmployerValue();
        salvageUnit = tracker.getMission().getSalvagedByUnitValue();
        for (int i = 0; i < salvageBoxes.size(); i++) {
            // Skip the escaping units and those that cannot be recovered
            if (escapeBoxes.get(i).isSelected() || isUnsalvageableAndNotOverridden(i)) {
                continue;
            }

            // Set up the values
            if (salvageBoxes.get(i).isSelected() || soldUnitBoxes.get(i).isSelected()) {
                salvageUnit = salvageUnit.plus(salvageableUnites.get(i).getSellValue());
            } else {
                salvageEmployer = salvageEmployer.plus(salvageableUnites.get(i).getSellValue());
            }
        }

        currentSalvagePct = SalvageUtilities.calculateSalvagePercentage(salvageUnit, salvageEmployer);

        for (int i = 0; i < salvageBoxes.size(); i++) {
            // Skip the escaping units and those that cannot be recovered
            if (escapeBoxes.get(i).isSelected() || isUnsalvageableAndNotOverridden(i)) {
                continue;
            }

            if (!isSalvageDeferred) {
                // always eligible with 100% salvage rights even when current == max
                if ((currentSalvagePct > maxSalvagePct) && (maxSalvagePct < 100)) {
                    if (!salvageBoxes.get(i).isSelected()) {
                        salvageBoxes.get(i).setEnabled(false);
                    }

                    if (!soldUnitBoxes.get(i).isSelected()) {
                        soldUnitBoxes.get(i).setEnabled(false);
                    }
                }
            }
        }
        lblSalvageValueUnit2.setText(salvageUnit.toAmountAndSymbolString());
        lblSalvageValueEmployer2.setText(salvageEmployer.toAmountAndSymbolString());

        String salvageUsed = "<html>" +
                                   ((currentSalvagePct <= maxSalvagePct) ?
                                          "" :
                                          ReportingUtilities.spanOpeningWithCustomColor(MekHQ.getMHQOptions()
                                                                                              .getFontColorNegativeHexColor())) +
                                   currentSalvagePct +
                                   '%' +
                                   ((currentSalvagePct <= maxSalvagePct) ? "" : ReportingUtilities.CLOSING_SPAN_TAG) +
                                   "<span>(max " +
                                   maxSalvagePct +
                                   "%)</span></html>";

        lblSalvagePct2.setText(salvageUsed);
    }

    /**
     * Shows the info for the given unit in a dialog.
     *
     * @param id        - UUID of the unit to show
     * @param isSalvage - is this from the salvage page?
     */
    private void showUnit(UUID id, boolean isSalvage) {
        UnitStatus unitStatus;
        if (isSalvage) {
            unitStatus = tracker.getSalvageStatus().get(id);
        } else {
            unitStatus = tracker.getUnitsStatus().get(id);
        }

        if ((unitStatus == null) || (unitStatus.getEntity() == null)) {
            return;
        }
        new EntityReadoutDialog(frame, true, unitStatus.getEntity()).setVisible(true);
    }

    /**
     * Opens the unit damage editor for a given unit from the units or salvage panel
     *
     * @param id        - UUID of the unit to show
     * @param unitIndex - index into the unit UI elements lists
     * @param isSalvage - is this from the salvage page?
     */
    private void editUnit(UUID id, int unitIndex, boolean isSalvage) {
        UnitStatus unitStatus = (isSalvage ? tracker.getSalvageStatus() : tracker.getUnitsStatus()).get(id);
        if ((unitStatus == null) || (unitStatus.getEntity() == null)) {
            return;
        }

        UnitEditorDialog med = new UnitEditorDialog(frame, unitStatus.getEntity());
        med.setVisible(true);

        if (isSalvage) {
            salvageUnitLabel.get(unitIndex)
                  .setText(getSalvageDescription(unitStatus, tracker.isUnsalvageable(salvageableUnites.get(unitIndex))));
            checkSalvageRights();
        } else {
            labelsUnitName.get(unitIndex).setText(unitStatus.getDesc());
            if (tracker.isWindRemoval(id)) {
                updateWindReinforcement(unitIndex);
            } else {
                chkReinforcements.get(unitIndex).setEnabled(unitStatus.getUnit().isFunctional());
            }
        }
    }

    /**
     * Shows a person from the pilot or prisoner list in a dialog
     *
     * @param status     - the record to show
     * @param isPrisoner - are they a prisoner?
     */
    private void showPerson(PersonStatus status, boolean isPrisoner) {
        if (status == null) {
            return;
        }

        Person person;
        if (isPrisoner) {person = ((OppositionPersonnelStatus) status).getPerson();} else {
            Campaign campaign1 = tracker.getCampaign();
            final UUID id = status.getId();
            person = campaign1.getPlayerForce().getHumanResources().getPerson(id);
        }
        if (person == null) {
            logger.error("Failed to show person after selecting view personnel for a {} because the person could not " +
                               "be found.", (isPrisoner ? "Prisoner" : "member of the force"));
            return;
        }
        PersonViewPanel personViewPanel = new PersonViewPanel(person,
              tracker.getCampaign(),
              tracker.getCampaign().getGUI());
        final JDialog dialog = new JDialog(frame, isPrisoner ? "Prisoner View" : "Personnel View", true);
        dialog.getContentPane().setLayout(new GridBagLayout());

        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.CENTER;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;

        // scroll panel
        JScrollPane scrollPersonnelView = new FastJScrollPane();
        scrollPersonnelView.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPersonnelView.setViewportView(personViewPanel);
        dialog.getContentPane().add(scrollPersonnelView, gridBagConstraints);

        // Okay button
        JButton btn = new JButton(Messages.getString("Okay"));
        btn.addActionListener(e -> dialog.setVisible(false));
        dialog.getRootPane().setDefaultButton(btn);
        gridBagConstraints.gridy = 1;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.fill = GridBagConstraints.NONE;
        dialog.getContentPane().add(btn, gridBagConstraints);

        Dimension dimension = scaleForGUI(700, 700);
        dialog.setMinimumSize(dimension);
        dialog.setPreferredSize(dimension);
        dialog.validate();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    /**
     * Event handler for when the user clicks on an objective unit checkbox
     *
     * @param objective The objective to check
     * @param label     label to update
     */
    private void updateObjectiveDisplay(ScenarioObjective objective, JLabel label) {
        int qualifyingUnitCount = 0;

        for (ObjectiveCheckboxEntry entry : objectiveCheckboxes.get(objective)) {
            if (entry.checkbox.isSelected()) {
                qualifyingUnitCount++;
            }
        }

        label.setForeground(objectiveProcessor.objectiveMet(objective, qualifyingUnitCount) ?
                                  Color.green.darker() :
                                  Color.RED);
    }

    public boolean wasAborted() {
        return aborted;
    }

    /**
     * Wraps a per-unit objective checkbox and tracks whether the user has manually changed its state, so that
     * {@link #recheckObjectives()} can preserve user overrides on tab navigation.
     */
    private static class ObjectiveCheckboxEntry {
        final JCheckBox checkbox;
        boolean manuallySet = false;
        Boolean lastAutoValue = null;

        ObjectiveCheckboxEntry(JCheckBox checkbox) {
            this.checkbox = checkbox;
        }
    }

    private void updateWindReinforcement(int index) {
        JCheckBox reinforcement = chkReinforcements.get(index);
        UnitStatus status = unitStatuses.get(index);
        boolean available = !status.isTotalLoss() && Unit.isFunctional(status.getEntity());
        reinforcement.setEnabled(available);
        if (!available) {
            reinforcement.setSelected(false);
        }
    }

    private class CheckTotalListener implements ItemListener {
        @Override
        public void itemStateChanged(ItemEvent evt) {
            int idx = Integer.parseInt(((JCheckBox) evt.getItem()).getName());
            buttonsEditUnit.get(idx).setEnabled(!checkboxesTotaled.get(idx).isSelected());
            chkReinforcements.get(idx).setEnabled(!checkboxesTotaled.get(idx).isSelected());
        }
    }

    /**
     * Event handler for a KIA checkbox Manipulates other associated controls
     *
     * @author NickAragua
     */
    private record CheckBoxKIAListener(JSlider slider, JCheckBox checkbox) implements ItemListener {

        @Override
        public void itemStateChanged(ItemEvent e) {
            JCheckBox kiaChk = (JCheckBox) e.getSource();
            boolean enable = !kiaChk.isSelected();

            if (slider != null) {
                slider.setEnabled(enable);
            }

            if (checkbox != null) {
                checkbox.setEnabled(enable);
            }
        }
    }

    private class ViewUnitListener implements ActionListener {
        boolean salvage;

        public ViewUnitListener(boolean b) {
            salvage = b;
        }

        @Override
        public void actionPerformed(ActionEvent evt) {
            UUID id = UUID.fromString(evt.getActionCommand());
            showUnit(id, salvage);
        }
    }

    private class EditUnitListener implements ActionListener {
        boolean salvage = false;

        public EditUnitListener(boolean b) {
            salvage = b;
        }

        public EditUnitListener() {
        }

        @Override
        public void actionPerformed(ActionEvent evt) {
            UUID id = UUID.fromString(evt.getActionCommand());
            int idx = Integer.parseInt(((JButton) evt.getSource()).getName());
            editUnit(id, idx, salvage);
        }
    }

}
