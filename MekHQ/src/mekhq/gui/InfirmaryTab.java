/*
 * Copyright (C) 2017-2026 The MegaMek Team. All Rights Reserved.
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

import static mekhq.campaign.enums.DailyReportType.MEDICAL;
import static mekhq.utilities.MHQInternationalization.getFormattedText;

import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.ImageObserver;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.UUID;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

import megamek.client.ui.util.UIUtil;
import megamek.common.event.Subscribe;
import megamek.common.ui.FastJScrollPane;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.OptimizeInfirmaryAssignments;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.BulkGenerationCompletedEvent;
import mekhq.campaign.events.MedicPoolChangedEvent;
import mekhq.campaign.events.persons.PersonEvent;
import mekhq.campaign.events.persons.PersonMedicalAssignmentEvent;
import mekhq.campaign.events.scenarios.ScenarioResolvedEvent;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.Inoculations;
import mekhq.gui.baseComponents.roundedComponents.RoundedJButton;
import mekhq.gui.baseComponents.roundedComponents.RoundedLineBorder;
import mekhq.gui.dialog.AdvancedSurgeriesDialog;
import mekhq.gui.dialog.MedicalViewDialog;
import mekhq.gui.enums.MHQTabType;
import mekhq.gui.model.DocTableModel;
import mekhq.gui.model.PatientTableModel;
import mekhq.gui.panels.TutorialHyperlinkPanel;
import mekhq.gui.sorter.PersonTitleSorter;

/**
 * Shows injured and medical personnel
 */
public final class InfirmaryTab extends CampaignGuiTab {
    private JTable docTable;
    private RoundedJButton btnAssignDoc;
    private RoundedJButton btnUnassignDoc;
    private RoundedJButton btnAdvancedSurgery;
    private JList<Person> listAssignedPatient;
    private JList<Person> listUnassignedPatient;

    private PatientTableModel assignedPatientModel;
    private PatientTableModel unassignedPatientModel;
    private DocTableModel doctorsModel;

    private Image bgImage;

    //region Constructors
    public InfirmaryTab(CampaignGUI gui, String name) {
        super(gui, name);
    }
    //endregion Constructors

