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

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.ResourceBundle;
import java.util.Set;
import javax.swing.*;

import jakarta.annotation.Nullable;
import megamek.client.generator.RandomCallsignGenerator;
import megamek.client.generator.RandomNameGenerator;
import megamek.client.ui.clientGUI.DialogOptionListener;
import megamek.client.ui.comboBoxes.MMComboBox;
import megamek.client.ui.dialogs.iconChooser.PortraitChooserDialog;
import megamek.client.ui.panels.DialogOptionComponentYPanel;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.codeUtilities.MathUtility;
import megamek.common.enums.Gender;
import megamek.common.equipment.EquipmentType;
import megamek.common.icons.Portrait;
import megamek.common.icons.portrait.PortraitImplantKind;
import megamek.common.icons.portrait.PortraitSubject;
import megamek.common.options.IOption;
import megamek.common.options.IOptionGroup;
import megamek.common.options.Option;
import megamek.common.options.OptionsConstants;
import megamek.common.ui.FastJScrollPane;
import megamek.common.units.Crew;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Bloodname;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.SpecialAbility;
import mekhq.campaign.personnel.enums.Phenotype;
import mekhq.campaign.personnel.enums.education.EducationLevel;
import mekhq.campaign.personnel.generator.BuiltPortraitGenerator;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillModifierData;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.randomEvents.personalities.Aggression;
import mekhq.campaign.randomEvents.personalities.Ambition;
import mekhq.campaign.randomEvents.personalities.Greed;
import mekhq.campaign.randomEvents.personalities.PersonalityQuirk;
import mekhq.campaign.randomEvents.personalities.Reasoning;
import mekhq.campaign.randomEvents.personalities.Social;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.gui.utilities.MarkdownEditorPanel;
import mekhq.gui.utilities.MarkdownRenderer;
import mekhq.gui.utilities.OriginFactionPickerHelper;

/**
 * This dialog is used to create a character in story arcs from a pool of XP
 */
public class CreateCharacterDialog extends JDialog implements DialogOptionListener {
    private static final MMLogger LOGGER = MMLogger.create(CreateCharacterDialog.class);

    public enum NameRestrictions {
        ALL, FIRST_NAME, NONE
    }

    private final Person person;
    private final boolean editOrigin;
    private final boolean editBirthday;
    private final boolean editGender;
    private final NameRestrictions nameRestrictions;

    private String instructions;
    private final int xpPool;

    private Portrait portrait;

    private List<DialogOptionComponentYPanel> optionComps = new ArrayList<>();
    private final Map<String, JSpinner> skillLvls = new Hashtable<>();
    private final Map<String, JSpinner> skillBonus = new Hashtable<>();
    private final Map<String, JLabel> skillValues = new Hashtable<>();
    private final Map<String, JCheckBox> skillChecks = new Hashtable<>();
    private PersonnelOptions options;
    private LocalDate birthdate;
    private final JFrame frame;

    private JButton btnDate;
    private JComboBox<Gender> choiceGender;
    private JLabel lblAge;
    private JPanel panSkills;
    private JPanel panOptions;
    private JTextField textToughness;
    private JTextField textConnections;
    private JTextField textWealth;
    private JTextField textReputation;
    private JTextField textUnlucky;
    private JTextField textBloodmark;
    private JTextField textExtraIncome;
    private JComboBox<EducationLevel> textEducationLevel;
    private JTextField textLoyalty;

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
    private JCheckBox chkOnlyOurFaction;
    private JComboBox<Planet> choicePlanet;
    private JCheckBox chkClan;
    private JComboBox<Phenotype> choicePhenotype;
    private Phenotype selectedPhenotype;

    private JLabel lblXpLeft;

    private JButton doneButton;

    private final Campaign campaign;

