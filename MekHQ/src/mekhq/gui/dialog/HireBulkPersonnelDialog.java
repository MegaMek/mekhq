/*
 * Copyright (C) 2010-2026 The MegaMek Team. All Rights Reserved.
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

import static megamek.client.ui.WrapLayout.wordWrap;
import static mekhq.campaign.personnel.PersonUtility.overrideSkills;
import static mekhq.campaign.personnel.PersonUtility.reRollAdvantages;
import static mekhq.campaign.personnel.PersonUtility.reRollLoyalty;
import static mekhq.campaign.personnel.PersonUtility.setVeterancyAwardEligibility;

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.ResourceBundle;
import javax.swing.*;
import javax.swing.JSpinner.DefaultEditor;
import javax.swing.JSpinner.NumberEditor;

import megamek.client.ui.comboBoxes.MMComboBox;
import megamek.client.ui.preferences.JWindowPreference;
import megamek.client.ui.preferences.PreferencesNode;
import megamek.common.compute.Compute;
import megamek.common.enums.SkillLevel;
import megamek.common.icons.Portrait;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.Profession;
import mekhq.campaign.reputation.chaosReputation.ChaosReputation;
import mekhq.gui.CampaignGUI;
import mekhq.gui.displayWrappers.RankDisplay;
import mekhq.gui.utilities.SkillLevelPickerUtility;

/**
 * @author Jay Lawson
 */
public class HireBulkPersonnelDialog extends JDialog {
    private static final MMLogger LOGGER = MMLogger.create(HireBulkPersonnelDialog.class);

    private static final Insets ZERO_INSETS = new Insets(0, 0, 0, 0);
    private static final Insets DEFAULT_INSETS = new Insets(5, 5, 5, 5);

    private final Campaign campaign;

    private JComboBox<PersonTypeItem> choiceType;
    private JComboBox<RankDisplay> choiceRanks;
    private DefaultComboBoxModel<RankDisplay> rankModel;
    private JSpinner spnNumber;
    private JTextField jtf;

    private JSpinner minAge;
    private JSpinner maxAge;

    private MMComboBox<SkillLevel> skillLevel;

    private boolean useAge = false;
    private boolean useSkill = false;
    private int minAgeVal = 18;
    private int maxAgeVal = 99;

    private final transient ResourceBundle resourceMap = ResourceBundle.getBundle(
          "mekhq.resources.HireBulkPersonnelDialog",
          MekHQ.getMHQOptions().getLocale());

    public HireBulkPersonnelDialog(final JFrame frame, final boolean modal, final Campaign campaign) {
        super(frame, modal);
        this.campaign = campaign;
        initComponents();
        setLocationRelativeTo(getParent());
        setUserPreferences();
    }

    private static GridBagConstraints newConstraints(int xPos, int yPos) {
        return newConstraints(xPos, yPos, GridBagConstraints.NONE);
    }

    private static GridBagConstraints newConstraints(int xPos, int yPos, int fill) {
        GridBagConstraints result = new GridBagConstraints();
        result.gridx = xPos;
        result.gridy = yPos;
        result.fill = fill;
        result.anchor = GridBagConstraints.WEST;
        result.insets = DEFAULT_INSETS;
        return result;
    }