    /*
     * (non-Javadoc)
     *
     * @see mekhq.gui.CampaignGuiTab#initTab()
     */
    @Override
    public void initTab() {
        final ResourceBundle resourceMap = ResourceBundle.getBundle("mekhq.resources.CampaignGUI",
              MekHQ.getMHQOptions().getLocale());

        setLayout(new GridBagLayout());

        String bgImageFile = getIconPackage().getGuiElement("infirmary_background");
        if (null != bgImageFile && !bgImageFile.isEmpty()) {
            bgImage = Toolkit.getDefaultToolkit().createImage(bgImageFile);
        }

        doctorsModel = new DocTableModel(getCampaign());
        docTable = new JTable(doctorsModel);
        docTable.setRowHeight(UIUtil.scaleForGUI(60));
        docTable.getColumnModel().getColumn(0).setCellRenderer(doctorsModel.getRenderer());
        docTable.getSelectionModel().addListSelectionListener(ev -> docTableValueChanged());
        docTable.setOpaque(false);
        JScrollPane scrollDocTable = new FastJScrollPane(docTable);
        scrollDocTable.setBorder(RoundedLineBorder.createRoundedLineBorder());
        scrollDocTable.setMinimumSize(new Dimension(300, 300));
        scrollDocTable.setPreferredSize(new Dimension(300, 300));
        scrollDocTable.setOpaque(false);
        scrollDocTable.getViewport().setOpaque(false);
        GridBagConstraints gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridheight = 3;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 0.0;
        gridBagConstraints.weighty = 1.0;
        add(scrollDocTable, gridBagConstraints);

        // Create buttons
        btnAssignDoc = new RoundedJButton(resourceMap.getString("btnAssignDoc.text"));
        btnAssignDoc.setToolTipText(resourceMap.getString("btnAssignDoc.toolTipText"));
        btnAssignDoc.setEnabled(false);
        btnAssignDoc.addActionListener(ev -> assignDoctor());

        btnUnassignDoc = new RoundedJButton(resourceMap.getString("btnUnassignDoc.text"));
        btnUnassignDoc.setEnabled(false);
        btnUnassignDoc.addActionListener(ev -> unassignDoctor());

        RoundedJButton btnOptimizeAssignments = new RoundedJButton(resourceMap.getString("btnOptimizeAssignments.text"));
        btnOptimizeAssignments.addActionListener(ev -> new OptimizeInfirmaryAssignments(getCampaign()));

        RoundedJButton btnVaccineMandate = new RoundedJButton(resourceMap.getString("btnVaccineMandate.text"));
        btnVaccineMandate.addActionListener(ev -> Inoculations.triggerInoculationPrompt(getCampaign(), true));

        btnAdvancedSurgery = new RoundedJButton(resourceMap.getString("btnAdvancedSurgery.text"));
        btnAdvancedSurgery.setEnabled(false);
        btnAdvancedSurgery.addActionListener(ev -> {
            for (Person person : getAllSelectedPatients()) {
                if (person.getStatus().isDead()) {
                    String report = getFormattedText(
                          "performAdvancedSurgery.report.characterDead",
                          person.getHyperlinkedFullTitle());
                    getCampaign().addReport(MEDICAL, report);
                } else {
                    new AdvancedSurgeriesDialog(getCampaign(), getCampaignGui(), person, false);
                }
            }
        });

        // Create a panel to group the buttons together horizontally
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        buttonPanel.add(btnAssignDoc);
        buttonPanel.add(btnUnassignDoc);
        buttonPanel.add(btnOptimizeAssignments);
        buttonPanel.add(btnVaccineMandate);
        buttonPanel.add(btnAdvancedSurgery);

        // Add the button panel to the layout
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.anchor = GridBagConstraints.WEST;
        add(buttonPanel, gridBagConstraints);

        assignedPatientModel = new PatientTableModel(getCampaign());
        listAssignedPatient = new JList<>(assignedPatientModel);
        listAssignedPatient.setCellRenderer(assignedPatientModel.getRenderer());
        listAssignedPatient.setLayoutOrientation(JList.HORIZONTAL_WRAP);
        listAssignedPatient.setVisibleRowCount(-1);
        listAssignedPatient.getSelectionModel().addListSelectionListener(ev -> updateAssignDoctorEnabled());
        listAssignedPatient.setOpaque(false);
        listAssignedPatient.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    int index = listAssignedPatient.locationToIndex(e.getPoint());
                    if (index >= 0) {
                        listAssignedPatient.setSelectedIndex(index);
                        Person selectedPatient = listAssignedPatient.getSelectedValue();
                        if (selectedPatient != null) {
                            MedicalViewDialog medicalViewDialog = new MedicalViewDialog(null,
                                  getCampaign(), selectedPatient, getCampaignGui().getIconPackage());
                            medicalViewDialog.setVisible(true);
                        }
                    }
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                // Check for double-click with left mouse button
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    int index = listAssignedPatient.locationToIndex(e.getPoint());
                    if (index >= 0) {
                        listAssignedPatient.setSelectedIndex(index);
                        Person selectedPatient = listAssignedPatient.getSelectedValue();
                        if (selectedPatient != null) {
                            getCampaignGui().focusOnPerson(selectedPatient.getId());
                        }
                    }
                }
            }
        });

        JScrollPane scrollAssignedPatient = new FastJScrollPane(listAssignedPatient);
        scrollAssignedPatient.setBorder(null);
        scrollAssignedPatient.setMinimumSize(new Dimension(300, 360));
        scrollAssignedPatient.setPreferredSize(new Dimension(300, 360));
        scrollAssignedPatient.setOpaque(false);
        scrollAssignedPatient.getViewport().setOpaque(false);
        listAssignedPatient.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString(
              "panAssignedPatient.title")));

        unassignedPatientModel = new PatientTableModel(getCampaign());
        listUnassignedPatient = new JList<>(unassignedPatientModel);
        listUnassignedPatient.setCellRenderer(unassignedPatientModel.getRenderer());
        listUnassignedPatient.setLayoutOrientation(JList.HORIZONTAL_WRAP);
        listUnassignedPatient.setVisibleRowCount(-1);
        listUnassignedPatient.getSelectionModel().addListSelectionListener(ev -> updateAssignDoctorEnabled());
        listUnassignedPatient.setOpaque(false);
        listUnassignedPatient.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseReleased(MouseEvent e) {
                if (SwingUtilities.isRightMouseButton(e)) {
                    int index = listUnassignedPatient.locationToIndex(e.getPoint());
                    if (index >= 0) {
                        listUnassignedPatient.setSelectedIndex(index);
                        Person selectedPatient = listUnassignedPatient.getSelectedValue();
                        if (selectedPatient != null) {
                            MedicalViewDialog medicalViewDialog = new MedicalViewDialog(null,
                                  getCampaign(), selectedPatient, getCampaignGui().getIconPackage());
                            medicalViewDialog.setVisible(true);
                        }
                    }
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                // Check for double-click with left mouse button
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    int index = listUnassignedPatient.locationToIndex(e.getPoint());
                    if (index >= 0) {
                        listUnassignedPatient.setSelectedIndex(index);
                        Person selectedPatient = listUnassignedPatient.getSelectedValue();
                        if (selectedPatient != null) {
                            getCampaignGui().focusOnPerson(selectedPatient.getId());
                        }
                    }
                }
            }
        });

        JScrollPane scrollUnassignedPatient = new FastJScrollPane(listUnassignedPatient);
        scrollUnassignedPatient.setBorder(null);
        scrollUnassignedPatient.setMinimumSize(new Dimension(300, 200));
        scrollUnassignedPatient.setPreferredSize(new Dimension(300, 300));
        scrollUnassignedPatient.setOpaque(false);
        scrollUnassignedPatient.getViewport().setOpaque(false);
        listUnassignedPatient.setBorder(RoundedLineBorder.createRoundedLineBorder(resourceMap.getString(
              "panUnassignedPatient.title")));

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        add(scrollAssignedPatient, gridBagConstraints);

        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = GridBagConstraints.BOTH;
        gridBagConstraints.anchor = GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 1.0;
        add(scrollUnassignedPatient, gridBagConstraints);

        JPanel pnlTutorial = new TutorialHyperlinkPanel("infirmary.keyText");
        gridBagConstraints = new GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.gridwidth = 3;
        gridBagConstraints.fill = GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = GridBagConstraints.SOUTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.weighty = 0.0;
        gridBagConstraints.insets = new Insets(10, 5, 5, 5);
        add(pnlTutorial, gridBagConstraints);

    }

    /*
     * (non-Javadoc)
     *
     * @see mekhq.gui.CampaignGuiTab#refreshAll()
     */
    @Override
    public void refreshAll() {
        refreshPatientList();
        refreshDoctorsList();
    }

    /*
     * (non-Javadoc)
     *
     * @see mekhq.gui.CampaignGuiTab#tabType()
     */
    @Override
    public MHQTabType tabType() {
        return MHQTabType.INFIRMARY;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (null == bgImage) {
            return;
        }
        int size = Math.max(getWidth(), getHeight());
        g.drawImage(bgImage, 0, 0, size, size, (img, infoFlags, x, y, width, height) -> {
            if ((infoFlags & ImageObserver.ALLBITS) != 0) {
                repaint();
                return false;
            }
            return true;
        });
    }

    private Person getSelectedDoctor() {
        int row = docTable.getSelectedRow();
        if (row < 0) {
            return null;
        }
        return doctorsModel.getDoctorAt(docTable.convertRowIndexToModel(row));
    }

    private ArrayList<Person> getSelectedAssignedPatients() {
        ArrayList<Person> patients = new ArrayList<>();
        int[] indices = listAssignedPatient.getSelectedIndices();
        if (assignedPatientModel.getSize() == 0) {
            return patients;
        }
        for (int idx : indices) {
            Person p = assignedPatientModel.getElementAt(idx);
            if (p == null) {
                continue;
            }
            patients.add(p);
        }
        return patients;
    }

    private ArrayList<Person> getSelectedUnassignedPatients() {
        ArrayList<Person> patients = new ArrayList<>();
        int[] indices = listUnassignedPatient.getSelectedIndices();
        if (unassignedPatientModel.getSize() == 0) {
            return patients;
        }
        for (int idx : indices) {
            Person p = unassignedPatientModel.getElementAt(idx);
            if (p == null) {
                continue;
            }
            patients.add(p);
        }
        return patients;
    }

    private Set<Person> getAllSelectedPatients() {
        Set<Person> allPatients = new HashSet<>();
        allPatients.addAll(getSelectedUnassignedPatients());
        allPatients.addAll(getSelectedAssignedPatients());
        return allPatients;
    }

    /**
     * Updates the enabled or disabled state of the doctor assignment-related buttons.
     *
     * <p>This method determines the current eligibility of the "Assign Doctor" and "Unassign Doctor"
     * buttons based on the following conditions:</p>
     * <ul>
     *   <li>If a doctor is selected, it calculates their medical capacity using the campaign
     *       options (e.g., maximum number of patients and administration usage). The "Assign Doctor"
     *       button is enabled if the doctor has available capacity and there are unassigned
     *       patients in the system.</li>
     *   <li>If no doctor is selected, the "Assign Doctor" button is disabled.</li>
     *   <li>The "Unassign Doctor" button is enabled if one or more assigned patients are selected.</li>
     * </ul>
     *
     * <p>This ensures that buttons in the UI reflect whether valid actions can be performed
     * based on the current application state.</p>
     */
    private void updateAssignDoctorEnabled() {
        Person doctor = getSelectedDoctor();

        if (doctor == null) {
            btnAssignDoc.setEnabled(false);
        } else {
            boolean canAssignToDoctor = canAssignToDoctor(doctor);
            btnAssignDoc.setEnabled(unassignedPatientModel.getSize() > 0 && canAssignToDoctor);
        }

        btnUnassignDoc.setEnabled(!getSelectedAssignedPatients().isEmpty());
        btnAdvancedSurgery.setEnabled(getCampaignOptions().get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL) &&
                                            !getAllSelectedPatients().isEmpty());
    }

    /**
     * Determines if the given doctor can be assigned an additional patient.
     *
     * <p>This method checks whether assigning another patient to the specified doctor is within both the doctor's
     * individual capacity and the global MASH theatre capacity (if MASH theatres are being used). The doctor's capacity
     * is calculated based on campaign options and the doctor's qualifications. The global theatre constraint is only
     * considered if MASH theatres are enabled.</p>
     *
     * @param doctor the {@link Person} representing the doctor to check for assignment eligibility
     *
     * @return {@code true} if the doctor can be assigned another patient according to all capacity constraints
     *
     * @author Illiani
     * @since 0.50.10
     */
    private boolean canAssignToDoctor(Person doctor) {
        final CampaignOptions campaignOptions = getCampaign().getCampaignOptions();
        final int baseBedCount = campaignOptions.get(CampaignOption.MAXIMUM_PATIENTS);
        final boolean isDoctorsUseAdministration = campaignOptions.get(CampaignOption.DOCTORS_USE_ADMINISTRATION);

        final int doctorCapacity = doctor.getDoctorMedicalCapacity(isDoctorsUseAdministration, baseBedCount);
        Campaign campaign1 = getCampaign();
        final int patientsForDoctor = campaign1.getPlayerForce().getHumanResources().getPatientsFor(doctor);
        final boolean isWithinDoctorCapacity = doctorCapacity > patientsForDoctor;

        boolean useMASHTheatres = campaignOptions.get(CampaignOption.USE_MASH_THEATRES);
        boolean isWithinTheatreCapacity = !useMASHTheatres;
        if (useMASHTheatres) {
            mekhq.campaign.Campaign campaign = getCampaign();
            // A doctor away from the main force treats patients outside its field hospitals
            isWithinTheatreCapacity = !LocationUtils.isWithMainForce(doctor, campaign)
                                            || campaign.getPlayerForce().getMashTheatresWithinCapacity(campaign);
        }

        return isWithinDoctorCapacity && isWithinTheatreCapacity;
    }

    private void docTableValueChanged() {
        refreshPatientList();
        updateAssignDoctorEnabled();
    }

    private void assignDoctor() {
        Person doctor = getSelectedDoctor();
        if (null == doctor) {
            return;
        }

        final CampaignOptions campaignOptions = getCampaign().getCampaignOptions();
        final int healingWaitingPeriod = campaignOptions.get(CampaignOption.HEAL_WAITING_PERIOD);

        Collection<Person> selectedPatients = getSelectedUnassignedPatients();
        if (selectedPatients.isEmpty()) {
            // Pick the first in the list ... if there are any
            int patientSize = unassignedPatientModel.getSize();
            for (int i = 0; i < patientSize; ++i) {
                boolean canAssignToDoctor = canAssignToDoctor(doctor);
                Person patient = unassignedPatientModel.getElementAt(i);

                if (null != patient && patient.needsFixing() && canAssignToDoctor
                          && !patient.getId().equals(doctor.getId())
                          && LocationUtils.areSameEffectiveLocation(doctor, patient)) {
                    patient.setDoctorId(doctor.getId(), healingWaitingPeriod);
                    MekHQ.triggerEvent(new PersonMedicalAssignmentEvent(doctor, patient));
                    break;
                }
            }
        } else {
            for (Person patient : selectedPatients) {
                boolean canAssignToDoctor = canAssignToDoctor(doctor);

                if (null != patient && patient.needsFixing() && canAssignToDoctor
                          && !patient.getId().equals(doctor.getId())
                          && LocationUtils.areSameEffectiveLocation(doctor, patient)) {
                    patient.setDoctorId(doctor.getId(), healingWaitingPeriod);
                    MekHQ.triggerEvent(new PersonMedicalAssignmentEvent(doctor, patient));
                }
            }
        }
    }

    private void unassignDoctor() {
        Person doctor = getSelectedDoctor();
        for (Person p : getSelectedAssignedPatients()) {
            if ((null != p)) {
                p.setDoctorId(null, getCampaign().getCampaignOptions().get(CampaignOption.NATURAL_HEALING_WAITING_PERIOD));
                if (doctor != null) {
                    MekHQ.triggerEvent(new PersonMedicalAssignmentEvent(doctor, p));
                }
            }
        }
    }

    public void refreshDoctorsList() {
        // While a bulk generation recruits personnel off the EDT, skip this refresh: iterating the roster while the
        // worker grows it throws ConcurrentModificationException. The BulkGenerationCompletedEvent fired when the
        // generation completes reschedules this refresh against the finished campaign.
        if (getCampaign().isBulkGenerationInProgress()) {
            return;
        }

        final int selected = docTable.getSelectedRow();
        final List<Person> doctors = getCampaign().getPlayerForce().getHumanResources().getDoctors();
        doctors.sort(new PersonTitleSorter().reversed());
        doctorsModel.setData(doctors);
        if ((selected > -1) && (selected < doctors.size())) {
            docTable.setRowSelectionInterval(selected, selected);
        }
    }

    public void refreshPatientList() {
        // Walks the personnel roster; skipped during bulk generation for the same reason as refreshDoctorsList().
        if (getCampaign().isBulkGenerationInProgress()) {
            return;
        }

        Person doctor = getSelectedDoctor();
        ArrayList<Person> assigned = new ArrayList<>();
        ArrayList<Person> unassigned = new ArrayList<>();
        for (Person patient : getCampaign().getPlayerForce()
                                    .getHumanResources()
                                    .getPatientsWithNonPermanentInjuries()) {
            // Knock out inactive doctors
            if ((patient.getDoctorId() != null) &&
                      (getCampaign().getPlayerForce().getHumanResources().getPerson(patient.getDoctorId()) != null)) {
                Campaign campaign = getCampaign();
                final UUID id = patient.getDoctorId();
                if (!campaign.getPlayerForce().getHumanResources().getPerson(id).getStatus().isActiveFlexible()) {
                    patient.setDoctorId(null, getCampaign().getCampaignOptions().get(CampaignOption.NATURAL_HEALING_WAITING_PERIOD));
                }
            }

            if (patient.getDoctorId() == null) {
                // A doctor can only treat patients at their own place, so only those are offered
                if ((doctor == null) || LocationUtils.areSameEffectiveLocation(doctor, patient)) {
                    unassigned.add(patient);
                }
            } else if ((doctor != null) && patient.getDoctorId().equals(doctor.getId())) {
                assigned.add(patient);
            }
        }
        List<Person> assignedPatients = getSelectedAssignedPatients();
        List<Person> unassignedPatients = getSelectedUnassignedPatients();
        int[] assignedIndices = new int[assignedPatients.size()];
        Arrays.fill(assignedIndices, Integer.MAX_VALUE);
        int[] unassignedIndices = new int[unassignedPatients.size()];
        Arrays.fill(unassignedIndices, Integer.MAX_VALUE);

        assignedPatientModel.setData(assigned);
        unassignedPatientModel.setData(unassigned);

        int i = 0;
        for (Person patient : assignedPatients) {
            int idx = assigned.indexOf(patient);
            assignedIndices[i] = (idx >= 0) ? idx : Integer.MAX_VALUE;
            ++i;
        }
        i = 0;
        for (Person patient : unassignedPatients) {
            int idx = unassigned.indexOf(patient);
            unassignedIndices[i] = (idx >= 0) ? idx : Integer.MAX_VALUE;
            ++i;
        }
        listAssignedPatient.setSelectedIndices(assignedIndices);
        listUnassignedPatient.setSelectedIndices(unassignedIndices);
    }

    private final ActionScheduler doctorListScheduler = new ActionScheduler(this::refreshDoctorsList);
    private final ActionScheduler patientListScheduler = new ActionScheduler(this::refreshPatientList);

    @Subscribe
    public void handle(ScenarioResolvedEvent ev) {
        doctorListScheduler.schedule();
        patientListScheduler.schedule();
    }

    @Subscribe
    public void handle(PersonEvent ev) {
        doctorListScheduler.schedule();
        patientListScheduler.schedule();
    }

    /**
     * A force generation recruits its personnel while {@link Campaign#isBulkGenerationInProgress()} is true, so the
     * refreshes its person events trigger are dropped by the guards in {@link #refreshDoctorsList()} and
     * {@link #refreshPatientList()}. Generation ends by firing this event, which runs both against the finished
     * campaign.
     *
     * @author Illiani
     * @since 0.51.01
     */
    @Subscribe
    public void handle(BulkGenerationCompletedEvent ev) {
        doctorListScheduler.schedule();
        patientListScheduler.schedule();
    }

    @Subscribe
    public void handle(MedicPoolChangedEvent ev) {
        doctorListScheduler.schedule();
    }
}
