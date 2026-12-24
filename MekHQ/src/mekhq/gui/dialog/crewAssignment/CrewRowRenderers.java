/*
 * Copyright (C) 2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.gui.dialog.crewAssignment;

import static megamek.client.ui.WrapLayout.wordWrap;
import static megamek.client.ui.util.UIUtil.scaleForGUI;
import static mekhq.gui.baseComponents.hud.HudStyle.*;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.font.TextAttribute;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.ListCellRenderer;

import megamek.common.enums.SkillLevel;
import megamek.common.units.Entity;
import megamek.common.units.Tank;
import megamek.common.units.VTOL;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.crewAssignment.AssignmentPlan;
import mekhq.campaign.unit.crewAssignment.AssignmentPlan.Reason;
import mekhq.campaign.unit.crewAssignment.AssignmentPlan.StagedAssignment;
import mekhq.campaign.unit.crewAssignment.AssignmentPlan.StagedTech;
import mekhq.campaign.unit.crewAssignment.AssignmentPlan.StagedTempCrew;
import mekhq.campaign.unit.crewAssignment.SeatType;
import mekhq.gui.baseComponents.hud.Hud;
import mekhq.gui.baseComponents.hud.HudCheckBox;
import mekhq.gui.baseComponents.hud.HudLinkList;
import mekhq.gui.baseComponents.hud.HudToolTip;
import mekhq.gui.dialog.crewAssignment.CrewAssignmentData.FamiliarityEntry;
import mekhq.gui.dialog.crewAssignment.CrewAssignmentData.PersonEntry;
import mekhq.gui.dialog.crewAssignment.CrewAssignmentData.SkillEntry;
import mekhq.gui.dialog.crewAssignment.CrewAssignmentState.SkillGroup;

/**
 * The row renderers of the crew assignment lists, and the labels they share. Links in a row carry the {@link Unit} or
 * {@link Person} they point to, or a {@link RemoveLink}, which the dialog's link handler opens.
 *
 * @author Illiani
 * @since 0.51.01
 */
final class CrewRowRenderers {
    /** The Review page's link that takes a change out of the plan. */
    record RemoveLink(ReviewItem item) {}

    /** One row of the Review page: a staged crew move, tech change or temporary crew change. */
    sealed interface ReviewItem permits CrewItem, TechItem, TempCrewItem {}

    /** A staged crew move, as a Review row. */
    record CrewItem(StagedAssignment change) implements ReviewItem {}

    /** A staged tech change, as a Review row. */
    record TechItem(StagedTech change) implements ReviewItem {}

    /** A staged temporary crew change, as a Review row. */
    record TempCrewItem(StagedTempCrew change) implements ReviewItem {}

    private static final String RESOURCE_BUNDLE = CrewAssignmentDialog.RESOURCE_BUNDLE;

    private CrewRowRenderers() {
    }

    // region Shared labels

    /**
     * @param unit the unit
     * @param type the seat
     *
     * @return the seat's name as the player knows it, for example "Driver" on a tank but "Pilot" on a VTOL
     */
    static String seatLabel(Unit unit, SeatType type) {
        Entity entity = unit.getEntity();
        if ((type == SeatType.DRIVER) && !((entity instanceof Tank) && !(entity instanceof VTOL))) {
            return getTextAt(RESOURCE_BUNDLE, "SeatType.PILOT");
        }
        return getTextAt(RESOURCE_BUNDLE, "SeatType." + type.name());
    }

    /**
     * @param person the person
     *
     * @return the person's primary role, followed by their secondary role if they have one, for example
     *       "MekTech / Soldier", since either role can qualify them for a seat
     */
    static String roleLabel(Person person) {
        String primary = person.getPrimaryRole().getLabel(false);
        if (person.getSecondaryRole().isNone()) {
            return primary;
        }
        return getFormattedTextAt(RESOURCE_BUNDLE, "row.roles", primary, person.getSecondaryRole().getLabel(false));
    }

