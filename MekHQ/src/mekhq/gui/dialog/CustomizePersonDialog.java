/*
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

import static java.lang.Math.min;
import static mekhq.campaign.enums.DailyReportType.PERSONNEL;
import static mekhq.campaign.personnel.ATOWTraits.BLOODMARK;
import static mekhq.campaign.personnel.ATOWTraits.CONNECTIONS;
import static mekhq.campaign.personnel.ATOWTraits.EXTRA_INCOME;
import static mekhq.campaign.personnel.ATOWTraits.FAME;
import static mekhq.campaign.personnel.ATOWTraits.UNLUCKY;
import static mekhq.campaign.personnel.ATOWTraits.WEALTH;
import static mekhq.campaign.personnel.skills.Skill.getCountUpMaxValue;
import static mekhq.campaign.randomEvents.personalities.PersonalityController.writeInterviewersNotes;
import static mekhq.campaign.randomEvents.personalities.PersonalityController.writePersonalityDescription;
import static mekhq.campaign.randomEvents.personalities.PersonalityQuirk.personalityQuirksSortedAlphabetically;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.time.LocalDate;
import java.time.Period;
import java.util.*;
import javax.swing.*;

import jakarta.annotation.Nullable;
import megamek.client.generator.RandomCallsignGenerator;
import megamek.client.generator.RandomNameGenerator;
import megamek.client.ui.clientGUI.DialogOptionListener;
import megamek.client.ui.comboBoxes.MMComboBox;
import megamek.client.ui.panels.DialogOptionComponentYPanel;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.client.ui.util.UIUtil;
import megamek.codeUtilities.MathUtility;
import megamek.common.TechConstants;
import megamek.common.enums.Gender;
import megamek.common.equipment.EquipmentType;
import megamek.common.icons.portrait.PortraitImplantKind;
import megamek.common.options.IOption;
import megamek.common.options.IOptionGroup;
import megamek.common.options.Option;
import megamek.common.options.OptionsConstants;
import megamek.common.ui.FastJScrollPane;
import megamek.common.units.Crew;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Bloodname;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.SpecialAbility;
import mekhq.campaign.personnel.enums.BloodGroup;
import mekhq.campaign.personnel.enums.Phenotype;
import mekhq.campaign.personnel.enums.education.EducationLevel;
import mekhq.campaign.personnel.generator.BuiltPortraitGenerator;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.AdvancedMedicalAlternateImplants;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillModifierData;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.randomEvents.personalities.Aggression;
import mekhq.campaign.randomEvents.personalities.Ambition;
import mekhq.campaign.randomEvents.personalities.Greed;
import mekhq.campaign.randomEvents.personalities.PersonalityQuirk;
import mekhq.campaign.randomEvents.personalities.Reasoning;
import mekhq.campaign.randomEvents.personalities.Social;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.gui.baseComponents.DefaultMHQScrollablePanel;
import mekhq.gui.control.EditKillLogControl;
import mekhq.gui.control.EditLogControl;
import mekhq.gui.control.EditLogControl.LogType;
import mekhq.gui.control.EditScenarioLogControl;
import mekhq.gui.utilities.MarkdownEditorPanel;
import mekhq.gui.utilities.OriginFactionPickerHelper;

/**
 * This dialog is used to both hire new pilots and to edit existing ones
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class CustomizePersonDialog extends JDialog implements DialogOptionListener {
    private static final MMLogger LOGGER = MMLogger.create(CustomizePersonDialog.class);

    // region Variable declarations
    private final Person person;
    private List<DialogOptionComponentYPanel> optionComps = new ArrayList<>();
    private final Map<String, JSpinner> skillLevels = new Hashtable<>();
    private final Map<String, JSpinner> skillBonus = new Hashtable<>();
    private final Map<String, JLabel> skillValues = new Hashtable<>();
    private final Map<String, JCheckBox> skillChecks = new Hashtable<>();
    private final Map<String, JCheckBox> skillNaturalAptitudes = new Hashtable<>();
    private PersonnelOptions options;
    private LocalDate birthdate;
    private LocalDate recruitment;
    private LocalDate lastRankChangeDate;
    private LocalDate retirement;
    private final JFrame frame;

    private JButton btnDate;
    private JButton btnServiceDate;
    private JButton btnRankDate;
    private JButton btnRetirementDate;
    private JComboBox<Gender> choiceGender;
    private JLabel lblAge;
    private DefaultMHQScrollablePanel skillsPanel;
    private DefaultMHQScrollablePanel optionsPanel;
    private JTextField textToughness;
    private JTextField textConnections;
    private JTextField textWealth;
    private JTextField textReputation;
    private JTextField textUnlucky;
    private JTextField textBloodmark;
    private JTextField textExtraIncome;
    private JTextField textFatigue;
    private JComboBox<EducationLevel> textEducationLevel;
    private JComboBox<BloodGroup> comboBloodtype;
    private JTextField textLoyalty;
    private JTextField textPreNominal;
    private JTextField textGivenName;
    private JTextField textSurname;
    private JTextField textPostNominal;
    private JTextField textNickname;
    private JTextField textBloodname;
    private MarkdownEditorPanel txtBio;
    private JComboBox<Faction> choiceFaction;
    private JCheckBox chkShowAllFactions;
    private JComboBox<PlanetarySystem> choiceSystem;
    private DefaultComboBoxModel<PlanetarySystem> allSystems;
    // Per-(system,birthdate) owner-resolution cache. ownersAt(...) walks every event on every planet
    // in a system, and the picker calls it twice per system per filter pass plus once per visible
    // dropdown row in the renderer. With ~9k systems loaded that's measurable. Identity-keyed because
    // PlanetarySystem instances are reused across calls. Cleared whenever birthdate changes.
    // (Copilot review on PR #8935.)
    private final java.util.IdentityHashMap<PlanetarySystem, Set<Faction>> ownersCache = new java.util.IdentityHashMap<>();
    private LocalDate ownersCacheBirthdate;
    private JCheckBox chkShowAllWorlds;
    private JComboBox<Planet> choicePlanet;
    private JCheckBox chkClan;
    private JComboBox<Phenotype> choicePhenotype;
    private Phenotype selectedPhenotype;

    /* Against the Bot */
    private JComboBox<String> choiceUnitWeight;
    private JComboBox<String> choiceUnitTech;
    private JCheckBox chkFounder;
    private JComboBox<Unit> choiceOriginalUnit;

    // random personality
    private MMComboBox<Aggression> comboAggression;
    private JSpinner spnAggression;
    private MMComboBox<Ambition> comboAmbition;
    private JSpinner spnAmbition;
    private MMComboBox<Greed> comboGreed;
    private JSpinner spnGreed;
    private MMComboBox<Social> comboSocial;
    private JSpinner spnSocial;
    private MMComboBox<PersonalityQuirk> comboPersonalityQuirk;
    private JSpinner spnPersonalityQuirk;
    private MMComboBox<Reasoning> comboReasoning;

    // Other
    private JCheckBox chkDarkSecretRevealed;

    private final Campaign campaign;

    private static final String RESOURCE_BUNDLE = "mekhq.resources.CustomizePersonDialog";
    private final transient ResourceBundle resourceMap = ResourceBundle.getBundle(
          "mekhq.resources.CustomizePersonDialog",
          MekHQ.getMHQOptions().getLocale());
    // endregion Variable declarations

    /** Creates new form CustomizePilotDialog */
    public CustomizePersonDialog(JFrame parent, boolean modal, Person person, Campaign campaign) {
        super(parent, modal);
        this.campaign = campaign;
        this.frame = parent;
        this.person = person;
        initializePilotAndOptions();
        setLocationRelativeTo(parent);
        setUserPreferences();
    }

    private void initializePilotAndOptions() {
        birthdate = person.getDateOfBirth();
        if (person.getRecruitment() != null) {
            recruitment = person.getRecruitment();
        }

        if (person.getLastRankChangeDate() != null) {
            lastRankChangeDate = person.getLastRankChangeDate();
        }

        if (person.getRetirement() != null) {
            retirement = person.getRetirement();
        }

        selectedPhenotype = person.getPhenotype();
        options = person.getOptions();
        initComponents();
    }

    private void initComponents() {
        GridBagConstraints gridBagConstraints;
        setMinimumSize(UIUtil.scaleForGUI(1100, 500));

        JPanel panDemographics = new JPanel(new GridBagLayout());
        JTabbedPane tabStats = new JTabbedPane();
        JLabel lblName = new JLabel();
        JLabel lblGender = new JLabel();
        JLabel lblBirthday = new JLabel();
        JLabel lblRecruitment = new JLabel();
        lblAge = new JLabel();
        JLabel lblNickname = new JLabel();
        JLabel lblBloodname = new JLabel();
        JPanel panName = new JPanel(new GridBagLayout());
        textNickname = new JTextField();
        textBloodname = new JTextField();
        textToughness = new JTextField();
        JLabel lblFatigue = new JLabel();
        textConnections = new JTextField();
        JLabel lblConnections = new JLabel();
        textWealth = new JTextField();
        JLabel lblWealth = new JLabel();
        textReputation = new JTextField();
        JLabel lblReputation = new JLabel();
        textUnlucky = new JTextField();
        JLabel lblUnlucky = new JLabel();
        textBloodmark = new JTextField();
        JLabel lblBloodmark = new JLabel();
        textExtraIncome = new JTextField();
        JLabel lblExtraIncome = new JLabel();
        textFatigue = new JTextField();
        JLabel lblLoyalty = new JLabel();
        textLoyalty = new JTextField();
        JLabel lblToughness = new JLabel();
        textEducationLevel = new JComboBox<>();
        JLabel lblEducationLevel = new JLabel();
        JLabel lblBloodtype = new JLabel();
        comboBloodtype = new JComboBox<>(BloodGroup.values());
        comboBloodtype.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value, final int index,
                    final boolean isSelected, final boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof BloodGroup bg) {
                    setText(bg.getDisplayLabel());
                }
                return this;
            }
        });
        FastJScrollPane scrOptions = new FastJScrollPane();
        FastJScrollPane scrSkills = new FastJScrollPane();
        JPanel panButtons = new JPanel();
        JButton btnOk = new JButton();

        JButton btnClose = new JButton();
        JButton btnRandomName = new JButton();
        JButton btnRandomBloodname = new JButton();

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        setTitle(resourceMap.getString("Form.title"));

        setName("Form");
        getContentPane().setLayout(new GridBagLayout());

        int y = 1;

        lblName.setText(resourceMap.getString("lblName.text"));
        lblName.setName("lblName");
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblName, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.BOTH;

        textPreNominal = new JTextField(person.getPreNominal());
        textPreNominal.setName("textPreNominal");
        textPreNominal.setMinimumSize(UIUtil.scaleForGUI(50, 28));
        textPreNominal.setPreferredSize(UIUtil.scaleForGUI(50, 28));
        panName.add(textPreNominal, gridBagConstraints);

        textGivenName = new JTextField(person.getGivenName());
        textGivenName.setName("textGivenName");
        textGivenName.setMinimumSize(UIUtil.scaleForGUI(100, 28));
        textGivenName.setPreferredSize(UIUtil.scaleForGUI(100, 28));
        gridBagConstraints.gridx = 2;
        panName.add(textGivenName, gridBagConstraints);

        textSurname = new JTextField(person.getSurname());
        textSurname.setName("textSurname");
        textSurname.setMinimumSize(UIUtil.scaleForGUI(100, 28));
        textSurname.setPreferredSize(UIUtil.scaleForGUI(100, 28));
        gridBagConstraints.gridx = 3;
        panName.add(textSurname, gridBagConstraints);

        textPostNominal = new JTextField(person.getPostNominal());
        textPostNominal.setName("textPostNominal");
        textPostNominal.setMinimumSize(UIUtil.scaleForGUI(50, 28));
        textPostNominal.setPreferredSize(UIUtil.scaleForGUI(50, 28));
        gridBagConstraints.gridx = 4;
        panName.add(textPostNominal, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        panDemographics.add(panName, gridBagConstraints);

        btnRandomName.setText(resourceMap.getString("btnRandomName.text"));
        btnRandomName.setName("btnRandomName");
        btnRandomName.addActionListener(evt -> randomName());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        panDemographics.add(btnRandomName, gridBagConstraints);

        y++;

        if (person.isClanPersonnel()) {
            lblBloodname.setText(resourceMap.getString("lblBloodname.text"));
            lblBloodname.setName("lblBloodname");
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblBloodname, gridBagConstraints);

            textBloodname.setMinimumSize(UIUtil.scaleForGUI(150, 28));
            textBloodname.setName("textBloodname");
            textBloodname.setPreferredSize(UIUtil.scaleForGUI(150, 28));
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.BOTH;
            textBloodname.setText(person.getBloodname());
            panDemographics.add(textBloodname, gridBagConstraints);

            btnRandomBloodname.setText(resourceMap.getString("btnRandomBloodname.text"));
            btnRandomBloodname.setName("btnRandomBloodname");
            btnRandomBloodname.addActionListener(evt -> randomBloodname());
            gridBagConstraints.gridx = 2;
            panDemographics.add(btnRandomBloodname, gridBagConstraints);
        } else {
            lblNickname.setText(resourceMap.getString("lblNickname.text"));
            lblNickname.setName("lblNickname");
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblNickname, gridBagConstraints);

            textNickname.setText(person.getCallsign());
            textNickname.setName("textNickname");
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.BOTH;
            panDemographics.add(textNickname, gridBagConstraints);

            JButton btnRandomCallsign = new JButton(resourceMap.getString("btnRandomCallsign.text"));
            btnRandomCallsign.setName("btnRandomCallsign");
            btnRandomCallsign.addActionListener(e -> textNickname.setText(RandomCallsignGenerator.getInstance()
                                                                                .generate()));
            gridBagConstraints.gridx = 2;
            panDemographics.add(btnRandomCallsign, gridBagConstraints);
        }

        y++;

        lblGender.setText(resourceMap.getString("lblGender.text"));
        lblGender.setName("lblGender");
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblGender, gridBagConstraints);

        choiceGender = new JComboBox<>(Gender.values());
        choiceGender.setName("choiceGender");
        choiceGender.setSelectedItem(person.getGender());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(choiceGender, gridBagConstraints);

        y++;

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(new JLabel("Origin Faction:"), gridBagConstraints);

        // Decide the initial faction-picker model up front so we can construct the JComboBox with
        // the right contents from the start. The earlier approach (build strict, attach listener,
        // then maybe rebuild) fired the choiceFaction selection-change listener during init, while
        // chkClan and chkOnlyOurFaction were still null — Copilot review on PR #8937. Build now,
        // attach listener after, and the rebuild path is reserved for the post-construction toggle.
        boolean originSurvivesStrictFilter = OriginFactionPickerHelper.wouldStrictFilterAdmit(
              person.getOriginFaction(), person, campaign.getGameYear(), person.getRecruitment());
        boolean openExpanded = person.getOriginFaction() != null && !originSurvivesStrictFilter;
        DefaultComboBoxModel<Faction> factionsModel = OriginFactionPickerHelper.buildModel(
              person, campaign.getGameYear(), person.getRecruitment(), openExpanded);
        choiceFaction = new JComboBox<>(factionsModel);
        choiceFaction.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value, final int index,
                  final boolean isSelected, final boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Faction faction) {
                    setText(String.format("%s [%s]",
                          faction.getFullName(campaign.getGameYear()),
                          faction.getShortName()));
                }

                return this;
            }
        });
        choiceFaction.setSelectedIndex(factionsModel.getIndexOf(person.getOriginFaction()));
        choiceFaction.addActionListener(evt -> {
            // Update the clan check box based on the new selected faction
            Faction selectedFaction = (Faction) choiceFaction.getSelectedItem();
            if (selectedFaction != null) {
                chkClan.setSelected(selectedFaction.isClan());
            }

            // We don't have to call backgroundChanged because it is already
            // called when we update the chkClan checkbox.

            if (!chkShowAllWorlds.isSelected()) {
                filterPlanetarySystemsForOurFaction(true);
            }
        });
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(choiceFaction, gridBagConstraints);

        // "Show All Factions" sibling checkbox. Default unchecked = strict lifespan filter (the
        // canonically correct view); checked = unfiltered (escape hatch for long-lived or
        // unusual-origin characters). State is set to mirror the model we just built, so the
        // checkbox is consistent with what's displayed without needing to fire the toggle handler
        // during construction. See issue #8929.
        chkShowAllFactions = new JCheckBox("Show All Factions");
        chkShowAllFactions.setSelected(openExpanded);
        chkShowAllFactions.addActionListener(e -> rebuildFactionsModelPreservingSelection());

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(chkShowAllFactions, gridBagConstraints);

        y++;

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(new JLabel("Origin System:"), gridBagConstraints);

        DefaultComboBoxModel<Planet> planetsModel = new DefaultComboBoxModel<>();
        choicePlanet = new JComboBox<>(planetsModel);

        allSystems = getPlanetarySystemsComboBoxModel();
        Faction originFaction = person.getOriginFaction();
        DefaultComboBoxModel<PlanetarySystem> initialSystems = (originFaction != null)
                                                                     ? getPlanetarySystemsComboBoxModel(originFaction)
                                                                     : allSystems;
        // If the person already has an origin planet that the faction-filtered view excludes (e.g.,
        // a Tharkad-origin character whose faction is now FedSuns), fall back to the all-worlds view
        // so we don't silently drop their existing assignment when they click OK. Tracked back to the
        // checkbox state below via showAllWorldsInitial. (Copilot review on PR #8935.)
        PlanetarySystem existingOriginSystem = (person.getOriginPlanet() != null)
                                                     ? person.getOriginPlanet().getParentSystem()
                                                     : null;
        boolean showAllWorldsInitial = false;
        if (existingOriginSystem != null && initialSystems != allSystems
                  && initialSystems.getIndexOf(existingOriginSystem) < 0) {
            initialSystems = allSystems;
            showAllWorldsInitial = true;
        }
        choiceSystem = new JComboBox<>(initialSystems);
        choiceSystem.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value, final int index,
                  final boolean isSelected, final boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof PlanetarySystem system) {
                    setText(formatSystemForBirthdate(system));
                }

                return this;
            }
        });
        if (existingOriginSystem != null) {
            choiceSystem.setSelectedIndex(initialSystems.getIndexOf(existingOriginSystem));
            updatePlanetsComboBoxModel(planetsModel, existingOriginSystem);
        }
        choiceSystem.addActionListener(evt -> {
            // Update the clan check box based on the new selected faction
            PlanetarySystem selectedSystem = (PlanetarySystem) choiceSystem.getSelectedItem();

            choicePlanet.setSelectedIndex(-1);
            updatePlanetsComboBoxModel(planetsModel, selectedSystem);
        });

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(choiceSystem, gridBagConstraints);

        chkShowAllWorlds = new JCheckBox("Show All Worlds");
        chkShowAllWorlds.setSelected(showAllWorldsInitial);
        chkShowAllWorlds.addActionListener(e -> filterPlanetarySystemsForOurFaction(!chkShowAllWorlds.isSelected()));

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(chkShowAllWorlds, gridBagConstraints);

        y++;

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(new JLabel("Origin Planet:"), gridBagConstraints);

        choicePlanet.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value, final int index,
                  final boolean isSelected, final boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Planet planet) {
                    setText(planet.getName(campaign.getLocalDate()));
                }

                return this;
            }
        });
        if (person.getOriginPlanet() != null) {
            choicePlanet.setSelectedIndex(planetsModel.getIndexOf(person.getOriginPlanet()));
        }

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(choicePlanet, gridBagConstraints);

        y++;

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(new JLabel("Phenotype:"), gridBagConstraints);

        DefaultComboBoxModel<Phenotype> phenotypeModel = new DefaultComboBoxModel<>();
        phenotypeModel.addElement(Phenotype.NONE);
        for (Phenotype phenotype : Phenotype.getExternalPhenotypes()) {
            phenotypeModel.addElement(phenotype);
        }
        choicePhenotype = new JComboBox<>(phenotypeModel);
        choicePhenotype.setSelectedItem(selectedPhenotype);
        choicePhenotype.addActionListener(evt -> backgroundChanged());
        choicePhenotype.setEnabled(person.isClanPersonnel());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(choicePhenotype, gridBagConstraints);

        chkClan = new JCheckBox("Clan Personnel");
        chkClan.setSelected(person.isClanPersonnel());
        chkClan.addItemListener(et -> backgroundChanged());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(chkClan, gridBagConstraints);

        y++;

        lblBirthday.setText(resourceMap.getString("lblBday.text"));
        lblBirthday.setName("lblBirthday");
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblBirthday, gridBagConstraints);

        btnDate = new JButton(MekHQ.getMHQOptions().getDisplayFormattedDate(birthdate));
        btnDate.setName("btnDate");
        btnDate.addActionListener(this::btnDateActionPerformed);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        panDemographics.add(btnDate, gridBagConstraints);

        lblAge.setText(person.getAge(campaign.getLocalDate()) + " " + resourceMap.getString("age"));
        lblAge.setName("lblAge");
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblAge, gridBagConstraints);

        y++;

        if (campaign.getCampaignOptions().get(CampaignOption.USE_TIME_IN_SERVICE) && (recruitment != null)) {
            lblRecruitment.setText(resourceMap.getString("lblRecruitment.text"));
            lblRecruitment.setName("lblRecruitment");
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblRecruitment, gridBagConstraints);

            btnServiceDate = new JButton(MekHQ.getMHQOptions().getDisplayFormattedDate(recruitment));
            btnServiceDate.setName("btnServiceDate");
            btnServiceDate.addActionListener(this::btnServiceDateActionPerformed);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            panDemographics.add(btnServiceDate, gridBagConstraints);

            y++;
        }

        if (campaign.getCampaignOptions().get(CampaignOption.USE_TIME_IN_RANK) && (lastRankChangeDate != null)) {
            JLabel lblLastRankChangeDate = new JLabel(resourceMap.getString("lblLastRankChangeDate.text"));
            lblLastRankChangeDate.setName("lblLastRankChangeDate");
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblLastRankChangeDate, gridBagConstraints);

            btnRankDate = new JButton(MekHQ.getMHQOptions().getDisplayFormattedDate(lastRankChangeDate));
            btnRankDate.setName("btnRankDate");
            btnRankDate.addActionListener(e -> btnRankDateActionPerformed());
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            panDemographics.add(btnRankDate, gridBagConstraints);

            y++;
        }

        if (retirement != null) {
            JLabel lblRetirement = new JLabel(resourceMap.getString("lblRetirement.text"));
            lblRetirement.setName("lblRetirement");
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblRetirement, gridBagConstraints);

            btnRetirementDate = new JButton(MekHQ.getMHQOptions().getDisplayFormattedDate(retirement));
            btnRetirementDate.setName("btnRetirementDate");
            btnRetirementDate.addActionListener(e -> btnRetirementDateActionPerformed());
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            panDemographics.add(btnRetirementDate, gridBagConstraints);

            y++;
        }

        if (campaign.getCampaignOptions().get(CampaignOption.USE_TOUGHNESS)) {
            lblToughness.setText(resourceMap.getString("lblToughness.text"));
            lblToughness.setName("lblToughness");

            textToughness.setText(Integer.toString(person.getDirectToughness()));
            textToughness.setName("textToughness");

            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblToughness, gridBagConstraints);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            panDemographics.add(textToughness, gridBagConstraints);

            y++;
        }

        lblConnections.setText(resourceMap.getString("lblConnections.text"));
        lblConnections.setName("lblConnections");

        textConnections.setText(Integer.toString(person.getConnections()));
        textConnections.setName("textConnections");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblConnections, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        panDemographics.add(textConnections, gridBagConstraints);

        y++;

        lblWealth.setText(resourceMap.getString("lblWealth.text"));
        lblWealth.setName("lblWealth");

        textWealth.setText(Integer.toString(person.getWealth()));
        textWealth.setName("textWealth");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblWealth, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        panDemographics.add(textWealth, gridBagConstraints);

        y++;

        lblReputation.setText(resourceMap.getString("lblReputation.text"));
        lblReputation.setName("lblReputation");

        textReputation.setText(Integer.toString(person.getFame()));
        textReputation.setName("textReputation");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblReputation, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        panDemographics.add(textReputation, gridBagConstraints);

        y++;

        lblUnlucky.setText(resourceMap.getString("lblUnlucky.text"));
        lblUnlucky.setName("lblUnlucky");

        textUnlucky.setText(Integer.toString(person.getUnlucky()));
        textUnlucky.setName("textUnlucky");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblUnlucky, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        panDemographics.add(textUnlucky, gridBagConstraints);

        y++;

        lblBloodmark.setText(resourceMap.getString("lblBloodmark.text"));
        lblBloodmark.setName("lblBloodmark");

        textBloodmark.setText(Integer.toString(person.getBloodmark()));
        textBloodmark.setName("textBloodmark");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblBloodmark, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        panDemographics.add(textBloodmark, gridBagConstraints);

        y++;

        lblExtraIncome.setText(resourceMap.getString("lblExtraIncome.text"));
        lblExtraIncome.setName("lblExtraIncome");

        textExtraIncome.setText(Integer.toString(person.getExtraIncomeTraitLevel()));
        textExtraIncome.setName("textExtraIncome");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblExtraIncome, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        panDemographics.add(textExtraIncome, gridBagConstraints);

        y++;

        if (campaign.getCampaignOptions().get(CampaignOption.USE_FATIGUE)) {
            lblFatigue.setText(resourceMap.getString("lblFatigue.text"));
            lblFatigue.setName("lblFatigue");

            textFatigue.setText(Integer.toString(person.getFatigueDirect()));
            textFatigue.setName("textFatigue");

            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblFatigue, gridBagConstraints);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            panDemographics.add(textFatigue, gridBagConstraints);

            y++;
        }

        if (campaign.getCampaignOptions().get(CampaignOption.USE_EDUCATION_MODULE)) {
            lblEducationLevel.setText(resourceMap.getString("lblEducationLevel.text"));
            lblEducationLevel.setName("lblEducationLevel");

            for (EducationLevel level : EducationLevel.values()) {
                textEducationLevel.addItem(level);
            }
            textEducationLevel.setSelectedItem(person.getEduHighestEducation());
            textEducationLevel.setName("textEducationLevel");

            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblEducationLevel, gridBagConstraints);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            panDemographics.add(textEducationLevel, gridBagConstraints);

            y++;
        }

        lblBloodtype.setText(resourceMap.getString("lblBloodtype.text"));
        lblBloodtype.setName("lblBloodtype");

        comboBloodtype.setSelectedItem(person.getBloodGroup());

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblBloodtype, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        panDemographics.add(comboBloodtype, gridBagConstraints);

        y++;

        if ((campaign.getCampaignOptions().get(CampaignOption.USE_LOYALTY_MODIFIERS)) &&
                  (!campaign.getCampaignOptions().get(CampaignOption.USE_HIDE_LOYALTY))) {
            lblLoyalty.setText(resourceMap.getString("lblLoyalty.text"));
            lblLoyalty.setName("lblLoyalty");

            textLoyalty.setText(Integer.toString(person.getBaseLoyalty()));
            textLoyalty.setName("textLoyalty");

            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(lblLoyalty, gridBagConstraints);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            panDemographics.add(textLoyalty, gridBagConstraints);

            y++;
        }

        JLabel lblUnit = new JLabel();
        lblUnit.setText("Original unit:");
        lblUnit.setName("lblUnit");

        choiceUnitWeight = new JComboBox<>();
        choiceUnitWeight.addItem("None");
        choiceUnitWeight.addItem("Light");
        choiceUnitWeight.addItem("Medium");
        choiceUnitWeight.addItem("Heavy");
        choiceUnitWeight.addItem("Assault");
        choiceUnitWeight.setSelectedIndex(person.getOriginalUnitWeight());

        choiceUnitTech = new JComboBox<>();
        choiceUnitTech.addItem("IS1");
        choiceUnitTech.addItem("IS2");
        choiceUnitTech.addItem("Clan");
        choiceUnitTech.setSelectedIndex(person.getOriginalUnitTech());

        JLabel lblShares = new JLabel();
        lblShares.setText(person.getNumShares(campaign, campaign.getCampaignOptions().get(CampaignOption.SHARES_FOR_ALL)) + " shares");

        chkFounder = new JCheckBox("Founding member");
        chkFounder.setSelected(person.isFounder());

        choiceOriginalUnit = new JComboBox<>();
        choiceOriginalUnit.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                  boolean cellHasFocus) {
                if (null == value) {
                    setText("None");
                } else {
                    setText(((Unit) value).getName());
                }
                return this;
            }
        });
        populateUnitChoiceCombo();

        if (null == person.getOriginalUnitId() || null == campaign.getUnit(person.getOriginalUnitId())) {
            choiceOriginalUnit.setSelectedItem(null);
        } else {
            choiceOriginalUnit.setSelectedItem(campaign.getUnit(person.getOriginalUnitId()));
        }
        choiceOriginalUnit.addActionListener(ev -> {
            try {
                Object object = choiceOriginalUnit.getSelectedItem();
                if (object instanceof Unit unit) {
                    choiceUnitWeight.setSelectedIndex(unit.getEntity().getWeightClass());
                    if (unit.getEntity().isClan()) {
                        choiceUnitTech.setSelectedIndex(2);
                    } else if (unit.getEntity().getTechLevel() > TechConstants.T_INTRO_BOX_SET) {
                        choiceUnitTech.setSelectedIndex(1);
                    } else {
                        choiceUnitTech.setSelectedIndex(0);
                    }
                } else {
                    choiceUnitWeight.setSelectedIndex(person.getOriginalUnitWeight());
                    choiceUnitTech.setSelectedIndex(person.getOriginalUnitTech());
                }
            } catch (Exception e) {
                choiceUnitWeight.setSelectedIndex(person.getOriginalUnitWeight());
                choiceUnitTech.setSelectedIndex(person.getOriginalUnitTech());
            }
        });

        y++;

        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(lblUnit, gridBagConstraints);

        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        panDemographics.add(choiceUnitWeight, gridBagConstraints);

        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        panDemographics.add(choiceUnitTech, gridBagConstraints);

        y++;

        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(choiceOriginalUnit, gridBagConstraints);

        y++;

        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
        panDemographics.add(chkFounder, gridBagConstraints);

        if (campaign.getCampaignOptions().get(CampaignOption.USE_SHARE_SYSTEM)) {
            gridBagConstraints.gridx = 2;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            panDemographics.add(lblShares, gridBagConstraints);
        }

        y++;

        // region random personality
        if (campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_PERSONALITIES)) {
            JLabel labelAggression = new JLabel();
            labelAggression.setText("Aggression:");
            labelAggression.setName("labelAggression");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(labelAggression, gridBagConstraints);

            comboAggression = new MMComboBox<>("comboAggression", Aggression.values());
            comboAggression.setSelectedItem(person.getAggression());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(comboAggression, gridBagConstraints);

            spnAggression = new JSpinner(new SpinnerNumberModel(person.getAggressionDescriptionIndex(),
                  0, Aggression.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(spnAggression, gridBagConstraints);

            JLabel labelAmbition = new JLabel();
            labelAmbition.setText("Ambition:");
            labelAmbition.setName("labelAmbition");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(labelAmbition, gridBagConstraints);

            comboAmbition = new MMComboBox<>("comboAmbition", Ambition.values());
            comboAmbition.setSelectedItem(person.getAmbition());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(comboAmbition, gridBagConstraints);

            spnAmbition = new JSpinner(new SpinnerNumberModel(person.getAmbitionDescriptionIndex(),
                  0, Ambition.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(spnAmbition, gridBagConstraints);

            JLabel labelGreed = new JLabel();
            labelGreed.setText("Greed:");
            labelGreed.setName("labelGreed");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(labelGreed, gridBagConstraints);

            comboGreed = new MMComboBox<>("comboGreed", Greed.values());
            comboGreed.setSelectedItem(person.getGreed());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(comboGreed, gridBagConstraints);

            spnGreed = new JSpinner(new SpinnerNumberModel(person.getGreedDescriptionIndex(),
                  0, Greed.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(spnGreed, gridBagConstraints);

            JLabel labelSocial = new JLabel();
            labelSocial.setText("Social:");
            labelSocial.setName("labelSocial");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(labelSocial, gridBagConstraints);

            comboSocial = new MMComboBox<>("comboSocial", Social.values());
            comboSocial.setSelectedItem(person.getSocial());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(comboSocial, gridBagConstraints);

            spnSocial = new JSpinner(new SpinnerNumberModel(person.getSocialDescriptionIndex(),
                  0, Social.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(spnSocial, gridBagConstraints);

            JLabel labelPersonalityQuirk = new JLabel();
            labelPersonalityQuirk.setText("Quirk:");
            labelPersonalityQuirk.setName("labelPersonalityQuirk");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(labelPersonalityQuirk, gridBagConstraints);

            comboPersonalityQuirk = new MMComboBox<>("comboPersonalityQuirk", personalityQuirksSortedAlphabetically());
            comboPersonalityQuirk.setSelectedItem(person.getPersonalityQuirk());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(comboPersonalityQuirk, gridBagConstraints);

            spnPersonalityQuirk = new JSpinner(new SpinnerNumberModel(person.getPersonalityQuirkDescriptionIndex(),
                  0, PersonalityQuirk.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(spnPersonalityQuirk, gridBagConstraints);

            y++;
        }
        // endregion random personality

        // region random talent
        if (campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_TALENT)) {
            JLabel labelReasoning = new JLabel();
            labelReasoning.setText("Talent:");
            labelReasoning.setName("labelReasoning");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(labelReasoning, gridBagConstraints);

            comboReasoning = new MMComboBox<>("comboReasoning", Reasoning.values());
            comboReasoning.setSelectedItem(person.getReasoning());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(comboReasoning, gridBagConstraints);

            y++;
        }
        // endregion random talent

        if (person.hasDarkSecret()) {
            chkDarkSecretRevealed = new JCheckBox("Dark Secret Revealed");
            chkDarkSecretRevealed.setSelected(person.isDarkSecretRevealed());
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), 0, 0);
            panDemographics.add(chkDarkSecretRevealed, gridBagConstraints);

            y++;
        }

        txtBio = new MarkdownEditorPanel("Biography");
        txtBio.setMinimumSize(UIUtil.scaleForGUI(400, 200));
        txtBio.setText(person.getBiography());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(5));
        panDemographics.add(txtBio, gridBagConstraints);

        FastJScrollPane scrollPane = new FastJScrollPane(panDemographics);
        scrollPane.setMinimumSize(UIUtil.scaleForGUI(600, 500));
        scrollPane.setPreferredSize(UIUtil.scaleForGUI(600, 500));

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        getContentPane().add(scrollPane, gridBagConstraints);

        skillsPanel = new DefaultMHQScrollablePanel(frame, "skillsPanel");
        refreshSkills();
        scrSkills.setViewportView(skillsPanel);
        scrSkills.setMinimumSize(UIUtil.scaleForGUI(500, 500));
        scrSkills.setPreferredSize(UIUtil.scaleForGUI(500, 500));

        optionsPanel = new DefaultMHQScrollablePanel(frame, "optionsPanel");
        refreshOptions();
        scrOptions.setViewportView(optionsPanel);
        scrOptions.setMinimumSize(UIUtil.scaleForGUI(500, 500));
        scrOptions.setPreferredSize(UIUtil.scaleForGUI(500, 500));

        tabStats.addTab(resourceMap.getString("scrSkills.TabConstraints.tabTitle"), scrSkills);
        if (campaign.getCampaignOptions().get(CampaignOption.USE_ABILITIES) ||
                  campaign.getCampaignOptions().get(CampaignOption.USE_EDGE) ||
                  campaign.getCampaignOptions().get(CampaignOption.USE_IMPLANTS)) {
            tabStats.addTab(resourceMap.getString("scrOptions.TabConstraints.tabTitle"), scrOptions);
        }
        tabStats.add(resourceMap.getString("panLog.TabConstraints.tabTitle"),
              new EditLogControl(frame, person, campaign.getLocalDate(), LogType.PERSONAL_LOG));
        tabStats.add(resourceMap.getString("panScenarios.title"), new EditScenarioLogControl(frame, campaign, person));
        tabStats.add(resourceMap.getString("panKills.TabConstraints.tabTitle"),
              new EditKillLogControl(frame, campaign, person));

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        getContentPane().add(tabStats, gridBagConstraints);

        panButtons.setName("panButtons");
        panButtons.setLayout(new GridBagLayout());

        btnOk.setText(resourceMap.getString("btnOk.text"));
        btnOk.setName("btnOk");
        btnOk.addActionListener(this::btnOkActionPerformed);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.anchor = GridBagConstraints.WEST;

        panButtons.add(btnOk, gridBagConstraints);
        gridBagConstraints.gridx++;

        btnClose.setText(resourceMap.getString("btnClose.text"));
        btnClose.setName("btnClose");
        btnClose.addActionListener(this::btnCloseActionPerformed);
        panButtons.add(btnClose, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        getContentPane().add(panButtons, gridBagConstraints);

        pack();
    }

    /**
     * Populates a combo box with a list of units that the specified person can interact with, based on their abilities
     * to drive, gun, or tech the corresponding entities.
     *
     * <p>
     * The method adds eligible units from the campaign's unit list to the combo box {@code choiceOriginalUnit}, and
     * starts by adding a {@code null} entry to represent no selection.
     * </p>
     */
    private void populateUnitChoiceCombo() {
        choiceOriginalUnit.addItem(null); // Add a null entry as the initial option

        // Iterate through all units in the campaign
        for (Unit unit : campaign.getUnits()) {
            Entity entity = unit.getEntity();

            // Skip units without an associated entity
            if (entity == null) {
                continue;
            }

            // Add units to the combo box based on the person's capabilities
            if (person.canDrive(entity,
                  campaign.getCampaignOptions().get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL),
                  campaign.getCampaignOptions().get(CampaignOption.USE_IMPLANTS))) {
                choiceOriginalUnit.addItem(unit);
                continue; // Skip further checks if already added
            }

            if (person.canGun(entity)) {
                choiceOriginalUnit.addItem(unit);
                continue; // Skip further checks if already added
            }

            if (person.canTech(entity)) {
                choiceOriginalUnit.addItem(unit);
            }
        }
    }

    /**
     * These need to be migrated to the Suite Constants / Suite Options Setup
     */
    private void setUserPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(CustomizePersonDialog.class);
            this.setName("dialog");
            preferences.manage(new JWindowPreference(this));
        } catch (Exception ex) {
            LOGGER.error("Failed to set user preferences", ex);
        }
    }

    /**
     * Rebuilds {@code choiceFaction}'s model after a "Show All Factions" toggle, preserving the current selection
     * across the swap. If there was no current selection (or the previously selected faction has been filtered out by
     * the new model), the index is explicitly set to {@code -1} — otherwise Swing's combobox auto-selects the first
     * item on a model swap, which would silently assign an unintended origin when OK is clicked. (Copilot review on PR
     * #8937.)
     */
    private void rebuildFactionsModelPreservingSelection() {
        Faction current = (Faction) choiceFaction.getSelectedItem();
        DefaultComboBoxModel<Faction> rebuilt = OriginFactionPickerHelper.buildModel(
              person, campaign.getGameYear(), person.getRecruitment(), chkShowAllFactions.isSelected());
        choiceFaction.setModel(rebuilt);
        int idx = (current != null) ? rebuilt.getIndexOf(current) : -1;
        choiceFaction.setSelectedIndex(idx);
    }

    // =========================================================================================
    // Origin-system picker — birthworld semantics (issue #8934)
    //
    // The picker decides what worlds to show in five steps. Running example: Koji,
    // born 3047-09-25, FedSuns origin, in a 3071 campaign.
    //
    // 1. Drop worlds that don't belong. Three filters run first:
    //    a. Drop connector systems. Some YAML files under connector_systems/ are not real
    //       worlds. They are routing helpers for jump paths. PlanetarySystem.isConnector
    //       is set at YAML load time and skipped here.
    //    b. Drop worlds with no people at the birthdate. A character born in 3047 cannot
    //       come from a world that was empty in 3047.
    //    c. (Filtered view only) Match faction by family tree. The old check asked: does
    //       the world's owner equal the chosen faction? That fails for Koji — New Avalon
    //       reads as FC in 3047, not FS. The new check also accepts a parent or child of
    //       the chosen faction. FedCom is FedSuns and Lyran joined, so a FedSuns pick
    //       matches a world that reads as FedCom. See isFactionMatch.
    //
    // 2. Look up the owner at the right date. Two things were wrong before:
    //    a. The dialog has its own date field. The date picker writes to a local
    //       'birthdate' field. The person's saved date only updates when OK is clicked.
    //       The old code read the saved date, so date-picker changes had no effect until
    //       reopening the dialog. Now everything reads the local 'birthdate'. The date
    //       picker also fires a refresh.
    //    b. The standard owner-lookup uses a cache that lies. Planet.getFactionSet(date)
    //       keeps a running cursor that walks events forward. If the campaign already
    //       rendered 3071, the cursor stopped there. Then asking about 3047 gives you
    //       3067 data. New Avalon at 3047-09-25 was returning the 3067 DIS marker for
    //       this reason. The new helper ownersAt(system, date) reads the events list
    //       directly. No cursor, no surprise.
    //
    // 3. Apply "to the victor" rules inside ownersAt. BattleTech treats world citizenship
    //    as who holds the world long term, not who happens to hold it during a war.
    //    ownersAt swaps the listed owner for the world's eventual owner when:
    //      - The listed owner is DIS (disputed). Whoever wins gets the world.
    //      - The listed owner is a faction that ends within 100 years of the birthdate.
    //
    //    The 100-year rule is the heart of it. FedCom ends in 3067. A character born in
    //    3047 will outlive the FedCom merger. They are FedSuns or Lyran stock, depending
    //    on who keeps the world. But a character born in 2470 under the Star League keeps
    //    SL — the Star League ends in 2786, more than 300 years later, and the player
    //    picked that era for a reason.
    //
    //    Examples:
    //      New Avalon  3047  listed FC (ends 3067)        eventual FS  -> swap to FS
    //      Tharkad     3047  listed FC (ends 3067)        eventual LA  -> swap to LA
    //      Hesperus II 3047  listed LA (no end)           eventual LA  -> keep LA
    //      Terra       2470  listed SL (ends 2786, 316y)  various      -> keep SL
    //
    // 4. Show the owner in each row. Each dropdown row reads "World [OWNER]". Koji's view
    //    shows "New Avalon [FS]" even though the raw data says FC — the to-the-victor rule
    //    did the swap. See formatSystemForBirthdate.
    //
    // 5. Default the checkbox to filtered. The list should show worlds that could be home
    //    to this faction's people. Showing the whole universe by default broke that. The
    //    checkbox is now "Show All Worlds": off = filtered (default), on = everything.
    //
    // Performance: ownersAt walks all planets and events. cachedOwnersAt caches the result
    // per system, keyed by birthdate. During a single filter pass each system is resolved
    // once. The cache clears when 'birthdate' changes.
    // =========================================================================================

    private DefaultComboBoxModel<PlanetarySystem> getPlanetarySystemsComboBoxModel() {
        // Unfiltered "all systems" model used when "Show All Worlds" is on. See header above.
        DefaultComboBoxModel<PlanetarySystem> model = new DefaultComboBoxModel<>();
        LocalDate birthDate = birthdate;

        List<PlanetarySystem> orderedSystems = campaign.getSystems()
                                                     .stream()
                                                     .filter(a -> !a.isConnector())
                                                     // A world counts as a valid birth world if it either has a real
                                                     // owner faction at the birthdate OR still had a recorded
                                                     // population then.
                                                       .filter(a -> hadPopulationAt(a) ||
                                                                            isInhabitedAt(cachedOwnersAt(a)))
                                                     .sorted(Comparator.comparing(a -> a.getName(birthDate)))
                                                     .toList();
        for (PlanetarySystem system : orderedSystems) {
            model.addElement(system);
        }

        return model;
    }

    private DefaultComboBoxModel<PlanetarySystem> getPlanetarySystemsComboBoxModel(Faction faction) {
        // Faction-filtered model used when "Show All Worlds" is off. See header above.
        DefaultComboBoxModel<PlanetarySystem> model = new DefaultComboBoxModel<>();
        LocalDate birthDate = birthdate;

        List<PlanetarySystem> orderedSystems = campaign.getSystems()
                                                     .stream()
                                                     .filter(a -> !a.isConnector())
                                                     .filter(a -> {
                                                         Set<Faction> owners = cachedOwnersAt(a);
                                                         return isInhabitedAt(owners) &&
                                                                      isFactionMatch(owners, faction);
                                                     })
                                                     .sorted(Comparator.comparing(a -> a.getName(birthDate)))
                                                     .toList();
        for (PlanetarySystem system : orderedSystems) {
            model.addElement(system);
        }

        return model;
    }

    /**
     * Returns {@link #ownersAt(PlanetarySystem, LocalDate)} cached per system for the dialog's current
     * {@code birthdate}. The cache is invalidated when {@code birthdate} changes, so a single filter pass resolves each
     * system at most once even when both the inhabited and faction filters apply.
     */
    private Set<Faction> cachedOwnersAt(PlanetarySystem system) {
        if (!java.util.Objects.equals(birthdate, ownersCacheBirthdate)) {
            ownersCache.clear();
            ownersCacheBirthdate = birthdate;
        }
        return ownersCache.computeIfAbsent(system, s -> ownersAt(s, birthdate));
    }

    /**
     * Renders the dropdown label as e.g. {@code "New Avalon [FS]"} — the date-aware system name with the resolved owner
     * faction code(s) appended in brackets. Owner is computed by {@link #ownersAt(PlanetarySystem, LocalDate)} which
     * applies to-the-victor citizenship rules, so a 3047-born character sees New Avalon as {@code [FS]} rather than the
     * transitional {@code [FC]}. Multiple owners come out comma-separated, e.g. {@code "World [FACTA, FACTB]"}. Visible
     * in both filtered and "Show All Worlds" modes — useful both for player context and for spotting data-side
     * anomalies at a glance.
     */
    private String formatSystemForBirthdate(PlanetarySystem system) {
        String name = system.getName(birthdate);
        Set<Faction> owners = cachedOwnersAt(system);
        if (owners.isEmpty()) {
            return name;
        }
        StringBuilder codes = new StringBuilder();
        for (Faction faction : owners) {
            if (faction == null) {
                continue;
            }
            if (codes.length() > 0) {
                codes.append(", ");
            }
            codes.append(faction.getShortName());
        }
        return codes.length() == 0 ? name : name + " [" + codes + "]";
    }

    /**
     * Cache-bypassing point-in-time owner lookup with to-the-victor citizenship semantics.
     *
     * <p>{@link Planet#getFactionSet(LocalDate)} routes through {@code Planet.CurrentEvents}, a
     * stateful per-planet event-stream cache that can return stale-forward state when warmed at a later date and
     * queried at an earlier one (observed during #8934 testing — New Avalon at 3047-09-25 returning 3067-12-31's
     * {@code DIS} marker because the cache had already advanced for a campaign-date render). We walk
     * {@link Planet#getEvents()} directly (TreeMap-ordered, deterministic) instead.</p>
     *
     * <p>BattleTech canon treats world-citizenship as defined by whoever ends up holding the world
     * long-term, not by transient umbrella states or active disputes. We substitute the snapshot with the world's
     * eventual stable owner when:</p>
     *
     * <ul>
     *   <li>The snapshot is a {@code DIS} (Disputed) marker — to the victor goes the spoils.</li>
     *   <li>The snapshot owner is a faction with a defined dissolution year within 100 years of {@code when}
     *   <b>and</b> the eventual owner already held this world at or before {@code when}. The second condition
     *   restricts substitution to a transient umbrella/overlay state the world reverts out of, and excludes a
     *   continuous polity that merely renames into a brand-new successor (see below). This catches FedCom-era
     *   births (FC ends 3067, well within a 3047 character's lifespan) without retroactively rewriting
     *   deep-history births where the dissolution is centuries off (a 2470 Star League birth keeps SL — the
     *   player chose that era deliberately).</li>
     * </ul>
     *
     * <p>"Eventual stable owner" is the most-recent non-{@code DIS} faction event in the planet's
     * own future timeline. If the world has no future faction events (data ends at the snapshot),
     * or if the eventual owner is the same as the snapshot, the snapshot is used as-is. The
     * {@code ABN} (Abandoned) marker is dropped only when other real owners are present. The owner decision
     * itself lives in {@link #chooseDisplayedOwner}.</p>
     *
     * <p>Concrete cases:</p>
     *
     * <ul>
     *   <li>New Avalon at 3047, snapshot {@code FC} (ends 3067, within 100y), eventual {@code FS} (held it
     *   before the FedCom overlay): substitutes — a 3047-born NA citizen is FedSuns-stock.</li>
     *   <li>Tharkad at 3047, snapshot {@code FC}, eventual {@code LA} (held it before): substitutes to
     *   {@code LA}, putting the world on the Lyran side as it ends up.</li>
     *   <li>New Avalon at 3070, snapshot {@code DIS}, eventual {@code FS}: substitutes.</li>
     *   <li>Mishkadrill at 3025, snapshot {@code OA} (Outworlds Alliance, ends 3082, within 100y), eventual
     *   {@code RA} (Raven Alliance — the rename, never owned the world before 3083): kept as {@code OA}. A
     *   pre-3083 character is Outworlds-stock, and the OA origin filter still finds the world.</li>
     *   <li>Terra at 2470, snapshot {@code SL} (ends ~2786, 316y off), eventual modern owner: kept
     *   as {@code SL} — the era is intentional.</li>
     *   <li>Hesperus II at 3047, snapshot {@code LA} (no end year), eventual {@code LA}: kept.</li>
     * </ul>
     */
    private static final int DISSOLUTION_PROXIMITY_YEARS = 100;

    private static Set<Faction> ownersAt(PlanetarySystem system, LocalDate when) {
        Set<Faction> result = new HashSet<>();
        if (when == null) {
            return result;
        }
        for (Planet planet : system.getPlanets()) {
            java.util.List<Planet.PlanetaryEvent> events = planet.getEvents();
            if (events == null) {
                continue;
            }
            List<String> snapshot = null;
            List<String> eventualOwner = null;
            // Every faction code that owned this world at or before `when`. Lets us tell a transient
            // overlay the world reverts out of (the eventual owner also held it earlier — e.g. FedCom
            // over Davion/Lyran worlds) from a continuous polity that simply renames into a brand-new
            // successor (the eventual owner is new — e.g. Outworlds Alliance -> Raven Alliance). Only
            // the former is substituted; see chooseDisplayedOwner.
            Set<String> priorOwnerCodes = new HashSet<>();
            for (Planet.PlanetaryEvent event : events) {
                if (event.date == null || event.faction == null || event.faction.getValue() == null) {
                    continue;
                }
                List<String> codes = event.faction.getValue();
                if (event.date.isAfter(when)) {
                    if (!isDisputedOnly(codes)) {
                        eventualOwner = codes;
                    }
                } else {
                    snapshot = codes;
                    priorOwnerCodes.addAll(codes);
                }
            }
            // No snapshot means the world wasn't owned at `when` — uncolonized. Don't substitute a
            // future colonization event, or we'd incorrectly mark pre-colonial dates as inhabited
            // and pollute the picker (Copilot review on PR #8935).
            List<String> displayed = chooseDisplayedOwner(snapshot, eventualOwner, priorOwnerCodes,
                  anyDissolvesNear(snapshot, when));
            addCodes(result, displayed);
        }
        if (result.size() > 1) {
            result.remove(Factions.getInstance().getFaction("ABN"));
        }
        return result;
    }

    /**
     * Decides which owner code list to credit a world to: the era-correct {@code snapshot} owner, or its
     * {@code eventualOwner} when the snapshot is merely a transient state the world ends up leaving.
     *
     * <p>The snapshot is replaced by the eventual owner only when it is genuinely transient:</p>
     * <ul>
     *   <li>The snapshot is a {@code DIS} (Disputed) marker — to the victor goes the spoils; always substitute.</li>
     *   <li>The snapshot faction dissolves within {@link #DISSOLUTION_PROXIMITY_YEARS} of {@code when}
     *   ({@code snapshotDissolvesNear}) <b>and</b> the eventual owner already held this world at or before
     *   {@code when} (its codes intersect {@code priorOwnerCodes}).</li>
     * </ul>
     *
     * <p>The second clause is the key distinction. A temporary umbrella/overlay state that the world reverts out
     * of has the eventual owner present earlier in the timeline (FedCom over Davion/Lyran worlds reverts to
     * {@code FS}/{@code LA}), so it substitutes. A continuous polity that merely renames into a brand-new successor
     * (Outworlds Alliance -> Raven Alliance, Clan Wolf -> Wolf Empire) has a successor that never owned the world
     * before the rename, so it is <b>not</b> substituted and the era-correct owner is kept. Substituting it would
     * credit a pre-rename character to a state that does not yet exist and, worse, make the origin-faction world
     * filter return no worlds for the still-extant pre-rename faction.</p>
     *
     * @param snapshot              the owner code(s) at {@code when}, or {@code null} if the world was uncolonized
     * @param eventualOwner         the world's latest future non-disputed owner code(s), or {@code null} if none
     * @param priorOwnerCodes       every faction code that owned the world at or before {@code when}
     * @param snapshotDissolvesNear whether a snapshot faction dissolves within the proximity window of {@code when}
     *
     * @return the owner code list to credit: {@code eventualOwner} when substituting, otherwise {@code snapshot}
     */
    @Nullable
    static List<String> chooseDisplayedOwner(@Nullable List<String> snapshot, @Nullable List<String> eventualOwner,
          Set<String> priorOwnerCodes, boolean snapshotDissolvesNear) {
        boolean canSubstitute = (snapshot != null) && (eventualOwner != null) && !sameCodes(snapshot, eventualOwner);
        if (!canSubstitute) {
            return snapshot;
        }
        boolean eventualOwnerHeldWorldBefore = intersects(eventualOwner, priorOwnerCodes);
        boolean snapshotIsTransient = isDisputedOnly(snapshot)
                                            || (snapshotDissolvesNear && eventualOwnerHeldWorldBefore);
        return snapshotIsTransient ? eventualOwner : snapshot;
    }

    /**
     * @return {@code true} if any code in {@code codes} is present in {@code priorOwnerCodes}
     */
    private static boolean intersects(@Nullable List<String> codes, Set<String> priorOwnerCodes) {
        if (codes == null) {
            return false;
        }
        for (String code : codes) {
            if (priorOwnerCodes.contains(code)) {
                return true;
            }
        }
        return false;
    }

    private static boolean anyDissolvesNear(java.util.List<String> codes, LocalDate when) {
        if (codes == null || when == null) {
            return false;
        }
        int proximityYear = when.getYear() + DISSOLUTION_PROXIMITY_YEARS;
        for (String code : codes) {
            Faction faction = Factions.getInstance().getFaction(code);
            if (faction != null && faction.getEndYear() < 9999 && faction.getEndYear() <= proximityYear) {
                return true;
            }
        }
        return false;
    }

    private static boolean isDisputedOnly(java.util.List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return false;
        }
        for (String code : codes) {
            if (!"DIS".equals(code)) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameCodes(java.util.List<String> a, java.util.List<String> b) {
        if (a == null || b == null) {
            return a == b;
        }
        return new HashSet<>(a).equals(new HashSet<>(b));
    }

    private static void addCodes(Set<Faction> sink, java.util.List<String> codes) {
        if (codes == null) {
            return;
        }
        for (String code : codes) {
            Faction faction = Factions.getInstance().getFaction(code);
            if (faction != null) {
                sink.add(faction);
            }
        }
    }

    /**
     * @return {@code true} if {@code chosen} directly controls the world at the queried date OR is lineage-compatible
     *       (predecessor/successor) with one of the actual owners. Excludes meta umbrella codes ({@code IS},
     *       {@code CLAN.IS}, {@code Periphery.*}, {@code CLAN.*}) so two unrelated Inner Sphere factions don't match
     *       via the abstract IS umbrella.
     */
    private static boolean isFactionMatch(Set<Faction> owners, Faction chosen) {
        if (owners == null || owners.isEmpty()) {
            return false;
        }
        if (owners.contains(chosen)) {
            return true;
        }
        String chosenCode = chosen.getShortName();
        String[] chosenAlts = chosen.getAlternativeFactionCodes();
        for (Faction owner : owners) {
            if (owner == null) {
                continue;
            }
            String ownerCode = owner.getShortName();
            if (containsRealCode(owner.getAlternativeFactionCodes(), chosenCode)
                      || containsRealCode(chosenAlts, ownerCode)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsRealCode(String[] codes, String target) {
        if (codes == null) {
            return false;
        }
        for (String code : codes) {
            if (code == null || isMetaFactionCode(code)) {
                continue;
            }
            if (target.equals(code)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isMetaFactionCode(String code) {
        return "IS".equals(code) || "CLAN.IS".equals(code)
                     || code.startsWith("Periphery.") || code.startsWith("CLAN.");
    }

    /**
     * @return {@code true} if the resolved owner set has at least one real (non-abandoned) faction.
     *       {@code ownersAt(...)} already drops the {@code ABN} marker when other factions are present; a system whose
     *       ONLY faction is {@code ABN} would still come back non-empty here, so we reject that case explicitly.
     */
    private static boolean isInhabitedAt(Set<Faction> owners) {
        if (owners.isEmpty()) {
            return false;
        }
        if (owners.size() == 1) {
            Faction only = owners.iterator().next();
            return only != null && !"ABN".equals(only.getShortName());
        }
        return true;
    }

    /**
     * @return {@code true} if {@code system} had a recorded population greater than zero on the dialog's current
     *       {@code birthdate}. Used as a fallback to {@link #isInhabitedAt(Set)} so an abandoned world (owner set is
     *       {@code ABN}-only, which {@code isInhabitedAt} rejects) is still offered as a birthworld when people were
     *       actually living there. Returns {@code false} when {@code birthdate} is unset, since population is
     *       date-scoped.
     */
    private boolean hadPopulationAt(PlanetarySystem system) {
        return birthdate != null && system.getPopulation(birthdate) > 0;
    }

    private void filterPlanetarySystemsForOurFaction(boolean onlyOurFaction) {
        PlanetarySystem selectedSystem = (PlanetarySystem) choiceSystem.getSelectedItem();
        Planet selectedPlanet = (Planet) choicePlanet.getSelectedItem();
        if (onlyOurFaction && choiceFaction.getSelectedItem() != null) {
            Faction faction = (Faction) choiceFaction.getSelectedItem();

            DefaultComboBoxModel<PlanetarySystem> model = getPlanetarySystemsComboBoxModel(faction);
            if (model.getIndexOf(selectedSystem) < 0) {
                selectedSystem = null;
                selectedPlanet = null;
            }

            updatePlanetsComboBoxModel((DefaultComboBoxModel<Planet>) choicePlanet.getModel(), null);
            choiceSystem.setModel(model);
        } else {
            choiceSystem.setModel(allSystems);
        }
        choiceSystem.setSelectedItem(selectedSystem);

        updatePlanetsComboBoxModel((DefaultComboBoxModel<Planet>) choicePlanet.getModel(), selectedSystem);
        choicePlanet.setSelectedItem(selectedPlanet);
    }

    private void updatePlanetsComboBoxModel(DefaultComboBoxModel<Planet> planetsModel,
          PlanetarySystem planetarySystem) {
        planetsModel.removeAllElements();
        if (planetarySystem != null) {
            planetsModel.addElement(planetarySystem.getPrimaryPlanet());
            for (Planet planet : planetarySystem.getPlanets()) {
                if (!planet.equals(planetarySystem.getPrimaryPlanet())) {
                    planetsModel.addElement(planet);
                }
            }
        }
    }

    private void btnCloseActionPerformed(ActionEvent evt) {
        setVisible(false);
    }

    private void btnOkActionPerformed(ActionEvent evt) {
        person.setPreNominal(textPreNominal.getText());
        person.setGivenName(textGivenName.getText());
        person.setSurname(textSurname.getText());
        person.setPostNominal(textPostNominal.getText());
        person.setCallsign(textNickname.getText());
        person.setBloodname(textBloodname.getText().equals(resourceMap.getString("textBloodname.error")) ?
                                  "" :
                                  textBloodname.getText());
        person.setBiography(txtBio.getText());

        if (choiceGender.getSelectedItem() != null) {
            person.setGender((Gender) choiceGender.getSelectedItem());
        }

        boolean wasChild = person.isChild(campaign.getLocalDate());
        person.setDateOfBirth(birthdate);
        campaign.getPlayerForce().getHumanResources().updatePortraitOnAgeEdit(campaign, person, wasChild);
        person.setLastRankChangeDate(lastRankChangeDate);
        person.setRetirement(retirement);
        person.setOriginFaction((Faction) choiceFaction.getSelectedItem());

        if (choiceSystem.getSelectedItem() != null && choicePlanet.getSelectedItem() != null) {
            person.setOriginPlanet((Planet) choicePlanet.getSelectedItem());
        } else {
            person.setOriginPlanet(null);
        }
        person.setPhenotype((Phenotype) choicePhenotype.getSelectedItem());
        person.setClanPersonnel(chkClan.isSelected());

        if (campaign.getCampaignOptions().get(CampaignOption.USE_TOUGHNESS)) {
            int currentValue = person.getDirectToughness();
            person.setToughness(MathUtility.parseInt(textToughness.getText(), currentValue));
        }

        int currentValue = person.getConnections();
        int newValue = MathUtility.parseInt(textConnections.getText(), currentValue);
        person.setConnections(Math.clamp(newValue, CONNECTIONS.getMinimum(), CONNECTIONS.getMaximum()));

        currentValue = person.getWealth();
        newValue = MathUtility.parseInt(textWealth.getText(), currentValue);
        person.setWealth(Math.clamp(newValue, WEALTH.getMinimum(), WEALTH.getMaximum()));

        currentValue = person.getFame();
        newValue = MathUtility.parseInt(textReputation.getText(), currentValue);
        person.setFame(Math.clamp(newValue, FAME.getMinimum(), FAME.getMaximum()));

        currentValue = person.getUnlucky();
        newValue = MathUtility.parseInt(textUnlucky.getText(), currentValue);
        person.setUnlucky(Math.clamp(newValue, UNLUCKY.getMinimum(), UNLUCKY.getMaximum()));

        currentValue = person.getBloodmark();
        newValue = MathUtility.parseInt(textBloodmark.getText(), currentValue);
        person.setBloodmark(Math.clamp(newValue, BLOODMARK.getMinimum(), BLOODMARK.getMaximum()));

        currentValue = person.getExtraIncomeTraitLevel();
        newValue = MathUtility.parseInt(textExtraIncome.getText(), currentValue);
        person.setExtraIncomeFromTraitLevel(Math.clamp(newValue, EXTRA_INCOME.getMinimum(), EXTRA_INCOME.getMaximum()));

        if (campaign.getCampaignOptions().get(CampaignOption.USE_EDUCATION_MODULE)) {
            person.setEduHighestEducation((EducationLevel) textEducationLevel.getSelectedItem());
        }

        person.setBloodGroup((BloodGroup) comboBloodtype.getSelectedItem());

        if (campaign.getCampaignOptions().get(CampaignOption.USE_LOYALTY_MODIFIERS)) {
            currentValue = person.getBaseLoyalty();
            person.setLoyalty(MathUtility.parseInt(textLoyalty.getText(), currentValue));
        }

        currentValue = person.getFatigueDirect();
        person.setFatigue(MathUtility.parseInt(textFatigue.getText(), currentValue));

        if (null == choiceOriginalUnit.getSelectedItem()) {
            person.setOriginalUnit(null);
            person.setOriginalUnitWeight(choiceUnitWeight.getSelectedIndex());
            person.setOriginalUnitTech(choiceUnitTech.getSelectedIndex());
        } else {
            person.setOriginalUnit((Unit) choiceOriginalUnit.getSelectedItem());
        }

        person.setFounder(chkFounder.isSelected());

        if (campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_PERSONALITIES)) {
            person.setAggression(comboAggression.getSelectedItem());
            person.setAggressionDescriptionIndex((int) spnAggression.getValue());

            person.setAmbition(comboAmbition.getSelectedItem());
            person.setAmbitionDescriptionIndex((int) spnAmbition.getValue());

            person.setGreed(comboGreed.getSelectedItem());
            person.setGreedDescriptionIndex((int) spnGreed.getValue());

            person.setSocial(comboSocial.getSelectedItem());
            person.setSocialDescriptionIndex((int) spnSocial.getValue());

            person.setPersonalityQuirk(comboPersonalityQuirk.getSelectedItem());
            person.setPersonalityQuirkDescriptionIndex((int) spnPersonalityQuirk.getValue());

            writePersonalityDescription(person);
            writeInterviewersNotes(person);
        }

        if (campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_TALENT)) {
            person.setReasoning(comboReasoning.getSelectedItem());
        }

        if (person.hasDarkSecret()) {
            boolean darkSecretRevealed = chkDarkSecretRevealed.isSelected();
            if (darkSecretRevealed != person.isDarkSecretRevealed()) {
                if (!darkSecretRevealed) {
                    person.setDarkSecretRevealed(false);
                } else {
                    String report = person.isDarkSecretRevealed(true, true);
                    if (!report.isBlank()) {
                        campaign.addReport(PERSONNEL, report);
                    }
                }
            }
        }

        setSkills();
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        Set<PortraitImplantKind> implantsBefore = BuiltPortraitGenerator.getImplantsToShow(person, campaignOptions);
        setOptions();
        BuiltPortraitGenerator.changeImplants(person, implantsBefore,
              BuiltPortraitGenerator.getImplantsToShow(person, campaignOptions));

        // Advanced Alternate Medical works some implants out each day from the prosthetics a person carries, so one
        // granted here needs its prosthetics recorded, or the next day's check takes it away again.
        if (campaign.getCampaignOptions().get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL)) {
            AdvancedMedicalAlternateImplants.recordMissingDerivedImplantProsthetics(campaign, person);
        }

        person.validateRoles(campaign);

        dispose();
    }

    private void randomName() {
        String factionCode = campaign.getCampaignOptions().get(CampaignOption.USE_ORIGIN_FACTION_FOR_NAMES) ?
                                   person.getOriginFaction().getShortName() :
                                   RandomNameGenerator.getInstance().getChosenFaction();

        String[] name = RandomNameGenerator.getInstance()
                              .generateGivenNameSurnameSplit((Gender) choiceGender.getSelectedItem(),
                                    person.isClanPersonnel(),
                                    factionCode);
        textGivenName.setText(name[0]);
        textSurname.setText(name[1]);
    }

    private void randomBloodname() {
        Faction faction;
        if (campaign.getPlayerForce().getFaction().isClan()) {
            faction = campaign.getPlayerForce().getFaction();
        } else {
            faction = (mekhq.campaign.universe.Faction) choiceFaction.getSelectedItem();
        }
        faction = ((faction != null) && faction.isClan()) ? faction : person.getOriginFaction();
        Bloodname bloodname = Bloodname.randomBloodname(faction.getShortName(),
              selectedPhenotype,
              campaign.getGameYear());
        textBloodname.setText((bloodname != null) ? bloodname.getName() : resourceMap.getString("textBloodname.error"));
    }

    public void refreshSkills() {
        skillsPanel.removeAll();

        JCheckBox chkSkill;
        JLabel lblName;
        JLabel lblValue;
        JLabel lblLevel;
        JLabel lblBonus;
        JSpinner spnLevel;
        JSpinner spnBonus;
        JCheckBox chkNaturalAptitude;
        String naturalAptitudeTooltip = getTextAt(RESOURCE_BUNDLE, "chkNaturalAptitude.tooltip");

        GridBagLayout gridBag = new GridBagLayout();
        GridBagConstraints constraints = new GridBagConstraints();
        skillsPanel.setLayout(gridBag);

        constraints.gridwidth = 1;
        constraints.fill = GridBagConstraints.NONE;
        constraints.insets = new Insets(0, 10, 0, 0);
        constraints.gridx = 0;

        SkillModifierData skillModifierData = person.getSkillModifierData(
              campaign.getCampaignOptions().get(CampaignOption.USE_AGE_EFFECTS), campaign.getPlayerForce().isClanForce(), campaign.getLocalDate(),
              true);

        List<String> sortedSkillNames = getSortedSkills();
        for (int index = 0; index < sortedSkillNames.size(); index++) {
            constraints.gridy = index;
            constraints.gridx = 0;
            final String type = sortedSkillNames.get(index);
            chkSkill = new JCheckBox();
            chkSkill.setSelected(person.hasSkill(type));
            skillChecks.put(type, chkSkill);
            chkSkill.addItemListener(e -> {
                changeSkillValue(type);
                changeValueEnabled(type);
            });
            lblName = new JLabel(type);
            lblValue = new JLabel();
            if (person.hasSkill(type)) {
                lblValue.setText(person.getSkill(type).getFinalSkillValue(skillModifierData) + "+");
            } else {
                lblValue.setText("-");
            }
            skillValues.put(type, lblValue);

            lblLevel = new JLabel(resourceMap.getString("lblLevel.text"));
            lblBonus = new JLabel(resourceMap.getString("lblBonus.text"));
            int level = 0;
            int bonus = 0;
            if (person.hasSkill(type)) {
                Skill skill = person.getSkill(type);
                // We had errors where player modified their skills beyond these values which then caused the
                // JSpinners to break. This code here ensures that we self correct the values.
                level = Math.clamp(skill.getLevel(), 0, 10);
                bonus = Math.clamp(skill.getBonus(), -8, 8);
            }
            spnLevel = new JSpinner(new SpinnerNumberModel(level, 0, 10, 1));
            spnLevel.addChangeListener(evt -> changeSkillValue(type));
            spnLevel.setEnabled(chkSkill.isSelected());
            spnBonus = new JSpinner(new SpinnerNumberModel(Math.clamp(bonus, -8, 8), -8, 8, 1));
            spnBonus.addChangeListener(evt -> changeSkillValue(type));
            spnBonus.setEnabled(chkSkill.isSelected());
            skillLevels.put(type, spnLevel);
            skillBonus.put(type, spnBonus);

            chkNaturalAptitude = new JCheckBox(getTextAt(RESOURCE_BUNDLE, "chkNaturalAptitude.text"));
            chkNaturalAptitude.setToolTipText(naturalAptitudeTooltip);
            chkNaturalAptitude.setSelected(person.hasSkill(type) && person.getSkill(type).getHasNaturalAptitude());
            chkNaturalAptitude.setEnabled(chkSkill.isSelected());
            skillNaturalAptitudes.put(type, chkNaturalAptitude);

            constraints.anchor = GridBagConstraints.WEST;
            constraints.weightx = 0;
            skillsPanel.add(chkSkill, constraints);

            constraints.gridx = 1;
            constraints.anchor = GridBagConstraints.WEST;
            skillsPanel.add(lblName, constraints);

            constraints.gridx = 2;
            constraints.anchor = GridBagConstraints.CENTER;
            skillsPanel.add(lblValue, constraints);

            constraints.gridx = 3;
            constraints.anchor = GridBagConstraints.WEST;
            skillsPanel.add(lblLevel, constraints);

            constraints.gridx = 4;
            constraints.anchor = GridBagConstraints.WEST;
            skillsPanel.add(spnLevel, constraints);

            constraints.gridx = 5;
            constraints.anchor = GridBagConstraints.WEST;
            skillsPanel.add(lblBonus, constraints);

            constraints.gridx = 6;
            constraints.anchor = GridBagConstraints.WEST;
            skillsPanel.add(spnBonus, constraints);

            constraints.gridx = 7;
            constraints.anchor = GridBagConstraints.WEST;
            constraints.weightx = 1.0;
            skillsPanel.add(chkNaturalAptitude, constraints);
        }
    }

    /**
     * Returns a list of skill names where the person’s owned skills are listed first in alphabetical order, followed by
     * any remaining skills, also in alphabetical order.
     *
     * <p>This method sorts the owned skill names and places them at the beginning of the returned list. It then
     * appends any skill names that are not owned by the person.</p>
     *
     * @return a {@code List<String>} of skill names, with owned skills first and all others following
     *
     * @author Illiani
     * @since 0.50.07
     */
    private List<String> getSortedSkills() {
        List<String> sortedSkillNames = SkillType.getSortedSkillNames();

        List<String> ownedSkills = person.getSkills().getSkills().stream()
                                         .map(Skill::getType)
                                         .filter(Objects::nonNull)
                                         .map(SkillType::getName).distinct().sorted().toList();

        List<String> remainingSkills = new ArrayList<>(sortedSkillNames);
        remainingSkills.removeAll(ownedSkills);

        List<String> allSkillsOrdered = new ArrayList<>();
        allSkillsOrdered.addAll(ownedSkills);
        allSkillsOrdered.addAll(remainingSkills);

        return allSkillsOrdered;
    }

    private void setSkills() {
        for (int i = 0; i < SkillType.getSkillList().length; i++) {
            final String type = SkillType.getSkillList()[i];
            if (skillChecks.get(type).isSelected()) {
                int level = (Integer) skillLevels.get(type).getModel().getValue();
                int bonus = (Integer) skillBonus.get(type).getModel().getValue();
                boolean hasNaturalAptitude = skillNaturalAptitudes.get(type).isSelected();
                // Keep any progress towards the next level and towards a Natural Aptitude, which rebuilding the skill
                // would otherwise throw away
                Skill existingSkill = person.getSkill(type);
                int xpProgress = (existingSkill == null) ? 0 : existingSkill.getXpProgress();
                int naturalAptitudeXpProgress = (existingSkill == null) ? 0 :
                                                      existingSkill.getNaturalAptitudeXpProgress();
                person.addSkill(type, new Skill(SkillType.getType(type), level, bonus, xpProgress,
                      hasNaturalAptitude, naturalAptitudeXpProgress));
            } else {
                person.removeSkill(type);
            }
        }
        IOption option;
        for (final DialogOptionComponentYPanel newVar : optionComps) {
            option = newVar.getOption();
            if ((newVar.getValue().equals("None"))) {
                person.getOptions().getOption(option.getName()).setValue("None");
            } else {
                person.getOptions().getOption(option.getName()).setValue(newVar.getValue());
            }
        }
    }

    public void refreshOptions() {
        optionsPanel.removeAll();
        optionComps = new ArrayList<>();

        GridBagLayout gridBag = new GridBagLayout();
        GridBagConstraints c = new GridBagConstraints();
        optionsPanel.setLayout(gridBag);

        c.gridwidth = GridBagConstraints.REMAINDER;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 0, 0);
        c.ipadx = 0;
        c.ipady = 0;

        for (Enumeration<IOptionGroup> i = options.getGroups(); i.hasMoreElements(); ) {
            IOptionGroup group = i.nextElement();

            if (group.getKey().equalsIgnoreCase(PersonnelOptions.LVL3_ADVANTAGES) &&
                      !campaign.getCampaignOptions().get(CampaignOption.USE_ABILITIES)) {
                continue;
            }

            if (group.getKey().equalsIgnoreCase(PersonnelOptions.EDGE_ADVANTAGES) &&
                      !campaign.getCampaignOptions().get(CampaignOption.USE_EDGE)) {
                continue;
            }

            if (group.getKey().equalsIgnoreCase(PersonnelOptions.MD_ADVANTAGES) &&
                      !campaign.getCampaignOptions().get(CampaignOption.USE_IMPLANTS)) {
                continue;
            }

            addGroup(group, gridBag, c);

            for (Enumeration<IOption> j = group.getOptions(); j.hasMoreElements(); ) {
                IOption option = j.nextElement();
                // Edge isn't processed here. MegaMek treats edge as a type of SPA, whereas in MekHQ Edge is an
                // Attribute score (as per ATOW).
                if (!option.getName().equals("edge")) {
                    addOption(option, gridBag, c);
                }
            }
        }
    }

    private void addGroup(IOptionGroup group, GridBagLayout gridBag, GridBagConstraints c) {
        JLabel groupLabel = new JLabel(resourceMap.getString("optionGroup." + group.getKey()));

        gridBag.setConstraints(groupLabel, c);
        optionsPanel.add(groupLabel);
    }

    private void addOption(IOption option, GridBagLayout gridBag, GridBagConstraints c) {
        DialogOptionComponentYPanel optionComp = new DialogOptionComponentYPanel(this, option, true);

        if (OptionsConstants.GUNNERY_WEAPON_SPECIALIST.equals(option.getName())) {
            optionComp.addValue(Crew.SPECIAL_NONE);
            // holy crap, do we really need to add every weapon?
            for (Enumeration<EquipmentType> i = EquipmentType.getAllTypes(); i.hasMoreElements(); ) {
                EquipmentType equipmentType = i.nextElement();
                if (SpecialAbility.isWeaponEligibleForSPA(equipmentType, person.getPrimaryRole(), false)) {
                    optionComp.addValue(equipmentType.getName());
                }
            }
            optionComp.setSelected(option.stringValue());
        } else if (OptionsConstants.GUNNERY_SANDBLASTER.equals(option.getName())) {
            optionComp.addValue(Crew.SPECIAL_NONE);
            // holy crap, do we really need to add every weapon?
            for (Enumeration<EquipmentType> i = EquipmentType.getAllTypes(); i.hasMoreElements(); ) {
                EquipmentType equipmentType = i.nextElement();
                if (SpecialAbility.isWeaponEligibleForSPA(equipmentType, person.getPrimaryRole(), true)) {
                    optionComp.addValue(equipmentType.getName());
                }
            }
            optionComp.setSelected(option.stringValue());
        } else if (OptionsConstants.GUNNERY_SPECIALIST.equals(option.getName())) {
            optionComp.addValue(Crew.SPECIAL_NONE);
            optionComp.addValue(Crew.SPECIAL_ENERGY);
            optionComp.addValue(Crew.SPECIAL_BALLISTIC);
            optionComp.addValue(Crew.SPECIAL_MISSILE);
            optionComp.setSelected(option.stringValue());
        } else if (OptionsConstants.GUNNERY_RANGE_MASTER.equals(option.getName())) {
            optionComp.addValue(Crew.RANGEMASTER_NONE);
            optionComp.addValue(Crew.RANGEMASTER_MEDIUM);
            optionComp.addValue(Crew.RANGEMASTER_LONG);
            optionComp.addValue(Crew.RANGEMASTER_EXTREME);
            optionComp.setSelected(option.stringValue());
        } else if (OptionsConstants.MISC_ENV_SPECIALIST.equals(option.getName())) {
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_NONE);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_FOG);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_LIGHT);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_RAIN);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_SNOW);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_WIND);
            optionComp.setSelected(option.stringValue());
        } else if (OptionsConstants.MISC_HUMAN_TRO.equals(option.getName())) {
            optionComp.addValue(Crew.HUMAN_TRO_NONE);
            optionComp.addValue(Crew.HUMAN_TRO_MEK);
            optionComp.addValue(Crew.HUMAN_TRO_AERO);
            optionComp.addValue(Crew.HUMAN_TRO_VEE);
            optionComp.addValue(Crew.HUMAN_TRO_BA);
            optionComp.setSelected(option.stringValue());
        } else if (option.getType() == Option.CHOICE) {
            SpecialAbility spa = SpecialAbility.getOption(option.getName());
            if (null != spa) {
                for (String val : spa.getChoiceValues()) {
                    optionComp.addValue(val);
                }
                optionComp.setSelected(option.stringValue());
            }
        }

        gridBag.setConstraints(optionComp, c);
        optionsPanel.add(optionComp);
        optionComps.add(optionComp);
    }

    private void setOptions() {
        IOption option;
        for (final DialogOptionComponentYPanel newVar : optionComps) {
            option = newVar.getOption();
            if ((newVar.getValue().equals("None"))) {
                person.getOptions().getOption(option.getName()).setValue("None");
            } else {
                person.getOptions().getOption(option.getName()).setValue(newVar.getValue());
            }
        }
    }

    private void changeSkillValue(String type) {
        if (!skillChecks.get(type).isSelected()) {
            skillValues.get(type).setText("-");
            return;
        }

        boolean isClanCampaign = campaign.getPlayerForce().isClanForce();
        boolean isUseAgeEffects = campaign.getCampaignOptions().get(CampaignOption.USE_AGE_EFFECTS);
        LocalDate today = campaign.getLocalDate();

        int level = (Integer) skillLevels.get(type).getModel().getValue();
        int bonus = (Integer) skillBonus.get(type).getModel().getValue();

        Skill skill = new Skill(type);
        skill.setLevel(level);
        skill.setBonus(bonus);

        SkillModifierData skillModifierData = person.getSkillModifierData(isUseAgeEffects, isClanCampaign, today, true);

        int target = min(getCountUpMaxValue(), skill.getFinalSkillValue(skillModifierData));
        skillValues.get(type).setText(target + "+");
    }

    private void changeValueEnabled(String type) {
        skillLevels.get(type).setEnabled(skillChecks.get(type).isSelected());
        skillBonus.get(type).setEnabled(skillChecks.get(type).isSelected());
        skillNaturalAptitudes.get(type).setEnabled(skillChecks.get(type).isSelected());
    }

    private void btnDateActionPerformed(ActionEvent evt) {
        // show the date chooser
        DateChooser dc = new DateChooser(frame, birthdate);
        // user can either choose a date or cancel by closing
        if (dc.showDateChooser() == DateChooser.OK_OPTION) {
            birthdate = dc.getDate();
            btnDate.setText(MekHQ.getMHQOptions().getDisplayFormattedDate(birthdate));
            lblAge.setText(getAge() + " " + resourceMap.getString("age"));
            // The system picker filters and sorts by birthdate, so a date change has to rebuild
            // both the cached "all worlds" model and (if visible) the active filtered model.
            allSystems = getPlanetarySystemsComboBoxModel();
            filterPlanetarySystemsForOurFaction(!chkShowAllWorlds.isSelected());
        }
    }

    private void btnServiceDateActionPerformed(ActionEvent evt) {
        // show the date chooser
        DateChooser dc = new DateChooser(frame, recruitment);
        // user can either choose a date or cancel by closing
        if (dc.showDateChooser() == DateChooser.OK_OPTION) {
            recruitment = dc.getDate();
            btnServiceDate.setText(MekHQ.getMHQOptions().getDisplayFormattedDate(recruitment));
        }
    }

    private void btnRankDateActionPerformed() {
        // show the date chooser
        DateChooser dc = new DateChooser(frame, lastRankChangeDate);
        // user can either choose a date or cancel by closing
        if (dc.showDateChooser() == DateChooser.OK_OPTION) {
            lastRankChangeDate = dc.getDate();
            btnRankDate.setText(MekHQ.getMHQOptions().getDisplayFormattedDate(lastRankChangeDate));
        }
    }

    private void btnRetirementDateActionPerformed() {
        // show the date chooser
        DateChooser dc = new DateChooser(frame, retirement);
        // user can either choose a date or cancel by closing
        if (dc.showDateChooser() == DateChooser.OK_OPTION) {
            retirement = dc.getDate();
            btnRetirementDate.setText(MekHQ.getMHQOptions().getDisplayFormattedDate(retirement));
        }
    }

    public int getAge() {
        // Get age based on year
        return Period.between(birthdate, campaign.getLocalDate()).getYears();
    }

    private void backgroundChanged() {
        final Phenotype newPhenotype = (Phenotype) choicePhenotype.getSelectedItem();
        if ((chkClan.isSelected()) || (Objects.requireNonNull(newPhenotype).isNone())) {
            if ((newPhenotype != null) && (newPhenotype != selectedPhenotype)) {
                for (String skillType : selectedPhenotype.getBonusSkills()) {
                    decreasePhenotypeBonus(skillType);
                }

                for (String skillType : newPhenotype.getBonusSkills()) {
                    increasePhenotypeBonus(skillType);
                }

                selectedPhenotype = newPhenotype;
            }
        } else {
            choicePhenotype.setSelectedItem(Phenotype.NONE);
        }

        choicePhenotype.setEnabled(chkClan.isSelected());
    }

    private void increasePhenotypeBonus(String skillType) {
        final int value = Math.min((Integer) skillBonus.get(skillType).getValue() + 1, 8);
        skillBonus.get(skillType).setValue(value);
    }

    private void decreasePhenotypeBonus(String skillType) {
        final int value = Math.max((Integer) skillBonus.get(skillType).getValue() - 1, -8);
        skillBonus.get(skillType).setValue(value);
    }

    @Override
    public void optionClicked(DialogOptionComponentYPanel arg0, IOption arg1, boolean arg2) {

    }

    @Override
    public void optionSwitched(DialogOptionComponentYPanel comp, IOption option, int i) {

    }
}