    private void initComponents() {

        choiceType = new JComboBox<>();
        choiceRanks = new JComboBox<>();

        JButton btnHire = new JButton(resourceMap.getString("btnHire.text"));
        JButton btnGmHire = new JButton(resourceMap.getString("btnGmHire.text"));
        JButton btnClose = new JButton(resourceMap.getString("btnClose.text"));
        JPanel panButtons = new JPanel(new GridBagLayout());

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setName("Form");

        setTitle(resourceMap.getString("Form.title"));
        getContentPane().setLayout(new GridBagLayout());

        getContentPane().add(new JLabel(resourceMap.getString("lblType.text")), newConstraints(0, 0));

        DefaultComboBoxModel<PersonTypeItem> personTypeModel = new DefaultComboBoxModel<>();
        for (final PersonnelRole personnelRole : PersonnelRole.getPrimaryRoles()) {
            personTypeModel.addElement(new PersonTypeItem(personnelRole.getLabel(campaign.getPlayerForce().getFaction().isClan()),
                  personnelRole));
        }
        choiceType.setModel(personTypeModel);
        choiceType.setName("choiceType");
        GridBagConstraints gridBagConstraints = newConstraints(1, 0, GridBagConstraints.HORIZONTAL);
        gridBagConstraints.weightx = 1.0;
        choiceType.setSelectedIndex(0);
        choiceType.addActionListener(evt -> {
            // If we change the type, we need to set up the ranks for that type
            refreshRanksCombo();
        });
        getContentPane().add(choiceType, gridBagConstraints);

        getContentPane().add(new JLabel(resourceMap.getString("lblRank.text")), newConstraints(0, 1));

        rankModel = new DefaultComboBoxModel<>();
        choiceRanks.setModel(rankModel);
        choiceRanks.setName("choiceRanks");
        refreshRanksCombo();

        gridBagConstraints = newConstraints(1, 1, GridBagConstraints.HORIZONTAL);
        gridBagConstraints.weightx = 1.0;
        getContentPane().add(choiceRanks, gridBagConstraints);

        int sn_min = 1;
        SpinnerNumberModel sn = new SpinnerNumberModel(1, sn_min, CampaignGUI.MAX_QUANTITY_SPINNER, 1);
        spnNumber = new JSpinner(sn);
        spnNumber.setEditor(new NumberEditor(spnNumber, "#")); // prevent digit grouping, e.g. 1,000
        jtf = ((DefaultEditor) spnNumber.getEditor()).getTextField();
        jtf.addKeyListener(new KeyListener() {
            @Override
            public void keyReleased(KeyEvent e) {
                try {
                    int newValue = Integer.parseInt(jtf.getText());
                    if (newValue > CampaignGUI.MAX_QUANTITY_SPINNER) {
                        spnNumber.setValue(CampaignGUI.MAX_QUANTITY_SPINNER);
                        jtf.setText(String.valueOf(CampaignGUI.MAX_QUANTITY_SPINNER));
                    } else if (newValue < sn_min) {
                        spnNumber.setValue(sn_min);
                        jtf.setText(String.valueOf(sn_min));
                    } else {
                        spnNumber.setValue(newValue);
                        jtf.setText(String.valueOf(newValue));
                    }
                } catch (NumberFormatException ex) {
                    // Not a number in text field
                    spnNumber.setValue(sn_min);
                    jtf.setText(String.valueOf(sn_min));
                }
            }

            @Override
            public void keyTyped(KeyEvent e) {
            }

            @Override
            public void keyPressed(KeyEvent e) {
            }
        });

        getContentPane().add(new JLabel(resourceMap.getString("lblNumber.text")), newConstraints(0, 2));

        gridBagConstraints = newConstraints(1, 2);
        gridBagConstraints.weightx = 1.0;
        getContentPane().add(spnNumber, gridBagConstraints);

        int mainGridPos = 3;

        // GM tools
        if (campaign.isGM()) {
            // Age
            JSeparator sep = new JSeparator();

            gridBagConstraints = newConstraints(0, mainGridPos, GridBagConstraints.HORIZONTAL);
            gridBagConstraints.gridwidth = 2;
            getContentPane().add(sep, gridBagConstraints);
            ++mainGridPos;

            gridBagConstraints = newConstraints(0, mainGridPos);
            gridBagConstraints.weightx = 1.0;

            JCheckBox ageRangeCheck = new JCheckBox(resourceMap.getString("lblAgeRange.text"));
            ageRangeCheck.addActionListener(e -> {
                useAge = ((JCheckBox) e.getSource()).isSelected();
                minAge.setEnabled(useAge);
                maxAge.setEnabled(useAge);
            });
            getContentPane().add(ageRangeCheck, gridBagConstraints);

            gridBagConstraints = newConstraints(1, mainGridPos);
            gridBagConstraints.weightx = 1.0;

            JPanel ageRangePanel = new JPanel(new GridBagLayout());
            getContentPane().add(ageRangePanel, gridBagConstraints);

            minAge = new JSpinner(new SpinnerNumberModel(19, 0, 99, 1));
            ((DefaultEditor) minAge.getEditor()).getTextField().setHorizontalAlignment(JTextField.CENTER);
            ((DefaultEditor) minAge.getEditor()).getTextField().setColumns(3);
            minAge.setEnabled(false);
            minAge.addChangeListener(e -> {
                minAgeVal = (Integer) minAge.getModel().getValue();
                if (minAgeVal > maxAgeVal) {
                    maxAge.setValue(minAgeVal);
                }
            });
            ageRangePanel.add(minAge, newConstraints(0, 0));

            ageRangePanel.add(new JLabel(resourceMap.getString("lblAgeRangeSeparator.text")), newConstraints(1, 0));

            maxAge = new JSpinner(new SpinnerNumberModel(99, 0, 99, 1));
            ((DefaultEditor) maxAge.getEditor()).getTextField().setHorizontalAlignment(JTextField.CENTER);
            ((DefaultEditor) maxAge.getEditor()).getTextField().setColumns(3);
            maxAge.setEnabled(false);
            maxAge.addChangeListener(e -> {
                maxAgeVal = (Integer) maxAge.getModel().getValue();
                if (maxAgeVal < minAgeVal) {
                    minAge.setValue(maxAgeVal);
                }
            });
            ageRangePanel.add(maxAge, newConstraints(2, 0));

            ++mainGridPos;

            // Skill level
            gridBagConstraints = newConstraints(0, mainGridPos, GridBagConstraints.HORIZONTAL);
            gridBagConstraints.gridwidth = 2;
            ++mainGridPos;

            gridBagConstraints = newConstraints(0, mainGridPos);
            gridBagConstraints.weightx = 1.0;

            String skillLevelTooltip = wordWrap(resourceMap.getString("lblSkillLevel.tooltip"));
            JCheckBox skillRangeCheck = new JCheckBox(resourceMap.getString("lblSkillLevel.text"));
            skillRangeCheck.setToolTipText(skillLevelTooltip);
            skillRangeCheck.addActionListener(e -> {
                useSkill = ((JCheckBox) e.getSource()).isSelected();
                skillLevel.setEnabled(useSkill);
            });
            getContentPane().add(skillRangeCheck, gridBagConstraints);

            gridBagConstraints = newConstraints(1, mainGridPos);
            gridBagConstraints.weightx = 1.0;

            JPanel skillRangePanel = new JPanel(new GridBagLayout());
            getContentPane().add(skillRangePanel, gridBagConstraints);

            skillLevel = new MMComboBox<>("comboSkillLevel", SkillLevelPickerUtility.PICKER_LEVELS);
            SkillLevelPickerUtility.applyRandomRenderer(skillLevel);
            skillLevel.setSelectedItem(SkillLevel.NONE);
            skillLevel.setEnabled(false);
            skillLevel.setToolTipText(skillLevelTooltip);

            JLabel labelMinSkill = new JLabel("Minimum Skill:");
            labelMinSkill.setLabelFor(skillLevel);
            labelMinSkill.setEnabled(false);

            skillRangePanel.add(skillLevel, newConstraints(0, 0));

            ++mainGridPos;
        }

        btnHire.addActionListener(evt -> hire(false));
        gridBagConstraints = newConstraints(0, 0);
        gridBagConstraints.insets = ZERO_INSETS;

        panButtons.add(btnHire, gridBagConstraints);
        gridBagConstraints.gridx++;

        if (campaign.isGM()) {
            btnGmHire.addActionListener(evt -> hire(true));
            gridBagConstraints.insets = ZERO_INSETS;

            panButtons.add(btnGmHire, gridBagConstraints);
            gridBagConstraints.gridx++;
        }

        btnClose.addActionListener(evt -> setVisible(false));
        panButtons.add(btnClose, gridBagConstraints);

        gridBagConstraints = newConstraints(0, mainGridPos, GridBagConstraints.HORIZONTAL);
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.weightx = 1.0;
        getContentPane().add(panButtons, gridBagConstraints);

        pack();
    }

