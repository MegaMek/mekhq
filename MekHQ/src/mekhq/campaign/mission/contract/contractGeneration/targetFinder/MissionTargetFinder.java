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
package mekhq.campaign.mission.contract.contractGeneration.targetFinder;

import static mekhq.campaign.universe.Faction.ABANDONED_FACTION_CODE;
import static mekhq.campaign.universe.Faction.BANDIT_CASTE_FACTION_CODE;
import static mekhq.campaign.universe.Faction.INDEPENDENT_FACTION_CODE;
import static mekhq.campaign.universe.Faction.MERCENARY_FACTION_CODE;
import static mekhq.campaign.universe.Faction.PIRATE_FACTION_CODE;
import static mekhq.campaign.universe.Faction.REPUBLIC_OF_THE_SPHERE_FACTION_CODE;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import jakarta.annotation.Nullable;
import mekhq.campaign.location.ILocation;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.FactionBorderTracker;
import mekhq.campaign.universe.FactionBorders;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.RandomFactionGenerator;
import mekhq.campaign.universe.factionHints.FactionHints;

/**
 * Finds potential mission-target planets for a given attacker/defender pair, generally on their shared border, with
 * dedicated tiers for factions whose territory doesn't work like a normal nation's (pirates, ComStar, rebels) and
 * optional contract-type-driven preferences ({@link MissionLocationProfile}) for contracts that don't happen at the
 * front. Used by {@link RandomFactionGenerator#getMissionTargetList(Faction, Faction, ILocation)}.
 */
public class MissionTargetFinder {
    private final FactionBorderTracker borderTracker;
    private final FactionHints factionHints;
    private final PirateMissionTargetFinder pirateFinder;
    private final ComStarMissionTargetFinder comStarFinder;

    /**
     * Creates a mission-target finder backed by the given border tracker and faction hints, wiring up the specialized
     * pirate and ComStar finders.
     *
     * @param borderTracker the tracker providing faction border regions
     * @param factionHints  the faction relationship hints used to evaluate diplomatic stance
     */
    public MissionTargetFinder(FactionBorderTracker borderTracker, FactionHints factionHints) {
        this.borderTracker = borderTracker;
        this.factionHints = factionHints;
        this.pirateFinder = new PirateMissionTargetFinder(borderTracker);
        this.comStarFinder = new ComStarMissionTargetFinder(borderTracker);
    }

    /**
     * Builds a list of potential mission-target planets near {@code location}, generally on the shared border between
     * attacker and defender (see {@link #resolveTerritorialHost}, {@link #isSpecialAttacker}, and the closest-system
     * fallback for the special cases). Pirates favor border worlds over the interior on either side of a conflict (see
     * {@link PirateMissionTargetFinder}). A ComStar defender is targeted by HPG network presence instead of borders
     * (see {@link ComStarMissionTargetFinder}).
     * <p>Outside of those special cases, every returned system is one the defender actually owns: a mission is a raid
     * on (or defense of) a specific enemy world, never a neighbor's or the attacker's own territory.</p>
     * <p>Computed fresh around {@code location} on every call rather than from the tracker's single cached region, so
     * campaigns with multiple simultaneous locations get a target scoped to whichever force needs it.</p>
     *
     * @param attacker    the attacking faction
     * @param defender    the defending faction
     * @param location    the location to center the search on
     * @param currentDate the date to check faction control and diplomatic relations against
     *
     * @return a list of potential mission targets
     */
    public List<PlanetarySystem> find(Faction attacker, Faction defender, ILocation location, LocalDate currentDate) {
        return find(attacker, defender, location, currentDate, MissionLocationProfile.DEFAULT);
    }