    private static final ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.CreateCharacterDialog",
          MekHQ.getMHQOptions().getLocale());
    //endregion Variable declarations

    /** Creates new form CustomizePilotDialog */
    public CreateCharacterDialog(JFrame parent, boolean modal, Person person, Campaign campaign, int xpPool,
          String instructions, boolean editOrigin, boolean editBirthday, boolean editGender,
          NameRestrictions nameRestrictions, boolean limitFaction) {
        super(parent, modal);
        this.campaign = campaign;
        this.frame = parent;
        this.person = person;
        this.editOrigin = editOrigin;
        this.editBirthday = editBirthday;
        this.editGender = editGender;
        this.nameRestrictions = nameRestrictions;
        this.instructions = instructions;
        this.xpPool = xpPool;
        initializePilotAndOptions();
        chkOnlyOurFaction.setSelected(limitFaction);
        filterPlanetarySystemsForOurFaction(chkOnlyOurFaction.isSelected());
        setLocationRelativeTo(parent);
        try {
            setUserPreferences();
        } catch (Exception e) {
            LOGGER.error(e, "Unable to set user preferences");
        }
    }

    private void initializePilotAndOptions() {
        birthdate = person.getDateOfBirth();
        selectedPhenotype = person.getPhenotype();
        options = person.getOptions();
        portrait = person.getPortrait();
        if (null == instructions) {
            instructions = resourceMap.getString("instructions.text");
        }
        initComponents();
    }

    private void initComponents() {

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        setTitle(resourceMap.getString("Form.title"));

        setName("Form");
        getContentPane().setLayout(new BorderLayout());

        getContentPane().add(getDemographicPanel(), BorderLayout.CENTER);
        getContentPane().add(getRightPanel(), BorderLayout.LINE_END);
        getContentPane().add(getButtonPanel(), BorderLayout.PAGE_END);

        refreshXpSpent();

        pack();
    }

    private JScrollPane getDemographicPanel() {
        JPanel demographicPanel = new JPanel(new GridBagLayout());
        JLabel lblName = new JLabel();
        JLabel lblGender = new JLabel();
        JLabel lblBirthday = new JLabel();
        lblAge = new JLabel();
        JLabel lblNickname = new JLabel();
        JLabel lblBloodname = new JLabel();
        JPanel panName = new JPanel(new GridBagLayout());
        textNickname = new JTextField();
        textBloodname = new JTextField();
        textToughness = new JTextField();
        JLabel lblToughness = new JLabel();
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
        textEducationLevel = new JComboBox<>();
        textLoyalty = new JTextField();
        JLabel lblLoyalty = new JLabel();
        JLabel lblEducationLevel = new JLabel();

        JButton btnRandomName = new JButton();
        JButton btnRandomBloodname = new JButton();

        int y = 1;

        lblName.setText(resourceMap.getString("lblName.text"));
        lblName.setName("lblName");
        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblName, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.BOTH;

        textPreNominal = new JTextField(person.getPreNominal());
        textPreNominal.setName("textPreNominal");
        textPreNominal.setMinimumSize(new Dimension(50, 28));
        textPreNominal.setPreferredSize(new Dimension(50, 28));
        textPreNominal.setEditable(nameRestrictions == NameRestrictions.ALL);
        panName.add(textPreNominal, gridBagConstraints);

        textGivenName = new JTextField(person.getGivenName());
        textGivenName.setName("textGivenName");
        textGivenName.setMinimumSize(new Dimension(100, 28));
        textGivenName.setPreferredSize(new Dimension(100, 28));
        textGivenName.setEditable(nameRestrictions != NameRestrictions.NONE);
        gridBagConstraints.gridx = 2;
        panName.add(textGivenName, gridBagConstraints);

        textSurname = new JTextField(person.getSurname());
        textSurname.setName("textSurname");
        textSurname.setMinimumSize(new Dimension(100, 28));
        textSurname.setPreferredSize(new Dimension(100, 28));
        textSurname.setEditable(nameRestrictions == NameRestrictions.ALL);
        gridBagConstraints.gridx = 3;
        panName.add(textSurname, gridBagConstraints);

        textPostNominal = new JTextField(person.getPostNominal());
        textPostNominal.setName("textPostNominal");
        textPostNominal.setMinimumSize(new Dimension(50, 28));
        textPostNominal.setPreferredSize(new Dimension(50, 28));
        textPostNominal.setEditable(nameRestrictions == NameRestrictions.ALL);
        gridBagConstraints.gridx = 4;
        panName.add(textPostNominal, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        demographicPanel.add(panName, gridBagConstraints);

        btnRandomName.setText(resourceMap.getString("btnRandomName.text")); // NOI18N
        btnRandomName.setName("btnRandomName"); // NOI18N
        btnRandomName.addActionListener(evt -> randomName());
        btnRandomName.setEnabled(nameRestrictions != NameRestrictions.NONE);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        demographicPanel.add(btnRandomName, gridBagConstraints);

        y++;

        if (person.isClanPersonnel()) {
            lblBloodname.setText(resourceMap.getString("lblBloodname.text")); // NOI18N
            lblBloodname.setName("lblBloodname"); // NOI18N
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(lblBloodname, gridBagConstraints);

            textBloodname.setMinimumSize(new Dimension(150, 28));
            textBloodname.setName("textBloodname");
            textBloodname.setPreferredSize(new Dimension(150, 28));
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.BOTH;
            textBloodname.setText(person.getBloodname());
            textBloodname.setEditable(nameRestrictions == NameRestrictions.ALL);
            demographicPanel.add(textBloodname, gridBagConstraints);

            btnRandomBloodname.setText(resourceMap.getString("btnRandomBloodname.text"));
            btnRandomBloodname.setName("btnRandomBloodname");
            btnRandomBloodname.addActionListener(evt -> randomBloodname());
            btnRandomBloodname.setEnabled(nameRestrictions == NameRestrictions.ALL);
            gridBagConstraints.gridx = 2;
            demographicPanel.add(btnRandomBloodname, gridBagConstraints);
        } else {
            lblNickname.setText(resourceMap.getString("lblNickname.text"));
            lblNickname.setName("lblNickname");
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(lblNickname, gridBagConstraints);

            textNickname.setText(person.getCallsign());
            textNickname.setName("textNickname");
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 1;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.BOTH;
            demographicPanel.add(textNickname, gridBagConstraints);

            JButton btnRandomCallsign = new JButton(resourceMap.getString("btnRandomCallsign.text"));
            btnRandomCallsign.setName("btnRandomCallsign");
            btnRandomCallsign.addActionListener(e -> textNickname.setText(RandomCallsignGenerator.getInstance()
                                                                                .generate()));
            gridBagConstraints.gridx = 2;
            demographicPanel.add(btnRandomCallsign, gridBagConstraints);
        }

        y++;

        lblGender.setText(resourceMap.getString("lblGender.text")); // NOI18N
        lblGender.setName("lblGender"); // NOI18N
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblGender, gridBagConstraints);

        choiceGender = new JComboBox<>(Gender.values());
        choiceGender.setName("choiceGender");
        choiceGender.setSelectedItem(person.getGender());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        demographicPanel.add(choiceGender, gridBagConstraints);
        choiceGender.setEnabled(editGender);

        y++;

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(new JLabel("Origin Faction:"), gridBagConstraints);

        // Decide the initial faction-picker model up front so we can construct the JComboBox with
        // the right contents from the start. Mirrors CustomizePersonDialog (PR #8937, issue #8929).
        boolean originSurvivesStrictFilter = OriginFactionPickerHelper.wouldStrictFilterAdmit(
              person.getOriginFaction(), person, campaign.getGameYear(), person.getJoinedCampaign());
        boolean openExpanded = person.getOriginFaction() != null && !originSurvivesStrictFilter;
        DefaultComboBoxModel<Faction> factionsModel = OriginFactionPickerHelper.buildModel(
              person, campaign.getGameYear(), person.getJoinedCampaign(), openExpanded);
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

            if (chkOnlyOurFaction.isSelected()) {
                filterPlanetarySystemsForOurFaction(true);
            }
        });
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        demographicPanel.add(choiceFaction, gridBagConstraints);
        choiceFaction.setEnabled(editOrigin);

        // "Show All Factions" sibling checkbox. Default unchecked = strict lifespan filter (the
        // canonically correct view); checked = unfiltered (escape hatch for long-lived or
        // unusual-origin characters). State mirrors the model we just built. See issue #8929.
        chkShowAllFactions = new JCheckBox("Show All Factions");
        chkShowAllFactions.setSelected(openExpanded);
        chkShowAllFactions.addActionListener(e -> rebuildFactionsModelPreservingSelection());
        chkShowAllFactions.setEnabled(editOrigin);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        demographicPanel.add(chkShowAllFactions, gridBagConstraints);

        y++;

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(new JLabel("Origin System:"), gridBagConstraints);

        DefaultComboBoxModel<Planet> planetsModel = new DefaultComboBoxModel<>();
        choicePlanet = new JComboBox<>(planetsModel);

        allSystems = getPlanetarySystemsComboBoxModel();
        choiceSystem = new JComboBox<>(allSystems);
        choiceSystem.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(final JList<?> list, final Object value, final int index,
                  final boolean isSelected, final boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof PlanetarySystem system) {
                    setText(system.getName(campaign.getLocalDate()));
                }

                return this;
            }
        });
        if (person.getOriginPlanet() != null) {
            PlanetarySystem planetarySystem = person.getOriginPlanet().getParentSystem();
            choiceSystem.setSelectedIndex(allSystems.getIndexOf(planetarySystem));
            updatePlanetsComboBoxModel(planetsModel, planetarySystem);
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
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        demographicPanel.add(choiceSystem, gridBagConstraints);

        chkOnlyOurFaction = new JCheckBox("Faction Specific");
        chkOnlyOurFaction.addActionListener(e -> filterPlanetarySystemsForOurFaction(chkOnlyOurFaction.isSelected()));

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        demographicPanel.add(chkOnlyOurFaction, gridBagConstraints);

        y++;

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(new JLabel("Origin Planet:"), gridBagConstraints);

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
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        demographicPanel.add(choicePlanet, gridBagConstraints);

        y++;

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(new JLabel("Phenotype:"), gridBagConstraints);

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
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        demographicPanel.add(choicePhenotype, gridBagConstraints);
        choicePhenotype.setEnabled(editOrigin);

        chkClan = new JCheckBox("Clan Personnel");
        chkClan.setSelected(person.isClanPersonnel());
        chkClan.addItemListener(et -> backgroundChanged());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 1;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.insets = new Insets(5, 5, 0, 0);
        demographicPanel.add(chkClan, gridBagConstraints);
        chkClan.setEnabled(editOrigin);

        y++;

        lblBirthday.setText(resourceMap.getString("lblBday.text")); // NOI18N
        lblBirthday.setName("lblBirthday"); // NOI18N
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblBirthday, gridBagConstraints);

        btnDate = new JButton(MekHQ.getMHQOptions().getDisplayFormattedDate(birthdate));
        btnDate.setName("btnDate");
        btnDate.addActionListener(this::btnDateActionPerformed);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        demographicPanel.add(btnDate, gridBagConstraints);
        btnDate.setEnabled(editBirthday);

        lblAge.setText(person.getAge(campaign.getLocalDate()) + " " + resourceMap.getString("age")); // NOI18N
        lblAge.setName("lblAge"); // NOI18N
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 2;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblAge, gridBagConstraints);

        y++;

        lblToughness.setText(resourceMap.getString("lblToughness.text")); // NOI18N
        lblToughness.setName("lblToughness"); // NOI18N

        textToughness.setText(Integer.toString(person.getDirectToughness()));
        textToughness.setName("textToughness"); // NOI18N

        if (campaign.getCampaignOptions().get(CampaignOption.USE_TOUGHNESS)) {
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(lblToughness, gridBagConstraints);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            demographicPanel.add(textToughness, gridBagConstraints);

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
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblConnections, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        demographicPanel.add(textConnections, gridBagConstraints);

        y++;

        lblWealth.setText(resourceMap.getString("lblWealth.text"));
        lblWealth.setName("lblWealth");

        textWealth.setText(Integer.toString(person.getWealth()));
        textWealth.setName("textWealth");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblWealth, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        demographicPanel.add(textWealth, gridBagConstraints);

        y++;

        lblReputation.setText(resourceMap.getString("lblReputation.text"));
        lblReputation.setName("lblReputation");

        textReputation.setText(Integer.toString(person.getFame()));
        textReputation.setName("textReputation");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblReputation, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        demographicPanel.add(textReputation, gridBagConstraints);

        y++;

        lblUnlucky.setText(resourceMap.getString("lblUnlucky.text"));
        lblReputation.setName("lblUnlucky");

        textUnlucky.setText(Integer.toString(person.getUnlucky()));
        textUnlucky.setName("textUnlucky");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblUnlucky, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        demographicPanel.add(textUnlucky, gridBagConstraints);

        y++;

        lblBloodmark.setText(resourceMap.getString("lblBloodmark.text"));
        lblBloodmark.setName("lblBloodmark");

        textBloodmark.setText(Integer.toString(person.getBloodmark()));
        textBloodmark.setName("textBloodmark");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblBloodmark, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        demographicPanel.add(textBloodmark, gridBagConstraints);

        y++;

        lblExtraIncome.setText(resourceMap.getString("lblExtraIncome.text"));
        lblExtraIncome.setName("lblExtraIncome");

        textExtraIncome.setText(Integer.toString(person.getExtraIncomeTraitLevel()));
        textExtraIncome.setName("textExtraIncome");

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.insets = new Insets(0, 5, 0, 0);
        demographicPanel.add(lblExtraIncome, gridBagConstraints);
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = y;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        demographicPanel.add(textExtraIncome, gridBagConstraints);

        y++;

        lblEducationLevel.setText(resourceMap.getString("lblEducationLevel.text"));
        lblEducationLevel.setName("lblEducationLevel");

        for (EducationLevel level : EducationLevel.values()) {
            textEducationLevel.addItem(level);
        }

        textEducationLevel.setName("textEducationLevel");

        if (campaign.getCampaignOptions().get(CampaignOption.USE_EDUCATION_MODULE)) {
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(lblEducationLevel, gridBagConstraints);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            demographicPanel.add(textEducationLevel, gridBagConstraints);

            y++;
        }

        lblLoyalty.setText(resourceMap.getString("lblLoyalty.text"));
        lblLoyalty.setName("lblLoyalty");

        textLoyalty.setText(Integer.toString(person.getBaseLoyalty()));
        textLoyalty.setName("textLoyalty");

        if ((campaign.getCampaignOptions().get(CampaignOption.USE_LOYALTY_MODIFIERS)) &&
                  (!campaign.getCampaignOptions().get(CampaignOption.USE_HIDE_LOYALTY))) {
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(lblLoyalty, gridBagConstraints);
            gridBagConstraints = new GridBagConstraints();
            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
            demographicPanel.add(textLoyalty, gridBagConstraints);

            y++;
        }

        //region random personality
        if (campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_PERSONALITIES)) {
            JLabel labelAggression = new JLabel();
            labelAggression.setText("Aggression:");
            labelAggression.setName("labelAggression");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(labelAggression, gridBagConstraints);

            comboAggression = new MMComboBox<>("comboAggression", Aggression.values());
            comboAggression.setSelectedItem(person.getAggression());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(comboAggression, gridBagConstraints);

            spnAggression = new JSpinner(new SpinnerNumberModel(person.getAggressionDescriptionIndex(),
                  0, Ambition.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(spnAggression, gridBagConstraints);

            JLabel labelAmbition = new JLabel();
            labelAmbition.setText("Ambition:");
            labelAmbition.setName("labelAmbition");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(labelAmbition, gridBagConstraints);

            comboAmbition = new MMComboBox<>("comboAmbition", Ambition.values());
            comboAmbition.setSelectedItem(person.getAmbition());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(comboAmbition, gridBagConstraints);

            spnAmbition = new JSpinner(new SpinnerNumberModel(person.getAmbitionDescriptionIndex(),
                  0, Ambition.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(spnAmbition, gridBagConstraints);

            JLabel labelGreed = new JLabel();
            labelGreed.setText("Greed:");
            labelGreed.setName("labelGreed");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(labelGreed, gridBagConstraints);

            comboGreed = new MMComboBox<>("comboGreed", Greed.values());
            comboGreed.setSelectedItem(person.getGreed());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(comboGreed, gridBagConstraints);

            spnGreed = new JSpinner(new SpinnerNumberModel(person.getGreedDescriptionIndex(),
                  0, Greed.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(spnGreed, gridBagConstraints);

            JLabel labelSocial = new JLabel();
            labelSocial.setText("Social:");
            labelSocial.setName("labelSocial");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(labelSocial, gridBagConstraints);

            comboSocial = new MMComboBox<>("comboSocial", Social.values());
            comboSocial.setSelectedItem(person.getSocial());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(comboSocial, gridBagConstraints);

            spnSocial = new JSpinner(new SpinnerNumberModel(person.getSocialDescriptionIndex(),
                  0, Social.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(spnSocial, gridBagConstraints);

            JLabel labelPersonalityQuirk = new JLabel();
            labelPersonalityQuirk.setText("Quirk:");
            labelPersonalityQuirk.setName("labelPersonalityQuirk");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(labelPersonalityQuirk, gridBagConstraints);

            comboPersonalityQuirk = new MMComboBox<>("comboPersonalityQuirk", personalityQuirksSortedAlphabetically());
            comboPersonalityQuirk.setSelectedItem(person.getPersonalityQuirk());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(comboPersonalityQuirk, gridBagConstraints);

            spnPersonalityQuirk = new JSpinner(new SpinnerNumberModel(person.getPersonalityQuirkDescriptionIndex(),
                  0, PersonalityQuirk.MAXIMUM_VARIATIONS, 1));

            gridBagConstraints.gridx = 3;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(spnPersonalityQuirk, gridBagConstraints);
        }
        //endregion random personality

        //region random talent
        if (campaign.getCampaignOptions().get(CampaignOption.USE_RANDOM_TALENT)) {
            JLabel labelReasoning = new JLabel();
            labelReasoning.setText("Talent:");
            labelReasoning.setName("labelReasoning");

            gridBagConstraints.gridx = 0;
            gridBagConstraints.gridy = y;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(labelReasoning, gridBagConstraints);

            comboReasoning = new MMComboBox<>("comboReasoning", Reasoning.values());
            comboReasoning.setSelectedItem(person.getReasoning());

            gridBagConstraints.gridx = 1;
            gridBagConstraints.gridy = y++;
            gridBagConstraints.gridwidth = 2;
            gridBagConstraints.anchor = GridBagConstraints.WEST;
            gridBagConstraints.insets = new Insets(0, 5, 0, 0);
            demographicPanel.add(comboReasoning, gridBagConstraints);
        }
        //endregion random talent

        y++;

        txtBio = new MarkdownEditorPanel("Biography");
        txtBio.setText(person.getBiography());
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = y;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 1.0;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.insets = new Insets(5, 5, 5, 5);
        demographicPanel.add(txtBio, gridBagConstraints);

        // Wrap the demographicPanel in a JScrollPane
        JScrollPane scrollPane = new JScrollPane(demographicPanel);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);

        return scrollPane;
    }

    private JPanel getRightPanel() {

        JPanel rightPanel = new JPanel(new BorderLayout());

        JPanel topPanel = new JPanel(new BorderLayout());

        JButton portraitButton = getPortraitButton();
        topPanel.add(portraitButton, BorderLayout.LINE_START);

        JTextPane txtDesc = new JTextPane();
        txtDesc.setEditable(false);
        txtDesc.setContentType("text/html");
        txtDesc.setText(MarkdownRenderer.getRenderedHtml(instructions));
        txtDesc.setPreferredSize(new Dimension(150, 100));
        txtDesc.setBorder(BorderFactory.createTitledBorder(resourceMap.getString("txtDesc.title")));
        topPanel.add(txtDesc, BorderLayout.CENTER);

        JPanel panXpLeft = new JPanel();
        panXpLeft.setBorder(BorderFactory.createTitledBorder(resourceMap.getString("panXpLeft.title")));
        lblXpLeft = new JLabel("0", JLabel.CENTER);
        lblXpLeft.setMinimumSize(new Dimension(100, 100));
        lblXpLeft.setPreferredSize(new Dimension(100, 100));
        lblXpLeft.setFont(new Font("Sans-Serif", Font.BOLD, 32));
        panXpLeft.add(lblXpLeft);
        topPanel.add(panXpLeft, BorderLayout.LINE_END);

        rightPanel.add(topPanel, BorderLayout.PAGE_START);

        JScrollPane scrOptions = new FastJScrollPane();
        panOptions = new JPanel();
        JScrollPane scrSkills = new FastJScrollPane();
        panSkills = new JPanel();

        JTabbedPane tabStats = new JTabbedPane();

        panSkills.setName("panSkills"); // NOI18N
        refreshSkills();
        scrSkills.setViewportView(panSkills);
        scrSkills.setMinimumSize(new Dimension(500, 500));
        scrSkills.setPreferredSize(new Dimension(500, 500));

        panOptions.setName("panOptions"); // NOI18N
        refreshOptions();
        scrOptions.setViewportView(panOptions);
        scrOptions.setMinimumSize(new Dimension(500, 500));
        scrOptions.setPreferredSize(new Dimension(500, 500));

        tabStats.addTab(resourceMap.getString("scrSkills.TabConstraints.tabTitle"), scrSkills); // NOI18N
        if (campaign.getCampaignOptions().get(CampaignOption.USE_ABILITIES) || campaign.getCampaignOptions().get(CampaignOption.USE_IMPLANTS)) {
            tabStats.addTab(resourceMap.getString("scrOptions.TabConstraints.tabTitle"), scrOptions); // NOI18N
        }

        rightPanel.add(tabStats, BorderLayout.CENTER);

        return rightPanel;
    }

    private JButton getPortraitButton() {
        JButton portraitButton = new JButton();
        portraitButton.setMinimumSize(new Dimension(72, 72));
        portraitButton.setPreferredSize(new Dimension(72, 72));
        portraitButton.setName("portrait");
        portraitButton.addActionListener(e -> {
            final Integer ageToShow = BuiltPortraitGenerator.getAgeToShow(campaign.getCampaignOptions(), getAge());
            final PortraitChooserDialog portraitDialog = new PortraitChooserDialog(null, portrait,
                  describeForPortrait(ageToShow), ageToShow != null, true);
            portraitDialog.setAlwaysOnTop(true);
            if (portraitDialog.showDialog().isConfirmed()) {
                portrait = portraitDialog.getSelectedItem();
                portraitButton.setIcon(portraitDialog.getSelectedItem().getImageIcon());
            }
        });

        portraitButton.setIcon(portrait.getImageIcon());
        return portraitButton;
    }

    /** Gathers what a portrait has to suit, with the gender and age as they are in this dialog now. */
    private PortraitSubject describeForPortrait(@Nullable Integer ageToShow) {
        PortraitSubject saved = BuiltPortraitGenerator.describe(person, campaign.getCampaignOptions(),
              campaign.getLocalDate(), ForceHumanResources.getNameFactionFor(campaign.getCampaignOptions(), person));
        Gender gender = (Gender) choiceGender.getSelectedItem();
        return new PortraitSubject((gender == null) ? saved.isFemale() : gender.isFemale(),
              (ageToShow == null) ? saved.age() : ageToShow, saved.role(), saved.ancestry(), saved.implants(),
              saved.parents());
    }

    private JPanel getButtonPanel() {
        JPanel buttonPanel = new JPanel(new BorderLayout());

        doneButton = new JButton("Done");
        doneButton.addActionListener(e -> done());
        buttonPanel.add(doneButton, BorderLayout.LINE_END);

        return buttonPanel;
    }

    private void setUserPreferences() throws Exception {
        PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(CustomizePersonDialog.class);
        this.setName("dialog");
        preferences.manage(new JWindowPreference(this));
    }

    /**
     * Rebuilds {@code choiceFaction}'s model after a "Show All Factions" toggle, preserving the current selection
     * across the swap. If there was no current selection (or the previously selected faction has been filtered out by
     * the new model), the index is explicitly set to {@code -1} — otherwise Swing's combobox auto-selects the first
     * item on a model swap, which would silently assign an unintended origin when OK is clicked.
     */
    private void rebuildFactionsModelPreservingSelection() {
        Faction current = (Faction) choiceFaction.getSelectedItem();
        DefaultComboBoxModel<Faction> rebuilt = OriginFactionPickerHelper.buildModel(
              person, campaign.getGameYear(), person.getJoinedCampaign(), chkShowAllFactions.isSelected());
        choiceFaction.setModel(rebuilt);
        int idx = (current != null) ? rebuilt.getIndexOf(current) : -1;
        choiceFaction.setSelectedIndex(idx);
    }


    private DefaultComboBoxModel<PlanetarySystem> getPlanetarySystemsComboBoxModel() {
        DefaultComboBoxModel<PlanetarySystem> model = new DefaultComboBoxModel<>();

        // A world is a valid birthworld if it either has a real owner faction at the character's date of birth OR
        // still had a recorded population then. The population fallback admits ABN (Abandoned) systems that retained
        // inhabitants — a character can be born on a world that no faction claims, so long as someone lived there.
        LocalDate birthDate = person.getDateOfBirth();
        List<PlanetarySystem> orderedSystems = campaign.getSystems()
                                                     .stream()
                                                     .filter(a -> !a.isConnector())
                                                     .filter(a -> isSelectableBirthworld(a, birthDate))
                                                     .sorted(Comparator.comparing(a -> a.getName(campaign.getLocalDate())))
                                                     .toList();
        for (PlanetarySystem system : orderedSystems) {
            model.addElement(system);
        }
        return model;
    }

    /**
     * @return {@code true} if {@code system} is a valid birthworld at {@code when} — it either has a real (non-ABN)
     *       owner faction then, or still had a recorded population then. The population fallback admits abandoned
     *       (ABN-only) worlds that retained inhabitants: a character can be born on a world no faction claims, so long
     *       as people were living there. A {@code null} date is treated as selectable rather than over-filtering.
     */
    private static boolean isSelectableBirthworld(PlanetarySystem system, LocalDate when) {
        if (when == null) {
            return true;
        }
        if (system.getPopulation(when) > 0) {
            return true;
        }
        // getFactionSet already drops the ABN marker when other factions are present, so an ABN-only world comes back
        // as a single ABN entry; reject that case explicitly.
        Set<Faction> owners = system.getFactionSet(when);
        if (owners.isEmpty()) {
            return false;
        }
        if (owners.size() == 1) {
            Faction only = owners.iterator().next();
            return only != null && !"ABN".equals(only.getShortName());
        }
        return true;
    }

    private DefaultComboBoxModel<PlanetarySystem> getPlanetarySystemsComboBoxModel(Faction faction) {
        DefaultComboBoxModel<PlanetarySystem> model = new DefaultComboBoxModel<>();

        List<PlanetarySystem> orderedSystems = campaign.getSystems()
                                                     .stream()
                                                     .filter(a -> a.getFactionSet(person.getDateOfBirth())
                                                                        .contains(faction))
                                                     .sorted(Comparator.comparing(a -> a.getName(person.getDateOfBirth())))
                                                     .toList();
        for (PlanetarySystem system : orderedSystems) {
            model.addElement(system);
        }

        return model;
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

    public void refreshSkills() {
        panSkills.removeAll();

        JCheckBox chkSkill;
        JLabel lblName;
        JLabel lblValue;
        JLabel lblLevel;
        JLabel lblBonus;
        JSpinner spnLevel;
        JSpinner spnBonus;

        GridBagLayout gridBag = new GridBagLayout();
        GridBagConstraints c = new GridBagConstraints();
        panSkills.setLayout(gridBag);

        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        c.insets = new Insets(0, 10, 0, 0);
        c.gridx = 0;

        List<String> sortedSkillNames = SkillType.getSortedSkillNames();

        SkillModifierData skillModifierData = person.getSkillModifierData(
              campaign.getCampaignOptions().get(CampaignOption.USE_AGE_EFFECTS), campaign.getPlayerForce().isClanForce(), campaign.getLocalDate(),
              true);
        SkillType skillType;
        for (int index = 0; index < sortedSkillNames.size(); index++) {
            c.gridy = index;
            c.gridx = 0;
            final String type = sortedSkillNames.get(index);
            skillType = SkillType.getType(type);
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
            spnLevel = new JSpinner(new SpinnerNumberModel(level, 0, skillType.getMaxLevel(), 1));
            spnLevel.addChangeListener(evt -> changeSkillValue(type));
            spnLevel.setEnabled(chkSkill.isSelected());
            spnBonus = new JSpinner(new SpinnerNumberModel(bonus, -8, 8, 1));
            //spnBonus.addChangeListener(evt -> changeSkillValue(type));
            //the bonus should be disabled that comes from phenotype
            spnBonus.setEnabled(false);
            skillLvls.put(type, spnLevel);
            skillBonus.put(type, spnBonus);

            c.anchor = GridBagConstraints.WEST;
            c.weightx = 0;
            panSkills.add(chkSkill, c);

            c.gridx = 1;
            c.anchor = GridBagConstraints.WEST;
            panSkills.add(lblName, c);

            c.gridx = 2;
            c.anchor = GridBagConstraints.CENTER;
            panSkills.add(lblValue, c);

            c.gridx = 3;
            c.anchor = GridBagConstraints.WEST;
            panSkills.add(lblLevel, c);

            c.gridx = 4;
            c.anchor = GridBagConstraints.WEST;
            panSkills.add(spnLevel, c);

            c.gridx = 5;
            c.anchor = GridBagConstraints.WEST;
            panSkills.add(lblBonus, c);

            c.gridx = 6;
            c.anchor = GridBagConstraints.WEST;
            c.weightx = 1.0;
            panSkills.add(spnBonus, c);
        }
    }

    private void setSkills() {
        for (int i = 0; i < SkillType.getSkillList().length; i++) {
            final String type = SkillType.getSkillList()[i];
            if (skillChecks.get(type).isSelected()) {
                int lvl = (Integer) skillLvls.get(type).getModel().getValue();
                int b = (Integer) skillBonus.get(type).getModel().getValue();
                // Keep the existing skill's Natural Aptitude and progress towards both the next level and a Natural
                // Aptitude, which rebuilding the skill would otherwise throw away
                Skill existingSkill = person.getSkill(type);
                int xpProgress = (existingSkill == null) ? 0 : existingSkill.getXpProgress();
                boolean hasNaturalAptitude = (existingSkill != null) && existingSkill.getHasNaturalAptitude();
                int naturalAptitudeXpProgress = (existingSkill == null) ? 0 :
                                                      existingSkill.getNaturalAptitudeXpProgress();
                person.addSkill(type, new Skill(SkillType.getType(type), lvl, b, xpProgress, hasNaturalAptitude,
                      naturalAptitudeXpProgress));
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
        panOptions.removeAll();
        optionComps = new ArrayList<>();

        GridBagLayout gridBag = new GridBagLayout();
        GridBagConstraints c = new GridBagConstraints();
        panOptions.setLayout(gridBag);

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

            if (group.getKey().equalsIgnoreCase(PersonnelOptions.EDGE_ADVANTAGES)) {
                continue;
            }

            if (group.getKey().equalsIgnoreCase(PersonnelOptions.MD_ADVANTAGES) &&
                      !campaign.getCampaignOptions().get(CampaignOption.USE_IMPLANTS)) {
                continue;
            }

            addGroup(group, gridBag, c);

            IOption option;
            for (Enumeration<IOption> j = group.getOptions(); j.hasMoreElements(); ) {
                //only add the option if it is in the campaign's list of SPAs.
                option = j.nextElement();
                if (null != SpecialAbility.getOption(option.getName())) {
                    addOption(option, gridBag, c);
                }
            }
        }
    }

    private void addGroup(IOptionGroup group, GridBagLayout gridBag, GridBagConstraints c) {
        JLabel groupLabel = new JLabel(resourceMap.getString("optionGroup." + group.getKey()));

        gridBag.setConstraints(groupLabel, c);
        panOptions.add(groupLabel);
    }

    private void addOption(IOption option, GridBagLayout gridBag, GridBagConstraints c) {
        DialogOptionComponentYPanel optionComp = new DialogOptionComponentYPanel(this, option, true);

        if (OptionsConstants.GUNNERY_WEAPON_SPECIALIST.equals(option.getName())) {
            optionComp.addValue(Crew.SPECIAL_NONE);
            //holy crap, do we really need to add every weapon?
            for (Enumeration<EquipmentType> i = EquipmentType.getAllTypes(); i.hasMoreElements(); ) {
                EquipmentType etype = i.nextElement();
                if (SpecialAbility.isWeaponEligibleForSPA(etype, person.getPrimaryRole(), false)) {
                    optionComp.addValue(etype.getName());
                }
            }
            optionComp.setSelected(option.stringValue());
        } else if (OptionsConstants.GUNNERY_SANDBLASTER.equals(option.getName())) {
            optionComp.addValue(Crew.SPECIAL_NONE);
            //holy crap, do we really need to add every weapon?
            for (Enumeration<EquipmentType> i = EquipmentType.getAllTypes(); i.hasMoreElements(); ) {
                EquipmentType etype = i.nextElement();
                if (SpecialAbility.isWeaponEligibleForSPA(etype, person.getPrimaryRole(), true)) {
                    optionComp.addValue(etype.getName());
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
        } else if (OptionsConstants.MISC_HUMAN_TRO.equals(option.getName())) {
            optionComp.addValue(Crew.HUMAN_TRO_NONE);
            optionComp.addValue(Crew.HUMAN_TRO_MEK);
            optionComp.addValue(Crew.HUMAN_TRO_AERO);
            optionComp.addValue(Crew.HUMAN_TRO_VEE);
            optionComp.addValue(Crew.HUMAN_TRO_BA);
            optionComp.setSelected(option.stringValue());
        } else if (OptionsConstants.MISC_ENV_SPECIALIST.equals(option.getName())) {
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_NONE);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_FOG);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_LIGHT);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_RAIN);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_SNOW);
            optionComp.addValue(Crew.ENVIRONMENT_SPECIALIST_WIND);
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
        panOptions.add(optionComp);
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

    private int getSkillXpSpent() {
        int totalCost = 0;

        //first figure out skills
        SkillType skillType;
        for (Entry<String, JSpinner> entry : skillLvls.entrySet()) {
            skillType = SkillType.getType(entry.getKey());
            if (skillChecks.get(skillType.getName()).isSelected()) {
                int lvl = (Integer) entry.getValue().getModel().getValue();
                totalCost = totalCost + skillType.getTotalCost(lvl);
            }
        }

        //now figure out SPA costs
        for (final DialogOptionComponentYPanel newVar : optionComps) {
            if (!newVar.isDefaultValue()) {
                SpecialAbility spa = SpecialAbility.getOption(newVar.getOption().getName());
                totalCost = totalCost + spa.getCost();
            }
        }

        return totalCost;
    }

    private void refreshXpSpent() {
        int xpLeft = xpPool - getSkillXpSpent();
        lblXpLeft.setText(Integer.toString(xpLeft));
        if (xpLeft > 0) {
            lblXpLeft.setForeground(new Color(0, 100, 0));
            doneButton.setEnabled(true);
        } else if (xpLeft == 0) {
            lblXpLeft.setForeground(Color.BLACK);
            doneButton.setEnabled(true);
        } else {
            lblXpLeft.setForeground(Color.RED);
            doneButton.setEnabled(false);
        }
    }

    public int getAge() {
        // Get age based on year
        return Period.between(birthdate, campaign.getLocalDate()).getYears();
    }

    private void increasePhenotypeBonus(String skillType) {
        final int value = Math.min((Integer) skillBonus.get(skillType).getValue() + 1, 8);
        skillBonus.get(skillType).setValue(value);
    }

    private void decreasePhenotypeBonus(String skillType) {
        final int value = Math.max((Integer) skillBonus.get(skillType).getValue() - 1, -8);
        skillBonus.get(skillType).setValue(value);
    }


    //region Listeners
    @Override
    public void optionClicked(DialogOptionComponentYPanel arg0, IOption arg1, boolean arg2) {
        refreshXpSpent();
    }

    @Override
    public void optionSwitched(DialogOptionComponentYPanel comp, IOption option, int i) {
        refreshXpSpent();
    }

    private void changeSkillValue(String type) {
        refreshXpSpent();
        if (!skillChecks.get(type).isSelected()) {
            skillValues.get(type).setText("-");
            skillLvls.get(type).getModel().setValue(0);
            return;
        }

        boolean isClanCampaign = campaign.getPlayerForce().isClanForce();
        boolean isUseAgeEffects = campaign.getCampaignOptions().get(CampaignOption.USE_AGE_EFFECTS);
        LocalDate today = campaign.getLocalDate();

        int level = (Integer) skillLvls.get(type).getModel().getValue();
        int bonus = (Integer) skillBonus.get(type).getModel().getValue();

        Skill skill = new Skill(type);
        skill.setLevel(level);
        skill.setBonus(bonus);

        SkillModifierData skillModifierData = person.getSkillModifierData(isUseAgeEffects, isClanCampaign, today, true);

        int target = min(getCountUpMaxValue(), skill.getFinalSkillValue(skillModifierData));
        skillValues.get(type).setText(target + "+");
    }

    private void changeValueEnabled(String type) {
        skillLvls.get(type).setEnabled(skillChecks.get(type).isSelected());
    }

    private void btnDateActionPerformed(ActionEvent evt) {
        // show the date chooser
        DateChooser dc = new DateChooser(frame, birthdate);
        // user can either choose a date or cancel by closing
        if (dc.showDateChooser() == DateChooser.OK_OPTION) {
            birthdate = dc.getDate();
            btnDate.setText(MekHQ.getMHQOptions().getDisplayFormattedDate(birthdate));
            lblAge.setText(getAge() + " " + resourceMap.getString("age"));
        }
    }

    private void backgroundChanged() {
        final Phenotype newPhenotype = (Phenotype) choicePhenotype.getSelectedItem();
        if (chkClan.isSelected() || (newPhenotype == Phenotype.NONE)) {
            if ((newPhenotype != null) && (newPhenotype != selectedPhenotype)) {
                switch (selectedPhenotype) {
                    case MEKWARRIOR:
                        decreasePhenotypeBonus(SkillType.S_GUN_MEK);
                        decreasePhenotypeBonus(SkillType.S_PILOT_MEK);
                        break;
                    case ELEMENTAL:
                        decreasePhenotypeBonus(SkillType.S_GUN_BA);
                        decreasePhenotypeBonus(SkillType.S_ANTI_MEK);
                        break;
                    case AEROSPACE:
                        decreasePhenotypeBonus(SkillType.S_GUN_AERO);
                        decreasePhenotypeBonus(SkillType.S_PILOT_AERO);
                        decreasePhenotypeBonus(SkillType.S_GUN_JET);
                        decreasePhenotypeBonus(SkillType.S_PILOT_JET);
                        break;
                    case VEHICLE:
                        decreasePhenotypeBonus(SkillType.S_GUN_VEE);
                        decreasePhenotypeBonus(SkillType.S_PILOT_GVEE);
                        decreasePhenotypeBonus(SkillType.S_PILOT_NVEE);
                        decreasePhenotypeBonus(SkillType.S_PILOT_VTOL);
                        break;
                    case PROTOMEK:
                        decreasePhenotypeBonus(SkillType.S_GUN_PROTO);
                        decreasePhenotypeBonus(SkillType.S_PILOT_PROTO);
                        break;
                    case NAVAL:
                        decreasePhenotypeBonus(SkillType.S_TECH_VESSEL);
                        decreasePhenotypeBonus(SkillType.S_GUN_SPACE);
                        decreasePhenotypeBonus(SkillType.S_PILOT_SPACE);
                        decreasePhenotypeBonus(SkillType.S_NAVIGATION);
                        break;
                    default:
                        break;
                }

                switch (newPhenotype) {
                    case MEKWARRIOR:
                        increasePhenotypeBonus(SkillType.S_GUN_MEK);
                        increasePhenotypeBonus(SkillType.S_PILOT_MEK);
                        break;
                    case ELEMENTAL:
                        increasePhenotypeBonus(SkillType.S_GUN_BA);
                        increasePhenotypeBonus(SkillType.S_ANTI_MEK);
                        break;
                    case AEROSPACE:
                        increasePhenotypeBonus(SkillType.S_GUN_AERO);
                        increasePhenotypeBonus(SkillType.S_PILOT_AERO);
                        increasePhenotypeBonus(SkillType.S_GUN_JET);
                        increasePhenotypeBonus(SkillType.S_PILOT_JET);
                        break;
                    case VEHICLE:
                        increasePhenotypeBonus(SkillType.S_GUN_VEE);
                        increasePhenotypeBonus(SkillType.S_PILOT_GVEE);
                        increasePhenotypeBonus(SkillType.S_PILOT_NVEE);
                        increasePhenotypeBonus(SkillType.S_PILOT_VTOL);
                        break;
                    case PROTOMEK:
                        increasePhenotypeBonus(SkillType.S_GUN_PROTO);
                        increasePhenotypeBonus(SkillType.S_PILOT_PROTO);
                        break;
                    case NAVAL:
                        increasePhenotypeBonus(SkillType.S_TECH_VESSEL);
                        increasePhenotypeBonus(SkillType.S_GUN_SPACE);
                        increasePhenotypeBonus(SkillType.S_PILOT_SPACE);
                        increasePhenotypeBonus(SkillType.S_NAVIGATION);
                        break;
                    default:
                        break;
                }

                selectedPhenotype = newPhenotype;
            }
        } else {
            choicePhenotype.setSelectedItem(Phenotype.NONE);
        }

        choicePhenotype.setEnabled(chkClan.isSelected());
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

    private void done() {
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
        person.setDateOfBirth(birthdate);
        person.setOriginFaction((Faction) choiceFaction.getSelectedItem());
        if (choiceSystem.getSelectedItem() != null && choicePlanet.getSelectedItem() != null) {
            person.setOriginPlanet((Planet) choicePlanet.getSelectedItem());
        } else {
            person.setOriginPlanet(null);
        }
        person.setPhenotype((Phenotype) choicePhenotype.getSelectedItem());
        person.setClanPersonnel(chkClan.isSelected());

        if (campaign.getCampaignOptions().get(CampaignOption.USE_TOUGHNESS)) {
            person.setToughness(MathUtility.parseInt(textToughness.getText(), person.getDirectToughness()));
        }

        int newValue = MathUtility.parseInt(textConnections.getText(), person.getConnections());
        person.setConnections(Math.clamp(newValue, CONNECTIONS.getMinimum(), CONNECTIONS.getMaximum()));

        newValue = MathUtility.parseInt(textWealth.getText(), person.getWealth());
        person.setWealth(Math.clamp(newValue, WEALTH.getMinimum(), WEALTH.getMaximum()));

        newValue = MathUtility.parseInt(textReputation.getText(), person.getFame());
        person.setFame(Math.clamp(newValue, FAME.getMinimum(), FAME.getMaximum()));

        newValue = MathUtility.parseInt(textUnlucky.getText(), person.getUnlucky());
        person.setUnlucky(Math.clamp(newValue, UNLUCKY.getMinimum(), UNLUCKY.getMaximum()));

        newValue = MathUtility.parseInt(textBloodmark.getText(), person.getBloodmark());
        person.setBloodmark(Math.clamp(newValue, BLOODMARK.getMinimum(), BLOODMARK.getMaximum()));

        newValue = MathUtility.parseInt(textExtraIncome.getText(), person.getExtraIncomeTraitLevel());
        person.setExtraIncomeFromTraitLevel(Math.clamp(newValue, EXTRA_INCOME.getMinimum(), EXTRA_INCOME.getMaximum()));

        person.setLoyalty(MathUtility.parseInt(textLoyalty.getText(), person.getBaseLoyalty()));

        if (campaign.getCampaignOptions().get(CampaignOption.USE_EDUCATION_MODULE)) {
            person.setEduHighestEducation((EducationLevel) textEducationLevel.getSelectedItem());
        }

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

        person.setPortrait(portrait);
        BuiltPortraitGenerator.changeAgeToMatch(person, campaign.getCampaignOptions(), campaign.getLocalDate());
        int xpSpent = xpPool - getSkillXpSpent();
        if (xpSpent > 0) {
            person.setXP(campaign, xpSpent);
        }

        setSkills();
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        Set<PortraitImplantKind> implantsBefore = BuiltPortraitGenerator.getImplantsToShow(person, campaignOptions);
        setOptions();
        BuiltPortraitGenerator.changeImplants(person, implantsBefore,
              BuiltPortraitGenerator.getImplantsToShow(person, campaignOptions));

        person.validateRoles(campaign);

        setVisible(false);
    }
    //endregion Listeners
}
