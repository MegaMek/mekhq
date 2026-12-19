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
package mekhq.campaign.location;

import static mekhq.campaign.enums.DailyReportType.TECHNICAL;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import jakarta.annotation.Nullable;
import megamek.logging.MMLogger;
import mekhq.campaign.*;
import mekhq.campaign.base.AbstractBase;
import mekhq.campaign.parts.Part;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.PlanetarySystem;

/**
 * Utility for moving groups of {@link ILocation} items (persons, units, parts) to a destination
 * via a shared {@link CurrentLocation} travel node.
 *
 * <p>Items departing from the same system are batched into a single {@code CurrentLocation}
 * so that they travel together. Items already in the destination system are reparented
 * directly without creating a travel node.</p>
 */
public final class LocationDispatch {
    private static final MMLogger LOGGER = MMLogger.create(LocationDispatch.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.Campaign";

    private static final String LOG_DISPATCH_PERSONS = "dispatchToLocation";
    private static final String LOG_DISPATCH_UNITS = "dispatchUnitsToLocation";
    private static final String LOG_DISPATCH_PARTS = "dispatchPartsToLocation";

    /** Overland transit time, in days, for a same-planet move to a different root location. */
    private static final double GROUND_TRANSIT_DAYS = 2.0;

    private LocationDispatch() {}

    /**
     * Moves a person directly to the same effective location as {@code anchor}, with no travel time.
     *
     * <p>Used when a person is created or recruited with the main force but is immediately meant to serve with
     * something elsewhere, such as crew hired for a unit at a player base or in transit. The person boards the
     * anchor's travel node when the anchor is on its way somewhere, so they arrive together. Otherwise they join the
     * personnel of the anchor's effective place, such as its base, or, failing that, the main force's personnel.</p>
     *
     * @param campaign the current campaign
     * @param person   the person to move
     * @param anchor   the location item the person must end up alongside, typically a {@link Unit}
     *
     * @return {@code true} if the person is now at the same effective location as {@code anchor}, otherwise
     *       {@code false}
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static boolean movePersonToLocationOf(Campaign campaign, Person person, ILocation anchor) {
        if (LocationUtils.areSameEffectiveLocation(anchor, person)) {
            return true;
        }

        IPlace anchorPlace = LocationUtils.findEffectivePlace(anchor);
        ILocation personnelDestination;
        if (LocationUtils.isOnTheWay(anchor)) {
            // A travel node hangs under its destination, so the effective place would land the person there early
            personnelDestination = anchor.getPlace();
        } else if (anchorPlace != null) {
            personnelDestination = anchorPlace.getPersonnel();
        } else if (LocationUtils.isInTransit(anchor)) {
            personnelDestination = anchor.getCurrentLocation();
        } else {
            personnelDestination = campaign.getPlayerForce().getPersonnel();
        }

        person.setParent(personnelDestination);

        if (!LocationUtils.areSameEffectiveLocation(anchor, person)) {
            LOGGER.warn("Could not move {} to the location of {}", person.getFullName(), anchor);
            return false;
        }
        return true;
    }

    /**
     * Removes a spent travel node from the campaign: detaches it from the location tree and de-registers it from the
     * campaign's location list.
     *
     * <p>No-op when {@code travelNode} is {@code null}, still {@link ILocation#isInUse() in use} — i.e. it still has a
     * {@link mekhq.campaign.Campaign}, {@link mekhq.campaign.base.AbstractBase}, person, unit, or part below it — or its
     * subtree is still a queued {@link CampaignLocationManager#holdsPendingTravelDestination pending-travel
     * destination}. This guards against removing a node that is not really a spent travel node, most notably the main
     * force's own {@link mekhq.campaign.CurrentLocation} (which carries the whole campaign) when it is reached during
     * education arrival.</p>
     *
     * @param travelNode      the node to remove, or {@code null}
     * @param locationManager the campaign's location registry; must not be {@code null}
     */
    public static void removeTravelNode(@Nullable AbstractMobileLocation travelNode, CampaignLocationManager locationManager) {
        if (travelNode == null
                  || travelNode.isInUse()
                  || locationManager.holdsPendingTravelDestination(travelNode)) {
            return;
        }
        travelNode.setParent(null);
        locationManager.removeLocation(travelNode);
    }

    /**
     * Completes the arrival of all persons, units, and parts carried by a finished travel node,
     * then removes the node from the location tree and campaign registry.
     *
     * <p>Persons are reparented to {@code personDestination}. Units and parts have their
     * {@link LocationNode} moved to {@code unitDestination} and {@code partDestination} respectively; their
     * hangar and warehouse data structures are assumed to have already been updated at dispatch
     * time.</p>
     *
     * @param travelNode        the completed travel node; must not be {@code null}
     * @param personDestination destination container for persons; if {@code null}, persons fall back to
     *                          {@code fallbackLocation} with a warning
     * @param unitDestination   destination container for units; if {@code null}, units fall back to
     *                          {@code fallbackLocation} with a warning
     * @param partDestination   destination container for parts; if {@code null}, parts fall back to
     *                          {@code fallbackLocation} with a warning
     * @param fallbackLocation  the location to land items at when their destination is {@code null} (currently the
     *                          campaign root); must not be {@code null}
     * @param locationManager   the campaign's location registry, used to de-register the spent node; must not be
     *                          {@code null}
     */
    public static void landFromTravelNode(AbstractMobileLocation travelNode,
          @Nullable ILocation personDestination,
          @Nullable ILocation unitDestination,
          @Nullable ILocation partDestination,
          ILocation fallbackLocation,
          CampaignLocationManager locationManager) {
        if (personDestination == null) {
            LOGGER.warn("landFromTravelNode: null personDestination; landing persons at fallback location");
        }
        if (unitDestination == null) {
            LOGGER.warn("landFromTravelNode: null unitDestination; landing units at fallback location");
        }
        if (partDestination == null) {
            LOGGER.warn("landFromTravelNode: null partDestination; landing parts at fallback location");
        }
        landFromTravelNodeImpl(travelNode,
              personDestination != null ? personDestination : fallbackLocation,
              unitDestination != null ? unitDestination : fallbackLocation,
              partDestination != null ? partDestination : fallbackLocation,
              locationManager);
    }

    private static void landFromTravelNodeImpl(AbstractMobileLocation travelNode,
          ILocation personDestination,
          ILocation unitDestination,
          ILocation partDestination,
          CampaignLocationManager locationManager) {
        for (Person person : new ArrayList<>(travelNode.fetchPersonnelAtLocation())) {
            person.setParent(personDestination);
        }
        for (Unit unit : new ArrayList<>(travelNode.fetchUnitsAtLocation())) {
            LocationNode.LocationManager.setLocation(unit, unitDestination);
        }
        for (Part part : new ArrayList<>(travelNode.fetchPartsAtLocation())) {
            LocationNode.LocationManager.setLocation(part, partDestination);
        }
        removeTravelNode(travelNode, locationManager);
    }

    /**
     * Builds a zero-transit "arrived" node parented under {@code destination} and registers it
     * with the campaign. The node has {@code transitTime = 0}, so {@code isOnPlanet()} is
     * immediately {@code true} and {@link IPlace#processArrivals} will land all carried items on
     * its next call.
     *
     * <p>Returns an empty {@link Optional}, without registering anything, when the node can't be parented under
     * {@code destination}: arrivals are only processed for nodes under a place, so the items would never land.</p>
     */
    private static Optional<CurrentLocation> buildArrivedNode(PlanetarySystem system, ILocation destination,
          CampaignLocationManager locationManager, String logContext) {
        CurrentLocation arrivedLocation = new CurrentLocation(system, 0.0);
        if (!arrivedLocation.setParent(destination)) {
            LOGGER.warn("{}: setParent failed for arrivedLocation → {}; landing directly",
                  logContext, destination.getClass().getSimpleName());
            return Optional.empty();
        }
        locationManager.addLocation(arrivedLocation);
        return Optional.of(arrivedLocation);
    }

    /**
     * Builds a cross-system travel node from {@code fromSystem} toward {@code destinationSystem},
     * parented under {@code destination}, and registers it with the campaign.
     *
     * <p>Returns an empty {@link Optional} (without modifying state) when no path exists, the
     * path is empty, or the node can't be parented under {@code destination} — callers should fall
     * back to direct placement in that case.</p>
     */
    private static Optional<CurrentLocation> buildTravelNode(PlanetarySystem fromSystem,
          PlanetarySystem destinationSystem, ILocation destination, Campaign campaign, String logContext) {
        JumpPath path = LocationUtils.planJumpPath(fromSystem, destinationSystem, campaign);
        if (path == null) {
            return Optional.empty();
        }
        double startTransit = LocationUtils.computeStartTransit(fromSystem, campaign);
        CurrentLocation travelNode = new CurrentLocation(fromSystem, startTransit);
        travelNode.setJumpPath(path);
        if (!travelNode.setParent(destination)) {
            LOGGER.warn("{}: setParent failed for travelNode → {}; landing directly",
                  logContext, destination.getClass().getSimpleName());
            return Optional.empty();
        }
        campaign.getCampaignLocationManager().addLocation(travelNode);
        return Optional.of(travelNode);
    }

    /**
     * Builds an on-planet overland travel node at {@code system} (a fixed {@link #GROUND_TRANSIT_DAYS}
     * day journey, no jump path), parented under {@code destination}, and registers it with the
     * campaign. Used for same-planet moves to a different root location.
     *
     * <p>Returns an empty {@link Optional}, without registering anything, when the node can't be parented under
     * {@code destination}.</p>
     */
    private static Optional<GroundTransitLocation> buildGroundTransitNode(PlanetarySystem system,
          ILocation destination, Campaign campaign, String logContext) {
        GroundTransitLocation groundNode = new GroundTransitLocation(system, GROUND_TRANSIT_DAYS);
        if (!groundNode.setParent(destination)) {
            LOGGER.warn("{}: setParent failed for groundTransitNode → {}; landing directly",
                  logContext, destination.getClass().getSimpleName());
            return Optional.empty();
        }
        campaign.getCampaignLocationManager().addLocation(groundNode);
        return Optional.of(groundNode);
    }

    /**
     * Returns {@code true} if {@code item} and {@code destination} hang under the same root
     * {@link AbstractLocation} — i.e. they are already at the same location and no travel node is
     * needed. Each base, campus, and the main force is its own root {@code AbstractLocation}, so
     * identity comparison distinguishes them. When either root can't be resolved, returns
     * {@code true} so callers fall back to direct landing (preserving legacy behavior).
     */
    private static boolean sharesRootLocation(ILocation item, ILocation destination) {
        AbstractLocation itemRoot = item.getCurrentLocation();
        AbstractLocation destinationRoot = destination.getCurrentLocation();
        if (itemRoot == null || destinationRoot == null) {
            return true;
        }
        return itemRoot == destinationRoot;
    }

    /**
     * Dispatches {@code people} to {@code destination}, grouping by departure system so that
     * everyone leaving from the same system shares one {@link CurrentLocation} for the journey.
     *
     * @param people      the persons to dispatch; must not be {@code null}
     * @param destination the target {@link ILocation}; must not be {@code null}
     * @param campaign    the active campaign; must not be {@code null}
     */
    private static void dispatchToLocation(Collection<Person> people, ILocation destination, Campaign campaign) {
        // People belong in the place's personnel list, not directly under the place, or they drop off its roster
        ILocation landingTarget = destination instanceof IPlace place && place.getPersonnel() != null
                                        ? place.getPersonnel()
                                        : destination;
        dispatch(people, destination, campaign, LOG_DISPATCH_PERSONS, landingTarget, null);
    }

    /**
     * Dispatches {@code units} to {@code destination}, grouping by departure system so that units leaving from the same
     * system share one {@link CurrentLocation} for the journey.
     *
     * <p>The hangar data structure is updated immediately at dispatch time — units are removed from
     * the campaign hangar and added to the arrival hangar (base or campaign) right away. The {@link LocationNode} tree,
     * however, reflects the journey: cross-system dispatches create a shared {@code CurrentLocation} travel node (child
     * of {@code destination}) so that the unit's location columns show in-transit status until the jump path completes.
     * Same-system dispatches (or dispatches with no calculable path) skip the travel node and land the unit
     * immediately.</p>
     *
     * @param units       the units to dispatch; must not be {@code null}
     * @param destination the target {@link ILocation}; must not be {@code null}
     * @param campaign    the active campaign; must not be {@code null}
     */
    private static void dispatchUnitsToLocation(Collection<Unit> units,
          ILocation destination,
          Campaign campaign) {

        LocalHangar arrivalHangar;
        arrivalHangar = destination instanceof AbstractBase base ?
                              base.getBaseHangar() :
                              campaign.getPlayerForce().getHangar();
        LocalWarehouse arrivalWarehouse;
        arrivalWarehouse = destination instanceof AbstractBase base ?
                                 base.getBaseWarehouse() :
                                 campaign.getPlayerForce().getWarehouse();

        // Move data structures immediately so hangar and warehouse filters stay correct.
        dispatch(units, destination, campaign, LOG_DISPATCH_UNITS, arrivalHangar, group -> {
            for (Unit unit : group) {
                LocalHangar sourceHangar = unit.getHangar();
                (sourceHangar != null ? sourceHangar : campaign.getPlayerForce().getHangar()).removeUnit(unit.getId());
                arrivalHangar.addUnit(unit);
                // Its parts go with it, each from the warehouse that keeps it, with their links intact
                UnitPartsTransfer.moveUnitParts(campaign, unit, arrivalWarehouse);
            }
        });

        // A unit sent without its carrier, or a carrier sent without its cargo, leaves that cargo behind
        TransportLinksAcrossPlaces.release(campaign, units);
    }

    /**
     * Dispatches spare {@code parts} to {@code destination}, grouping by departure system so that parts leaving from
     * the same system share one {@link CurrentLocation} for the journey.
     *
     * <p>The warehouse data structure is updated immediately at dispatch time — parts are removed
     * from the campaign warehouse and added to the arrival warehouse right away. The {@link LocationNode} tree reflects
     * the journey: cross-system dispatches create a shared {@code CurrentLocation} travel node (child of
     * {@code destination}) so that location columns show in-transit status. Same-system dispatches skip the travel
     * node.</p>
     *
     * @param parts       the parts to dispatch; should all be spare parts; must not be {@code null}
     * @param destination the target {@link ILocation}; must not be {@code null}
     * @param campaign    the active campaign; must not be {@code null}
     */
    private static void dispatchPartsToLocation(Collection<Part> parts, ILocation destination, Campaign campaign) {

        LocalWarehouse arrivalWarehouse;
        arrivalWarehouse = destination instanceof AbstractBase base ?
                                 base.getBaseWarehouse() :
                                 campaign.getPlayerForce().getWarehouse();

        // Move the data structure immediately so warehouse filters stay correct.
        dispatch(parts, destination, campaign, LOG_DISPATCH_PARTS, arrivalWarehouse, group -> {
            // each spare goes with the parts that belong to it, such as a removed suit's equipment
            UnitPartsTransfer.moveSpareParts(campaign, group, arrivalWarehouse);
        });
    }

    /**
     * Dispatches a heterogeneous group of {@code travelers} to {@code destination}, splitting them by type so each
     * reaches {@code destination} through the appropriate type-specific entry point
     * ({@link #dispatchToLocation}, {@link #dispatchUnitsToLocation}, {@link #dispatchPartsToLocation}), which maintains
     * the relevant hangar and warehouse data structures. Travelers that are not a {@link Person}, {@link Unit}, or
     * {@link Part} are logged and skipped.
     *
     * @param travelers  the persons, units, and/or parts to dispatch; must not be {@code null}
     * @param destination the target {@link ILocation}; must not be {@code null}
     * @param campaign    the active campaign; must not be {@code null}
     */
    public static void dispatchTravelers(Collection<? extends ILocation> travelers, ILocation destination,
          Campaign campaign) {
        List<Person> people = new ArrayList<>();
        List<Unit> units = new ArrayList<>();
        List<Part> parts = new ArrayList<>();
        for (ILocation traveler : travelers) {
            switch (traveler) {
                case Person person -> people.add(person);
                case Unit unit -> units.add(unit);
                case Part part -> parts.add(part);
                default -> LOGGER.warn("dispatchTravelers: unsupported traveler type {} — skipping",
                      traveler.getClass().getSimpleName());
            }
        }
        if (!people.isEmpty()) {
            dispatchToLocation(people, destination, campaign);
        }
        if (!units.isEmpty()) {
            dispatchUnitsToLocation(units, destination, campaign);
        }
        if (!parts.isEmpty()) {
            dispatchPartsToLocation(parts, destination, campaign);
        }
        releaseTechsLeftBehind(campaign, people, units);
    }

    /**
     * A tech only looks after units at their own place. Once a dispatch sends a unit without its tech, or a tech
     * without their units, the tech stops looking after the units they will no longer be with. A tech and unit heading
     * to the same place, or one queued to follow the other there, stay linked.
     */
    private static void releaseTechsLeftBehind(Campaign campaign, List<Person> people, List<Unit> units) {
        List<Unit> unitsToRelease = new ArrayList<>();
        for (Unit unit : units) {
            Person tech = unit.getTech();
            // An engineer is part of the crew, not a separate tech
            if ((tech != null) && (unit.getEngineer() == null) && !areBoundForTheSamePlace(campaign, tech, unit)) {
                unitsToRelease.add(unit);
            }
        }
        for (Person person : people) {
            for (Unit unit : findUnitsLookedAfterBy(campaign, person)) {
                if (!unitsToRelease.contains(unit) && !areBoundForTheSamePlace(campaign, person, unit)) {
                    unitsToRelease.add(unit);
                }
            }
        }

        for (Unit unit : unitsToRelease) {
            Person tech = unit.getTech();
            unit.removeTech();
            campaign.addReport(TECHNICAL, getFormattedTextAt(RESOURCE_BUNDLE, "LocationDispatch.techReleased.report",
                  tech.getHyperlinkedFullTitle(), unit.getHyperlinkedName()));
        }
    }

    /**
     * The units {@code tech} looks after: their assigned units, plus any unit they are mothballing or activating, which
     * names them as its tech without being in their list.
     */
    private static List<Unit> findUnitsLookedAfterBy(Campaign campaign, Person tech) {
        List<Unit> unitsLookedAfter = new ArrayList<>(tech.getTechUnits());
        for (Unit unit : campaign.getAllUnits()) {
            if (unit.isMothballing() && (unit.getEngineer() == null) && tech.equals(unit.getTech())
                      && !unitsLookedAfter.contains(unit)) {
                unitsLookedAfter.add(unit);
            }
        }
        return unitsLookedAfter;
    }

    /**
     * Whether two travelers are at, or heading for, the same place. A traveler's journey hangs under the place it is
     * heading for, and a traveler queued to leave counts as already heading there.
     */
    private static boolean areBoundForTheSamePlace(Campaign campaign, ILocation first, ILocation second) {
        return LocationUtils.isSamePlace(findPlaceBoundFor(campaign, first), findPlaceBoundFor(campaign, second));
    }

    private static @Nullable IPlace findPlaceBoundFor(Campaign campaign, ILocation traveler) {
        ILocation queuedDestination = campaign.getCampaignLocationManager().getQueuedDestination(traveler);
        return LocationUtils.findEffectivePlace((queuedDestination != null) ? queuedDestination : traveler);
    }

    /**
     * Shared dispatch loop for persons, units, and parts.
     *
     * <p>Groups {@code items} by departure system. Each group's containers are moved first (via
     * {@code moveContainers}, when the item type owns one), then the group either lands
     * immediately (same system, or no calculable jump path) or is parented under a shared
     * {@link CurrentLocation} travel node. All reparenting goes through the validated
     * {@link ILocation#setParent} path; rejected moves are logged rather than silently skipped.</p>
     *
     * @param items               the items to dispatch; must not be {@code null}
     * @param destination         the target {@link ILocation}; must not be {@code null}
     * @param campaign            the active campaign; must not be {@code null}
     * @param logMarker           marker naming the public entry point, for travel-node logs
     * @param directLandingTarget the parent used when landing somewhere that is not a base
     * @param moveContainers      moves each group between hangars/warehouses, or {@code null} if
     *                            the item type has no container to maintain
     */
    private static <T extends ILocation> void dispatch(Collection<T> items, ILocation destination, Campaign campaign,
          String logMarker, ILocation directLandingTarget, @Nullable Consumer<List<T>> moveContainers) {

        PlanetarySystem destinationSystem = destination.getCurrentSystem();

        Map<PlanetarySystem, List<T>> bySystem = items.stream()
              .collect(Collectors.groupingBy(item -> {
                  PlanetarySystem system = item.getCurrentSystem();
                  return system != null ? system : campaign.getCurrentSystem();
              }));

        for (Map.Entry<PlanetarySystem, List<T>> entry : bySystem.entrySet()) {
            PlanetarySystem fromSystem = entry.getKey();
            List<T> group = entry.getValue();

            if (moveContainers != null) {
                moveContainers.accept(group);
            }

            if (destinationSystem == null || fromSystem.equals(destinationSystem)) {
                PlanetarySystem system = destinationSystem != null ? destinationSystem : fromSystem;
                // Same planet: items already at the destination's root location land immediately;
                // items at a different root on the same planet take a GroundTransitLocation overland trip.
                List<T> alreadyThere = new ArrayList<>();
                List<T> needGroundTransit = new ArrayList<>();
                for (T item : group) {
                    (sharesRootLocation(item, destination) ? alreadyThere : needGroundTransit).add(item);
                }
                if (!alreadyThere.isEmpty()) {
                    land(alreadyThere, destination, directLandingTarget, system,
                          campaign.getCampaignLocationManager(), logMarker);
                }
                if (!needGroundTransit.isEmpty()) {
                    Optional<GroundTransitLocation> groundNode = buildGroundTransitNode(system, destination, campaign,
                          logMarker);
                    if (groundNode.isPresent()) {
                        needGroundTransit.forEach(item -> reparent(item, groundNode.get()));
                    } else {
                        land(needGroundTransit, destination, directLandingTarget, system,
                              campaign.getCampaignLocationManager(), logMarker);
                    }
                }
                continue;
            }

            Optional<CurrentLocation> maybeTravelLocation = buildTravelNode(
                  fromSystem, destinationSystem, destination, campaign, logMarker);
            if (maybeTravelLocation.isEmpty()) {
                land(group, destination, directLandingTarget, destinationSystem,
                      campaign.getCampaignLocationManager(), logMarker);
                continue;
            }
            CurrentLocation travelLocation = maybeTravelLocation.get();
            group.forEach(item -> reparent(item, travelLocation));
        }
    }

    /**
     * Lands {@code group} at {@code destination}: bases receive an arrived {@link CurrentLocation}
     * node so arrival accounting still runs; anywhere else, or when that node can't be attached, the group is parented
     * directly under {@code directLandingTarget}.
     */
    private static void land(List<? extends ILocation> group, ILocation destination, ILocation directLandingTarget,
          PlanetarySystem system, CampaignLocationManager locationManager, String logMarker) {
        ILocation target = directLandingTarget;
        if (destination instanceof AbstractBase) {
            Optional<CurrentLocation> arrivedLocation = buildArrivedNode(system, destination, locationManager,
                  logMarker);
            if (arrivedLocation.isPresent()) {
                target = arrivedLocation.get();
            }
        }
        for (ILocation item : group) {
            reparent(item, target);
        }
    }

    private static void reparent(ILocation item, ILocation target) {
        if (!item.setParent(target)) {
            LOGGER.error("Could not move {} under {}: rejected by canSetParent", item, target);
        }
    }

}