    /**
     * These need to be migrated to the Suite Constants / Suite Options Setup
     */
    private void setUserPreferences() {
        try {
            PreferencesNode preferences = MekHQ.getMHQPreferences().forClass(HireBulkPersonnelDialog.class);
            this.setName("dialog");
            preferences.manage(new JWindowPreference(this));
        } catch (Exception ex) {
            LOGGER.error("Failed to set user preferences", ex);
        }
    }

    private void hire(boolean isGmHire) {
        int number = (Integer) spnNumber.getModel().getValue();
        PersonTypeItem selectedItem = (PersonTypeItem) choiceType.getSelectedItem();
        if (selectedItem == null) {
            LOGGER.error("Attempted to bulk hire for null PersonnelType!");
            return;
        }

        LocalDate today = campaign.getLocalDate();
        LocalDate earliestBirthDate = today.minusYears(maxAgeVal + 1).plusDays(1);
        final int days = Math.toIntExact(ChronoUnit.DAYS.between(earliestBirthDate, today.minusYears(minAgeVal)));

        while (number > 0) {
            PersonnelRole selectedRole = selectedItem.getRole();
            Person person = campaign.getPlayerForce().getHumanResources().newPerson(campaign, selectedRole);

            // Dependents & 'None' don't have skills
            CampaignOptions campaignOptions = campaign.getCampaignOptions();
            if (useSkill && !selectedRole.isDependent() && !selectedRole.isNone()) {
                boolean checkVeterancyEligibility = false;
                overrideSkills(campaign,
                      person,
                      selectedRole,
                      SkillLevelPickerUtility.resolve(skillLevel.getSelectedItem()),
                      checkVeterancyEligibility);
            }

            person.setRank(((RankDisplay) Objects.requireNonNull(choiceRanks.getSelectedItem())).rankNumeric());

            int age = person.getAge(today);
            if (useAge) {
                if ((age > maxAgeVal) || (age < minAgeVal)) {
                    LocalDate birthDay = earliestBirthDate.plusDays(Compute.randomInt(days));
                    person.setDateOfBirth(birthDay);
                    age = person.getAge(today);
                    campaign.getPlayerForce().getHumanResources().replaceOutdatedBuiltPortrait(campaign, person);
                }

                // Limit skills by age for children and adolescents
                boolean isUnderSixteen = age < 16;
                if (isUnderSixteen) {
                    person.removeAllSkills();
                } else if (age < 18) {
                    person.limitSkills(0);
                }

                if (isUnderSixteen && campaignOptions.get(CampaignOption.NO_RANDOM_PORTRAITS_FOR_CHILDREN)) {
                    person.setPortrait(new Portrait());
                }
            }
            // With random portraits for officers only, nobody got one before they had their rank
            campaign.getPlayerForce().getHumanResources().assignRandomPortraitOnRankChange(campaign, person);

            SkillLevel actualSkillLevel = person.getSkillLevel(campaign, false);
            reRollLoyalty(person, actualSkillLevel);
            reRollAdvantages(campaign, person, actualSkillLevel);

            // We need to override Veterancy eligibility to factor in any fixed experience level generation that
            // might have occurred via GM Mode or age restrictions.
            setVeterancyAwardEligibility(campaign, person);

            // Per-character starting reputation only matters under personnel tracking; campaign-level tracking uses a
            // single stored value, so there is nothing to seed per character.
            boolean applyStartingReputation = campaignOptions.get(CampaignOption.USE_CHAOS_REPUTATION) &&
                                                    !campaignOptions.get(CampaignOption.CAMPAIGN_LEVEL_CHAOS_REPUTATION) &&
                                                    campaignOptions.get(CampaignOption.CHAOS_NEW_RECRUITS_HAVE_REPUTATION);
            if (applyStartingReputation) {
                ChaosReputation.applyStartingReputation(campaignOptions,
                      campaign.getPlayerForce().isClanForce(),
                      today,
                      person);
                ChaosReputation.applyStartingCriminalRecord(today, person);
            }


            if (!campaign.getPlayerForce().getHumanResources().recruitPerson(campaign, person, isGmHire, true)) {
                number = 0;
            } else {
                number--;
            }
        }
    }

    private void refreshRanksCombo() {
        // Clear everything and start over! Wee!
        rankModel.removeAllElements();

        // Determine correct profession to pass into the loop
        final PersonnelRole role = ((PersonTypeItem) Objects.requireNonNull(choiceType.getSelectedItem())).getRole();
        rankModel.addAll(RankDisplay.getRankDisplaysForSystem(campaign.getPlayerForce().getRankSystem(),
              Profession.getProfessionFromPersonnelRole(role)));

        choiceRanks.setModel(rankModel);
        choiceRanks.setSelectedIndex(0);
    }

    private static class PersonTypeItem {
        private String name;
        private PersonnelRole role;

        public PersonTypeItem(String name, PersonnelRole role) {
            this.setName(Objects.requireNonNull(name));
            this.setRole(role);
        }

        public void setName(String name) {
            this.name = name;
        }

        public PersonnelRole getRole() {
            return role;
        }

        public void setRole(PersonnelRole role) {
            this.role = role;
        }

        @Override
        public String toString() {
            return name;
        }
    }
}