    /**
     * As {@link #find(Faction, Faction, ILocation, LocalDate)}, but with a contract-type-driven
     * {@link MissionLocationProfile} layered on top of the default search: the profile's preferred tier is tried after
     * the faction-specific routing (pirates, ComStar, landless attackers, rebels) but before the default shared-border
     * chain, which remains the fallback whenever the preferred tier finds nothing.
     *
     * @param attacker    the attacking faction
     * @param defender    the defending faction
     * @param location    the location to center the search on
     * @param currentDate the date to check faction control and diplomatic relations against
     * @param profile     the location profile for the contract's type
     *
     * @return a list of potential mission targets
     */
    public List<PlanetarySystem> find(Faction attacker, Faction defender, ILocation location, LocalDate currentDate,
          MissionLocationProfile profile) {
        double radius = borderTracker.getRadius();
        attacker = resolveTerritorialHost(attacker, currentDate, false);
        defender = resolveTerritorialHost(defender, currentDate, true);
        if (attacker == null || defender == null) {
            return Collections.emptyList();
        }

        // A pirate defender is more likely holed up in lawless space near the frontier than on a system some real
        // faction officially claims. Pirates hold no real territory, so unlike a normal defender, there's no
        // "guaranteed valid, just far away" pirate target for the closest-system fallback further below to reach for
        // (that fallback searches the whole map for the defender's side, which is only sound for a real faction
        // that's a genuine, distant war partner) - if none of the pirate-specific tiers found a plausible hideout
        // within the search radius, there simply isn't a valid one, so we return here unconditionally rather than
        // falling through to logic that could land on some incidental, far-flung world a pirate band happens to
        // have once held.
        String defenderShortName = defender.getShortName();
        if (defenderShortName.equals(PIRATE_FACTION_CODE) || defenderShortName.equals(BANDIT_CASTE_FACTION_CODE)) {
            return pirateFinder.findDefenderTargets(attacker, defender, location, radius, currentDate);
        }

        String attackerShortName = attacker.getShortName();
        if (attackerShortName.equals(PIRATE_FACTION_CODE) || attackerShortName.equals(BANDIT_CASTE_FACTION_CODE)) {
            List<PlanetarySystem> targets = pirateFinder.findAttackerTargets(attacker, defender, location, radius);
            if (!targets.isEmpty()) {
                return targets;
            }
        }

        // ComStar's HPG network matters more than its (minimal) sovereign territory: only its own systems and
        // A/B-rated HPG stations anywhere are valid targets, regardless of borders.
        if (defender.isComStar()) {
            return comStarFinder.findValidSystems(defender, location, radius, currentDate);
        }

        // Certain attackers (pirates, mercenaries, ComStar/WoB) can strike anywhere the defender holds.
        if (isSpecialAttacker(attacker)) {
            FactionBorders borders = borderTracker.getBorders(defender, location, radius);
            return systemsOf(borders, currentDate);
        }

        // A rebel uprising happens somewhere within the attacking government's own territory, not on a border. The
        // rebel faction itself owns no systems, so this must search the attacker's side, not the defender's -
        // findProfileTargets' INTERIOR_POPULATED tier searches the defender and would always come up empty here.
        if (defender.isRebel()) {
            FactionBorders borders = borderTracker.getBorders(attacker, location, radius);
            return systemsOf(borders, currentDate);
        }

        // The contract type's preferred geography, when it has one (rear areas for training, deep strikes for
        // raids, occupied territory for guerrillas...). A preference only: an empty result falls through to the
        // default chain below rather than failing contract generation.
        List<PlanetarySystem> profileTargets = profile.findTargets(this, attacker, defender, location, radius,
              currentDate);
        if (!profileTargets.isEmpty()) {
            return profileTargets;
        }

        List<PlanetarySystem> borderTargets = findSharedBorderTargets(attacker, defender, location, radius,
              currentDate);
        if (!borderTargets.isEmpty()) {
            return borderTargets;
        }

        // Last resort: neither a direct border nor a contained-faction proxy border exists. Target whichever of
        // the defender's systems is physically closest to any of the attacker's, rather than giving up entirely.
        PlanetarySystem closestSystem = findClosestDefenderSystem(attacker, defender, location, radius);
        if (closestSystem == null) {
            return Collections.emptyList();
        }
        return List.of(closestSystem);
    }

