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
package mekhq.campaign;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import megamek.common.units.Aero;
import megamek.common.units.EjectedCrew;
import megamek.common.units.Entity;
import megamek.common.units.Jumpship;
import megamek.common.units.SmallCraft;
import mekhq.campaign.ResolveScenarioTracker.PersonStatus;
import mekhq.campaign.ResolveScenarioTracker.UnitStatus;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.unit.Unit;

/** Tracks reversible GM rulings and their personnel outcomes for one scenario. */
public final class WindResolution {
    private final ResolveScenarioTracker tracker;
    private final Map<UUID, WindRemoval> windRemovals = new LinkedHashMap<>();
    private final Map<UUID, WindCrew> windCrews = new LinkedHashMap<>();

    WindResolution(ResolveScenarioTracker tracker) {
        this.tracker = tracker;
    }

    /** A unit prohibited by shifting winds (TO:AR p. 55), not a confirmed combat kill. */
    public static final class WindRemoval {
        private final Entity entity;
        private final boolean friendly;

        private WindRemoval(Entity entity, boolean friendly) {
            this.entity = entity;
            this.friendly = friendly;
        }

        public Entity getEntity() {
            return entity;
        }

        public boolean isFriendly() {
            return friendly;
        }
    }

    /** A ship and its escape craft can have separate rulings but share one set of personnel. */
    private static final class WindCrew {
        private final Unit unit;
        private final List<WindRemoval> rulings;
        private final Map<List<Boolean>, WindCrewResult> results = new HashMap<>();

        private WindCrew(Unit unit, List<WindRemoval> rulings) {
            this.unit = unit;
            this.rulings = rulings;
        }

        private List<Boolean> currentOutcome() {
            return rulings.stream().map(ruling -> ruling.entity.isDestroyed()).toList();
        }
    }

    static final class WindCrewResult {
        final Map<UUID, PersonStatus> personnel = new HashMap<>();
        final Map<PersonnelRole, Integer> tempLosses = new EnumMap<>(PersonnelRole.class);
    }

    Collection<WindRemoval> getWindRemovals() {
        return Collections.unmodifiableCollection(windRemovals.values());
    }

    /** Surviving units clear their battle flags but still belong to the GM's wind ruling. */
    boolean isWindRemoval(UUID unitId) {
        return windRemovals.containsKey(unitId);
    }

    boolean register(Entity entity, boolean friendly) {
        UUID id = UUID.fromString(entity.getExternalIdAsString());
        if (windRemovals.putIfAbsent(id, new WindRemoval(entity, friendly)) != null) {
            return false;
        }
        // The MUL section establishes the default even when the individual entity has no destruction flags.
        entity.setDestroyed(true);
        entity.setSalvage(false);
        return true;
    }

    boolean resolveCrew(Unit unit) {
        List<WindRemoval> rulings = getCrewRulings(unit);
        if (rulings.isEmpty()) {
            return false;
        }
        WindCrew crew = windCrews.computeIfAbsent(unit.getId(), id -> new WindCrew(unit, rulings));
        resolveWindCrew(crew);
        return true;
    }

    /** Changes only this wind ruling. Revisiting an outcome must not reroll casualties or debit the crew pool. */
    void setWindSurvival(WindRemoval removal, boolean survived) {
        Entity entity = removal.entity;
        UUID id = UUID.fromString(entity.getExternalIdAsString());
        if (windRemovals.get(id) != removal) {
            throw new IllegalArgumentException("Not a wind removal in this scenario");
        }
        boolean destroyed = !survived;
        if (entity.isDestroyed() == destroyed) {
            return;
        }
        entity.setDestroyed(destroyed);
        entity.setDoomed(false);
        if (survived) {
            entity.clearBattleOutcome();
        } else {
            entity.setSalvage(false);
            entity.setRemovedByWind(true);
        }
        UnitStatus status = tracker.unitsStatus.get(id);
        if (status != null) {
            status.setTotalLoss(destroyed);
        }
        for (WindCrew crew : windCrews.values()) {
            if (crew.rulings.contains(removal)) {
                resolveWindCrew(crew);
            }
        }
    }

    private void resolveWindCrew(WindCrew crew) {
        WindCrewResult result = crew.results.computeIfAbsent(crew.currentOutcome(), outcome -> {
            WindCrewResult projection = new WindCrewResult();
            tracker.checkFriendlyPersonnel(List.of(crew.unit), projection);
            return projection;
        });
        tracker.peopleStatus.putAll(result.personnel);
    }

    private List<WindRemoval> getCrewRulings(Unit unit) {
        if (windRemovals.isEmpty()) {
            return List.of();
        }
        UnitStatus status = tracker.unitsStatus.get(unit.getId());
        Entity entity = status == null ? null : status.getEntity();
        List<WindRemoval> rulings = new ArrayList<>();
        WindRemoval removal = windRemovals.get(unit.getId());
        if (entity instanceof SmallCraft || entity instanceof Jumpship) {
            Aero ship = (Aero) entity;
            if (ship.getCrew().isEjected() || ship.isEjecting()) {
                for (String id : ship.getEscapeCraft()) {
                    WindRemoval craft = windRemovals.get(UUID.fromString(id));
                    if (craft != null) {
                        rulings.add(craft);
                    }
                }
            }
        } else if (entity != null && entity.getCrew() != null && entity.getCrew().isEjected()) {
            // An abandoned vehicle and its crew (possibly still inside a pod) have independent outcomes.
            String crewId = entity.getCrew().getExternalIdAsString();
            EjectedCrew escapees = "-1".equals(crewId) ? null : tracker.ejections.get(UUID.fromString(crewId));
            removal = escapees == null ? null : windRemovals.get(UUID.fromString(escapees.getExternalIdAsString()));
        }
        if (removal != null) {
            rulings.add(removal);
        }
        return rulings;
    }

    void applyWindCrewLosses() {
        for (WindCrew crew : windCrews.values()) {
            tracker.applyWindCrewLosses(crew.unit, crew.results.get(crew.currentOutcome()));
        }
    }
}
