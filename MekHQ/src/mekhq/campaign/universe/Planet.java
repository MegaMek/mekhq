/*
 * Copyright (c) 2011 - Jay Lawson (jaylawson39 at yahoo.com). All Rights Reserved.
 * Copyright (C) 2011-2026 The MegaMek Team. All Rights Reserved.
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
package mekhq.campaign.universe;

import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;

import java.time.LocalDate;
import java.util.*;

import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.util.StdConverter;
import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import megamek.codeUtilities.ObjectUtility;
import megamek.common.TargetRollModifier;
import megamek.common.enums.TechRating;
import megamek.common.planetaryConditions.Atmosphere;
import megamek.common.planetaryConditions.AtmosphericTaint;
import megamek.common.rolls.TargetRoll;
import megamek.common.universe.FactionTag;
import megamek.logging.MMLogger;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.universe.PlanetarySystem.PlanetaryRating;
import mekhq.campaign.universe.PlanetarySystem.PlanetarySophistication;
import mekhq.campaign.universe.enums.CapitalType;
import mekhq.campaign.universe.enums.HPGRating;
import mekhq.campaign.universe.enums.HiringHallLevel;
import mekhq.campaign.universe.enums.PlanetaryType;

/**
 * This is the start of a planet object that will keep lots of information about planets that can be displayed on the
 * interstellar map.
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonDeserialize(converter = Planet.PlanetPostLoader.class)
public class Planet {
    private static final MMLogger logger = MMLogger.create(Planet.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.Universe";

    /**
     * Temperature (in degrees Celsius) reported for a planet that records no temperature for the requested date. A
     * world the surveys never bothered to log is treated as a barren, uninhabitable rock rather than a temperate one,
     * so {@link #getTemperature(LocalDate)} never returns {@code null}.
     */
    public static final int UNINHABITABLE_TEMPERATURE_CELSIUS = -100;

    // Base data
    private String id;
    @JsonProperty("name")
    private SourceableValue<String> name;
    private String shortName;
    @JsonProperty("sysPos")
    private SourceableValue<Integer> sysPos;

    // Orbital information
    /** orbital radius (average distance to parent star), in AU */
    @JsonProperty("orbitalDist")
    private Double orbitRadius;

    // Stellar neighbourhood
    // for reading in because lists are easier
    @JsonProperty("satellite")
    private List<Satellite> satellites;
    @JsonProperty("smallMoons")
    private SourceableValue<Integer> smallMoons;
    @JsonProperty("ring")
    private SourceableValue<Boolean> ring;

    // Global physical characteristics
    @JsonProperty("type")
    private SourceableValue<PlanetaryType> planetType;
    /** diameter in km */
    @JsonProperty("diameter")
    private SourceableValue<Double> diameter;
    /** Density in g/m^3 */
    @JsonProperty("density")
    private SourceableValue<Double> density;
    @JsonProperty("gravity")
    private SourceableValue<Double> gravity;
    @JsonProperty("dayLength")
    private SourceableValue<Double> dayLength;
    @JsonProperty("yearLength")
    private SourceableValue<Double> yearLength;

    // Surface description
    @JsonProperty("water")
    private SourceableValue<Integer> percentWater;

    @JsonProperty("landmass")
    private List<LandMass> landMasses;

    // Atmospheric description
    /** Pressure classification - we use the MegaMek enum here directly */
    @JsonProperty("pressure")
    private SourceableValue<Atmosphere> pressure;
    @JsonProperty("atmosphere")
    private SourceableValue<AtmosphericTaint> atmosphere;
    @JsonProperty("composition")
    private SourceableValue<String> composition;
    @JsonProperty("temperature")
    private SourceableValue<Integer> temperature;

    // Eco sphere
    @JsonProperty("lifeForm")
    private SourceableValue<LifeForm> lifeForm;

    // private List<String> garrisonUnits;

    // the system that this planet belongs to
    private PlanetarySystem parentSystem;

    // Fluff
    @JsonProperty("desc")
    private String desc;
    @JsonProperty("icon")
    private String icon;

    /**
     * a hash to keep track of dynamic planet changes
     * <p>
     * sorted map of [date of change: change information]
     * <p>
     */
    private TreeMap<LocalDate, PlanetaryEvent> events;

    /**
     * This is a cache of the current event data based on the latest date given.
     */
    CurrentEvents currentEvents;

    // For import only; lists are easier than maps in YAML.
    private List<Planet.PlanetaryEvent> eventList;

    public Planet() {
    }

    public Planet(String id) {
        this.id = id;
    }

    // Constant base data

    public @Nullable String getId() {
        return id;
    }

    public @Nullable Double getGravity() {
        return (null == getSourcedGravity()) ? null : getSourcedGravity().getValue();
    }

    public @Nullable SourceableValue<Double> getSourcedGravity() {
        return gravity;
    }

    /**
     * @deprecated no indicated uses
     */
    @Deprecated(since = "0.50.06", forRemoval = true)
    public @Nullable SourceableValue<Double> getSourcedDensity() {
        return density;
    }

    public double getDiameter() {
        return (null == getSourcedDiameter() ? 0.0 : getSourcedDiameter().getValue());
    }

    public @Nullable SourceableValue<Double> getSourcedDiameter() {
        return diameter;
    }

    public @Nullable Double getOrbitRadius() {
        return orbitRadius;
    }

    public void setParentSystem(PlanetarySystem system) {
        parentSystem = system;
    }

    public @Nullable List<Satellite> getSatellites() {
        return null != satellites ? new ArrayList<>(satellites) : null;
    }

    /**
     * Replaces the satellite list. Pass {@code null} or an empty list to clear satellites entirely. Used by the
     * GM-only planetary editor; gameplay code should not call this.
     */
    public void setSatellites(List<Satellite> satellites) {
        this.satellites = (satellites == null || satellites.isEmpty()) ? null : new ArrayList<>(satellites);
    }

    public @Nonnull Integer getSmallMoons() {
        return (null == getSourcedSmallMoons()) ? 0 : getSourcedSmallMoons().getValue();
    }

    public @Nullable SourceableValue<Integer> getSourcedSmallMoons() {
        return smallMoons;
    }

    public @Nonnull Boolean hasRing() {
        return null != getSourcedRing() && getSourcedRing().getValue();
    }

    public @Nullable SourceableValue<Boolean> getSourcedRing() {
        return ring;
    }

    public @Nullable List<LandMass> getLandMasses() {
        return null != landMasses ? new ArrayList<>(landMasses) : null;
    }

    /**
     * Replaces the landmass list. Pass {@code null} or an empty list to clear landmasses entirely. Used by the
     * GM-only planetary editor; gameplay code should not call this.
     */
    public void setLandMasses(List<LandMass> landMasses) {
        this.landMasses = (landMasses == null || landMasses.isEmpty()) ? null : new ArrayList<>(landMasses);
    }

    public @Nullable SourceableValue<Double> getSourcedDayLength(LocalDate when) {
        // yes day length can change because Venus
        return getEventData(when, dayLength, e -> e.dayLength);
    }

    public @Nullable SourceableValue<Double> getSourcedYearLength() {
        return yearLength;
    }

    public @Nonnull PlanetaryType getPlanetType() {
        if (null == getSourcedPlanetType()) {
            logger.error("No planetary type for {}. Using Terrestrial", id);
            return PlanetaryType.TERRESTRIAL;
        }
        return getSourcedPlanetType().getValue();
    }

    public @Nullable SourceableValue<PlanetaryType> getSourcedPlanetType() {
        return planetType;
    }

    public @Nullable Integer getSystemPosition() {
        return (null == sysPos) ? null : getSourcedSystemPosition().getValue();
    }

    public @Nullable SourceableValue<Integer> getSourcedSystemPosition() {
        return sysPos;
    }

    /**
     * This function returns a system position for the planet that does not account for asteroid belts. Therefore, this
     * result may be different from that actual sysPos variable.
     *
     * @return String of system position after removing asteroid belts
     */
    public @Nonnull String getDisplayableSystemPosition() {
        // We won't give the actual system position here, because we don't want asteroid
        // belts to count for system position
        if ((null == getParentSystem()) || (null == getSystemPosition())) {
            return "?";
        }
        int pos = 0;
        for (int i = 1; i <= getSystemPosition(); i++) {
            if (getParentSystem().getPlanet(i).getPlanetType() == PlanetaryType.ASTEROID_BELT) {
                continue;
            }
            pos++;
        }
        return Integer.toString(pos);
    }

    public @Nullable String getDescription() {
        return desc;
    }

    public @Nullable String getIcon() {
        return icon;
    }

    // --- Setters for the planetary editor (sourceable static fields) ---

    public void setSourcedName(SourceableValue<String> name) {
        this.name = name;
    }

    public void setSourcedGravity(SourceableValue<Double> gravity) {
        this.gravity = gravity;
    }

    public void setSourcedDiameter(SourceableValue<Double> diameter) {
        this.diameter = diameter;
    }

    public void setSourcedDensity(SourceableValue<Double> density) {
        this.density = density;
    }

    public void setSourcedDayLength(SourceableValue<Double> dayLength) {
        this.dayLength = dayLength;
    }

    public void setSourcedYearLength(SourceableValue<Double> yearLength) {
        this.yearLength = yearLength;
    }

    public void setSourcedTemperature(SourceableValue<Integer> temperature) {
        this.temperature = temperature;
    }

    public void setSourcedPressure(SourceableValue<Atmosphere> pressure) {
        this.pressure = pressure;
    }

    public void setSourcedAtmosphere(SourceableValue<AtmosphericTaint> atmosphere) {
        this.atmosphere = atmosphere;
    }

    public void setSourcedComposition(SourceableValue<String> composition) {
        this.composition = composition;
    }

    public void setSourcedPercentWater(SourceableValue<Integer> percentWater) {
        this.percentWater = percentWater;
    }

    public void setSourcedLifeForm(SourceableValue<LifeForm> lifeForm) {
        this.lifeForm = lifeForm;
    }

    public void setSourcedPlanetType(SourceableValue<PlanetaryType> planetType) {
        this.planetType = planetType;
    }

    public void setSourcedSmallMoons(SourceableValue<Integer> smallMoons) {
        this.smallMoons = smallMoons;
    }

    public void setSourcedRing(SourceableValue<Boolean> ring) {
        this.ring = ring;
    }

    public void setDescription(String desc) {
        this.desc = desc;
    }

    // Constant stellar data (to be moved out later)

    public @Nonnull Double getX() {
        return null == getParentSystem() ? 0.0 : getParentSystem().getX();
    }

    public @Nonnull Double getY() {
        return null == getParentSystem() ? 0.0 : getParentSystem().getY();
    }

    public @Nullable PlanetarySystem getParentSystem() {
        return parentSystem;
    }

    // Date-dependant data

    public @Nullable PlanetaryEvent getEvent(LocalDate when) {
        if ((null == when) || (null == events)) {
            return null;
        }
        return events.get(when);
    }

    public @Nullable List<PlanetaryEvent> getEvents() {
        if (null == events) {
            return null;
        }
        return new ArrayList<>(events.values());
    }

    @JsonGetter("event")
    private List<PlanetaryEvent> getEventListForSerialization() {
        return ((events == null) || events.isEmpty()) ? null : new ArrayList<>(events.values());
    }

    @JsonSetter("event")
    private void setEventList(List<PlanetaryEvent> eventList) {
        this.eventList = eventList;
    }

    public void putEvent(PlanetaryEvent event) {
        if ((event == null) || (event.date == null)) {
            throw new IllegalArgumentException("Planetary events must have a date");
        }
        if (events == null) {
            events = new TreeMap<>();
        }
        events.put(event.date, event);
        currentEvents = null;
    }

    public boolean removeEvent(LocalDate when) {
        if ((when == null) || (events == null)) {
            return false;
        }
        boolean removed = events.remove(when) != null;
        if (removed) {
            if (events.isEmpty()) {
                events = null;
            }
            currentEvents = null;
        }
        return removed;
    }

    public void replaceEvents(Collection<PlanetaryEvent> updatedEvents) {
        events = new TreeMap<>();
        if (updatedEvents != null) {
            for (PlanetaryEvent event : updatedEvents) {
                if ((event != null) && (event.date != null)) {
                    events.put(event.date, event);
                }
            }
        }
        if (events.isEmpty()) {
            events = null;
        }
        currentEvents = null;
    }

    protected <T> T getEventData(LocalDate when, T defaultValue, EventGetter<T> getter) {
        if ((null == when) || (null == events) || (null == getter)) {
            return defaultValue;
        }

        PlanetaryEvent event = getCurrentEvent(when);

        T result = getter.get(event);

        return ObjectUtility.nonNull(result, defaultValue);
    }

    private synchronized PlanetaryEvent getCurrentEvent(LocalDate now) {
        if (currentEvents == null) {
            currentEvents = new CurrentEvents();
        }

        return currentEvents.getCurrentEvent(now);
    }

    /**
     * This class tracks the current {@link PlanetaryEvent}.
     */
    class CurrentEvents {
        private LocalDate lastUpdated;
        private PlanetaryEvent planetaryEvent;
        private Map.Entry<LocalDate, PlanetaryEvent> nextEvent;
        private Iterator<Map.Entry<LocalDate, PlanetaryEvent>> eventStream;

        private void initialize(LocalDate now) {
            planetaryEvent = new PlanetaryEvent();
            lastUpdated = now;
            if (events != null) {
                eventStream = events.entrySet().iterator();
                if (eventStream.hasNext()) {
                    nextEvent = eventStream.next();
                }
            }
        }

        /**
         * Gets the current {@link PlanetaryEvent} for the time.
         *
         * <p>{@code planetaryEvent} is a single shared, mutable accumulator: fast-forwarding merges every event up to
         * {@code now} into it via {@link PlanetaryEvent#copyDataFrom}, and nothing ever unmerges them.
         * {@code lastUpdated} must therefore track the date this accumulator actually reflects (the most recent
         * {@code now} resolved, not just the date passed to the original {@link #initialize}), or a later
         * out-of-order query (e.g., a caller checking a future date) would fast-forward the accumulator past a
         * subsequent, earlier-dated query without tripping the "went back in time" reset below, silently returning
         * already-future state for a query that asked about the present or past.</p>
         *
         * @param now The current time.
         *
         * @return The up-to-date {@link PlanetaryEvent} as of {@code now}.
         */
        public @Nonnull PlanetaryEvent getCurrentEvent(LocalDate now) {
            if ((lastUpdated == null) || lastUpdated.isAfter(now)) {
                // initialize ourselves if we're fresh or if we went back in time (which breaks how the event stream
                // works)
                initialize(now);
            }
            lastUpdated = now;

            // if we have no more events for this planet, or if our current date is before the next date, return our
            // cached event
            if ((nextEvent == null) || now.isBefore(nextEvent.getKey())) {
                return planetaryEvent;
            }

            // fast-forward to the next event
            do {
                planetaryEvent.copyDataFrom(nextEvent.getValue());
                if (eventStream.hasNext()) {
                    nextEvent = eventStream.next();
                } else {
                    nextEvent = null;
                }

            } while ((nextEvent != null) && !now.isBefore(nextEvent.getKey()));

            return planetaryEvent;
        }
    }

    public @Nonnull String getName(LocalDate when) {
        return getSourcedName(when) == null ? "?" : getSourcedName(when).getValue();
    }

    public @Nullable SourceableValue<String> getSourcedName(LocalDate when) {
        return getEventData(when, name, e -> e.name);
    }

    public @Nullable String getShortName(LocalDate when) {
        return getEventData(when, shortName, e -> e.shortName);
    }

    /** @return short name if set, else full name, else "unnamed" */
    public @Nonnull String getPrintableName(LocalDate when) {
        String result = getShortName(when);
        if (null == result) {
            result = getName(when);
        }
        return null != result ? result : "unnamed";
    }

    /**
     * @return the planet's socio-industrial (USILR) ratings for the given date, or {@link SocioIndustrialData#NONE} (a
     *       Regressed, all-F profile) when no data is recorded for that date. Never {@code null}, mirroring the
     *       fallbacks returned by sibling getters such as {@link #getHPG(LocalDate)} and
     *       {@link #getAtmosphere(LocalDate)}. Use {@link #getSourcedSocioIndustrial(LocalDate)} when the caller needs
     *       to distinguish "no recorded data" from an actual reading.
     */
    public @Nonnull SocioIndustrialData getSocioIndustrial(LocalDate when) {
        SourceableValue<SocioIndustrialData> sourced = getSourcedSocioIndustrial(when);
        return (sourced == null || sourced.getValue() == null) ? SocioIndustrialData.NONE : sourced.getValue();
    }

    public @Nullable SourceableValue<SocioIndustrialData> getSourcedSocioIndustrial(LocalDate when) {
        return getEventData(when, null, e -> e.socioIndustrial);
    }

    /**
     * @param when the date to check
     *
     * @return this planet's administrative capital status on the given date, or {@link CapitalType#NONE} if it is not a
     *       capital (never {@code null})
     */
    public CapitalType getCapitalType(LocalDate when) {
        return (null == getSourcedCapitalType(when)) ? CapitalType.NONE : getSourcedCapitalType(when).getValue();
    }

    public SourceableValue<CapitalType> getSourcedCapitalType(LocalDate when) {
        return getEventData(when, null, planetaryEvent -> planetaryEvent.capitalType);
    }

    public @Nonnull HPGRating getHPG(LocalDate when) {
        return (null == getSourcedHPG(when)) ? HPGRating.X : getSourcedHPG(when).getValue();
    }

    public @Nullable SourceableValue<HPGRating> getSourcedHPG(LocalDate when) {
        return getEventData(when, null, e -> e.hpg);
    }

    /**
     * @return the planet's population for the given date, or {@code 0} when no data is recorded for that date. Never
     *       {@code null}; every caller already treats an absent or zero population identically (nobody to recruit or
     *       fight over). Use {@link #getSourcedPopulation(LocalDate)} to distinguish "no recorded data" from a genuine
     *       zero.
     */
    public @Nonnull Long getPopulation(LocalDate when) {
        SourceableValue<Long> sourced = getSourcedPopulation(when);
        return (sourced == null || sourced.getValue() == null) ? 0L : sourced.getValue();
    }

    public @Nullable SourceableValue<Long> getSourcedPopulation(LocalDate when) {
        return getEventData(when, null, e -> e.population);
    }

    /**
     * @deprecated no indicated uses.
     */
    @Deprecated(since = "0.50.06", forRemoval = true)
    public @Nonnull LifeForm getLifeForm(LocalDate when) {
        return (null == getSourcedLifeForm(when)) ? LifeForm.NONE : getSourcedLifeForm(when).getValue();
    }

    public @Nullable SourceableValue<LifeForm> getSourcedLifeForm(LocalDate when) {
        return getEventData(when, lifeForm, e -> e.lifeForm);
    }

    public @Nullable SourceableValue<Integer> getSourcedPercentWater(LocalDate when) {
        return getEventData(when, percentWater, e -> e.percentWater);
    }

    /**
     * @return the planet's surface temperature (°C) for the given date, or {@link #UNINHABITABLE_TEMPERATURE_CELSIUS}
     *       when no data is recorded for that date. Never {@code null}. Use {@link #getSourcedTemperature(LocalDate)}
     *       when the caller needs to distinguish "no recorded data" from an actual reading (for example to substitute a
     *       temperate default for playability rather than the barren-rock fallback).
     */
    public @Nonnull Integer getTemperature(LocalDate when) {
        SourceableValue<Integer> sourced = getSourcedTemperature(when);
        return (sourced == null || sourced.getValue() == null) ? UNINHABITABLE_TEMPERATURE_CELSIUS : sourced.getValue();
    }

    public @Nullable SourceableValue<Integer> getSourcedTemperature(LocalDate when) {
        return getEventData(when, temperature, e -> e.temperature);
    }

    /**
     * @return the planet's atmospheric pressure for the given date, or {@link Atmosphere#STANDARD} when no data is
     *       recorded for that date. Never {@code null}, mirroring the fallback returned by
     *       {@link #getAtmosphere(LocalDate)}. Use {@link #getSourcedPressure(LocalDate)} to distinguish "no recorded
     *       data" from an actual reading.
     */
    public @Nonnull Atmosphere getPressure(LocalDate when) {
        SourceableValue<Atmosphere> sourced = getSourcedPressure(when);
        return ((sourced == null) || (sourced.getValue() == null)) ? Atmosphere.STANDARD : sourced.getValue();
    }

    public @Nullable SourceableValue<Atmosphere> getSourcedPressure(LocalDate when) {
        return getEventData(when, pressure, e -> e.pressure);
    }

    /**
     * @return how safe the planet's air is to breathe on the given date, or {@link AtmosphericTaint#BREATHABLE} when
     *       no data is recorded for that date. Never {@code null}. Use {@link #getSourcedAtmosphere(LocalDate)} to
     *       distinguish "no recorded data" from an actual reading.
     *       <p>
     *       A world with no atmosphere at all reports {@link AtmosphericTaint#BREATHABLE} too, because an absent
     *       atmosphere is not a taint: airlessness is recorded on the pressure reading, which says
     *       {@link Atmosphere#VACUUM} for every such world. Ask {@link #getPressure(LocalDate)} whether a world can
     *       be breathed at all, and this method only what is wrong with the air where there is some.
     */
    public @Nonnull AtmosphericTaint getAtmosphere(LocalDate when) {
        SourceableValue<AtmosphericTaint> sourced = getSourcedAtmosphere(when);
        return ((sourced == null) || (sourced.getValue() == null)) ? AtmosphericTaint.BREATHABLE :
                     sourced.getValue();
    }

    public @Nullable SourceableValue<AtmosphericTaint> getSourcedAtmosphere(LocalDate when) {
        return getEventData(when, atmosphere, e -> e.atmosphere);
    }

    public @Nullable SourceableValue<String> getSourcedComposition(LocalDate when) {
        return getEventData(when, composition, e -> e.composition);
    }

    public @Nonnull List<String> getFactions(LocalDate when) {
        return (null == getSourcedFactions(when)) ? Collections.emptyList() : getSourcedFactions(when).getValue();
    }

    public @Nullable SourceableValue<List<String>> getSourcedFactions(LocalDate when) {
        return getEventData(when, null, e -> e.faction);
    }

    public @Nonnull List<String> getAdministration(LocalDate when) {
        SourceableValue<List<String>> sourced = getSourcedAdministration(when);
        return ((sourced == null) || (sourced.getValue() == null)) ? List.of() : List.copyOf(sourced.getValue());
    }

    public @Nullable SourceableValue<List<String>> getSourcedAdministration(LocalDate when) {
        return getEventData(when, null, event -> event.administration);
    }

    private static Set<Faction> getFactionsFrom(Collection<String> codes) {
        if (null == codes) {
            return Collections.emptySet();
        }
        Set<Faction> factions = new HashSet<>(codes.size());
        for (String code : codes) {
            factions.add(Factions.getInstance().getFaction(code));
        }
        return factions;
    }

    /** @return set of factions at a given date */
    public @Nonnull Set<Faction> getFactionSet(LocalDate when) {
        List<String> currentFactions = getFactions(when);
        return getFactionsFrom(currentFactions);
    }

    public @Nonnull String getFactionDesc(LocalDate when) {
        String toReturn = Faction.getFactionNames(getFactionSet(when), when.getYear());
        if (toReturn.isEmpty()) {
            toReturn = "Uncolonized";
        }
        return toReturn;
    }

    /**
     * Retrieves the level of the Hiring Hall on the planet on the specified date. The level is dynamically determined
     * on various planetary characteristics, including Technological Sophistication, HPG level, and planetary
     * governments.
     *
     * @param when Date to check for the level of the hiring hall
     *
     * @return The hiring hall level on the given date
     */
    public @Nonnull HiringHallLevel getHiringHallLevel(LocalDate when) {
        HiringHallLevel staticHall = (null == getSourcedHiringHallLevel(when)) ?
                                           HiringHallLevel.NONE :
                                           getSourcedHiringHallLevel(when).getValue();
        if (!staticHall.isNone()) {
            return staticHall;
        }

        // this is stupid - the hiring hall should still be none, but just add other
        // mods to the contract roll for these things
        if (getPopulation(when) == null || getPopulation(when) == 0) {
            return HiringHallLevel.NONE;
        }
        for (Faction faction : getFactionSet(when)) {
            if (faction.isPirate() || faction.isChaos()) {
                return HiringHallLevel.QUESTIONABLE;
            }
            if (faction.isClan() || faction.isInactive()) {
                return HiringHallLevel.NONE;
            }
        }
        int score = calculateHiringHallScore(when);
        return resolveHiringHallLevel(score);
    }

    public @Nullable SourceableValue<HiringHallLevel> getSourcedHiringHallLevel(LocalDate when) {
        return getEventData(when, null, e -> e.hiringHall);
    }

    private int calculateHiringHallScore(LocalDate when) {
        int score = 0;
        score += getHiringHallHpgBonus(when);
        score += getHiringHallTechBonus(when);
        return score;
    }

    private HiringHallLevel resolveHiringHallLevel(int score) {
        if (score > 9) {
            return HiringHallLevel.GREAT;
        } else if (score > 6) {
            return HiringHallLevel.STANDARD;
        } else if (score > 4) {
            return HiringHallLevel.MINOR;
        }
        return HiringHallLevel.NONE;
    }

    private int getHiringHallHpgBonus(LocalDate when) {
        if (null == getHPG(when)) {
            return 0;
        }
        return switch (getHPG(when)) {
            case A -> 5;
            case B -> 3;
            case C, D -> 1;
            default -> 0;
        };
    }

    private int getHiringHallTechBonus(LocalDate when) {
        if (null == getSocioIndustrial(when)) {
            return 0;
        }
        return switch (getSocioIndustrial(when).tech) {
            case ADVANCED -> 5; // Ultra-Advanced; not accounted for in the EquipmentType.RATING constants
            case A, B -> 3;
            case C, D -> 1;
            default -> 0;
        };
    }

    /**
     * Returns the equipment technology rating of the planet based on its sophistication.
     */
    public @Nullable TechRating getTechRating(LocalDate when) {
        return getSocioIndustrial(when).getEquipmentTechRating();
    }

    // Astronavigation

    /**
     * @return the average travel time from low orbit to the jump point at 1g, in Terran days
     */
    public double getTimeToJumpPoint(double acceleration) {
        // based on the formula in StratOps
        return Math.sqrt((getDistanceToJumpPoint() * 1000) / (StarUtil.G * acceleration)) / 43200;
    }

    /** @return the average distance to the system's jump point in km */
    public double getDistanceToJumpPoint() {
        if (null == parentSystem) {
            logger.error("reference to planet with no parent system");
            return 0;
        }
        return Math.sqrt(Math.pow(getOrbitRadiusKm(), 2) + Math.pow(parentSystem.getStarDistanceToJumpPoint(), 2));
    }

    /**
     * @return the average travel time from low orbit around this planet to low orbit around {@code destination}, at
     *       the given acceleration, in Terran days
     */
    public double getTimeToPlanet(Planet destination, double acceleration) {
        // same constant-thrust, flip-at-midpoint formula as the jump point transit
        return Math.sqrt((getDistanceToPlanet(destination) * 1000) / (StarUtil.G * acceleration)) / 43200;
    }

    /**
     * Average distance between two planets of the same system, in km. Mirrors {@link #getDistanceToJumpPoint()} by
     * treating the two orbits as being a quarter-turn apart, so planets sharing an orbit (or with no orbit radius on
     * record) are still a meaningful distance apart.
     *
     * @return the average distance to {@code destination} in km
     */
    public double getDistanceToPlanet(Planet destination) {
        if (equals(destination)) {
            return 0;
        }
        return Math.sqrt(Math.pow(getOrbitRadiusKm(), 2) + Math.pow(destination.getOrbitRadiusKm(), 2));
    }

    public double getOrbitRadiusKm() {
        if (null == orbitRadius) {
            // TODO: figure out a better way to handle missing orbit radius (really this
            // should not be missing)
            return 0.5 * StarUtil.AU;
        }
        return orbitRadius * StarUtil.AU;
    }

    /**
     * Returns whether the planet has not been discovered or is a dead planet. This code was adapted from
     * InterstellarPlanetMapPanel.isPlanetEmpty
     *
     * @param when - the <code>LocalDate</code> object indicating what time we are asking about.
     *
     * @return true if the planet is empty; false if the planet is not empty
     */
    public boolean isEmpty(LocalDate when) {
        Set<Faction> factions = getFactionSet(when);
        if ((null == factions) || factions.isEmpty()) {
            return true;
        }

        for (Faction faction : factions) {
            if (!faction.is(FactionTag.ABANDONED)) {
                return false;
            }
        }

        return true;
    }

    /**
     * A function to return any planetary related modifiers to a target roll for acquiring parts. Feeds in the campaign
     * options because this will include important information about these mods as well as faction information.
     *
     * <p>A world no one lives in, or one whose tech is Regressed or whose industry or output is F, supplies nothing.
     * The returned impossible modifier says which.</p>
     *
     * <p>The enemies of the force's active contracts count as being at war with it, whatever the faction hints say.
     * Without this, a mercenary force (which the hints put at war with almost no one) would count every faction that
     * hires mercenaries as its own, including the one it is fighting.</p>
     *
     * @param when                  - a LocalDate object for the campaign to retrieve information from the planet
     * @param options               - the campaign options from which important values need to be determined
     * @param faction               the buyer's faction
     * @param contractEnemyFactions the enemy factions of the buyer's active contracts
     * @param clanPart              whether the item is Clan tech
     *
     * @return an updated TargetRoll with planet specific mods
     */
    public @Nonnull List<TargetRollModifier> getAcquisitionMods(LocalDate when, CampaignOptions options,
          Faction faction, Set<Faction> contractEnemyFactions, boolean clanPart) {
        // an abandoned world's data is all X, which would otherwise read as a Regressed world
        if (isEmpty(when)) {
            return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                  getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.uninhabited")));
        }

        List<TargetRollModifier> result = new ArrayList<>();
        // check faction limitations
        Set<Faction> planetFactions = getFactionSet(when);
        if (null != planetFactions) {
            boolean enemies = false;
            boolean neutrals = false;
            boolean allies = false;
            boolean ownFaction = false;
            boolean clanCrossover = true;
            boolean noClansPresent = true;
            for (Faction planetFaction : planetFactions) {
                boolean isAtWar = contractEnemyFactions.contains(planetFaction) ||
                                        RandomFactionGenerator.getInstance()
                                              .getFactionHints()
                                              .isAtWarWith(faction, planetFaction, when);
                // a mercenary force buys freely from anyone who hires mercenaries and is not at war with it
                boolean isMercenaryEmployer = faction.isMercenary() &&
                                                    !isAtWar &&
                                                    planetFaction.isUsesMercenaries(when.getYear());
                if (faction.equals(planetFaction) || isMercenaryEmployer) {
                    ownFaction = true;
                }
                if (isAtWar) {
                    enemies = true;
                } else if (RandomFactionGenerator.getInstance()
                                 .getFactionHints()
                                 .isAlliedWith(faction, planetFaction, when)) {
                    allies = true;
                } else {
                    neutrals = true;
                }

                if (planetFaction.isClan()) {
                    noClansPresent = false;
                }
                if (faction.isClan() == planetFaction.isClan()) {
                    clanCrossover = false;
                }
            }
            if (!ownFaction) {
                if (enemies &&
                          !neutrals &&
                          !allies &&
                          !options.get(CampaignOption.PLANET_ACQUISITION_FACTION_LIMIT).generateOnEnemyPlanets()) {
                    return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                          getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.enemyPlanet")));
                } else if (neutrals &&
                                 !allies &&
                                 !options.get(CampaignOption.PLANET_ACQUISITION_FACTION_LIMIT).generateOnNeutralPlanets()) {
                    return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                          getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.neutralPlanet")));
                } else if (allies && !options.get(CampaignOption.PLANET_ACQUISITION_FACTION_LIMIT).generateOnAlliedPlanets()) {
                    return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                          getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.alliedPlanet")));
                } else if (clanCrossover && options.get(CampaignOption.PLANET_ACQUISITION_NO_CLAN_CROSSOVER)) {
                    return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                          getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.clanCrossover")));
                }
            }

            if (noClansPresent && clanPart) {
                if (options.get(CampaignOption.NO_CLAN_PARTS_FROM_IS)) {
                    return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                          getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.noClanPartsFromNonClan")));
                }
                result.add(new TargetRollModifier(options.get(CampaignOption.PENALTY_CLAN_PARTS_FROM_IS),
                      getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.clanPartsFromNonClan")));
            }
        }

        SocioIndustrialData socioIndustrial = getSocioIndustrial(when);
        if (null == socioIndustrial) {
            // nothing has been coded for this planet, so we will use the default values (CampaignOps)
            socioIndustrial = new SocioIndustrialData();
        }

        // worlds without the tech, industry or output to make parts supply nothing
        if (socioIndustrial.tech == PlanetarySophistication.REGRESSED) {
            return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                  getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.regressedTech")));
        }
        if (socioIndustrial.industry == PlanetaryRating.F) {
            return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                  getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.noIndustry")));
        }
        if (socioIndustrial.output == PlanetaryRating.F) {
            return List.of(new TargetRollModifier(TargetRoll.IMPOSSIBLE,
                  getTextAt(RESOURCE_BUNDLE, "Planet.acquisition.noOutput")));
        }

        result.add(new TargetRollModifier(options.getPlanetTechAcquisitionBonus(socioIndustrial.tech),
              getFormattedTextAt(RESOURCE_BUNDLE, "Planet.acquisition.tech", socioIndustrial.tech.getName())));
        result.add(new TargetRollModifier(options.getPlanetIndustryAcquisitionBonus(socioIndustrial.industry),
              getFormattedTextAt(RESOURCE_BUNDLE, "Planet.acquisition.industry", socioIndustrial.industry.getName())));
        result.add(new TargetRollModifier(options.getPlanetOutputAcquisitionBonus(socioIndustrial.output),
              getFormattedTextAt(RESOURCE_BUNDLE, "Planet.acquisition.output", socioIndustrial.output.getName())));

        return result;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if ((null == object) || (getClass() != object.getClass())) {
            return false;
        }
        final Planet other = (Planet) object;
        return Objects.equals(id, other.id);
    }

    /** A class representing some event, possibly changing planetary information */
    public static final class PlanetaryEvent {

        @JsonProperty("date")
        public LocalDate date;
        @JsonProperty("message")
        public String message;
        @JsonProperty("name")
        public SourceableValue<String> name;
        @JsonProperty("shortName")
        public String shortName;

        @JsonProperty("faction")
        public SourceableValue<List<String>> faction;
        @JsonProperty("administration")
        public SourceableValue<List<String>> administration;
        @JsonIgnore
        public Set<Faction> factions;
        @JsonProperty("lifeForm")
        public SourceableValue<LifeForm> lifeForm;
        @JsonProperty("water")
        public SourceableValue<Integer> percentWater;
        @JsonProperty("temperature")
        public SourceableValue<Integer> temperature;
        public SourceableValue<SocioIndustrialData> socioIndustrial;
        @JsonProperty("capitalType")
        public SourceableValue<CapitalType> capitalType;
        @JsonProperty("hpg")
        public SourceableValue<HPGRating> hpg;
        @JsonProperty("pressure")
        private SourceableValue<Atmosphere> pressure;
        @JsonProperty("hiringHall")
        private SourceableValue<HiringHallLevel> hiringHall;
        @JsonProperty("atmosphere")
        private SourceableValue<AtmosphericTaint> atmosphere;
        @JsonProperty("composition")
        public SourceableValue<String> composition;
        @JsonProperty("population")
        public SourceableValue<Long> population;
        @JsonProperty("dayLength")
        public SourceableValue<Double> dayLength;
        // Events marked as "custom" are saved to scenario files and loaded from there
        @JsonInclude(JsonInclude.Include.NON_DEFAULT)
        @JsonProperty("custom")
        public boolean custom = false;

        public void copyDataFrom(PlanetaryEvent other) {
            faction = ObjectUtility.nonNull(other.faction, faction);
            administration = ObjectUtility.nonNull(other.administration, administration);
            if (null != other.faction) {
                factions = updateFactions(factions, faction.getValue(), other.faction.getValue());
            }
            hpg = ObjectUtility.nonNull(other.hpg, hpg);
            lifeForm = ObjectUtility.nonNull(other.lifeForm, lifeForm);
            message = ObjectUtility.nonNull(other.message, message);
            name = ObjectUtility.nonNull(other.name, name);
            percentWater = ObjectUtility.nonNull(other.percentWater, percentWater);
            shortName = ObjectUtility.nonNull(other.shortName, shortName);
            socioIndustrial = ObjectUtility.nonNull(other.socioIndustrial, socioIndustrial);
            capitalType = ObjectUtility.nonNull(other.capitalType, capitalType);
            hiringHall = ObjectUtility.nonNull(other.hiringHall, hiringHall);
            temperature = ObjectUtility.nonNull(other.temperature, temperature);
            pressure = ObjectUtility.nonNull(other.pressure, pressure);
            atmosphere = ObjectUtility.nonNull(other.atmosphere, atmosphere);
            composition = ObjectUtility.nonNull(other.composition, composition);
            population = ObjectUtility.nonNull(other.population, population);
            dayLength = ObjectUtility.nonNull(other.dayLength, dayLength);
            custom = (other.custom || custom);
        }

        private Set<Faction> updateFactions(Set<Faction> current, List<String> codes, List<String> otherCodes) {
            // CAW: reference equality intended
            if (codes != otherCodes) {
                current = new HashSet<>(codes.size());
                for (String code : codes) {
                    current.add(Factions.getInstance().getFaction(code));
                }
            }
            return current;
        }

        /** @return <code>true</code> if the event doesn't contain any change */
        public boolean isEmpty() {
            return (null == faction) &&
                         (null == administration) &&
                         (null == hpg) &&
                         (null == lifeForm) &&
                         (null == message) &&
                         (null == name) &&
                         (null == shortName) &&
                         (null == socioIndustrial) &&
                         (null == capitalType) &&
                         (null == temperature) &&
                         (null == pressure) &&
                         (null == atmosphere) &&
                         (null == composition) &&
                         (null == population) &&
                         (null == dayLength) &&
                         (null == hiringHall);
        }
    }

    // @FunctionalInterface in Java 8, or just use Function<PlanetaryEvent, T>
    protected interface EventGetter<T> {
        T get(PlanetaryEvent e);
    }

    /**
     * This class is used to do some additional work after a planet file is loaded with Jackson
     **/
    public static class PlanetPostLoader extends StdConverter<Planet, Planet> {

        @Override
        public Planet convert(Planet planet) {
            if (null == planet.id) {
                planet.id = planet.name.getValue();
            }

            // Fill up events
            planet.events = new TreeMap<>();
            if (null != planet.eventList) {
                for (PlanetaryEvent event : planet.eventList) {
                    if ((null != event) && (null != event.date)) {
                        planet.events.merge(event.date, event, (existing, additional) -> {
                            existing.copyDataFrom(additional);
                            return existing;
                        });
                    }
                }
                planet.eventList.clear();
            }
            planet.eventList = null;

            return planet;
        }
    }

}