    /**
     * Finds the defender's systems on a genuine shared border with the attacker: the direct border between the two
     * first and, when none exists, the border of whichever regional faction hosts the attacker as a "contained"
     * opponent of the defender, as a proxy for the attacker's otherwise poorly-defined local presence. Either way the
     * result is always defender-owned, since {@code getBorderSystems(self, other)} returns OTHER's systems near SELF.
     */
    public List<PlanetarySystem> findSharedBorderTargets(Faction attacker, Faction defender, ILocation location,
          double radius, LocalDate currentDate) {
        Set<PlanetarySystem> planetSet = new HashSet<>(borderTracker.getBorderSystems(attacker, defender, location,
              radius));

        if (planetSet.isEmpty()) {
            for (Faction regionalFaction : borderTracker.getFactionsInRegion(location, radius)) {
                for (Faction hintFaction : factionHints.getContainedFactions(regionalFaction, currentDate)) {
                    if (hintFaction.equals(attacker) &&
                              factionHints.isContainedFactionOpponent(regionalFaction, hintFaction, defender,
                                    currentDate)) {
                        planetSet.addAll(borderTracker.getBorderSystems(regionalFaction, defender, location, radius));
                    }
                }
            }
        }

        return new ArrayList<>(planetSet);
    }

    /**
     * Multiplier applied to the standard border size for {@link MissionLocationProfile#DEEP_RAID} contracts:
     * hit-and-run strikes can reach roughly twice as deep past the front line as a conventional border extends.
     */
    private static final double DEEP_RAID_BORDER_MULTIPLIER = 2.0;

    /**
     * Finds the defender's systems in range that are <em>not</em> on the shared border with the attacker: training
     * cadres and standing retainers are stationed in the safe rear, not on a contested front-line world. Empty when
     * everything the defender holds in range is border (fall back to the default chain, i.e. accept the front).
     *
     * <p>When the attacker is the defender itself (a cadre duty, whose opposition is the employer's own trainees)
     * there is no single front to stay away from, so the rear is taken to be away from every foreign border instead
     * (see {@link #removeForeignBorderSystems}).</p>
     */
    public List<PlanetarySystem> findRearAreaTargets(Faction attacker, Faction defender, ILocation location,
          double radius, LocalDate date) {
        Set<PlanetarySystem> interior = new HashSet<>(findAllDefenderTargets(defender, location, radius, date));
        if (attacker.equals(defender)) {
            removeForeignBorderSystems(interior, defender, location, radius, date);
        } else {
            borderTracker.getBorderSystems(attacker, defender, location, radius).forEach(interior::remove);
        }
        return new ArrayList<>(interior);
    }

    /**
     * Removes from {@code interior} every one of the defender's systems that lies on its border with a foreign power
     * in range. Allies of the defender, and territory that belongs to no power (independent or abandoned worlds), pose
     * no threat and so don't count as a front.
     *
     * @param interior the defender's candidate systems, pruned in place
     * @param defender the faction whose rear area is wanted
     * @param location the location to center the search on
     * @param radius   the search radius in light years
     * @param date     the date to check alliances against
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void removeForeignBorderSystems(Set<PlanetarySystem> interior, Faction defender, ILocation location,
          double radius, LocalDate date) {
        for (Faction neighbor : borderTracker.getFactionsInRegion(location, radius)) {
            if (isNonThreateningNeighbor(neighbor, defender, date)) {
                continue;
            }
            borderTracker.getBorderSystems(neighbor, defender, location, radius).forEach(interior::remove);
        }
    }

    /**
     * @return {@code true} if {@code neighbor} is no threat to {@code defender}'s rear: the defender itself, one of its
     *       allies, or territory that belongs to no power (independent or abandoned worlds)
     */
    private boolean isNonThreateningNeighbor(Faction neighbor, Faction defender, LocalDate date) {
        String neighborCode = neighbor.getShortName();
        return neighbor.equals(defender)
                     || INDEPENDENT_FACTION_CODE.equals(neighborCode)
                     || ABANDONED_FACTION_CODE.equals(neighborCode)
                     || factionHints.isAlliedWith(defender, neighbor, date);
    }