    static Color skillColor(SkillLevel level) {
        return switch (level) {
            case LEGENDARY, HEROIC -> AMBER;
            case ELITE -> READY;
            case VETERAN -> ACCENT_BRIGHT;
            case REGULAR -> TEXT;
            case GREEN -> TEXT_MUTED;
            default -> TEXT_FAINT;
        };
    }

    /** A unit's damage level: green when undamaged, amber when moderately damaged, red when heavily or worse. */
    static Color damageColor(int damageState) {
        return switch (damageState) {
            case Entity.DMG_NONE -> READY;
            case Entity.DMG_LIGHT -> TEXT;
            case Entity.DMG_MODERATE -> AMBER;
            default -> DANGER;
        };
    }

    /** A person's hits: muted at none, amber when hurt, red when close to death. */
    static Color hitsColor(int hits) {
        if (hits <= 0) {
            return TEXT_MUTED;
        }
        return (hits >= 4) ? DANGER : AMBER;
    }

    /** A person's fatigue: muted at none, amber otherwise. */
    static Color fatigueColor(int fatigue) {
        return (fatigue <= 0) ? TEXT_MUTED : AMBER;
    }

    static Color crewingColor(CrewAssignmentState.Crewing crewing) {
        return switch (crewing) {
            case FULL -> READY;
            case TEMP -> ACCENT;
            case PARTIAL -> AMBER;
            case EMPTY -> DANGER;
        };
    }

    static String reasonText(Reason reason) {
        return getTextAt(RESOURCE_BUNDLE, "Reason." + reason.name());
    }

    private static JLabel label(Font font, Color color) {
        JLabel label = new JLabel();
        label.setFont(font);
        label.setForeground(color);
        return label;
    }

