/*
 * Copyright (c) 2011 Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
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
package mekhq.campaign.mission.scenarios;

import static mekhq.campaign.force.Formation.FORMATION_NONE;

import java.io.PrintWriter;
import java.text.ParseException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.Vector;

import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.client.ui.panels.phaseDisplay.lobby.LobbyUtility;
import megamek.codeUtilities.MathUtility;
import megamek.common.board.Board;
import megamek.common.loaders.MapSettings;
import megamek.common.planetaryConditions.Atmosphere;
import megamek.common.planetaryConditions.AtmosphericTaint;
import megamek.common.planetaryConditions.BlowingSand;
import megamek.common.planetaryConditions.EMI;
import megamek.common.planetaryConditions.Fog;
import megamek.common.planetaryConditions.Light;
import megamek.common.planetaryConditions.PlanetaryConditions;
import megamek.common.planetaryConditions.Weather;
import megamek.common.planetaryConditions.Wind;
import megamek.common.units.Entity;
import megamek.logging.MMLogger;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.events.DeploymentChangedEvent;
import mekhq.campaign.force.Formation;
import mekhq.campaign.force.FormationStub;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.universe.commandGeneration.SupportCarrierDeployment;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class Scenario implements IPlayerSettings {
    private static final MMLogger LOGGER = MMLogger.create(Scenario.class);

    // Package prefixes for remapping scenario class names persisted before the organization refactoring moved the
    // scenario classes into the scenarios subpackage. See remapLegacyScenarioPackage.
    private static final String LEGACY_SCENARIO_PACKAGE = "mekhq.campaign.mission.";
    private static final String CURRENT_SCENARIO_PACKAGE = "mekhq.campaign.mission.scenarios.";

    // region Variable Declarations
    public static final int S_DEFAULT_ID = -1;

    // MapBoardType
    public static final int T_GROUND = 0;
    public static final int T_ATMOSPHERE = 1;
    public static final int T_SPACE = 2;
    private static final String[] typeNames = { "Ground", "Low Atmosphere", "Space" };

    private int boardType = T_GROUND;

    private String name;
    private ScenarioType stratConScenarioType;
    private String desc;
    private String report;
    private ScenarioStatus status;
    private boolean isCrisis;
    private LocalDate date;
    private List<Integer> subForceIds;
    private List<UUID> unitIds;
    private final List<Integer> salvageFormations;
    private final List<UUID> salvageTechs;
    private int id = S_DEFAULT_ID;
    private UUID missionId;
    private FormationStub stub;
    private boolean cloaked;

    // allow multiple loot objects for meeting different scenario objectives
    private List<Loot> loots;

    private List<ScenarioObjective> scenarioObjectives;

    /** Scenario Deployment Limits **/
    ScenarioDeploymentLimit deploymentLimit;

    /** Lists of enemy forces **/
    protected List<BotForce> botForces;
    protected List<BotForceStub> botForcesStubs;

    // linked Interception Scenario
    private int linkedScenarioID;

    // stores external id of bot forces
    private Map<String, Entity> externalIDLookup;

    /** map generation variables **/
    private int mapSizeX;
    private int mapSizeY;
    // map can be used to represent both fixed and random maps
    private String map;
    private boolean usingFixedMap;

    /** planetary conditions parameters **/
    protected Light light;
    protected Weather weather;
    protected Wind wind;
    protected Fog fog;
    protected Atmosphere atmosphere;
    protected AtmosphericTaint atmosphericTaint;
    private int temperature;
    protected float gravity;
    private EMI emi;
    private BlowingSand blowingSand;
    private boolean shiftWindDirection;
    private boolean shiftWindStrength;
    private Wind maxWindStrength;
    private Wind minWindStrength;

    // player deployment information
    private int startingPos;
    private int startOffset;
    private int startWidth;
    private int startingAnyNWx;
    private int startingAnyNWy;
    private int startingAnySEx;
    private int startingAnySEy;

    private boolean hasTrack;

    /**
     * For StratCon scenarios spawned on a road hex: the hex directions (0-5) in which the sector road leaves this hex.
     * Used at launch to trace roads onto the generated battle map so they line up with the sector road network. Empty
     * for scenarios not on a road.
     */
    private List<Integer> stratConRoadEntryEdges = new ArrayList<>();

    /**
     * For StratCon scenarios: whether this hex borders open water (coast, lakeshore, or riverbank). Used at launch to
     * bias the generated battle map toward including water.
     */
    private boolean stratConWaterAdjacent;

    /**
     * For StratCon scenarios: whether this hex holds a city, which sits on top of any base terrain. Used at launch to
     * lay an appropriately-sized urban area onto the generated battle map. {@link #stratConUrbanization} scales it.
     */
    private boolean stratConUrban;

    /**
     * For StratCon scenarios on a city hex: how built-up the settlement is, 0.0 (hamlet) to 1.0 (dense metropolis),
     * derived from the sector's population/urban profile. Scales the urban area laid onto the battle map.
     */
    private double stratConUrbanization;

    // Stores combinations of units and the transports they are assigned to
    private final Map<UUID, List<UUID>> playerTransportLinkages;
    // endregion Variable Declarations

    public Scenario() {
        this(null);
    }

    public Scenario(String name) {
        this.name = name;
        stratConScenarioType = ScenarioType.NONE;
        desc = "";
        report = "";
        setStatus(ScenarioStatus.CURRENT);
        isCrisis = false;
        date = null;
        subForceIds = new ArrayList<>();
        unitIds = new ArrayList<>();
        salvageFormations = new ArrayList<>();
        salvageTechs = new ArrayList<>();
        loots = new ArrayList<>();
        scenarioObjectives = new ArrayList<>();
        playerTransportLinkages = new HashMap<>();
        botForces = new ArrayList<>();
        botForcesStubs = new ArrayList<>();
        externalIDLookup = new HashMap<>();
        linkedScenarioID = 0;

        light = Light.DAY;
        weather = Weather.CLEAR;
        wind = Wind.CALM;
        fog = Fog.FOG_NONE;
        atmosphere = Atmosphere.STANDARD;
        atmosphericTaint = AtmosphericTaint.BREATHABLE;
        temperature = 25;
        gravity = (float) 1.0;
        emi = EMI.EMI_NONE;
        blowingSand = BlowingSand.BLOWING_SAND_NONE;
        shiftWindDirection = false;
        shiftWindStrength = false;
        maxWindStrength = Wind.TORNADO_F4;
        minWindStrength = Wind.CALM;

        startingPos = Board.START_ANY;
        startOffset = 0;
        startWidth = 3;
        startingAnyNWx = Entity.STARTING_ANY_NONE;
        startingAnyNWy = Entity.STARTING_ANY_NONE;
        startingAnySEx = Entity.STARTING_ANY_NONE;
        startingAnySEy = Entity.STARTING_ANY_NONE;

        hasTrack = false;
        stratConRoadEntryEdges = new ArrayList<>();
        stratConWaterAdjacent = false;
        stratConUrban = false;
        stratConUrbanization = 0.0;
    }

    public String getName() {
        return name;
    }

    /**
     * Returns the name of this object as an HTML hyperlink.
     *
     * <p>The hyperlink is formatted with a "SCENARIO:" protocol prefix followed by the object's ID. This allows UI
     * components that support HTML to render the name as a clickable link, which can be used to navigate to or focus on
     * this specific object when clicked.</p>
     *
     * @return An HTML formatted string containing the object's name as a hyperlink with its ID
     *
     * @author Illiani
     * @since 0.50.05
     */
    public String getHyperlinkedName() {
        return String.format("<a href='SCENARIO:%s'>%s</a>", getId(), getName());
    }

    public void setName(String n) {
        this.name = n;
    }

    public ScenarioType getStratConScenarioType() {
        return stratConScenarioType;
    }

    public void setStratConScenarioType(ScenarioType type) {
        this.stratConScenarioType = type;
    }

    public String getDescription() {
        return desc;
    }

    public void setDesc(String d) {
        this.desc = d;
    }

    public String getReport() {
        return report;
    }

    public void setReport(String r) {
        this.report = r;
    }

    public ScenarioStatus getStatus() {
        return status;
    }

    public void setStatus(final ScenarioStatus status) {
        this.status = status;
    }

    public boolean isCrisis() {
        return isCrisis;
    }

    public void setIsCrisis(final boolean isCrisis) {
        this.isCrisis = isCrisis;
    }

    public @Nullable LocalDate getDate() {
        return date;
    }

    public void setDate(final @Nullable LocalDate date) {
        this.date = date;
    }

    public int getLinkedScenario() {
        return linkedScenarioID;
    }

    public void setLinkedScenarioID(int ScenarioID) {
        linkedScenarioID = ScenarioID;
    }

    public boolean hasObjectives() {
        return (scenarioObjectives != null) && !scenarioObjectives.isEmpty();
    }

    public List<ScenarioObjective> getScenarioObjectives() {
        return scenarioObjectives;
    }

    public void setScenarioObjectives(List<ScenarioObjective> scenarioObjectives) {
        this.scenarioObjectives = scenarioObjectives;
    }

    /**
     * This indicates that the scenario should not be displayed in the briefing tab.
     */
    public boolean isCloaked() {
        return cloaked;
    }

    public void setCloaked(boolean cloaked) {
        this.cloaked = cloaked;
    }

    @Override
    public int getStartingPos() {
        return startingPos;
    }

    @Override
    public void setStartingPos(int start) {
        this.startingPos = start;
    }

    @Override
    public int getStartOffset() {
        return startOffset;
    }

    @Override
    public void setStartOffset(int startOffset) {
        this.startOffset = startOffset;
    }

    @Override
    public int getStartWidth() {
        return startWidth;
    }

    @Override
    public void setStartWidth(int startWidth) {
        this.startWidth = startWidth;
    }

    @Override
    public int getStartingAnyNWx() {
        return startingAnyNWx;
    }

    @Override
    public void setStartingAnyNWx(int startingAnyNWx) {
        this.startingAnyNWx = startingAnyNWx;
    }

    @Override
    public int getStartingAnyNWy() {
        return startingAnyNWy;
    }

    @Override
    public void setStartingAnyNWy(int startingAnyNWy) {
        this.startingAnyNWy = startingAnyNWy;
    }

    @Override
    public int getStartingAnySEx() {
        return startingAnySEx;
    }

    @Override
    public void setStartingAnySEx(int startingAnySEx) {
        this.startingAnySEx = startingAnySEx;
    }

    @Override
    public int getStartingAnySEy() {
        return startingAnySEy;
    }

    @Override
    public void setStartingAnySEy(int startingAnySEy) {
        this.startingAnySEy = startingAnySEy;
    }

    public void setBoardType(int boardType) {
        this.boardType = boardType;
    }

    public int getBoardType() {
        return boardType;
    }

    public int getMapSizeX() {
        return mapSizeX;
    }

    public void setMapSizeX(int mapSizeX) {
        this.mapSizeX = mapSizeX;
    }

    public int getMapSizeY() {
        return mapSizeY;
    }

    public void setMapSizeY(int mapSizeY) {
        this.mapSizeY = mapSizeY;
    }

    public String getMap() {
        return map;
    }

    public void setMap(String map) {
        this.map = map;
    }

    public String getMapForDisplay() {
        if (!isUsingFixedMap()) {
            return getMap();
        } else {
            MapSettings ms = MapSettings.getInstance();
            return LobbyUtility.cleanBoardName(getMap(), ms);
        }
    }

    public boolean isUsingFixedMap() {
        return usingFixedMap;
    }

    public void setUsingFixedMap(boolean usingFixedMap) {
        this.usingFixedMap = usingFixedMap;
    }

    public Light getLight() {
        return light;
    }

    public void setLight(Light light) {
        this.light = light;
    }

    public Weather getWeather() {
        return weather;
    }

    public void setWeather(Weather weather) {
        this.weather = weather;
    }

    public Wind getWind() {
        return wind;
    }

    public void setWind(Wind wind) {
        this.wind = wind;
    }

    public Fog getFog() {
        return fog;
    }

    public void setFog(Fog fog) {
        this.fog = fog;
    }

    public Atmosphere getAtmosphere() {
        return atmosphere;
    }

    public void setAtmosphere(Atmosphere atmosphere) {
        this.atmosphere = atmosphere;
    }

    /**
     * @return how safe the air is to breathe where this scenario is fought, never {@code null}
     */
    public AtmosphericTaint getAtmosphericTaint() {
        return atmosphericTaint;
    }

    /**
     * @param atmosphericTaint the air to fight this scenario in, or {@code null} for breathable air. A scenario
     *       always has some air recorded, because {@link #writeToXML(java.io.PrintWriter, int)} asks it for the name
     *       to save.
     */
    public void setAtmosphericTaint(@Nullable AtmosphericTaint atmosphericTaint) {
        this.atmosphericTaint = Objects.requireNonNullElse(atmosphericTaint, AtmosphericTaint.BREATHABLE);
    }

    public int getTemperature() {
        return temperature;
    }

    public void setTemperature(int temperature) {
        this.temperature = temperature;
    }

    public float getGravity() {
        return gravity;
    }

    public void setGravity(float gravity) {
        this.gravity = gravity;
    }

    public void setEMI(EMI emi) {
        this.emi = emi;
    }

    public EMI getEMI() {
        return emi;
    }

    public void setBlowingSand(BlowingSand blow) {
        this.blowingSand = blow;
    }

    public BlowingSand getBlowingSand() {
        return blowingSand;
    }

    public boolean canWindShiftDirection() {
        return shiftWindDirection;
    }

    public void setShiftWindDirection(boolean b) {
        this.shiftWindDirection = b;
    }

    public boolean canWindShiftStrength() {
        return shiftWindStrength;
    }

    public void setShiftWindStrength(boolean b) {
        this.shiftWindStrength = b;
    }

    public Wind getMaxWindStrength() {
        return maxWindStrength;
    }

    public void setMaxWindStrength(Wind strength) {
        this.maxWindStrength = strength;
    }

    public Wind getMinWindStrength() {
        return minWindStrength;
    }

    public void setMinWindStrength(Wind strength) {
        this.minWindStrength = strength;
    }

    /**
     * Create a PlanetaryConditions object from variables
     *
     * @return PlanetaryConditions object
     */
    public PlanetaryConditions createPlanetaryConditions() {
        PlanetaryConditions planetaryConditions = new PlanetaryConditions();
        planetaryConditions.setLight(getLight());
        planetaryConditions.setWeather(getWeather());
        planetaryConditions.setWind(getWind());
        planetaryConditions.setFog(getFog());
        planetaryConditions.setAtmosphere(getAtmosphere());
        planetaryConditions.setAtmosphericTaint(getAtmosphericTaint());
        planetaryConditions.setTemperature(getTemperature());
        planetaryConditions.setGravity(getGravity());
        planetaryConditions.setEMI(getEMI());
        planetaryConditions.setBlowingSand(getBlowingSand());
        planetaryConditions.setShiftingWindDirection(canWindShiftDirection());
        planetaryConditions.setShiftingWindStrength(canWindShiftStrength());
        planetaryConditions.setWindMax(getMaxWindStrength());
        planetaryConditions.setWindMin(getMinWindStrength());

        return planetaryConditions;
    }

    /**
     * Read the values from a PlanetaryConditions object into the Scenario variables for planetary conditions. This is
     * necessary because MekHQ has XML and MegaMek doesn't.
     *
     * @param planetaryConditions A PlanetaryConditions object
     */
    public void readPlanetaryConditions(PlanetaryConditions planetaryConditions) {
        this.setLight(planetaryConditions.getLight());
        this.setWeather(planetaryConditions.getWeather());
        this.setWind(planetaryConditions.getWind());
        this.setFog(planetaryConditions.getFog());
        this.setAtmosphere(planetaryConditions.getAtmosphere());
        this.setAtmosphericTaint(planetaryConditions.getAtmosphericTaint());
        this.setTemperature(planetaryConditions.getTemperature());
        this.setGravity(planetaryConditions.getGravity());
        this.setEMI(planetaryConditions.getEMI());
        this.setBlowingSand(planetaryConditions.getBlowingSand());
        this.setShiftWindDirection(planetaryConditions.shiftingWindDirection());
        this.setShiftWindStrength(planetaryConditions.shiftingWindStrength());
        this.setMaxWindStrength(planetaryConditions.getWindMax());
        this.setMinWindStrength(planetaryConditions.getWindMin());
    }

    public ScenarioDeploymentLimit getDeploymentLimit() {
        return deploymentLimit;
    }

    public void setDeploymentLimit(ScenarioDeploymentLimit limit) {
        this.deploymentLimit = limit;
    }

    public Map<UUID, List<UUID>> getPlayerTransportLinkages() {
        return playerTransportLinkages;
    }

    /**
     * Adds a transport-cargo pair to the internal transport relationship store.
     *
     * @param transportId the UUID of the transport object
     * @param cargoId     the UUID of the cargo being transported
     */
    public void addPlayerTransportRelationship(UUID transportId, UUID cargoId) {
        if (!playerTransportLinkages.containsKey(transportId)) {
            playerTransportLinkages.put(transportId, new ArrayList<>());
        }

        playerTransportLinkages.get(transportId).add(cargoId);
    }

    public int getId() {
        return id;
    }

    public void setId(int i) {
        this.id = i;
    }

    public @Nullable UUID getMissionId() {
        return missionId;
    }

    public void setMissionId(@Nullable UUID i) {
        this.missionId = i;
    }

    public List<Integer> getForceIDs() {
        return subForceIds;
    }

    public Formation getForces(Campaign campaign) {
        Formation formation = new Formation("Assigned Forces");
        for (int subid : subForceIds) {
            Formation sub = campaign.getPlayerForce().getFormation(subid);
            if (null != sub) {
                formation.addSubFormation(sub, false);
            }
        }
        for (UUID uid : unitIds) {
            formation.addUnit(uid);
        }
        return formation;
    }

    public List<Integer> getSalvageFormations() {
        return new ArrayList<>(salvageFormations);
    }

    public void removeSalvageFormation(List<Integer> forceIds) {
        salvageFormations.removeAll(forceIds);
    }

    public void addSalvageFormation(int forceId) {
        if (!salvageFormations.contains(forceId)) {
            salvageFormations.add(forceId);
        }
    }

    public void clearSalvageFormations() {
        salvageFormations.clear();
    }

    public List<UUID> getSalvageTechs() {
        return new ArrayList<>(salvageTechs);
    }

    public void addSalvageTech(UUID personId) {
        if (!salvageTechs.contains(personId)) {
            salvageTechs.add(personId);
        }
    }

    public void removeSalvageTechs(List<UUID> personIds) {
        salvageTechs.removeAll(personIds);
    }

    public void clearSalvageTechs() {
        salvageTechs.clear();
    }

    /**
     * Gets the IDs of units deployed to this scenario individually.
     */
    public List<UUID> getIndividualUnitIDs() {
        return unitIds;
    }

    public void addForces(int fid) {
        subForceIds.add(fid);
    }

    public void addUnit(UUID uid) {
        unitIds.add(uid);
    }

    public boolean containsPlayerUnit(UUID uid) {
        return unitIds.contains(uid);
    }

    public void removeUnit(UUID uid) {
        int idx = -1;
        for (int i = 0; i < unitIds.size(); i++) {
            if (uid.equals(unitIds.get(i))) {
                idx = i;
                break;
            }
        }
        if (idx > -1) {
            unitIds.remove(idx);
        }
    }

    public void removeFormation(int fid) {
        List<Integer> toRemove = new ArrayList<>();
        for (Integer subForceId : subForceIds) {
            if (fid == subForceId) {
                toRemove.add(subForceId);
            }
        }
        subForceIds.removeAll(toRemove);
    }

    public void clearAllFormationsAndPersonnel(Campaign campaign) {
        for (int fid : subForceIds) {
            Formation f = campaign.getPlayerForce().getFormation(fid);
            if (null != f) {
                f.clearScenarioIds(campaign);
                MekHQ.triggerEvent(new DeploymentChangedEvent(f, this));
            }
        }
        for (UUID uid : unitIds) {
            Unit u = campaign.getUnit(uid);
            if (null != u) {
                u.undeploy();
                MekHQ.triggerEvent(new DeploymentChangedEvent(u, this));
            }
        }
        subForceIds = new ArrayList<>();
        unitIds = new ArrayList<>();
    }

    /**
     * Converts this scenario to a stub
     */
    public void convertToStub(final Campaign campaign, final ScenarioStatus status) {
        setStatus(status);
        clearAllFormationsAndPersonnel(campaign);
        generateStub(campaign);
    }

    public void generateStub(Campaign c) {
        stub = new FormationStub(getForces(c), c);
        for (BotForce bf : botForces) {
            botForcesStubs.add(bf.generateStub(c));
        }
        botForces.clear();
    }

    public FormationStub getForceStub() {
        return stub;
    }

    public boolean isAssigned(Unit unit, Campaign campaign) {
        for (UUID uid : getForces(campaign).getAllUnits(true)) {
            if (uid.equals(unit.getId())) {
                return true;
            }
        }
        return false;
    }

    public List<BotForce> getBotForces() {
        return botForces;
    }

    public void setBotForces(List<BotForce> bf) {
        botForces = bf;
    }

    public void addBotForce(BotForce botForce, Campaign c) {
        botForces.add(botForce);

        // put all bot units into the external ID lookup.
        for (Entity entity : botForce.getFullEntityList(c)) {
            getExternalIDLookup().put(entity.getExternalIdAsString(), entity);
        }
    }

    public BotForce getBotForce(int i) {
        return botForces.get(i);
    }

    public void removeBotForce(int i) {
        botForces.remove(i);
    }

    public int getNumBots() {
        return getStatus().isCurrent() ? botForces.size() : botForcesStubs.size();
    }

    public List<BotForceStub> getBotForcesStubs() {
        return botForcesStubs;
    }

    /**
     * Get a List of all traitor Units in this scenario. This function just combines the results from
     * BotForce#getTraitorUnits across all BotForces.
     *
     * @param c - A Campaign pointer
     *
     * @return a List of traitor Units
     */
    public List<Unit> getTraitorUnits(Campaign c) {
        List<Unit> traitorUnits = new ArrayList<>();
        for (BotForce bf : botForces) {
            traitorUnits.addAll(bf.getTraitorUnits(c));
        }
        return traitorUnits;
    }

    /**
     * Tests whether a given entity is a traitor in this Scenario by checking external id values. This should also be
     * usable against entities that are ejected pilots from the original traitor entity.
     *
     * @param en a MegaMek Entity
     * @param c  a Campaign pointer
     *
     * @return a boolean indicating whether this entity is a traitor in this Scenario.
     */
    public boolean isTraitor(Entity en, Campaign c) {
        if ("-1".equals(en.getExternalIdAsString())) {
            return false;
        }
        UUID id = UUID.fromString(en.getExternalIdAsString());
        for (Unit u : getTraitorUnits(c)) {
            if (u.getId().equals(id)) {
                return true;
            }
        }
        // also make sure that the crew's external id does not match a traitor in
        // case of ejected pilots
        return (null != en.getCrew()) &&
                     !"-1".equals(en.getCrew().getExternalIdAsString()) &&
                     isTraitor(UUID.fromString(en.getCrew().getExternalIdAsString()));
    }

    /**
     * Given a Person's id, is that person a traitor in this Scenario
     *
     * @param personId - a UUID giving a person's id in the campaign
     *
     * @return a boolean indicating if this person is a traitor in the Scenario
     */
    public boolean isTraitor(UUID personId) {
        for (BotForce bf : botForces) {
            if (bf.getTraitorPersons().contains(personId)) {
                return true;
            }
        }
        return false;
    }

    public Map<String, Entity> getExternalIDLookup() {
        return externalIDLookup;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public void setExternalIDLookup(HashMap<String, Entity> externalIDLookup) {
        this.externalIDLookup = externalIDLookup;
    }

    /**
     * Determines whether a unit is eligible to deploy to the scenario. If a ScenarioDeploymentLimit is present the unit
     * type will be checked to make sure it is valid. The function also checks to see if the unit is a traitor unit
     * which will disallow deployment.
     *
     * @param unit     - The Unit to be deployed
     * @param campaign - a pointer to the Campaign
     *
     * @return true if the unit is eligible, otherwise false
     */
    public boolean canDeploy(Unit unit, Campaign campaign) {
        // A stale formation entry has nothing to deploy, so it doesn't stop the rest of the formation.
        if (unit == null) {
            return true;
        }
        if (unit.isCarrier() && !SupportCarrierDeployment.isAllowed(this)) {
            return false;
        }
        // Scenarios are fought by the main force, so a unit kept elsewhere or still travelling can't join one.
        if ((campaign != null) && LocationUtils.isAwayFromMainForce(unit, campaign)) {
            return false;
        }
        // first check to see if this unit is a traitor unit
        for (BotForce bf : botForces) {
            if (bf.isTraitor(unit)) {
                return false;
            }
        }
        // now check deployment limits
        if ((null != deploymentLimit) && (null != unit.getEntity())) {
            return deploymentLimit.isAllowedType(unit.getEntity().getUnitType());
        }
        return true;
    }

    /**
     * Determines whether a list of units is eligible to deploy to the scenario.
     *
     * @param units    - a Vector made up of Units to be deployed
     * @param campaign - a pointer to the Campaign
     *
     * @return true if all units in the list are eligible, otherwise false
     */
    public boolean canDeployUnits(Vector<Unit> units, Campaign campaign) {
        int additionalQuantity = 0;
        for (Unit unit : units) {
            if (!canDeploy(unit, campaign)) {
                return false;
            }
            if (null != deploymentLimit) {
                additionalQuantity += deploymentLimit.getUnitQuantity(unit);
            }
        }
        if (null != deploymentLimit) {
            return (deploymentLimit.getCurrentQuantity(this, campaign) + additionalQuantity) <=
                         deploymentLimit.getQuantityCap(campaign);
        }
        return true;
    }

    /**
     * Determines whether a list of forces is eligible to deploy to the scenario.
     *
     * @param formations list of forces
     * @param c          the campaign that the forces are part of
     *
     * @return true if all units in all forces in the list are eligible, otherwise false
     */
    public boolean canDeployForces(Vector<Formation> formations, Campaign c) {
        int additionalQuantity = 0;
        for (Formation formation : formations) {
            // A formation that holds only carriers would deploy nobody, so it is not offered at all.
            if (SupportCarrierDeployment.deploysNothing(c, formation, this)) {
                return false;
            }
            // Likewise a formation whose fighting units are all away from the main force.
            if (formation.isAwayFromMainForce(c)) {
                return false;
            }
            Vector<UUID> units = formation.getAllUnits(false);
            for (UUID id : units) {
                Unit unit = c.getUnit(id);
                // A carrier under this formation is left behind rather than refusing the whole formation.
                if ((unit != null) && unit.isCarrier() && !SupportCarrierDeployment.isAllowed(this)) {
                    continue;
                }
                // So is a unit away from the main force.
                if ((unit != null) && LocationUtils.isAwayFromMainForce(unit, c)) {
                    continue;
                }
                if (!canDeploy(unit, c)) {
                    return false;
                }
            }
            if (null != deploymentLimit) {
                additionalQuantity += deploymentLimit.getForceQuantity(formation, c);
            }
        }
        if (null != deploymentLimit) {
            return (deploymentLimit.getCurrentQuantity(this, c) + additionalQuantity) <=
                         deploymentLimit.getQuantityCap(c);
        }
        return true;
    }

    public boolean includesRequiredPersonnel(Campaign c) {
        if (null == deploymentLimit) {
            return true;
        } else {
            return deploymentLimit.checkRequiredPersonnel(this, c);
        }

    }

    public boolean includesRequiredUnits(Campaign c) {
        if (null == deploymentLimit) {
            return true;
        } else {
            return deploymentLimit.checkRequiredUnits(this, c);
        }

    }

    /**
     * Determines whether this scenario can be started now. The base implementation applies only the readiness checks in
     * {@link #canPrepareScenario(Campaign)}; subclasses may override it to impose additional restrictions, such as
     * requiring the current date to match the scenario's scheduled date (see {@link AtBScenario}).
     *
     * @param c the campaign this scenario belongs to
     *
     * @return {@code true} if the scenario can be started
     */
    public boolean canStartScenario(Campaign c) {
        return canPrepareScenario(c);
    }

    /**
     * Determines whether this scenario is ready for deployment preparation: it is current, has a deployed force, and
     * meets its required personnel and unit constraints.
     *
     * <p>This readiness check intentionally excludes any date-based restriction. In the base {@link Scenario}
     * implementation {@link #canStartScenario(Campaign)} simply delegates to this method, but subclasses such as
     * {@link AtBScenario} may override {@code canStartScenario} to additionally require that the scenario be launched
     * on its scheduled date. Because {@code canPrepareScenario} never applies such a restriction, it is suitable for
     * gating preparation actions (adjusting the deployment, exporting or printing the assigned force) that players
     * should be able to perform ahead of the scenario's date.</p>
     *
     * @param c the campaign this scenario belongs to
     *
     * @return {@code true} if the scenario is current and its deployment requirements are met
     */
    public boolean canPrepareScenario(Campaign c) {

        if (!getStatus().isCurrent()) {
            return false;
        }
        if (getForces(c).getAllUnits(false).isEmpty()) {
            return false;
        }
        if (!includesRequiredPersonnel(c)) {
            return false;
        }
        return includesRequiredUnits(c);
    }

    public void writeToXML(final PrintWriter pw, int indent) {
        indent = writeToXMLBegin(pw, indent);
        writeToXMLEnd(pw, indent);
    }

    protected int writeToXMLBegin(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "scenario", "id", id, "type", getClass());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "name", getName());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "stratConScenarioType", stratConScenarioType.name());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "desc", desc);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "report", report);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "startingPos", startingPos);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "startOffset", startOffset);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "startWidth", startWidth);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "startingAnyNWx", startingAnyNWx);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "startingAnyNWy", startingAnyNWy);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "startingAnySEx", startingAnySEx);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "startingAnySEy", startingAnySEy);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "status", getStatus().name());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "isCrisis", isCrisis);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "id", id);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "linkedScenarioID", linkedScenarioID);
        if (null != stub) {
            stub.writeToXML(pw, indent);
        } else {
            // only bother writing out objectives for active scenarios
            if (hasObjectives()) {
                for (ScenarioObjective objective : this.scenarioObjectives) {
                    objective.Serialize(pw);
                }
            }
        }

        if (null != deploymentLimit) {
            deploymentLimit.writeToXML(pw, indent);
        }

        if (!botForces.isEmpty() && getStatus().isCurrent()) {
            for (BotForce botForce : botForces) {
                botForce.writeToXML(pw, indent);
            }
        }

        if (!botForcesStubs.isEmpty()) {
            for (BotForceStub botStub : botForcesStubs) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "botForceStub", "name", botStub.name());
                for (String entity : botStub.entityList()) {
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "entityStub", entity);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "botForceStub");
            }
        }

        if (!loots.isEmpty() && getStatus().isCurrent()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "loots");
            for (Loot l : loots) {
                l.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "loots");
        }

        if (!salvageFormations.isEmpty() && getStatus().isCurrent()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "salvageFormations");
            for (Integer forceId : salvageFormations) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "salvageFormation", forceId);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "salvageFormations");
        }

        if (!salvageTechs.isEmpty() && getStatus().isCurrent()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "salvageTechs");
            for (UUID techId : salvageTechs) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "salvageTech", techId);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "salvageTechs");
        }

        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "date", date);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "cloaked", isCloaked());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "boardType", boardType);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "hasTrack", hasTrack);
        if (!stratConRoadEntryEdges.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "stratConRoadEntryEdges",
                  String.join(",", stratConRoadEntryEdges.stream().map(String::valueOf).toList()));
        }
        if (stratConWaterAdjacent) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "stratConWaterAdjacent", true);
        }
        if (stratConUrban) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "stratConUrban", true);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "stratConUrbanization", stratConUrbanization);
        }
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "usingFixedMap", isUsingFixedMap());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "mapSize", mapSizeX, mapSizeY);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "map", map);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "light", light.ordinal());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "weather", weather.ordinal());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "wind", wind.ordinal());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "fog", fog.ordinal());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "temperature", temperature);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "atmosphere", atmosphere.ordinal());
        // Written by name rather than ordinal so that adding or reordering a taint cannot silently turn every
        // saved scenario into a different atmosphere.
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "atmosphericTaint", atmosphericTaint.getExternalId());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "gravity", gravity);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "emi", emi.isEMI());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "blowingSand", blowingSand.isBlowingSand());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "shiftWindDirection", shiftWindDirection);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "shiftWindStrength", shiftWindStrength);
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "maxWindStrength", maxWindStrength.ordinal());
        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "minWindStrength", minWindStrength.ordinal());
        return indent;
    }

    protected void writeToXMLEnd(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, indent, "scenario");
    }

    protected void loadFieldsFromXmlNode(final Node wn, final Version version, final Campaign campaign)
          throws ParseException {
        // Do nothing
    }

    public static Scenario generateInstanceFromXML(Node wn, Campaign c, Version version) {
        Scenario retVal = null;
        NamedNodeMap attrs = wn.getAttributes();
        Node classNameNode = attrs.getNamedItem("type");
        String className = remapLegacyScenarioPackage(classNameNode.getTextContent());

        try {
            // Instantiate the correct child class, and call its parsing function.
            if (className.equals(AtBScenario.class.getName())) {
                // Saves written when AtBScenarios were all one class store the subtype in a <battleType> tag. The
                // per-type scenario classes those resolved to were retired with legacy AtB scenario generation, so
                // there is nothing left to instantiate - the scenario is dropped rather than half-loaded. StratCon
                // scenarios are unaffected: they persist their own concrete class name.
                LOGGER.info("Skipping a legacy AtB scenario: this scenario type is no longer supported.");
                return null;
            } else {
                retVal = (Scenario) Class.forName(className).getDeclaredConstructor().newInstance();
            }

            retVal.loadFieldsFromXmlNode(wn, version, c);
            retVal.scenarioObjectives = new ArrayList<>();

            // Okay, now load Part-specific fields!
            NodeList nl = wn.getChildNodes();

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);

                if (wn2.getNodeName().equalsIgnoreCase("name")) {
                    retVal.setName(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("stratConScenarioType")) {
                    retVal.setStratConScenarioType(ScenarioType.parseFromString(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("status")) {
                    retVal.setStatus(ScenarioStatus.parseFromString(wn2.getTextContent().trim()));
                } else if (wn2.getNodeName().equalsIgnoreCase("isCrisis")) {
                    retVal.setIsCrisis(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (wn2.getNodeName().equalsIgnoreCase("id")) {
                    retVal.id = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("desc")) {
                    retVal.setDesc(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("report")) {
                    retVal.setReport(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("formationStub") || wn2.getNodeName().equalsIgnoreCase(
                      "forceStub")) {
                    retVal.stub = FormationStub.generateInstanceFromXML(wn2, version);
                } else if (wn2.getNodeName().equalsIgnoreCase("linkedScenarioID")) {
                    retVal.linkedScenarioID = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("date")) {
                    retVal.date = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("cloaked")) {
                    retVal.cloaked = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("loots")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("loot")) {
                            // Error condition of sorts!
                            LOGGER.error("Unknown node type not loaded in techUnitIds nodes: {}", wn3.getNodeName());
                            continue;
                        }
                        Loot loot = Loot.generateInstanceFromXML(wn3, c, version);
                        retVal.loots.add(loot);
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("salvageFormations") ||
                                 wn2.getNodeName().equalsIgnoreCase(
                                       "salvageForces")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("salvageFormation") &&
                                  !wn3.getNodeName().equalsIgnoreCase(
                                        "salvageForce")) {
                            // Error condition of sorts!
                            LOGGER.error("Unknown node type loaded in salveFormations nodes: {}", wn3.getNodeName());
                            continue;
                        }
                        // We need to use this method, as it includes additional safeties
                        retVal.addSalvageFormation(MathUtility.parseInt(wn3.getTextContent().trim(), FORMATION_NONE));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("salvageTechs")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("salvageTech")) {
                            // Error condition of sorts!
                            LOGGER.error("Unknown node type loaded in salvageTechs nodes: {}", wn3.getNodeName());
                            continue;
                        }
                        // We need to use this method, as it includes additional safeties
                        retVal.addSalvageTech(UUID.fromString(wn3.getTextContent().trim()));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase(ScenarioObjective.ROOT_XML_ELEMENT_NAME)) {
                    retVal.getScenarioObjectives().add(ScenarioObjective.Deserialize(wn2));
                } else if (wn2.getNodeName().equalsIgnoreCase("botForceStub")) {
                    String name = MHQXMLUtility.unEscape(wn2.getAttributes().getNamedItem("name").getTextContent());
                    List<String> stub = getEntityStub(wn2);
                    int teamValue = 1;
                    Node team = wn2.getAttributes().getNamedItem("team");
                    if (team != null) {
                        teamValue = Integer.parseInt(MHQXMLUtility.unEscape(team.getTextContent()));
                    } else if (retVal.getStatus().isCurrent()) {
                        // Campaigns <50.05 won't have 'team' recorded, so we need to use a fallback value.
                        // The value is equal to 'Allied' which means the scenario will inherit the pre-change behavior
                        LOGGER.info("Scenario {} predates Blind Drop changes. Using fallback team of 1.",
                              retVal.getName());
                    }
                    retVal.botForcesStubs.add(new BotForceStub(name, stub, teamValue));
                } else if (wn2.getNodeName().equalsIgnoreCase("botForce")) {
                    BotForce bf = new BotForce();
                    try {
                        bf.setFieldsFromXmlNode(wn2, version, c);
                    } catch (Exception e) {
                        LOGGER.error("Error loading bot force in scenario", e);
                        bf = null;
                    }

                    if (bf != null) {
                        retVal.addBotForce(bf, c);
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("scenarioDeploymentLimit")) {
                    retVal.deploymentLimit = ScenarioDeploymentLimit.generateInstanceFromXML(wn2, c, version);
                } else if (wn2.getNodeName().equalsIgnoreCase("usingFixedMap")) {
                    retVal.setUsingFixedMap(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (wn2.getNodeName().equalsIgnoreCase("boardType")) {
                    retVal.boardType = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("hasTrack")) {
                    retVal.hasTrack = Boolean.parseBoolean(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("stratConRoadEntryEdges")) {
                    String raw = wn2.getTextContent().trim();
                    retVal.stratConRoadEntryEdges = new ArrayList<>();
                    if (!raw.isEmpty()) {
                        for (String token : raw.split(",")) {
                            retVal.stratConRoadEntryEdges.add(Integer.parseInt(token.trim()));
                        }
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("stratConWaterAdjacent")) {
                    retVal.stratConWaterAdjacent = Boolean.parseBoolean(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("stratConUrban")) {
                    retVal.stratConUrban = Boolean.parseBoolean(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("stratConUrbanization")) {
                    retVal.stratConUrbanization = Double.parseDouble(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("mapSize")) {
                    String[] xy = wn2.getTextContent().split(",");
                    retVal.mapSizeX = Integer.parseInt(xy[0]);
                    retVal.mapSizeY = Integer.parseInt(xy[1]);
                } else if (wn2.getNodeName().equalsIgnoreCase("map")) {
                    retVal.map = wn2.getTextContent().trim();
                } else if (wn2.getNodeName().equalsIgnoreCase("start") ||
                                 wn2.getNodeName().equalsIgnoreCase("startingPos")) {
                    retVal.startingPos = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("startOffset")) {
                    retVal.startOffset = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("startWidth")) {
                    retVal.startWidth = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("startingAnyNWx")) {
                    retVal.startingAnyNWx = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("startingAnyNWy")) {
                    retVal.startingAnyNWy = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("startingAnySEx")) {
                    retVal.startingAnySEx = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("startingAnySEy")) {
                    retVal.startingAnySEy = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("light")) {
                    retVal.light = Light.getLight(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("weather")) {
                    retVal.weather = Weather.getWeather(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("wind")) {
                    retVal.wind = Wind.getWind(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("fog")) {
                    retVal.fog = Fog.getFog(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("atmosphere")) {
                    retVal.atmosphere = Atmosphere.getAtmosphere(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("atmosphericTaint")) {
                    // Absent from scenarios saved before tainted air existed; those default to breathable, which is
                    // what getAtmosphericTaint() falls back to when the tag is not present at all.
                    retVal.atmosphericTaint = AtmosphericTaint.getAtmosphericTaint(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("temperature")) {
                    retVal.temperature = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("gravity")) {
                    retVal.gravity = Float.parseFloat(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("emi")) {
                    retVal.emi = Boolean.parseBoolean(wn2.getTextContent()) ? EMI.EMI : EMI.EMI_NONE;
                } else if (wn2.getNodeName().equalsIgnoreCase("blowingSand")) {
                    retVal.blowingSand = Boolean.parseBoolean(wn2.getTextContent()) ?
                                               BlowingSand.BLOWING_SAND :
                                               BlowingSand.BLOWING_SAND_NONE;
                } else if (wn2.getNodeName().equalsIgnoreCase("shiftWindDirection")) {
                    retVal.shiftWindDirection = Boolean.parseBoolean(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("shiftWindStrength")) {
                    retVal.shiftWindStrength = Boolean.parseBoolean(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("maxWindStrength")) {
                    retVal.maxWindStrength = Wind.getWind(Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("minWindStrength")) {
                    retVal.minWindStrength = Wind.getWind(Integer.parseInt(wn2.getTextContent()));
                }

            }

            retVal.afterLoadFromXml(version);
        } catch (Exception ex) {
            LOGGER.error("", ex);
        }

        return retVal;
    }

    /**
     * Called once every field, including the scenario objectives, has been loaded from XML. Subclasses override this
     * for repairs that need the fully loaded scenario; {@link #loadFieldsFromXmlNode(Node, Version, Campaign)} runs
     * before the objectives are read, so it can't do them.
     *
     * @param version the version the save was written with
     *
     * @author Illiani
     * @since 0.51.01
     */
    protected void afterLoadFromXml(final Version version) {
        // Do nothing
    }

    /**
     * Rewrites a scenario's persisted {@code type} class name from its pre-refactoring package to the current one.
     *
     * <p>The scenario classes were relocated from {@code mekhq.campaign.mission} to
     * {@code mekhq.campaign.mission.scenarios} during the organization refactoring. Saves written before that move
     * store the old fully-qualified names, which no longer resolve via {@link Class#forName(String)} and would cause
     * the scenario - StratCon scenarios included - to be dropped on load. Since every instantiable {@code Scenario}
     * subtype now lives under the {@code scenarios} package, an already-current name is left untouched.</p>
     *
     * @param className the class name read from the {@code type} attribute
     *
     * @return the class name mapped into the current package, or the input unchanged if no remapping applies
     */
    private static String remapLegacyScenarioPackage(String className) {
        if (className.startsWith(LEGACY_SCENARIO_PACKAGE) && !className.startsWith(CURRENT_SCENARIO_PACKAGE)) {
            return CURRENT_SCENARIO_PACKAGE + className.substring(LEGACY_SCENARIO_PACKAGE.length());
        }
        return className;
    }

    protected static List<String> getEntityStub(Node wn) {
        List<String> stub = new ArrayList<>();
        NodeList nl = wn.getChildNodes();
        for (int x = 0; x < nl.getLength(); x++) {
            Node wn2 = nl.item(x);
            if (wn2.getNodeName().equalsIgnoreCase("entityStub")) {
                stub.add(MHQXMLUtility.unEscape(wn2.getTextContent()));
            }
        }
        return stub;
    }

    public List<Loot> getLoot() {
        return loots;
    }

    public void addLoot(Loot l) {
        loots.add(l);
    }

    public void resetLoot() {
        loots = new ArrayList<>();
    }

    public boolean isFriendlyUnit(Entity entity, Campaign campaign) {
        return getForces(campaign).getUnits()
                     .stream()
                     .anyMatch(unitID -> unitID.equals(UUID.fromString(entity.getExternalIdAsString())));
    }

    public boolean getHasTrack() {
        return hasTrack;
    }

    public void setHasTrack(boolean b) {
        hasTrack = b;
    }

    /**
     * @return the hex directions (0-5) in which a StratCon sector road leaves this scenario's hex; empty when the
     *       scenario is not on a road
     */
    public List<Integer> getStratConRoadEntryEdges() {
        return stratConRoadEntryEdges;
    }

    public void setStratConRoadEntryEdges(List<Integer> stratConRoadEntryEdges) {
        this.stratConRoadEntryEdges = (stratConRoadEntryEdges == null) ? new ArrayList<>() : stratConRoadEntryEdges;
    }

    /**
     * @return {@code true} if this StratCon scenario's hex borders open water (coast, lakeshore, or riverbank)
     */
    public boolean isStratConWaterAdjacent() {
        return stratConWaterAdjacent;
    }

    public void setStratConWaterAdjacent(boolean stratConWaterAdjacent) {
        this.stratConWaterAdjacent = stratConWaterAdjacent;
    }

    /**
     * @return {@code true} if this StratCon scenario's hex holds a city (which overlays any base terrain)
     */
    public boolean isStratConUrban() {
        return stratConUrban;
    }

    public void setStratConUrban(boolean stratConUrban) {
        this.stratConUrban = stratConUrban;
    }

    /**
     * @return how built-up this StratCon scenario's city is, 0.0 (hamlet) to 1.0 (dense metropolis); only meaningful
     *       when {@link #isStratConUrban()} is {@code true}
     */
    public double getStratConUrbanization() {
        return stratConUrbanization;
    }

    public void setStratConUrbanization(double stratConUrbanization) {
        this.stratConUrbanization = stratConUrbanization;
    }

    public static String getBoardTypeName(int i) {
        return typeNames[i];
    }

}