    /**
     * Finds every system the defender holds in range, border or not: riots and internal-security work can flare up
     * anywhere in the defender's space, with no particular relationship to the enemy's border.
     */
    public List<PlanetarySystem> findAllDefenderTargets(Faction defender, ILocation location, double radius,
          LocalDate date) {
        return systemsOf(borderTracker.getBorders(defender, location, radius), date);
    }

    /**
     * Finds the defender's systems in range within a widened border reaching roughly twice as deep as a conventional
     * front line (see {@link #deepRaidBorderSize}): a hit-and-run strike can punch past the immediate border into the
     * defender's near interior.
     */
    public List<PlanetarySystem> findDeepRaidTargets(Faction attacker, Faction defender, ILocation location,
          double radius) {
        return borderTracker.getBorderSystems(attacker, defender, location, radius,
              deepRaidBorderSize(attacker, defender));
    }

    /**
     * @return the widened border size for a deep raid between the two factions: the standard shared-border size times
     *       {@link #DEEP_RAID_BORDER_MULTIPLIER}
     */
    private double deepRaidBorderSize(Faction attacker, Faction defender) {
        return Math.max(borderTracker.getBorderSize(attacker), borderTracker.getBorderSize(defender)) *
                     DEEP_RAID_BORDER_MULTIPLIER;
    }

    /**
     * Finds targets for a guerrilla campaign behind enemy lines. Preferred tier: defender-held systems in range that
     * the attacker held {@value MissionLocationProfile#OCCUPIED_TERRITORY_LOOK_BACK_YEARS} years ago &mdash; recently
     * conquered worlds whose population plausibly still sympathizes with the attacker. Second tier: any defender system
     * in range away from the shared border, since a guerrilla campaign on the contested front is just the regular war.
     * Empty only when the defender holds nothing in range beyond the border itself.
     */
    public List<PlanetarySystem> findOccupiedTerritoryTargets(Faction attacker, Faction defender, ILocation location,
          double radius, LocalDate date) {
        List<PlanetarySystem> defenderSystems = findAllDefenderTargets(defender, location, radius, date);
        if (defenderSystems.isEmpty()) {
            return defenderSystems;
        }

        LocalDate beforeConquest = date.minusYears(MissionLocationProfile.OCCUPIED_TERRITORY_LOOK_BACK_YEARS);
        List<PlanetarySystem> recentlyConquered = new ArrayList<>();
        for (PlanetarySystem system : defenderSystems) {
            if (system.getFactionSet(beforeConquest).contains(attacker)) {
                recentlyConquered.add(system);
            }
        }
        if (!recentlyConquered.isEmpty()) {
            return recentlyConquered;
        }

        Set<PlanetarySystem> deepSystems = new HashSet<>(defenderSystems);
        borderTracker.getBorderSystems(attacker, defender, location, radius).forEach(deepSystems::remove);
        return new ArrayList<>(deepSystems);
    }