    private static JLabel badge() {
        JLabel badge = label(hudFont(Font.BOLD, 0.72f, 0.06f), TEXT_MUTED);
        badge.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(BORDER, scaleForGUI(1)),
              BorderFactory.createEmptyBorder(scaleForGUI(1), scaleForGUI(6), scaleForGUI(1), scaleForGUI(6))));
        return badge;
    }

    private static void setBadgeColor(JLabel badge, Color text, Color border) {
        badge.setForeground(text);
        badge.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(border, scaleForGUI(1)),
              BorderFactory.createEmptyBorder(scaleForGUI(1), scaleForGUI(6), scaleForGUI(1), scaleForGUI(6))));
    }

    /** Shows a label as a link, hovered or not, or as plain text when {@code link} is {@code null}. */
    private static void setLink(JList<?> list, int index, JLabel label, String text, Object link) {
        label.setText(text);
        HudLinkList.markLink(label, link);
        if (link == null) {
            label.setForeground(TEXT_MUTED);
            label.setFont(LINE_FONT);
        } else {
            boolean hovered = HudLinkList.isLinkHovered(list, index, link);
            label.setForeground(hovered ? TEXT : ACCENT_BRIGHT);
            label.setFont(hovered ? LINK_HOVER_FONT : LINE_FONT);
        }
    }

    private static final Font NAME_FONT = hudFont(Font.BOLD, 1.0f, 0.02f);
    private static final Font ROLE_FONT = hudFont(Font.PLAIN, 0.82f, 0.04f);
    private static final Font LINE_FONT = hudFont(Font.PLAIN, 0.82f, 0.0f);
    private static final Font LINK_HOVER_FONT = LINE_FONT.deriveFont(Map.of(TextAttribute.UNDERLINE,
          TextAttribute.UNDERLINE_ON));
    private static final Font SKILL_FONT = hudFont(Font.BOLD, 0.74f, 0.1f);

    /** A row panel: the selection box and any marker on the left, two lines of text, and badges on the right. */
    private abstract static class Row extends JPanel {
        final HudCheckBox checkBox = new HudCheckBox("");
        final JLabel name = label(NAME_FONT, TEXT);
        final JLabel role = label(ROLE_FONT, TEXT_MUTED);
        /** A short status after the role: a unit's damage, or a person's hits and fatigue. */
        final JLabel status = label(ROLE_FONT, TEXT_MUTED);
        final JPanel secondLine = transparent();
        final JPanel badges = transparent();

        Row(boolean hasCheckBox) {
            super(new BorderLayout(scaleForGUI(10), 0));
            setOpaque(true);

            JPanel left = transparent();
            left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));
            if (hasCheckBox) {
                checkBox.setOpaque(false);
                left.add(checkBox);
            }
            addMarker(left);

            JPanel firstLine = transparent();
            firstLine.setLayout(new BoxLayout(firstLine, BoxLayout.X_AXIS));
            firstLine.add(name);
            firstLine.add(Box.createHorizontalStrut(scaleForGUI(6)));
            firstLine.add(role);
            firstLine.add(Box.createHorizontalStrut(scaleForGUI(10)));
            firstLine.add(status);
            firstLine.add(Box.createHorizontalGlue());
            secondLine.setLayout(new BoxLayout(secondLine, BoxLayout.X_AXIS));

            JPanel text = transparent();
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            firstLine.setAlignmentX(LEFT_ALIGNMENT);
            secondLine.setAlignmentX(LEFT_ALIGNMENT);
            text.add(Box.createVerticalGlue());
            text.add(firstLine);
            text.add(secondLine);
            text.add(Box.createVerticalGlue());

            badges.setLayout(new BoxLayout(badges, BoxLayout.X_AXIS));

            add(left, BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
            add(badges, BorderLayout.EAST);
        }

        void addMarker(JPanel left) {
            // rows without a marker add nothing
        }

        void paintState(boolean isSelected) {
            setBackground(isSelected ? SELECTED_SURFACE : SURFACE_DEEP);
            // A hairline under every row, and an accent bar on the left of a selected one
            setBorder(Hud.selectableRowBorder(isSelected, 0, 7, 10));
            checkBox.setSelected(isSelected);
        }

        static JPanel transparent() {
            JPanel panel = new JPanel();
            panel.setOpaque(false);
            return panel;
        }
    }

    // endregion Shared labels

    // region People

    /** A person row: their name and role, where they will serve, their abilities, and their experience level. */
    static final class PersonRow extends Row implements ListCellRenderer<PersonEntry> {
        private final AssignmentPlan plan;
        private final Predicate<Person> isSelected;
        /** {@code true} while the row is drawn on the Techs page, where it shows a tech's workload, not their seat. */
        private final BooleanSupplier isTechView;
        /** The unit whose gunnery and piloting skills the row shows, or {@code null} for the person's own role's. */
        private final Supplier<Unit> skillUnit;
        /** The Skills filter's group, whose best skill the row shows, or {@code null} for none. */
        private final Supplier<SkillGroup> skillGroup;
        /**
         * The group whose best skill the row shows in place of gunnery and piloting, such as scouting while the list
         * is ordered by it, or {@code null} to show gunnery and piloting.
         */
        private final Supplier<SkillGroup> primarySkillGroup;
        private final JLabel where = label(LINE_FONT, TEXT_MUTED);
        /** Hits and fatigue, on the second line beside where the person serves. */
        private final JLabel condition = label(LINE_FONT, TEXT_MUTED);
        /** The chassis the person is most familiar with, or the selected unit's; empty while familiarity is off. */
        private final JLabel familiarity = label(LINE_FONT, TEXT_MUTED);
        /** The selected unit's chassis, whose familiarity the row shows first, or {@code null} for none. */
        private final Supplier<String> familiarityChassis;
        /** The skill values that matter for the choice at hand, such as "3/4 · Scouting 5". */
        private final JLabel skills = label(LINE_FONT, TEXT);
        private final JLabel abilities = badge();
        private final JLabel skill = label(SKILL_FONT, TEXT);

        /**
         * @param skillUnit          the unit whose gunnery and piloting skills to show, or {@code null} for each
         *                           person's own combat role's
         * @param skillGroup         the group of skills to show each person's best of, or {@code null} for none
         * @param primarySkillGroup  the group of skills to show each person's best of in place of gunnery and
         *                           piloting, or {@code null} to show gunnery and piloting
         * @param familiarityChassis the selected unit's chassis, whose familiarity is shown first, or {@code null}
         *                           to show each person's best chassis
         */
        PersonRow(AssignmentPlan plan, Predicate<Person> isSelected, BooleanSupplier isTechView,
              Supplier<Unit> skillUnit, Supplier<SkillGroup> skillGroup, Supplier<SkillGroup> primarySkillGroup,
              Supplier<String> familiarityChassis) {
            // No tick box: one person is selected at a time, shown by the row's accent bar and lighter background
            super(false);
            this.plan = plan;
            this.isSelected = isSelected;
            this.isTechView = isTechView;
            this.skillUnit = skillUnit;
            this.skillGroup = skillGroup;
            this.primarySkillGroup = primarySkillGroup;
            this.familiarityChassis = familiarityChassis;
            secondLine.add(where);
            secondLine.add(Box.createHorizontalStrut(scaleForGUI(10)));
            secondLine.add(condition);
            secondLine.add(Box.createHorizontalStrut(scaleForGUI(10)));
            secondLine.add(familiarity);
            badges.add(skills);
            badges.add(Box.createHorizontalStrut(scaleForGUI(10)));
            badges.add(abilities);
            badges.add(Box.createHorizontalStrut(scaleForGUI(10)));
            skill.setHorizontalAlignment(JLabel.RIGHT);
            badges.add(skill);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends PersonEntry> list, PersonEntry entry,
              int index, boolean selectedInList, boolean cellHasFocus) {
            Person person = entry.person();
            paintState(isSelected.test(person));
            name.setText(person.getFullTitle());
            role.setText(roleLabel(person));
            status.setText("");
            List<String> parts = new ArrayList<>();
            if (entry.hits() > 0) {
                parts.add(getFormattedTextAt(RESOURCE_BUNDLE, "row.hits", entry.hits()));
            }
            if ((entry.fatigue() != null) && (entry.fatigue() > 0)) {
                parts.add(getFormattedTextAt(RESOURCE_BUNDLE, "row.fatigue", entry.fatigue()));
            }
            condition.setText(String.join("  |  ", parts));
            condition.setForeground((entry.hits() > 0) ? hitsColor(entry.hits()) :
                                          fatigueColor((entry.fatigue() == null) ? 0 : entry.fatigue()));

            Unit planned = plan.plannedUnitOf(person);
            StagedAssignment change = plan.changeFor(person);
            where.setToolTipText(null);
            if (isTechView.getAsBoolean() && person.isTech()) {
                // On the Techs page the time left is what decides who takes the next unit, so it is spelled out
                List<Unit> maintainedUnits = plan.plannedTechUnits(person);
                int used = plan.plannedTechMinutes(person);
                int available = plan.techMinutesAvailable(person);
                setLink(list, index, where, techLoadText(maintainedUnits, "row.techLoad.free",
                      Math.max(0, available - used), available), null);
                showMaintainedUnits(maintainedUnits);
                where.setForeground((used > available) ? DANGER : (used == available) ? AMBER : TEXT);
            } else if ((planned == null) && person.isTech()) {
                List<Unit> maintainedUnits = plan.plannedTechUnits(person);
                int used = plan.plannedTechMinutes(person);
                int available = plan.techMinutesAvailable(person);
                setLink(list, index, where, techLoadText(maintainedUnits, "row.techLoad", used, available), null);
                showMaintainedUnits(maintainedUnits);
                where.setForeground((used > available) ? DANGER : maintainedUnits.isEmpty() ? TEXT_MUTED : TEXT);
            } else if (planned == null) {
                setLink(list, index, where, getTextAt(RESOURCE_BUNDLE, "row.unassigned"), null);
            } else {
                String text = (change == null) ? planned.getName() :
                                    getFormattedTextAt(RESOURCE_BUNDLE, "row.staged", planned.getName());
                setLink(list, index, where, text, planned);
            }

            showSkills(entry);
            showFamiliarity(entry);

            int count = entry.abilities().size();
            abilities.setVisible(count > 0);
            if (count > 0) {
                abilities.setText(getFormattedTextAt(RESOURCE_BUNDLE, "row.abilities", count));
                setBadgeColor(abilities, ACCENT, BORDER_CYAN);
                abilities.setToolTipText(HudToolTip.html(getTextAt(RESOURCE_BUNDLE, "row.abilities.title"),
                      entry.abilities().stream().map(CrewAssignmentData.AbilityEntry::name)
                            .collect(Collectors.joining(", "))));
            } else {
                abilities.setToolTipText(null);
            }

            skill.setText(entry.skillLevel().toString().toUpperCase(Locale.ROOT));
            skill.setForeground(skillColor(entry.skillLevel()));
            return this;
        }

        /**
         * @param maintainedUnits the units the tech will maintain once the staged changes are applied
         * @param key             the resource key for a tech with any number of units but one; the key with
         *                        {@code .single} appended names a lone unit instead of counting it
         * @param minutes         the minutes used, or left, that the text reports
         * @param available       the tech's minutes available each day
         *
         * @return the tech's load, naming the unit when there is only one
         */
        private static String techLoadText(List<Unit> maintainedUnits, String key, int minutes, int available) {
            if (maintainedUnits.size() == 1) {
                return getFormattedTextAt(RESOURCE_BUNDLE, key + ".single", maintainedUnits.get(0).getName(),
                      minutes, available);
            }
            return getFormattedTextAt(RESOURCE_BUNDLE, key, maintainedUnits.size(), minutes, available);
        }

        /** Names every unit the tech maintains in the load line's tooltip, so they can be told apart from a count. */
        private void showMaintainedUnits(List<Unit> maintainedUnits) {
            if (maintainedUnits.isEmpty()) {
                return;
            }
            where.setToolTipText(HudToolTip.html(getTextAt(RESOURCE_BUNDLE, "row.techLoad.units.title"),
                  maintainedUnits.stream().map(Unit::getName).collect(Collectors.joining(", "))));
        }

        /**
         * Shows the skills that matter for the choice at hand: gunnery/piloting, for the selected unit or the person's
         * own combat role, as the Personnel tab's aggregate combat column writes them, or in their place the best
         * skill of the group the list is ordered by, such as scouting; then their best skill in the Skills filter's
         * group. The tooltip names each skill. On the Techs page only the filtered skill is shown.
         */
        private void showSkills(PersonEntry entry) {
            List<String> parts = new ArrayList<>();
            List<String> named = new ArrayList<>();
            SkillGroup primaryGroup = isTechView.getAsBoolean() ? null : primarySkillGroup.get();
            if (primaryGroup != null) {
                addBestInGroup(entry, primaryGroup, parts, named);
            } else if (!isTechView.getAsBoolean()) {
                List<String> combat = CrewAssignmentState.combatSkills(entry.person(), skillUnit.get());
                List<String> values = new ArrayList<>();
                for (String name : combat) {
                    SkillEntry held = entry.skills().get(name);
                    values.add((held == null) ? "-" : String.valueOf(held.value()));
                    if (held != null) {
                        named.add(held.name() + ' ' + held.value());
                    }
                }
                // Someone with none of the skills shows nothing, rather than a row of dashes
                if (!named.isEmpty()) {
                    parts.add(String.join("/", values));
                }
            }
            SkillGroup group = skillGroup.get();
            // The same group is shown once, even when the list is both filtered and ordered by it
            if ((group != null) && (group != primaryGroup)) {
                addBestInGroup(entry, group, parts, named);
            }
            skills.setVisible(!parts.isEmpty());
            skills.setText(String.join("  ·  ", parts));
            skills.setToolTipText(named.isEmpty() ? null :
                                        HudToolTip.html(getTextAt(RESOURCE_BUNDLE, "row.skills.title"),
                                              String.join(", ", named)));
        }

        /**
         * Adds the person's best skill in a group, such as "Scouting 5", and names the skill for the tooltip. Someone
         * with none of the group's skills adds nothing.
         */
        private static void addBestInGroup(PersonEntry entry, SkillGroup group, List<String> parts,
              List<String> named) {
            SkillEntry best = CrewAssignmentState.best(entry.skills(), group);
            if (best != null) {
                parts.add(getFormattedTextAt(RESOURCE_BUNDLE, "row.skillGroup",
                      getTextAt(RESOURCE_BUNDLE, "SkillGroup." + group.name()), best.value()));
                named.add(best.name() + ' ' + best.value());
            }
        }

        /**
         * Names the chassis the person knows best, such as "Familiar: Orion 200 (+1 more)". With a unit selected, its
         * chassis is named instead, in green, if the person has any familiarity with it. The tooltip lists the few
         * chassis the person knows best, ending in an ellipsis when there are more, as a person can know any number.
         */
        private void showFamiliarity(PersonEntry entry) {
            FamiliarityEntry known = entry.familiarity();
            familiarity.setVisible(known.count() > 0);
            if (known.count() == 0) {
                familiarity.setText("");
                familiarity.setToolTipText(null);
                return;
            }
            String selected = familiarityChassis.get();
            int selectedScore = (selected == null) ? 0 : entry.person().getChassisFamiliarity(selected);
            boolean showsSelected = selectedScore > 0;
            String chassis = showsSelected ? selected : known.top().get(0).getKey();
            int score = showsSelected ? selectedScore : known.top().get(0).getValue();
            int others = known.count() - 1;
            familiarity.setText((others == 0) ?
                                      getFormattedTextAt(RESOURCE_BUNDLE, "row.familiarity", chassis, score) :
                                      getFormattedTextAt(RESOURCE_BUNDLE, "row.familiarity.more", chassis, score,
                                            others));
            familiarity.setForeground(showsSelected ? READY : TEXT);

            // Such as "Orion 200, Marauder 120, Rifleman 85...", the trailing ellipsis marking chassis left unlisted
            String listed = known.top().stream()
                                  .map(chassisEntry -> chassisEntry.getKey() + ' ' + chassisEntry.getValue())
                                  .collect(Collectors.joining(", "));
            if (known.count() > known.top().size()) {
                listed += "...";
            }
            familiarity.setToolTipText(wordWrap(listed));
        }
    }

    // endregion People

    // region Review

    /** A staged change: who, from where to where, and anything that would stop it being applied. */
    static final class ReviewRow extends Row implements ListCellRenderer<ReviewItem> {
        private final AssignmentPlan plan;
        private final JLabel from = label(LINE_FONT, ACCENT_BRIGHT);
        private final JLabel arrow = label(LINE_FONT, TEXT_FAINT);
        private final JLabel to = label(LINE_FONT, ACCENT_BRIGHT);
        private final JLabel seat = label(LINE_FONT, TEXT_MUTED);
        private final JLabel kind = badge();
        private final JLabel problem = label(LINE_FONT, DANGER);
        private final JLabel remove = label(LINE_FONT, ACCENT_BRIGHT);

        ReviewRow(AssignmentPlan plan) {
            super(false);
            this.plan = plan;
            arrow.setText("  →  ");
            secondLine.add(from);
            secondLine.add(arrow);
            secondLine.add(to);
            secondLine.add(seat);
            badges.add(problem);
            badges.add(Box.createHorizontalStrut(scaleForGUI(10)));
            badges.add(kind);
            badges.add(Box.createHorizontalStrut(scaleForGUI(12)));
            badges.add(remove);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends ReviewItem> list, ReviewItem item, int index,
              boolean selectedInList, boolean cellHasFocus) {
            paintState(false);
            status.setText("");
            Reason reason;
            switch (item) {
                case CrewItem crewItem -> reason = showCrew(list, index, crewItem.change());
                case TechItem techItem -> reason = showTech(list, index, techItem.change());
                case TempCrewItem tempItem -> reason = showTempCrew(list, index, tempItem.change());
            }
            problem.setText((reason == null) ? "" : reasonText(reason));
            setLink(list, index, remove, getTextAt(RESOURCE_BUNDLE, "row.remove"), new RemoveLink(item));
            return this;
        }

        private Reason showCrew(JList<?> list, int index, StagedAssignment change) {
            Person person = change.person();
            showPersonName(list, index, person);
            if (change.fromUnit() == null) {
                setLink(list, index, from, getTextAt(RESOURCE_BUNDLE, "row.unassigned"), null);
            } else {
                setLink(list, index, from, change.fromUnit().getName(), change.fromUnit());
            }
            if (change.isRemoval()) {
                setLink(list, index, to, getTextAt(RESOURCE_BUNDLE, "row.unassigned"), null);
                seat.setText("");
                showKind("row.kind.unassign", AMBER);
            } else {
                setLink(list, index, to, change.toUnit().getName(), change.toUnit());
                seat.setText("  ·  " + seatLabel(change.toUnit(), change.toSeat()));
                showKind(change.isReassignment() ? "row.reassign" : null, AMBER);
            }
            return plan.problemWith(change);
        }

        private Reason showTech(JList<?> list, int index, StagedTech change) {
            Unit unit = change.unit();
            setLink(list, index, name, unit.getName(), unit);
            name.setFont(HudLinkList.isLinkHovered(list, index, unit) ? NAME_FONT.deriveFont(Map.of(
                  TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON)) : NAME_FONT);
            role.setText(getTextAt(RESOURCE_BUNDLE, "row.techChange"));
            showTechName(list, index, from, change.fromTech());
            showTechName(list, index, to, change.toTech());
            seat.setText("");
            showKind("row.kind.tech", ACCENT);
            return plan.problemWith(change);
        }

        private Reason showTempCrew(JList<?> list, int index, StagedTempCrew change) {
            Unit unit = change.unit();
            setLink(list, index, name, unit.getName(), unit);
            name.setFont(HudLinkList.isLinkHovered(list, index, unit) ? NAME_FONT.deriveFont(Map.of(
                  TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON)) : NAME_FONT);
            role.setText(getTextAt(RESOURCE_BUNDLE, "row.tempCrewChange"));
            int before = change.before().values().stream().mapToInt(Integer::intValue).sum();
            int after = change.after().values().stream().mapToInt(Integer::intValue).sum();
            setLink(list, index, from, getFormattedTextAt(RESOURCE_BUNDLE, "row.tempCrewCount", before), null);
            int hired = change.totalHired();
            setLink(list, index, to, (hired > 0) ?
                                           getFormattedTextAt(RESOURCE_BUNDLE, "row.tempCrewCountHired", after, hired) :
                                           getFormattedTextAt(RESOURCE_BUNDLE, "row.tempCrewCount", after), null);
            seat.setText("");
            showKind("row.kind.tempCrew", ACCENT);
            return plan.problemWith(change);
        }

        private void showPersonName(JList<?> list, int index, Person person) {
            setLink(list, index, name, person.getFullTitle(), person);
            name.setFont(HudLinkList.isLinkHovered(list, index, person) ? NAME_FONT.deriveFont(Map.of(
                  TextAttribute.UNDERLINE, TextAttribute.UNDERLINE_ON)) : NAME_FONT);
            role.setText(roleLabel(person));
        }

        private void showTechName(JList<?> list, int index, JLabel label, Person tech) {
            if (tech == null) {
                setLink(list, index, label, getTextAt(RESOURCE_BUNDLE, "row.noTechName"), null);
            } else {
                setLink(list, index, label,
                      getFormattedTextAt(RESOURCE_BUNDLE, "row.techName", tech.getFullTitle(), roleLabel(tech)), tech);
            }
        }

        private void showKind(String key, Color color) {
            kind.setVisible(key != null);
            if (key != null) {
                kind.setText(getTextAt(RESOURCE_BUNDLE, key).toUpperCase(Locale.ROOT));
                setBadgeColor(kind, color, color.darker());
            }
        }
    }

    // endregion Review
}