    /**
     * Finds the system controlled by the defender that is physically closest to any system controlled by the attacker.
     * Used as the final fallback in {@link #find} when neither a direct border nor a contained-faction proxy border
     * could be found.
     * <p>The defender's search is unrestricted (whole map) rather than limited to {@code radius}: a defender can end
     * up here specifically because it was guaranteed a valid target regardless of local presence (e.g. a faction at war
     * with the attacker, per {@code RandomFactionGenerator#buildEnemyMap}), so it may have no systems anywhere near
     * {@code location} at all. Without this, such a match would find no target and fail contract generation entirely.
     * The attacker's search stays scoped to {@code radius}, since the mission should still originate from somewhere
     * near the force generating it.</p>
     *
     * @param attacker the attacking faction
     * @param defender the defending faction
     * @param location the location to center the search on
     * @param radius   the search radius in light years from {@code location}'s current system, applied to the attacker
     *                 only
     *
     * @return the closest defender-controlled system, or {@code null} if either faction controls no systems in range
     */
    private @Nullable PlanetarySystem findClosestDefenderSystem(Faction attacker, Faction defender,
          ILocation location, double radius) {
        FactionBorders attackerBorders = borderTracker.getBorders(attacker, location, radius);
        FactionBorders defenderBorders = borderTracker.getBorders(defender, location, -1);
        if (attackerBorders == null || defenderBorders == null) {
            return null;
        }

        PlanetarySystem closestSystem = null;
        double closestDistance = Double.MAX_VALUE;
        for (PlanetarySystem defenderSystem : defenderBorders.getSystems()) {
            for (PlanetarySystem attackerSystem : attackerBorders.getSystems()) {
                double distance = defenderSystem.getDistanceTo(attackerSystem);
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closestSystem = defenderSystem;
                }
            }
        }
        return closestSystem;
    }

    /**
     * @param faction the faction to check
     *
     * @return {@code true} if the faction is inherently landless: pirates, mercenaries, and ComStar/WoB don't hold
     *       fixed territory of their own
     */
    private static boolean isSpecialAttacker(Faction faction) {
        return faction.isPirate() || faction.isMercenary() || faction.isComStarOrWoB();
    }

    /**
     * Resolves a faction with no directly-controlled systems in the search region to its contained-faction host, if one
     * is configured, so mission targeting has something with real territory to work with. Pirates, ComStar/WoB, and
     * rebels are never contained by anyone, so this is a no-op for them regardless of role; {@link #find} handles their
     * lack of territory separately. Mercenaries are landless the same way when resolved as the
     * <em>attacker</em> (so the "can strike anywhere the defender holds" routing in {@link #find} still recognizes
     * them), but as the <em>defender</em> they're instead treated as contained within every faction that hires
     * mercenaries (see {@link #findTerritorialHost}) &mdash; otherwise every mercenary-defender contract would converge
     * on the handful of systems the data happens to tag as directly MERC-controlled.
     * <p>The host redirect takes precedence over the faction's own <em>remote</em> holdings: a contained faction can
     * hold a few titular worlds far from the campaign (e.g. the Star League's far-periphery administrative systems)
     * that would otherwise pass a controls-anything check and leave it with no usable territory anywhere near the
     * search area. Only a faction with no host at all falls back on its remote territory, which the whole-map
     * closest-system fallback in {@link #find} can still reach (e.g. a distant war partner guaranteed valid by
     * {@code RandomFactionGenerator#buildEnemyMap} regardless of local presence).</p>
     *
     * @param faction    the faction to resolve
     * @param date       the date to check faction control and the contained-faction relationship against
     * @param isDefender {@code true} if {@code faction} is being resolved as the defender, {@code false} for the
     *                   attacker
     *
     * @return the resolved faction (a host with territory if one was found and needed, otherwise the faction
     *       unchanged), or {@code null} if the faction has no systems anywhere and no territorial host
     */
    private @Nullable Faction resolveTerritorialHost(Faction faction, LocalDate date, boolean isDefender) {
        boolean isLandlessWithNoHostNeeded = isSpecialAttacker(faction) &&
                                                   !(isDefender && isMercenaryFaction(faction));
        if (borderTracker.getFactionsInRegion().contains(faction) ||
                  isLandlessWithNoHostNeeded ||
                  faction.isRebel()) {
            return faction;
        }

        Faction territorialHost = findTerritorialHost(faction, date);
        if (territorialHost != null) {
            return territorialHost;
        }

        return borderTracker.controlsAnySystem(faction, date) ? faction : null;
    }

    /**
     * @param faction the faction to check
     *
     * @return {@code true} if the faction is the mercenary faction specifically (not merely
     *       {@link Faction#isMercenary()}, which also covers non-combatant bodies like the Mercenary Review Board)
     */
    private static boolean isMercenaryFaction(Faction faction) {
        return faction.getShortName().equals(MERCENARY_FACTION_CODE);
    }

    /**
     * Picks the host whose territory should stand in for the given faction's: a host with systems in the search region
     * first, then any host with systems at all. A host can itself be landless at the time (the occupied Terran Hegemony
     * during the Amaris Civil War, while still nominally hosting the Star League), so hosting alone is not enough
     * &mdash; the chosen host must actually hold territory.
     * <p>For the mercenary faction, "host" means any faction that hires mercenaries on the given date (see
     * {@link Faction#isUsesMercenaries(int)}) rather than a {@code factionHints}-defined contained-faction
     * relationship: mercenaries don't have one fixed employer the way the Star League has one set of member states,
     * they work for whoever's hiring nearby.</p>
     *
     * @param faction the faction to find a host for
     * @param date    the date to check faction control and the contained-faction/mercenary-usage relationship against
     *
     * @return the best territorial host, or {@code null} if the faction has no host with any territory
     */
    private @Nullable Faction findTerritorialHost(Faction faction, LocalDate date) {
        List<Faction> hosts = isMercenaryFaction(faction) ?
                                    factionsUsingMercenaries(faction, date) :
                                    factionHints.getContainedFactionHosts(faction, date);
        for (Faction host : hosts) {
            if (borderTracker.getFactionsInRegion().contains(host)) {
                return host;
            }
        }
        for (Faction host : hosts) {
            if (borderTracker.controlsAnySystem(host, date)) {
                return host;
            }
        }
        return null;
    }

    /**
     * @param mercenaryFaction the mercenary faction itself, excluded from its own host list
     * @param date             the date to check faction eligibility and mercenary usage against
     *
     * @return every real, currently valid faction (other than {@code mercenaryFaction}) that hires mercenaries on the
     *       given date
     */
    private static List<Faction> factionsUsingMercenaries(Faction mercenaryFaction, LocalDate date) {
        int year = date.getYear();
        List<Faction> hosts = new ArrayList<>();
        for (Faction candidate : Factions.getInstance().getFactions()) {
            if (!candidate.equals(mercenaryFaction) &&
                      !FactionHints.isEmptyFaction(candidate) &&
                      candidate.validIn(date) &&
                      candidate.isUsesMercenaries(year)) {
                hosts.add(candidate);
            }
        }
        return hosts;
    }

    /**
     * @param borders     a faction's borders, or {@code null} if it controls no systems in the region
     * @param currentDate the current campaign {@link LocalDate}
     *
     * @return the border's systems as a list, or an empty list if {@code borders} is {@code null}
     */
    private static List<PlanetarySystem> systemsOf(@Nullable FactionBorders borders, final LocalDate currentDate) {
        List<PlanetarySystem> systems = borders == null ?
                                              new ArrayList<>() :
                                              new ArrayList<>(borders.getSystems());

        Faction republicOfTheSphere = Factions.getInstance().getFaction(REPUBLIC_OF_THE_SPHERE_FACTION_CODE);

        // Terra's own Fortress Republic window (start to TERRA_ONLY_END) fully contains the narrower "core" window
        // every other Republic system uses (start to END), so it alone determines whether this filtering applies
        // at all - see Faction#isDuringFortressRepublic.
        if (!Faction.isDuringFortressRepublic(REPUBLIC_OF_THE_SPHERE_FACTION_CODE, currentDate, "Terra")) {
            return systems;
        }

        List<PlanetarySystem> filteredSystems = new ArrayList<>();
        for (PlanetarySystem system : systems) {
            Set<Faction> factionSet = system.getFactionSet(currentDate);
            boolean isRepublicOwned = factionSet.contains(republicOfTheSphere);
            boolean isContested = factionSet.size() > 1;

            if (!isRepublicOwned || isContested) {
                filteredSystems.add(system);
                continue;
            }

            if (!Faction.isDuringFortressRepublic(REPUBLIC_OF_THE_SPHERE_FACTION_CODE, currentDate,
                  system.getId())) {
                filteredSystems.add(system);
            }
        }

        return filteredSystems;
    }
}
