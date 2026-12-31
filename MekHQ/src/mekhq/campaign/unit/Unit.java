/*
 * Copyright (c) 2009 Jay Lawson (jaylawson39 at yahoo.com). All rights reserved.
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
package mekhq.campaign.unit;

import static java.lang.Math.ceil;
import static java.lang.Math.floor;
import static java.lang.Math.max;
import static megamek.common.board.Board.START_NONE;
import static megamek.common.equipment.MiscType.F_CARGO;
import static megamek.common.units.CrewType.COMMAND_CONSOLE;
import static megamek.common.units.EntityWeightClass.WEIGHT_HEAVY;
import static megamek.common.units.EntityWeightClass.WEIGHT_LIGHT;
import static megamek.common.units.EntityWeightClass.WEIGHT_MEDIUM;
import static megamek.common.units.EntityWeightClass.WEIGHT_MEDIUM_SUPPORT;
import static megamek.common.units.EntityWeightClass.WEIGHT_SMALL_SUPPORT;
import static megamek.common.units.EntityWeightClass.WEIGHT_ULTRA_LIGHT;
import static mekhq.campaign.enums.CampaignTransportType.SHIP_TRANSPORT;
import static mekhq.campaign.enums.CampaignTransportType.TACTICAL_TRANSPORT;
import static mekhq.campaign.enums.DailyReportType.TECHNICAL;
import static mekhq.campaign.parts.enums.PartQuality.QUALITY_A;
import static mekhq.campaign.parts.enums.PartQuality.QUALITY_B;
import static mekhq.campaign.parts.enums.PartQuality.QUALITY_C;
import static mekhq.campaign.parts.enums.PartQuality.QUALITY_D;
import static mekhq.campaign.parts.enums.PartQuality.QUALITY_E;
import static mekhq.campaign.parts.enums.PartQuality.QUALITY_F;
import static mekhq.campaign.personnel.skills.SkillType.S_GUN_AERO;
import static mekhq.campaign.personnel.skills.SkillType.S_PILOT_AERO;
import static mekhq.campaign.unit.enums.TransporterType.*;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getWarningColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.awt.Color;
import java.awt.Component;
import java.awt.Image;
import java.io.PrintWriter;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.time.LocalDate;
import java.util.*;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.swing.UIManager;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.client.ui.tileset.EntityImage;
import megamek.codeUtilities.MathUtility;
import megamek.common.CriticalSlot;
import megamek.common.MPCalculationSetting;
import megamek.common.SimpleTechLevel;
import megamek.common.TechConstants;
import megamek.common.battleArmor.BattleArmor;
import megamek.common.bays.*;
import megamek.common.compute.Compute;
import megamek.common.enums.AvailabilityValue;
import megamek.common.enums.Era;
import megamek.common.enums.Faction;
import megamek.common.enums.NeuralInterfaceMode;
import megamek.common.enums.TechBase;
import megamek.common.enums.TechRating;
import megamek.common.equipment.*;
import megamek.common.equipment.enums.BombType;
import megamek.common.equipment.enums.FuelType;
import megamek.common.game.Game;
import megamek.common.icons.Camouflage;
import megamek.common.interfaces.ILocationExposureStatus;
import megamek.common.interfaces.ITechnology;
import megamek.common.loaders.MekSummary;
import megamek.common.loaders.MekSummaryCache;
import megamek.common.options.IOption;
import megamek.common.options.IOptionGroup;
import megamek.common.options.OptionsConstants;
import megamek.common.options.PilotOptions;
import megamek.common.rolls.TargetRoll;
import megamek.common.rules.RulesManager;
import megamek.common.rules.core.CoreRulesManager;
import megamek.common.rules.totalwarfare.TWRulesManager;
import megamek.common.units.*;
import megamek.common.util.C3Util;
import megamek.common.weapons.attacks.InfantryAttack;
import megamek.common.weapons.bayWeapons.BayWeapon;
import megamek.common.weapons.infantry.InfantryWeapon;
import megamek.logging.MMLogger;
import mekhq.MHQStaticDirectoryManager;
import mekhq.MekHQ;
import mekhq.Utilities;
import mekhq.campaign.Campaign;
import mekhq.campaign.LocalWarehouse;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.chaosCampaign.ChaosCampaignUtilities;
import mekhq.campaign.enums.CampaignTransportType;
import mekhq.campaign.events.persons.PersonCrewAssignmentEvent;
import mekhq.campaign.events.persons.PersonTechAssignmentEvent;
import mekhq.campaign.events.units.UnitArrivedEvent;
import mekhq.campaign.events.units.UnitChangedEvent;
import mekhq.campaign.finances.AcquisitionPriceMultipliers;
import mekhq.campaign.finances.Money;
import mekhq.campaign.force.Formation;
import mekhq.campaign.force.FormationType;
import mekhq.campaign.location.ILocatable;
import mekhq.campaign.location.IPlace;
import mekhq.campaign.location.LocationNode;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.log.AssignmentLogger;
import mekhq.campaign.log.LogEntry;
import mekhq.campaign.log.LogEntryFactory;
import mekhq.campaign.log.UnitLogger;
import mekhq.campaign.mission.scenarios.AtBDynamicScenario;
import mekhq.campaign.mission.scenarios.AtBDynamicScenarioFactory;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.mission.scenarios.salvage.CamOpsSalvageUtilities;
import mekhq.campaign.parts.*;
import mekhq.campaign.parts.enums.PartQuality;
import mekhq.campaign.parts.equipment.*;
import mekhq.campaign.parts.kfs.KFBoom;
import mekhq.campaign.parts.kfs.KFChargingSystem;
import mekhq.campaign.parts.kfs.KFDriveCoil;
import mekhq.campaign.parts.kfs.KFDriveController;
import mekhq.campaign.parts.kfs.KFFieldInitiator;
import mekhq.campaign.parts.kfs.KFHeliumTank;
import mekhq.campaign.parts.meks.MekActuator;
import mekhq.campaign.parts.meks.MekCockpit;
import mekhq.campaign.parts.meks.MekGyro;
import mekhq.campaign.parts.meks.MekLifeSupport;
import mekhq.campaign.parts.meks.MekLocation;
import mekhq.campaign.parts.meks.MekSensor;
import mekhq.campaign.parts.missing.*;
import mekhq.campaign.parts.protomeks.ProtoMekArmActuator;
import mekhq.campaign.parts.protomeks.ProtoMekArmor;
import mekhq.campaign.parts.protomeks.ProtoMekJumpJet;
import mekhq.campaign.parts.protomeks.ProtoMekLegActuator;
import mekhq.campaign.parts.protomeks.ProtoMekLocation;
import mekhq.campaign.parts.protomeks.ProtoMekSensor;
import mekhq.campaign.personnel.Person;
import mekhq.campaign.personnel.PersonnelOptions;
import mekhq.campaign.personnel.enums.PersonnelRole;
import mekhq.campaign.personnel.enums.PersonnelStatus;
import mekhq.campaign.personnel.familiarity.Familiarity;
import mekhq.campaign.personnel.quartermaster.ArmorKitCatalog;
import mekhq.campaign.personnel.skills.InfantryGunnerySkills;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillModifierData;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.turnoverAndRetention.Fatigue;
import mekhq.campaign.unit.enums.CrewAssignmentState;
import mekhq.campaign.unit.enums.CrewSeat;
import mekhq.campaign.unit.enums.TransporterType;
import mekhq.campaign.utilities.CampaignTransportUtilities;
import mekhq.campaign.work.IAcquisitionWork;
import mekhq.campaign.work.IPartWork;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * This is a wrapper class for entity, so that we can add some functionality to it
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class Unit implements ITechnology, ILocatable {
    /** Under Alternate Unit Cost, units always sell for this fraction of their value */
    static final double ALTERNATE_UNIT_COST_SELL_FRACTION = 0.5;
    private static final double GOOD_REPUTATION_1_PRICE_MULTIPLIER = 1.1;
    private static final double GOOD_REPUTATION_2_PRICE_MULTIPLIER = 1.25;

    private static final String RESOURCE_BUNDLE = "mekhq.resources.Unit";
    private static final MMLogger LOGGER = MMLogger.create(Unit.class);
    /** CamOps: peacetime fuel use is four times the fuel capacity of 'Meks, vehicles, fighters and infantry */
    private static final double PEACETIME_FUEL_MULTIPLIER = 4.0;
    private static final double FUEL_COST_PER_TON_HYDROGEN = 15000.0;
    private static final double FUEL_COST_PER_TON_PETROCHEMICALS = 1000.0;

    public static final int SITE_IMPROVISED = 0;
    public static final int SITE_FIELD_WORKSHOP = 1;
    public static final int SITE_FACILITY_BASIC = 2;
    public static final int SITE_FACILITY_MAINTENANCE = 3;
    public static final int SITE_FACTORY_CONDITIONS = 4;
    public static final int SITE_UNKNOWN = 5;

    // To be used for transport and cargo reports
    public static final int ETYPE_MOTHBALLED = -9876;

    public static final int TECH_WORK_DAY = 480;

    protected Entity entity;
    private int site;
    private boolean salvaged;
    private UUID id;
    private final LocationNode locationNode = new LocationNode(this);
    private String fluffName;
    /**
     * {@code true} when this unit is a support carrier: an infantry unit that exists to hold support personnel in the
     * TOE. Carriers are created by {@code SupportPersonnelToTOE} and kept current by
     * {@code SupportCarrierReconciler}. Whether a carrier may deploy is decided in one place,
     * {@code SupportCarrierDeployment} - closed today, to be opened by a future scenario type that pulls support staff
     * into a fight. Absent from saves written before carriers were tracked, which read back as {@code false}.
     */
    private boolean carrier;
    private String armorKitName;
    private String designedInfantryKitName;
    private String intendedArmorKitName;

    // This is the large craft assigned to transport this unit
    private TransportShipAssignment transportShipAssignment;
    // This is the transport assigned for scenario deployments
    private ITransportAssignment tacticalTransportAssignment;
    // This is the unit that will tow this unit
    private ITransportAssignment towTransportAssignment;
    // Contains what kind of transport it is, what units it's carrying, and the
    // remaining capacity
    Set<AbstractTransportedUnitsSummary> transportedUnitsSummaries = new HashSet<>();

    // assignments
    private int formationId;
    protected int scenarioId;

    private final List<Person> drivers;
    // Command consoles store the pilot first, then the operator. Only a lone operator needs a vacancy marker.
    private boolean consoleOperatorOnly;
    private final Set<Person> gunners;
    private final List<Person> vesselCrew;
    // Contains unique Id of each Infantry/BA Entity assigned to this unit as
    // marines
    // Used to calculate marine points (which are based on equipment) as well as
    // Personnel IDs
    // TODO: private Set<Person> marines;
    // this is the id of the tech officer in a super heavy tripod
    private Person techOfficer;
    private Person navigator;
    // this is the id of the tech assigned for maintenance if any
    private Person tech;
    // blob crew - temporary personnel not represented by Person objects
    private Map<PersonnelRole, Integer> tempPersonnelRoleMap;
    // which person wears which battle armor suit
    private final TrooperSlots trooperSlots = new TrooperSlots();
    // How far the combat chassis familiarity bonus moved each entity crew slot's gunnery and piloting. The entity's
    // crew carries the bonus so MegaMek uses it; the TO&E takes it back out so players see the crew's own skills.
    private int[] familiarityGunneryShifts = new int[0];
    private int[] familiarityPilotingShifts = new int[0];

    // mothballing variables - if mothball time is not zero then
    // mothballing/activating is in progress
    private int mothballTime;
    /** The model the player ordered refit parts for ahead of the refit (issue #7848), or {@code null} */
    private @Nullable String pendingRefitModel;
    private boolean mothballed;

    private double daysSinceMaintenance;
    private double daysActivelyMaintained;
    private double asTechDaysMaintained;
    private int maintenanceMultiplier;

    private Campaign campaign;

    private ArrayList<Part> parts;
    private String lastMaintenanceReport;
    private final ArrayList<PodSpace> podSpace;
    /** Pod jobs read from a save, held until the pod spaces are built when the unit's parts are initialized. */
    private final List<PodSpace> savedPodJobs = new ArrayList<>();

    private Refit refit;

    // a made-up person to handle repairs on Large Craft
    private Person engineer;

    private String history;
    private List<LogEntry> unitLog;
    private List<LogEntry> killLog;
    private List<LogEntry> crewLog;
    private List<LogEntry> deploymentLog;
    private List<LogEntry> repairLog;

    // for delivery
    protected int daysToArrival;
    // What the force paid for this unit while it is on order, so a cancelled order refunds only real money
    private Money amountPaid = Money.zero();

    private MothballInfo mothballInfo;

    // The bombs to top the aircraft back up to after each scenario; null when the player has not opted in
    private @Nullable PreferredBombLoadout preferredBombLoadout;

    public Unit() {
        this(null, null);
    }

    public Unit(Entity en, Campaign c) {
        this.entity = en;
        if (entity != null) {
            entity.setCamouflage(new Camouflage());
        }
        this.site = SITE_FACILITY_BASIC;
        this.campaign = c;
        this.parts = new ArrayList<>();
        this.podSpace = new ArrayList<>();
        this.drivers = new ArrayList<>();
        this.gunners = new HashSet<>();
        this.vesselCrew = new ArrayList<>();
        formationId = Formation.FORMATION_NONE;
        scenarioId = Scenario.S_DEFAULT_ID;
        this.history = "";
        this.unitLog = new ArrayList<>();
        this.killLog = new ArrayList<>();
        this.crewLog = new ArrayList<>();
        this.deploymentLog = new ArrayList<>();
        this.repairLog = new ArrayList<>();
        this.lastMaintenanceReport = "";
        this.fluffName = "";
        // Large vessels are maintained by their own crew and always use x1; at x4 a DropShip needs more minutes than
        // its engineer has in a day. Nothing else sets their multiplier, as every setter skips self-crewed units.
        this.maintenanceMultiplier = ((entity instanceof Dropship) || (entity instanceof Jumpship)) ? 1 : 4;
        this.tempPersonnelRoleMap = new HashMap<>();
        initializeAllTransportSpace();
        reCalc();
    }

    public static String getDamageStateName(int i) {
        return switch (i) {
            case Entity.DMG_NONE -> "Undamaged";
            case Entity.DMG_LIGHT -> "Light Damage";
            case Entity.DMG_MODERATE -> "Moderate Damage";
            case Entity.DMG_HEAVY -> "Heavy Damage";
            case Entity.DMG_CRIPPLED -> "Crippled";
            default -> "Unknown";
        };
    }

    public Campaign getCampaign() {
        return campaign;
    }

    public void setCampaign(Campaign c) {
        campaign = c;
    }

    /**
     * A convenience function to tell whether the unit can be acted upon e.g. assigned pilots, techs, repaired, etc.
     */
    public boolean isAvailable() {
        return isAvailable(false);
    }

    /**
     * Says what a refit is waiting for before work can begin, for example {@code Refit kit arrives in 3 days}, so the
     * Hangar does not show work time that is not yet passing.
     *
     * @return the status while the refit waits for its kit or parts, or {@code null} once everything is here
     */
    private @Nullable String describeRefitWaitingForParts() {
        int daysUntilArrival = refit.getDaysUntilPartsArrive();
        if (daysUntilArrival == 0) {
            return null;
        }
        String delivery = refit.isCustomJob() ? "parts" : "kit";
        if (daysUntilArrival == Refit.PARTS_NOT_FOUND) {
            return getTextAt(RESOURCE_BUNDLE, "Unit.status.refitWaiting." + delivery);
        }
        return getFormattedTextAt(RESOURCE_BUNDLE, "Unit.status.refitArriving." + delivery, daysUntilArrival);
    }

    /**
     * A convenience function to tell whether the unit can be acted upon e.g. assigned pilots, techs, repaired, etc.
     */
    public boolean isAvailable(boolean ignoreRefit) {
        return isPresent() && !isDeployed() && (ignoreRefit || !isRefitting()) && !isMothballing() && !isMothballed();
    }

    public String getStatus() {
        if (isMothballing()) {
            if (isMothballed()) {
                return "Activating (" + getMothballTime() + "m)";
            } else {
                return "Mothballing (" + getMothballTime() + "m)";
            }
        } else if (isMothballed()) {
            int arrivalTime = getDaysToArrival();

            // This means that, while the item is mothballed, it actually hasn't arrived yet, so we treat it as if
            // had a status of 'in transit'
            if (arrivalTime > 0) {
                return "In transit (" + getDaysToArrival() + " days)";
            } else {
                return "Mothballed";
            }
        } else if (isDeployed()) {
            return "Deployed";
        } else if (!isPresent()) {
            return "In transit (" + getDaysToArrival() + " days)";
        } else if (isRefitting()) {
            String waitingForParts = describeRefitWaitingForParts();
            if (waitingForParts != null) {
                return waitingForParts;
            }
            double timeLeft = refit.getTimeLeft();
            Person refitTech = refit.getTech();

            double minutesInWorkDay = TECH_WORK_DAY;
            if (refitTech != null) {
                boolean isTechsUseAdmin = getCampaign().getCampaignOptions().get(CampaignOption.TECHS_USE_ADMINISTRATION);
                minutesInWorkDay = refitTech.getDailyAvailableTechTime(isTechsUseAdmin);
            }

            int daysLeft = (int) Math.ceil(timeLeft / minutesInWorkDay);
            String dayString = daysLeft == 1 ? "day" : "days";

            return "Refitting" + " (" + daysLeft + ' ' + dayString + ')';
        } else {
            return getCondition();
        }
    }

    public String getCondition() {
        if (!isRepairable()) {
            return "Salvage";
        } else if (!isFunctional()) {
            return "Inoperable";
        } else {
            return getDamageStateName(getDamageState());
        }
    }

    public CrewAssignmentState getCrewState() {
        final boolean uncrewed = getCrew().isEmpty();
        if (getTech() != null) {
            if (uncrewed) {
                return CrewAssignmentState.UNCREWED;
            } else if ((needsMoreDrivers() ||
                              canTakeMoreVesselCrew() ||
                              canTakeTechOfficer() ||
                              needsMoreGunners() ||
                              canTakeNavigator())) {
                return CrewAssignmentState.PARTIALLY_CREWED;
            } else {
                return CrewAssignmentState.FULLY_CREWED;
            }
        } else {
            return uncrewed ? CrewAssignmentState.UNSUPPORTED : CrewAssignmentState.UNMAINTAINED;
        }
    }

    /**
     * Like UnitType.getTypeDisplayableName but prepends "Omni" to omni units
     *
     * @return String displayable name with possible "Omni"
     */
    public String getTypeDisplayableNameWithOmni() {
        Entity ourEntity = getEntity();
        int type = ourEntity.getUnitType();
        if (!ourEntity.isOmni()) {
            return UnitType.getTypeDisplayableName(type);
        }
        StringBuilder toReturn = new StringBuilder();
        toReturn.append("Omni");
        if (!(type == UnitType.TANK || type == UnitType.MEK)) {
            toReturn.append(' ');
        }
        toReturn.append(UnitType.getTypeDisplayableName(type));
        return toReturn.toString();
    }

    public void reCalc() {
        // Do Nothing
    }

    /**
     * Initializes the transport capacity. If the campaign transport capacity type doesn't exist yet, try to create it.
     * If it does already exist, let's recalculate the transport capacity instead for all transporters that this Unit
     * has
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     */
    public void initializeShipTransportSpace() {
        // Initialize the bay capacity
        initializeTransportSpace(SHIP_TRANSPORT);
    }

    /**
     * Initializes the transport capacity. If the campaign transport capacity type doesn't exist yet, try to create it.
     * If it does already exist, let's recalculate the transport capacity instead for all transporters that this Unit
     * has
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see CampaignTransportType#TACTICAL_TRANSPORT
     */
    public void initializeTacticalTransportSpace() {
        initializeTransportSpace(CampaignTransportType.TACTICAL_TRANSPORT);
    }

    /**
     * For each CampaignTransportType, initialize the transport capacity. If the campaign transport capacity type
     * doesn't exist yet, try to create it. If it does already exist, let's recalculate the transport capacity instead
     * for all transporters that this Unit has
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see CampaignTransportType
     */
    public void initializeAllTransportSpace() {
        for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
            initializeTransportSpace(campaignTransportType);
        }
    }

    public void clearAllTransportSpace() {
        for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
            clearTransportSpace(campaignTransportType);
        }
    }

    private void clearTransportSpace(CampaignTransportType campaignTransportType) {
        AbstractTransportedUnitsSummary summary = getTransportedUnitsSummary(campaignTransportType);
        if (summary != null) {
            summary.clearTransportCapacityMap();
        }
    }

    private ShipTransportedUnitsSummary getShipTransportedUnitsSummary() {
        return (ShipTransportedUnitsSummary) getTransportedUnitsSummary(SHIP_TRANSPORT);
    }

    private TacticalTransportedUnitsSummary getTacticalTransportedUnitsSummary() {
        return (TacticalTransportedUnitsSummary) getTransportedUnitsSummary(CampaignTransportType.TACTICAL_TRANSPORT);
    }

    /**
     * Initializes the transport capacity. If the campaign transport capacity type doesn't exist yet, try to create it.
     * If it does already exist, let's recalculate the transport capacity instead for all transporters that this Unit
     * has
     *
     * @param campaignTransportType transport type we want to prepare
     */
    public void initializeTransportSpace(CampaignTransportType campaignTransportType) {
        // Initialize the capacity
        if (hasTransportedUnitsType(campaignTransportType)) {
            getTransportedUnitsSummary(campaignTransportType).recalculateTransportCapacity(getEntity().getTransports());
        } else {
            try {
                Constructor<? extends AbstractTransportedUnitsSummary> constructor = campaignTransportType.getTransportedUnitsSummaryType()
                                                                                           .getConstructor(Unit.class);
                addTransportedUnitType(constructor.newInstance(this));
            } catch (NoSuchMethodException e) {
                LOGGER.error("Could not find constructor to initialize transport space for {} Error: {} Cause: {}",
                      campaignTransportType.name(),
                      e.toString(),
                      e.getCause());
            } catch (InvocationTargetException e) {
                // The constructor was found and called, but threw; log what it threw rather than the reflection wrapper
                Throwable cause = (e.getCause() != null) ? e.getCause() : e;
                LOGGER.error(cause, "Failed to initialize transport space for {} on {}",
                      campaignTransportType.name(),
                      (entity != null) ? entity.getShortName() : "a unit with no entity");
            } catch (InstantiationException | IllegalAccessException e) {
                LOGGER.error("Could not instantiate transport space for {} Error: {} Cause: {}",
                      campaignTransportType.name(),
                      e,
                      e.getCause());
            }
        }
    }

    /**
     * check to make sure the transported unit summary type exists
     *
     * @param campaignTransportType the transported unit type we're checking
     *
     * @return true if it exists, false if it doesn't
     */
    private boolean hasTransportedUnitsType(CampaignTransportType campaignTransportType) {
        for (AbstractTransportedUnitsSummary transportedUnitsSummary : transportedUnitsSummaries) {
            if (transportedUnitsSummary.getClass() == campaignTransportType.getTransportedUnitsSummaryType()) {
                return true;
            }
        }
        return false;
    }

    /**
     * For the provided campaign transport type, what's this unit's transported units summary
     *
     * @param campaignTransportType what kind of transport type are we checking
     *
     * @return transported units summary of that type, or null
     */
    public @Nullable AbstractTransportedUnitsSummary getTransportedUnitsSummary(
          CampaignTransportType campaignTransportType) {
        for (AbstractTransportedUnitsSummary transportedUnitSummary : transportedUnitsSummaries) {
            if (transportedUnitSummary.getClass() == campaignTransportType.getTransportedUnitsSummaryType()) {
                return transportedUnitSummary;
            }
        }
        return null;
    }

    private void addTransportedUnitType(AbstractTransportedUnitsSummary transportedUnitType) {
        transportedUnitsSummaries.add(transportedUnitType);
    }

    public void setEntity(Entity en) {
        // if there is already an entity, then make sure this
        // one gets some of the same things set
        if (null != this.entity) {
            en.setId(this.entity.getId());
            en.setDuplicateMarker(this.entity.getDuplicateMarker());
            en.generateShortName();
            en.generateDisplayName();
            if (en.getGame() != null) {
                C3Util.copyC3Networks(this.entity, en);
            }
        }
        this.entity = en;
    }

    public @Nullable Entity getEntity() {
        return entity;
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID i) {
        this.id = i;
    }

    @Override
    public @Nonnull LocationNode getLocationNode() {
        return locationNode;
    }

    // Generic Transport Methods

    /**
     * For the given transport type, is this unit transporting any other units?
     *
     * @param campaignTransportType Transport Type (Enum) we're checking
     *
     * @return true if it has transported units
     *
     * @see CampaignTransportType
     */
    public boolean hasTransportedUnits(CampaignTransportType campaignTransportType) {
        if (hasTransportedUnitsType(campaignTransportType)) {
            return getTransportedUnitsSummary(campaignTransportType).hasTransportedUnits();
        }
        return false;
    }

    /**
     * For the given transport type, return the set of units it's transporting, or an empty set
     *
     * @param campaignTransportType Transport Type (Enum) we're checking
     *
     * @return Set of Units this transport is carrying, or an empty set
     */
    public Set<Unit> getTransportedUnits(CampaignTransportType campaignTransportType) {
        if (hasTransportedUnits(campaignTransportType)) {
            return getTransportedUnitsSummary(campaignTransportType).getTransportedUnits();
        }
        return new HashSet<>();
    }

    /**
     * For the given campaign transport type, add a unit to our transported units summary
     *
     * @param campaignTransportType Transport Type (Enum) we're checking
     * @param unit                  transported unit we're adding
     */
    void addTransportedUnit(CampaignTransportType campaignTransportType, Unit unit) {
        getTransportedUnitsSummary(campaignTransportType).addTransportedUnit(unit);
    }

    /**
     * For the given campaign transport type, remove a unit to our transported units summary
     *
     * @param campaignTransportType Transport Type (Enum) we're checking
     * @param unit                  transported unit we're adding
     */
    boolean removeTransportedUnit(CampaignTransportType campaignTransportType, Unit unit) {
        return getTransportedUnitsSummary(campaignTransportType).removeTransportedUnit(unit);
    }

    /**
     * Clears the set of units being transported by this unit.
     */
    public void clearTransportedUnits(CampaignTransportType campaignTransportType) {
        getTransportedUnitsSummary(campaignTransportType).clearTransportedUnits();
    }

    /**
     * Does this unit have a transport assignment for this campaign transport type?
     *
     * @param campaignTransportType the transport type (enum) we're interested in
     *
     * @return true if there is a transport assignment of that type, false if not
     */
    public boolean hasTransportAssignment(CampaignTransportType campaignTransportType) {
        if (campaignTransportType.isShipTransport()) {
            return hasTransportShipAssignment();
        } else if (campaignTransportType.isTacticalTransport()) {
            return hasTacticalTransportAssignment();
        } else if (campaignTransportType.isTowTransport()) {
            return getTransportAssignment(campaignTransportType) != null;
        }
        return false;
    }

    /**
     * Returns the transport assignment for the given transport type, or null if none is provided
     *
     * @param campaignTransportType the transport type (enum) we're interested in
     *
     * @return corresponding transport assignment, or null if there isn't one
     */
    public @Nullable ITransportAssignment getTransportAssignment(CampaignTransportType campaignTransportType) {
        if (campaignTransportType.isShipTransport()) {
            return transportShipAssignment;
        } else if (campaignTransportType.isTacticalTransport()) {
            return tacticalTransportAssignment;
        } else if (campaignTransportType.isTowTransport()) {
            return towTransportAssignment;
        }
        return null;
    }

    /**
     * Set this unit's transport assignment to the provided assignment, if possible
     *
     * @param campaignTransportType type (enum) of transport type
     * @param assignment            the assignment we're setting for this unit
     *
     * @see CampaignTransportType
     */
    public void setTransportAssignment(CampaignTransportType campaignTransportType,
          @Nullable ITransportAssignment assignment) {
        if (campaignTransportType.isShipTransport()) {
            if (assignment.getClass().isAssignableFrom(campaignTransportType.getTransportAssignmentType())) {
                setTransportShipAssignment((TransportShipAssignment) assignment);
            }
        } else if (campaignTransportType.isTacticalTransport()) {
            setTacticalTransportAssignment(assignment);
        } else if (campaignTransportType.isTowTransport()) {
            towTransportAssignment = assignment;
        }
    }

    /**
     * Unloads a unit from transport of the provided campaign transport type
     *
     * @param campaignTransportType type (enum) of transport type we want to unload from
     *
     * @return transport the unit was assigned to
     */
    public Unit unloadFromTransport(CampaignTransportType campaignTransportType) {
        if (!hasTransportAssignment(campaignTransportType)) {
            return null;
        }
        Unit oldTransport = getTransportAssignment(campaignTransportType).getTransport();
        oldTransport.getTransportedUnitsSummary(campaignTransportType).unloadTransport(this);
        return oldTransport;
    }

    // End Generic Transport Methods

    // A set of methods for working with transport ship assignment for this unit

    /**
     * Gets a value indicating whether this unit is assigned to a transport ship.
     */
    public boolean hasTransportShipAssignment() {
        return (transportShipAssignment != null);
    }

    /**
     * Gets the transport ship assignment for this unit, or null if this unit is not being transported.
     */
    public @Nullable TransportShipAssignment getTransportShipAssignment() {
        return transportShipAssignment;
    }

    /**
     * Sets the transport ship assignment for this unit.
     *
     * @param assignment The transport ship assignment, or null if this unit is not being transported.
     */
    public void setTransportShipAssignment(@Nullable TransportShipAssignment assignment) {
        transportShipAssignment = assignment;
    }

    /**
     * Gets a value indicating whether this unit is transporting units.
     */
    public boolean hasShipTransportedUnits() {
        return hasTransportedUnits(SHIP_TRANSPORT);
    }

    /**
     * @return the set of units being transported by this unit.
     */
    public Set<Unit> getShipTransportedUnits() {
        return getTransportedUnits(SHIP_TRANSPORT);
    }

    /**
     * Adds a unit to our set of transported units.
     *
     * @param unit The unit being transported by this instance.
     */
    public void addShipTransportedUnit(Unit unit) {
        addTransportedUnit(SHIP_TRANSPORT, unit);
    }

    /**
     * Removes a unit from our set of transported units.
     *
     * @param unit The unit to remove from our set of transported units.
     *
     * @return True if the unit was removed from our bays, otherwise false.
     */
    public boolean removeShipTransportedUnit(Unit unit) {
        return getShipTransportedUnitsSummary().removeTransportedUnit(unit);
    }

    /**
     * Clears the set of units being transported by this unit.
     */
    public void clearShipTransportedUnits() {
        getShipTransportedUnitsSummary().clearTransportedUnits();
    }

    /**
     * Gets a value indicating whether we are transporting any smaller aero units
     */
    public boolean isCarryingSmallerAero() {
        return getShipTransportedUnitsSummary().getTransportedUnits()
                     .stream()
                     .anyMatch(u -> u.getEntity().isAero() &&
                                          !u.getEntity().isLargeCraft() &&
                                          (u.getEntity().getUnitType() != UnitType.SMALL_CRAFT));
    }

    /**
     * Gets a value indicating whether we are transporting any ground units.
     */
    public boolean isCarryingGround() {
        return getShipTransportedUnitsSummary().getTransportedUnits().stream().anyMatch(u -> !u.getEntity().isAero());
    }

    public int getSite() {
        return site;
    }

    public void setSite(int i) {
        this.site = i;
    }

    public boolean isSalvage() {
        return salvaged;
    }

    public void setSalvage(boolean b) {
        this.salvaged = b;
    }

    public String getHistory() {
        return history;
    }

    public void setHistory(String s) {
        this.history = s;
    }

    /**
     * Returns this unit's general log, sorted by date. The general log keeps tabs on ownership events: who originally
     * owned it (if salvaged), when it was purchased, and refits.
     *
     * @return the unit's general log entries, sorted by date
     */
    public List<LogEntry> getUnitLog() {
        unitLog.sort(Comparator.comparing(LogEntry::getDate));
        return unitLog;
    }

    /**
     * Adds a new entry to this unit's general log.
     *
     * @param entry the log entry to add
     */
    public void addUnitLogEntry(final LogEntry entry) {
        unitLog.add(entry);
    }

    /**
     * Returns this unit's kill log, sorted by date. The kill log records the kills scored by the unit through its
     * pilot.
     *
     * @return the unit's kill log entries, sorted by date
     */
    public List<LogEntry> getKillLog() {
        killLog.sort(Comparator.comparing(LogEntry::getDate));
        return killLog;
    }

    /**
     * Adds a new entry to this unit's kill log.
     *
     * @param entry the log entry to add
     */
    public void addKillLogEntry(final LogEntry entry) {
        killLog.add(entry);
    }

    /**
     * Returns this unit's crew log, sorted by date. The crew log records who has crewed the unit.
     *
     * @return the unit's crew log entries, sorted by date
     */
    public List<LogEntry> getCrewLog() {
        crewLog.sort(Comparator.comparing(LogEntry::getDate));
        return crewLog;
    }

    /**
     * Adds a new entry to this unit's crew log.
     *
     * @param entry the log entry to add
     */
    public void addCrewLogEntry(final LogEntry entry) {
        crewLog.add(entry);
    }

    /**
     * Returns this unit's deployment log, sorted by date. The deployment log records deployments to scenarios.
     *
     * @return the unit's deployment log entries, sorted by date
     */
    public List<LogEntry> getDeploymentLog() {
        deploymentLog.sort(Comparator.comparing(LogEntry::getDate));
        return deploymentLog;
    }

    /**
     * Adds a new entry to this unit's deployment log.
     *
     * @param entry the log entry to add
     */
    public void addDeploymentLogEntry(final LogEntry entry) {
        deploymentLog.add(entry);
    }

    /**
     * Returns this unit's repair log, sorted by date. The repair log records repairs conducted on the unit.
     *
     * @return the unit's repair log entries, sorted by date
     */
    public List<LogEntry> getRepairLog() {
        repairLog.sort(Comparator.comparing(LogEntry::getDate));
        return repairLog;
    }

    /**
     * Adds a new entry to this unit's repair log.
     *
     * @param entry the log entry to add
     */
    public void addRepairLogEntry(final LogEntry entry) {
        repairLog.add(entry);
    }

    /**
     * Loads log entries from a log node (e.g. {@code <unitLog>}) into the provided list.
     *
     * @param logNode the XML node containing {@code <logEntry>} children
     * @param target  the list to populate with the parsed entries
     * @param logName the name of the log, used for error reporting
     */
    private static void loadLogEntriesFromXML(Node logNode, List<LogEntry> target, String logName) {
        NodeList nl = logNode.getChildNodes();
        for (int y = 0; y < nl.getLength(); y++) {
            Node wn = nl.item(y);
            // If it's not an element node, we ignore it.
            if (wn.getNodeType() != Node.ELEMENT_NODE) {
                continue;
            }

            if (!wn.getNodeName().equalsIgnoreCase("logEntry")) {
                LOGGER.error("({}) Unknown node type not loaded in unit logEntry nodes: {}", logName, wn.getNodeName());
                continue;
            }

            final LogEntry logEntry = LogEntryFactory.getInstance().generateInstanceFromXML(wn);
            if (logEntry != null) {
                target.add(logEntry);
            }
        }
    }

    public static boolean isFunctional(Entity en) {
        if (en instanceof Mek) {
            // center torso bad?? head bad?
            if (en.isLocationBad(Mek.LOC_CENTER_TORSO) || en.isLocationBad(Mek.LOC_HEAD)) {
                return false;
            }
            // engine destruction?
            // cockpit hits
            int engineHits = 0;
            int cockpitHits = 0;
            for (int i = 0; i < en.locations(); i++) {
                engineHits += en.getHitCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.SYSTEM_ENGINE, i);
                cockpitHits += en.getHitCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.SYSTEM_COCKPIT, i);
            }
            if (engineHits > 2) {
                return false;
            }
            if (cockpitHits > 0) {
                return false;
            }
        }
        if (en instanceof ProtoMek) {
            // a ProtoMek is destroyed along with its torso
            if (en.isLocationBad(ProtoMek.LOC_TORSO)) {
                return false;
            }
        }
        if (en instanceof Tank tank) {
            for (int i = 0; i < en.locations(); i++) {
                boolean isTurretOrRotor = VehicleLocations.isTurret(tank, i) || VehicleLocations.isRotor(tank, i);
                if (isTurretOrRotor) {
                    continue;
                }
                if (en.isLocationBad(i)) {
                    return false;
                }
            }
            if (en instanceof VTOL) {
                if (en.getWalkMP() <= 0) {
                    return false;
                }
            }
        }
        if (en instanceof Aero) {
            // aerospace units are considered non-functional if their walk MP is 0
            // unless they are grounded spheroid drop-ships or jump ships
            boolean hasNoWalkMP = en.getWalkMP() <= 0;
            boolean isJumpship = en instanceof Jumpship;
            boolean isGroundedSpheroid = (en instanceof Dropship) && en.isSpheroid() && en.getAltitude() == 0;
            if (hasNoWalkMP && !isJumpship && !isGroundedSpheroid) {
                return false;
            }
            return ((Aero) en).getSI() > 0;
        }
        return true;
    }

    public boolean isFunctional() {
        return isFunctional(entity);
    }

    public static boolean isRepairable(Entity en) {
        if (en instanceof Mek) {
            // you can repair anything so long as one point of CT is left
            if (en.getInternal(Mek.LOC_CENTER_TORSO) <= 0) {
                return false;
            }
        }
        if (en instanceof ProtoMek) {
            // like a Mek's center torso, a ProtoMek torso can't be replaced
            if (en.getInternal(ProtoMek.LOC_TORSO) <= 0) {
                return false;
            }
        }
        if (en instanceof Tank tank) {
            // can't repair a tank with a destroyed location
            for (int i = 0; i < en.locations(); i++) {
                if (VehicleLocations.canLoseWithoutWrecking(tank, i)) {
                    continue;
                }
                if (en.getInternal(i) <= 0) {
                    return false;
                }
            }
        }
        if (en instanceof Aero) {
            return ((Aero) en).getSI() > 0;
        }
        return true;
    }

    public boolean isRepairable() {
        return isRepairable(entity);
    }

    /**
     * Determines if this unit can be serviced.
     *
     * @return <code>true</code> if the unit has parts that are salvageable or in
     *       need of repair.
     */
    public boolean isServiceable() {
        if (isSalvage() || !isRepairable()) {
            return hasSalvageableParts();
        } else {
            return hasPartsNeedingFixing();
        }
    }

    /**
     * Is the given location on the entity destroyed?
     *
     * @param loc - an <code>int</code> for the location
     *
     * @return <code>true</code> if the location is destroyed
     */
    public boolean isLocationDestroyed(int loc) {
        if (!isLocationOnEntity(loc)) {
            return false;
        }
        /*
         * boolean blownOff = entity.isLocationBlownOff(loc);
         * entity.setLocationBlownOff(loc, false);
         * boolean isDestroyed = entity.isLocationBad(loc);
         * entity.setLocationBlownOff(loc, blownOff);
         * return isDestroyed;
         */
        return entity.isLocationTrulyDestroyed(loc);
    }

    /**
     * Is the given location on the entity breached?
     *
     * @param loc the location; one the entity does not have, such as a fighter's fuselage pod space at
     *            {@link Entity#LOC_NONE}, is never breached
     *
     * @return {@code true} if the location is breached
     */
    public boolean isLocationBreached(int loc) {
        if (!isLocationOnEntity(loc)) {
            return false;
        }
        return entity.getLocationStatus(loc) == ILocationExposureStatus.BREACHED;
    }

    /**
     * Is the given location on the entity blown off? A blown-off limb is still owned by the unit and can be
     * re-attached, but nothing can be installed in it until it is.
     *
     * @param location the location; one the entity does not have is never blown off
     *
     * @return {@code true} if the location is blown off
     */
    public boolean isLocationBlownOff(int location) {
        if (!isLocationOnEntity(location)) {
            return false;
        }
        return entity.isLocationBlownOff(location);
    }

    /**
     * @return {@code true} if the entity has the given location; {@link Entity#LOC_NONE} and numbers past its last
     *       location are not on it
     */
    private boolean isLocationOnEntity(int location) {
        return (location >= 0) && (location < entity.locations());
    }

    public boolean hasBadHipOrShoulder(int loc) {
        return entity instanceof Mek &&
                     (entity.getDamagedCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.ACTUATOR_HIP, loc) > 0 ||
                            entity.getDamagedCriticalSlots(CriticalSlot.TYPE_SYSTEM, Mek.ACTUATOR_SHOULDER, loc) > 0);
    }

    /**
     * Run a diagnostic on this unit
     */
    public void runDiagnostic(boolean checkForDestruction) {
        // need to set up an array of part ids to avoid concurrent modification
        // problems because some updateCondition methods will remove the part and put
        // in a new one
        List<Part> tempParts = new ArrayList<>(parts);

        for (Part part : tempParts) {
            part.updateConditionFromEntity(checkForDestruction);
        }
    }

    private boolean isPartAvailableForRepairs(IPartWork partWork, boolean onlyNotBeingWorkedOn) {
        return !onlyNotBeingWorkedOn || !partWork.isBeingWorkedOn();
    }

    /**
     * Gets a list of every part on a unit which need service (either repair or salvage), including parts currently
     * being worked on.
     */
    public List<IPartWork> getPartsNeedingService() {
        return getPartsNeedingService(false);
    }

    /**
     * Gets a list of parts on a unit which need service (either repair or salvage), optionally excluding parts already
     * being worked on.
     *
     * @param onlyNotBeingWorkedOn When true, excludes parts currently being repaired or salvaged.
     */
    public List<IPartWork> getPartsNeedingService(boolean onlyNotBeingWorkedOn) {
        if (isSalvage() || !isRepairable()) {
            return getSalvageableParts(onlyNotBeingWorkedOn);
        } else {
            return getPartsNeedingFixing(onlyNotBeingWorkedOn);
        }
    }

    public ArrayList<IPartWork> getPartsNeedingFixing() {
        return getPartsNeedingFixing(false);
    }

    /**
     * Determines if this unit has parts in need of repair.
     *
     * @return <code>true</code> if the unit has parts that are in need of repair.
     */
    public boolean hasPartsNeedingFixing() {
        boolean onlyNotBeingWorkedOn = false;
        for (Part part : parts) {
            if (part.needsFixing()) {
                isPartAvailableForRepairs(part, onlyNotBeingWorkedOn);
                return true;
            }
        }
        for (PodSpace pod : podSpace) {
            if (pod.needsFixing()) {
                isPartAvailableForRepairs(pod, onlyNotBeingWorkedOn);
                return true;
            }
        }
        return false;
    }

    public ArrayList<IPartWork> getPartsNeedingFixing(boolean onlyNotBeingWorkedOn) {
        ArrayList<IPartWork> brokenParts = new ArrayList<>();
        for (Part part : parts) {
            if (part.needsFixing() && isPartAvailableForRepairs(part, onlyNotBeingWorkedOn)) {
                brokenParts.add(part);
            }
        }
        for (PodSpace pod : podSpace) {
            if (pod.needsFixing() && isPartAvailableForRepairs(pod, onlyNotBeingWorkedOn)) {
                brokenParts.add(pod);
            }
        }
        return brokenParts;
    }

    public ArrayList<IPartWork> getSalvageableParts() {
        return getSalvageableParts(false);
    }

    /**
     * Determines if this unit has parts that are salvageable.
     *
     * @return <code>true</code> if the unit has parts that are salvageable.
     */
    public boolean hasSalvageableParts() {
        boolean onlyNotBeingWorkedOn = false;
        for (Part part : parts) {
            if (part.isSalvaging()) {
                isPartAvailableForRepairs(part, onlyNotBeingWorkedOn);
                return true;
            }
        }
        for (PodSpace pod : podSpace) {
            if (pod.hasSalvageableParts()) {
                isPartAvailableForRepairs(pod, onlyNotBeingWorkedOn);
                return true;
            }
        }
        return false;
    }

    public ArrayList<IPartWork> getSalvageableParts(boolean onlyNotBeingWorkedOn) {
        ArrayList<IPartWork> salvageParts = new ArrayList<>();
        for (Part part : parts) {
            if (part.isSalvaging() && isPartAvailableForRepairs(part, onlyNotBeingWorkedOn)) {
                salvageParts.add(part);
            }
        }
        for (PodSpace pod : podSpace) {
            if (pod.hasSalvageableParts() && isPartAvailableForRepairs(pod, onlyNotBeingWorkedOn)) {
                salvageParts.add(pod);
            }
        }
        return salvageParts;
    }

    public ArrayList<IAcquisitionWork> getPartsNeeded() {
        ArrayList<IAcquisitionWork> missingParts = new ArrayList<>();
        if (isSalvage() || !isRepairable()) {
            return missingParts;
        }
        boolean armorFound = false;
        for (Part part : parts) {
            if (part instanceof MissingPart &&
                      part.needsFixing() &&
                      null == ((MissingPart) part).findReplacement(false)) {
                missingParts.add((MissingPart) part);
            }
            // we need to check for armor as well, but this one is funny because we dont
            // want to
            // check per location really, since armor can be used anywhere. So stop after we
            // reach
            // the first Armor needing replacement
            // TODO: we need to adjust for patchwork armor, which can have different armor
            // types by location
            if (!armorFound && part instanceof Armor a) {
                if (a.needsFixing() && !a.isEnoughSpareArmorAvailable()) {
                    missingParts.add(a);
                    armorFound = true;
                }
            }
            if (!armorFound && part instanceof ProtoMekArmor a) {
                if (a.needsFixing() && !a.isEnoughSpareArmorAvailable()) {
                    missingParts.add(a);
                    armorFound = true;
                }
            }
            if (!armorFound && part instanceof BAArmor a) {
                if (a.needsFixing() && !a.isEnoughSpareArmorAvailable()) {
                    missingParts.add(a);
                    armorFound = true;
                }
            }
            if (part instanceof AmmoBin && !((AmmoBin) part).isEnoughSpareAmmoAvailable()) {
                missingParts.add((AmmoBin) part);
            }
            if (part instanceof MekLocation location) {
                addReplacementForLimbOnBadHipOrShoulder(location, missingParts);
            }
        }

        return missingParts;
    }

    /**
     * A limb with a broken hip or shoulder cannot be repaired: it has to be scrapped and replaced. It is not missing, so
     * nothing else lists it, and the player had to look up its weight and side to buy one by hand. The replacement is
     * listed with the parts needed unless one is already in stock.
     *
     * @param location     the Mek location to check
     * @param missingParts the parts needed, which the replacement is added to
     */
    private void addReplacementForLimbOnBadHipOrShoulder(MekLocation location,
          List<IAcquisitionWork> missingParts) {
        if (!location.onBadHipOrShoulder()) {
            return;
        }
        MissingMekLocation replacement = location.getMissingPart();
        if (replacement.findReplacement(false) != null) {
            LOGGER.debug("[PartsNeeded] {}: {} has a broken hip or shoulder and a replacement is in stock", getName(),
                  location.getName());
            return;
        }
        LOGGER.debug("[PartsNeeded] {}: {} has a broken hip or shoulder, so a replacement is needed", getName(),
              location.getName());
        // The replacement is never added to this unit's parts, but the acquisition dialog lists the unit each needed
        // part belongs to, so it must know which unit it is for.
        replacement.setUnit(this);
        missingParts.add(replacement);
    }

    /**
     * A method that returns the value of all missing, but not damaged parts.
     *
     * @return The value of all missing parts.
     */
    public Money getValueOfAllMissingParts() {
        Money value = Money.zero();
        for (Part part : parts) {
            if (part instanceof MissingAmmoBin) {
                AmmoBin newBin = (AmmoBin) ((MissingAmmoBin) part).getNewEquipment();
                value = value.plus(newBin.getValueNeeded());
            }
            if (part instanceof MissingPart) {
                Part newPart = (Part) ((MissingPart) part).getNewEquipment();
                newPart.setBrandNew(!getCampaign().getCampaignOptions().get(CampaignOption.BLC_SALE_VALUE));
                value = value.plus(newPart.getActualValue());
            } else if (part instanceof AmmoBin) {
                value = value.plus(((AmmoBin) part).getValueNeeded());
            } else if (part instanceof Armor) {
                value = value.plus(((Armor) part).getValueNeeded());
            }
        }
        return value;
    }

    /**
     * A method that returns the value of all damaged, but not missing parts.
     *
     * @return The value of all damaged parts.
     */
    public Money getValueOfAllDamagedParts() {
        Money value = Money.zero();

        for (Part part : getParts()) {
            if (part.needsFixing() && !(part instanceof Armor)) {
                value = value.plus(part.getActualValue());
            }
        }
        return value;
    }

    /**
     * Earlier versions gave a ProtoMek a second set of jump jets the first time its campaign was loaded: one
     * {@link JumpJet} per jump jet mount and one {@link ProtoMekJumpJet} per point of jump MP. The jump jets tied to
     * the mounts stay; the extra ProtoMek jump jets are removed from the unit and the warehouse.
     *
     * @param protoJumpJets the ProtoMek's jump jet parts of both kinds; the removed ones are taken out of it
     * @param jumpMP        the ProtoMek's jump MP, one jump jet per point
     */
    private void removeDuplicateProtoMekJumpJets(List<Part> protoJumpJets, int jumpMP) {
        int duplicates = protoJumpJets.size() - jumpMP;
        int removed = 0;
        for (Iterator<Part> jumpJetIterator = protoJumpJets.iterator();
              jumpJetIterator.hasNext() && (removed < duplicates); ) {
            Part jumpJet = jumpJetIterator.next();
            boolean isProtoMekJumpJet = (jumpJet instanceof ProtoMekJumpJet)
                  || (jumpJet instanceof MissingProtoMekJumpJet);
            if (isProtoMekJumpJet) {
                jumpJetIterator.remove();
                removePart(jumpJet);
                jumpJet.setUnit(null);
                if (campaign != null) {
                    getWarehouse().removePart(jumpJet);
                }
                removed++;
            }
        }
        if (removed > 0) {
            LOGGER.info("{}: removed {} duplicate ProtoMek jump jet parts", getName(), removed);
        }
    }

    /**
     * @return one trooper's armor part for the platoon: its armor kit, taking the kit's damage divisor and price, or
     *       armor described by the platoon's armor properties when it has no kit
     */
    private InfantryArmorPart createInfantryArmorPart(ConvInfantry infantry) {
        EquipmentType armorKit = infantry.getArmorKit();
        double damageDivisor = (armorKit instanceof MiscType kit) ? kit.getDamageDivisor()
              : infantry.getCustomArmorDamageDivisor();
        return new InfantryArmorPart(0,
              getCampaign(),
              armorKit,
              damageDivisor,
              infantry.isArmorEncumbering(),
              infantry.hasDEST(),
              infantry.hasSneakCamo(),
              infantry.hasSneakIR(),
              infantry.hasSneakECM(),
              infantry.hasSpaceSuit());
    }

    /**
     * Armor parts saved before parts recorded their armor kit know only the kit's properties, so two different kits
     * looked the same. They take the platoon's kit when the campaign loads.
     */
    private void giveArmorPartsTheirKit(ConvInfantry infantry) {
        EquipmentType armorKit = infantry.getArmorKit();
        if (armorKit == null) {
            return;
        }
        int updated = 0;
        for (Part part : parts) {
            if ((part instanceof InfantryArmorPart armorPart) && (armorPart.getArmorKit() == null)) {
                armorPart.setArmorKit(armorKit);
                updated++;
            }
        }
        if (updated > 0) {
            LOGGER.info("{}: {} armor parts now record their {}", getName(), updated, armorKit.getName());
        }
    }

    /**
     * @return the part for one of a vehicle's locations: its rotor, one of its turrets, or plain structure. Turret and
     *       rotor locations come from the vehicle, since superheavy tanks, large support tanks and VTOLs number them
     *       differently from other tanks.
     */
    private TankLocation createVehicleLocationPart(Tank tank, int location) {
        int tonnage = (int) tank.getWeight();
        if (VehicleLocations.isRotor(tank, location)) {
            return new Rotor(tonnage, getCampaign());
        }
        if (VehicleLocations.isTurret(tank, location)) {
            return new Turret(location, tonnage, getCampaign());
        }
        return new TankLocation(location, tonnage, getCampaign());
    }

    /**
     * Tells whether an armor part on a support vehicle is not the armor its location carries: a plain armor part,
     * which older versions gave every support vehicle with BAR armor, or support vehicle armor left with the BAR or
     * armor tech rating the unit had before a refit.
     */
    private boolean isWrongSupportVehicleArmor(Part part) {
        int location = part.getLocation();
        if ((location < 0) || !SVArmor.usesBarArmor(entity, location)) {
            return false;
        }
        boolean isWrongArmor = !(part instanceof SVArmor supportVehicleArmor)
                                     || !supportVehicleArmor.matchesArmorOf(entity, location);
        if (isWrongArmor) {
            LOGGER.debug("[UnitParts] {}: replacing {} in {} with BAR {} armor", getName(), part.getName(),
                  entity.getLocationName(location), entity.getBARRating(location));
        }
        return isWrongArmor;
    }

    /**
     * @return {@code true} for a Mek built without a gyro, such as one with an Interface Cockpit, which has no gyro
     *       part to repair, replace or buy
     */
    private boolean isBuiltWithoutGyro() {
        boolean isBuiltWithoutGyro = (entity instanceof Mek mek) && (mek.getGyroType() == Mek.GYRO_NONE);
        if (isBuiltWithoutGyro) {
            LOGGER.debug("[UnitParts] {}: built without a gyro, so it has no gyro part", getName());
        }
        return isBuiltWithoutGyro;
    }

    /**
     * Takes a part off this unit and out of the warehouse that keeps it, for a part the unit has no place for.
     */
    private void discardPart(Part part) {
        removePart(part);
        // the warehouse that keeps the part, which need not be the unit's when an older version left it elsewhere
        LocalWarehouse warehouse = (part.getParentLocation() instanceof LocalWarehouse holdingWarehouse)
                                         ? holdingWarehouse
                                         : part.getWarehouse();
        if ((warehouse != null) && (warehouse.getPart(part.getId()) == part)) {
            warehouse.removePart(part);
        } else {
            LOGGER.warn("[UnitParts] {}: could not find the warehouse keeping {} #{}", getName(), part.getName(),
                  part.getId());
        }
        part.setUnit(null);
    }

    public void removePart(Part part) {
        parts.remove(part);
    }

    public boolean hasPilot() {
        return null != entity.getCrew();
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public String getPilotDesc() {
        if (hasPilot()) {
            return entity.getCrew().getName() +
                         ' ' +
                         entity.getCrew().getGunnery() +
                         '/' +
                         entity.getCrew().getPiloting();
        }
        return "NO PILOT";
    }

    public TargetRoll getSiteMod() {
        return getSiteMod(site);
    }

    /**
     * Returns the repair modifier for the given repair site.
     *
     * @param site the repair site, one of the {@code SITE_*} constants
     *
     * @return the target roll modifier for repairs performed at that site
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static TargetRoll getSiteMod(int site) {
        return switch (site) {
            case SITE_IMPROVISED -> new TargetRoll(2, "Improvised");
            case SITE_FIELD_WORKSHOP -> new TargetRoll(1, "Field Workshop");
            case SITE_FACILITY_BASIC -> new TargetRoll(0, "Facility - Basic");
            case SITE_FACILITY_MAINTENANCE -> new TargetRoll(-2, "Facility - Maintenance");
            case SITE_FACTORY_CONDITIONS -> new TargetRoll(-4, "Factory Conditions");
            default -> new TargetRoll(0, "Unknown Location");
        };
    }

    public static String getSiteName(int loc) {
        return switch (loc) {
            case SITE_IMPROVISED -> "Improvised";
            case SITE_FIELD_WORKSHOP -> "Field Workshop";
            case SITE_FACILITY_BASIC -> "Facility - Basic";
            case SITE_FACILITY_MAINTENANCE -> "Facility - Maintenance";
            case SITE_FACTORY_CONDITIONS -> "Factory Conditions";
            default -> "Unknown";
        };
    }

    public static String getSiteToolTipText(int loc) {
        return switch (loc) {
            case SITE_IMPROVISED ->
                  "Battle-worn structures and improvised tools; survival depends on ingenuity and determination. Barely enough to keep units operational.";
            case SITE_FIELD_WORKSHOP ->
                  "Mobile units with essential gear; repairs are quick but rudimentary. Vital for frontline operations.";
            case SITE_FACILITY_BASIC ->
                  "Reliable shelter with all necessary tools for routine maintenance. Adequate but not exceptional.";
            case SITE_FACILITY_MAINTENANCE ->
                  "Well-equipped base with specialized machinery. Enables thorough repairs and maintenance, vital for prolonged campaigns.";
            case SITE_FACTORY_CONDITIONS ->
                  "State-of-the-art facility with advanced equipment. Peak efficiency for production and maintenance, ensuring top performance.";
            default -> "";
        };
    }

    public String getCurrentSiteName() {
        return getSiteName(site);
    }

    public boolean isDeployed() {
        return scenarioId != -1;
    }

    @Override
    public boolean canBeManuallyDispatched() {
        // A deployed unit is committed to a scenario, and a unit still in transit from a purchase hasn't arrived yet.
        return isPresent() && !isDeployed();
    }

    public void undeploy() {
        scenarioId = -1;
    }

    /**
     * Checks whether this unit can enter the map after deployment zones and the available transports are known.
     * A destroyed gyro prevents walking onto the map, not deployment in a fixed position.
     *
     * @param scenario the battle being launched
     * @param deploying units that passed the general deployment checks
     * @return the reason entry is blocked, or {@code null} if the unit can deploy
     */
    public @Nullable String checkWalkOnDeployment(Scenario scenario, Set<Unit> deploying) {
        if (!(entity instanceof Mek mek) || (scenario.getBoardType() != Scenario.T_GROUND)
                  || (mek.getGyroHits() == 0) || mek.isOffBoard()
                  || (mek.getMovementMode() == EntityMovementMode.TRACKED)
                  || (mek.getMovementMode() == EntityMovementMode.WHEELED)
                  || ((mek instanceof LandAirMek) && (mek.getConversionMode() == LandAirMek.CONV_MODE_FIGHTER))) {
            return null;
        }

        // The server has not started yet. Its rules come from the campaign, not the last game's static rules manager.
        var options = campaign.getGameOptions();
        boolean totalWarfare = OptionsConstants.RULES_TW.equals(options.stringOption(OptionsConstants.RULES_SYSTEM));
        RulesManager rules = totalWarfare ? new TWRulesManager() : new CoreRulesManager();
        if (totalWarfare) {
            rules.getRulesGame().setWalkOnDeployment(options.booleanOption(OptionsConstants.BASE_WALK_ON_DEPLOYMENT));
        }
        if (mek.getGyroHits() < rules.getRulesEquipment().hitsToDestroyGyro(mek.getGyroType())) {
            return null;
        }

        int zone = mek.getStartingPos(false);
        if (scenario instanceof AtBDynamicScenario dynamicScenario) {
            if (AtBDynamicScenarioFactory.isPlayerDeployingOffBoard(dynamicScenario, this, mek, campaign)) {
                return null;
            }
            var swap = dynamicScenario.getPlayerUnitSwaps().get(getId());
            if (swap != null) {
                zone = swap.entity.getStartingPos(false);
            }
        }
        if (zone == START_NONE) {
            zone = scenario.getStartingPos();
        }
        if ((zone == START_NONE) || !rules.getRulesGame().restrictDeploymentWidth(mek.getOwner(), zone)) {
            return null;
        }
        if (canEnterOnTransport(deploying)) {
            return null;
        }
        return getTextAt(RESOURCE_BUNDLE, "Unit.checkDeployment.destroyedGyro");
    }

    private boolean canEnterOnTransport(Set<Unit> deploying) {
        for (CampaignTransportType type : CampaignTransportType.values()) {
            ITransportAssignment assignment = getTransportAssignment(type);
            if ((assignment == null) || !assignment.hasTransport()) {
                continue;
            }
            Unit transport = assignment.getTransport();
            if (deploying.contains(transport) && transport.getTransportedUnits(type).contains(this)
                      && (!type.isTacticalTransport() || transport.getEntity().canLoad(entity))) {
                // The lobby assigns ship passengers first and does not retry them as tactical passengers.
                return !type.isShipTransport() || Utilities.canLoadOnShip(this, transport, deploying);
            }
        }
        return false;
    }

    /**
     * Validates the deployment readiness of the unit.
     *
     * <p>
     * This method checks multiple conditions to determine whether the unit is deployable. If the unit is not
     * deployable, a descriptive error message is returned indicating the reason for its ineligibility. If the unit
     * passes all validations, {@code null} is returned, implying it is ready for deployment.
     * <p>
     * <p>
     * Deployment checks performed:
     * <ul>
     * <li>If the unit is not functional, it cannot be deployed.</li>
     * <li>If the unit is unmanned and is not an unmanned trailer, it cannot be
     * deployed.</li>
     * <li>If the unit is in the process of being refitted, it cannot be
     * deployed.</li>
     * <li>If the unit is a tank and does not have the required crew size, it cannot
     * be deployed.</li>
     * <li>If the unit is a BattleArmor unit with empty suits, it cannot be deployed
     * until these
     * are filled or salvaged.</li>
     * </ul>
     *
     * @return A descriptive {@code String} error message if the unit cannot be deployed, or {@code null} if the unit is
     *       deployable.
     */
    // TODO: Add support for advanced medical
    public @Nullable String checkDeployment() {
        String locationProblem = checkDeploymentLocation();
        if (locationProblem != null) {
            return locationProblem;
        }
        if (!isFunctional()) {
            return "unit is not functional";
        }
        if (isUnmanned() && !isNotCrewedEntityType()) {
            return "unit has no pilot";
        }
        if (isRefitting()) {
            return "unit is being refit";
        }
        if (entity instanceof Tank && getTotalCrewSize() < getFullCrewSize()) {
            return "This vehicle requires a crew of " + getFullCrewSize();
        }
        // Taharqa: I am not going to allow BattleArmor units with unmanned suits to
        // deploy. It is
        // possible to hack this to work in MM, but it becomes a serious problem when
        // the unit becomes
        // a total loss because the unmanned suits are also treated as destroyed. I
        // tried hacking something
        // together in ResolveScenarioTracker and decided that it was not right. If
        // someone wants to deploy
        // a non-full strength BA unit, they can salvage the suits that are unmanned and
        // then they can deploy
        // it
        if (entity instanceof BattleArmor) {
            for (int i = BattleArmor.LOC_TROOPER_1; i <= ((BattleArmor) entity).getSquadSize(); i++) {
                if (entity.getInternal(i) == 0) {
                    return "This BattleArmor unit has empty suits. Fill them with pilots or salvage them.";
                }
            }
        }
        return checkCrewArmorKits(entity, getCrew(), getCampaign().getCampaignOptions());
    }

    /**
     * The location part of {@link #checkDeployment()}: scenarios are fought by the main force, so a unit may not deploy
     * while it travels, while it is kept somewhere else, or while one of its crew is somewhere else.
     *
     * @return the reason the unit cannot deploy from where it is, or {@code null} if it is with the main force
     */
    private @Nullable String checkDeploymentLocation() {
        IPlace unitPlace = getPlace();
        // A unit with no place predates locations and is treated as being with the main force.
        if (unitPlace == null) {
            return null;
        }
        if (LocationUtils.isOnTheWay(this)) {
            return getTextAt(RESOURCE_BUNDLE, "Unit.checkDeployment.inTransit");
        }
        if (LocationUtils.isAwayFromMainForce(this, getCampaign())) {
            return getTextAt(RESOURCE_BUNDLE, "Unit.checkDeployment.awayFromForce");
        }
        for (Person crewMember : getCrew()) {
            IPlace crewPlace = crewMember.getPlace();
            if ((crewPlace != null) && (crewPlace != unitPlace)) {
                return getFormattedTextAt(RESOURCE_BUNDLE, "Unit.checkDeployment.crewElsewhere",
                      crewMember.getFullTitle());
            }
        }
        return null;
    }

    /**
     * The armor-kit part of {@link #checkDeployment()}: when the campaign requires it, a Mek may not deploy unless every
     * crew member wears one of the three MekWarrior kits (Basic, Advanced, or Clan), and an aerospace fighter or LAM
     * may not deploy unless every crew member wears the Aerospace Fighter Pilot Kit — in both cases the kit carries
     * the neurohelmet. LAMs fall under the aerospace requirement, not the MekWarrior one, as LAM pilots wear the
     * aerospace kit. Conventional fighters are not affected.
     *
     * @param entity  the unit's entity
     * @param crew    the unit's crew
     * @param options the campaign options
     *
     * @return the reason the crew cannot deploy, or {@code null} if their kits allow it
     *
     * @author Illiani
     * @since 0.51.01
     */
    static @Nullable String checkCrewArmorKits(@Nullable Entity entity, List<Person> crew, CampaignOptions options) {
        boolean isLandAirMek = entity instanceof LandAirMek;
        if ((entity instanceof Mek) && !isLandAirMek
                  && options.get(CampaignOption.REQUIRE_MEKWARRIOR_KIT_TO_DEPLOY)) {
            for (Person crewMember : crew) {
                if (!ArmorKitCatalog.isMekWarriorKit(crewMember.getArmorKitName())) {
                    return getTextAt(RESOURCE_BUNDLE, "Unit.checkDeployment.needsMekWarriorKit");
                }
            }
        }
        if ((entity != null) && (entity.isAerospaceFighter() || isLandAirMek)
                  && options.get(CampaignOption.REQUIRE_AEROSPACE_KIT_TO_DEPLOY)) {
            for (Person crewMember : crew) {
                if (!ArmorKitCatalog.isAerospacePilotKit(crewMember.getArmorKitName())) {
                    return getTextAt(RESOURCE_BUNDLE, "Unit.checkDeployment.needsAerospaceKit");
                }
            }
        }
        return null;
    }

    /**
     * @return Have to make one here because the one in MegaMek only returns true if operable
     */
    public boolean hasTSM() {
        for (Mounted<?> mEquip : entity.getMisc()) {
            MiscType miscType = (MiscType) mEquip.getType();
            if (null != miscType && miscType.hasFlag(MiscType.F_TSM)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns true if there is at least one missing critical slot for this system in the given location
     */
    public boolean isSystemMissing(int system, int loc) {
        for (int i = 0; i < entity.getNumberOfCriticalSlots(loc); i++) {
            CriticalSlot ccs = entity.getCritical(loc, i);
            if ((ccs != null) &&
                      (ccs.getType() == CriticalSlot.TYPE_SYSTEM) &&
                      (ccs.getIndex() == system) &&
                      ccs.isMissing()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Number of slots doomed, missing or destroyed in all locations
     */
    public int getHitCriticalSlots(int type, int index) {
        int hits = 0;
        for (int loc = 0; loc < entity.locations(); loc++) {
            hits += getHitCriticalSlots(type, index, loc);
        }
        return hits;
    }

    /**
     * Number of slots doomed, missing or destroyed in a location
     */
    public int getHitCriticalSlots(int type, int index, int loc) {
        int hits = 0;
        Mounted<?> m = null;
        if (type == CriticalSlot.TYPE_EQUIPMENT) {
            m = entity.getEquipment(index);
        }

        int numberOfCriticalSlots = entity.getNumberOfCriticalSlots(loc);
        for (int i = 0; i < numberOfCriticalSlots; i++) {
            CriticalSlot ccs = entity.getCritical(loc, i);

            // Check to see if this crit mounts the supplied item
            // For systems, we can compare the index, but for equipment we
            // need to get the Mounted that is mounted in that index and
            // compare types. Superheavies may have two Mounted in each crit
            if ((ccs != null) && (ccs.getType() == type)) {
                if (ccs.isDestroyed()) {
                    if ((type == CriticalSlot.TYPE_SYSTEM) && (ccs.getIndex() == index)) {
                        hits++;
                    } else if ((type == CriticalSlot.TYPE_EQUIPMENT) &&
                                     (null != m) &&
                                     (m.equals(ccs.getMount()) || m.equals(ccs.getMount2()))) {
                        hits++;
                    }
                }
            }
        }
        return hits;
    }

    /**
     * Marks critical slots of a system or piece of equipment as damaged until it has the given number of damaged
     * slots. Slots already damaged count toward that number and are left as they are, so applying a part's hits to a
     * unit whose slots were hit in battle does not add damage on top of the battle damage.
     *
     * @param type         {@link CriticalSlot#TYPE_SYSTEM} or {@link CriticalSlot#TYPE_EQUIPMENT}
     * @param equipmentNum the system index or equipment number
     * @param hits         how many slots should be damaged in all
     */
    public void damageSystem(int type, int equipmentNum, int hits) {
        // Battle damage marks a slot hit but not destroyed, so count every damaged slot, not only destroyed ones
        int existingHits = getDamagedCriticalSlots(type, equipmentNum);
        int neededHits = max(0, hits - existingHits);
        int usedHits = 0;
        for (int loc = 0; loc < getEntity().locations(); loc++) {
            if (neededHits > usedHits) {
                usedHits += damageSystem(type, equipmentNum, loc, neededHits - usedHits);
            }
        }
    }

    /**
     * Marks up to the given number of undamaged critical slots of a system or piece of equipment in one location as
     * damaged.
     *
     * @param type         {@link CriticalSlot#TYPE_SYSTEM} or {@link CriticalSlot#TYPE_EQUIPMENT}
     * @param equipmentNum the system index or equipment number
     * @param loc          the location
     * @param hits         how many slots to mark at most
     *
     * @return how many slots were marked
     */
    public int damageSystem(int type, int equipmentNum, int loc, int hits) {
        int numHits = 0;
        for (int i = 0; i < getEntity().getNumberOfCriticalSlots(loc); i++) {
            CriticalSlot cs = getEntity().getCritical(loc, i);
            // ignore empty & system slots
            if ((cs == null) || (cs.getType() != type)) {
                continue;
            }
            Mounted<?> mounted = getEntity().getEquipment(equipmentNum);
            Mounted<?> m1 = cs.getMount();
            Mounted<?> m2 = cs.getMount2();
            if (cs.getIndex() == equipmentNum || (mounted != null && (mounted.equals(m1) || mounted.equals(m2)))) {
                // A slot already damaged in battle is not damaged again
                if ((numHits < hits) && !cs.isDamaged()) {
                    cs.setHit(true);
                    cs.setDestroyed(true);
                    cs.setRepairable(true);
                    cs.setMissing(false);
                    numHits++;
                }
            }
        }
        return numHits;
    }

    /**
     * @return how many critical slots of a system or piece of equipment are damaged, hit or destroyed, in all
     *       locations
     */
    private int getDamagedCriticalSlots(int type, int equipmentNum) {
        Mounted<?> mounted = (type == CriticalSlot.TYPE_EQUIPMENT) ? entity.getEquipment(equipmentNum) : null;
        int damagedSlots = 0;
        for (int location = 0; location < entity.locations(); location++) {
            for (int slot = 0; slot < entity.getNumberOfCriticalSlots(location); slot++) {
                CriticalSlot criticalSlot = entity.getCritical(location, slot);
                if ((criticalSlot != null) && criticalSlot.isDamaged()
                          && isSlotOf(criticalSlot, type, equipmentNum, mounted)) {
                    damagedSlots++;
                }
            }
        }
        return damagedSlots;
    }

    /**
     * @return {@code true} when a critical slot holds the given system, or the given equipment (superheavy units can
     *       hold two pieces of equipment in one slot)
     */
    private static boolean isSlotOf(CriticalSlot criticalSlot, int type, int index, @Nullable Mounted<?> mounted) {
        if (criticalSlot.getType() != type) {
            return false;
        }
        if (type == CriticalSlot.TYPE_SYSTEM) {
            return criticalSlot.getIndex() == index;
        }
        return (mounted != null) && (mounted.equals(criticalSlot.getMount()) || mounted.equals(criticalSlot.getMount2()));
    }

    public void destroySystem(int type, int equipmentNum) {
        for (int loc = 0; loc < getEntity().locations(); loc++) {
            destroySystem(type, equipmentNum, loc);
        }
    }

    public void destroySystem(int type, int equipmentNum, int loc) {
        for (int i = 0; i < getEntity().getNumberOfCriticalSlots(loc); i++) {
            CriticalSlot cs = getEntity().getCritical(loc, i);
            // ignore empty & system slots
            if ((cs == null) || (cs.getType() != type)) {
                continue;
            }
            Mounted<?> mounted = getEntity().getEquipment(equipmentNum);
            Mounted<?> m1 = cs.getMount();
            Mounted<?> m2 = cs.getMount2();
            if (cs.getIndex() == equipmentNum || (mounted != null && (mounted.equals(m1) || mounted.equals(m2)))) {
                cs.setHit(true);
                cs.setDestroyed(true);
                cs.setRepairable(false);
                cs.setMissing(false);
            }
        }
    }

    public void destroySystem(int type, int equipmentNum, int loc, int hits) {
        int numHits = 0;
        for (int i = 0; i < getEntity().getNumberOfCriticalSlots(loc); i++) {
            CriticalSlot cs = getEntity().getCritical(loc, i);
            // ignore empty & system slots
            if ((cs == null) || (cs.getType() != type)) {
                continue;
            }
            Mounted<?> mounted = getEntity().getEquipment(equipmentNum);
            Mounted<?> m1 = cs.getMount();
            Mounted<?> m2 = cs.getMount2();
            if (cs.getIndex() == equipmentNum || (mounted != null && (mounted.equals(m1) || mounted.equals(m2)))) {
                if (numHits < hits) {
                    cs.setHit(true);
                    cs.setDestroyed(true);
                    cs.setRepairable(false);
                    cs.setMissing(false);
                    numHits++;
                } else {
                    cs.setHit(false);
                    cs.setDestroyed(false);
                    cs.setRepairable(true);
                    cs.setMissing(false);
                }
            }
        }
    }

    public void repairSystem(int type, int equipmentNum) {
        for (int loc = 0; loc < getEntity().locations(); loc++) {
            repairSystem(type, equipmentNum, loc);
        }
    }

    public void repairSystem(int type, int equipmentNum, int loc) {
        for (int i = 0; i < getEntity().getNumberOfCriticalSlots(loc); i++) {
            CriticalSlot cs = getEntity().getCritical(loc, i);
            // ignore empty & system slots
            if ((cs == null) || (cs.getType() != type)) {
                continue;
            }
            Mounted<?> mounted = getEntity().getEquipment(equipmentNum);
            Mounted<?> m1 = cs.getMount();
            Mounted<?> m2 = cs.getMount2();
            if (cs.getIndex() == equipmentNum || (mounted != null && (mounted.equals(m1) || mounted.equals(m2)))) {
                cs.setHit(false);
                cs.setMissing(false);
                cs.setDestroyed(false);
                cs.setBreached(false);
                cs.setRepairable(true);
            }
        }
    }

    public boolean isDamaged() {
        return getDamageState() != Entity.DMG_NONE;
    }

    public Money getSellValue() {
        if (isUseAlternateUnitCost()) {
            return getAlternateSellValue();
        }

        Money partsValue = Money.zero();

        partsValue = partsValue.plus(parts.stream()
                                           .map(x -> x.getActualValue().multipliedBy(x.getQuantity()))
                                           .collect(Collectors.toList()));

        // we use an alternative method of getting sell value for infantry
        if (entity instanceof Infantry) {
            Money unitCost = Money.of(entity.getAlternateCost());
            double[] usedPartPriceMultipliers = campaign.getCampaignOptions().get(CampaignOption.USED_PART_PRICE_MULTIPLIERS);

            Money infantryValue = switch (this.getQuality()) {
                case QUALITY_A -> unitCost.multipliedBy(usedPartPriceMultipliers[0]);
                case QUALITY_B -> unitCost.multipliedBy(usedPartPriceMultipliers[1]);
                case QUALITY_C -> unitCost.multipliedBy(usedPartPriceMultipliers[2]);
                case QUALITY_D -> unitCost.multipliedBy(usedPartPriceMultipliers[3]);
                case QUALITY_E -> unitCost.multipliedBy(usedPartPriceMultipliers[4]);
                case QUALITY_F -> unitCost.multipliedBy(usedPartPriceMultipliers[5]);
            };

            // Apply obsolete quirk resale modifier
            double obsoleteMultiplier = entity.getObsoleteResaleModifier(campaign.getGameYear());
            if (obsoleteMultiplier < 1.0) {
                infantryValue = infantryValue.multipliedBy(obsoleteMultiplier);
            }

            return infantryValue;
        }

        // We need to adjust this for equipment that doesn't show up as parts
        // Docking collars, Grav decks, KF Drive - Now parts
        // Drive unit - see SpacecraftEngine
        if (entity instanceof SmallCraft || entity instanceof Jumpship) {
            if (entity instanceof SmallCraft) {
                // JS/SS/WS Bridge, Computer - see CombatInformationCenter
                // bridge
                partsValue = partsValue.plus(200000.0 + 10.0 * entity.getWeight());
                // computer
                partsValue = partsValue.plus(200000.0);
            }
            // Jump Sail and KF drive support systems
            if ((entity instanceof Jumpship js) && !(entity instanceof SpaceStation)) {
                Money driveCost = Money.zero();
                // sail
                driveCost = driveCost.plus(50000.0 * (30.0 + (js.getWeight() / 7500.0)));
                // lithium fusion and compact core?
                if (js.getDriveCoreType() == Jumpship.DRIVE_CORE_COMPACT && js.hasLF()) {
                    driveCost = driveCost.multipliedBy(15);
                } else if (js.getDriveCoreType() == Jumpship.DRIVE_CORE_COMPACT) {
                    // just a compact core?
                    driveCost = driveCost.multipliedBy(5);
                } else if (js.hasLF()) {
                    // lithium fusion?
                    driveCost = driveCost.multipliedBy(3);
                }
                // Drive Support Systems
                if (js instanceof Warship) {
                    driveCost = driveCost.plus(20000000.0 * (50.0 + js.getWeight() / 10000.0));
                } else {
                    driveCost = driveCost.plus(10000000.0 * (js.getWeight() / 10000.0));
                }
                partsValue = partsValue.plus(driveCost);

                // HPG
                if (js.hasHPG()) {
                    partsValue = partsValue.plus(1000000000.0);
                }

                // fuel tanks
                partsValue = partsValue.plus(200.0 * js.getFuel() / js.getFuelPerTon());

                // armor
                partsValue = partsValue.plus(js.getArmorWeight(js.locations()) * ArmorType.forEntity(js).getCost());

                // heat sinks
                Money sinkCost = Money.of(2000.0 + 4000.0 * js.getHeatType());// == HEAT_DOUBLE ? 6000 : 2000
                partsValue = partsValue.plus(sinkCost.multipliedBy(js.getOHeatSinks()));

                // get bays
                int bayDoors = 0;
                Money bayCost = Money.zero();
                for (Bay next : js.getTransportBays()) {
                    bayDoors += next.getDoors();
                    if ((next instanceof MekBay) || (next instanceof ASFBay) || (next instanceof SmallCraftBay)) {
                        bayCost = bayCost.plus(20000.0 * next.getCapacity());
                    }
                    if ((next instanceof LightVehicleBay) || (next instanceof HeavyVehicleBay)) {
                        bayCost = bayCost.plus(20000.0 * next.getCapacity());
                    }
                }

                partsValue = partsValue.plus(bayCost.plus(bayDoors * 1000.0));

                // lifeboats and escape pods
                partsValue = partsValue.plus((js.getLifeBoats() + js.getEscapePods()) * 5000.0);
            }
        }

        // ProtoMeks: heat sinks can't be hit
        if (entity instanceof ProtoMek) {
            int sinks = 0;
            for (Mounted<?> mount : entity.getWeaponList()) {
                if (mount.getType().hasFlag(WeaponType.F_ENERGY)) {
                    WeaponType weaponType = (WeaponType) mount.getType();
                    sinks += weaponType.getHeat();
                }
            }
            partsValue = partsValue.plus(2000.0 * sinks);
        }

        // Scale the final value by the entity's price multiplier
        if (entity != null) {
            partsValue = partsValue.multipliedBy(entity.getPriceMultiplier());

            // Apply obsolete quirk resale modifier
            double obsoleteMultiplier = entity.getObsoleteResaleModifier(campaign.getGameYear());
            if (obsoleteMultiplier < 1.0) {
                partsValue = partsValue.multipliedBy(obsoleteMultiplier);
            }
        }

        return partsValue;
    }

    /**
     * Returns a detailed breakdown of how the sell value is calculated. Shows buy new price, current worth based on
     * quality, and final sell price. Useful for GM mode to understand what factors affect the unit's sale price.
     *
     * @return A formatted string showing the sell value breakdown
     */
    public String getSellValueBreakdown() {
        StringBuilder breakdown = new StringBuilder();
        CampaignOptions campaignOptions = campaign.getCampaignOptions();

        if (isUseAlternateUnitCost()) {
            Money alternateUnitCost = getAlternateUnitCost();
            breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.alternate.battleValue",
                  getUnitBattleValue())).append("<br>");
            breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.buyNew",
                  alternateUnitCost.toAmountAndSymbolString())).append("<br>");
            breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.alternate.half",
                  String.format("%.2f", ALTERNATE_UNIT_COST_SELL_FRACTION))).append("<br>");
            breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.quality",
                  getQualityName(), String.format("%.2f", getAlternateQualityMultiplier()))).append("<br>");
            double obsoleteMultiplier = (entity == null) ? 1.0 :
                                              entity.getObsoleteResaleModifier(campaign.getGameYear());
            if ((entity != null) && (obsoleteMultiplier < 1.0)) {
                int yearsObsolete = campaign.getGameYear() - entity.getObsoleteYearForModifiers(campaign.getGameYear());
                breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.obsolete",
                      yearsObsolete, String.format("%.2f", obsoleteMultiplier))).append("<br>");
            }
            breakdown.append("<hr>");
            breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.sellFor",
                  getAlternateSellValue().toAmountString()));
            return breakdown.toString();
        }

        // Get the "buy new" price
        Money buyNewPrice = getPurchaseCost();
        breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.buyNew",
              buyNewPrice.toAmountAndSymbolString())).append("<br>");

        // Get quality info
        String qualityName = getQuality().toName(campaignOptions.get(CampaignOption.REVERSE_QUALITY_NAMES));
        double[] usedPartPriceMultipliers = campaignOptions.get(CampaignOption.USED_PART_PRICE_MULTIPLIERS);
        double qualityMultiplier = usedPartPriceMultipliers[getQuality().toNumeric()];

        // Calculate current worth (before obsolete modifier)
        Money currentWorth = getSellValueBeforeObsolete();
        breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.quality",
              qualityName, String.format("%.2f", qualityMultiplier))).append("<br>");
        breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.currentWorth",
              currentWorth.toAmountString())).append("<br>");

        // Check for obsolete quirk
        Money sellFor = currentWorth;
        if (entity != null) {
            double obsoleteMultiplier = entity.getObsoleteResaleModifier(campaign.getGameYear());
            if (obsoleteMultiplier < 1.0) {
                int yearsObsolete = campaign.getGameYear() - entity.getObsoleteYearForModifiers(campaign.getGameYear());
                breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.obsolete",
                      yearsObsolete, String.format("%.2f", obsoleteMultiplier))).append("<br>");
                sellFor = currentWorth.multipliedBy(obsoleteMultiplier);
            }
        }

        double acquisitionMultiplier = getAcquisitionMultiplier();
        if (acquisitionMultiplier != 1.0) {
            breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.acquisition",
                  String.format("%.2f", acquisitionMultiplier))).append("<br>");
            sellFor = sellFor.multipliedBy(acquisitionMultiplier);
        }

        breakdown.append("<hr>");
        breakdown.append(getFormattedTextAt(RESOURCE_BUNDLE, "Unit.sellBreakdown.sellFor",
              sellFor.toAmountString()));
        return breakdown.toString();
    }

    /**
     * Calculates the sell value before applying the obsolete quirk modifier. This represents the "current worth" of the
     * unit based on its parts and quality.
     *
     * @return The unit's value before obsolete modifier
     */
    private Money getSellValueBeforeObsolete() {
        // Infantry uses alternate calculation
        if (entity instanceof Infantry) {
            Money unitCost = Money.of(entity.getAlternateCost());
            double[] usedPartPriceMultipliers = campaign.getCampaignOptions().get(CampaignOption.USED_PART_PRICE_MULTIPLIERS);
            double qualityMultiplier = usedPartPriceMultipliers[getQuality().toNumeric()];
            return unitCost.multipliedBy(qualityMultiplier);
        }

        // Standard calculation - sum of parts (includes quality via getActualValue)
        Money partsValue = Money.zero();
        for (Part part : parts) {
            partsValue = partsValue.plus(part.getActualValue().multipliedBy(part.getQuantity()));
        }

        // Spacecraft additions - cost formulas from TechManual (TM pg 274-284)
        if (entity instanceof SmallCraft || entity instanceof Jumpship) {
            if (entity instanceof SmallCraft) {
                // Bridge: 200,000 + (10 * tonnage) C-Bills
                partsValue = partsValue.plus(200000.0 + 10.0 * entity.getWeight());
                // Computer: 200,000 C-Bills
                partsValue = partsValue.plus(200000.0);
            }
            if ((entity instanceof Jumpship jumpShip) && !(entity instanceof SpaceStation)) {
                Money driveCost = Money.zero();
                // Jump Sail: 50,000 * (30 + (tonnage / 7,500)) C-Bills
                driveCost = driveCost.plus(50000.0 * (30.0 + (jumpShip.getWeight() / 7500.0)));
                // Drive core multipliers: Compact x5, LF x3, Compact+LF x15
                if (jumpShip.getDriveCoreType() == Jumpship.DRIVE_CORE_COMPACT && jumpShip.hasLF()) {
                    driveCost = driveCost.multipliedBy(15);
                } else if (jumpShip.getDriveCoreType() == Jumpship.DRIVE_CORE_COMPACT) {
                    driveCost = driveCost.multipliedBy(5);
                } else if (jumpShip.hasLF()) {
                    driveCost = driveCost.multipliedBy(3);
                }
                // Drive Support Systems
                // Warship: 20,000,000 * (50 + (tonnage / 10,000))
                // JumpShip: 10,000,000 * (tonnage / 10,000)
                if (jumpShip instanceof Warship) {
                    driveCost = driveCost.plus(20000000.0 * (50.0 + jumpShip.getWeight() / 10000.0));
                } else {
                    driveCost = driveCost.plus(10000000.0 * (jumpShip.getWeight() / 10000.0));
                }
                partsValue = partsValue.plus(driveCost);

                // HPG: 1,000,000,000 C-Bills
                if (jumpShip.hasHPG()) {
                    partsValue = partsValue.plus(1000000000.0);
                }
                // Fuel: 200 C-Bills per ton
                partsValue = partsValue.plus(200.0 * jumpShip.getFuel() / jumpShip.getFuelPerTon());
                partsValue = partsValue.plus(jumpShip.getArmorWeight(jumpShip.locations()) *
                                                   ArmorType.forEntity(jumpShip).getCost());

                // Heat sinks: 2,000 (single) or 6,000 (double) C-Bills each
                Money sinkCost = Money.of(2000.0 + 4000.0 * jumpShip.getHeatType());
                partsValue = partsValue.plus(sinkCost.multipliedBy(jumpShip.getOHeatSinks()));

                int bayDoors = 0;
                Money bayCost = Money.zero();
                for (Bay next : jumpShip.getTransportBays()) {
                    bayDoors += next.getDoors();
                    // Mek/ASF/SmallCraft Bays: 20,000 C-Bills per cubicle
                    if ((next instanceof MekBay) || (next instanceof ASFBay) || (next instanceof SmallCraftBay)) {
                        bayCost = bayCost.plus(20000.0 * next.getCapacity());
                    }
                    // Vehicle Bays: 20,000 C-Bills per cubicle
                    if ((next instanceof LightVehicleBay) || (next instanceof HeavyVehicleBay)) {
                        bayCost = bayCost.plus(20000.0 * next.getCapacity());
                    }
                }
                // Bay doors: 1,000 C-Bills each
                partsValue = partsValue.plus(bayCost.plus(bayDoors * 1000.0));
                // Life boats/escape pods: 5,000 C-Bills each
                partsValue = partsValue.plus((jumpShip.getLifeBoats() + jumpShip.getEscapePods()) * 5000.0);
            }
        }

        // ProtoMek heat sinks - 2,000 C-Bills each (TM pg 274-284)
        if (entity instanceof ProtoMek) {
            int sinks = 0;
            for (Mounted<?> mount : entity.getWeaponList()) {
                if (mount.getType().hasFlag(WeaponType.F_ENERGY)) {
                    WeaponType weaponType = (WeaponType) mount.getType();
                    sinks += weaponType.getHeat();
                }
            }
            partsValue = partsValue.plus(2000.0 * sinks);
        }

        // Apply entity price multiplier
        if (entity != null) {
            partsValue = partsValue.multipliedBy(entity.getPriceMultiplier());
        }

        return partsValue;
    }

    public double getCargoCapacityForSalvage() {
        // Based on the unit's current walk MP, so battle damage limits how much it can haul. Scenario circumstances,
        // such as the weather and gravity of whatever game the unit was last in, are ignored.
        int currentWalkMP = getEntity().getWalkMP(MPCalculationSetting.AS_CONVERSION);
        return getCargoCapacity(Math.max(0, currentWalkMP - 1), FormationType.SALVAGE);
    }

    public double getCargoCapacityForConvoy() {
        return getCargoCapacity(0, FormationType.CONVOY);
    }

    /**
     * @return the total cargo capacity of the entity. Returns 0.0 if the entity is not fully crewed.
     *
     * @deprecated create a more specific one like {@link #getCargoCapacityForConvoy} or
     *       {@link #getCargoCapacityForSalvage}
     *       <br>
     *       Calculates and returns the cargo capacity of the entity based on its transport bays, mounted equipment, and
     *       other relevant factors.
     *
     *       <p>
     *       The total cargo capacity is derived from the following:
     *       </p>
     *       <ul>
     *       <li>The usable capacities of transport bays ({@link CargoBay},
     *       {@link RefrigeratedCargoBay},
     *       or {@link InsulatedCargoBay}), adjusted for existing damage.</li>
     *       <li>The tonnage of mounted equipment tagged with the {@code F_CARGO} flag,
     *       provided
     *       the equipment is operable and located in non-destroyed sections of the
     *       entity.</li>
     *       </ul>
     *
     *       <p>
     *       <strong>Special Conditions:</strong>
     *       </p>
     *       <ul>
     *       <li>The method returns {@code 0.0} if the entity is not fully crewed.</li>
     *       <li>Bays or mounted equipment damaged beyond usability are excluded from the
     *       total.</li>
     *       <li>Only equipment in valid (non-destroyed) sections of the entity are
     *       considered.</li>
     *       </ul>
     */
    @Deprecated(since = "0.50.10")
    public double getCargoCapacity() {
        return getCargoCapacity(0, FormationType.CONVOY);
    }

    /**
     * Calculates and returns the cargo capacity of the entity based on its transport bays, mounted equipment, and other
     * relevant factors.
     *
     * <p>
     * The total cargo capacity is derived from the following:
     * </p>
     * <ul>
     * <li>The usable capacities of transport bays ({@link CargoBay},
     * {@link RefrigeratedCargoBay},
     * or {@link InsulatedCargoBay}), adjusted for existing damage.</li>
     * <li>The tonnage of mounted equipment tagged with the {@code F_CARGO} flag,
     * provided
     * the equipment is operable and located in non-destroyed sections of the
     * entity.</li>
     * </ul>
     *
     * <p>
     * <strong>Special Conditions:</strong>
     * </p>
     * <ul>
     * <li>The method returns {@code 0.0} if the entity is not fully crewed.</li>
     * <li>Bays or mounted equipment damaged beyond usability are excluded from the
     * total.</li>
     * <li>Only equipment in valid (non-destroyed) sections of the entity are
     * considered.</li>
     * </ul>
     *
     * @param maximumMpPenalty the maximum movement penalty that can be applied to the entity.
     * @param formationType    the type of force (e.g., convoy) which determines certain restrictions on transportation
     *                         capacity.
     *
     * @return the total cargo capacity of the entity. Returns 0.0 if the entity is not fully crewed.
     */
    public double getCargoCapacity(int maximumMpPenalty, FormationType formationType) {
        if (!isFullyCrewed()) {
            return 0.0;
        }

        double capacity = 0.0;
        double cargoBayCapacity = -getTotalWeightOfUnitsAssignedToBeTransported(TACTICAL_TRANSPORT, CARGO_BAY);

        final Set<TransporterType> cargoTransporterTypes =
              CampaignTransportUtilities.mapICarryableToTransporters(TACTICAL_TRANSPORT, new Cargo());

        int currentMpReduction = 0;
        int liftHoistCount = 0;
        double liftHoistCapacity = 0.0;
        double roofRackCapacity = 0.0;

        // Add capacities from transport bays
        for (Transporter transporter : entity.getTransports()
                                             .stream()
                                             .filter(t -> cargoTransporterTypes.contains(TransporterType.getTransporterType(
                                                   t)))
                                             .toList()) {

            double actualCapacity = max(0, transporter.getUnused());

            if (transporter instanceof CargoBay) {
                cargoBayCapacity += actualCapacity;
            } else {
                // No using your arms, roof rack, or lift hoists for convoys!
                if (transporter instanceof ExternalCargo) {
                    if (formationType != FormationType.CONVOY) {
                        if (transporter instanceof RoofRack) {
                            roofRackCapacity += actualCapacity;
                            continue;
                        }
                        if (transporter instanceof LiftHoist) {
                            // Lift Hoist
                            liftHoistCount++;
                            liftHoistCapacity += actualCapacity;
                            continue;
                        }
                    }
                    // Do not add to capacity now
                    continue;
                }
                capacity += actualCapacity;
            }
        }

        capacity += max(0, cargoBayCapacity);

        // Add capacities from mounted equipment
        for (Mounted<?> mounted : entity.getMisc()) {
            if (mounted.getType().hasFlag(F_CARGO)) {
                // isOperable doesn't check if the mounted location still exists, so we check for that first. Cargo
                // at LOC_NONE, such as a fighter's fuselage pod space, has no location to lose.
                int location = mounted.getLocation();
                boolean isLocationIntact = (location == Entity.LOC_NONE) || !entity.isLocationBad(location);
                if (isLocationIntact && mounted.isOperable()) {
                    capacity += mounted.getTonnage();
                }
            }
        }

        // No using your arms, roof rack, or lift hoists for convoys!
        if (formationType != FormationType.CONVOY) {
            // Current rather than original MP, so battle damage is taken into account (but not the conditions of
            // whatever game the unit was last in)
            int currentWalkMP = getEntity().getWalkMP(MPCalculationSetting.AS_CONVERSION);
            if (liftHoistCount > 0) {
                // Active TSM doubles what a lift hoist can pick up, so its capacity can exceed the usual limit
                double maxLiftHoistCapacity = max(liftHoistCount * getEntity().getTonnage() / 2, liftHoistCapacity);
                // Lift Hoist
                if (maximumMpPenalty == 0) {
                    capacity += Math.clamp(getEntity().getTonnage() / 2, liftHoistCapacity,
                          maxLiftHoistCapacity);
                } else if (maximumMpPenalty == 1) {
                    capacity += Math.clamp(getEntity().getTonnage(), liftHoistCapacity,
                          maxLiftHoistCapacity);
                } else if (maximumMpPenalty > 1) {
                    capacity += liftHoistCapacity;
                }
            }

            if (roofRackCapacity > 0) {
                if (maximumMpPenalty - currentMpReduction > 2 ||
                          maximumMpPenalty - currentMpReduction >= currentWalkMP / 2) {
                    // If we're okay with the max roof rack penalty, let's take it
                    if (maximumMpPenalty - currentMpReduction >= currentWalkMP / 2) {
                        capacity += roofRackCapacity;
                    } else {
                        capacity += Math.max(roofRackCapacity, getEntity().getTonnage() / 4.0);
                    }
                }
            }
        }

        return capacity;
    }

    public double getRefrigeratedCargoCapacity() {
        double capacity = 0;
        for (Bay bay : entity.getTransportBays()) {
            if (bay instanceof RefrigeratedCargoBay) {
                capacity += bay.getCapacity();
            }
        }
        return capacity;
    }

    public double getLiquidCargoCapacity() {
        double capacity = 0;
        for (Bay bay : entity.getTransportBays()) {
            if (bay instanceof LiquidCargoBay) {
                capacity += bay.getCapacity();
            }
        }
        return capacity;
    }

    public double getLivestockCargoCapacity() {
        double capacity = 0;
        for (Bay bay : entity.getTransportBays()) {
            if (bay instanceof LivestockCargoBay) {
                capacity += bay.getCapacity();
            }
        }
        return capacity;
    }

    public double getInsulatedCargoCapacity() {
        double capacity = 0;
        for (Bay bay : entity.getTransportBays()) {
            if (bay instanceof InsulatedCargoBay) {
                capacity += bay.getCapacity();
            }
        }
        return capacity;
    }

    /**
     * Calculates the total weight of all units assigned to be transported in this unit for a specific transport type
     * and transporter type.
     *
     * <p>This method:</p>
     * <ul>
     *     <li>Finds all units currently assigned to be transported by this unit with the specified transport type.</li>
     *     <li>For each transported unit, checks if it is assigned to a transporter of the specified type.</li>
     *     <li>Counts infantry in tactical cargo space at full strength, even after casualties (TW, p. 223).</li>
     * </ul>
     *
     * @param transportType   The transport type to match when retrieving transported units.
     * @param transporterType The transporter type to filter assignments (only units assigned to this type are
     *                        considered).
     *
     * @return The sum weight of all units assigned to this unit via the given transport and transporter type.
     *
     * @author Illiani
     * @since 0.50.05
     */
    public double getTotalWeightOfUnitsAssignedToBeTransported(CampaignTransportType transportType,
          TransporterType transporterType) {
        AbstractTransportedUnitsSummary transportSummary = getTransportedUnitsSummary(transportType);
        double cargoCapacityUsage = 0;

        if (transportSummary != null) {
            for (Unit transportedUnit : transportSummary.getTransportedUnits()) {
                ITransportAssignment assignment = transportedUnit.getTransportAssignment(transportType);
                if (assignment == null || assignment.getTransporterType() != transporterType) {
                    continue;
                }
                Entity transportedEntity = transportedUnit.getEntity();
                if (transportType == TACTICAL_TRANSPORT && transporterType == CARGO_BAY
                          && transportedEntity instanceof Infantry infantry) {
                    cargoCapacityUsage += CargoBay.infantrySpaceRequired(infantry);
                } else {
                    cargoCapacityUsage += transportedEntity.getWeight();
                }
            }
        }

        return cargoCapacityUsage;
    }

    /**
     * Convenience method to call the right capacity getter based on unit type and weight
     *
     * @param unitType   integer obtained from a unit's entity that denotes its type (mek, tank, etc.)
     * @param unitWeight double Weight in tons of the unit's entity. Important for tanks and infantry
     */
    public double getCorrectBayCapacity(int unitType, double unitWeight) {
        switch (unitType) {
            case UnitType.MEK:
                return getCurrentMekCapacity();
            case UnitType.AEROSPACE_FIGHTER:
            case UnitType.CONV_FIGHTER:
            case UnitType.AERO:
                // Return a small craft slot if no ASF slots exist
                if (getCurrentASFCapacity() > 0) {
                    return getCurrentASFCapacity();
                } else {
                    return getCurrentSmallCraftCapacity();
                }
            case UnitType.DROPSHIP:
                return getCurrentDocks();
            case UnitType.SMALL_CRAFT:
                return getCurrentSmallCraftCapacity();
            case UnitType.BATTLE_ARMOR:
                return getCurrentBattleArmorCapacity();
            case UnitType.INFANTRY:
                return getCurrentInfantryCapacity();
            case UnitType.TANK:
            case UnitType.NAVAL:
            case UnitType.VTOL:
                // Return the smallest available bay that can hold the unit
                if (unitWeight <= 50) {
                    if (getCurrentLightVehicleCapacity() > 0) {
                        return getCurrentLightVehicleCapacity();
                    } else if (getCurrentHeavyVehicleCapacity() > 0) {
                        return getCurrentHeavyVehicleCapacity();
                    } else {
                        return getCurrentSuperHeavyVehicleCapacity();
                    }
                } else if (unitWeight <= 100) {
                    if (getCurrentHeavyVehicleCapacity() > 0) {
                        return getCurrentHeavyVehicleCapacity();
                    } else {
                        return getCurrentSuperHeavyVehicleCapacity();
                    }
                } else {
                    return getCurrentSuperHeavyVehicleCapacity();
                }
            default:
                LOGGER.error("No transport bay defined for specified unit type.");
                return 0;
        }
    }

    /**
     * Convenience method to call the right capacity update based on unit type When updating capacity, this method is
     * concerned primarily with ensuring that space isn't released beyond the unit's maximum. Checks are made to keep
     * from going below 0 before we ever get here.
     *
     * @param unitType   integer obtained from a unit's entity that denotes its type (mek, tank, etc.)
     * @param unitWeight double Weight in tons of the unit's entity. Important for infantry
     * @param addUnit    boolean value that determines whether to add or subtract 1 from bay capacity
     * @param bayNumber  integer representing the bay number that has been assigned to a cargo entity
     */
    public void updateBayCapacity(int unitType, double unitWeight, boolean addUnit, int bayNumber) {
        // Default. Consume 1 bay of the appropriate type
        int amount = -1;
        if (addUnit) {
            // Return 1 bay/cubicle to the transport's pool
            amount = 1;
        }
        switch (unitType) {
            // Be sure that when releasing bay space, the transport does not go over its
            // normal maximum
            case UnitType.MEK:
                setMekCapacity(Math.min((getCurrentMekCapacity() + amount), getMekCapacity()));
                break;
            case UnitType.AEROSPACE_FIGHTER:
            case UnitType.CONV_FIGHTER:
            case UnitType.AERO:
                // Use the assigned bay number to determine if we need to update ASF or Small
                // Craft capacity
                Bay aeroBay = getEntity().getBayById(bayNumber);
                if (aeroBay != null) {
                    if (BayType.getTypeForBay(aeroBay).equals(BayType.FIGHTER)) {
                        setASFCapacity(Math.min((getCurrentASFCapacity() + amount), getASFCapacity()));
                        break;
                    } else if (BayType.getTypeForBay(aeroBay).equals(BayType.SMALL_CRAFT)) {
                        setSmallCraftCapacity(Math.min((getCurrentSmallCraftCapacity() + amount),
                              getSmallCraftCapacity()));
                        break;
                    } else {
                        // This shouldn't happen
                        LOGGER.error("Fighter got assigned to a non-ASF, non-SC bay.");
                        break;
                    }
                }
                // This shouldn't happen either
                LOGGER.error("Fighter's bay number assignment produced a null bay");
                break;
            case UnitType.DROPSHIP:
                setDocks(Math.min((getCurrentDocks() + amount), getDocks()));
                break;
            case UnitType.SMALL_CRAFT:
                setSmallCraftCapacity(Math.min((getCurrentSmallCraftCapacity() + amount), getSmallCraftCapacity()));
                break;
            case UnitType.INFANTRY:
                // Infantry bay capacities are in tons, so consumption depends on platoon type
                setInfantryCapacity(Math.min((getCurrentInfantryCapacity() + (amount * unitWeight)),
                      getInfantryCapacity()));
                break;
            case UnitType.BATTLE_ARMOR:
                setBattleArmorCapacity(Math.min((getCurrentBattleArmorCapacity() + amount), getBattleArmorCapacity()));
                break;
            case UnitType.TANK:
            case UnitType.NAVAL:
            case UnitType.VTOL:
                // Use the assigned bay number to determine if we need to update ASF or Small
                // Craft capacity
                Bay tankBay = getEntity().getBayById(bayNumber);
                if (tankBay != null) {
                    if (BayType.getTypeForBay(tankBay).equals(BayType.VEHICLE_LIGHT)) {
                        setLightVehicleCapacity(Math.min((getCurrentLightVehicleCapacity() + amount),
                              getLightVehicleCapacity()));
                        break;
                    } else if (BayType.getTypeForBay(tankBay).equals(BayType.VEHICLE_HEAVY)) {
                        setHeavyVehicleCapacity(Math.min((getCurrentHeavyVehicleCapacity() + amount),
                              getHeavyVehicleCapacity()));
                        break;
                    } else if (BayType.getTypeForBay(tankBay).equals(BayType.VEHICLE_SH)) {
                        setSuperHeavyVehicleCapacity(Math.min((getCurrentSuperHeavyVehicleCapacity() + amount),
                              getSuperHeavyVehicleCapacity()));
                        break;
                    } else {
                        // This shouldn't happen
                        LOGGER.error("Vehicle got assigned to a non-light/heavy/super heavy vehicle bay.");
                        break;
                    }
                }
                // This shouldn't happen either
                LOGGER.error("Vehicle's bay number assignment produced a null bay");
                break;
        }
    }

    public int getDocks() {
        return getEntity().getDocks();
    }

    /**
     * Get only collars to which a DropShip has been assigned Capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public int getCurrentDocks() {
        return (int) floor(getShipTransportedUnitsSummary().getCurrentTransportCapacity(DOCKING_COLLAR));
    }

    /**
     * Used to assign a Drop-ship to a collar on a specific Jumpship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for a ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this, use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setDocks(int docks) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(DOCKING_COLLAR, docks);
    }

    public double getLightVehicleCapacity() {
        double bays = 0;
        for (Bay b : getEntity().getTransportBays()) {
            if (b instanceof LightVehicleBay) {
                bays += b.getCapacity();
            }
        }
        return bays;
    }

    /**
     * Get only bays to which a light tank has been assigned
     *
     * @return capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks a ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentLightVehicleCapacity() {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(LIGHT_VEHICLE_BAY);
    }

    /**
     * Used to assign a tank to a bay on a specific transport ship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for a ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setLightVehicleCapacity(double bays) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(LIGHT_VEHICLE_BAY, bays);
    }

    public double getHeavyVehicleCapacity() {
        double bays = 0;
        for (Bay b : getEntity().getTransportBays()) {
            if (b instanceof HeavyVehicleBay) {
                bays += b.getCapacity();
            }
        }
        return bays;
    }

    /**
     * Get only bays to which a heavy tank has been assigned
     *
     * @return capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks a ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentHeavyVehicleCapacity() {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(HEAVY_VEHICLE_BAY);
    }

    /**
     * Used to assign a tank to a bay on a specific transport ship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for a ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setHeavyVehicleCapacity(double bays) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(HEAVY_VEHICLE_BAY, bays);
    }

    public double getSuperHeavyVehicleCapacity() {
        double bays = 0;
        for (Bay b : getEntity().getTransportBays()) {
            if (b instanceof SuperHeavyVehicleBay) {
                bays += b.getCapacity();
            }
        }
        return bays;
    }

    /**
     * Get only bays to which a super heavy tank has been assigned
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks a ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentSuperHeavyVehicleCapacity() {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(SUPER_HEAVY_VEHICLE_BAY);
    }

    /**
     * Used to assign a tank to a bay on a specific transport ship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for a ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setSuperHeavyVehicleCapacity(double bays) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(SUPER_HEAVY_VEHICLE_BAY, bays);
    }

    public double getBattleArmorCapacity() {
        double bays = 0;
        for (Bay b : getEntity().getTransportBays()) {
            if (b instanceof BattleArmorBay) {
                bays += b.getCapacity();
            }
        }
        return bays;
    }

    /**
     * Get only bays to which a ba squad has been assigned
     *
     * @return capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks a ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentBattleArmorCapacity() {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(BATTLE_ARMOR_BAY);
    }

    /**
     * Used to assign a ba squad to a bay on a specific transport ship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for a ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setBattleArmorCapacity(double bays) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(BATTLE_ARMOR_BAY, bays);
    }

    public double getInfantryCapacity() {
        double bays = 0;
        for (Bay bay : getEntity().getTransportBays()) {
            if (bay instanceof InfantryBay) {
                bays += bay.getCapacity() / ((InfantryBay) bay).getPlatoonType().getWeight();
            }
        }
        return bays;
    }

    /**
     * Return the unused tonnage of any conventional infantry bays
     *
     * @return capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks a ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentInfantryCapacity() {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(INFANTRY_BAY);
    }

    /**
     * Used to assign an infantry unit to a bay on a specific transport ship in the TOE Tonnage consumed depends on the
     * platoon/squad weight
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setInfantryCapacity(double tonnage) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(INFANTRY_BAY, tonnage);
    }

    public double getASFCapacity() {
        double bays = 0;
        for (Bay b : getEntity().getTransportBays()) {
            if (b instanceof ASFBay) {
                bays += b.getCapacity();
            }
        }
        return bays;
    }

    /**
     * Get only bays to which a fighter has been assigned
     *
     * @return capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentASFCapacity() {
        return getCurrentShipTransportCapacity(ASF_BAY);
    }

    /**
     * Used to assign a fighter to a bay on a specific transport ship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setASFCapacity(double bays) {
        setCurrentShipTransportCapacity(ASF_BAY, bays);
    }

    public double getSmallCraftCapacity() {
        double bays = 0;
        for (Bay b : getEntity().getTransportBays()) {
            if (b instanceof SmallCraftBay) {
                bays += b.getCapacity();
            }
        }
        return bays;
    }

    /**
     * Get only bays to which a small craft has been assigned
     *
     * @return capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentSmallCraftCapacity() {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(SMALL_CRAFT_BAY);
    }

    /**
     * Used to assign a small craft to a bay on a specific transport ship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setSmallCraftCapacity(double bays) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(SMALL_CRAFT_BAY, bays);
    }

    public double getMekCapacity() {
        double bays = 0;
        for (Bay b : getEntity().getTransportBays()) {
            if (b instanceof MekBay) {
                bays += b.getCapacity();
            }
        }
        return bays;
    }

    /**
     * Get only bays to which a mek has been assigned
     *
     * @return capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentMekCapacity() {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(MEK_BAY);
    }

    /**
     * Used to assign a mek or LAM to a bay on a specific transport ship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setMekCapacity(double bays) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(MEK_BAY, bays);
    }

    public double getProtoMekCapacity() {
        double bays = 0;
        for (Bay b : getEntity().getTransportBays()) {
            if (b instanceof ProtoMekBay) {
                bays += b.getCapacity();
            }
        }
        return bays;
    }

    /**
     * Get only bays to which a protomek has been assigned
     *
     * @return capacity
     *
     * @see Unit#getCurrentTransportCapacity(CampaignTransportType, TransporterType)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only checks ship transport type, use
     *       getCurrentTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) to replicate this
     */
    @Deprecated(since = "0.50.04")
    public double getCurrentProtoMekCapacity() {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(PROTO_MEK_BAY);
    }

    /**
     * Used to assign a ProtoMek to a bay on a specific transport ship in the TOE
     *
     * @see Unit#initializeTransportSpace(CampaignTransportType)
     * @see Unit#setCurrentShipTransportCapacity(TransporterType, double)
     * @see CampaignTransportType#SHIP_TRANSPORT
     * @deprecated this only sets for ship transport type. Transport Capacities should not be manually updated with
     *       this, it should happen inside any loading flows. If you really need to replicate this use
     *       setCurrentShipTransportCapacity(CampaignTransportType.SHIP_TRANSPORT, appropriate bay class) - but you
     *       probably don't want to do that
     */
    @Deprecated(since = "0.50.04")
    public void setProtoCapacity(double bays) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(PROTO_MEK_BAY, bays);
    }

    /**
     * Bay loading utility used when assigning units to bay-equipped transport units For each passed-in unit, this will
     * find the first available, transport bay and set both the target bay and the UUID of the transport ship. Once in
     * the MM lobby, this data will be used to actually load the unit into a bay on the transport.
     *
     * @param transporterType type (Enum) of Transporter to transport the units in
     * @param units           Vector of units that we wish to load into this transport
     */
    public Set<Unit> loadShipTransport(TransporterType transporterType, Set<Unit> units) {
        Vector<Unit> unitsVector = new Vector<>(units);

        return getShipTransportedUnitsSummary().loadTransportShip(unitsVector, transporterType);
    }

    /**
     * Bay unloading utility used when removing units from bay-equipped transport units and/or moving them to a new
     * transport
     *
     * @param unit The unit that we wish to unload from this transport
     */
    public void unloadFromTransportShip(Unit unit) {
        getShipTransportedUnitsSummary().unloadFromTransportShip(unit);
    }

    // Transport Assignments

    /**
     * Returns the current capacity
     *
     * @param transporterType class of Transporter
     *
     * @return capacity
     */
    public double getCurrentShipTransportCapacity(TransporterType transporterType) {
        return getShipTransportedUnitsSummary().getCurrentTransportCapacity(transporterType);
    }

    /**
     * Gets a value indicating whether this unit is assigned to transport.
     *
     * @return true if this unit has a tacticalTransportAssignment that isn't null
     */
    public boolean hasTacticalTransportAssignment() {
        return (tacticalTransportAssignment != null);
    }

    /**
     * Gets the tactical transport assignment for this unit, or null if this unit is not being transported.
     *
     * @return transport assignment
     */
    public @Nullable ITransportAssignment getTacticalTransportAssignment() {
        return tacticalTransportAssignment;
    }

    /**
     * Sets the transport assignment for this unit.
     *
     * @param assignment The transport ship assignment, or null if this unit is not being transported.
     */
    public void setTacticalTransportAssignment(@Nullable ITransportAssignment assignment) {
        tacticalTransportAssignment = assignment;
    }

    /**
     * Returns the current capacity
     *
     * @param campaignTransportType type (enum) being checked
     * @param transporterType       class of Transporter
     *
     * @return remaining capacity
     *
     * @see CampaignTransportType
     */
    public double getCurrentTransportCapacity(CampaignTransportType campaignTransportType,
          TransporterType transporterType) {
        return getTransportedUnitsSummary(campaignTransportType).getCurrentTransportCapacity(transporterType);
    }

    /**
     * Set the transport capacity for the specified transporter type to a specific capacity
     *
     * @param transporterType type (Enum) of transporter we want to set the capacity
     * @param capacity        how much this transporter should be able to transport
     */
    public void setCurrentShipTransportCapacity(TransporterType transporterType, double capacity) {
        getShipTransportedUnitsSummary().setCurrentTransportCapacity(transporterType, capacity);
    }

    /**
     * For the provided campaign transport type (enum), return the transporters this unit
     *
     * @param campaignTransportType type (enum) of campaign transport
     *
     * @return set of Transporter types (class)
     */
    public Set<TransporterType> getTransportCapabilities(CampaignTransportType campaignTransportType) {
        return getTransportedUnitsSummary(campaignTransportType).getTransportCapabilities();
    }

    /**
     * Does this unit have any assigned tactical transported units?
     *
     * @return true if the unit is assigned tactical transports
     */
    public boolean hasTacticalTransportedUnits() {
        if (hasTransportedUnitsType(CampaignTransportType.TACTICAL_TRANSPORT)) {
            return getTacticalTransportedUnitsSummary().hasTransportedUnits();
        }
        return false;
    }

    /**
     * Bay unloading utility used when removing units from bay-equipped transport units and/or moving them to a new
     * transport
     *
     * @param transportedUnit The unit that we wish to unload from this transport
     */
    public void unloadTacticalTransport(Unit transportedUnit) {
        getTacticalTransportedUnitsSummary().unloadFromTransport(transportedUnit);
    }

    /**
     * Transporter loading utility used when assigning units to transport units For each passed-in unit, this will
     * assign the unit to the specified bay, or the type of Transporter if one isn't provided. Once in the MM lobby,
     * will be used to actually load the unit into a bay on the transport.
     *
     * @param transporterType type (Enum) of bay or Transporter
     * @param units           units being loaded
     *
     * @return the old transports of the units, or an empty set if none
     */
    public Set<Unit> loadTacticalTransport(TransporterType transporterType, Set<Unit> units) {
        return getTacticalTransportedUnitsSummary().loadTransport(units, null, transporterType);
    }

    /**
     * Trailer hitching utility used when assigning a trailer to a tractor. It's a bit different from normal loading so
     * it gets its own method. This should be called on the towing unit (or towing entity) - the unit that is
     * specifically pulling the transportedUnit. Do not pass in the tractor that is pulling the entire "train" unless
     * you want the transportedUnit specifically attached to the tractor.
     *
     * @param transportedUnit     trailer Unit that should be towed
     * @param transportedLocation specific hitch the trailer should be attached to
     * @param transporterType     type of transporter towing the trailer, should probably be a TANK_TRAILER_HITCH
     *
     * @return original towing unit (Unit) that was pulling the transportedUnit
     *
     * @see TransporterType#TANK_TRAILER_HITCH
     */
    public @Nullable Unit towTrailer(Unit transportedUnit, @Nullable Transporter transportedLocation,
          TransporterType transporterType) {
        return ((TowTransportedUnitsSummary) getTransportedUnitsSummary(CampaignTransportType.TOW_TRANSPORT)).towTrailer(
              transportedUnit,
              transportedLocation,
              transporterType);
    }

    /**
     * Bay unloading utility used when removing a bay-equipped Transport unit This removes all units assigned to the
     * transport from it
     */
    public void unloadTransport(CampaignTransportType campaignTransportType) {
        getTransportedUnitsSummary(campaignTransportType).clearTransportedUnits(campaign);
    }
    // End Transport Assignments

    public Money getBuyCost() {
        return calculateBuyCost();
    }

    /**
     * @return what the campaign pays to buy this unit: its {@link #getBuyCost()} times its Campaign Operations
     *       acquisition multiplier (see {@link AcquisitionPriceMultipliers}). The acquisition multiplier only applies
     *       when buying or selling (see {@link #getSalePrice()}), so it never touches the unit's value once owned
     *       (maintenance, contract pay, battle loss compensation).
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Money getPurchaseCost() {
        return calculateBuyCost().multipliedBy(getAcquisitionMultiplier());
    }

    /**
     * The sale side of {@link #getPurchaseCost()}: the same whole-unit acquisition multiplier applies, so a unit sells
     * at the same multiple of its value that it was bought at. Only actual sales use this; anything that values an
     * owned unit (maintenance, contract pay, collateral, salvage) uses {@link #getSellValue()}.
     *
     * @return what the campaign receives for selling this unit: its {@link #getSellValue()} times its Campaign
     *       Operations acquisition multiplier (see {@link AcquisitionPriceMultipliers})
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Money getSalePrice() {
        return getSellValue().multipliedBy(getAcquisitionMultiplier());
    }

    /**
     * @return this unit's Campaign Operations acquisition multiplier for the campaign's current faction and year; ×1
     *       for a unit without an entity
     */
    private double getAcquisitionMultiplier() {
        if (getEntity() == null) {
            return 1.0;
        }
        return AcquisitionPriceMultipliers.getUnitMultiplier(getCampaign().getCampaignOptions(),
              getCampaign().getPlayerForce().getFaction(), getCampaign().getGameYear(), getEntity());
    }

    /**
     * Kept apart from {@link #getBuyCost()} so {@link #getPurchaseCost()} stays correct for subclasses, such as
     * {@link UnitOrder}, whose buy cost is their purchase cost.
     *
     * @return the unit's value before any acquisition multiplier
     */
    private Money calculateBuyCost() {
        if (isUseAlternateUnitCost()) {
            return getAlternateUnitCost();
        }

        return getTraditionalBuyCost(getEntity(), getCampaign().getCampaignOptions());
    }

    /**
     * Estimates what {@link #getBuyCost()} will return for an entity that has not yet been made into a unit, such as
     * one rolled by the command generator. When the {@link CampaignOption#UNIT_COST_MODEL} values the entity by Battle
     * Value, it is valued by its base Battle Value, exactly as {@link #getAlternateUnitCost()} values a unit.
     *
     * @param unitEntity      the entity to price
     * @param campaignOptions the campaign options supplying the pricing rules and multipliers
     *
     * @return the entity's purchase value
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static Money estimateBuyCost(Entity unitEntity, CampaignOptions campaignOptions) {
        if (campaignOptions.get(CampaignOption.UNIT_COST_MODEL).isBattleValueCost(unitEntity)) {
            return calculateAlternateUnitCost(getBaseBattleValue(unitEntity),
                  getUnitPriceMultiplier(unitEntity, campaignOptions), getQuirkPriceMultiplier(unitEntity),
                  campaignOptions);
        }
        return getTraditionalBuyCost(unitEntity, campaignOptions);
    }

    /**
     * Estimates what {@link #getBuyCost()} will return for a unit from its {@link MekSummary} alone, without loading
     * it, so it is cheap enough to price every row of a unit list such as the Purchase Unit dialog. When the
     * {@link CampaignOption#UNIT_COST_MODEL} values the unit by Battle Value, the summary's Battle Value is used; the
     * summary does not carry quirks, so the Good Reputation price multiplier is left out (see
     * {@link #getQuirkPriceMultiplier}).
     *
     * @param summary         the unit to price
     * @param campaignOptions the campaign options supplying the pricing rules and multipliers
     *
     * @return the unit's estimated purchase value
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static Money estimateBuyCost(MekSummary summary, CampaignOptions campaignOptions) {
        double unitPriceMultiplier = getUnitPriceMultiplier(summary.isMixedTech(), summary.isClan(), campaignOptions);
        if (campaignOptions.get(CampaignOption.UNIT_COST_MODEL).isBattleValueCost(summary)) {
            return calculateAlternateUnitCost(summary.getBV(), unitPriceMultiplier, 1.0, campaignOptions);
        }

        return getConstructionCost(summary).multipliedBy(unitPriceMultiplier);
    }

    /**
     * Returns a unit's construction cost from its {@link MekSummary}, before any campaign price multipliers. Infantry,
     * battle armor included, is priced by its alternate (equipment-only) cost, as {@link #getTraditionalBuyCost} does,
     * because MekHQ infantry comes without trained soldiers.
     *
     * @param summary the unit to price
     *
     * @return the unit's construction cost
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static Money getConstructionCost(MekSummary summary) {
        int unitTypeCode = UnitType.determineUnitTypeCode(summary.getUnitType());
        boolean isInfantry = (unitTypeCode == UnitType.INFANTRY) || (unitTypeCode == UnitType.BATTLE_ARMOR);
        return Money.of(isInfantry ? summary.getAlternateCost() : summary.getCost());
    }

    /**
     * Estimates what {@link #getPurchaseCost()} will return for an entity that has not yet been made into a unit: its
     * {@link #estimateBuyCost(Entity, CampaignOptions)} times its acquisition multiplier.
     *
     * @param unitEntity      the entity to price
     * @param campaignOptions the campaign options supplying the pricing rules and multipliers
     * @param faction         the buying campaign's faction, or {@code null} to treat it as neither Clan nor ComStar
     * @param gameYear        the current year
     *
     * @return what the campaign would pay to buy the entity
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static Money estimatePurchaseCost(Entity unitEntity, CampaignOptions campaignOptions,
          @Nullable mekhq.campaign.universe.Faction faction, int gameYear) {
        return estimateBuyCost(unitEntity, campaignOptions).multipliedBy(
              AcquisitionPriceMultipliers.getUnitMultiplier(campaignOptions, faction, gameYear, unitEntity));
    }

    /**
     * Estimates what {@link #getPurchaseCost()} will return for a unit from its {@link MekSummary} alone: its
     * {@link #estimateBuyCost(MekSummary, CampaignOptions)} times its acquisition multiplier.
     *
     * @param summary         the unit to price
     * @param campaignOptions the campaign options supplying the pricing rules and multipliers
     * @param faction         the buying campaign's faction, or {@code null} to treat it as neither Clan nor ComStar
     * @param gameYear        the current year
     *
     * @return what the campaign would pay to buy the unit
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static Money estimatePurchaseCost(MekSummary summary, CampaignOptions campaignOptions,
          @Nullable mekhq.campaign.universe.Faction faction, int gameYear) {
        return estimateBuyCost(summary, campaignOptions).multipliedBy(
              AcquisitionPriceMultipliers.getUnitMultiplier(campaignOptions, faction, gameYear, summary));
    }

    /**
     * @param unitEntity      the entity to price
     * @param campaignOptions the campaign options supplying the unit price multipliers
     *
     * @return the entity's construction cost (alternate cost for conventional infantry) times the unit price
     *       multiplier for its tech base
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static Money getTraditionalBuyCost(Entity unitEntity, CampaignOptions campaignOptions) {
        Money cost = Money.of((unitEntity instanceof Infantry) ?
                                    unitEntity.getAlternateCost() :
                                    unitEntity.getCost(false));

        return cost.multipliedBy(getUnitPriceMultiplier(unitEntity, campaignOptions));
    }

    /**
     * @return the campaign's Inner Sphere, Clan, or mixed-tech unit price multiplier, matching this unit's tech base
     *
     * @author Illiani
     * @since 0.51.01
     */
    private double getUnitPriceMultiplier() {
        return getUnitPriceMultiplier(getEntity(), getCampaign().getCampaignOptions());
    }

    /**
     * @param unitEntity      the entity whose tech base picks the multiplier
     * @param campaignOptions the campaign options holding the multipliers
     *
     * @return the campaign's Inner Sphere, Clan, or mixed-tech unit price multiplier, matching the entity's tech base
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static double getUnitPriceMultiplier(Entity unitEntity, CampaignOptions campaignOptions) {
        return getUnitPriceMultiplier(unitEntity.isMixedTech(), unitEntity.isClan(), campaignOptions);
    }

    /**
     * @param isMixedTech     whether the unit is mixed tech, which takes priority over Clan
     * @param isClan          whether the unit is Clan tech
     * @param campaignOptions the campaign options holding the multipliers
     *
     * @return the campaign's Inner Sphere, Clan, or mixed-tech unit price multiplier for that tech base
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static double getUnitPriceMultiplier(boolean isMixedTech, boolean isClan,
          CampaignOptions campaignOptions) {
        if (isMixedTech) {
            return campaignOptions.get(CampaignOption.MIXED_TECH_UNIT_PRICE_MULTIPLIER);
        } else if (isClan) {
            return campaignOptions.get(CampaignOption.CLAN_UNIT_PRICE_MULTIPLIER);
        }
        return campaignOptions.get(CampaignOption.INNER_SPHERE_UNIT_PRICE_MULTIPLIER);
    }

    /**
     * @return {@code true} if the {@link CampaignOption#UNIT_COST_MODEL} values this unit by Battle Value
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean isUseAlternateUnitCost() {
        return getCampaign().getCampaignOptions().get(CampaignOption.UNIT_COST_MODEL).isBattleValueCost(getEntity());
    }

    /**
     * The design whose base Battle Value was last looked up. Unit value is read constantly (unit tables, finances), so
     * the base Battle Value is only looked up again when the design changes, such as after a refit.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private record DesignBattleValue(String designName, int battleValue) {}

    private transient DesignBattleValue cachedDesignBattleValue;

    /** Designs already reported as missing from the unit summaries, so each is only logged once. */
    private static final Set<String> DESIGNS_MISSING_SUMMARIES = ConcurrentHashMap.newKeySet();

    /**
     * @return the unit's base Battle Value (see {@link #getBaseBattleValue(Entity)})
     *
     * @author Illiani
     * @since 0.51.01
     */
    private int getUnitBattleValue() {
        Entity unitEntity = getEntity();
        String designName = unitEntity.getShortNameRaw();
        DesignBattleValue cached = cachedDesignBattleValue;
        if ((cached != null) && cached.designName().equals(designName)) {
            return cached.battleValue();
        }

        MekSummary summary = findDesignSummary(designName);
        if (summary == null) {
            // Not cached, so the base Battle Value is used as soon as the design's summary can be found
            return unitEntity.calculateBattleValue(true, true, true);
        }

        cachedDesignBattleValue = new DesignBattleValue(designName, summary.getBV());
        return summary.getBV();
    }

    /**
     * Gets an entity's base Battle Value: that of its design as loaded from file, so damage, lost armor, and destroyed
     * equipment do not lower it. Pilot skill and C3 are excluded. This is the same Battle Value the Purchase Unit
     * dialog and the unit market price units by.
     *
     * <p>If the design's summary is unavailable (see {@link #findDesignSummary(String)}), the entity's Battle Value is
     * calculated from its current state instead.</p>
     *
     * @param unitEntity the entity to value
     *
     * @return the entity's base Battle Value
     *
     * @author Illiani
     * @since 0.51.01
     */
    static int getBaseBattleValue(Entity unitEntity) {
        MekSummary summary = findDesignSummary(unitEntity.getShortNameRaw());
        return (summary == null) ? unitEntity.calculateBattleValue(true, true, true) : summary.getBV();
    }

    /**
     * Finds a design's summary without waiting for the {@link MekSummaryCache}: while the cache is loading (at startup,
     * or reloading after a refit or a MegaMekLab save), waiting would freeze the caller, which is often the UI.
     *
     * @param designName the design's raw short name
     *
     * @return the design's summary, or {@code null} if the cache is still loading or does not hold the design
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static @Nullable MekSummary findDesignSummary(String designName) {
        MekSummaryCache summaryCache = MekSummaryCache.getInstance();
        if (!summaryCache.isInitialized()) {
            return null;
        }

        MekSummary summary = summaryCache.getMek(designName);
        if ((summary == null) && DESIGNS_MISSING_SUMMARIES.add(designName)) {
            LOGGER.warn("No unit summary found for {}; valuing it by its current Battle Value instead of its base "
                              + "Battle Value.", designName);
        }
        return summary;
    }

    /**
     * Gets the unit's value under {@link CampaignOption#UNIT_COST_MODEL}: one support point per point of
     * Battle Value, converted to C-bills when support point conversion is enabled, then adjusted by the unit price
     * multiplier for the unit's tech base.
     *
     * <p>The unit's base Battle Value is used (see {@link #getBaseBattleValue(Entity)}), so damage, lost armor, and
     * destroyed equipment do not lower it. Pilot skill, C3 networks, and TAG are excluded, since they depend on the
     * crew and force rather than the unit itself.</p>
     *
     * <p>Quirks that affect a unit's traditional price, such as Good Reputation, affect this value too (see
     * {@link #getQuirkPriceMultiplier(Entity)}).</p>
     *
     * @return the unit's Battle Value-based value
     *
     * @author Illiani
     * @since 0.51.01
     */
    public Money getAlternateUnitCost() {
        return calculateAlternateUnitCost(getUnitBattleValue(), getUnitPriceMultiplier(),
              getQuirkPriceMultiplier(getEntity()), getCampaign().getCampaignOptions());
    }

    /**
     * Values a unit under {@link CampaignOption#UNIT_COST_MODEL} from its Battle Value (see
     * {@link #getAlternateUnitCost()}).
     *
     * @param battleValue          the unit's Battle Value, excluding pilot skill, C3, and TAG
     * @param unitPriceMultiplier  the unit price multiplier for the unit's tech base
     * @param quirkPriceMultiplier the price multiplier from the unit's quirks
     * @param campaignOptions      the campaign options supplying the support point conversion
     *
     * @return the unit's Battle Value-based value
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static Money calculateAlternateUnitCost(int battleValue, double unitPriceMultiplier,
          double quirkPriceMultiplier, CampaignOptions campaignOptions) {
        double valueInSupportPoints = battleValue * unitPriceMultiplier * quirkPriceMultiplier;
        if (!campaignOptions.get(CampaignOption.USE_CHAOS_SUPPORT_POINT_CONVERSION)) {
            return Money.of(valueInSupportPoints);
        }
        // Converted here rather than through ChaosCampaignUtilities, whose integer maths overflows for large vessels
        return Money.of(valueInSupportPoints * ChaosCampaignUtilities.SUPPORT_POINTS_TO_MONEY_CONVERSION);
    }

    /**
     * Gets the price multiplier from quirks that affect a unit's traditional price, for use with
     * {@link CampaignOption#UNIT_COST_MODEL}. Matches MegaMek's construction cost: Good Reputation 1 (×1.1) and
     * Good Reputation 2 (×1.25), which only affect 'Meks.
     *
     * @param unitEntity the unit's entity; may be {@code null}
     *
     * @return the quirk price multiplier, or 1.0 if no price quirks apply
     *
     * @author Illiani
     * @since 0.51.01
     */
    public static double getQuirkPriceMultiplier(@Nullable Entity unitEntity) {
        if (!(unitEntity instanceof Mek)) {
            return 1.0;
        }

        if (unitEntity.hasQuirk(OptionsConstants.QUIRK_POS_GOOD_REP_1)) {
            return GOOD_REPUTATION_1_PRICE_MULTIPLIER;
        } else if (unitEntity.hasQuirk(OptionsConstants.QUIRK_POS_GOOD_REP_2)) {
            return GOOD_REPUTATION_2_PRICE_MULTIPLIER;
        }
        return 1.0;
    }

    /**
     * Gets the unit's sell value under {@link CampaignOption#UNIT_COST_MODEL}: half its
     * {@link #getAlternateUnitCost()}, adjusted for the unit's quality (see {@link #getAlternateQualityMultiplier()}),
     * then reduced further by the obsolete quirk resale modifier as a traditionally priced unit would be.
     *
     * @return the unit's Battle Value-based sell value
     *
     * @author Illiani
     * @since 0.51.01
     */
    Money getAlternateSellValue() {
        Money sellValue = getAlternateUnitCost().multipliedBy(ALTERNATE_UNIT_COST_SELL_FRACTION)
                                .multipliedBy(getAlternateQualityMultiplier());
        double obsoleteMultiplier = getEntity().getObsoleteResaleModifier(getCampaign().getGameYear());
        if (obsoleteMultiplier < 1.0) {
            sellValue = sellValue.multipliedBy(obsoleteMultiplier);
        }
        return sellValue;
    }

    /**
     * Gets how much the unit's quality adjusts its sell value under {@link CampaignOption#UNIT_COST_MODEL}.
     * Battle Value takes no account of quality, so the Used Part Price Multipliers are applied relative to average
     * (quality D): a quality D unit sells for exactly half its value, while better and worse units sell for more and
     * less. With the default multipliers, quality A sells at x0.2 of that half and quality F at x1.8.
     *
     * @return the quality multiplier, or 1.0 if the quality D multiplier is not positive
     *
     * @author Illiani
     * @since 0.51.01
     */
    double getAlternateQualityMultiplier() {
        double[] usedPartPriceMultipliers = getCampaign().getCampaignOptions()
                                                  .get(CampaignOption.USED_PART_PRICE_MULTIPLIERS);
        double averageMultiplier = usedPartPriceMultipliers[QUALITY_D.toNumeric()];
        if (averageMultiplier <= 0) {
            return 1.0;
        }
        return usedPartPriceMultipliers[getQuality().toNumeric()] / averageMultiplier;
    }

    public void writeToXML(final PrintWriter pw, int indent) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "unit", "id", id, "type", getClass());
        pw.println(MHQXMLUtility.writeEntityToXmlString(entity, indent, getCampaign().getEntities()));
        for (Person driver : drivers) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "driverId", driver.getId());
        }
        if (hasMekCommandConsole() && consoleOperatorOnly) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "consoleOperatorOnly", true);
        }

        for (Person gunner : gunners) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "gunnerId", gunner.getId());
        }

        for (Person crew : vesselCrew) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "vesselCrewId", crew.getId());
        }

        if (navigator != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "navigatorId", navigator.getId());
        }

        if (techOfficer != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "techOfficerId", techOfficer.getId());
        }

        if (tech != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "techId", tech.getId());
        }

        // Blob crew
        if (!tempPersonnelRoleMap.isEmpty()) {
            pw.println(MHQXMLUtility.indentStr(indent++) + "<tempCrewMap>");
            for (Map.Entry<PersonnelRole, Integer> entry : tempPersonnelRoleMap.entrySet()) {
                pw.println(MHQXMLUtility.indentStr(indent++) + "<tempCrew>");
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "role", entry.getKey().name());
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "count", entry.getValue());
                pw.println(MHQXMLUtility.indentStr(--indent) + "</tempCrew>");
            }
            pw.println(MHQXMLUtility.indentStr(--indent) + "</tempCrewMap>");
        }
        trooperSlots.writeToXML(pw, indent);

        // If this entity is assigned to a transport ship, write that
        if (hasTransportShipAssignment()) {
            pw.println(MHQXMLUtility.indentStr(indent) +
                             "<transportShip id=\"" +
                             getTransportShipAssignment().getTransportShip().getId() +
                             "\" baynumber=\"" +
                             getTransportShipAssignment().getBayNumber() +
                             "\"/>");
        }

        for (Unit unit : getShipTransportedUnits()) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "transportedUnitId", unit.getId());
        }
        // START new transports
        // If this entity is assigned to a transport, write that
        if (hasTacticalTransportAssignment()) {
            String transportedLocation = "";
            if (getTacticalTransportAssignment().hasTransportedLocation()) {
                transportedLocation += " transportedLocation=\"" +
                                             getTacticalTransportAssignment().getTransportedLocation() +
                                             "\"";
            } else if (getTacticalTransportAssignment().hasTransporterType()) {
                transportedLocation += " transporterType=\"" +
                                             getTacticalTransportAssignment().getTransporterType() +
                                             "\"";
            }
            pw.println(MHQXMLUtility.indentStr(indent) +
                             "<transportAssignment id=\"" +
                             getTacticalTransportAssignment().getTransport().getId() +
                             "\"" +
                             transportedLocation +
                             "/>");
        }

        for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
            // Some transports were set up before this and use a different saving & loading
            // pattern. Let's ignore them.
            if (campaignTransportType.equals(SHIP_TRANSPORT)) {
                continue;
            }

            if (hasTransportAssignment(campaignTransportType)) {
                String transportedLocation = "";
                if (getTransportAssignment(campaignTransportType).hasTransportedLocation()) {
                    transportedLocation += " transportedLocation=\"" +
                                                 getTransportAssignment(campaignTransportType).getTransportedLocation() +
                                                 "\"";
                } else if (getTransportAssignment(campaignTransportType).hasTransporterType()) {
                    transportedLocation += " transporterType=\"" +
                                                 getTransportAssignment(campaignTransportType).getTransporterType() +
                                                 "\"";
                }
                pw.println(MHQXMLUtility.indentStr(indent) +
                                 "<transportAssignment id=\"" +
                                 getTransportAssignment(campaignTransportType).getTransport().getId() +
                                 "\"" +
                                 transportedLocation +
                                 " campaignTransportType=\"" +
                                 campaignTransportType +
                                 "\"/>");
            }

            for (Unit unit : getTransportedUnits(campaignTransportType)) {
                pw.println(MHQXMLUtility.indentStr(indent) +
                                 "<transportedUnit id=\"" +
                                 unit.getId() +
                                 "\" " +
                                 "campaignTransportType=\"" +
                                 campaignTransportType +
                                 "\"/>");

            }
        }

        // END new transports
        // Salvage status
        if (salvaged) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "salvaged", true);
        }

        if (carrier) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "carrier", true);
        }

        if (site != SITE_FACILITY_BASIC) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "site", site);
        }

        if (formationId != Formation.FORMATION_NONE) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "formationId", formationId);
        }

        if (scenarioId != Scenario.S_DEFAULT_ID) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "scenarioId", scenarioId);
        }

        if (daysToArrival > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "daysToArrival", daysToArrival);
            if (amountPaid.isPositive()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "amountPaid", amountPaid);
            }
        }

        if (daysSinceMaintenance > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "daysSinceMaintenance", daysSinceMaintenance);
        }

        if (daysActivelyMaintained > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "daysActivelyMaintained", daysActivelyMaintained);
        }

        if (asTechDaysMaintained > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "asTechDaysMaintained", asTechDaysMaintained);
        }

        MHQXMLUtility.writeSimpleXMLTag(pw, indent, "maintenanceMultiplier", maintenanceMultiplier);

        if (mothballTime > 0) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "mothballTime", mothballTime);
        }

        if (mothballed) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "mothballed", true);
        }

        if (pendingRefitModel != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "pendingRefitModel", pendingRefitModel);
        }

        if (!fluffName.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "fluffName", fluffName);
        }

        if (armorKitName != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "armorKitName", armorKitName);
        }

        if (designedInfantryKitName != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "designedInfantryKitName", designedInfantryKitName);
        }

        if (intendedArmorKitName != null) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "intendedArmorKitName", intendedArmorKitName);
        }

        if (!history.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "history", history);
        }

        if (!unitLog.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "unitLog");
            for (LogEntry entry : unitLog) {
                entry.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "unitLog");
        }

        if (!killLog.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "killLog");
            for (LogEntry entry : killLog) {
                entry.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "killLog");
        }

        if (!crewLog.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "crewLog");
            for (LogEntry entry : crewLog) {
                entry.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "crewLog");
        }

        if (!deploymentLog.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "deploymentLog");
            for (LogEntry entry : deploymentLog) {
                entry.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "deploymentLog");
        }

        if (!repairLog.isEmpty()) {
            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "repairLog");
            for (LogEntry entry : repairLog) {
                entry.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "repairLog");
        }

        if (refit != null) {
            refit.writeToXML(pw, indent);
        }

        for (PodSpace podSpaceWithJob : podSpace) {
            if (podSpaceWithJob.hasWorkInProgress()) {
                podSpaceWithJob.writeToXML(pw, indent);
            }
        }

        if ((lastMaintenanceReport != null) &&
                  !lastMaintenanceReport.isEmpty() &&
                  getCampaign().getCampaignOptions().get(CampaignOption.CHECK_MAINTENANCE)) {
            pw.println(MHQXMLUtility.indentStr(indent) +
                             "<lastMaintenanceReport><![CDATA[" +
                             lastMaintenanceReport +
                             "]]></lastMaintenanceReport>");

        }

        if (mothballInfo != null) {
            mothballInfo.writeToXML(pw, indent);
        }

        if (preferredBombLoadout != null) {
            preferredBombLoadout.writeToXML(pw, indent);
        }

        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "unit");
    }

    public static Unit generateInstanceFromXML(final Node wn, final Version version, final Campaign campaign) {
        Unit retVal = new Unit();
        NamedNodeMap attrs = wn.getAttributes();
        Node idNode = attrs.getNamedItem("id");

        retVal.id = UUID.fromString(idNode.getTextContent());

        // Temp storage for used bay capacities
        boolean needsBayInitialization = true;

        // Okay, now load Part-specific fields!
        NodeList nl = wn.getChildNodes();

        try {
            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);

                if (wn2.getNodeName().equalsIgnoreCase("site")) {
                    retVal.site = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("daysToArrival")) {
                    retVal.daysToArrival = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("amountPaid")) {
                    retVal.amountPaid = Money.fromXmlString(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("daysActivelyMaintained")) {
                    retVal.daysActivelyMaintained = Double.parseDouble(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("daysSinceMaintenance")) {
                    retVal.daysSinceMaintenance = Double.parseDouble(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("mothballTime")) {
                    retVal.mothballTime = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("asTechDaysMaintained")) {
                    retVal.asTechDaysMaintained = Double.parseDouble(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("maintenanceMultiplier")) {
                    if (retVal.isSelfCrewed()) { // <50.10 compatibility handler
                        retVal.maintenanceMultiplier = 1;
                    } else {
                        retVal.maintenanceMultiplier = Integer.parseInt(wn2.getTextContent());
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("driverId")) {
                    retVal.drivers.add(new UnitPersonRef(UUID.fromString(wn2.getTextContent())));
                } else if (wn2.getNodeName().equalsIgnoreCase("consoleOperatorOnly")) {
                    retVal.consoleOperatorOnly = Boolean.parseBoolean(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("gunnerId")) {
                    retVal.gunners.add(new UnitPersonRef(UUID.fromString(wn2.getTextContent())));
                } else if (wn2.getNodeName().equalsIgnoreCase("vesselCrewId")) {
                    retVal.vesselCrew.add(new UnitPersonRef(UUID.fromString(wn2.getTextContent())));
                } else if (wn2.getNodeName().equalsIgnoreCase("navigatorId")) {
                    if (!wn2.getTextContent().equals("null")) {
                        retVal.navigator = new UnitPersonRef(UUID.fromString(wn2.getTextContent()));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("techOfficerId")) {
                    if (!wn2.getTextContent().equals("null")) {
                        retVal.techOfficer = new UnitPersonRef(UUID.fromString(wn2.getTextContent()));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("techId")) {
                    if (!wn2.getTextContent().equals("null")) {
                        retVal.tech = new UnitPersonRef(UUID.fromString(wn2.getTextContent()));
                    }
                } else if (wn2.getNodeName().equalsIgnoreCase("tempSoldiers")) {
                    // Backward compatibility: read old format
                    retVal.setTempCrew(PersonnelRole.SOLDIER, Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("tempBattleArmor")) {
                    // Backward compatibility: read old format
                    retVal.setTempCrew(PersonnelRole.BATTLE_ARMOUR, Integer.parseInt(wn2.getTextContent()));
                } else if (wn2.getNodeName().equalsIgnoreCase("tempCrewMap")) {
                    // New format: read map structure
                    NodeList tempCrewNodes = wn2.getChildNodes();
                    for (int i = 0; i < tempCrewNodes.getLength(); i++) {
                        Node tempCrewNode = tempCrewNodes.item(i);
                        if (tempCrewNode.getNodeName().equalsIgnoreCase("tempCrew")) {
                            String roleStr = null;
                            int count = 0;

                            NodeList crewDataNodes = tempCrewNode.getChildNodes();
                            for (int j = 0; j < crewDataNodes.getLength(); j++) {
                                Node dataNode = crewDataNodes.item(j);
                                String dataNodeName = dataNode.getNodeName();

                                if (dataNodeName.equalsIgnoreCase("role")) {
                                    roleStr = dataNode.getTextContent().trim();
                                } else if (dataNodeName.equalsIgnoreCase("count")) {
                                    count = Integer.parseInt(dataNode.getTextContent().trim());
                                }
                            }

                            if (roleStr != null) {
                                try {
                                    PersonnelRole role = PersonnelRole.valueOf(roleStr);
                                    retVal.setTempCrew(role, count);
                                } catch (IllegalArgumentException e) {
                                    LOGGER.warn("Unknown PersonnelRole: {}", roleStr);
                                }
                            }
                        }
                    }
                } else if (TrooperSlots.isTrooperSlotsNode(wn2.getNodeName())) {
                    retVal.trooperSlots.readFromXML(wn2);
                } else if (wn2.getNodeName().equalsIgnoreCase("transportShip")) {
                    NamedNodeMap attributes = wn2.getAttributes();
                    UUID id = UUID.fromString(attributes.getNamedItem("id").getTextContent());
                    int bay = Integer.parseInt(attributes.getNamedItem("baynumber").getTextContent());
                    retVal.setTransportShipAssignment(new TransportShipAssignment(new UnitRef(id), bay));
                } else if (wn2.getNodeName().equalsIgnoreCase("transportedUnitId")) {
                    retVal.addShipTransportedUnit(new UnitRef(UUID.fromString(wn2.getTextContent())));
                } else if (wn2.getNodeName().equalsIgnoreCase("asfCapacity")) {
                    retVal.setASFCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("baCapacity")) {
                    retVal.setBattleArmorCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("dockCapacity")) {
                    retVal.setDocks(Integer.parseInt(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("hVeeCapacity")) {
                    retVal.setHeavyVehicleCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("infCapacity")) {
                    retVal.setInfantryCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("lVeeCapacity")) {
                    retVal.setLightVehicleCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("mekCapacity")) {
                    retVal.setMekCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("protoCapacity")) {
                    retVal.setProtoCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("scCapacity")) {
                    retVal.setSmallCraftCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("shVeeCapacity")) {
                    retVal.setSuperHeavyVehicleCapacity(Double.parseDouble(wn2.getTextContent()));
                    needsBayInitialization = false;
                } else if (wn2.getNodeName().equalsIgnoreCase("transportAssignment")) {
                    parseTransportAssignmentNode(wn2, retVal);
                } else if (wn2.getNodeName().equalsIgnoreCase("transportedUnit")) {
                    parseTransportedUnitNode(wn2, retVal);
                } else if (wn2.getNodeName().equalsIgnoreCase("formationId") ||
                                 wn2.getNodeName().equalsIgnoreCase("forceId")) {
                    retVal.formationId = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("scenarioId")) {
                    retVal.scenarioId = Integer.parseInt(wn2.getTextContent());
                } else if (wn2.getNodeName().equalsIgnoreCase("salvaged")) {
                    retVal.salvaged = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("mothballed")) {
                    retVal.mothballed = wn2.getTextContent().equalsIgnoreCase("true");
                } else if (wn2.getNodeName().equalsIgnoreCase("pendingRefitModel")) {
                    retVal.pendingRefitModel = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("entity")) {
                    retVal.entity = MHQXMLUtility.parseSingleEntityMul((Element) wn2, campaign);
                } else if (wn2.getNodeName().equalsIgnoreCase("refit")) {
                    retVal.refit = Refit.generateInstanceFromXML(wn2, version, campaign, retVal);
                } else if (wn2.getNodeName().equalsIgnoreCase("history")) {
                    retVal.history = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("unitLog")) {
                    loadLogEntriesFromXML(wn2, retVal.unitLog, "unitLog");
                } else if (wn2.getNodeName().equalsIgnoreCase("killLog")) {
                    loadLogEntriesFromXML(wn2, retVal.killLog, "killLog");
                } else if (wn2.getNodeName().equalsIgnoreCase("crewLog")) {
                    loadLogEntriesFromXML(wn2, retVal.crewLog, "crewLog");
                } else if (wn2.getNodeName().equalsIgnoreCase("deploymentLog")) {
                    loadLogEntriesFromXML(wn2, retVal.deploymentLog, "deploymentLog");
                } else if (wn2.getNodeName().equalsIgnoreCase("repairLog")) {
                    loadLogEntriesFromXML(wn2, retVal.repairLog, "repairLog");
                } else if (wn2.getNodeName().equalsIgnoreCase("carrier")) {
                    retVal.carrier = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (wn2.getNodeName().equalsIgnoreCase("fluffName")) {
                    retVal.fluffName = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("armorKitName")) {
                    retVal.armorKitName = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("designedInfantryKitName")) {
                    retVal.designedInfantryKitName = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("intendedArmorKitName")) {
                    retVal.intendedArmorKitName = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("lastMaintenanceReport")) {
                    retVal.lastMaintenanceReport = wn2.getTextContent();
                } else if (wn2.getNodeName().equalsIgnoreCase("mothballInfo")) {
                    retVal.mothballInfo = MothballInfo.generateInstanceFromXML(wn2, version);
                } else if (PreferredBombLoadout.isXMLTag(wn2)) {
                    retVal.preferredBombLoadout = PreferredBombLoadout.generateInstanceFromXML(wn2);
                } else if (wn2.getNodeName().equalsIgnoreCase("podSpace")) {
                    PodSpace savedJob = PodSpace.generateInstanceFromXML(wn2, retVal);
                    if (savedJob != null) {
                        retVal.savedPodJobs.add(savedJob);
                    }
                }
                // Set up bay space values after we've loaded everything from the unit record
                // Used for older campaign
                if (retVal.entity != null && retVal.getEntity().isLargeCraft() && needsBayInitialization) {
                    retVal.initializeShipTransportSpace();
                }
            }
        } catch (Exception ex) {
            LOGGER.error("Could not parse unit {}", idNode.getTextContent().trim(), ex);
            return null;
        }

        if (retVal.id == null) {
            LOGGER.warn("ID not pre-defined; generating unit's ID.");
            retVal.id = UUID.randomUUID();
        }

        // Protection for old broken campaign files
        // Also for entities that do not have an external ID to match the UUID
        if (retVal.entity.getExternalIdAsString().equals("-1") ||
                  !(retVal.entity.getExternalIdAsString().equals(retVal.id.toString()))) {
            retVal.entity.setExternalIdAsString(retVal.id.toString());
        }

        return retVal;
    }

    // Attribute names on the <transportAssignment> and <transportedUnit> save-file nodes. The id is
    // the transport's UUID on an assignment node and the transported unit's UUID on a transported
    // node; the other three only ever appear on an assignment node.
    private static final String TRANSPORT_ATTRIBUTE_ID = "id";
    private static final String TRANSPORT_ATTRIBUTE_TYPE = "campaignTransportType";
    private static final String TRANSPORT_ATTRIBUTE_LOCATION = "transportedLocation";
    private static final String TRANSPORT_ATTRIBUTE_TRANSPORTER_TYPE = "transporterType";

    /**
     * Parses a {@code <transportAssignment>} save-file node onto the given unit. Entries carry a
     * {@code campaignTransportType} attribute; entries without one predate that attribute and only ever meant a
     * tactical transport, so they load as TACTICAL. Package-visible so the routing is unit-testable without loading a
     * full entity.
     */
    static void parseTransportAssignmentNode(Node transportNode, Unit retVal) {
        NamedNodeMap attributes = transportNode.getAttributes();
        CampaignTransportType campaignTransportType;
        if (attributes.getNamedItem(TRANSPORT_ATTRIBUTE_TYPE) != null) {
            campaignTransportType = CampaignTransportType.valueOf(attributes.getNamedItem(
                  TRANSPORT_ATTRIBUTE_TYPE).getTextContent());
        } else {
            // Tactical transports were added before the campaignTransportType attribute
            // was. Assume it's a tactical transport.
            campaignTransportType = CampaignTransportType.TACTICAL_TRANSPORT;
        }
        UUID id = UUID.fromString(attributes.getNamedItem(TRANSPORT_ATTRIBUTE_ID).getTextContent());

        if (attributes.getNamedItem(TRANSPORT_ATTRIBUTE_LOCATION) != null) {
            // A hash that does not parse, or does not match any of the transport's bays, leaves the
            // assignment without a location - the same state as an entry that never carried one.
            int transportedLocationHash = MathUtility.parseInt(attributes.getNamedItem(TRANSPORT_ATTRIBUTE_LOCATION)
                                                                     .getTextContent(), 0);
            retVal.setTransportAssignment(campaignTransportType,
                  new TransportAssignment(new UnitRef(id), transportedLocationHash));
        } else if (attributes.getNamedItem(TRANSPORT_ATTRIBUTE_TRANSPORTER_TYPE) != null) {
            try {
                TransporterType transporterType = TransporterType.valueOf((attributes.getNamedItem(
                      TRANSPORT_ATTRIBUTE_TRANSPORTER_TYPE).getTextContent()));
                retVal.setTransportAssignment(campaignTransportType,
                      new TransportAssignment(new UnitRef(id), transporterType));
            } catch (IllegalArgumentException e) {
                LOGGER.error(e, "Could not find transporter type.");
                retVal.setTransportAssignment(campaignTransportType,
                      new TransportAssignment(new UnitRef(id)));
            }
        } else {
            retVal.setTransportAssignment(campaignTransportType, new TransportAssignment(new UnitRef(id)));
        }
    }

    /**
     * Parses a {@code <transportedUnit>} save-file node onto the given unit, routing it to the summary matching its
     * {@code campaignTransportType} attribute. Package-visible so the routing is unit-testable without loading a full
     * entity.
     */
    static void parseTransportedUnitNode(Node transportedNode, Unit retVal) {
        NamedNodeMap attributes = transportedNode.getAttributes();
        CampaignTransportType campaignTransportType = CampaignTransportType.valueOf(attributes.getNamedItem(
              TRANSPORT_ATTRIBUTE_TYPE).getTextContent());
        retVal.addTransportedUnit(campaignTransportType,
              new UnitRef(UUID.fromString(attributes.getNamedItem(TRANSPORT_ATTRIBUTE_ID).getTextContent())));
    }

    /**
     * @return an HTML-coded list that says what quirks are enabled for this unit, or null if no quirks are enabled.
     */
    public @Nullable String getQuirksListHTML() {
        List<IOption> quirks = getQuirks();
        if (quirks.isEmpty()) {
            return null;
        }

        StringBuilder quirkString = new StringBuilder("<html>");
        quirkString.append(quirks.getFirst().getDisplayableNameWithValue());
        for (int i = 1; i < quirks.size(); i++) {
            quirkString.append("<br/>");
            quirkString.append(quirks.get(i).getDisplayableNameWithValue());
        }
        quirkString.append("</html>");
        return quirkString.toString();
    }

    public List<IOption> getQuirks() {
        Game game = entity.getGame();
        if (game != null && game.getOptions().booleanOption(OptionsConstants.ADVANCED_STRATOPS_QUIRKS)) {
            return entity.getQuirks().activeQuirks();
        } else {
            // Not using quirks at all.
            return List.of();
        }
    }

    /**
     * The weekly maintenance cycle combined with a user defined maintenance cycle length is confusing and difficult to
     * manage so lets just make maintenance costs relative to the length of the maintenance cycle that the user defined
     */
    public Money getMaintenanceCost() {
        return getWeeklyMaintenanceCost().multipliedBy(getCampaign().getCampaignOptions().get(CampaignOption.MAINTENANCE_CYCLE_DAYS))
                     .dividedBy(7.0);
    }

    public Money getWeeklyMaintenanceCost() {
        Entity en = getEntity();
        Money mCost = Money.zero();
        Money value;

        // we will assume sale value for now, but make this customizable
        if (getCampaign().getCampaignOptions().get(CampaignOption.EQUIPMENT_CONTRACT_SALE_VALUE)) {
            value = getSellValue();
        } else {
            value = getBuyCost();
        }

        if (getCampaign().getCampaignOptions().get(CampaignOption.USE_PERCENTAGE_MAINTENANCE)) {
            if (en instanceof Mek) {
                mCost = value.multipliedBy(0.02);
            } else if (en instanceof Warship) {
                mCost = value.multipliedBy(0.07);
            } else if (en instanceof Jumpship) {
                mCost = value.multipliedBy(0.06);
            } else if (en instanceof Dropship) {
                mCost = value.multipliedBy(0.05);
            } else if (en instanceof ConvFighter) {
                mCost = value.multipliedBy(0.03);
            } else if (en instanceof Aero) {
                mCost = value.multipliedBy(0.04);
            } else if (en instanceof VTOL) {
                mCost = value.multipliedBy(0.02);
            } else if (en instanceof Tank) {
                mCost = value.multipliedBy(0.015);
            } else if (en instanceof BattleArmor) {
                mCost = value.multipliedBy(0.03);
            } else if (en instanceof Infantry) {
                mCost = value.multipliedBy(0.005);
            }
            // Mothballed Units cost only 10% to maintain
            if (isMothballed()) {
                mCost = mCost.multipliedBy(0.1);
            }
        } else {
            if (en instanceof Mek) {
                if (en.isOmni()) {
                    return Money.of(100.0);
                } else {
                    return Money.of(75.0);
                }
            } else if (en instanceof Warship) {
                return Money.of(5000.0);
            } else if (en instanceof Jumpship) {
                return Money.of(800.0);
            } else if (en instanceof Dropship) {
                return Money.of(500.0);
            } else if (en instanceof ConvFighter) {
                return Money.of(50.0);
            } else if (en instanceof Aero) {
                if (en.isOmni()) {
                    return Money.of(125.0);
                } else {
                    return Money.of(65.0);
                }
            } else if (en instanceof VTOL) {
                return Money.of(65.0);
            } else if (en instanceof Tank) {
                return Money.of(25.0);
            } else if (en instanceof BattleArmor) {
                return Money.of(((BattleArmor) en).getSquadSize() * 50.0);
            } else if (en instanceof Infantry) {
                return Money.of(((Infantry) en).getSquadCount() * 10.0);
            }
        }
        return mCost.dividedBy(52.0);
    }

    public void addPart(Part part) {
        part.setUnit(this);
        parts.add(part);
    }

    /**
     * This will check a unit for certain parts and if they are missing, it will create a new version and update its
     * condition. checking for existing parts makes this a more complicated method, but it also ensures that you can
     * call this at any time, and you won't overwrite existing parts
     */
    public void initializeParts(boolean addParts) {
        int engineRating = 0;
        int builtInHeatSinks = 0;
        if (!(entity instanceof FighterSquadron) && (null != entity.getEngine())) {
            engineRating = (int) Math.floor(entity.getEngine().getRating(entity));
            if (entity.getEngine().isFusion()) {
                // 10 weight-free heats inks for fusion engines.
                // Used for fighters to prevent adding extra parts
                builtInHeatSinks = 10;
            }
        }

        ArrayList<Part> partsToAdd = new ArrayList<>();
        ArrayList<Part> partsToRemove = new ArrayList<>();
        ArrayList<Part> bombBinsToRemove = new ArrayList<>();

        Part gyro = null;
        Part engine = null;
        Part lifeSupport = null;
        Part sensor = null;
        Part cockpit = null;
        Part rightHand = null;
        Part rightLowerArm = null;
        Part rightUpperArm = null;
        Part leftHand = null;
        Part leftLowerArm = null;
        Part leftUpperArm = null;
        Part rightFoot = null;
        Part rightLowerLeg = null;
        Part rightUpperLeg = null;
        Part leftFoot = null;
        Part leftLowerLeg = null;
        Part leftUpperLeg = null;
        Part centerFoot = null;
        Part centerLowerLeg = null;
        Part centerUpperLeg = null;
        Part rightFrontFoot = null;
        Part rightLowerFrontLeg = null;
        Part rightUpperFrontLeg = null;
        Part leftFrontFoot = null;
        Part leftLowerFrontLeg = null;
        Part leftUpperFrontLeg = null;
        Part qvGear = null;
        Part structuralIntegrity = null;
        Part[] locations = new Part[entity.locations()];
        Part[] armor = new Part[entity.locations()];
        Part[] armorRear = new Part[entity.locations()];
        Part[] stabilisers = new Part[entity.locations()];
        Hashtable<Integer, Part> equipParts = new Hashtable<>();
        Hashtable<Integer, Part> ammoParts = new Hashtable<>();
        Hashtable<Integer, Part> heatSinks = new Hashtable<>();
        Hashtable<Integer, Part> jumpJets = new Hashtable<>();
        Hashtable<Integer, Part[]> baEquipParts = new Hashtable<>();
        Part motiveSystem = null;
        Part avionics = null;
        Part fcs = null;
        Part cic = null;
        Part chargingSystem = null;
        Part driveCoil = null;
        Part driveController = null;
        Part fieldInitiator = null;
        Part heliumTank = null;
        Part lfBattery = null;
        Part landingGear = null;
        Part turretLock = null;
        ArrayList<Part> aeroHeatSinks = new ArrayList<>();
        int podAeroHeatSinks = 0;
        Part motiveType = null;
        Part primaryW = null;
        Part secondaryW = null;
        Part disposableWeaponPart = null;
        Part infantryArmor = null;
        Part dropCollar = null;
        Part kfBoom = null;
        Part protoLeftArmActuator = null;
        Part protoRightArmActuator = null;
        Part protoLegsActuator = null;
        ArrayList<Part> protoJumpJets = new ArrayList<>();
        Part aeroThrustersLeft = null;
        Part aeroThrustersRight = null;
        Part coolingSystem = null;
        Map<Integer, Part> bays = new HashMap<>();
        Map<Integer, List<Part>> bayPartsToAdd = new HashMap<>();
        Map<Integer, Part> jumpCollars = new HashMap<>();
        Map<Integer, Part> gravDecks = new HashMap<>();

        for (Part part : parts) {
            if (part instanceof MekGyro || part instanceof MissingMekGyro) {
                if (isBuiltWithoutGyro()) {
                    // Older versions gave a Mek with no gyro a gyro part, which a refit then tried to buy
                    partsToRemove.add(part);
                } else {
                    gyro = part;
                }
            } else if (part instanceof EnginePart || part instanceof MissingEnginePart) {
                // reverse compatibility check, spaceships get different engines
                if (!(entity instanceof SmallCraft || entity instanceof Jumpship)) {
                    engine = part;
                }
            } else if (part instanceof SpacecraftEngine ||
                             part instanceof MissingSpacecraftEngine ||
                             part instanceof SVEnginePart ||
                             part instanceof MissingSVEngine) {
                engine = part;
            } else if (part instanceof MekLifeSupport || part instanceof MissingMekLifeSupport) {
                lifeSupport = part;
            } else if (part instanceof AeroLifeSupport || part instanceof MissingAeroLifeSupport) {
                lifeSupport = part;
            } else if (part instanceof MekSensor || part instanceof MissingMekSensor) {
                sensor = part;
            } else if (part instanceof ProtoMekSensor || part instanceof MissingProtoMekSensor) {
                sensor = part;
            } else if (part instanceof MekCockpit || part instanceof MissingMekCockpit) {
                cockpit = part;
            } else if (part instanceof VeeSensor || part instanceof MissingVeeSensor) {
                sensor = part;
            } else if (part instanceof InfantryMotiveType) {
                motiveType = part;
            } else if (part instanceof InfantryArmorPart) {
                infantryArmor = part;
            } else if (part instanceof InfantryDisposableWeaponPart) {
                disposableWeaponPart = part;
            } else if (part instanceof InfantryWeaponPart) {
                if (((InfantryWeaponPart) part).isPrimary()) {
                    primaryW = part;
                } else {
                    secondaryW = part;
                }
            } else if (part instanceof StructuralIntegrity) {
                structuralIntegrity = part;
            } else if (part instanceof MekLocation) {
                if (((MekLocation) part).getLoc() < locations.length) {
                    locations[((MekLocation) part).getLoc()] = part;
                } else {
                    partsToRemove.add(part);
                }
            } else if (part instanceof TankLocation) {
                if (((TankLocation) part).getLoc() < locations.length) {
                    locations[((TankLocation) part).getLoc()] = part;
                } else {
                    partsToRemove.add(part);
                }
            } else if (part instanceof MissingRotor) {
                locations[VTOL.LOC_ROTOR] = part;
            } else if ((part instanceof MissingTurret missingTurret)
                             && (missingTurret.getTurretLocation() < locations.length)) {
                locations[missingTurret.getTurretLocation()] = part;
            } else if (part instanceof ProtoMekLocation) {
                if (((ProtoMekLocation) part).getLoc() < locations.length) {
                    locations[((ProtoMekLocation) part).getLoc()] = part;
                } else {
                    partsToRemove.add(part);
                }
            } else if (part instanceof MissingMekLocation || part instanceof MissingProtoMekLocation) {
                if (part.getLocation() < locations.length) {
                    locations[part.getLocation()] = part;
                } else {
                    partsToRemove.add(part);
                }
            } else if (part instanceof BattleArmorSuit) {
                if ((entity instanceof BattleArmor) && ((BattleArmorSuit) part).getTrooper() < locations.length) {
                    locations[((BattleArmorSuit) part).getTrooper()] = part;
                } else {
                    partsToRemove.add(part);
                }
            } else if (part instanceof MissingBattleArmorSuit) {
                if ((entity instanceof BattleArmor) &&
                          ((MissingBattleArmorSuit) part).getTrooper() < locations.length) {
                    locations[((MissingBattleArmorSuit) part).getTrooper()] = part;
                } else {
                    partsToRemove.add(part);
                }
            } else if (part instanceof Armor) {
                if (part.getLocation() < armor.length) {
                    if (isWrongSupportVehicleArmor(part)) {
                        // Rebuilt below as the armor the location carries
                        partsToRemove.add(part);
                    } else if (((Armor) part).isRearMounted()) {
                        armorRear[part.getLocation()] = part;
                    } else {
                        armor[part.getLocation()] = part;
                    }
                } else {
                    partsToRemove.add(part);
                }
            } else if ((part instanceof VeeStabilizer || part instanceof MissingVeeStabilizer)) {
                if (part.getLocation() < stabilisers.length) {
                    stabilisers[part.getLocation()] = part;
                } else {
                    partsToRemove.add(part);
                }
            } else if (part instanceof AmmoBin) {
                if (((AmmoBin) part).getType() instanceof BombType) {
                    bombBinsToRemove.add(part);
                } else {
                    ammoParts.put(((AmmoBin) part).getEquipmentNum(), part);
                }
            } else if (part instanceof MissingAmmoBin) {
                if (((MissingAmmoBin) part).getType() instanceof BombType) {
                    bombBinsToRemove.add(part);
                } else {
                    ammoParts.put(((MissingAmmoBin) part).getEquipmentNum(), part);
                }
            } else if (part instanceof HeatSink) {
                heatSinks.put(((HeatSink) part).getEquipmentNum(), part);
            } else if (part instanceof MissingHeatSink) {
                heatSinks.put(((MissingHeatSink) part).getEquipmentNum(), part);
            } else if (part instanceof JumpJet) {
                jumpJets.put(((JumpJet) part).getEquipmentNum(), part);
            } else if (part instanceof MissingJumpJet) {
                jumpJets.put(((MissingJumpJet) part).getEquipmentNum(), part);
            } else if (part instanceof BattleArmorEquipmentPart) {
                int trooperIndex = ((BattleArmorEquipmentPart) part).getTrooper() - BattleArmor.LOC_TROOPER_1;
                if (!(entity instanceof BattleArmor) || (trooperIndex < 0) ||
                          (trooperIndex >= ((BattleArmor) entity).getSquadSize())) {
                    // A detached BA equipment part reports a trooper of -1, which would index the squad array
                    // out of bounds. Drop it rather than crashing the load.
                    partsToRemove.add(part);
                } else {
                    Part[] parts = baEquipParts.get(((BattleArmorEquipmentPart) part).getEquipmentNum());
                    if (null == parts) {
                        parts = new Part[((BattleArmor) entity).getSquadSize()];
                    }
                    parts[trooperIndex] = part;
                    baEquipParts.put(((BattleArmorEquipmentPart) part).getEquipmentNum(), parts);
                }
            } else if (part instanceof MissingBattleArmorEquipmentPart) {
                int trooperIndex = ((MissingBattleArmorEquipmentPart) part).getTrooper() - BattleArmor.LOC_TROOPER_1;
                if (!(entity instanceof BattleArmor) || (trooperIndex < 0) ||
                          (trooperIndex >= ((BattleArmor) entity).getSquadSize())) {
                    // A detached BA equipment part reports a trooper of -1, which would index the squad array
                    // out of bounds. Drop it rather than crashing the load.
                    partsToRemove.add(part);
                } else {
                    Part[] parts = baEquipParts.get(((MissingBattleArmorEquipmentPart) part).getEquipmentNum());
                    if (null == parts) {
                        parts = new Part[((BattleArmor) entity).getSquadSize()];
                    }
                    parts[trooperIndex] = part;
                    baEquipParts.put(((MissingBattleArmorEquipmentPart) part).getEquipmentNum(), parts);
                }
            } else if (part instanceof EquipmentPart) {
                equipParts.put(((EquipmentPart) part).getEquipmentNum(), part);
            } else if (part instanceof MissingEquipmentPart) {
                equipParts.put(((MissingEquipmentPart) part).getEquipmentNum(), part);
            } else if (part instanceof MekActuator || part instanceof MissingMekActuator) {
                int type;
                if (part instanceof MekActuator) {
                    type = ((MekActuator) part).getType();
                } else {
                    type = ((MissingMekActuator) part).getType();
                }
                int loc = part.getLocation();
                if (type == Mek.ACTUATOR_UPPER_ARM) {
                    if (loc == Mek.LOC_RIGHT_ARM) {
                        rightUpperArm = part;
                    } else {
                        leftUpperArm = part;
                    }
                } else if (type == Mek.ACTUATOR_LOWER_ARM) {
                    if (loc == Mek.LOC_RIGHT_ARM) {
                        rightLowerArm = part;
                    } else {
                        leftLowerArm = part;
                    }
                } else if (type == Mek.ACTUATOR_HAND) {
                    if (loc == Mek.LOC_RIGHT_ARM) {
                        rightHand = part;
                    } else {
                        leftHand = part;
                    }
                } else if (type == Mek.ACTUATOR_UPPER_LEG) {
                    if (loc == Mek.LOC_LEFT_ARM) {
                        leftUpperFrontLeg = part;
                    } else if (loc == Mek.LOC_RIGHT_ARM) {
                        rightUpperFrontLeg = part;
                    } else if (loc == Mek.LOC_RIGHT_LEG) {
                        rightUpperLeg = part;
                    } else if (loc == Mek.LOC_LEFT_LEG) {
                        leftUpperLeg = part;
                    } else if (loc == Mek.LOC_CENTER_LEG) {
                        centerUpperLeg = part;
                    } else {
                        LOGGER.error("Unknown location of {} for a Upper Leg Actuator.", loc);
                    }
                } else if (type == Mek.ACTUATOR_LOWER_LEG) {
                    if (loc == Mek.LOC_LEFT_ARM) {
                        leftLowerFrontLeg = part;
                    } else if (loc == Mek.LOC_RIGHT_ARM) {
                        rightLowerFrontLeg = part;
                    } else if (loc == Mek.LOC_RIGHT_LEG) {
                        rightLowerLeg = part;
                    } else if (loc == Mek.LOC_LEFT_LEG) {
                        leftLowerLeg = part;
                    } else if (loc == Mek.LOC_CENTER_LEG) {
                        centerLowerLeg = part;
                    } else {
                        LOGGER.error("Unknown location of {} for a Lower Leg Actuator.", loc);
                    }
                } else if (type == Mek.ACTUATOR_FOOT) {
                    if (loc == Mek.LOC_LEFT_ARM) {
                        leftFrontFoot = part;
                    } else if (loc == Mek.LOC_RIGHT_ARM) {
                        rightFrontFoot = part;
                    } else if (loc == Mek.LOC_RIGHT_LEG) {
                        rightFoot = part;
                    } else if (loc == Mek.LOC_LEFT_LEG) {
                        leftFoot = part;
                    } else if (loc == Mek.LOC_CENTER_LEG) {
                        centerFoot = part;
                    } else {
                        LOGGER.error("Unknown location of {} for a Foot Actuator.", loc);
                    }
                }
            } else if (part instanceof QuadVeeGear || part instanceof MissingQuadVeeGear) {
                qvGear = part;
            } else if (part instanceof Avionics || part instanceof MissingAvionics) {
                avionics = part;
                // Don't initialize FCS for JS/WS/SS, use CIC for these instead
            } else if (part instanceof FireControlSystem || part instanceof MissingFireControlSystem) {
                fcs = part;
                // for reverse compatibility, calculate costs
                if (part instanceof FireControlSystem) {
                    ((FireControlSystem) fcs).calculateCost();
                }
                // If a JS/WS/SS already has an FCS, remove it
                if (entity instanceof Jumpship) {
                    partsToRemove.add(part);
                }
                // Don't initialize CIC for any ASF/SC/DS, use FCS for these instead
            } else if ((part instanceof CombatInformationCenter || part instanceof MissingCIC) &&
                             (entity instanceof Jumpship)) {
                cic = part;
                // for reverse compatibility, calculate costs
                if (part instanceof CombatInformationCenter) {
                    ((CombatInformationCenter) cic).calculateCost();
                }
                // Only JumpShips and WarShips have these
            } else if ((part instanceof LFBattery || part instanceof MissingLFBattery) &&
                             ((entity instanceof Jumpship) &&
                                    !(entity instanceof SpaceStation) &&
                                    ((Jumpship) entity).hasLF())) {
                lfBattery = part;
            } else if ((part instanceof KFHeliumTank || part instanceof MissingKFHeliumTank) &&
                             ((entity instanceof Jumpship) && !(entity instanceof SpaceStation))) {
                heliumTank = part;
            } else if ((part instanceof KFChargingSystem || part instanceof MissingKFChargingSystem) &&
                             ((entity instanceof Jumpship) && !(entity instanceof SpaceStation))) {
                chargingSystem = part;
            } else if ((part instanceof KFFieldInitiator || part instanceof MissingKFFieldInitiator) &&
                             ((entity instanceof Jumpship) && !(entity instanceof SpaceStation))) {
                fieldInitiator = part;
            } else if ((part instanceof KFDriveController || part instanceof MissingKFDriveController) &&
                             ((entity instanceof Jumpship) && !(entity instanceof SpaceStation))) {
                driveController = part;
            } else if ((part instanceof KFDriveCoil || part instanceof MissingKFDriveCoil) &&
                             ((entity instanceof Jumpship) && !(entity instanceof SpaceStation))) {
                driveCoil = part;
                // For Small Craft and larger, add this as a container for all their heats inks
                // instead of adding hundreds
                // of individual heatsink parts.
            } else if (part instanceof SpacecraftCoolingSystem &&
                             (entity instanceof SmallCraft || entity instanceof Jumpship)) {
                coolingSystem = part;
            } else if (part instanceof AeroSensor || part instanceof MissingAeroSensor) {
                sensor = part;
            } else if (part instanceof LandingGear || part instanceof MissingLandingGear) {
                landingGear = part;
                // If a JS/WS/SS already has Landing Gear, remove it
                if (entity instanceof Jumpship) {
                    partsToRemove.add(part);
                }
            } else if (part instanceof AeroHeatSink || part instanceof MissingAeroHeatSink) {
                // If an SC/DS/JS/WS/SS already has heat-sinks, remove them. We're using the
                // spacecraft cooling system instead
                if (entity instanceof SmallCraft || entity instanceof Jumpship) {
                    partsToRemove.add(part);
                } else if (entity.getEngine().isFusion() && builtInHeatSinks > 0) {
                    // Don't add parts for the 10 heat-sinks included with a fusion engine
                    partsToRemove.add(part);
                    builtInHeatSinks--;
                } else {
                    aeroHeatSinks.add(part);
                    if (part.isOmniPodded()) {
                        podAeroHeatSinks++;
                    }
                }
            } else if (part instanceof MotiveSystem) {
                motiveSystem = part;
            } else if (part instanceof TurretLock) {
                turretLock = part;
            } else if (part instanceof DropshipDockingCollar || part instanceof MissingDropshipDockingCollar) {
                dropCollar = part;
            } else if ((part instanceof KFBoom) || (part instanceof MissingKFBoom)) {
                kfBoom = part;
            } else if ((part instanceof ProtoMekArmActuator) || (part instanceof MissingProtoMekArmActuator)) {
                int loc = part.getLocation();
                if (loc == ProtoMek.LOC_LEFT_ARM) {
                    protoLeftArmActuator = part;
                } else if (loc == ProtoMek.LOC_RIGHT_ARM) {
                    protoRightArmActuator = part;
                }
            } else if (part instanceof ProtoMekLegActuator || part instanceof MissingProtoMekLegActuator) {
                protoLegsActuator = part;
            } else if (part instanceof ProtoMekJumpJet || part instanceof MissingProtoMekJumpJet) {
                protoJumpJets.add(part);
            } else if ((part instanceof Thrusters) && (entity instanceof SmallCraft || entity instanceof Jumpship)) {
                if (((Thrusters) part).isLeftThrusters()) {
                    aeroThrustersLeft = part;
                } else {
                    aeroThrustersRight = part;
                }
            } else if ((part instanceof MissingThrusters) &&
                             (entity instanceof SmallCraft || entity instanceof Jumpship)) {
                if (((MissingThrusters) part).isLeftThrusters()) {
                    aeroThrustersLeft = part;
                } else {
                    aeroThrustersRight = part;
                }
            } else if (part instanceof TransportBayPart) {
                bays.put(((TransportBayPart) part).getBayNumber(), part);
            } else if (part instanceof JumpshipDockingCollar) {
                jumpCollars.put(((JumpshipDockingCollar) part).getCollarNumber(), part);
            } else if (part instanceof GravDeck) {
                gravDecks.put(((GravDeck) part).getDeckNumber(), part);
            }

            part.updateConditionFromPart();
        }
        // Parts the unit has no place for, such as heat sink parts for the sinks a fusion engine provides, leave the
        // campaign rather than staying in the warehouse tied to the unit, where they turned into free spares once it left
        for (Part part : partsToRemove) {
            discardPart(part);
        }
        if (!partsToRemove.isEmpty()) {
            LOGGER.debug("[UnitParts] {}: {} parts it has no place for were discarded", getName(), partsToRemove.size());
        }

        LocalWarehouse warehouse = getWarehouse();
        for (Part part : bombBinsToRemove) {
            removePart(part);
            part.setUnit(null);
            if (warehouse != null) {
                warehouse.removePart(part);
            }
        }
        // now check to see what is null
        for (int i = 0; i < locations.length; i++) {
            if (entity.getOInternal(i) == IArmorState.ARMOR_NA) {
                // this is not a valid location, so we should skip it
                continue;
            }
            if (null == locations[i]) {
                if (entity instanceof Mek) {
                    MekLocation mekLocation = new MekLocation(i,
                          (int) getEntity().getWeight(),
                          getEntity().getStructureType(),
                          TechConstants.isClan(entity.getStructureTechLevel()),
                          hasTSM(),
                          entity instanceof QuadMek,
                          false,
                          false,
                          getCampaign());
                    addPart(mekLocation);
                    partsToAdd.add(mekLocation);
                } else if (entity instanceof ProtoMek && i != ProtoMek.LOC_NEAR_MISS) {
                    ProtoMekLocation protoMekLocation = new ProtoMekLocation(i,
                          (int) getEntity().getWeight(),
                          getEntity().getStructureType(),
                          ((ProtoMek) getEntity()).hasMyomerBooster(),
                          false,
                          getCampaign());
                    addPart(protoMekLocation);
                    partsToAdd.add(protoMekLocation);
                } else if ((entity instanceof Tank tank) && (i != tank.getBodyLocation())) {
                    Part tankLocation = createVehicleLocationPart(tank, i);
                    addPart(tankLocation);
                    partsToAdd.add(tankLocation);
                } else if ((entity instanceof BattleArmor) &&
                                 (i != 0) &&
                                 (i <= ((BattleArmor) entity).getSquadSize())) {
                    BattleArmorSuit baSuit = new BattleArmorSuit((BattleArmor) entity, i, getCampaign());
                    addPart(baSuit);
                    partsToAdd.add(baSuit);
                } else if ((entity instanceof AbstractBuildingEntity abstractBuildingEntity)) {
                    BuildingLocation buildingLocation = new BuildingLocation(i,
                          abstractBuildingEntity.getBuildingType(), abstractBuildingEntity.getBldgClass(),
                          getCampaign());
                    addPart(buildingLocation);
                    partsToAdd.add(buildingLocation);
                }
            }
            if (null == armor[i]) {
                if (entity instanceof ProtoMek) {
                    ProtoMekArmor a = new ProtoMekArmor((int) getEntity().getWeight(),
                          getEntity().getArmorType(i),
                          getEntity().getOArmor(i, false),
                          i,
                          true,
                          getCampaign());
                    addPart(a);
                    partsToAdd.add(a);
                } else if (entity instanceof BattleArmor) {
                    BAArmor a = new BAArmor((int) getEntity().getWeight(),
                          getEntity().getOArmor(i, false),
                          entity.getArmorType(1),
                          i,
                          entity.isClan(),
                          getCampaign());
                    addPart(a);
                    partsToAdd.add(a);
                } else if (SVArmor.usesBarArmor(entity, i)) {
                    Armor a = new SVArmor(entity.getBARRating(i),
                          entity.getArmorTechRating(),
                          getEntity().getOArmor(i, false),
                          i,
                          getCampaign());
                    addPart(a);
                    partsToAdd.add(a);
                } else {
                    Armor a = new Armor((int) getEntity().getWeight(),
                          getEntity().getArmorType(i),
                          getEntity().getOArmor(i, false),
                          i,
                          false,
                          entity.isClanArmor(i),
                          getCampaign());
                    addPart(a);
                    partsToAdd.add(a);
                }
            }
            if ((null == armorRear[i]) && entity.hasRearArmor(i)) {
                Armor a = new Armor((int) getEntity().getWeight(),
                      getEntity().getArmorType(i),
                      getEntity().getOArmor(i, true),
                      i,
                      true,
                      entity.isClanArmor(i),
                      getCampaign());
                addPart(a);
                partsToAdd.add(a);
            }
            if (entity instanceof Tank && null == stabilisers[i] && i != Tank.LOC_BODY) {
                VeeStabilizer s = new VeeStabilizer((int) getEntity().getWeight(), i, getCampaign());
                addPart(s);
                partsToAdd.add(s);
            }
        }
        for (Mounted<?> m : entity.getEquipment()) {
            if ((m.getLocation() == Entity.LOC_NONE) && !(m.getType() instanceof AmmoType)) {
                continue;
            }
            // We want to ignore weapon groups so that we don't get phantom weapons
            if (m.isWeaponGroup()) {
                continue;
            }

            if (m.isBombMounted() || (m.getType() instanceof BombType)) {
                continue;
            }
            // Anti-Mek attacks aren't actual parts
            if (m.getType() instanceof InfantryAttack) {
                continue;
            }
            if (!m.getType().isHittable()) {
                // there are some kind of non-hittable parts we might want to include for cost
                // calculations
                if (!(m.getType() instanceof MiscType)) {
                    continue;
                }
                if (!(m.getType().hasFlag(MiscType.F_BA_MANIPULATOR) ||
                            m.getType().hasFlag(MiscType.F_BA_MEA) ||
                            m.getType().hasFlag(MiscType.F_AP_MOUNT) ||
                            m.getType().hasFlag(MiscType.F_MAGNETIC_CLAMP))) {
                    continue;
                }
            }
            if (m.getType() instanceof AmmoType) {
                int equipmentNumber = entity.getEquipmentNum(m);
                Part apart = ammoParts.get(equipmentNumber);
                boolean oneShot = m.isOneShotAmmo();
                int fullShots = oneShot ? 1 : ((AmmoType) m.getType()).getShots();
                if (null == apart) {
                    if (entity instanceof BattleArmor) {
                        apart = new BattleArmorAmmoBin((int) entity.getWeight(),
                              (AmmoType) m.getType(),
                              equipmentNumber,
                              ((BattleArmor) entity).getSquadSize() * (fullShots - m.getBaseShotsLeft()),
                              oneShot,
                              getCampaign());
                    } else if (entity.usesWeaponBays()) {
                        apart = new LargeCraftAmmoBin((int) entity.getWeight(),
                              (AmmoType) m.getType(),
                              equipmentNumber,
                              fullShots - m.getBaseShotsLeft(),
                              m.getSize(),
                              getCampaign());
                        ((LargeCraftAmmoBin) apart).setBay(entity.getBayByAmmo((AmmoMounted) m));
                    } else if (entity.isSupportVehicle() &&
                                     (((AmmoType) m.getType()).getAmmoType() == AmmoType.AmmoTypeEnum.INFANTRY)) {
                        Mounted<?> weapon = m.getLinkedBy();
                        while (weapon.getType() instanceof AmmoType) {
                            weapon = weapon.getLinkedBy();
                        }
                        int size = m.getOriginalShots() / ((InfantryWeapon) weapon.getType()).getShots();
                        apart = new InfantryAmmoBin((int) entity.getWeight(),
                              (AmmoType) m.getType(),
                              equipmentNumber,
                              m.getOriginalShots() - m.getBaseShotsLeft(),
                              (InfantryWeapon) weapon.getType(),
                              size,
                              weapon.isOmniPodMounted(),
                              getCampaign());
                    } else {
                        apart = new AmmoBin((int) entity.getWeight(),
                              (AmmoType) m.getType(),
                              equipmentNumber,
                              fullShots - m.getBaseShotsLeft(),
                              oneShot,
                              m.isOmniPodMounted(),
                              getCampaign());
                    }
                    addPart(apart);
                    partsToAdd.add(apart);

                }
            } else if (m.getType() instanceof MiscType &&
                             (m.getType().hasFlag(MiscType.F_HEAT_SINK) ||
                                    m.getType().hasFlag(MiscType.F_DOUBLE_HEAT_SINK))) {
                if (m.getLocation() == Entity.LOC_NONE) {
                    // heat sinks located in LOC_NONE are base unhittable heat sinks
                    continue;
                }
                int equipmentNumber = entity.getEquipmentNum(m);
                Part epart = heatSinks.get(equipmentNumber);
                if (null == epart) {
                    epart = new HeatSink((int) entity.getWeight(),
                          m.getType(),
                          equipmentNumber,
                          m.isOmniPodMounted(),
                          getCampaign());
                    addPart(epart);
                    partsToAdd.add(epart);
                }
            } else if ((m.getType() instanceof MiscType) && m.getType().hasFlag(MiscType.F_JUMP_JET)) {
                int equipmentNum = entity.getEquipmentNum(m);
                Part epart = jumpJets.get(equipmentNum);
                if (null == epart) {
                    epart = new JumpJet((int) entity.getWeight(),
                          m.getType(),
                          equipmentNum,
                          m.isOmniPodMounted(),
                          getCampaign());
                    addPart(epart);
                    partsToAdd.add(epart);
                }
                if (entity.hasETypeFlag(Entity.ETYPE_PROTOMEK)) {
                    protoJumpJets.add(epart);
                }
            } else {
                int equipmentNum = entity.getEquipmentNum(m);
                EquipmentType type = m.getType();
                if ((entity instanceof BattleArmor) && (m instanceof WeaponMounted weaponMounted)
                          && weaponMounted.isDisposableWeapon()) {
                    // Disposable Weapon (TO:AuE p.116, Corrected Sixth Printing): one per trooper (squad size),
                    // valued/bought/sold individually, instead of the per-trooper BattleArmorEquipmentPart used for
                    // ordinary BA equipment.
                    if (disposableWeaponPart == null) {
                        int number = ((BattleArmor) entity).getSquadSize();
                        while (number > 0) {
                            disposableWeaponPart = new InfantryDisposableWeaponPart((int) entity.getWeight(), type, -1,
                                  getCampaign());
                            addPart(disposableWeaponPart);
                            partsToAdd.add(disposableWeaponPart);
                            number--;
                        }
                    }
                } else if (entity instanceof BattleArmor) {
                    // for BattleArmor we have multiple parts per mount, one for each trooper
                    Part[] equipmentParts = baEquipParts.get(equipmentNum);
                    for (int i = 0; i < ((BattleArmor) entity).getSquadSize(); i++) {
                        if ((null == equipmentParts) || (null == equipmentParts[i])) {
                            Part epart = new BattleArmorEquipmentPart((int) entity.getWeight(),
                                  type,
                                  equipmentNum,
                                  m.getSize(),
                                  i + BattleArmor.LOC_TROOPER_1,
                                  getCampaign());
                            addPart(epart);
                            partsToAdd.add(epart);
                        }
                    }
                } else {
                    Part epart = equipParts.get(equipmentNum);
                    if (null == epart) {
                        if (type instanceof InfantryAttack) {
                            continue;
                        }
                        if ((entity instanceof Infantry) && (m.getLocation() != ConvInfantry.LOC_FIELD_GUNS)) {
                            // don't add weapons here for infantry, unless field guns
                            continue;
                        }
                        if (type instanceof BayWeapon) {
                            // weapon bays aren't real parts
                            continue;
                        }
                        epart = new EquipmentPart((int) entity.getWeight(),
                              type,
                              equipmentNum,
                              m.getSize(),
                              m.isOmniPodMounted(),
                              getCampaign());
                        if ((type instanceof MiscType) && type.hasFlag(MiscType.F_MASC)) {
                            epart = new MASC((int) entity.getWeight(),
                                  type,
                                  equipmentNum,
                                  getCampaign(),
                                  engineRating,
                                  m.isOmniPodMounted());
                        }
                        addPart(epart);
                        partsToAdd.add(epart);
                    }
                }
            }
        }

        if ((null == engine) && !(entity instanceof Infantry) && !(entity instanceof FighterSquadron)) {
            if (entity instanceof SmallCraft || entity instanceof Jumpship) {
                engine = new SpacecraftEngine((int) entity.getWeight(), 0, getCampaign(), entity.isClan());
                addPart(engine);
                partsToAdd.add(engine);
                ((SpacecraftEngine) engine).calculateTonnage();
            } else if (entity.isSupportVehicle()) {
                // Check for trailer with no engine
                if (entity.hasEngine() && entity.getEngine().getEngineType() != Engine.NONE) {
                    // Surface vehicles (including vehicles) have to choose the fuel type for a
                    // combustion engine.
                    // Fixed wing with an ICE will have the fuel type set to NONE, which is
                    // technically
                    // not correct but does the job of distinguishing the turbine from other ICE
                    // types.
                    FuelType fuel = FuelType.NONE;
                    if (entity instanceof Tank) {
                        fuel = ((Tank) entity).getICEFuelType();
                    }
                    engine = new SVEnginePart((int) entity.getWeight(),
                          entity.getEngine().getWeightEngine(entity),
                          entity.getEngine().getEngineType(),
                          entity.getEngineTechRating(),
                          fuel,
                          getCampaign());
                    addPart(engine);
                    partsToAdd.add(engine);
                }
            } else if (null != entity.getEngine()) {
                engine = new EnginePart((int) entity.getWeight(),
                      new Engine(entity.getEngine().getRating(),
                            entity.getEngine().getEngineType(),
                            entity.getEngine().getFlags()),
                      getCampaign(),
                      entity.getMovementMode() == EntityMovementMode.HOVER && entity instanceof Tank);
                addPart(engine);
                partsToAdd.add(engine);
            }
        }

        // Transport Bays
        for (Bay bay : entity.getTransportBays()) {
            if (!TransportBayPart.isWorthAPart(bay)) {
                continue;
            }
            bayPartsToAdd.put(bay.getBayNumber(), new ArrayList<>());
            BayType bayType = BayType.getTypeForBay(bay);
            Part bayPart = bays.get(bay.getBayNumber());
            if (null == bayPart) {
                bayPart = new TransportBayPart((int) entity.getWeight(),
                      bay.getBayNumber(),
                      bay.getCapacity(),
                      getCampaign());
                addPart(bayPart);
                partsToAdd.add(bayPart);
                for (int i = 0; i < bay.getDoors(); i++) {
                    Part door = new BayDoor((int) entity.getWeight(), getCampaign());
                    bayPartsToAdd.get(bay.getBayNumber()).add(door);
                    addPart(door);
                    partsToAdd.add(door);
                }
                if (bayType.getCategory() == BayType.CATEGORY_NON_INFANTRY) {
                    int cubicleCount = (int) bay.getCapacity();
                    for (int i = 0; i < cubicleCount; i++) {
                        Part cubicle = new Cubicle((int) entity.getWeight(), bayType, getCampaign());
                        bayPartsToAdd.get(bay.getBayNumber()).add(cubicle);
                        addPart(cubicle);
                        partsToAdd.add(cubicle);
                    }
                }
            } else {
                List<Part> doors = bayPart.getChildParts()
                                         .stream()
                                         .filter(p -> ((p instanceof BayDoor) || (p instanceof MissingBayDoor)))
                                         .collect(Collectors.toList());
                while (bay.getDoors() > doors.size()) {
                    Part door = new MissingBayDoor((int) entity.getWeight(), getCampaign());
                    bayPartsToAdd.get(bay.getBayNumber()).add(door);
                    addPart(door);
                    partsToAdd.add(door);
                    doors.add(door);
                }
                if (bayType.getCategory() == BayType.CATEGORY_NON_INFANTRY) {
                    List<Part> cubicles = bayPart.getChildParts()
                                                .stream()
                                                .filter(p -> ((p instanceof Cubicle) || (p instanceof MissingCubicle)))
                                                .collect(Collectors.toList());
                    while ((int) bay.getCapacity() > cubicles.size()) {
                        Part cubicle = new MissingCubicle((int) entity.getWeight(), bayType, getCampaign());
                        bayPartsToAdd.get(bay.getBayNumber()).add(cubicle);
                        addPart(cubicle);
                        partsToAdd.add(cubicle);
                        cubicles.add(cubicle);
                    }
                }
            }
        }

        if (entity instanceof Mek mek) {
            if ((null == gyro) && !isBuiltWithoutGyro()) {
                gyro = new MekGyro((int) entity.getWeight(),
                      entity.getGyroType(),
                      MekGyro.getGyroTonnage(mek),
                      entity.isClan(),
                      getCampaign());
                addPart(gyro);
                partsToAdd.add(gyro);
            }
            if (null == lifeSupport) {
                lifeSupport = new MekLifeSupport((int) entity.getWeight(), getCampaign());
                addPart(lifeSupport);
                partsToAdd.add(lifeSupport);
            }
            if (null == sensor) {
                sensor = new MekSensor((int) entity.getWeight(), getCampaign());
                addPart(sensor);
                partsToAdd.add(sensor);
            }
            if (null == cockpit) {
                cockpit = new MekCockpit((int) entity.getWeight(),
                      ((Mek) entity).getCockpitType(),
                      entity.isClan(),
                      getCampaign());
                addPart(cockpit);
                partsToAdd.add(cockpit);
            }
            if (null == rightUpperArm && entity.hasSystem(Mek.ACTUATOR_UPPER_ARM, Mek.LOC_RIGHT_ARM)) {
                rightUpperArm = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_UPPER_ARM,
                      Mek.LOC_RIGHT_ARM,
                      getCampaign());
                addPart(rightUpperArm);
                partsToAdd.add(rightUpperArm);
            }
            if (null == leftUpperArm && entity.hasSystem(Mek.ACTUATOR_UPPER_ARM, Mek.LOC_LEFT_ARM)) {
                leftUpperArm = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_UPPER_ARM,
                      Mek.LOC_LEFT_ARM,
                      getCampaign());
                addPart(leftUpperArm);
                partsToAdd.add(leftUpperArm);
            }
            if (null == rightLowerArm && entity.hasSystem(Mek.ACTUATOR_LOWER_ARM, Mek.LOC_RIGHT_ARM)) {
                rightLowerArm = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_LOWER_ARM,
                      Mek.LOC_RIGHT_ARM,
                      getCampaign());
                addPart(rightLowerArm);
                partsToAdd.add(rightLowerArm);
            }

            if (null == leftLowerArm && entity.hasSystem(Mek.ACTUATOR_LOWER_ARM, Mek.LOC_LEFT_ARM)) {
                leftLowerArm = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_LOWER_ARM,
                      Mek.LOC_LEFT_ARM,
                      getCampaign());
                addPart(leftLowerArm);
                partsToAdd.add(leftLowerArm);
            }

            if (null == rightHand && entity.hasSystem(Mek.ACTUATOR_HAND, Mek.LOC_RIGHT_ARM)) {
                rightHand = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_HAND,
                      Mek.LOC_RIGHT_ARM,
                      getCampaign());
                addPart(rightHand);
                partsToAdd.add(rightHand);
            }

            if (null == leftHand && entity.hasSystem(Mek.ACTUATOR_HAND, Mek.LOC_LEFT_ARM)) {
                leftHand = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_HAND,
                      Mek.LOC_LEFT_ARM,
                      getCampaign());
                addPart(leftHand);
                partsToAdd.add(leftHand);
            }

            if (null == rightUpperLeg && entity.hasSystem(Mek.ACTUATOR_UPPER_LEG, Mek.LOC_RIGHT_LEG)) {
                rightUpperLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_UPPER_LEG,
                      Mek.LOC_RIGHT_LEG,
                      getCampaign());
                addPart(rightUpperLeg);
                partsToAdd.add(rightUpperLeg);
            }

            if (null == leftUpperLeg && entity.hasSystem(Mek.ACTUATOR_UPPER_LEG, Mek.LOC_LEFT_LEG)) {
                leftUpperLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_UPPER_LEG,
                      Mek.LOC_LEFT_LEG,
                      getCampaign());
                addPart(leftUpperLeg);
                partsToAdd.add(leftUpperLeg);
            }

            if ((centerUpperLeg == null) && entity.hasSystem(Mek.ACTUATOR_UPPER_LEG, Mek.LOC_CENTER_LEG)) {
                centerUpperLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_UPPER_LEG,
                      Mek.LOC_CENTER_LEG,
                      getCampaign());
                addPart(centerUpperLeg);
                partsToAdd.add(centerUpperLeg);
            }

            if (null == rightLowerLeg && entity.hasSystem(Mek.ACTUATOR_LOWER_LEG, Mek.LOC_RIGHT_LEG)) {
                rightLowerLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_LOWER_LEG,
                      Mek.LOC_RIGHT_LEG,
                      getCampaign());
                addPart(rightLowerLeg);
                partsToAdd.add(rightLowerLeg);
            }

            if (null == leftLowerLeg && entity.hasSystem(Mek.ACTUATOR_LOWER_LEG, Mek.LOC_LEFT_LEG)) {
                leftLowerLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_LOWER_LEG,
                      Mek.LOC_LEFT_LEG,
                      getCampaign());
                addPart(leftLowerLeg);
                partsToAdd.add(leftLowerLeg);
            }

            if ((centerLowerLeg == null) && entity.hasSystem(Mek.ACTUATOR_LOWER_LEG, Mek.LOC_CENTER_LEG)) {
                centerLowerLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_LOWER_LEG,
                      Mek.LOC_CENTER_LEG,
                      getCampaign());
                addPart(centerLowerLeg);
                partsToAdd.add(centerLowerLeg);
            }

            if (null == rightFoot && entity.hasSystem(Mek.ACTUATOR_FOOT, Mek.LOC_RIGHT_LEG)) {
                rightFoot = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_FOOT,
                      Mek.LOC_RIGHT_LEG,
                      getCampaign());
                addPart(rightFoot);
                partsToAdd.add(rightFoot);
            }

            if (null == leftFoot && entity.hasSystem(Mek.ACTUATOR_FOOT, Mek.LOC_LEFT_LEG)) {
                leftFoot = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_FOOT,
                      Mek.LOC_LEFT_LEG,
                      getCampaign());
                addPart(leftFoot);
                partsToAdd.add(leftFoot);
            }

            if ((centerFoot == null) && entity.hasSystem(Mek.ACTUATOR_FOOT, Mek.LOC_CENTER_LEG)) {
                centerFoot = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_FOOT,
                      Mek.LOC_CENTER_LEG,
                      getCampaign());
                addPart(centerFoot);
                partsToAdd.add(centerFoot);
            }

            if (null == rightUpperFrontLeg && entity.hasSystem(Mek.ACTUATOR_UPPER_LEG, Mek.LOC_RIGHT_ARM)) {
                rightUpperFrontLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_UPPER_LEG,
                      Mek.LOC_RIGHT_ARM,
                      getCampaign());
                addPart(rightUpperFrontLeg);
                partsToAdd.add(rightUpperFrontLeg);
            }
            if (null == leftUpperFrontLeg && entity.hasSystem(Mek.ACTUATOR_UPPER_LEG, Mek.LOC_LEFT_ARM)) {
                leftUpperFrontLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_UPPER_LEG,
                      Mek.LOC_LEFT_ARM,
                      getCampaign());
                addPart(leftUpperFrontLeg);
                partsToAdd.add(leftUpperFrontLeg);
            }
            if (null == rightLowerFrontLeg && entity.hasSystem(Mek.ACTUATOR_LOWER_LEG, Mek.LOC_RIGHT_ARM)) {
                rightLowerFrontLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_LOWER_LEG,
                      Mek.LOC_RIGHT_ARM,
                      getCampaign());
                addPart(rightLowerFrontLeg);
                partsToAdd.add(rightLowerFrontLeg);
            }
            if (null == leftLowerFrontLeg && entity.hasSystem(Mek.ACTUATOR_LOWER_LEG, Mek.LOC_LEFT_ARM)) {
                leftLowerFrontLeg = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_LOWER_LEG,
                      Mek.LOC_LEFT_ARM,
                      getCampaign());
                addPart(leftLowerFrontLeg);
                partsToAdd.add(leftLowerFrontLeg);
            }
            if (null == rightFrontFoot && entity.hasSystem(Mek.ACTUATOR_FOOT, Mek.LOC_RIGHT_ARM)) {
                rightFrontFoot = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_FOOT,
                      Mek.LOC_RIGHT_ARM,
                      getCampaign());
                addPart(rightFrontFoot);
                partsToAdd.add(rightFrontFoot);
            }
            if (null == leftFrontFoot && entity.hasSystem(Mek.ACTUATOR_FOOT, Mek.LOC_LEFT_ARM)) {
                leftFrontFoot = new MekActuator((int) entity.getWeight(),
                      Mek.ACTUATOR_FOOT,
                      Mek.LOC_LEFT_ARM,
                      getCampaign());
                addPart(leftFrontFoot);
                partsToAdd.add(leftFrontFoot);
            }
        }
        if (entity instanceof QuadVee && null == qvGear) {
            qvGear = new QuadVeeGear((int) entity.getWeight(), getCampaign());
            addPart(qvGear);
            partsToAdd.add(qvGear);
        }
        if (entity instanceof Aero) {
            if (null == structuralIntegrity) {
                structuralIntegrity = new StructuralIntegrity((int) entity.getWeight(), getCampaign());
                addPart(structuralIntegrity);
                partsToAdd.add(structuralIntegrity);
            }
            if (null == avionics) {
                avionics = new Avionics((int) entity.getWeight(), getCampaign());
                addPart(avionics);
                partsToAdd.add(avionics);
            }
            if (null == cic && entity instanceof Jumpship) {
                cic = new CombatInformationCenter((int) entity.getWeight(), Money.zero(), getCampaign());
                addPart(cic);
                partsToAdd.add(cic);
                ((CombatInformationCenter) cic).calculateCost();
            }
            if (null == driveCoil && (entity instanceof Jumpship) && !(entity instanceof SpaceStation)) {
                driveCoil = new KFDriveCoil((int) entity.getWeight(),
                      ((Jumpship) entity).getDriveCoreType(),
                      entity.getDocks(),
                      getCampaign());
                addPart(driveCoil);
                partsToAdd.add(driveCoil);
            }
            if (null == driveController && (entity instanceof Jumpship) && !(entity instanceof SpaceStation)) {
                driveController = new KFDriveController((int) entity.getWeight(),
                      ((Jumpship) entity).getDriveCoreType(),
                      entity.getDocks(),
                      getCampaign());
                addPart(driveController);
                partsToAdd.add(driveController);
            }
            if (null == fieldInitiator && (entity instanceof Jumpship) && !(entity instanceof SpaceStation)) {
                fieldInitiator = new KFFieldInitiator((int) entity.getWeight(),
                      ((Jumpship) entity).getDriveCoreType(),
                      entity.getDocks(),
                      getCampaign());
                addPart(fieldInitiator);
                partsToAdd.add(fieldInitiator);
            }
            if (null == chargingSystem && (entity instanceof Jumpship) && !(entity instanceof SpaceStation)) {
                chargingSystem = new KFChargingSystem((int) entity.getWeight(),
                      ((Jumpship) entity).getDriveCoreType(),
                      entity.getDocks(),
                      getCampaign());
                addPart(chargingSystem);
                partsToAdd.add(chargingSystem);
            }
            if (null == heliumTank && (entity instanceof Jumpship) && !(entity instanceof SpaceStation)) {
                heliumTank = new KFHeliumTank((int) entity.getWeight(),
                      ((Jumpship) entity).getDriveCoreType(),
                      entity.getDocks(),
                      getCampaign());
                addPart(heliumTank);
                partsToAdd.add(heliumTank);
            }
            if (null == lfBattery &&
                      (entity instanceof Jumpship) &&
                      !(entity instanceof SpaceStation) &&
                      ((Jumpship) entity).hasLF()) {
                lfBattery = new LFBattery((int) entity.getWeight(),
                      ((Jumpship) entity).getDriveCoreType(),
                      entity.getDocks(),
                      getCampaign());
                addPart(lfBattery);
                partsToAdd.add(lfBattery);
            }
            if (null == fcs && !(entity instanceof Jumpship)) {
                fcs = new FireControlSystem((int) entity.getWeight(), Money.zero(), getCampaign());
                addPart(fcs);
                partsToAdd.add(fcs);
                ((FireControlSystem) fcs).calculateCost();
            }
            if (null == coolingSystem && (entity instanceof SmallCraft || entity instanceof Jumpship)) {
                int sinkType = ((Aero) entity).getHeatType();
                if (sinkType == Aero.HEAT_DOUBLE && entity.isClan()) {
                    sinkType = AeroHeatSink.CLAN_HEAT_DOUBLE;
                }
                coolingSystem = new SpacecraftCoolingSystem((int) entity.getWeight(),
                      ((Aero) entity).getOHeatSinks(),
                      sinkType,
                      getCampaign());
                addPart(coolingSystem);
                partsToAdd.add(coolingSystem);
            }
            if (null == sensor) {
                sensor = new AeroSensor((int) entity.getWeight(),
                      entity instanceof Dropship || entity instanceof Jumpship,
                      getCampaign());
                addPart(sensor);
                partsToAdd.add(sensor);
            }
            if (null == landingGear && !(entity instanceof Jumpship)) {
                landingGear = new LandingGear((int) entity.getWeight(), getCampaign());
                addPart(landingGear);
                partsToAdd.add(landingGear);
            }
            if (null == lifeSupport) {
                lifeSupport = new AeroLifeSupport((int) entity.getWeight(),
                      Money.zero(),
                      !(entity instanceof SmallCraft || entity instanceof Jumpship),
                      getCampaign());
                addPart(lifeSupport);
                partsToAdd.add(lifeSupport);
                ((AeroLifeSupport) lifeSupport).calculateCost();
            }
            if (null == dropCollar && entity instanceof Dropship) {
                dropCollar = new DropshipDockingCollar((int) entity.getWeight(),
                      getCampaign(),
                      ((Dropship) entity).getCollarType());
                addPart(dropCollar);
                partsToAdd.add(dropCollar);
            }
            if (null == kfBoom && entity instanceof Dropship) {
                kfBoom = new KFBoom((int) entity.getWeight(), getCampaign(), ((Dropship) entity).getBoomType());
                addPart(kfBoom);
                partsToAdd.add(kfBoom);
            }
            if (jumpCollars.isEmpty() && entity instanceof Jumpship) {
                for (DockingCollar collar : entity.getDockingCollars()) {
                    Part collarPart = new JumpshipDockingCollar(0,
                          collar.getCollarNumber(),
                          getCampaign(),
                          ((Jumpship) entity).getDockingCollarType());
                    jumpCollars.put(collar.getCollarNumber(), collarPart);
                    addPart(collarPart);
                    partsToAdd.add(collarPart);
                }
            }
            if (gravDecks.isEmpty() && entity instanceof Jumpship) {
                for (int deck : ((Jumpship) entity).getGravDecks()) {
                    int deckNumber = ((Jumpship) entity).getGravDecks().indexOf(deck);
                    // Default to standard size
                    int deckType = GravDeck.GRAV_DECK_TYPE_STANDARD;
                    if (deck > Jumpship.GRAV_DECK_STANDARD_MAX && deck <= Jumpship.GRAV_DECK_LARGE_MAX) {
                        deckType = GravDeck.GRAV_DECK_TYPE_LARGE;
                    } else if (deck > Jumpship.GRAV_DECK_LARGE_MAX) {
                        deckType = GravDeck.GRAV_DECK_TYPE_HUGE;
                    }
                    Part gravDeckPart = new GravDeck(0, deckNumber, getCampaign(), deckType);
                    gravDecks.put(deckNumber, gravDeckPart);
                    addPart(gravDeckPart);
                    partsToAdd.add(gravDeckPart);
                }
            }

            // Only add heatsink parts to fighters. Larger craft get a cooling system
            // instead.
            if (!(entity instanceof SmallCraft) && !(entity instanceof Jumpship)) {
                int numAeroHeatSinks = ((Aero) entity).getOHeatSinks() - aeroHeatSinks.size()
                                             // Ignore the 10 free heats inks we took out for fusion powered fighters
                                             - ((entity.getEngine() != null && entity.getEngine().isFusion()) ? 10 : 0);
                int numPodHeatSinks = ((Aero) entity).getPodHeatSinks() - podAeroHeatSinks;
                int sinkType = ((Aero) entity).getHeatType();
                if (sinkType == Aero.HEAT_DOUBLE && entity.isClan()) {
                    sinkType = AeroHeatSink.CLAN_HEAT_DOUBLE;
                }

                // add busted heat sinks even if they're "engine free" so they can be repaired
                if (numAeroHeatSinks == 0) {
                    for (int x = 0; x < ((Aero) entity).getHeatSinkHits(); x++) {
                        MissingAeroHeatSink aHeatSink = new MissingAeroHeatSink((int) entity.getWeight(),
                              sinkType,
                              false,
                              getCampaign());
                        addPart(aHeatSink);
                        partsToAdd.add(aHeatSink);
                    }
                } else {
                    while (numAeroHeatSinks > 0) {
                        AeroHeatSink aHeatSink = new AeroHeatSink((int) entity.getWeight(),
                              sinkType,
                              numPodHeatSinks > 0,
                              getCampaign());
                        addPart(aHeatSink);
                        partsToAdd.add(aHeatSink);
                        numAeroHeatSinks--;
                        if (numPodHeatSinks > 0) {
                            numPodHeatSinks--;
                        }
                    }
                }
            }
            if (entity instanceof SmallCraft || entity instanceof Jumpship) {
                if (aeroThrustersLeft == null) {
                    aeroThrustersLeft = new Thrusters(0, getCampaign(), true);
                    addPart(aeroThrustersLeft);
                    partsToAdd.add(aeroThrustersLeft);
                }
                if (aeroThrustersRight == null) {
                    aeroThrustersRight = new Thrusters(0, getCampaign(), false);
                    addPart(aeroThrustersRight);
                    partsToAdd.add(aeroThrustersRight);
                }
            }
        }
        if (entity instanceof Tank) {
            if (null == motiveSystem) {
                motiveSystem = new MotiveSystem((int) entity.getWeight(), getCampaign());
                addPart(motiveSystem);
                partsToAdd.add(motiveSystem);
            }
            if (null == sensor) {
                sensor = new VeeSensor((int) entity.getWeight(), getCampaign());
                addPart(sensor);
                partsToAdd.add(sensor);
            }
            if (!(entity instanceof VTOL) && !((Tank) entity).hasNoTurret() && null == turretLock) {
                turretLock = new TurretLock(getCampaign());
                addPart(turretLock);
                partsToAdd.add(turretLock);
            }
        }
        if (entity instanceof ProtoMek) {
            if (!entity.entityIsQuad()) {
                if (null == protoLeftArmActuator) {
                    protoLeftArmActuator = new ProtoMekArmActuator((int) entity.getWeight(),
                          ProtoMek.LOC_LEFT_ARM,
                          getCampaign());
                    addPart(protoLeftArmActuator);
                    partsToAdd.add(protoLeftArmActuator);
                }
                if (null == protoRightArmActuator) {
                    protoRightArmActuator = new ProtoMekArmActuator((int) entity.getWeight(),
                          ProtoMek.LOC_RIGHT_ARM,
                          getCampaign());
                    addPart(protoRightArmActuator);
                    partsToAdd.add(protoRightArmActuator);
                }
            }
            if (null == protoLegsActuator) {
                protoLegsActuator = new ProtoMekLegActuator((int) entity.getWeight(), getCampaign());
                addPart(protoLegsActuator);
                partsToAdd.add(protoLegsActuator);
            }
            if (null == sensor) {
                sensor = new ProtoMekSensor((int) entity.getWeight(), getCampaign());
                addPart(sensor);
                partsToAdd.add(sensor);
            }
            removeDuplicateProtoMekJumpJets(protoJumpJets, entity.getOriginalJumpMP());
            int jj = (entity).getOriginalJumpMP() - protoJumpJets.size();
            while (jj > 0) {
                ProtoMekJumpJet protoJJ = new ProtoMekJumpJet((int) entity.getWeight(), getCampaign());
                addPart(protoJJ);
                partsToAdd.add(protoJJ);
                jj--;
            }
        }

        if (isConventionalInfantry()) {
            ConvInfantry infantry = (ConvInfantry) entity;
            if ((null == motiveType) && (entity.getMovementMode() != EntityMovementMode.INF_LEG)) {
                int number = entity.getOInternal(ConvInfantry.LOC_INFANTRY);
                if (((Infantry) entity).isMechanized()) {
                    number = ((Infantry) entity).getSquadCount();
                }
                while (number > 0) {
                    motiveType = new InfantryMotiveType(0, getCampaign(), entity.getMovementMode());
                    addPart(motiveType);
                    partsToAdd.add(motiveType);
                    number--;
                }
            }
            if (null == infantryArmor) {
                infantryArmor = createInfantryArmorPart(infantry);
                if (infantryArmor.getStickerPrice().isPositive()) {
                    int number = entity.getOInternal(ConvInfantry.LOC_INFANTRY);
                    while (number > 0) {
                        infantryArmor = createInfantryArmorPart(infantry);
                        addPart(infantryArmor);
                        partsToAdd.add(infantryArmor);
                        number--;
                    }
                }
            } else {
                giveArmorPartsTheirKit(infantry);
            }
            InfantryWeapon primaryType = infantry.getPrimaryWeapon();
            InfantryWeapon secondaryType = infantry.getSecondaryWeapon();
            if ((null == primaryW) && (null != primaryType)) {
                int number = (infantry.getSquadSize() - infantry.getSecondaryWeaponsPerSquad()) *
                                   ((Infantry) entity).getSquadCount();
                while (number > 0) {
                    primaryW = new InfantryWeaponPart((int) entity.getWeight(), primaryType, -1, getCampaign(), true);
                    addPart(primaryW);
                    partsToAdd.add(primaryW);
                    number--;
                }

            }
            if (null == secondaryW && null != secondaryType) {
                int number = infantry.getSecondaryWeaponsPerSquad() * ((Infantry) entity).getSquadCount();
                while (number > 0) {
                    secondaryW = new InfantryWeaponPart((int) entity.getWeight(),
                          secondaryType,
                          -1,
                          getCampaign(),
                          false);
                    addPart(secondaryW);
                    partsToAdd.add(secondaryW);
                    number--;
                }
            }
            // Disposable Weapons (TO:AuE p.116, Corrected Sixth Printing): one per trooper (like primary/secondary),
            // so the loadout is valued, refit and bought/sold as that many individual weapons. The platoon shares one
            // fireable mount in combat.
            InfantryWeapon disposableType = infantry.getDisposableWeapon();
            if ((null == disposableWeaponPart) && (null != disposableType)) {
                int number = entity.getOInternal(ConvInfantry.LOC_INFANTRY);
                while (number > 0) {
                    disposableWeaponPart = new InfantryDisposableWeaponPart((int) entity.getWeight(),
                          disposableType,
                          -1,
                          getCampaign());
                    addPart(disposableWeaponPart);
                    partsToAdd.add(disposableWeaponPart);
                    number--;
                }
            }
        }
        if (getEntity() instanceof LandAirMek) {
            if (null == avionics) {
                avionics = new Avionics((int) entity.getWeight(), getCampaign());
                addPart(avionics);
                partsToAdd.add(avionics);
            }
            if (null == landingGear) {
                landingGear = new LandingGear((int) entity.getWeight(), getCampaign());
                addPart(landingGear);
                partsToAdd.add(landingGear);
            }
        }

        if (addParts) {
            for (Part p : partsToAdd) {
                getCampaign().getQuartermaster().addPart(p, 0, false);
            }
        }
        // We can't add the child parts to the transport bay part until they have been
        // added to the
        // campaign and have an id.
        for (int bayNum : bayPartsToAdd.keySet()) {
            Optional<Part> bayPart = getParts().stream()
                                           .filter(p -> (p instanceof TransportBayPart) &&
                                                              ((TransportBayPart) p).getBayNumber() == bayNum)
                                           .findAny();
            bayPart.ifPresent(part -> bayPartsToAdd.get(bayNum).forEach(part::addChildPart));
        }
        rebuildPodSpaces();
    }

    /**
     * Builds the pod spaces of an Omni unit again, handing any job in progress, including one read from a save, to
     * the new pod space for the same location.
     */
    private void rebuildPodSpaces() {
        List<PodSpace> earlierPodSpaces = new ArrayList<>(podSpace);
        earlierPodSpaces.addAll(savedPodJobs);
        savedPodJobs.clear();
        podSpace.clear();
        if (getEntity().isOmni()) {
            for (int location = 0; location < getEntity().locations(); location++) {
                podSpace.add(new PodSpace(location, this));
            }
            podSpace.forEach(newPodSpace -> newPodSpace.updateConditionFromEntity(false));
        }
        for (PodSpace earlier : earlierPodSpaces) {
            if (!earlier.hasWorkInProgress()) {
                continue;
            }
            PodSpace successor = findPodSpace(earlier.getLocation());
            if (successor != null) {
                successor.continueWorkFrom(earlier);
            } else {
                LOGGER.warn("[PodSpace] {} has no pod space at location {} any more; its job there is dropped",
                      getName(), earlier.getLocation());
                earlier.cancelAssignment(true);
            }
        }
    }

    private @Nullable PodSpace findPodSpace(int location) {
        for (PodSpace candidate : podSpace) {
            if (candidate.getLocation() == location) {
                return candidate;
            }
        }
        return null;
    }

    public List<Part> getParts() {
        return parts;
    }

    /**
     * Find a part on a unit.
     *
     * @param predicate A predicate to apply to each part on the unit.
     *
     * @return The first part which matched the predicate, otherwise null.
     */
    public @Nullable Part findPart(Predicate<Part> predicate) {
        for (Part part : parts) {
            if (predicate.test(part)) {
                return part;
            }
        }

        return null;
    }

    public void setParts(ArrayList<Part> newParts) {
        parts = newParts;
    }

    public List<PodSpace> getPodSpace() {
        return podSpace;
    }

    public void refreshPodSpace() {
        podSpace.forEach(ps -> ps.updateConditionFromEntity(false));
    }

    public List<AmmoBin> getWorkingAmmoBins() {
        List<AmmoBin> ammo = new ArrayList<>();
        for (Part part : parts) {
            if (part instanceof AmmoBin) {
                ammo.add((AmmoBin) part);
            }
        }

        // If no AmmoBin parts found but entity has ammo equipment, reinitialize parts
        // This can happen with units from older save files or after certain refits
        if (ammo.isEmpty() && (entity != null) && entityHasAmmoEquipment()) {
            initializeParts(true);
            // Re-collect after initialization
            for (Part part : parts) {
                if (part instanceof AmmoBin) {
                    ammo.add((AmmoBin) part);
                }
            }
        }

        return ammo;
    }

    /**
     * Checks if the entity has any AmmoType equipment that should have AmmoBin parts.
     *
     * @return true if the entity has ammo equipment
     */
    private boolean entityHasAmmoEquipment() {
        for (Mounted<?> m : entity.getEquipment()) {
            if (m.getType() instanceof AmmoType) {
                return true;
            }
        }
        return false;
    }

    public Camouflage getCamouflage() {
        return (entity == null) ? new Camouflage() : entity.getCamouflage();
    }

    public Camouflage getUtilizedCamouflage(final Campaign campaign) {
        if (getCamouflage().hasDefaultCategory()) {
            int id1 = getFormationId();
            final Formation formation = campaign.getPlayerForce().getFormation(id1);
            if ((formation != null)) {return formation.getCamouflageOrElse(campaign.getPlayerForce().getCamouflage());} else {
                return campaign.getPlayerForce().getCamouflage();
            }
        } else {
            return getCamouflage();
        }
    }

    public @Nullable Image getImage(final Component component) {
        return getImage(component, getUtilizedCamouflage(getCampaign()), true);
    }

    public @Nullable Image getImage(final Component component, final Camouflage camouflage, final boolean showDamage) {
        if (MHQStaticDirectoryManager.getMekTileset() == null) {
            return null;
        }
        final Image base = MHQStaticDirectoryManager.getMekTileset().imageFor(getEntity());
        return new EntityImage(base, camouflage, component, getEntity()).loadPreviewImage(showDamage);
    }

    public @Nullable EntityImage getEntityImage() {
        if (MHQStaticDirectoryManager.getMekTileset() == null) {
            return null;
        }
        final Image base = MHQStaticDirectoryManager.getMekTileset().imageFor(getEntity());
        return new EntityImage(base, getUtilizedCamouflage(getCampaign()), null, getEntity());
    }

    public Color determineForegroundColor(String type) {
        if (isDeployed()) {
            return MekHQ.getMHQOptions().getDeployedForeground();
        } else if (!isPresent()) {
            return MekHQ.getMHQOptions().getInTransitForeground();
        } else if (isQueuedForTravel(getCampaign().getCampaignLocationManager())) {
            return MekHQ.getMHQOptions().getQueuedForTravelForeground();
        } else if (isPendingRefit()) {
            return MekHQ.getMHQOptions().getPendingRefitForeground();
        } else if (isRefitting()) {
            return MekHQ.getMHQOptions().getRefittingForeground();
        } else if (isMothballing()) {
            return MekHQ.getMHQOptions().getMothballingForeground();
        } else if (isMothballed()) {
            return MekHQ.getMHQOptions().getMothballedForeground();
        } else if (getCampaign().getCampaignOptions().get(CampaignOption.CHECK_MAINTENANCE) && isUnmaintained()) {
            return MekHQ.getMHQOptions().getUnmaintainedForeground();
        } else if (!isRepairable()) {
            return MekHQ.getMHQOptions().getNotRepairableForeground();
        } else if (!isFunctional()) {
            return MekHQ.getMHQOptions().getNonFunctionalForeground();
        } else if (hasPartsNeedingFixing()) {
            return MekHQ.getMHQOptions().getNeedsPartsFixedForeground();
        } else if (getTotalCrewSize() < getFullCrewSize()) {
            return MekHQ.getMHQOptions().getUncrewedForeground();
        } else {
            return UIManager.getColor(type + ".Foreground");
        }
    }

    public Color determineBackgroundColor(String type) {
        if (isDeployed()) {
            return MekHQ.getMHQOptions().getDeployedBackground();
        } else if (!isPresent()) {
            return MekHQ.getMHQOptions().getInTransitBackground();
        } else if (isQueuedForTravel(getCampaign().getCampaignLocationManager())) {
            return MekHQ.getMHQOptions().getQueuedForTravelBackground();
        } else if (isPendingRefit()) {
            return MekHQ.getMHQOptions().getPendingRefitBackground();
        } else if (isRefitting()) {
            return MekHQ.getMHQOptions().getRefittingBackground();
        } else if (isMothballing()) {
            return MekHQ.getMHQOptions().getMothballingBackground();
        } else if (isMothballed()) {
            return MekHQ.getMHQOptions().getMothballedBackground();
        } else if (getCampaign().getCampaignOptions().get(CampaignOption.CHECK_MAINTENANCE) && isUnmaintained()) {
            return MekHQ.getMHQOptions().getUnmaintainedBackground();
        } else if (!isRepairable()) {
            return MekHQ.getMHQOptions().getNotRepairableBackground();
        } else if (!isFunctional()) {
            return MekHQ.getMHQOptions().getNonFunctionalBackground();
        } else if (hasPartsNeedingFixing()) {
            return MekHQ.getMHQOptions().getNeedsPartsFixedBackground();
        } else if (getTotalCrewSize() < getFullCrewSize()) {
            return MekHQ.getMHQOptions().getUncrewedBackground();
        } else {
            return UIManager.getColor(type + ".Background");
        }
    }

    /**
     * Returns all i18n keys for reasons this unit has special coloring. The returned keys can be looked up in the GUI
     * resource bundle. Multiple reasons may apply simultaneously (e.g., unmaintained AND uncrewed).
     *
     * @return list of color reason i18n keys, empty if no special coloring applies
     */
    public List<String> getColorReasonKeys() {
        List<String> reasons = new ArrayList<>();

        if (isDeployed()) {
            reasons.add("colorReason.unit.deployed");
        }
        if (!isPresent()) {
            reasons.add("colorReason.unit.inTransit");
        }
        if (isQueuedForTravel(getCampaign().getCampaignLocationManager())) {
            reasons.add("colorReason.unit.queuedForTravel");
        }
        if (isPendingRefit()) {
            boolean isReadyToBegin = !isRefitting() && RefitPartOrders.isEverythingOrderedAheadHere(getCampaign(), this);
            reasons.add(isReadyToBegin ? "colorReason.unit.pendingRefitReady" : "colorReason.unit.pendingRefit");
        }
        if (isRefitting()) {
            reasons.add("colorReason.unit.refitting");
        }
        if (isMothballing()) {
            reasons.add("colorReason.unit.mothballing");
        }
        if (isMothballed()) {
            reasons.add("colorReason.unit.mothballed");
        }
        if (getCampaign().getCampaignOptions().get(CampaignOption.CHECK_MAINTENANCE) && isUnmaintained()) {
            reasons.add("colorReason.unit.unmaintained");
        }
        if (!isRepairable()) {
            reasons.add("colorReason.unit.notRepairable");
        }
        if (!isFunctional()) {
            reasons.add("colorReason.unit.nonFunctional");
        }
        if (hasPartsNeedingFixing()) {
            reasons.add("colorReason.unit.needsPartsFix");
        }
        if (getTotalCrewSize() < getFullCrewSize()) {
            reasons.add("colorReason.unit.uncrewed");
        }
        boolean crewMislocated = getActiveCrew().stream()
                                       .anyMatch(p -> !LocationUtils.areSameEffectiveLocation(this, p));
        if (crewMislocated) {
            reasons.add("colorReason.unit.crewMislocated");
        }
        if (getTech() != null && !LocationUtils.areSameEffectiveLocation(this, getTech())) {
            reasons.add("colorReason.unit.techMislocated");
        }

        return reasons;
    }

    /**
     * Gets the commander of this unit based on rank and skill tiebreaker.
     *
     * <p>The commander is determined by comparing all crew members and selecting the one with the highest rank. If
     * multiple crew members have the same rank, skill level is used as a tiebreaker via
     * {@link Person#outRanksUsingSkillTiebreaker}.</p>
     *
     * <p>Returns {@code null} if:</p>
     * <ul>
     *   <li>The unit has no associated entity</li>
     *   <li>The unit has no crew members</li>
     * </ul>
     *
     * @return the crew member with the highest rank (and skill if tied), or {@code null} if no commander can be
     *       determined
     */
    public @Nullable Person getCommander() {
        // quick safety check
        if (entity == null) {
            return null;
        }

        List<Person> validCrew = new ArrayList<>(drivers);
        if (!entity.isInfantry() && !usesSoldiers()) { // No need to add gunners for these units
            validCrew.addAll(gunners);
        }

        // In the event there are no drivers and gunners vessel crew are used as an option of last resort
        if (drivers.isEmpty() && gunners.isEmpty()) {
            validCrew.addAll(vesselCrew);
        }

        Person commander = null;
        for (Person potentialCommander : validCrew) {
            if (commander == null) {
                commander = potentialCommander;
                continue;
            }

            if (potentialCommander.outRanksUsingSkillTiebreaker(campaign, commander)) {
                commander = potentialCommander;
            }
        }

        return commander;
    }

    public boolean hasCommander() {
        return getCommander() != null;
    }

    public void resetPilotAndEntity() {
        final CampaignOptions campaignOptions = getCampaign().getCampaignOptions();

        // Reset transient data
        getCampaign().clearGameData(entity);
        entity.setCommander(false);
        if (hasMekCommandConsole()) {
            // Undo any in-battle swap before resetGameState clears the pilot's acted flag.
            entity.getCrew().setCurrentPilot(0);
        }
        entity.getCrew().resetGameState();
        entity.getCrew().setCommandBonus(0);
        entity.getCrew().setInitBonus(0);
        entity.resetPickedUpMekWarriors();
        entity.setStartingPos(START_NONE);

        // Update crew data
        updateCrew(isOnlyCommandersMatter(campaignOptions));
        updateCrewFatigue(campaignOptions);

        // commander can be null at this point, but that's ok because both of the following calls include null
        // handling built into their methods.
        Person commander = getCommander();

        if (campaignOptions.get(CampaignOption.USE_TACTICS) || campaignOptions.get(CampaignOption.USE_INITIATIVE_BONUS)) {
            setTacticsInitiativeBonus(commander);
        }

        if (campaignOptions.get(CampaignOption.USE_ABILITIES) || campaignOptions.get(CampaignOption.USE_EDGE) || campaignOptions.get(CampaignOption.USE_IMPLANTS)) {
            processUnitSPAs(commander);
        }

        // A ship or infantry unit that maintains itself needs its engineer chosen again whenever its crew changes,
        // whatever the ability options are, or it is left with no tech until the next day
        resetEngineer();

        if (isConventionalInfantry() && (armorKitName != null) && (entity instanceof ConvInfantry convInfantry)) {
            convInfantry.setArmorKit(EquipmentType.get(armorKitName));
        }
    }

    /**
     * Copies the crew's campaign Fatigue onto every slot of the entity's crew, so MegaMek can apply its fatigue rules.
     * Every slot uses the highest effective Fatigue among the unit's active crew, as the most tired crew member
     * limits the whole unit. If Fatigue is disabled, every slot is set to 0.
     *
     * @param campaignOptions the campaign's options
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void updateCrewFatigue(CampaignOptions campaignOptions) {
        int highestFatigue = 0;
        if (campaignOptions.get(CampaignOption.USE_FATIGUE)) {
            for (Person person : getActiveCrew()) {
                highestFatigue = max(highestFatigue, Fatigue.getEffectiveFatigue(person, getCampaign()));
            }
        }

        Crew crew = entity.getCrew();
        for (int slot = 0; slot < crew.getSlotCount(); slot++) {
            crew.setCrewFatigue(highestFatigue, slot);
        }
    }

    public boolean isOnlyCommandersMatter(CampaignOptions campaignOptions) {
        return (isVehicle() && campaignOptions.get(CampaignOption.ONLY_COMMANDERS_MATTER_VEHICLES)) ||
                     (isConventionalInfantry() && campaignOptions.get(CampaignOption.ONLY_COMMANDERS_MATTER_INFANTRY)) ||
                     (isBattleArmor() && campaignOptions.get(CampaignOption.ONLY_COMMANDERS_MATTER_BATTLE_ARMOR));
    }

    private void updateCrew(boolean isOnlyCommandersMatter) {
        final Crew crew = entity.getCrew();
        final String driveType = SkillType.getDrivingSkillFor(entity);
        final String gunType = SkillType.getGunnerySkillFor(entity);
        final Person commander = getCommander();

        familiarityGunneryShifts = new int[crew.getSlotCount()];
        familiarityPilotingShifts = new int[crew.getSlotCount()];

        if (crew.getSlotCount() > 1) {
            // Each crew member brings their own aptitudes via assignToCrewSlot; clear every slot first so temp crew
            // and empty slots don't keep a previous occupant's aptitudes
            for (int slot = 0; slot < crew.getSlotCount(); slot++) {
                updateCrewNaturalAptitudes(crew, slot, null, gunType, driveType);
                updateCrewSmallArms(crew, slot, null);
            }

            if (hasMekCommandConsole()) {
                assignCommandConsoleSeat(getCommandConsolePilot(), 0, gunType, driveType);
                assignCommandConsoleSeat(getConsoleOperator(), 1, gunType, driveType);
            } else if (crew.getCrewType().getPilotPos() == crew.getCrewType().getGunnerPos()) {
                // Aerospace command console; each crew is assigned as both driver and gunner
                int slot = 0;
                for (Person p : gunners) {
                    if (p.hasSkill(gunType) &&
                              p.hasSkill(driveType) &&
                              p.getStatus().isActive() &&
                              slot < crew.getSlotCount()) {
                        assignToCrewSlot(p, slot, gunType, driveType);
                        slot++;
                    }
                }
                // Fill remaining slots with temp crew or mark as missing
                // At this point we should have accurate list of temp
                // crew, if we don't we should fix that upstream
                int availableTempCrew = getTotalTempCrew();

                while (slot < crew.getSlotCount()) {
                    if (availableTempCrew > 0) {
                        // Fill slot with temp crew (don't mark as missing)
                        crew.setMissing(false, slot);
                        availableTempCrew--;
                    } else {
                        crew.setMissing(true, slot);
                    }
                    slot++;
                }
            } else {
                // tripod, quadvee, or dual cockpit; driver and gunner are assigned separately
                Optional<Person> person = drivers.stream()
                                                .filter(p -> p.hasSkill(driveType) && p.getStatus().isActive())
                                                .findFirst();
                if (person.isPresent()) {
                    assignToCrewSlot(person.get(), 0, gunType, driveType);
                } else {
                    crew.setMissing(true, 0);
                }
                person = gunners.stream().filter(p -> p.hasSkill(driveType) && p.getStatus().isActive()).findFirst();
                if (person.isPresent()) {
                    assignToCrewSlot(person.get(), 1, gunType, driveType);
                } else {
                    crew.setMissing(true, 1);
                }
                int techPos = crew.getCrewType().getTechPos();
                if (techPos >= 0) {
                    Person to = techOfficer;
                    if (to != null) {
                        if (!to.hasSkill(driveType) || !to.hasSkill(gunType) || !to.getStatus().isActive()) {
                            to = null;
                        }
                    }
                    if (to != null) {
                        assignToCrewSlot(to, techPos, gunType, driveType);
                    } else {
                        crew.setMissing(true, techPos);
                    }
                }
            }
        } else {
            // Single-slot crews, including composite vehicle and vessel crews, use the commander's aptitudes and
            // Small Arms
            updateCrewNaturalAptitudes(crew, 0, commander, gunType, driveType);
            updateCrewSmallArms(crew, 0, commander);

            if ((entity.getEntityType() & Entity.ETYPE_LAND_AIR_MEK) == 0) {
                calcCompositeCrew(isOnlyCommandersMatter);
            } else {
                refreshLAMPilot();
            }
            if (crew.isMissing(0)) {
                return;
            }

            if (null == commander) {
                crew.setMissing(true, 0);
                return;
            }
            crew.setName(commander.getFullTitle(), 0);
            crew.setNickname(commander.getCallsign(), 0);
            crew.setGender(commander.getGender(), 0);
            crew.setClanPilot(commander.isClanPersonnel(), 0);
            if (ArmorKitCatalog.canWearIssuedKit(entity)) {
                crew.setArmorKitName(commander.getArmorKitName(), 0);
            }
            crew.setPortrait(commander.getPortrait().clone(), 0);
            crew.setExternalIdAsString(commander.getId().toString(), 0);
            crew.setToughness(commander.getAdjustedToughness(), 0);

            if (entity instanceof Tank) {
                ((Tank) entity).setCommanderHit(commander.getTotalInjurySeverity() > 0);
            }
            crew.setMissing(false, 0);

            // A solo pilot takes their current injuries into battle as crew hits. Crew.resetGameState() has just
            // cleared the hits left over from the last battle, so this must run whatever the ability, Edge and
            // implant options are, or an injured pilot would fight unhurt (and a healed one stay hurt).
            if (usesSoloPilot()) {
                crew.setHits(commander.getTotalInjurySeverity(), 0);
            }
        }
    }

    /**
     * Copies a person's Natural Aptitudes onto one slot of the entity's crew. If there is no person, the slot's
     * aptitudes are cleared so a previous occupant's aptitudes don't linger on the unit.
     *
     * <p>When the campaign doesn't use the separate Artillery skill, artillery is fired using Gunnery, so the
     * Artillery aptitude mirrors the Gunnery aptitude.</p>
     *
     * <p>The aptitude for fighting on foot is set by {@link #updateCrewSmallArms(Crew, int, Person)}, alongside
     * the skill it applies to.</p>
     *
     * @param crew      the entity's crew
     * @param slot      the crew slot to update
     * @param person    the person in that slot (the commander, for single-slot crews), or {@code null} if none
     * @param gunType   the gunnery skill used by this unit; replaced by the person's best infantry weapon skill for
     *                  conventional infantry
     * @param driveType the piloting or driving skill used by this unit
     *
     * @author Illiani
     * @since 0.51.01
     */
    // package-private for testing
    void updateCrewNaturalAptitudes(Crew crew, int slot, @Nullable Person person, String gunType,
          String driveType) {
        // Conventional infantry fire with their best infantry weapon skill, as in calcCompositeCrew, so the aptitude
        // must come from that same skill
        if ((person != null) && entity.isConventionalInfantry()) {
            gunType = getInfantryGunnerySkill(person);
        }

        boolean hasNaturalAptitudeGunnery = hasNaturalAptitude(person, gunType);
        crew.setHasNaturalAptitudeGunnery(hasNaturalAptitudeGunnery, slot);
        crew.setHasNaturalAptitudePiloting(hasNaturalAptitude(person, driveType), slot);

        boolean isUseArtillerySkill = campaign.getCampaignOptions().get(CampaignOption.USE_ARTILLERY);
        crew.setHasNaturalAptitudeArtillery(isUseArtillerySkill ?
                                                  hasNaturalAptitude(person, SkillType.S_ARTILLERY) :
                                                  hasNaturalAptitudeGunnery, slot);
    }

    /**
     * Records the skill, and Natural Aptitude, a person fights with on foot on one slot of the entity's crew. MegaMek
     * calls this the Small Arms skill and uses it once the crew has left their unit. It is the person's best infantry
     * weapon skill, or strictly Small Arms if the campaign uses Small Arms only, as for conventional infantry.
     *
     * <p>With no person, or a person without any usable skill, the slot's skill is left unset so MegaMek falls back
     * to its default for the unit type. Chassis familiarity isn't applied, as it doesn't carry over to fighting
     * outside the unit.</p>
     *
     * @param crew   the entity's crew
     * @param slot   the crew slot to update
     * @param person the person in that slot (the commander, for single-slot crews), or {@code null} if none
     *
     * @author Illiani
     * @since 0.51.01
     */
    // package-private for testing
    void updateCrewSmallArms(Crew crew, int slot, @Nullable Person person) {
        String skillName = (person == null) ? null : getInfantryGunnerySkill(person);
        if ((person == null) || !person.hasSkill(skillName)) {
            crew.setSmallArms(Crew.SMALL_ARMS_UNSET, slot);
            crew.setHasNaturalAptitudeSmallArms(false, slot);
            return;
        }

        Skill skill = person.getSkill(skillName);
        int smallArms = skill.getFinalSkillValue(person.getSkillModifierData());
        if (getCampaign().getCampaignOptions().isUseAdvancedMedical()) {
            smallArms += person.getInjuryModifiers(false);
        }
        crew.setSmallArms(Math.clamp(smallArms, 0, Crew.MAX_SKILL), slot);
        crew.setHasNaturalAptitudeSmallArms(skill.getHasNaturalAptitude(), slot);
    }

    /**
     * The infantry weapon skill a person fights with: their best infantry gunnery skill, honouring the campaign's
     * Small Arms only option. Falls back to Small Arms when the person has none, so callers always have a skill to
     * look up (the person may still lack it).
     *
     * @param person the person to check
     *
     * @return the skill name, never {@code null}
     *
     * @author Illiani
     * @since 0.51.01
     */
    // package-private for testing
    String getInfantryGunnerySkill(Person person) {
        boolean isSmallArmsOnly = getCampaign().getCampaignOptions().get(CampaignOption.USE_SMALL_ARMS_ONLY);
        String skillName = InfantryGunnerySkills.getBestInfantryGunnerySkill(person, isSmallArmsOnly);
        return (skillName == null) ? SkillType.S_SMALL_ARMS : skillName;
    }

    /**
     * @return {@code true} if the person exists, has the named skill, and has a Natural Aptitude in it
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static boolean hasNaturalAptitude(@Nullable Person person, String skillName) {
        return (person != null) && person.hasSkill(skillName) && person.getSkill(skillName).getHasNaturalAptitude();
    }

    private void setTacticsInitiativeBonus(@Nullable Person commander) {
        // Tactics command bonus. This should actually reflect the unit's commander
        // Let's set it for both
        if (null != commander && commander.hasSkill(SkillType.S_TACTICS)) {
            SkillModifierData skillModifierData = commander.getSkillModifierData();

            int commanderTacticsBonus = commander.getSkill(SkillType.S_TACTICS)
                                              .getTotalSkillLevel(skillModifierData);

            CampaignOptions campaignOptions = getCampaign().getCampaignOptions();
            if (campaignOptions.get(CampaignOption.USE_SENSIBLE_TACTICS)) {
                commanderTacticsBonus = (int) floor(commanderTacticsBonus / 2.0);
            }

            if (campaignOptions.get(CampaignOption.USE_TACTICS)) {
                entity.getCrew().setCommandBonus(commanderTacticsBonus);
            } else if (campaignOptions.get(CampaignOption.USE_INITIATIVE_BONUS)) {
                entity.getCrew().setInitBonus(commanderTacticsBonus);
            }
        }
    }

    private void processUnitSPAs(@Nullable Person commander) {
        if (null == commander) {
            // This is a legacy decision. Previously we early exited, but that caused a heap of problems. So instead
            // we now create a temporary fake 'commander' with no PilotOptions. This allows all the code here to
            // process, without us needing to worry about nulls or rewriting this rather large and complex piece of
            // code. - Illiani 5th October 2025
            commander = new Person(getCampaign());
        }

        CampaignOptions campaignOptions = getCampaign().getCampaignOptions();

        PilotOptions options = new PilotOptions(); // MegaMek-style as it is sent to MegaMek
        // This double enumeration is annoying to work with for crew-served units.
        // Get the option names while we enumerate so they can be used later
        List<String> optionNames = new ArrayList<>();
        Set<String> cyberOptionNames = new HashSet<>();
        for (Enumeration<IOptionGroup> i = options.getGroups(); i.hasMoreElements(); ) {
            IOptionGroup group = i.nextElement();
            for (Enumeration<IOption> j = group.getOptions(); j.hasMoreElements(); ) {
                IOption option = j.nextElement();
                if (campaignOptions.get(CampaignOption.USE_IMPLANTS) &&
                          group.getKey().equals(PersonnelOptions.MD_ADVANTAGES)) {
                    cyberOptionNames.add(option.getName());
                } else if (campaignOptions.get(CampaignOption.USE_EDGE) &&
                                 group.getKey().equals(PersonnelOptions.EDGE_ADVANTAGES)) {
                    optionNames.add(option.getName());
                } else if (campaignOptions.get(CampaignOption.USE_ABILITIES) &&
                                 !group.getKey().equals(PersonnelOptions.EDGE_ADVANTAGES)) {
                    optionNames.add(option.getName());
                }
            }
        }

        boolean onlyCommandersMatter = isOnlyCommandersMatter(campaignOptions);

        // For crew-served units, let's look at the abilities of the group. If more than half the crew (gunners
        // and pilots only, for spacecraft) have an ability, grant the benefit to the unit
        // TODO : Mobile structures, large naval support vehicles
        if (!onlyCommandersMatter &&
                  (entity.hasETypeFlag(Entity.ETYPE_SMALL_CRAFT) ||
                         entity.hasETypeFlag(Entity.ETYPE_JUMPSHIP) ||
                         entity.hasETypeFlag(Entity.ETYPE_TANK) ||
                         entity.hasETypeFlag(Entity.ETYPE_INFANTRY) ||
                         entity.hasETypeFlag(Entity.ETYPE_TRIPOD_MEK))) {
            // Combine drivers and gunners into a single list

            List<Person> crew = new ArrayList<>(drivers);

            // Infantry and BA troops count as both drivers and gunners
            // only count them once.
            if (!entity.hasETypeFlag(Entity.ETYPE_INFANTRY)) {
                crew.addAll(gunners);
            }
            double crewSize = crew.size();

            // This does the following:
            // 1. For each crew member, get all of their PersonnelOptions by name
            // 2. Flatten the crew member options into one stream
            // 3. Group these options by their name
            // 4. For each group, group by the object value and get the counts for each
            // value
            // 5. Take each group which has more than crewSize/2 values, and find the
            // maximum value
            Map<String, Optional<Object>> bestOptions = crew.stream()
                                                              .flatMap(p -> optionNames.stream()
                                                                                  .map(n -> p.getOptions()
                                                                                                  .getOption(n)))
                                                              .collect(Collectors.groupingBy(IOption::getName,
                                                                    Collectors.collectingAndThen(Collectors.groupingBy(
                                                                                IOption::getValue,
                                                                                Collectors.counting()),
                                                                          m -> m.entrySet()
                                                                                     .stream()
                                                                                     .filter(e -> (cyberOptionNames.contains(
                                                                                           e.getKey()) ?
                                                                                                         e.getValue() >=
                                                                                                               crewSize :
                                                                                                         e.getValue() >
                                                                                                               crewSize /
                                                                                                                     2))
                                                                                     .max(Entry.comparingByValue())
                                                                                     .map(Entry::getKey))));

            // Go through all the options and start with the commander's value,
            // then add any values which more than half our crew had
            for (String optionName : optionNames) {
                IOption option = commander.getOptions().getOption(optionName);
                if (null != option) {
                    options.getOption(optionName).setValue(option.getValue());
                }

                if (bestOptions.containsKey(optionName)) {
                    Optional<Object> crewOption = bestOptions.get(optionName);
                    crewOption.ifPresent(o -> options.getOption(optionName).setValue(o));
                }
            }

            // Yuck. Most cybernetic implants require all members of a unit's crew to have
            // the implant rather than half.
            // A few just require 1/4 the crew, there's at least one commander only, some
            // just add an effect for every
            // trooper who has the implant...you get the idea.
            // TODO : Revisit this once all implants are fully implemented.
            for (String implantName : cyberOptionNames) {
                IOption option = commander.getOptions().getOption(implantName);
                if (null != option) {
                    options.getOption(implantName).setValue(option.getValue());
                }

                if (bestOptions.containsKey(implantName)) {
                    Optional<Object> crewOption = bestOptions.get(implantName);
                    crewOption.ifPresent(o -> options.getOption(implantName).setValue(o));
                }
            }

            // Assign the options to our unit
            entity.getCrew().setOptions(options);

            // Assign edge points to spacecraft and vehicle crews and infantry units. This overwrites the Edge value
            // assigned above (which will always be 0 in 0.50.10+).
            if (campaignOptions.get(CampaignOption.USE_EDGE)) {
                setEdgeForCrew(crewSize, onlyCommandersMatter);
            }

            // TODO : Set up crew hits. This might only apply to spacecraft, and should reflect the unit's current
            //  crew size vs its required crew size. There's also the question of what to do with extra crew quarters
            //  and crewmember assignments beyond the minimum.
        } else {
            // For other unit types, just use the unit commander's abilities.
            PilotOptions cdrOptions = new PilotOptions(); // MegaMek-style as it is sent to MegaMek
            for (String optionName : optionNames) {
                IOption option = commander.getOptions().getOption(optionName);
                if (null != option) {
                    cdrOptions.getOption(optionName).setValue(option.getValue());
                }
            }
            for (String implantName : cyberOptionNames) {
                IOption option = commander.getOptions().getOption(implantName);
                if (null != option) {
                    cdrOptions.getOption(implantName).setValue(option.getValue());
                }
            }
            entity.getCrew().setOptions(cdrOptions);

            // Crew hits for solo pilots are set in updateCrew(), whatever the ability options are
            if (usesSoloPilot() && !hasMekCommandConsole() && !commander.getStatus().isActive()) {
                entity.getCrew().setMissing(true, 0);
                return;
            }

            // Assign edge points to spacecraft and vehicle crews and infantry units. This overwrites the Edge value
            // assigned above (which will always be 0 in 0.50.10+).
            if (campaignOptions.get(CampaignOption.USE_EDGE)) {
                setEdgeForCrew(usesSoloPilot() ? 1 : getCrew().size(), onlyCommandersMatter);
            }
        }
    }

    /**
     * Sets the Edge value for the entity's crew based on the average Edge of drivers and gunners.
     *
     * <p>This method calculates the average Edge value from all drivers and gunners assigned to the entity, then
     * applies it to the entity's crew option. Solo pilots and infantry units are handled specially to avoid
     * double-counting personnel who serve in multiple roles.</p>
     *
     * <p>Non-combat crew members (such as vessel crew) are excluded from this calculation as their Edge is handled
     * separately through MekHQ's non-combat personnel system.</p>
     *
     * @param crewSize         the total size of the crew to use for calculating the average Edge value
     * @param isCommandersOnly {@code true} if the 'Commanders Only' option is enabled for this unit type
     */
    private void setEdgeForCrew(double crewSize, boolean isCommandersOnly) {
        double sumEdge = 0;
        if (isCommandersOnly) {
            Person commander = getCommander();
            if (commander != null) {
                IOption edgeOption = entity.getCrew().getOptions().getOption(OptionsConstants.EDGE);
                edgeOption.setValue(commander.getCurrentEdge());
            }

            return;
        }

        for (Person drivers : drivers) {
            sumEdge += drivers.getCurrentEdge();
        }

        // Don't count solo pilots, or Infantry twice. In both cases the drivers are also the gunners
        if (!usesSoloPilot() && !entity.hasETypeFlag(Entity.ETYPE_INFANTRY)) {
            for (Person gunners : gunners) {
                sumEdge += gunners.getCurrentEdge();
            }
        }

        // Average the edge values of pilots and gunners. Non-Gunners, non-drivers (i.e., Vessel Crewmembers) handle
        // edge solely through MHQ as noncombat personnel, so aren't considered here
        int edge = (int) Math.round(sumEdge / crewSize);
        IOption edgeOption = entity.getCrew().getOptions().getOption(OptionsConstants.EDGE);
        edgeOption.setValue(edge);
    }

    /**
     * For vehicles, infantry, and naval vessels, compute the piloting and gunnery skills based on the crew as a whole.
     */
    private void calcCompositeCrew(boolean isOnlyCommandersMatter) {
        if (drivers.isEmpty() && gunners.isEmpty()) {
            entity.getCrew().setMissing(true, 0);
            entity.getCrew().setSize(0);
            return;
        }

        int piloting = 13;
        int gunnery = 13;
        int artillery = 13;
        String driveType = SkillType.getDrivingSkillFor(entity);
        String gunType = SkillType.getGunnerySkillFor(entity);
        int sumPiloting = 0;
        int nDrivers = 0;
        int sumGunnery = 0;
        int nGunners = 0;
        int nCrew = 0;
        // The same values without the chassis familiarity bonus, so the TO&E can show the crew's own skills
        int pilotingWithoutFamiliarity = 13;
        int gunneryWithoutFamiliarity = 13;
        int sumPilotingWithoutFamiliarity = 0;
        int sumGunneryWithoutFamiliarity = 0;

        boolean entityIsConventionalInfantry = entity.isConventionalInfantry();
        boolean isTank = entity instanceof Tank; // Includes Wet Naval and VTOLs

        Familiarity familiarity = getCampaign().getCampaignOptions()
                                        .get(CampaignOption.CHASSIS_FAMILIARITY_MODE);

        // For certain entities both drivers and gunners contribute to gunnery & piloting
        List<Person> relevantCrew = getCompositeCrew(isTank || entityIsConventionalInfantry, true);
        for (Person person : relevantCrew) {
            if (person.getTotalInjurySeverity() > 0 && !usesSoloPilot()) {
                continue;
            }

            SkillModifierData skillModifierData = person.getSkillModifierData();
            int familiarityBonusPiloting = person.getChassisFamiliarityCombatBonus(familiarity, false);
            int familiarityBonusGunnery = person.getChassisFamiliarityCombatBonus(familiarity, true);

            if (person.hasSkill(driveType)) {
                Skill drivingSkill = person.getSkill(driveType);
                sumPiloting += drivingSkill.getFinalSkillValue(skillModifierData, familiarityBonusPiloting);
                sumPilotingWithoutFamiliarity += drivingSkill.getFinalSkillValue(skillModifierData);
                nDrivers++;
            } else if (entity instanceof Infantry) {
                // For infantry, we need to assign an 8 if they have no anti-mek skill
                sumPiloting += 8;
                sumPilotingWithoutFamiliarity += 8;
                nDrivers++;
            }

            if (entity instanceof Tank && Compute.getFullCrewSize(entity) == 1 && person.hasSkill(gunType)) {
                Skill gunnerySkill = person.getSkill(gunType);
                sumGunnery += gunnerySkill.getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
                sumGunneryWithoutFamiliarity += gunnerySkill.getFinalSkillValue(skillModifierData);
                nGunners++;
            }
            if (getCampaign().getCampaignOptions().isUseAdvancedMedical()) {
                sumPiloting += person.getInjuryModifiers(true);
                sumPilotingWithoutFamiliarity += person.getInjuryModifiers(true);
            }
        }

        relevantCrew = getCompositeCrew(isTank || entityIsConventionalInfantry, false);
        List<UUID> gunnerIds = new ArrayList<>();
        for (Person person : relevantCrew) {
            if (person.getTotalInjurySeverity() > 0 && !usesSoloPilot()) {
                continue;
            }

            SkillModifierData skillModifierData = person.getSkillModifierData();
            int familiarityBonusGunnery = person.getChassisFamiliarityCombatBonus(familiarity, true);

            String tempGunType = entityIsConventionalInfantry ? getInfantryGunnerySkill(person) : gunType;

            if (person.hasSkill(tempGunType)) {
                Skill gunnerySkill = person.getSkill(tempGunType);
                sumGunnery += gunnerySkill.getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
                sumGunneryWithoutFamiliarity += gunnerySkill.getFinalSkillValue(skillModifierData);
                nGunners++;
                gunnerIds.add(person.getId());
            }
            if (person.hasSkill(SkillType.S_ARTILLERY) &&
                      person.getSkill(SkillType.S_ARTILLERY)
                            .getFinalSkillValue(skillModifierData, familiarityBonusGunnery) < artillery) {
                artillery = person.getSkill(SkillType.S_ARTILLERY)
                                  .getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
            }
            if (getCampaign().getCampaignOptions().isUseAdvancedMedical()) {
                sumGunnery += person.getInjuryModifiers(false);
                sumGunneryWithoutFamiliarity += person.getInjuryModifiers(false);
            }
        }

        for (Person p : vesselCrew) {
            if (p.getTotalInjurySeverity() == 0) {
                nCrew++;
            }
        }
        if ((getNavigator() != null) && (getNavigator().getTotalInjurySeverity() == 0)) {
            nCrew++;
        }
        // Using the tech officer field for the secondary commander; if nobody assigned to the command
        // console we will flag the entity as using the console commander, which has the effect of limiting the tank
        // to a single commander. As the console commander is not counted against crew requirements, we do not
        // increase nCrew if present.
        if ((entity instanceof Tank) && entity.hasWorkingMisc(MiscType.F_COMMAND_CONSOLE)) {
            if ((techOfficer == null) || (techOfficer.getTotalInjurySeverity() > 0)) {
                ((Tank) entity).setUsingConsoleCommander(true);
            }
        }

        if (nDrivers > 0) {
            piloting = (int) Math.round(((double) sumPiloting) / nDrivers);
            pilotingWithoutFamiliarity = (int) Math.round(((double) sumPilotingWithoutFamiliarity) / nDrivers);
        }
        if (nGunners > 0) {
            gunnery = (int) Math.round(((double) sumGunnery) / nGunners);
            gunneryWithoutFamiliarity = (int) Math.round(((double) sumGunneryWithoutFamiliarity) / nGunners);
        }

        if (isOnlyCommandersMatter && getCommander() != null) {
            SkillModifierData skillModifierData = getCommander().getSkillModifierData();
            int familiarityBonusPiloting = getCommander().getChassisFamiliarityCombatBonus(familiarity, false);
            int familiarityBonusGunnery = getCommander().getChassisFamiliarityCombatBonus(familiarity, true);

            Skill drivingSkill = getCommander().getSkill(driveType);
            piloting = drivingSkill == null ?
                             13 :
                             drivingSkill.getFinalSkillValue(skillModifierData, familiarityBonusPiloting);
            pilotingWithoutFamiliarity = drivingSkill == null ? 13 : drivingSkill.getFinalSkillValue(skillModifierData);
            if (entity instanceof Infantry && drivingSkill == null) {
                piloting = 8;
                pilotingWithoutFamiliarity = 8;
            }

            String tempGunType = entityIsConventionalInfantry ? getInfantryGunnerySkill(getCommander()) : gunType;

            Skill gunnerySkill = getCommander().getSkill(tempGunType);
            gunnery = gunnerySkill == null ?
                            13 :
                            gunnerySkill.getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
            gunneryWithoutFamiliarity = gunnerySkill == null ? 13 : gunnerySkill.getFinalSkillValue(skillModifierData);


            if (getCommander().hasSkill(SkillType.S_ARTILLERY)) {
                artillery = getCommander().getSkill(SkillType.S_ARTILLERY)
                                  .getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
            }
        }

        if (entity instanceof Infantry) {
            if (entity instanceof BattleArmor battleArmor) {
                nGunners += seatBattleArmorTroopers(battleArmor, gunnerIds);
            }

            // Add temp crew to fill shortfall for conventional infantry
            if (entity instanceof Infantry && !isBattleArmor()
                      && getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_INFANTRY)) {
                nGunners += getTempCrewByPersonnelRole(PersonnelRole.SOLDIER);
            }
            entity.setInternal(nGunners, ConvInfantry.LOC_INFANTRY);
        }

        // Add temp crew for tanks/vehicles with intelligent allocation
        if (entity instanceof Tank) {
            PersonnelRole driverRole = getDriverRole();
            PersonnelRole gunnerRole = getGunnerRole();

            // Get available temp crew for this vehicle type
            int availableTempCrew = 0;
            if (driverRole != null) {
                Campaign campaign1 = getCampaign();
                if (campaign1.getPlayerForce()
                          .getHumanResources()
                          .isBlobCrewEnabled(driverRole, campaign1.getCampaignOptions())) {
                    availableTempCrew = getTempCrewByPersonnelRole(driverRole);
                }
            }

            // Calculate how many drivers and gunners we need
            int driverNeeds = getTotalDriverNeeds();
            int gunnerNeeds = getTotalGunnerNeeds();

            // Calculate how many we already have from real crew
            int driversStillNeeded = Math.max(0, driverNeeds - nDrivers);
            int gunnersStillNeeded = Math.max(0, gunnerNeeds - nGunners);

            // Allocate temp crew with priority:
            // 1. At least 1 driver (if needed)
            // 2. At least 1 gunner (if needed)
            // 3. Fill remaining drivers
            // 4. Fill remaining gunners

            int tempCrewRemaining = availableTempCrew;
            int tempDriversToAdd = 0;
            int tempGunnersToAdd = 0;

            // Priority 1: Ensure at least 1 driver (if we need drivers)
            if (driversStillNeeded > 0 && tempCrewRemaining > 0) {
                tempDriversToAdd = 1;
                tempCrewRemaining--;
                driversStillNeeded--;
            }

            // Priority 2: Ensure at least 1 gunner (if we need gunners)
            if (gunnersStillNeeded > 0 && tempCrewRemaining > 0) {
                tempGunnersToAdd = 1;
                tempCrewRemaining--;
                gunnersStillNeeded--;
            }

            // Priority 3: Fill remaining drivers
            if (driversStillNeeded > 0 && tempCrewRemaining > 0) {
                int driversToFill = Math.min(driversStillNeeded, tempCrewRemaining);
                tempDriversToAdd += driversToFill;
                tempCrewRemaining -= driversToFill;
                driversStillNeeded -= driversToFill;
            }

            // Priority 4: Fill remaining gunners
            if (gunnersStillNeeded > 0 && tempCrewRemaining > 0) {
                int gunnersToFill = Math.min(gunnersStillNeeded, tempCrewRemaining);
                tempGunnersToAdd += gunnersToFill;
                tempCrewRemaining -= gunnersToFill;
            }

            nDrivers += tempDriversToAdd;
            nGunners += tempGunnersToAdd;
        }

        // Add temp crew for aero vessels (small craft, dropships, jumpships, warships, and space stations). Each role
        // must have at least one real crew member before its temp ("blob") crew counts, so
        // getEffectiveTempCrewByPersonnelRole() returns 0 for a role with no real person.
        if (entity instanceof SmallCraft || entity instanceof Jumpship) {
            if (getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VESSEL_CREW)) {
                nCrew += getEffectiveTempCrewByPersonnelRole(PersonnelRole.VESSEL_CREW);
            }
            if (getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VESSEL_GUNNER)) {
                nGunners += getEffectiveTempCrewByPersonnelRole(PersonnelRole.VESSEL_GUNNER);
            }
            if (getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_VESSEL_PILOT)) {
                nDrivers += getEffectiveTempCrewByPersonnelRole(PersonnelRole.VESSEL_PILOT);
            }
        }

        if (entity instanceof Tank) {
            if (nDrivers == 0 && nGunners == 0) {
                // nobody is healthy
                entity.getCrew().setSize(0);
                entity.getCrew().setMissing(true, 0);
                return;
            }
            ((Tank) entity).setDriverHit(nDrivers == 0);
        } else if (entity instanceof Infantry) {
            if (nDrivers == 0 && nGunners == 0) {
                // nobody is healthy
                entity.getCrew().setSize(0);
                entity.getCrew().setMissing(true, 0);
                return;
            }
        }
        // TODO: For the moment we need to max these out at 8 so people don't get errors when they customize in MM
        //  but we should put an option in MM to ignore those limits and set it to true when we start up through MHQ
        entity.getCrew().setPiloting(Math.clamp(piloting, 0, 8), 0);
        entity.getCrew().setGunnery(Math.clamp(gunnery, 0, 8), 0);
        entity.getCrew().setArtillery(Math.clamp(artillery, 0, 8), 0);
        recordFamiliarityShifts(0, gunnery, gunneryWithoutFamiliarity, piloting, pilotingWithoutFamiliarity);
        if (entity instanceof SmallCraft || entity instanceof Jumpship) {
            // Use tac ops crew hits calculations and current size versus maximum size
            entity.getCrew().setCurrentSize(nCrew + nGunners + nDrivers);
            entity.getCrew().setSize(Compute.getFullCrewSize(entity));
            entity.getCrew().setHits(entity.getCrew().calculateHits(), 0);
        } else if (entity instanceof Infantry || usesSoloPilot()) {
            // Set the crew size based on gunners, since all personnel are both gunners and
            // drivers
            entity.getCrew().setSize(nGunners);
        } else {
            // Crew size should be the total of the 3 types of crewmembers
            entity.getCrew().setSize(nCrew + nGunners + nDrivers);
        }
        entity.getCrew().setMissing(false, 0);
    }

    /**
     * Returns the appropriate list of personnel based on the entity type and the requested crew role.
     *
     * <p>If the entity is a tank or infantry unit, this method always returns the full crew, since those unit types
     * do not distinguish between driver and gunner roles.</p>
     *
     * <p>For all other entity types, the returned list depends on the {@code isDrivers} flag and the unit’s crew
     * configuration:</p>
     * <ul>
     *     <li>If {@code isDrivers} is {@code true}, the drivers list is returned.</li>
     *     <li>If the unit is effectively single-crew for this instance (i.e., {@link #getFullCrewSize()} returns
     *     {@code 1}), the drivers list is returned even if {@code isDrivers} is {@code false}. This avoids returning
     *     an empty gunner list for units that normally support multiple crew.</li>
     *     <li>Otherwise, the gunners list is returned as a new {@link ArrayList}, since gunners are stored
     *     internally as a {@link Set}.</li>
     * </ul>
     *
     * @param isTankOrInfantry {@code true} if the entity is a tank or infantry unit; when {@code true}, the
     *                         {@code isDrivers} flag is ignored
     * @param isDrivers        {@code true} to request the drivers list, {@code false} to request the gunners list
     *                         (unless overridden by single-crew behavior)
     *
     * @return a list of personnel appropriate to the entity type and requested role (never {@code null})
     */
    private List<Person> getCompositeCrew(boolean isTankOrInfantry, boolean isDrivers) {
        if (isTankOrInfantry) {
            return getCrew();
        } else {
            // if the unit is not always single crew, but in this instance is, the gunners list will be empty. In
            // such cases we instead want to return the drivers. Otherwise, we return the gunners (converted into an
            // ArrayList because they're currently stored as a Set).
            boolean isSingleCrewInThisInstance = getFullCrewSize() == 1;
            return isDrivers || isSingleCrewInThisInstance ? drivers : new ArrayList<>(gunners);
        }
    }

    /**
     * Puts a battle armor unit's troopers in its suits. Each person keeps the suit they wear while it can still be
     * worn, anyone else takes the free suit with the most armor, and temporary troopers fill the suits left over. Any
     * other suit that can be worn is left empty.
     *
     * @param battleArmor the unit's entity
     * @param trooperIds  the people able to fight, in the order they choose a suit
     *
     * @return how many temporary troopers were put in suits
     */
    private int seatBattleArmorTroopers(BattleArmor battleArmor, List<UUID> trooperIds) {
        List<Integer> usableSlots = new ArrayList<>();
        for (int slot = BattleArmor.LOC_TROOPER_1; slot <= battleArmor.getSquadSize(); slot++) {
            if (isBattleArmorSuitOperable(slot)) {
                usableSlots.add(slot);
            }
        }
        // the suits with the most armor first, so nobody is put in a stripped suit while a good one is free
        usableSlots.sort(Comparator.comparingInt((Integer slot) -> battleArmor.getArmorForReal(slot)).reversed());

        List<Integer> wornSlots = trooperSlots.seat(trooperIds, usableSlots);
        int tempTroopersLeft = getCampaign().getCampaignOptions().get(CampaignOption.USE_BLOB_BATTLE_ARMOR)
                                     ? getTempCrewByPersonnelRole(PersonnelRole.BATTLE_ARMOUR) : 0;
        int tempTroopersSeated = 0;
        for (int slot : usableSlots) {
            if (wornSlots.contains(slot)) {
                battleArmor.setInternal(1, slot);
            } else if (tempTroopersSeated < tempTroopersLeft) {
                battleArmor.setInternal(1, slot);
                tempTroopersSeated++;
            } else {
                battleArmor.setInternal(0, slot);
            }
        }
        return tempTroopersSeated;
    }

    /**
     * @return which person wears which suit, for a battle armor unit
     */
    public TrooperSlots getTrooperSlots() {
        return trooperSlots;
    }

    /**
     * LAMs require a pilot that is cross-trained for meks and fighters
     */
    private void refreshLAMPilot() {
        Person pilot = getCommander();
        if (null == pilot) {
            entity.getCrew().setMissing(true, 0);
            entity.getCrew().setSize(0);
            if (entity.getCrew() instanceof LAMPilot lamPilot) {
                lamPilot.setHasNaturalAptitudeGunneryAero(false);
                lamPilot.setHasNaturalAptitudePilotingAero(false);
            }
            return;
        }

        SkillModifierData skillModifierData = pilot.getSkillModifierData();
        Familiarity familiarity = getCampaign().getCampaignOptions()
                                        .get(CampaignOption.CHASSIS_FAMILIARITY_MODE);
        int familiarityBonusPiloting = pilot.getChassisFamiliarityCombatBonus(familiarity, false);
        int familiarityBonusGunnery = pilot.getChassisFamiliarityCombatBonus(familiarity, true);

        int pilotingMek = 13;
        int gunneryMek = 13;
        int pilotingAero = 13;
        int gunneryAero = 13;
        int artillery = 13;

        if (pilot.hasSkill(SkillType.S_PILOT_MEK)) {
            pilotingMek = pilot.getSkill(SkillType.S_PILOT_MEK)
                                .getFinalSkillValue(skillModifierData, familiarityBonusPiloting);
        }
        if (pilot.hasSkill(SkillType.S_GUN_MEK)) {
            gunneryMek = pilot.getSkill(SkillType.S_GUN_MEK)
                               .getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
        }
        if (pilot.hasSkill(SkillType.S_PILOT_AERO)) {
            pilotingAero = pilot.getSkill(SkillType.S_PILOT_AERO)
                                 .getFinalSkillValue(skillModifierData, familiarityBonusPiloting);
        }
        if (pilot.hasSkill(S_GUN_AERO)) {
            gunneryAero = pilot.getSkill(S_GUN_AERO)
                                .getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
        }
        if (pilot.hasSkill(SkillType.S_ARTILLERY)) {
            artillery = pilot.getSkill(SkillType.S_ARTILLERY)
                              .getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
        }

        if (getCampaign().getCampaignOptions().isUseAdvancedMedical()) {
            pilotingMek += pilot.getInjuryModifiers(true);
            gunneryMek += pilot.getInjuryModifiers(false);
            pilotingAero += pilot.getInjuryModifiers(true);
            gunneryAero += pilot.getInjuryModifiers(false);
            artillery += pilot.getInjuryModifiers(false);
        }
        // The TO&E shows whichever mode the LAM is in, so record the familiarity shift for that mode's skills
        boolean isFighterMode = ((LandAirMek) entity).getConversionMode() == LandAirMek.CONV_MODE_FIGHTER;
        String displayedGunnerySkill = isFighterMode ? S_GUN_AERO : SkillType.S_GUN_MEK;
        String displayedPilotingSkill = isFighterMode ? SkillType.S_PILOT_AERO : SkillType.S_PILOT_MEK;
        int displayedGunnery = isFighterMode ? gunneryAero : gunneryMek;
        int displayedPiloting = isFighterMode ? pilotingAero : pilotingMek;
        int gunneryWithoutFamiliarity = pilot.hasSkill(displayedGunnerySkill) ?
                                              pilot.getSkill(displayedGunnerySkill).getFinalSkillValue(skillModifierData) :
                                              13;
        int pilotingWithoutFamiliarity = pilot.hasSkill(displayedPilotingSkill) ?
                                               pilot.getSkill(displayedPilotingSkill)
                                                     .getFinalSkillValue(skillModifierData) :
                                               13;
        if (getCampaign().getCampaignOptions().isUseAdvancedMedical()) {
            gunneryWithoutFamiliarity += pilot.getInjuryModifiers(false);
            pilotingWithoutFamiliarity += pilot.getInjuryModifiers(true);
        }
        recordFamiliarityShifts(0,
              displayedGunnery,
              gunneryWithoutFamiliarity,
              displayedPiloting,
              pilotingWithoutFamiliarity);

        LAMPilot crew = (LAMPilot) entity.getCrew();
        crew.setPiloting(Math.clamp(pilotingMek, 0, 8), crew.getCrewType().getPilotPos());
        crew.setGunnery(Math.clamp(gunneryMek, 0, 8), crew.getCrewType().getGunnerPos());
        crew.setPilotingAero(Math.clamp(pilotingAero, 0, 8));
        crew.setGunneryAero(Math.clamp(gunneryAero, 0, 8));
        entity.getCrew().setArtillery(Math.clamp(artillery, 0, 8), 0);
        entity.getCrew().setSize(1);
        entity.getCrew().setMissing(false, 0);

        crew.setHasNaturalAptitudeGunneryAero(hasNaturalAptitude(pilot, S_GUN_AERO));
        crew.setHasNaturalAptitudePilotingAero(hasNaturalAptitude(pilot, S_PILOT_AERO));
    }

    /**
     * Records how far the combat chassis familiarity bonus moved one entity crew slot's gunnery and piloting, after the
     * same 0-8 clamp the entity's crew uses.
     */
    private void recordFamiliarityShifts(int slot, int gunneryWithFamiliarity, int gunneryWithoutFamiliarity,
          int pilotingWithFamiliarity, int pilotingWithoutFamiliarity) {
        if ((slot < 0) || (slot >= familiarityGunneryShifts.length)) {
            return;
        }
        familiarityGunneryShifts[slot] = Math.clamp(gunneryWithFamiliarity, 0, 8) -
                                               Math.clamp(gunneryWithoutFamiliarity, 0, 8);
        familiarityPilotingShifts[slot] = Math.clamp(pilotingWithFamiliarity, 0, 8) -
                                                Math.clamp(pilotingWithoutFamiliarity, 0, 8);
    }

    private static int getFamiliarityShift(int[] shifts, int slot) {
        return ((slot >= 0) && (slot < shifts.length)) ? shifts[slot] : 0;
    }

    /**
     * The entity crew's gunnery without the combat chassis familiarity bonus. The entity's crew carries the bonus so
     * MegaMek uses it, but showing it in the TOE confused players, so the TOE shows this instead.
     *
     * @return the crew's gunnery as MegaMek reports it, less any chassis familiarity bonus
     *
     * @author Illiani
     * @since 0.51.01
     */
    public int getCrewGunneryWithoutFamiliarity() {
        Crew crew = entity.getCrew();
        return crew.getGunnery() - getFamiliarityShift(familiarityGunneryShifts, crew.getCurrentGunnerIndex());
    }

    /**
     * The entity crew's piloting without the combat chassis familiarity bonus. See
     * {@link #getCrewGunneryWithoutFamiliarity()}.
     *
     * @return the crew's piloting as MegaMek reports it, less any chassis familiarity bonus
     *
     * @author Illiani
     * @since 0.51.01
     */
    public int getCrewPilotingWithoutFamiliarity() {
        Crew crew = entity.getCrew();
        return crew.getPiloting() - getFamiliarityShift(familiarityPilotingShifts, crew.getCurrentPilotIndex());
    }

    private void assignCommandConsoleSeat(@Nullable Person person, int slot, String gunType, String driveType) {
        if ((person != null) && person.getStatus().isActive()
                  && person.hasSkill(gunType) && person.hasSkill(driveType)) {
            assignToCrewSlot(person, slot, gunType, driveType);
        } else {
            Crew crew = entity.getCrew();
            crew.setName("", slot);
            crew.setNickname("", slot);
            crew.setExternalIdAsString("-1", slot);
            crew.setMissing(true, slot);
        }
    }

    /**
     * Sets the values of a slot in the entity crew for the indicated person.
     */
    private void assignToCrewSlot(Person person, int slot, String gunType, String driveType) {
        SkillModifierData skillModifierData = person.getSkillModifierData();

        Familiarity familiarity = getCampaign().getCampaignOptions()
                                        .get(CampaignOption.CHASSIS_FAMILIARITY_MODE);
        // The campaign restores console seats before the occupants' own unit references have been resolved.
        Entity chassis = hasMekCommandConsole() ? entity : person.getEntityFromUnit();
        int familiarityBonusPiloting = person.getChassisFamiliarityCombatBonus(familiarity, chassis, false);
        int familiarityBonusGunnery = person.getChassisFamiliarityCombatBonus(familiarity, chassis, true);

        entity.getCrew().setName(person.getFullTitle(), slot);
        entity.getCrew().setNickname(person.getCallsign(), slot);
        entity.getCrew().setGender(person.getGender(), slot);
        entity.getCrew().setClanPilot(person.isClanPersonnel(), slot);
        if (ArmorKitCatalog.canWearIssuedKit(entity)) {
            entity.getCrew().setArmorKitName(person.getArmorKitName(), slot);
        }
        entity.getCrew().setPortrait(person.getPortrait().clone(), slot);
        entity.getCrew().setHits(person.getTotalInjurySeverity(), slot);
        int gunnery = 7;
        int artillery = 7;
        int piloting = 8;
        // The same values without the chassis familiarity bonus, so the TO&E can show the crew's own skills
        int gunneryWithoutFamiliarity = 7;
        int pilotingWithoutFamiliarity = 8;
        if (person.hasSkill(gunType)) {
            Skill gunnerySkill = person.getSkill(gunType);
            gunnery = gunnerySkill.getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
            gunneryWithoutFamiliarity = gunnerySkill.getFinalSkillValue(skillModifierData);
        }
        if (getCampaign().getCampaignOptions().isUseAdvancedMedical()) {
            gunnery += person.getInjuryModifiers(false);
            gunneryWithoutFamiliarity += person.getInjuryModifiers(false);
        }
        if (person.hasSkill(driveType)) {
            Skill drivingSkill = person.getSkill(driveType);
            piloting = drivingSkill.getFinalSkillValue(skillModifierData, familiarityBonusPiloting);
            pilotingWithoutFamiliarity = drivingSkill.getFinalSkillValue(skillModifierData);
        }
        recordFamiliarityShifts(slot, gunnery, gunneryWithoutFamiliarity, piloting, pilotingWithoutFamiliarity);
        if (person.hasSkill(SkillType.S_ARTILLERY) &&
                  person.getSkill(SkillType.S_ARTILLERY)
                        .getFinalSkillValue(skillModifierData, familiarityBonusGunnery) < artillery) {
            artillery = person.getSkill(SkillType.S_ARTILLERY)
                              .getFinalSkillValue(skillModifierData, familiarityBonusGunnery);
        }
        entity.getCrew().setPiloting(Math.clamp(piloting, 0, 8), slot);
        entity.getCrew().setGunnery(Math.clamp(gunnery, 0, 8), slot);
        // also set RPG gunnery skills in case present in game options
        entity.getCrew().setGunneryL(Math.clamp(gunnery, 0, 8), slot);
        entity.getCrew().setGunneryM(Math.clamp(gunnery, 0, 8), slot);
        entity.getCrew().setGunneryB(Math.clamp(gunnery, 0, 8), slot);
        entity.getCrew().setArtillery(Math.clamp(artillery, 0, 8), slot);
        entity.getCrew().setToughness(person.getAdjustedToughness(), slot);
        updateCrewNaturalAptitudes(entity.getCrew(), slot, person, gunType, driveType);
        updateCrewSmallArms(entity.getCrew(), slot, person);

        entity.getCrew().setExternalIdAsString(person.getId().toString(), slot);
        entity.getCrew().setMissing(false, slot);
    }

    /**
     * Resets the engineer assignment for this unit based on its current crew.
     *
     * <p>This method recalculates which {@link Person} should be considered the unit's engineer. The logic depends
     * on unit type:</p>
     * <ul>
     *     <li>If the unit is not self-crewed, the method exits with no changes.</li>
     *     <li>If the unit is infantry:
     *         <ul>
     *             <li>Unmanned infantry has no engineer.</li>
     *             <li>Otherwise, the engineer is chosen from active crew using
     *             {@link Person#outRanksUsingSkillTiebreaker} to pick the most qualified.</li>
     *         </ul>
     *     </li>
     *     <li>For all other entities:
     *         <ul>
     *             <li>If the vessel crew is empty, there is no engineer.</li>
     *             <li>Otherwise, the engineer is chosen from the vessel crew using the same ranking logic.</li>
     *         </ul>
     *     </li>
     * </ul>
     *
     * <p>A vessel's engineer is flagged with {@link Person#setEngineer(boolean)}, and the flag is cleared from the
     * previous engineer. Infantry's engineer is not flagged: the flag shares the engineer's minutes with the whole
     * crew, which suits a vessel crew working as one team but not a support platoon whose techs each look after their
     * own units.</p>
     *
     * <p>After selecting the engineer (or determining that none exists), the method updates all scheduled
     * maintenance tasks:</p>
     *
     * <ul>
     *     <li>If an engineer is present, all ongoing part tasks are reassigned to that engineer.</li>
     *     <li>If no engineer exists:
     *         <ul>
     *             <li>Any active mothballing is cancelled.</li>
     *             <li>All ongoing part tasks are cancelled.</li>
     *         </ul>
     *     </li>
     * </ul>
     *
     * <p>This ensures that engineering workloads always match the current crew state and avoids leaving tasks
     * assigned to invalid or nonexistent personnel.</p>
     */
    public void resetEngineer() {
        if (!isSelfCrewed()) {
            // A unit that is not self-crewed has no engineer. This matters for conventional infantry, which may have
            // picked one up while they were maintaining themselves before Techs were made responsible for them
            clearEngineer();
            return;
        }

        if (engineer != null) {
            engineer.setEngineer(false);
        }
        engineer = null; // Unassign engineer

        if (getEntity() instanceof Infantry) {
            if (isUnmanned()) {
                engineer = null;
            } else {
                engineer = selectEngineer(getActiveCrew());
            }
        } else {
            if (vesselCrew.isEmpty()) {
                engineer = null;
            } else {
                engineer = selectEngineer(getVesselCrew());
            }
        }

        if (engineer != null) {
            // Flagging infantry's engineer would give every trooper the engineer's minutes, so a support platoon's
            // techs would lose their day whenever the ranking tech worked on their own units (#10654)
            boolean isVesselEngineer = !(getEntity() instanceof Infantry);
            engineer.setEngineer(isVesselEngineer);
            // change reference for any scheduled tasks
            for (IPartWork scheduledWork : getScheduledWork()) {
                scheduledWork.setTech(engineer);
            }
            // a refit in progress is worked by the engineer too; otherwise the old engineer's name stays on it and
            // the new engineer is refused as "another team"
            if (refit != null) {
                refit.setTech(engineer);
            }
        } else {
            // cancel any mothballing if this happens
            if (isMothballing()) {
                mothballTime = 0;
            }
            // cancel any scheduled tasks
            for (IPartWork scheduledWork : getScheduledWork()) {
                scheduledWork.cancelAssignment(true);
            }
        }
    }

    /**
     * Picks the highest-ranked crew member who is actually serving aboard this unit. A crew list can still hold someone
     * who has since left, for example a crew member who retired in an older version of MekHQ, and such a person must
     * not become the engineer.
     *
     * @param crew the crew members to choose from
     *
     * @return the chosen engineer, or {@code null} if nobody in the crew is serving aboard
     */
    private @Nullable Person selectEngineer(List<Person> crew) {
        final CampaignOptions campaignOptions = campaign.getCampaignOptions();
        final boolean isClanCampaign = campaign.getPlayerForce().isClanForce();
        final LocalDate today = campaign.getLocalDate();

        Person chosenEngineer = null;
        int departedCrewCount = 0;
        for (Person person : crew) {
            if (!isServingAboard(person)) {
                departedCrewCount++;
                continue;
            }

            if ((chosenEngineer == null)
                      || person.outRanksUsingSkillTiebreaker(campaignOptions, isClanCampaign, today, chosenEngineer)) {
                chosenEngineer = person;
            }
        }

        if (departedCrewCount > 0) {
            LOGGER.debug("[Engineer] {}: {} listed crew member(s) no longer serve aboard and cannot be the engineer",
                  getName(), departedCrewCount);
        }
        return chosenEngineer;
    }

    /**
     * @param person a person on this unit's crew list
     *
     * @return {@code true} if the person is assigned to this unit
     */
    private boolean isServingAboard(Person person) {
        Unit personUnit = person.getUnit();
        if (personUnit == null) {
            return false;
        }

        // Matched by id, not equals(): while a campaign loads, a person's unit is a placeholder of another class until
        // their references are fixed, and the engineer is chosen before then. Failing that match left a ship with no
        // engineer, which cancelled its activation or mothballing and its scheduled repairs on every load.
        return (personUnit == this) || ((id != null) && id.equals(personUnit.getId()));
    }

    /**
     * @return the parts and pod spaces on this unit that have a tech assigned
     */
    private List<IPartWork> getScheduledWork() {
        List<IPartWork> scheduledWork = new ArrayList<>();
        for (Part part : getParts()) {
            if (part.isBeingWorkedOn()) {
                scheduledWork.add(part);
            }
        }
        for (PodSpace pod : podSpace) {
            if (pod.isBeingWorkedOn()) {
                scheduledWork.add(pod);
            }
        }
        return scheduledWork;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public int getAeroCrewNeeds() {
        return Compute.getAeroCrewNeeds(entity);
    }

    public int getFullCrewSize() {
        if (isGunneryCoveredByDniDriver()) {
            return Compute.getFullCrewSize(entity) - Compute.getTotalGunnerNeeds(entity);
        }
        return Compute.getFullCrewSize(entity);
    }

    /**
     * Whether this vehicle's driver handles its gunnery through a Direct Neural Interface, so it needs no gunners.
     *
     * <p>This holds when the unit is a vehicle and one of its drivers carries a VDNI or Buffered VDNI implant that the
     * campaign's neural interface setting lets work in this vehicle: under Pilot Abilities Only the implant alone is
     * enough, while under Full Tracking the vehicle must also carry the DNI Cockpit Modification. Non-gunner seats
     * (communications, MASH, field kitchen, extra crew seats) still need crew.</p>
     *
     * @return {@code true} if the vehicle's gunner seats are covered by its DNI-linked driver
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean isGunneryCoveredByDniDriver() {
        if (!(entity instanceof Tank) || (campaign == null)) {
            return false;
        }

        NeuralInterfaceMode neuralInterfaceMode = NeuralInterfaceMode.from(campaign.getGameOptions());
        if (!neuralInterfaceMode.isOn()) {
            return false;
        }

        boolean hasDniDriver = drivers.stream().anyMatch(driver -> {
            PersonnelOptions options = driver.getOptions();
            return options.booleanOption(OptionsConstants.MD_VDNI) || options.booleanOption(OptionsConstants.MD_BVDNI);
        });

        return neuralInterfaceMode.grantsBenefit(hasDniDriver, entity.hasDNICockpitMod());
    }

    public int getTotalDriverNeeds() {
        return Compute.getTotalDriverNeeds(entity);
    }

    /**
     * Compute the number of generic space/vehicle crew (e.g. not driver, gunner, or navigator)
     *
     * @return The number of generic crew required
     */
    public int getTotalCrewNeeds() {
        int nav = 0;
        if (entity instanceof SmallCraft || entity instanceof Jumpship) {
            if (entity instanceof Jumpship && !(entity instanceof SpaceStation)) {
                nav = 1;
            }
            return getFullCrewSize() - getTotalDriverNeeds() - getTotalGunnerNeeds() - nav;
        }

        return getFullCrewSize() - getTotalDriverNeeds() - getTotalGunnerNeeds();
    }

    public boolean canTakeMoreDrivers() {
        int nDrivers = drivers.size();
        return nDrivers < getTotalDriverNeeds();
    }

    public boolean needsMoreDrivers() {
        int nDrivers = drivers.size() + getTempDrivers();
        return nDrivers < getTotalDriverNeeds();
    }

    /**
     * Not to be confused with vehicle drivers
     */
    private int getTempDrivers() {
        if (isConventionalInfantry()) {
            return getTempCrewByPersonnelRole(PersonnelRole.SOLDIER);
        } else if (isBattleArmor()) {
            return getTempCrewByPersonnelRole(PersonnelRole.BATTLE_ARMOUR);
        }
        return 0;
    }

    public boolean canTakeMoreVesselCrew() {
        int nCrew = vesselCrew.size();
        return nCrew < getTotalCrewNeeds();
    }

    public boolean canTakeNavigator() {
        return hasNavigatorSeat() && (navigator == null);
    }

    /**
     * @return {@code true} if this unit has a navigator seat, filled or not: a JumpShip or WarShip, but not a space
     *       station
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean hasNavigatorSeat() {
        return entity instanceof Jumpship && !(entity instanceof SpaceStation);
    }

    public boolean canTakeTechOfficer() {
        return (techOfficer == null) && hasTechOfficerSeat();
    }

    /**
     * Whether this unit has a seat held in the {@code techOfficer} field, filled or not. That is a cockpit tech
     * officer position, or, on a vehicle with a working command console, the console's secondary commander.
     *
     * @return {@code true} if this unit has a tech officer or console commander seat
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean hasTechOfficerSeat() {
        return (entity.getCrew().getCrewType().getTechPos() >= 0)
                     // Use techOfficer field for secondary commander
                     || ((entity instanceof Tank) && entity.hasWorkingMisc(MiscType.F_COMMAND_CONSOLE));
    }

    public boolean canTakeTech() {
        return isUnmaintained() && !isSelfCrewed();
    }

    // TODO : Switch similar tables in person to use this one instead
    public String determineUnitTechSkillType() {
        if ((entity instanceof Mek) || (entity instanceof ProtoMek) || (entity instanceof HandheldWeapon)) {
            return SkillType.S_TECH_MEK;
        } else if (entity instanceof BattleArmor) {
            return SkillType.S_TECH_BA;
        } else if (entity instanceof Tank || entity instanceof AbstractBuildingEntity
                         || (isConventionalInfantry() && !isSelfMaintainedInfantry())) {
            return SkillType.S_TECH_VEHICLE;
        } else if ((entity instanceof Dropship) || (entity instanceof Jumpship)) {
            return SkillType.S_TECH_VESSEL;
        } else if ((entity instanceof Aero)) {
            return SkillType.S_TECH_AERO;
        } else {
            return "";
        }
    }

    public boolean canTakeMoreGunners() {
        int nGunners = gunners.size();
        return nGunners < getTotalGunnerNeeds();
    }

    public boolean needsMoreGunners() {
        int nGunners = gunners.size() + getTempGunners();
        return nGunners < getTotalGunnerNeeds();
    }

    private int getTempGunners() {
        if (isConventionalInfantry()) {
            return getTempCrewByPersonnelRole(PersonnelRole.SOLDIER);
        } else if (isBattleArmor()) {
            return getTempCrewByPersonnelRole(PersonnelRole.BATTLE_ARMOUR);
        }
        return 0;
    }

    public int getTotalGunnerNeeds() {
        if (isGunneryCoveredByDniDriver()) {
            return 0;
        }
        return Compute.getTotalGunnerNeeds(entity);
    }

    public boolean usesSoloPilot() {
        // return Compute.getFullCrewSize(entity) == 1;
        // Taharqa: I dont think we should do it based on computed size, but whether the unit logically is the type
        // of unit that has only one pilot. This is partly because there may be some vees that only have one pilot
        // and this is also a problem for BA units with only one active suit
        if (entity instanceof SmallCraft || entity instanceof Jumpship) {
            return false;
        }

        boolean isMekOrProtoMek = (entity instanceof Mek) || (entity instanceof ProtoMek);
        boolean isSelectAero = (entity instanceof Aero) && !(entity instanceof ConvFighter);

        // We need to compute the full crew size here as some conventional fighters are single crew and others are
        // not. Support Vehicles in general are a bit of a mess with a lot of rules exceptions. This special clause
        // *is* necessary, even with the position equality check prior to the return value.
        boolean isSmallConventionalCraft = entity instanceof ConvFighter && Compute.getFullCrewSize(entity) == 1;

        if (isMekOrProtoMek || isSelectAero || isSmallConventionalCraft) {
            // This is a final check to catch any special cases, for example Tripod 'Meks
            return entity.getCrew().getCrewType().getPilotPos() == entity.getCrew().getCrewType().getGunnerPos();
        }

        return false;
    }

    public boolean usesSoldiers() {
        return entity instanceof Infantry;
    }

    /**
     * Logs and reports a crew/tech assignment that was rejected because {@code person} is not at the same effective
     * location as this unit, so the failure is visible to the player instead of only in the log.
     */
    private void reportAssignmentBlockedByLocation(Person person, String role) {
        LOGGER.warn("Cannot assign {} as {} of {}: not at the same location", person.getFullName(), role, getName());
        getCampaign().addReport(TECHNICAL,
              getFormattedTextAt(RESOURCE_BUNDLE, "Unit.assignmentBlockedByLocation.text",
                    person.getHyperlinkedFullTitle(), role, getName()));
    }

    /**
     * Reports whether this unit has an empty seat for a real crew member of the given role, counting temporary
     * ("blob") crew as filling seats. Call it before the person is added.
     *
     * <p>Vessel roles each have their own seats and their own temp crew, so they are checked per position. Every
     * other role is checked against the whole unit, because a vehicle's temp crew are one pool shared by its driver,
     * gunner and crew seats rather than tied to any one of them.</p>
     *
     * @param role the role of the seat being filled, or {@code null} to check the whole unit
     *
     * @return {@code true} if a seat is free, so assigning someone must not release a temp crew member
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean hasFreeSeatFor(final @Nullable PersonnelRole role) {
        if (role == PersonnelRole.VESSEL_PILOT) {
            return drivers.size() + getTempCrewByPersonnelRole(role) < getTotalDriverNeeds();
        } else if (role == PersonnelRole.VESSEL_GUNNER) {
            return gunners.size() + getTempCrewByPersonnelRole(role) < getTotalGunnerNeeds();
        } else if (role == PersonnelRole.VESSEL_CREW) {
            return vesselCrew.size() + getTempCrewByPersonnelRole(role) < getTotalCrewNeeds();
        }
        return getTotalCrewSize() < getFullCrewSize();
    }

    /**
     * Releases a single temporary ("blob") crew member of the given role when a real {@link Person} took a seat that
     * was already filled, so the unit is not left with more crew than seats, then refreshes the unit's crew state.
     *
     * @param role        the temp crew role to release; when {@code null} or when no temp crew of that role is present,
     *                    the crew state is simply refreshed
     * @param hadFreeSeat whether the unit had an empty seat before the person was added (see
     *                    {@link #hasFreeSeatFor(PersonnelRole)}); when {@code true} the person filled it and no temp
     *                    crew is released
     */
    private void releaseTempCrewForAssignedRole(final @Nullable PersonnelRole role, final boolean hadFreeSeat) {
        final int currentTempCrew = (role == null) ? 0 : getTempCrewByPersonnelRole(role);
        if (!hadFreeSeat && currentTempCrew > 0) {
            // setTempCrew() also refreshes the unit's crew state via resetPilotAndEntity()
            setTempCrew(role, currentTempCrew - 1);
        } else {
            resetPilotAndEntity();
        }
    }

    public void addDriver(Person p) {
        addDriver(p, false);
    }

    public void addDriver(Person person, boolean useTransfers) {
        Objects.requireNonNull(person);

        if (!LocationUtils.areSameEffectiveLocation(this, person)) {
            reportAssignmentBlockedByLocation(person, "driver");
            return;
        }
        ensurePersonIsRegistered(person);
        final PersonnelRole driverRole = getDriverRole();
        final boolean hadFreeSeat = hasFreeSeatFor(driverRole);
        drivers.add(person);
        person.setUnit(this);
        releaseTempCrewForAssignedRole(driverRole, hadFreeSeat);
        if (useTransfers) {
            AssignmentLogger.reassignedTo(person, getCampaign().getLocalDate(), getName());
        } else {
            AssignmentLogger.assignedTo(person, getCampaign().getLocalDate(), getName());
        }
        UnitLogger.assignedCrew(this, getCampaign().getLocalDate(), person.getFullName());
        MekHQ.triggerEvent(new PersonCrewAssignmentEvent(campaign, person, this));
    }

    public void addGunner(Person p) {
        addGunner(p, false);
    }

    public void addGunner(Person person, boolean useTransfers) {
        Objects.requireNonNull(person);

        if (!LocationUtils.areSameEffectiveLocation(this, person)) {
            reportAssignmentBlockedByLocation(person, "gunner");
            return;
        }
        ensurePersonIsRegistered(person);
        final PersonnelRole gunnerRole = getGunnerRole();
        final boolean hadFreeSeat = hasFreeSeatFor(gunnerRole);
        gunners.add(person);
        person.setUnit(this);
        releaseTempCrewForAssignedRole(gunnerRole, hadFreeSeat);
        if (useTransfers) {
            AssignmentLogger.reassignedTo(person, getCampaign().getLocalDate(), getName());
        } else {
            AssignmentLogger.assignedTo(person, getCampaign().getLocalDate(), getName());
        }
        UnitLogger.assignedCrew(this, getCampaign().getLocalDate(), person.getFullName());
        MekHQ.triggerEvent(new PersonCrewAssignmentEvent(campaign, person, this));
    }

    public void addVesselCrew(Person p) {
        addVesselCrew(p, false);
    }

    public void addVesselCrew(Person person, boolean useTransfers) {
        Objects.requireNonNull(person);

        if (!LocationUtils.areSameEffectiveLocation(this, person)) {
            reportAssignmentBlockedByLocation(person, "vessel crew");
            return;
        }
        ensurePersonIsRegistered(person);
        final PersonnelRole crewRole = (entity instanceof Aero && !(entity instanceof ConvFighter)) ?
                                             PersonnelRole.VESSEL_CREW :
                                             getDriverRole();
        final boolean hadFreeSeat = hasFreeSeatFor(crewRole);
        vesselCrew.add(person);
        person.setUnit(this);
        releaseTempCrewForAssignedRole(crewRole, hadFreeSeat);
        if (useTransfers) {
            AssignmentLogger.reassignedTo(person, getCampaign().getLocalDate(), getName());
        } else {
            AssignmentLogger.assignedTo(person, getCampaign().getLocalDate(), getName());
        }
        UnitLogger.assignedCrew(this, getCampaign().getLocalDate(), person.getFullName());
        MekHQ.triggerEvent(new PersonCrewAssignmentEvent(campaign, person, this));
    }

    /**
     * Takes a vessel tech aboard as crew so they can mothball or activate this unit. A tech holding a seat in a support
     * carrier is released from it, but only once they are known to be at this unit's location, so a refused transfer
     * leaves that seat intact. A tech who crews any other unit is refused.
     *
     * @param tech the tech to take aboard
     *
     * @return {@code true} if the tech is part of this unit's crew afterwards
     */
    public boolean takeAboardVesselTech(Person tech) {
        if (getCrew().contains(tech)) {
            return true;
        }

        if (!LocationUtils.areSameEffectiveLocation(this, tech)) {
            reportAssignmentBlockedByLocation(tech, "vessel crew");
            return false;
        }

        Unit techUnit = tech.getUnit();
        if ((techUnit != null) && techUnit.isCarrier()) {
            techUnit.remove(tech, false);
        } else if (techUnit != null) {
            LOGGER.warn("{} already crews {}", tech.getFullTitle(), techUnit.getName());
            return false;
        }

        addVesselCrew(tech, true);
        return getCrew().contains(tech);
    }

    public void setNavigator(Person p) {
        setNavigator(p, false);
    }

    public void setNavigator(Person person, boolean useTransfers) {
        Objects.requireNonNull(person);

        if (!LocationUtils.areSameEffectiveLocation(this, person)) {
            reportAssignmentBlockedByLocation(person, "navigator");
            return;
        }
        ensurePersonIsRegistered(person);
        navigator = person;
        person.setUnit(this);
        resetPilotAndEntity();
        if (useTransfers) {
            AssignmentLogger.reassignedTo(person, getCampaign().getLocalDate(), getName());
        } else {
            AssignmentLogger.assignedTo(person, getCampaign().getLocalDate(), getName());
        }
        UnitLogger.assignedCrew(this, getCampaign().getLocalDate(), person.getFullName());
        MekHQ.triggerEvent(new PersonCrewAssignmentEvent(campaign, person, this));
    }

    public boolean isTechOfficer(@Nullable Person p) {
        return (techOfficer != null) && techOfficer.equals(p);
    }

    public void setTechOfficer(Person p) {
        setTechOfficer(p, false);
    }

    public void setTechOfficer(Person person, boolean useTransfers) {
        Objects.requireNonNull(person);

        if (!LocationUtils.areSameEffectiveLocation(this, person)) {
            reportAssignmentBlockedByLocation(person, "tech officer");
            return;
        }
        ensurePersonIsRegistered(person);
        techOfficer = person;
        person.setUnit(this);
        resetPilotAndEntity();
        if (useTransfers) {
            AssignmentLogger.reassignedTo(person, getCampaign().getLocalDate(), getName());
        } else {
            AssignmentLogger.assignedTo(person, getCampaign().getLocalDate(), getName());
        }
        UnitLogger.assignedCrew(this, getCampaign().getLocalDate(), person.getFullName());
        MekHQ.triggerEvent(new PersonCrewAssignmentEvent(campaign, person, this));
    }

    public void setTech(Person person) {
        Objects.requireNonNull(person);

        if (!LocationUtils.areSameEffectiveLocation(this, person)) {
            reportAssignmentBlockedByLocation(person, "tech");
            return;
        }
        if (null != tech) {
            LOGGER.warn("New tech assigned {} without removing previous tech {}", person.getFullName(), tech);
        }
        ensurePersonIsRegistered(person);
        tech = person;
        person.addTechUnit(this);
        AssignmentLogger.assignedTo(person, getCampaign().getLocalDate(), getName());
        UnitLogger.assignedTech(this, getCampaign().getLocalDate(), person.getFullName());
        MekHQ.triggerEvent(new PersonTechAssignmentEvent(person, this));
    }

    public void removeTech() {
        removeTech(true);
    }

    /**
     * Removes this unit's assigned technician, if it has one.
     *
     * @param log whether to record the removal in the technician's own assignment log. Pass {@code false} where the
     *            caller records the person's side of the move itself, such as {@link #remove(Person, boolean)}, so that
     *            the removal is not logged twice. The unit's own crew log records the removal either way.
     */
    public void removeTech(final boolean log) {
        if (tech != null) {
            Person originalTech = tech;
            tech.removeTechUnit(this);
            tech = null;
            UnitLogger.removedTech(this, getCampaign().getLocalDate(), originalTech.getFullName());
            if (log) {
                AssignmentLogger.removedFrom(originalTech, getCampaign().getLocalDate(), getName());
            }
            MekHQ.triggerEvent(new PersonTechAssignmentEvent(originalTech, null));
        }
    }

    private void ensurePersonIsRegistered(final Person person) {
        Objects.requireNonNull(person);
        Campaign campaign1 = getCampaign();
        final UUID id1 = person.getId();
        if (campaign1.getPlayerForce().getHumanResources().getPerson(id1) == null) {
            getCampaign().getPlayerForce().getHumanResources().recruitPerson(getCampaign(), person, person.getPrisonerStatus(), true, false, true);
            LOGGER.debug("The person {} added this unit {}, was not in the campaign.", person.getFullName(), getName());
        }
    }

    public void addPilotOrSoldier(final Person person) {
        addPilotOrSoldier(person, false);
    }

    public void addPilotOrSoldier(final Person person, final boolean useTransfers) {
        addPilotOrSoldier(person, null, useTransfers);
    }

    public void addPilotOrSoldier(final Person person, final @Nullable Unit oldUnit, final boolean useTransfers) {
        addPilotOrSoldier(person, oldUnit, useTransfers, false);
    }

    public boolean hasMekCommandConsole() {
        return (entity instanceof Mek) && (entity.getCrew() != null)
                     && (entity.getCrew().getCrewType() == COMMAND_CONSOLE);
    }

    public @Nullable Person getCommandConsolePilot() {
        return hasMekCommandConsole() && !drivers.isEmpty() && !consoleOperatorOnly ? drivers.getFirst() : null;
    }

    public @Nullable Person getConsoleOperator() {
        if (!hasMekCommandConsole() || drivers.isEmpty()) {
            return null;
        }
        return (drivers.size() == 2 || consoleOperatorOnly) ? drivers.getLast() : null;
    }

    /** Assigns the second seat even when the pilot has not been assigned yet. */
    public void addConsoleOperator(Person person, @Nullable Unit oldUnit, boolean useTransfers) {
        if (!hasMekCommandConsole() || (getConsoleOperator() != null)) {
            throw new IllegalStateException("No open 'Mek command console operator seat");
        }
        addPilotOrSoldier(person, oldUnit, useTransfers, true);
    }

    /** Changes seats without removing crew from their unit or recording a transfer. */
    public void swapCommandConsoleSeats() {
        if (!hasMekCommandConsole() || drivers.isEmpty()) {
            throw new IllegalStateException("No 'Mek command console crew to swap");
        }
        if (drivers.size() == 1) {
            consoleOperatorOnly = !consoleOperatorOnly;
        } else {
            Collections.swap(drivers, 0, 1);
        }
        resetPilotAndEntity();
        for (Person driver : drivers) {
            MekHQ.triggerEvent(new PersonCrewAssignmentEvent(campaign, driver, this));
        }
    }

    private void addPilotOrSoldier(final Person person, final @Nullable Unit oldUnit, final boolean useTransfers,
          final boolean consoleOperator) {
        Objects.requireNonNull(person);

        if (!LocationUtils.areSameEffectiveLocation(this, person)) {
            reportAssignmentBlockedByLocation(person, "pilot/soldier");
            return;
        }
        ensurePersonIsRegistered(person);
        final PersonnelRole seatRole = getDriverRole();
        final boolean hadFreeSeat = hasFreeSeatFor(seatRole);
        if (hasMekCommandConsole() && consoleOperatorOnly) {
            drivers.addFirst(person);
            consoleOperatorOnly = false;
        } else {
            consoleOperatorOnly = consoleOperator && drivers.isEmpty();
            drivers.add(person);
        }
        // Multi-crew cockpits should not set the pilot to the gunner position
        if (entity.getCrew().getCrewType().getPilotPos() == entity.getCrew().getCrewType().getGunnerPos()) {
            gunners.add(person);
        }
        person.setUnit(this);

        // Replace one temp crew member only if the real Person took a seat that was already filled. The temp crew
        // released are those of the seat, not of the person's primary role: someone who serves here through their
        // secondary role still replaces one of this unit's temp crew.
        releaseTempCrewForAssignedRole(seatRole, hadFreeSeat);

        if (useTransfers) {
            AssignmentLogger.reassignedTo(person, getCampaign().getLocalDate(), getName());
            Campaign campaign1 = getCampaign();
            Campaign campaign2 = getCampaign();
            AssignmentLogger.reassignedTOEFormation(getCampaign(),
                  person,
                  getCampaign().getLocalDate(),
                  campaign2.getPlayerForce().getFormationFor(oldUnit),
                  campaign1.getPlayerForce().getFormationFor(this));
        } else {
            AssignmentLogger.assignedTo(person, getCampaign().getLocalDate(), getName());
            Campaign campaign1 = getCampaign();
            AssignmentLogger.addedToTOEFormation(getCampaign(),
                  person,
                  getCampaign().getLocalDate(),
                  campaign1.getPlayerForce().getFormationFor(this));
        }
        UnitLogger.assignedCrew(this, getCampaign().getLocalDate(), person.getFullName());
        MekHQ.triggerEvent(new PersonCrewAssignmentEvent(campaign, person, this));
    }

    /**
     * @param person the person to remove. If this is null we return immediately without parsing.
     * @param log    whether to log the removal
     */
    public void remove(final @Nullable Person person, final boolean log) {
        if (person == null) {
            return;
        }

        ensurePersonIsRegistered(person);
        if (person.equals(tech)) {
            // the trailing 'log' block below records this person's side of the removal, so do not log it twice
            removeTech(false);
        }

        boolean wasCrew = false;

        if (this.equals(person.getUnit())) {
            wasCrew = true;
            person.setUnit(null);
        }
        if (hasMekCommandConsole() && drivers.contains(person)) {
            consoleOperatorOnly = (drivers.size() == 2) && person.equals(drivers.getFirst());
        }
        wasCrew |= drivers.remove(person);
        wasCrew |= gunners.remove(person);
        wasCrew |= vesselCrew.remove(person);
        if (person.equals(navigator)) {
            wasCrew = true;
            navigator = null;
        }

        if (person.equals(techOfficer)) {
            wasCrew = true;
            techOfficer = null;
        }

        if (person.equals(engineer)) {
            wasCrew = true;
            person.setEngineer(false);
            engineer = null;
        }

        if (wasCrew) {
            trooperSlots.release(person.getId());
            resetPilotAndEntity();
            // the departure is part of the unit's service history whether or not the person's own logs record it, as
            // a transfer still leaves this unit without that crew member
            UnitLogger.removedCrew(this, getCampaign().getLocalDate(), person.getFullName());
            MekHQ.triggerEvent(new PersonCrewAssignmentEvent(campaign, person, this));
        }

        if (log) {
            AssignmentLogger.removedFrom(person, getCampaign().getLocalDate(), getName());
            Campaign campaign1 = getCampaign();
            AssignmentLogger.removedFromTOEFormation(getCampaign(),
                  person,
                  getCampaign().getLocalDate(),
                  campaign1.getPlayerForce().getFormationFor(this));
        }
    }

    /**
     * Finds the crew seat a person holds in this unit.
     *
     * @param person the person to look for
     *
     * @return the seat they hold, or {@code null} if they do not crew this unit
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable CrewSeat getCrewSeat(final @Nullable Person person) {
        if (person == null) {
            return null;
        }

        if (person.equals(techOfficer)) {
            return CrewSeat.TECH_OFFICER;
        }

        if (person.equals(navigator)) {
            return CrewSeat.NAVIGATOR;
        }

        // addPilotOrSoldier puts the person in both lists whenever the cockpit has one position for both jobs
        boolean isDriver = drivers.contains(person);
        boolean isGunner = gunners.contains(person);
        if (isDriver && isGunner) {
            if (hasMekCommandConsole()) {
                return person.equals(getConsoleOperator()) ? CrewSeat.CONSOLE_OPERATOR : CrewSeat.CONSOLE_PILOT;
            }
            return CrewSeat.PILOT_OR_SOLDIER;
        } else if (isDriver) {
            return CrewSeat.DRIVER;
        } else if (isGunner) {
            return CrewSeat.GUNNER;
        }

        if (vesselCrew.contains(person)) {
            return CrewSeat.VESSEL_CREW;
        }

        return null;
    }

    /**
     * Checks whether this unit has room for one more person in the given seat.
     *
     * @param crewSeat the seat to check
     *
     * @return {@code true} if the seat is open
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean hasOpenCrewSeat(final CrewSeat crewSeat) {
        return switch (crewSeat) {
            case CONSOLE_PILOT -> hasMekCommandConsole() && (getCommandConsolePilot() == null);
            case CONSOLE_OPERATOR -> hasMekCommandConsole() && (getConsoleOperator() == null);
            case PILOT_OR_SOLDIER -> usesSoldiers() ? canTakeMoreGunners() : canTakeMoreDrivers();
            case DRIVER -> canTakeMoreDrivers();
            case GUNNER -> canTakeMoreGunners();
            case VESSEL_CREW -> canTakeMoreVesselCrew();
            case NAVIGATOR -> canTakeNavigator();
            case TECH_OFFICER -> canTakeTechOfficer();
        };
    }

    /**
     * Seats a person in the given crew seat of this unit, using the same assignment method the seat was filled with.
     *
     * <p>This does not check that the seat is open; see {@link #hasOpenCrewSeat(CrewSeat)}.</p>
     *
     * @param person   the person to seat
     * @param crewSeat the seat to give them
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void addToCrewSeat(final Person person, final CrewSeat crewSeat) {
        switch (crewSeat) {
            case PILOT_OR_SOLDIER, CONSOLE_PILOT -> addPilotOrSoldier(person);
            case CONSOLE_OPERATOR -> addConsoleOperator(person, null, false);
            case DRIVER -> addDriver(person);
            case GUNNER -> addGunner(person);
            case VESSEL_CREW -> addVesselCrew(person);
            case NAVIGATOR -> setNavigator(person);
            case TECH_OFFICER -> setTechOfficer(person);
        }
    }

    /**
     * @return true if the unit has no commander
     */
    public boolean isUnmanned() {
        return (null == getCommander());
    }

    /**
     * A trailer with no engine or weapons doesn't end any crew.
     *
     * @return true if this Unit is an unmanned trailer, false if it isn't a trailer or has a crew
     */
    @Deprecated(since = "0.51.0", forRemoval = true)
    public boolean isUnmannedTrailer() {
        if (isNotCrewedEntityType() && getEntity() instanceof Tank tank) {
            return tank.isTrailer();
        }

        return false;
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public boolean isHandheldWeapon() {
        return entity instanceof HandheldWeapon;
    }

    /**
     * @return true if the unit is always uncrewed, like a Handheld Weapon or unarmed, unpowered trailer. Should not
     *       return true for remote drone OS. False if the entity is null.
     */
    public boolean isNotCrewedEntityType() {
        return entity != null && entity.isNotCrewedEntityType();
    }

    public int getFormationId() {
        return formationId;
    }

    /**
     * Gets the formation to display for this unit. Mothballing removes a unit from its formation, so while a
     * pre-mothball restore is pending this falls back to the formation the unit will be returned to on activation.
     *
     * @return the current formation ID, the pre-mothball formation ID, or {@link Formation#FORMATION_NONE}
     */
    public int getDisplayFormationId() {
        if ((formationId == Formation.FORMATION_NONE) && (mothballInfo != null)) {
            return mothballInfo.getFormationId();
        }
        return formationId;
    }

    public void setFormationId(int id) {
        this.formationId = id;
    }

    public int getScenarioId() {
        return scenarioId;
    }

    public void setScenarioId(int i) {
        // Note: assigning a unit to a scenario is only a plan, and can be undone before the scenario is played, so no
        // deployment is logged here. ResolveScenarioTracker logs the deployment once the scenario is actually resolved.
        this.scenarioId = i;
    }

    public List<Person> getCrew() {
        final List<Person> crew = new ArrayList<>(drivers);
        if (!usesSoloPilot() && !usesSoldiers()) {
            crew.addAll(gunners);
        }
        crew.addAll(vesselCrew);
        if (navigator != null) {
            crew.add(navigator);
        }

        if (techOfficer != null) {
            crew.add(techOfficer);
        }
        return crew;
    }

    /**
     * Drops this unit's crew entries for people whose own record no longer places them on this unit. Older versions
     * could leave such entries behind, such as a crew member who retired or moved to another unit but stayed on this
     * unit's crew list. Only the entries are dropped: the people stay in the campaign and keep their own assignment.
     *
     * @return the people whose entries were dropped
     */
    public Set<Person> removeDepartedCrew() {
        Predicate<Person> hasDeparted = person -> !equals(person.getUnit());
        Set<Person> departedCrew = new LinkedHashSet<>();
        for (Person person : getCrew()) {
            if (hasDeparted.test(person)) {
                departedCrew.add(person);
            }
        }
        for (Person gunner : gunners) {
            if (hasDeparted.test(gunner)) {
                departedCrew.add(gunner);
            }
        }
        if (departedCrew.isEmpty()) {
            return departedCrew;
        }

        Person operator = getConsoleOperator();
        drivers.removeIf(hasDeparted);
        consoleOperatorOnly = (drivers.size() == 1) && drivers.getFirst().equals(operator);
        gunners.removeIf(hasDeparted);
        vesselCrew.removeIf(hasDeparted);
        if ((navigator != null) && hasDeparted.test(navigator)) {
            navigator = null;
        }
        if ((techOfficer != null) && hasDeparted.test(techOfficer)) {
            techOfficer = null;
        }
        if ((engineer != null) && hasDeparted.test(engineer)) {
            engineer = null;
        }
        for (Person person : departedCrew) {
            trooperSlots.release(person.getId());
        }
        return departedCrew;
    }

    /**
     * Removes all crew members from this unit, including the assigned technician and engineer.
     *
     * <p>This is a convenience overload equivalent to calling {@link #clearCrew(boolean) clearCrew(false)}.</p>
     *
     * @author Illiani
     * @see #clearCrew(boolean)
     * @since 0.51.0
     */
    public void clearCrew() {
        clearCrew(false);
    }

    /**
     * Removes all crew members from this unit, optionally retaining the assigned technician and engineer.
     *
     * <p>If the unit is currently deployed, this method returns immediately and no changes are made. Otherwise,
     * every person in the crew roster is removed. When {@code keepTech} is {@code false}, the assigned technician and
     * engineer are also removed.</p>
     *
     * @param keepTech if {@code true}, the assigned technician and engineer are preserved; if {@code false}, they are
     *                 removed along with the rest of the crew
     *
     * @author Illiani
     * @since 0.51.0
     */
    public void clearCrew(boolean keepTech) {
        if (isDeployed()) {
            return;
        }

        for (final Person person : getCrew()) {
            remove(person, true);
        }

        if (!keepTech) {
            removeTech();

            if (getEngineer() != null) {
                remove(getEngineer(), true);
            }
        }
    }

    public List<Person> getDrivers() {
        return Collections.unmodifiableList(drivers);
    }

    public Set<Person> getGunners() {
        return Collections.unmodifiableSet(gunners);
    }

    public List<Person> getVesselCrew() {
        return Collections.unmodifiableList(vesselCrew);
    }

    public @Nullable Person getTechOfficer() {
        return techOfficer;
    }

    public @Nullable Person getNavigator() {
        return navigator;
    }

    public @Nullable Person getTech() {
        return (getEngineer() != null) ? getEngineer() : tech;
    }

    /**
     * @return the bombs this aircraft is rearmed with after each scenario, or {@code null} if the player has not opted
     *       in
     */
    public @Nullable PreferredBombLoadout getPreferredBombLoadout() {
        return preferredBombLoadout;
    }

    /**
     * @param preferredBombLoadout the bombs to rearm this aircraft with after each scenario, or {@code null} to stop
     *                             rearming it
     */
    public void setPreferredBombLoadout(@Nullable PreferredBombLoadout preferredBombLoadout) {
        this.preferredBombLoadout = preferredBombLoadout;
    }

    // region Mothballing/Activation

    /**
     * Gets a value indicating whether the unit is being mothballed or activated.
     *
     * @return True if the unit is undergoing mothballing or activation, otherwise false.
     */
    public boolean isMothballing() {
        return mothballTime > 0;
    }

    /**
     * Whether this unit still holds the crew and formation it had before mothballing, waiting to be put back.
     *
     * <p>Set when mothballing starts and cleared only after activation has restored everything, so it stays
     * {@code true} through the window where the unit is no longer mothballed but not yet re-crewed or re-filed.
     * Always {@code false} when the save-mothball-state option is off.</p>
     *
     * @return {@code true} while a pre-mothball restore is pending
     */
    public boolean hasPendingMothballRestore() {
        return mothballInfo != null;
    }

    /**
     * Gets the time (in minutes) remaining to mothball or activate the unit.
     *
     * @return The time (in minutes) remaining to mothball or activate the unit.
     */
    public int getMothballTime() {
        return mothballTime;
    }

    /**
     * Sets the time (in minutes) remaining to mothball or activate the unit.
     *
     * @param t The time (in minutes) remaining to mothball or activate the unit.
     */
    public void setMothballTime(int t) {
        mothballTime = max(t, 0);
    }

    /**
     * Gets a value indicating whether this unit is mothballed.
     *
     * @return True if the unit is mothballed, otherwise false.
     */
    public boolean isMothballed() {
        return mothballed;
    }

    /**
     * Sets a value indicating whether this unit is mothballed.
     * <p>
     * If the unit is being mothballed, all of its personnel will be removed. If the unit is being activated, all of its
     * personnel will be restored (if applicable) and its maintenance cycle will be reset.
     *
     * @param b True if the unit is now mothballed, or false if the unit is now activated.
     */
    public void setMothballed(boolean b) {
        this.mothballed = b;
        // Tech gets removed either way bug [#488]
        if (null != tech) {
            remove(tech, true);
        }
        if (mothballed) {
            // remove any other personnel
            for (Person p : getCrew()) {
                remove(p, true);
            }
            // Release temp crew back to the available pool; MothballInfo already captured them.
            tempPersonnelRoleMap.clear();
            resetPilotAndEntity();
        } else {
            // start maintenance cycle over again
            resetDaysSinceMaintenance();
        }
    }

    /**
     * Begins mothballing a unit.
     *
     * @param mothballTech The tech performing the mothball.
     */
    public void startMothballing(Person mothballTech) {
        startMothballing(mothballTech, false);
    }

    /**
     * Begins mothballing a unit, optionally as a GM action.
     *
     * @param mothballTech The tech performing the mothball.
     * @param isGM         A value indicating if the mothball action should be performed immediately by the GM.
     */
    public void startMothballing(@Nullable Person mothballTech, boolean isGM) {
        if (isTechElsewhere(mothballTech)) {
            return;
        }

        if (!isMothballed() && MekHQ.getMHQOptions().getSaveMothballState()) {
            mothballInfo = new MothballInfo(this);
        }

        // set this person as tech
        if ((!isSelfCrewed() || isSelfMaintainedInfantry()) && (tech != null) && !tech.equals(mothballTech)) {
            remove(tech, true);
        }
        tech = mothballTech;

        // don't remove personnel yet, because self crewed units need their crews to
        // mothball
        Campaign campaign1 = getCampaign();
        campaign1.getPlayerForce().removeUnitFromFormation(this, campaign1);

        // clear any assigned tasks
        for (Part p : getParts()) {
            p.cancelAssignment(true);
        }

        if (!isGM) {
            setMothballTime(getMothballOrActivationTime());
            getCampaign().mothball(this);
        } else {
            completeMothball();
            getCampaign().addReport(TECHNICAL, getHyperlinkedName() + " has been mothballed");
        }
    }

    /**
     * Whether the tech chosen to mothball or activate this unit is at another place, reporting it if so. A tech can
     * only work on a unit at their own place.
     */
    private boolean isTechElsewhere(@Nullable Person tech) {
        if ((tech == null) || LocationUtils.areSameEffectiveLocation(this, tech)) {
            return false;
        }
        reportAssignmentBlockedByLocation(tech, "tech");
        return true;
    }

    /**
     * Returns the engineer responsible for the mothballing or activation of this unit. For a mothballed self-crewed
     * unit this is the engineer who mothballed it, provided they can still come back aboard: they must be active, at
     * this unit's location, and not crewing another unit (a support carrier seat does not count).
     *
     * @return Person the previous engineer that worked on this vessel, or an empty object.
     */
    public Optional<Person> engineerResponsible() {
        // if it is NOT self crewed, or it is NOT mothballed, just get the tech
        if (!isMothballed() || !isSelfCrewed()) {
            return Optional.ofNullable(getTech());
        } else {
            // if it is self crewed AND is mothballed and has a mothball info, get the tech
            if (isSelfCrewed() && isMothballed() && (this.mothballInfo != null)) {
                UUID previousTechId = this.mothballInfo.getTechId();
                var previousTech = campaign.getPlayerForce().getHumanResources().getPerson(previousTechId);
                var previousTechExists = previousTech != null;
                var previousTechIsActive = previousTechExists && previousTech.getStatus().isActive();
                if (previousTechIsActive && isAvailableToComeAboard(previousTech)) {
                    return Optional.of(previousTech);
                }
            }
        }

        return Optional.empty();
    }

    /**
     * Whether a person could join this unit's crew: they are at this unit's location and are not crewing another unit.
     * A seat in a support carrier is a holding assignment, so it does not count.
     */
    private boolean isAvailableToComeAboard(Person person) {
        Unit personUnit = person.getUnit();
        boolean isCrewingAnotherUnit = (personUnit != null) && !personUnit.equals(this) && !personUnit.isCarrier();
        return !isCrewingAnotherUnit && LocationUtils.areSameEffectiveLocation(this, person);
    }

    /**
     * Completes the mothballing of a unit.
     */
    public void completeMothball() {
        if (tech != null) {
            remove(tech, false);
        }

        setMothballTime(0);
        setMothballed(true);

        // We don't want to clear transport assignments, but we do want to remove the
        // transport from the list of potential transports, if it's transport.
        if (campaign != null) {
            for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
                if (!getTransportCapabilities(campaignTransportType).isEmpty()) {
                    getCampaign().removeCampaignTransporter(campaignTransportType, this);
                }
            }
        }
    }

    /**
     * Begins activating a unit which has been mothballed.
     *
     * @param activationTech The tech performing the activation.
     */
    public void startActivating(Person activationTech) {
        startActivating(activationTech, false);
    }

    /**
     * Begins activating a unit which has been mothballed, optionally as a GM action.
     *
     * @param activationTech The tech performing the activation.
     * @param isGM           A value indicating if the activation action should be performed immediately by the GM.
     */
    public void startActivating(@Nullable Person activationTech, boolean isGM) {
        if (!isMothballed() || isTechElsewhere(activationTech)) {
            return;
        }

        // set this person as tech
        if (!isSelfCrewed() && (tech != null) && !tech.equals(activationTech)) {
            remove(tech, true);
            tech = activationTech;
        } else if (!isSelfCrewed() && (null == tech)) {
            tech = activationTech;
        }

        if (isSelfCrewed() && !isConventionalInfantry()) {
            // The tech chosen for the job takes precedence; the engineer who mothballed the unit stands in otherwise
            Person activationEngineer = ((activationTech != null) && activationTech.isTechLargeVessel()) ?
                                              activationTech :
                                              engineerResponsible().orElse(null);
            boolean hasEngineerAboard = (activationEngineer != null) && takeAboardVesselTech(activationEngineer);
            if (!hasEngineerAboard && !isGM) {
                // In this case there is nothing to be done, we cant activate this unit.
                return;
            }

            resetEngineer();
        } else {
            tech = activationTech;
        }

        if (!isGM) {
            setMothballTime(getMothballOrActivationTime());
            getCampaign().activate(this);
        } else {
            completeActivation();
            getCampaign().addReport(TECHNICAL, getHyperlinkedName() + " has been activated");
        }
    }

    /**
     * Completes the activation of a unit.
     */
    public void completeActivation() {
        if (getTech() != null) {
            remove(getTech(), false);
        }

        setMothballTime(0);
        setMothballed(false);

        // if we previously mothballed this unit, attempt to restore its pre-mothball
        // state
        if (mothballInfo != null) {
            mothballInfo.restorePreMothballInfo(this, getCampaign());
            mothballInfo = null;
        }

        // If this unit is a transport, let's add it to the campaign's
        // transporter map.
        if (campaign != null) {
            for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
                if (!getTransportCapabilities(campaignTransportType).isEmpty()) {
                    getCampaign().addCampaignTransport(campaignTransportType, this);
                }
            }
        }
    }

    /**
     * Gets the time required to mothball or activate this unit.
     *
     * @return The time in minutes required to mothball or activate this unit.
     */
    private int getMothballOrActivationTime() {
        // set mothballing time
        if (getEntity() instanceof Infantry) {
            return TECH_WORK_DAY;
        } else if ((getEntity() instanceof Dropship) || (getEntity() instanceof Jumpship)) {
            return TECH_WORK_DAY * (int) ceil(getEntity().getWeight() / 500.0);
        } else if (isMothballed()) {
            return TECH_WORK_DAY;
        } else {
            return TECH_WORK_DAY * 2;
        }
    }

    /**
     * Cancels a pending mothball or activation work order.
     */
    public void cancelMothballOrActivation() {
        if (!isMothballing()) {
            return;
        }

        setMothballTime(0);

        // ...if we were mothballing, restore our crew. Nothing was saved when the save-mothball-state option is off, so
        // there is nothing to restore
        if (!isMothballed() && (mothballInfo != null)) {
            mothballInfo.restorePreMothballInfo(this, getCampaign());
            mothballInfo = null;
        }

        // reset our mothball status
        setMothballed(isMothballed());
    }
    // endregion Mothballing/Activation

    /**
     * Returns all soldiers or battle armor assigned to the unit. As members of this category appear in both the drivers
     * and gunners list, we only check drivers
     */
    public List<Person> getAllInfantry() {
        return drivers.stream().filter(person -> entity instanceof Infantry).collect(Collectors.toList());
    }

    /**
     * Returns the real crew aboard this unit whose personnel status is {@link PersonnelStatus#ACTIVE}: drivers,
     * gunners (unless they share the driver list), vessel crew, navigator and tech officer.
     *
     * <p>Injured crew still count. They hold their seats, so leaving them out made the unit look short-crewed and let
     * temp crew be added on top of them.</p>
     *
     * @return the active crew of this unit
     */
    public List<Person> getActiveCrew() {
        List<Person> crew = new ArrayList<>();
        addIfActive(crew, drivers);

        if (!usesSoloPilot() && !usesSoldiers()) {
            addIfActive(crew, gunners);
        }
        addIfActive(crew, vesselCrew);
        if (navigator != null) {
            addIfActive(crew, List.of(navigator));
        }
        if (techOfficer != null) {
            addIfActive(crew, List.of(techOfficer));
        }
        return crew;
    }

    /**
     * Adds every person in {@code candidates} whose personnel status is {@link PersonnelStatus#ACTIVE} to
     * {@code crew}.
     *
     * @param crew       the list being built
     * @param candidates the people to check
     *
     * @author Illiani
     * @since 0.51.01
     */
    private static void addIfActive(List<Person> crew, Collection<Person> candidates) {
        for (Person person : candidates) {
            if (person.getStatus().isActive()) {
                crew.add(person);
            }
        }
    }

    public int getTempCrewByPersonnelRole(PersonnelRole personnelRole) {
        return tempPersonnelRoleMap.getOrDefault(personnelRole, 0);
    }

    /**
     * Reports whether this unit has at least one real (non-temp) crew member filling the given vessel role.
     *
     * <p>Aero vessels (small craft, dropships, jumpships, warships, and space stations) require a real crew member in
     * a role before temporary ("blob") crew may fill the remaining slots of that role. An assigned-but-injured person
     * still counts as filling the role. The rule only covers the vessel blob roles ({@link PersonnelRole#VESSEL_PILOT},
     * {@link PersonnelRole#VESSEL_GUNNER}, {@link PersonnelRole#VESSEL_CREW}); every other role returns {@code true} so
     * callers are unaffected by it.</p>
     *
     * @param role the role to check
     *
     * @return {@code true} if the role is unaffected by the rule, or if it contains at least one real crew member
     */
    public boolean hasRealCrewInVesselRole(final PersonnelRole role) {
        return switch (role) {
            case VESSEL_PILOT -> !getDrivers().isEmpty();
            case VESSEL_GUNNER -> !getGunners().isEmpty();
            case VESSEL_CREW -> !getVesselCrew().isEmpty();
            default -> true;
        };
    }

    /**
     * Returns the temp ("blob") crew count for the given role that is actually usable.
     *
     * <p>This honors the vessel rule that a role must contain at least one real crew member before its temp crew
     * counts (see {@link #hasRealCrewInVesselRole(PersonnelRole)}): temp crew of a vessel role with no real crew member
     * is reported as {@code 0}. For every other role this is identical to
     * {@link #getTempCrewByPersonnelRole(PersonnelRole)}.</p>
     *
     * @param personnelRole the role to query
     *
     * @return the usable temp crew count for the role
     */
    public int getEffectiveTempCrewByPersonnelRole(final PersonnelRole personnelRole) {
        return hasRealCrewInVesselRole(personnelRole) ? getTempCrewByPersonnelRole(personnelRole) : 0;
    }

    /**
     * Sets the number of temporary crew for a specific personnel role
     *
     * @param personnelRole the personnel role
     * @param count         the number of temp crew
     */
    public void setTempCrew(PersonnelRole personnelRole, int count) {
        if (count <= 0) {
            tempPersonnelRoleMap.remove(personnelRole);
        } else {
            tempPersonnelRoleMap.put(personnelRole, count);
        }

        if (getCampaign() != null) {
            resetPilotAndEntity();
            MekHQ.triggerEvent(new UnitChangedEvent(this));
        }

    }

    /**
     * @return the number of temporary crew (blob crew) assigned to this unit
     */
    public int getTotalTempCrew() {
        return tempPersonnelRoleMap.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * Returns the set of {@link PersonnelRole}s that currently have at least one temp crew member assigned to this
     * unit.
     *
     * @return an immutable snapshot of the roles with temp crew
     */
    public Set<PersonnelRole> getTempCrewRoles() {
        return Set.copyOf(tempPersonnelRoleMap.keySet());
    }

    /**
     * Returns true if this unit is using any type of blob crew
     *
     * @return true if unit has any temp crew assigned
     */
    public boolean isUsingBlobCrew() {
        return getTotalTempCrew() > 0;
    }

    /**
     * @return the total crew size including both Person objects and blob crew
     */
    public int getTotalCrewSize() {
        return getActiveCrew().size() + getTotalTempCrew();
    }

    /**
     * @return true if the unit is fully crewed, false otherwise.
     */
    public boolean isFullyCrewed() {
        return getTotalCrewSize() == getFullCrewSize();
    }

    /**
     * Prototype TSM makes a unit harder to repair and maintain.
     *
     * @return Whether the unit has prototype TSM
     */
    public boolean hasPrototypeTSM() {
        for (Mounted<?> m : getEntity().getMisc()) {
            if (m.getType().hasFlag(MiscType.F_TSM) && m.getType().hasFlag(MiscType.F_PROTOTYPE)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns a personnel count for each marine platoon/squad assigned to this unit
     *
     * @return The number of marines aboard
     */
    public int getMarineCount() {
        return 0;
        // TODO: implement Marines
    }

    public boolean isDriver(@Nullable Person person) {
        return drivers.contains(person);
    }

    public boolean isGunner(@Nullable Person person) {
        return gunners.contains(person);
    }

    /**
     * Checks whether a person is considered the commander of this unit.
     *
     * @param person A <code>Person</code> in the campaign. The person need not be assigned to the unit as crew, in
     *               which case the return value will be false.
     *
     * @return Whether the person is considered the unit commander. If
     *       <code>person</code> is null or
     *       the unit has no crew, this method will return false
     *
     * @see #getCommander()
     */
    public boolean isCommander(@Nullable Person person) {
        Person commander = getCommander();
        return (commander != null) && commander.equals(person);
    }

    public boolean isNavigator(@Nullable Person person) {
        return (navigator != null) && navigator.equals(person);
    }

    public void setRefit(Refit r) {
        refit = r;
    }

    public @Nullable Refit getRefit() {
        return refit;
    }

    public boolean isRefitting() {
        return null != refit;
    }

    /**
     * @return the model the player ordered refit parts for ahead of the refit, for example {@code LCT-1E}, or
     *       {@code null} when no parts were ordered ahead
     */
    public @Nullable String getPendingRefitModel() {
        return pendingRefitModel;
    }

    /**
     * Marks the unit as waiting for parts ordered ahead of a refit, or clears the mark.
     *
     * @param pendingRefitModel the model the parts were ordered for, or {@code null} to clear the mark
     */
    public void setPendingRefitModel(@Nullable String pendingRefitModel) {
        this.pendingRefitModel = pendingRefitModel;
    }

    /**
     * A refit is pending while its parts are awaited: either the refit has begun and its kit or parts are still to be
     * found or on their way, or the player ordered its parts ahead and has not begun it yet. Parts ordered ahead count
     * only while some are still on order, on their way or in the warehouse, so cancelling the orders ends it.
     *
     * @return {@code true} if the unit is waiting for parts for a refit
     */
    public boolean isPendingRefit() {
        if (isRefitting()) {
            return refit.getDaysUntilPartsArrive() != 0;
        }
        return (pendingRefitModel != null) && RefitPartOrders.isAnythingOrderedAheadFor(getCampaign(), this);
    }

    public String getName() {
        return getFluffName().isBlank() ?
                     getEntity().getShortName() :
                     getEntity().getShortName() + " - " + getFluffName();
    }

    public String getHyperlinkedName() {
        return "<a href='UNIT:" + getId() + "'>" + entity.getShortName() + "</a>";
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if ((null == obj) || (getClass() != obj.getClass())) {
            return false;
        }
        final Unit other = (Unit) obj;
        return Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    public Person getEngineer() {
        // Guards against a stale engineer on conventional infantry now maintained by Techs, which would otherwise be
        // returned by getTech() in place of the assigned Mechanic
        return isSelfCrewed() ? engineer : null;
    }

    /**
     * Drops this unit's engineer, cancelling any tasks scheduled to them. Unlike {@link #resetEngineer()} this never
     * cancels mothballing, as a unit that is not self-crewed mothballs with its assigned Tech instead.
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void clearEngineer() {
        if (engineer == null) {
            return;
        }

        for (IPartWork scheduledWork : getScheduledWork()) {
            if (engineer.equals(scheduledWork.getTech())) {
                scheduledWork.cancelAssignment(true);
            }
        }

        engineer.setEngineer(false);
        engineer = null;
    }

    /**
     * Brings a conventional infantry unit's Tech and engineer in line with the current
     * {@link CampaignOption#TECHS_MAINTAIN_CONVENTIONAL_INFANTRY} setting, for use after that option changes
     * mid-campaign. Self-maintaining infantry lose any assigned Tech and have their ranking soldier made engineer
     * again; Tech-maintained infantry lose their engineer so that their assigned Mechanic is used instead.
     *
     * <p>Does nothing for any other unit type, or for units that are deployed.</p>
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void reconcileInfantryMaintenance() {
        if (!isConventionalInfantry() || isDeployed()) {
            return;
        }

        if (isSelfMaintainedInfantry() && (tech != null)) {
            removeTech();
        }

        resetEngineer();
    }

    public @Nullable Part getPartForEquipmentNum(int index, int loc) {
        for (Part p : parts) {
            if (p.isPartForEquipmentNum(index, loc)) {
                return p;
            }
        }
        return null;
    }

    public AvailabilityValue getAvailability(int era) {
        // take the highest availability of all parts
        AvailabilityValue availability = AvailabilityValue.A;
        for (Part p : parts) {
            AvailabilityValue newAvailability = p.getAvailability();
            // Taharqa: it's not clear whether a unit should really be considered extinct when its parts are extinct
            // as many probably outlive the production of parts it would be better to just use the unit extinction
            // date itself, but given that there are no canon extinction/re-intro dates for units, we will use this
            // instead
            if (p.isExtinct(getCampaign().getGameYear(), getCampaign().getPlayerForce().getFaction().isClan())) {
                newAvailability = AvailabilityValue.X;
            }
            if (newAvailability.isBetterThan(availability)) {
                availability = newAvailability;
            }
        }
        return availability;
    }

    public void setDaysToArrival(int days) {
        daysToArrival = days;
        if (daysToArrival <= 0) {
            // an order that has arrived can no longer be cancelled, so there is nothing left to refund
            amountPaid = Money.zero();
        }
    }

    public int getDaysToArrival() {
        return daysToArrival;
    }

    /**
     * @return what the force paid for this unit while it is on order; zero once it has arrived, or when it cost
     *       nothing (a free order, salvage, or an auction won with support points)
     */
    public Money getAmountPaid() {
        return amountPaid;
    }

    /**
     * Records what the force paid for this unit while it is on order, so cancelling the order refunds only what was
     * actually spent. A unit that is already here keeps nothing, as its order can no longer be cancelled.
     *
     * @param amountPaid what the force paid for the unit
     */
    public void setAmountPaid(Money amountPaid) {
        Objects.requireNonNull(amountPaid);
        this.amountPaid = isPresent() ? Money.zero() : amountPaid;
    }

    /**
     * Checks and updates the arrival countdown for this unit.
     *
     * <p>This method decrements the days to arrival counter and determines whether the unit has arrived. If delivery
     * is obstructed when the unit would arrive, the arrival is delayed by maintaining the counter at 1 day
     * remaining.</p>
     *
     * <p>When a unit successfully arrives (countdown reaches 0 and delivery is not obstructed), a UnitArrivedEvent
     * is triggered.</p>
     *
     * @param obstructDelivery if {@code true}, delays arrival by one day when the unit would otherwise arrive; if
     *                         {@code false}, allows normal arrival
     *
     * @return {@code true} if the unit has arrived this check
     */
    public boolean checkArrival(boolean obstructDelivery) {
        if (daysToArrival > 0) {
            daysToArrival--;
            if (daysToArrival <= 0) {
                if (obstructDelivery) {
                    daysToArrival = 1;
                    return false;
                } else {
                    amountPaid = Money.zero();
                    MekHQ.triggerEvent(new UnitArrivedEvent(this));
                    return true;
                }
            }
        }
        return false;
    }

    public boolean isPresent() {
        return daysToArrival == 0;
    }

    /**
     * Calculates the maintenance time required for the associated entity, factoring in its type, weight class, and the
     * maintenance multiplier.
     *
     * <p>The method determines the time in minutes needed for maintenance based on the specific class of the entity
     * (such as Mek, ProtoMek, BattleArmor, Tank, SmallCraft, etc.) and applies a multiplier for any necessary
     * adjustments. Entity types not specifically handled by this method are considered self-maintaining and return 0.
     * </p>
     *
     * <p>Conventional infantry return 0 when they maintain themselves. When
     * {@link CampaignOption#TECHS_MAINTAIN_CONVENTIONAL_INFANTRY} is enabled they take a Mechanic's time like any
     * other unit, based on their movement mode.</p>
     *
     * @return the total maintenance time in minutes required per day, or 0 if no maintenance is needed
     */
    public int getMaintenanceTime() {
        if (entity instanceof Mek) {
            return switch (entity.getWeightClass()) {
                case WEIGHT_ULTRA_LIGHT -> 30 * maintenanceMultiplier;
                case WEIGHT_LIGHT -> 45 * maintenanceMultiplier;
                case WEIGHT_MEDIUM -> 60 * maintenanceMultiplier;
                case WEIGHT_HEAVY -> 75 * maintenanceMultiplier;
                default -> 90 * maintenanceMultiplier;
            };
        }

        if (entity instanceof ProtoMek) {
            return 20 * maintenanceMultiplier;
        }

        if (entity instanceof BattleArmor battleArmor) {
            return 10 * battleArmor.getSquadSize() * maintenanceMultiplier;
        }

        if (entity instanceof Infantry infantry) {
            // Infantry that looks after itself uses its own soldiers' time, not a Tech's
            if (isSelfMaintainedInfantry()) {
                return 0;
            }

            EntityMovementMode movementMode = infantry.getMovementMode();
            if (movementMode.isVTOL()) {
                return 40 * maintenanceMultiplier;
            }

            if (movementMode.isJumpInfantry() || movementMode.isTrackedWheeledOrHover()) {
                return 30 * maintenanceMultiplier;
            }

            if (movementMode.isMotorizedInfantry() || movementMode.isUMUInfantry() || movementMode.isSubmarine()) {
                return 20 * maintenanceMultiplier;
            }

            return 10 * maintenanceMultiplier;
        }

        if (entity instanceof SupportTank || entity instanceof SupportVTOL) {
            return switch (entity.getWeightClass()) {
                case WEIGHT_SMALL_SUPPORT -> 20 * maintenanceMultiplier;
                case WEIGHT_MEDIUM_SUPPORT -> 35 * maintenanceMultiplier;
                default -> 100 * maintenanceMultiplier;
            };
        }

        if (entity instanceof Tank) {
            return switch (entity.getWeightClass()) {
                case WEIGHT_LIGHT -> 30 * maintenanceMultiplier;
                case WEIGHT_MEDIUM -> 50 * maintenanceMultiplier;
                case WEIGHT_HEAVY -> 75 * maintenanceMultiplier;
                case EntityWeightClass.WEIGHT_ASSAULT -> 90 * maintenanceMultiplier;
                default -> 120 * maintenanceMultiplier;
            };
        }

        if (entity instanceof ConvFighter) {
            return 45 * maintenanceMultiplier;
        }

        if (entity instanceof AeroSpaceFighter) {
            return switch (entity.getWeightClass()) {
                case WEIGHT_LIGHT -> 45 * maintenanceMultiplier;
                case WEIGHT_MEDIUM -> 60 * maintenanceMultiplier;
                default -> 75 * maintenanceMultiplier;
            };
        }

        if (entity instanceof Dropship) {
            return 180 * maintenanceMultiplier;
        }

        if (entity instanceof SmallCraft) {
            return 90 * maintenanceMultiplier;
        }

        // At time of writing current maintenance errata states that maintenance time is only deducted on the day in
        // which maintenance takes place. However, these two unit times have maintenance time requirements that
        // exceed the maximum of 480 minutes a team has in a single day. Making these maintenance times impossible.
        // While we wait for rules confirmation we have instead set the time deduction to be 480 minutes, or a full day.
        //        if (entity instanceof SpaceStation) {
        //            return 1140 * maintenanceMultiplier;
        //        }
        //
        //        if (entity instanceof Warship) {
        //            return 1440 * maintenanceMultiplier;
        //        }

        if (entity instanceof Warship || entity instanceof SpaceStation) {
            return 480 * maintenanceMultiplier;
        }

        if (entity instanceof Jumpship) {
            return 360 * maintenanceMultiplier;
        }

        if (entity instanceof HandheldWeapon) { // Unofficial
            return 30;
        }

        // Anything that didn't fall into one of the above classifications is self-maintaining, meaning zero.
        return 0;
    }

    public void incrementDaysSinceMaintenance(Campaign campaign, boolean maintained, int asTechs) {
        double timeIncrease = Maintenance.getDailyMaintenanceProgress(campaign);

        daysSinceMaintenance += timeIncrease;
        asTechDaysMaintained += asTechs * timeIncrease;
        if (maintained) {
            daysActivelyMaintained += timeIncrease;
        }
    }

    public void resetDaysSinceMaintenance() {
        daysSinceMaintenance = 0;
        daysActivelyMaintained = 0;
        asTechDaysMaintained = 0;
    }

    public double getDaysSinceMaintenance() {
        return daysSinceMaintenance;
    }

    /**
     * Calculates the effective maintenance cycle duration for this unit after applying any positive <b>Rugged</b>
     * quirks. The ruggedness of a unit increases the interval between required maintenance cycles, representing
     * improved reliability and durability.
     *
     * @param maintenanceCycleDays the campaign's base maintenance cycle length in days
     *
     * @return the adjusted maintenance cycle duration, factoring in ruggedness
     *
     * @author Illiani
     * @since 0.50.10
     */
    public int getMaintenanceCycleDuration(int maintenanceCycleDays) {
        int ruggedMultiplier = 1;
        if (entity.hasQuirk(OptionsConstants.QUIRK_POS_RUGGED_1)) {
            ruggedMultiplier = 2;
        }

        if (entity.hasQuirk(OptionsConstants.QUIRK_POS_RUGGED_2)) {
            ruggedMultiplier = 3;
        }

        return maintenanceCycleDays * ruggedMultiplier;
    }

    /**
     * Determines how many days remain until the unit's next maintenance is due, factoring in any ruggedness-based cycle
     * extensions.
     *
     * <p>The method subtracts the number of days since the last maintenance from the total maintenance cycle
     * duration (as adjusted by rugged quirks). Any negative result is clamped to zero, indicating the unit is scheduled
     * for maintenance.</p>
     *
     * @param maintenanceCycleDays the campaign's base maintenance cycle length in days
     *
     * @return the number of days remaining until maintenance is due, or {@code 0.0} if the unit is currently due or
     *       overdue
     *
     * @author Illiani
     * @since 0.50.10
     */
    public double getDaysUntilNextMaintenance(int maintenanceCycleDays) {
        return max(0.0, getMaintenanceCycleDuration(maintenanceCycleDays)
                              - daysSinceMaintenance);
    }


    /**
     * there are no official rules about partial maintenance lets say less than half is +2 more than half is +1 penalty
     * also we will take the average rounded down of the number of AsTechs to figure out shorthanded penalty
     *
     * @deprecated no indicated uses.
     */
    @Deprecated(since = "0.50.06", forRemoval = true)
    public double getMaintainedPct() {
        return (daysActivelyMaintained / daysSinceMaintenance);
    }

    /**
     * @deprecated no indicated uses.
     */
    @Deprecated(since = "0.50.06", forRemoval = true)
    public int getAsTechsMaintained() {
        return (int) floor(asTechDaysMaintained / daysSinceMaintenance);
    }

    public int getMaintenanceMultiplier() {
        return maintenanceMultiplier;
    }

    public void setMaintenanceMultiplier(int value) {
        maintenanceMultiplier = value;
    }

    /**
     * @return the unit's quality: the average quality of the parts that are maintained, or D when there are none.
     *       Missing parts have no quality and are left out, as they are from the maintenance report; counting them as
     *       quality A pulled a unit whose parts are all F down to E or D.
     */
    public PartQuality getQuality() {
        int nParts = 0;
        int sumQuality = 0;
        for (Part p : getParts()) {
            if (p.needsMaintenance()) {
                nParts++;
                sumQuality += p.getQuality().toNumeric();
            }
        }
        if (nParts == 0) {
            return QUALITY_D;
        }
        return PartQuality.fromNumeric((int) Math.round((1.0 * sumQuality) / nParts));
    }

    public void setQuality(PartQuality q) {
        for (Part p : getParts()) {
            if (!(p instanceof MissingPart)) {
                p.setQuality(q);
            }
        }
    }

    public String getQualityName() {
        return getQuality().toName(getCampaign().getCampaignOptions().get(CampaignOption.REVERSE_QUALITY_NAMES));
    }

    public boolean requiresMaintenance() {
        if (!isAvailable()) {
            return false;
        }
        // A unit in salvage mode is being stripped for parts, so it is not kept in working order
        if (isSalvage()) {
            return false;
        }
        return !(getEntity() instanceof Infantry) || getEntity() instanceof BattleArmor || !isSelfMaintainedInfantry();
    }

    /**
     * Not always opposite to isUnmaintained() - both are false for units that do not require maintenance.
     *
     * <p>A tech at a different location does not count as maintaining the unit — they cannot
     * physically reach it.</p>
     *
     * @return true if unit requires maintenance, has a tech assigned, and that tech is co-located with the unit, false
     *       otherwise.
     *
     * @see #isUnmaintained()
     */
    public boolean isMaintained() {
        if (!requiresMaintenance()) {
            return false;
        }
        Person assignedTech = getTech();
        return assignedTech != null && LocationUtils.areSameEffectiveLocation(this, assignedTech);
    }

    /**
     * Not always opposite to isMaintained() - both are false for units that do not require maintenance.
     *
     * <p>A unit is also considered unmaintained when its assigned tech is at a different location —
     * the tech cannot physically perform maintenance, so the unit incurs the same penalties as if no tech were
     * assigned.</p>
     *
     * @return true if unit requires maintenance and either has no tech assigned or the tech is at a different location,
     *       false otherwise.
     *
     * @see #isMaintained()
     */
    public boolean isUnmaintained() {
        if (!requiresMaintenance()) {
            return false;
        }
        Person assignedTech = getTech();
        if (assignedTech == null) {
            return true;
        }
        return !LocationUtils.areSameEffectiveLocation(this, assignedTech);
    }

    public boolean isSelfCrewed() {
        return (getEntity() instanceof Dropship) || (getEntity() instanceof Jumpship) || isSelfMaintainedInfantry();
    }

    public boolean isUnderRepair() {
        for (Part p : getParts()) {
            if (null != p.getTech()) {
                return true;
            }
        }
        return false;
    }

    public String getLastMaintenanceReport() {
        return lastMaintenanceReport;
    }

    public void setLastMaintenanceReport(String r) {
        lastMaintenanceReport = r;
    }

    public int getDamageState() {
        return getDamageState(getEntity());
    }

    public static int getDamageState(Entity en) {
        return en.getDamageLevel(false);
    }

    /**
     * Removes all the parts from a unit.
     * <p>
     * NOTE: this puts the unit in an inconsistent state, and the unit should not be used until its parts have been
     * re-assigned.
     */
    public void removeParts() {
        // A pod job is work on the parts being removed, so it ends with them and gives back any spare it holds
        for (PodSpace pod : podSpace) {
            pod.cancelAssignment(true);
        }

        for (Part part : parts) {
            part.setUnit(null);

            if (campaign != null) {
                getWarehouse().removePart(part);
            }
        }

        parts.clear();
    }

    /**
     * @return the name
     */
    public String getFluffName() {
        return fluffName;
    }

    /**
     * @param fluffName the name to set
     */
    public void setFluffName(String fluffName) {
        this.fluffName = fluffName;
    }

    /**
     * @return {@code true} if this unit is a support carrier holding support personnel in the TOE rather than a
     *       fighting unit
     */
    public boolean isCarrier() {
        return carrier;
    }

    public void setCarrier(boolean carrier) {
        this.carrier = carrier;
    }

    /**
     * The armor kit issued to this unit where the kit belongs to the unit rather than a crew member — a conventional
     * infantry platoon's field armor. {@code null} means no kit has been issued and the platoon's designed armor
     * stands.
     *
     * @return the issued kit's internal name, or {@code null}
     */
    public @Nullable String getArmorKitName() {
        return armorKitName;
    }

    public void setArmorKitName(@Nullable String armorKitName) {
        this.armorKitName = armorKitName;
    }

    /**
     * The platoon's designed (original) armor kit, captured before the first issued kit overrode it, so it can be
     * restored. {@code null} until captured.
     *
     * @return the designed kit's internal name, or {@code null}
     */
    public @Nullable String getDesignedInfantryKitName() {
        return designedInfantryKitName;
    }

    public void setDesignedInfantryKitName(@Nullable String designedInfantryKitName) {
        this.designedInfantryKitName = designedInfantryKitName;
    }

    /**
     * A kit the platoon is waiting on — ordered because local stores were short — to be issued once enough arrive.
     *
     * @return the awaited kit's internal name, or {@code null} if nothing is pending
     */
    public @Nullable String getIntendedArmorKitName() {
        return intendedArmorKitName;
    }

    public void setIntendedArmorKitName(@Nullable String intendedArmorKitName) {
        this.intendedArmorKitName = intendedArmorKitName;
    }

    /**
     * Checks to see if a particular BA suit on BA is currently operable This requires the suit to not be destroyed and
     * to have not missing equipment parts
     */
    public boolean isBattleArmorSuitOperable(int trooper) {
        if (!(getEntity() instanceof BattleArmor)) {
            return false;
        }
        if (getEntity().getInternal(trooper) < 0) {
            return false;
        }
        for (Part part : getParts()) {
            if (part instanceof MissingBattleArmorEquipmentPart &&
                      ((MissingBattleArmorEquipmentPart) part).getTrooper() == trooper) {
                return false;
            }
        }
        return true;
    }

    /**
     * @return true if the unit is conventional infantry, otherwise false
     */
    public boolean isConventionalInfantry() {
        return (getEntity() != null) && getEntity().isConventionalInfantry();
    }

    /**
     * Whether this unit is conventional infantry that repairs and maintains itself, using its own soldiers rather than
     * an assigned Tech. This is the default behavior; when
     * {@link CampaignOption#TECHS_MAINTAIN_CONVENTIONAL_INFANTRY} is enabled, conventional infantry are instead
     * maintained and repaired by Mechanics like any other non-self-crewed unit.
     *
     * @return {@code true} if this is conventional infantry that looks after itself
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isSelfMaintainedInfantry() {
        if (!isConventionalInfantry()) {
            return false;
        }

        Campaign unitCampaign = getCampaign();
        return (unitCampaign == null)
                     || !unitCampaign.getCampaignOptions().get(CampaignOption.TECHS_MAINTAIN_CONVENTIONAL_INFANTRY);
    }

    /**
     * @return true if the unit is vehicle, otherwise false
     */
    public boolean isVehicle() {
        return (getEntity() != null) && getEntity().isVehicle();
    }

    /**
     * Checks if the associated entity is classified as battle armor.
     *
     * <p>
     * This method determines whether the entity linked to this object is considered battle armor. It first verifies
     * that the entity is not null, and then checks if the entity meets the criteria for battle armor.
     * </p>
     *
     * @return {@code true} if the entity is classified as battle armor and is not null, otherwise {@code false}.
     */
    public boolean isBattleArmor() {
        return (getEntity() != null) && getEntity().isBattleArmor();
    }

    public boolean isIntroducedBy(int year) {
        return null != entity && entity.getYear() <= year;
    }

    public boolean isExtinctIn(int year) {
        // TODO: currently we do not track this in MM (and I don't think it really exists, but I am adding the code
        //  elsewhere to take advantage of this method if we do code it.
        return false;
    }

    @Override
    public String toString() {
        String entName = "None";
        if (getEntity() != null) {
            entName = getEntity().getDisplayName();
        }
        return "Unit for Entity: " + entName;
    }

    public String displayMonthlyCost() {
        // Only the parts of peacetime costs the campaign charges
        CampaignOptions campaignOptions = getCampaign().getCampaignOptions();
        StringBuilder report = new StringBuilder();
        if (campaignOptions.isChargingPeacetimeSpareParts()) {
            report.append("<b>Spare Parts</b>: ").append(getSparePartsCost().toAmountAndSymbolString()).append("<br>");
        }
        if (campaignOptions.isChargingPeacetimeTrainingMunitions()) {
            report.append("<b>Ammunition</b>: ").append(getAmmoCost().toAmountAndSymbolString()).append("<br>");
        }
        if (campaignOptions.isChargingPeacetimeFuel()) {
            report.append("<b>Fuel</b>: ~").append(getFuelCost().toAmountAndSymbolString()).append("<br>");
        }
        return report.toString();
    }

    public Money getSparePartsCost() {
        if (isMothballed()) {
            return Money.zero();
        }

        Money partsCost = Money.zero();

        // CamOps: 0.1% of mass a month (0.01% for JumpShips and space stations), conventional infantry 0.2% of the
        // compartment that carries them
        if (entity instanceof Warship) { // checked before JumpShip, which it derives from
            partsCost = partsCost.plus(entity.getWeight() * 0.001 * 15000);
        } else if (entity instanceof Jumpship) { // SpaceStation derives from JumpShip
            partsCost = partsCost.plus(entity.getWeight() * 0.0001 * 15000);
        } else if (entity instanceof Aero) {
            partsCost = partsCost.plus(entity.getWeight() * 0.001 * 15000);
        } else if (entity instanceof Tank) {
            partsCost = partsCost.plus(entity.getWeight() * 0.001 * 8000);
        } else if ((entity instanceof Mek) || (entity instanceof ProtoMek) || (entity instanceof BattleArmor)) {
            // ProtoMeks aren't named by the rule, so they are costed as 'Meks
            partsCost = partsCost.plus(entity.getWeight() * 0.001 * 10000);
        } else if (entity instanceof Infantry) {
            // A conventional platoon's weight is its transport weight, the size of the compartment that carries it
            partsCost = partsCost.plus(entity.getWeight() * 0.002 * 10000);
        } else {
            LOGGER.error("{} has no Spare Parts value for unit type {}",
                  getName(),
                  Entity.getEntityTypeName(entity.getEntityType()));
        }

        // Quirks multiply the spare parts cost in turn (CO p.24), when the campaign uses quirks
        if (getCampaign().getCampaignOptions().get(CampaignOption.USE_QUIRKS)) {
            partsCost = partsCost.multipliedBy(SparePartsQuirkMultiplier.find(entity, getCampaign().getGameYear()));
        }

        // Spare parts are bought, so they also pay the unit's Equipment Availability & Cost Table multipliers (CO p.24)
        partsCost = partsCost.multipliedBy(getAcquisitionMultiplier());

        return partsCost;
    }

    /**
     * Peacetime training ammunition (CamOps): a quarter of the cost of filling every ammunition bin, priced as standard
     * rounds whatever munition the unit actually carries.
     *
     * @return the monthly peacetime ammunition cost of this unit
     */
    public Money getAmmoCost() {
        Money ammoCost = Money.zero();

        for (Part part : getParts()) {
            if (part instanceof AmmoBin ammoBin) {
                ammoCost = ammoCost.plus(ammoBin.getStandardMunitionCapacityValue());
            }
        }

        return ammoCost.multipliedBy(0.25);
    }

    /**
     * The monthly peacetime fuel cost for this unit (CamOps), buying all the hydrogen it uses.
     *
     * @return the fuel cost before any hydrogen from the force's own fusion engines is used
     */
    public Money getFuelCost() {
        return getFuelCost(0);
    }

    /**
     * The monthly peacetime fuel cost for this unit (CamOps), after drawing what hydrogen it can from the force's own
     * production. Only the hydrogen still available is drawn, so callers sharing one pool between several units deduct
     * {@link #getMonthlyHydrogenUsage()} from it after each unit.
     *
     * @param availableHydrogen tons of hydrogen still available from the force's fusion engines this month
     *
     * @return the calculated fuel cost, always non-negative
     */
    public Money getFuelCost(double availableHydrogen) {
        MonthlyFuelUse fuelUse = getMonthlyFuelUse();
        double purchasedHydrogen = Math.max(0, fuelUse.hydrogenTons() - Math.max(0, availableHydrogen));
        return Money.of(purchasedHydrogen * FUEL_COST_PER_TON_HYDROGEN)
                     .plus(fuelUse.petrochemicalTons() * FUEL_COST_PER_TON_PETROCHEMICALS);
    }

    /**
     * @return tons of hydrogen this unit burns in a peacetime month
     *
     * @author Illiani
     * @since 0.51.01
     */
    public double getMonthlyHydrogenUsage() {
        return getMonthlyFuelUse().hydrogenTons();
    }

    /**
     * Tons of each fuel a unit burns in a peacetime month.
     *
     * @param hydrogenTons      hydrogen, burned by fusion engines, fuel cells and spacecraft
     * @param petrochemicalTons petrochemicals, burned by internal combustion engines and infantry
     *
     * @author Illiani
     * @since 0.51.01
     */
    private record MonthlyFuelUse(double hydrogenTons, double petrochemicalTons) {
        private static final MonthlyFuelUse NONE = new MonthlyFuelUse(0, 0);

        static MonthlyFuelUse hydrogen(double tons) {
            return new MonthlyFuelUse(tons, 0);
        }

        static MonthlyFuelUse petrochemicals(double tons) {
            return new MonthlyFuelUse(0, tons);
        }

        /**
         * Fuel cells burn hydrogen and internal combustion engines petrochemicals. Fusion engines only burn hydrogen
         * when they use it for thrust; other engines (batteries, solar, external power and so on) need no fuel.
         */
        static MonthlyFuelUse byEngine(Engine engine, double tons, boolean isFusionThrust) {
            if ((engine.getEngineType() == Engine.FUEL_CELL) || (isFusionThrust && engine.isFusion())) {
                return hydrogen(tons);
            } else if (engine.getEngineType() == Engine.COMBUSTION_ENGINE) {
                return petrochemicals(tons);
            }
            return NONE;
        }
    }

    /**
     * The fuel this unit burns in a peacetime month (CamOps): four times the fuel capacity of 'Meks, vehicles, fighters
     * and infantry, and the strategic fuel use of spacecraft for their monthly burn-days.
     *
     * <ul>
     *   <li>Large Craft and Small Craft: hydrogen for 15 burn-days (3 for JumpShips and space stations)</li>
     *   <li>Fixed-wing support vehicles: the fuel their design carries</li>
     *   <li>Conventional fighters: petrochemicals, or hydrogen when fusion powered</li>
     *   <li>Aerospace fighters: hydrogen</li>
     *   <li>Vehicles: the fuel they carry (10% of engine mass for combat vehicles); 'Meks: 10% of engine mass</li>
     *   <li>Infantry: petrochemicals, 2% of their mass for jump battle armor and non-foot platoons</li>
     * </ul>
     */
    private MonthlyFuelUse getMonthlyFuelUse() {
        // Check if the engine is null. This can occur if the entity does not have an engine installed.
        Engine engine = entity.getEngine();
        if (engine == null) {
            return MonthlyFuelUse.NONE;
        }

        if (entity.isLargeCraft() || entity.isSmallCraft()) {
            return MonthlyFuelUse.hydrogen(getCraftMonthlyHydrogenUsage(entity));
        } else if (entity instanceof FixedWingSupport fixedWingSupport) {
            // Checked before fighters, as it is flagged as neither kind
            return MonthlyFuelUse.byEngine(engine,
                  fixedWingSupport.getFuelTonnage() * PEACETIME_FUEL_MULTIPLIER,
                  true);
        } else if (entity.isConventionalFighter()) {
            double fuelTons = ((Aero) entity).getFuelTonnage() * PEACETIME_FUEL_MULTIPLIER;
            return engine.isFusion() ? MonthlyFuelUse.hydrogen(fuelTons) : MonthlyFuelUse.petrochemicals(fuelTons);
        } else if (entity instanceof AeroSpaceFighter aeroSpaceFighter) {
            return MonthlyFuelUse.hydrogen(aeroSpaceFighter.getFuelTonnage() * PEACETIME_FUEL_MULTIPLIER);
        } else if (entity.isVehicle() && (entity instanceof Tank tank)) {
            // Combat vehicles carry 10% of their engine mass in fuel; support vehicles carry what their design lists
            return MonthlyFuelUse.byEngine(engine, tank.getFuelTonnage() * PEACETIME_FUEL_MULTIPLIER, false);
        } else if (entity.isMek()) {
            return MonthlyFuelUse.byEngine(engine,
                  engine.getWeightEngine(entity) * 0.1 * PEACETIME_FUEL_MULTIPLIER,
                  false);
        } else if (entity.isInfantry()) {
            return MonthlyFuelUse.petrochemicals(getInfantryFuelTonnage() * PEACETIME_FUEL_MULTIPLIER);
        }

        return MonthlyFuelUse.NONE;
    }

    /**
     * Jump battle armor carries fuel equal to 2% of its mass. Conventional infantry that isn't on foot uses 2% of the
     * compartment that carries it, which is the platoon's transport weight.
     */
    private double getInfantryFuelTonnage() {
        if (entity instanceof BattleArmor) {
            return (entity.getJumpMP() > 0) ? (entity.getWeight() * 0.02) : 0;
        }
        return (entity.getMovementMode() == EntityMovementMode.INF_LEG) ? 0 : (entity.getWeight() * 0.02);
    }

    /**
     * Calculates the average monthly hydrogen fuel usage for a given spacefaring entity.
     *
     * <p>CamOps assumes DropShips, Small Craft and WarShips spend 15 burn-days of fuel a month, and JumpShips and
     * space stations 3 for station-keeping. Each burn-day uses the craft's strategic fuel use, which MegaMek takes from
     * its design (civilian or military, mass, and primitive build).</p>
     *
     * @param entity the {@link Entity} representing the spacecraft whose monthly hydrogen usage is to be calculated
     *
     * @return the total tons of hydrogen fuel consumed in an average month for the provided entity
     */
    public double getCraftMonthlyHydrogenUsage(Entity entity) {
        final int NON_JUMPSHIP_BURN_DAYS_PER_MONTH = 15;
        final int JUMPSHIP_BURN_DAYS_PER_MONTH = 3;

        if (!(entity instanceof Aero aero)) {
            return 0;
        }

        // SpaceStation derives from JumpShip; WarShip does too but burns like a DropShip
        boolean isStationKeeping = (entity instanceof Jumpship) && !(entity instanceof Warship);
        int burnDays = isStationKeeping ? JUMPSHIP_BURN_DAYS_PER_MONTH : NON_JUMPSHIP_BURN_DAYS_PER_MONTH;
        return aero.getStrategicFuelUse() * burnDays;
    }

    /**
     * Use {@link #getCraftMonthlyHydrogenUsage(Entity)} instead, so that the force's own hydrogen can be accounted for
     */
    @Deprecated(since = "0.50.07", forRemoval = true)
    public Money getTonsBurnMonthCost(Entity entity) {
        double tonsBurnDay = 0;
        if (entity instanceof Dropship) {
            if (((SmallCraft) entity).getDesignType() != Dropship.MILITARY) {
                if (entity.getWeight() < 1000) {
                    tonsBurnDay = 1.84;
                } else if (entity.getWeight() < 4000) {
                    tonsBurnDay = 2.82;
                } else if (entity.getWeight() < 9000) {
                    tonsBurnDay = 3.37;
                } else if (entity.getWeight() < 20000) {
                    tonsBurnDay = 4.22;
                } else if (entity.getWeight() < 30000) {
                    tonsBurnDay = 6.52;
                } else if (entity.getWeight() < 40000) {
                    tonsBurnDay = 7.71;
                } else if (entity.getWeight() < 50000) {
                    tonsBurnDay = 7.74;
                } else if (entity.getWeight() < 70000) {
                    tonsBurnDay = 8.37;
                } else {
                    tonsBurnDay = 8.83;
                }
            } else {
                tonsBurnDay = 1.84;
            }
            return Money.of(tonsBurnDay * 15 * 15000);
        } else if ((entity instanceof SmallCraft)) {
            return Money.of(1.84 * 15 * 15000);
        } else if (entity instanceof Jumpship) {
            if (entity.getWeight() < 50000) {
                tonsBurnDay = 2.82;
            } else if (entity.getWeight() < 100000) {
                tonsBurnDay = 9.77;
            } else if (entity.getWeight() < 200000) {
                tonsBurnDay = 19.75;
            } else {
                tonsBurnDay = 39.52;
            }
            if (entity instanceof Warship) {
                return Money.of(tonsBurnDay * 15 * 15000);
            }
            return Money.of(tonsBurnDay * 3 * 15000);
        }
        return Money.of(tonsBurnDay);
    }

    /**
     * @return Tech progression data for this unit, using the campaign faction if the useFactionIntroDate option is
     *       enabled.
     */
    private ITechnology getTechProgression() {
        return getTechProgression(getCampaign().getTechFaction());
    }

    private ITechnology getTechProgression(Faction techFaction) {
        // If useFactionIntroDate is false, use the base data that was calculated for the Entity when it was loaded.
        if (techFaction.equals(Faction.NONE)) {
            return getEntity();
        }
        // First check whether it has already been calculated for this faction, but don't wait if it hasn't.
        ITechnology techProgression = UnitTechProgression.getProgression(this, techFaction, false);
        if (null != techProgression) {
            return techProgression;
        } else {
            return getEntity().factionTechLevel(techFaction);
        }
    }

    @Override
    public boolean isClan() {
        return getTechProgression().isClan();
    }

    @Override
    public boolean isMixedTech() {
        return getTechProgression().isMixedTech();
    }

    @Override
    public TechBase getTechBase() {
        return getTechProgression().getTechBase();
    }

    @Override
    public int getIntroductionDate() {
        return getTechProgression().getIntroductionDate();
    }

    @Override
    public int getPrototypeDate() {
        return getTechProgression().getPrototypeDate();
    }

    @Override
    public int getProductionDate() {
        return getTechProgression().getProductionDate();
    }

    @Override
    public int getCommonDate() {
        return getTechProgression().getCommonDate();
    }

    @Override
    public int getExtinctionDate() {
        return getTechProgression().getExtinctionDate();
    }

    @Override
    public int getReintroductionDate() {
        return getTechProgression().getReintroductionDate();
    }

    @Override
    public TechRating getTechRating() {
        return getTechProgression().getTechRating();
    }

    @Override
    public AvailabilityValue getBaseAvailability(Era era) {
        return getTechProgression().getBaseAvailability(era);
    }

    @Override
    public int getIntroductionDate(boolean clan, Faction faction) {
        return getTechProgression(faction).getIntroductionDate(clan, faction);
    }

    @Override
    public int getPrototypeDate(boolean clan, Faction faction) {
        return getTechProgression(faction).getPrototypeDate(clan, faction);
    }

    @Override
    public int getProductionDate(boolean clan, Faction faction) {
        return getTechProgression(faction).getProductionDate(clan, faction);
    }

    @Override
    public int getExtinctionDate(boolean clan, Faction faction) {
        return getTechProgression(faction).getExtinctionDate(clan, faction);
    }

    @Override
    public int getReintroductionDate(boolean clan, Faction faction) {
        return getTechProgression(faction).getReintroductionDate(clan, faction);
    }

    public SimpleTechLevel getSimpleTechLevel() {
        if (getCampaign().useVariableTechLevel()) {
            return getSimpleLevel(getCampaign().getGameYear());
        } else {
            return getStaticTechLevel();
        }
    }

    public SimpleTechLevel getSimpleTechLevel(int year) {
        if (getCampaign().useVariableTechLevel()) {
            return getSimpleLevel(year);
        } else {
            return getStaticTechLevel();
        }
    }

    public SimpleTechLevel getSimpleTechLevel(int year, boolean clan, Faction faction) {
        if (getCampaign().useVariableTechLevel()) {
            return getSimpleLevel(year, clan, faction);
        } else {
            return getStaticTechLevel();
        }
    }

    @Override
    public SimpleTechLevel getStaticTechLevel() {
        return getEntity().getStaticTechLevel();
    }

    @Override
    public AvailabilityValue calcYearAvailability(int year, boolean clan, Faction faction) {
        return getTechProgression(faction).calcYearAvailability(year, clan);
    }

    /**
     * Represents an unresolved reference to a Unit from a Unit.
     */
    public static class UnitRef extends Unit {
        public UnitRef(UUID id) {
            setId(id);
        }
    }

    /**
     * Represents an unresolved reference to a Person from a Unit.
     */
    public static class UnitPersonRef extends Person {
        public UnitPersonRef(UUID id) {
            super(id);
        }
    }

    public void fixReferences(Campaign campaign) {
        savedPodJobs.forEach(savedJob -> savedJob.fixReferences(campaign));

        if (tech instanceof UnitPersonRef) {
            UUID id = tech.getId();
            tech = campaign.getPlayerForce().getHumanResources().getPerson(id);
            if (tech == null) {
                LOGGER.error("Unit {} ('{}') references missing tech {}", getId(), getName(), id);
            }
        }
        for (int ii = drivers.size() - 1; ii >= 0; --ii) {
            Person driver = drivers.get(ii);
            if (driver instanceof UnitPersonRef) {
                final UUID id1 = driver.getId();
                drivers.set(ii, campaign.getPlayerForce().getHumanResources().getPerson(id1));
                if (drivers.get(ii) == null) {
                    LOGGER.error("Unit {} ('{}') references missing driver {}", getId(), getName(), driver.getId());
                    if (hasMekCommandConsole()) {
                        consoleOperatorOnly = (ii == 0) && (drivers.size() == 2);
                    }
                    drivers.remove(ii);
                }
            }
        }
        for (Person gunner : new HashSet<>(gunners)) {
            if (gunner instanceof UnitPersonRef) {
                final UUID id1 = gunner.getId();
                Person updatedGunner = campaign.getPlayerForce().getHumanResources().getPerson(id1);
                if (updatedGunner != null) {
                    if (!gunners.remove(gunner)) { // Remove gunner person ref & log if it fails
                        LOGGER.warn("Unit {} ('{}') could not remove person ref {}",
                              getId(),
                              getName(),
                              gunner.getId());
                    }
                    if (!gunners.add(updatedGunner)) { // Add gunner person & log if it fails
                        LOGGER.warn("Unit {} ('{}') could not add person {}",
                              getId(),
                              getName(),
                              updatedGunner.getId());
                    }
                } else {
                    LOGGER.error("Unit {} ('{}') references missing gunner {}", getId(), getName(), gunner.getId());
                    gunners.remove(gunner);
                }
            }
        }

        for (int ii = vesselCrew.size() - 1; ii >= 0; --ii) {
            Person crew = vesselCrew.get(ii);
            if (crew instanceof UnitPersonRef) {
                final UUID id1 = crew.getId();
                vesselCrew.set(ii, campaign.getPlayerForce().getHumanResources().getPerson(id1));
                if (vesselCrew.get(ii) == null) {
                    LOGGER.error("Unit {} ('{}') references missing vessel crew {}", getId(), getName(), crew.getId());
                    vesselCrew.remove(ii);
                }
            }
        }

        if (engineer instanceof UnitPersonRef) {
            UUID id = engineer.getId();
            engineer = campaign.getPlayerForce().getHumanResources().getPerson(id);
            if (engineer == null) {
                LOGGER.error("Unit {} ('{}') references missing engineer {}", getId(), getName(), id);
            }
        }

        if (navigator instanceof UnitPersonRef) {
            UUID id = navigator.getId();
            navigator = campaign.getPlayerForce().getHumanResources().getPerson(id);
            if (navigator == null) {
                LOGGER.error("Unit {} ('{}') references missing navigator {}", getId(), getName(), id);
            }
        }

        if (getTechOfficer() instanceof UnitPersonRef) {
            final UUID id = getTechOfficer().getId();
            techOfficer = campaign.getPlayerForce().getHumanResources().getPerson(id);
            if (getTechOfficer() == null) {
                LOGGER.error("Unit {} ('{}') references missing tech officer {}", getId(), getName(), id);
            }
        }

        if (hasTransportShipAssignment()) {
            getTransportShipAssignment().fixReferences(campaign, this);
        }

        if (hasTacticalTransportAssignment()) {
            getTacticalTransportAssignment().fixReferences(campaign, this);
        }

        for (CampaignTransportType campaignTransportType : CampaignTransportType.values()) {
            if (hasTransportedUnits(campaignTransportType)) {
                getTransportedUnitsSummary(campaignTransportType).fixReferences(campaign, this);

                if (campaignTransportType == CampaignTransportType.SHIP_TRANSPORT) {
                    for (Unit transportedUnit : getTransportedUnitsSummary(campaignTransportType)
                                                      .getTransportedUnits()) {
                        if (transportedUnit.hasTransportShipAssignment()) {
                            transportedUnit.getTransportShipAssignment().fixReferences(campaign, transportedUnit);
                        }
                    }
                }

                initializeTransportSpace(campaignTransportType);
            }
        }
    }

    /**
     * Generates a random unit quality based on a 2d6 roll and a modifier.
     *
     * @param modifier the modifier to be applied to the 2d6 roll
     *
     * @return an integer representing the generated unit quality
     *
     * @throws IllegalStateException if an unexpected value is encountered during the switch statement
     */
    public static PartQuality getRandomUnitQuality(int modifier) {
        int roll = Math.clamp((Compute.d6(2) + modifier), 2, 12);

        return switch (roll) {
            case 2, 3 -> QUALITY_A;
            case 4, 5 -> QUALITY_B;
            case 6, 7 -> QUALITY_C;
            case 8, 9 -> QUALITY_D;
            case 10, 11 -> QUALITY_E;
            case 12 -> QUALITY_F;
            default -> throw new IllegalStateException(
                  "Unexpected value in mekhq/campaign/unit/Unit.java/getRandomUnitQuality: " + roll);
        };
    }

    /**
     * Checks for, and resolves, situations where the number of assigned personnel exceeds required crew positions
     * (drivers, gunners, or vessel crew). For each role, if there are more personnel than needed, removes the excess,
     * generates and collects a formatted warning report for each removed person.
     *
     * <p>The returned list contains the warning messages for all removed crew. Removal also invokes formatting and
     * warning colorization for prominent display.</p>
     *
     * @return a list of warning message strings regarding personnel removed due to over-crewing
     *
     * @author Illiani
     * @since 0.50.10
     */
    public List<String> checkForOverCrewing() {
        final String warningString = spanOpeningWithCustomColor(getWarningColor());
        final List<String> reports = new ArrayList<>();

        // Drivers (this will also remove Gunners, if Driver == Gunner)
        int targetDriverCount = getTotalDriverNeeds();
        while (!drivers.isEmpty() && (drivers.size() > targetDriverCount)) {
            Person removedPerson = drivers.getFirst();
            remove(removedPerson, true);

            String keyAffix = entity instanceof Infantry ? "soldier" : "driver";
            String report = getFormattedTextAt(RESOURCE_BUNDLE, "Unit.excessCrew." + keyAffix, warningString,
                  CLOSING_SPAN_TAG, getHyperlinkedName(), removedPerson.getHyperlinkedName());
            reports.add(report);
        }

        // Gunners
        int targetGunnerCount = usesSoloPilot() ? targetDriverCount : getTotalGunnerNeeds();
        while (!gunners.isEmpty() && (gunners.size() > targetGunnerCount)) {
            Iterator<Person> gunnersIterator = gunners.iterator();
            if (gunnersIterator.hasNext()) {
                Person removedPerson = gunnersIterator.next();
                remove(removedPerson, true);
                String report = getFormattedTextAt(RESOURCE_BUNDLE, "Unit.excessCrew.gunner", warningString,
                      CLOSING_SPAN_TAG, getHyperlinkedName(), removedPerson.getHyperlinkedName());
                reports.add(report);
            }
        }

        // Vessel/Vehicle Crew
        int targetCrewCount = getTotalCrewNeeds();
        while (!vesselCrew.isEmpty() && (vesselCrew.size() > targetCrewCount)) {
            Person removedPerson = vesselCrew.getFirst();
            remove(removedPerson, true);
            String report = getFormattedTextAt(RESOURCE_BUNDLE, "Unit.excessCrew.crew", warningString,
                  CLOSING_SPAN_TAG, getHyperlinkedName(), removedPerson.getHyperlinkedName());
            reports.add(report);
        }

        // Other crew types are all singletons, so we shouldn't need to validate them

        return reports;
    }

    public boolean canSalvage(boolean isInSpace) {
        return isEquippedToSalvage(isInSpace) && isFullyCrewed();
    }

    /**
     * Checks whether this unit has what it needs to salvage in the given environment, leaving its crew aside: the
     * entity must be able to perform salvage operations there, and a unit other than a 'Mek also needs cargo space, a
     * naval tug adaptor (in space) or the means to tow (on the ground).
     *
     * <p>{@link #canSalvage(boolean)} also requires the unit to be fully crewed.</p>
     *
     * @param isInSpace {@code true} if the salvage operation takes place in space
     *
     * @return {@code true} if the unit is equipped to salvage in this environment
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isEquippedToSalvage(boolean isInSpace) {
        if (entity == null) {
            return false;
        }

        boolean canPerformSalvage = isInSpace ?
                                          entity.canPerformSpaceSalvageOperations() :
                                          entity.canPerformGroundSalvageOperations();
        if (!canPerformSalvage) {
            return false;
        }

        if (entity instanceof Mek) {
            return true;
        }

        boolean hasCargoCapacity = getCargoCapacityForSalvage() > 0;
        boolean hasNavalTugAdaptor = isInSpace && CamOpsSalvageUtilities.hasNavalTug(entity);
        boolean isTowCapable = !isInSpace && CamOpsSalvageUtilities.isTowCapable(entity);
        return hasCargoCapacity || hasNavalTugAdaptor || isTowCapable;
    }

    /**
     * Determines the appropriate personnel role for the driver/pilot position of this unit's entity.
     *
     * <p>The role is determined based on the entity's type and movement characteristics. For example, 'Meks require
     * MekWarriors, while tanks may require different crew types based on whether they are ground, naval, or VTOL
     * units.</p>
     *
     * @return the personnel role required to operate this entity as a driver/pilot, or {@code null} if the entity is
     *       null or of an unknown type
     *
     * @author Illiani
     * @since 0.50.10
     */
    public @Nullable PersonnelRole getDriverRole() {
        if (getEntity() == null) {
            return null;
        }

        if (getEntity() instanceof LandAirMek) {
            return PersonnelRole.LAM_PILOT;
        } else if (getEntity().isMek()) {
            return PersonnelRole.MEKWARRIOR;
        } else if (getEntity() instanceof Tank) { // instanceof to include Gun Emplacements
            if (getEntity().getMovementMode().isMarine()) {
                return PersonnelRole.VEHICLE_CREW_NAVAL;
            } else if (getEntity().getMovementMode().isVTOL()) {
                return PersonnelRole.VEHICLE_CREW_VTOL;
            } else {
                return PersonnelRole.VEHICLE_CREW_GROUND;
            }
        } else if (getEntity() instanceof ConvFighter) { // do not use entity.isConventionalFighter here
            return PersonnelRole.CONVENTIONAL_AIRCRAFT_PILOT;
        } else if ((getEntity() instanceof SmallCraft) || (getEntity() instanceof Jumpship)) {
            // Small craft fly on Piloting/Spacecraft like DropShips do, so they take a vessel pilot;
            // Person.canDrive asks for the same, and the two must agree or the seat can never be filled.
            return PersonnelRole.VESSEL_PILOT;
        } else if (getEntity().isAerospace()) {
            return PersonnelRole.AEROSPACE_PILOT;
        } else if (getEntity().isBattleArmor()) {
            return PersonnelRole.BATTLE_ARMOUR;
        } else if (getEntity().isConventionalInfantry()) {
            return PersonnelRole.SOLDIER;
        } else if (getEntity().isProtoMek()) {
            return PersonnelRole.PROTOMEK_PILOT;
        } else {
            LOGGER.info("Unknown unit type parsed into getDriverRole(): {}", getEntity().getUnitType());
            return null;
        }
    }

    /**
     * Determines the appropriate personnel role for the gunner position of this unit's entity.
     *
     * <p>The role is determined based on the entity's type and movement characteristics. For most single-crew units
     * ('Meks, aerospace fighters, etc.), the gunner role is the same as the driver role. For multi-crew units like
     * vessels, a separate gunner role exists.</p>
     *
     * @return the personnel role required to operate this entity as a gunner, or {@code null} if the entity is null or
     *       of an unknown type
     *
     * @author Illiani
     * @since 0.50.10
     */
    public @Nullable PersonnelRole getGunnerRole() {
        if (getEntity() == null) {
            return null;
        }

        if (getEntity() instanceof LandAirMek) {
            return PersonnelRole.LAM_PILOT;
        } else if (getEntity().isMek()) {
            return PersonnelRole.MEKWARRIOR;
        } else if (getEntity() instanceof Tank) { // instanceof to include Gun Emplacements
            if (getEntity().getMovementMode().isMarine()) {
                return PersonnelRole.VEHICLE_CREW_NAVAL;
            } else if (getEntity().getMovementMode().isVTOL()) {
                return PersonnelRole.VEHICLE_CREW_VTOL;
            } else {
                return PersonnelRole.VEHICLE_CREW_GROUND;
            }
        } else if (getEntity() instanceof ConvFighter) { // do not use entity.isConventionalFighter here
            return PersonnelRole.CONVENTIONAL_AIRCRAFT_PILOT;
        } else if ((getEntity() instanceof SmallCraft) || (getEntity() instanceof Jumpship)) {
            return PersonnelRole.VESSEL_GUNNER;
        } else if (getEntity().isAerospace()) {
            return PersonnelRole.AEROSPACE_PILOT;
        } else if (getEntity().isBattleArmor()) {
            return PersonnelRole.BATTLE_ARMOUR;
        } else if (getEntity().isConventionalInfantry()) {
            return PersonnelRole.SOLDIER;
        } else if (getEntity().isProtoMek()) {
            return PersonnelRole.PROTOMEK_PILOT;
        } else {
            LOGGER.info("Unknown unit type parsed into getGunnerRole(): {}", getEntity().getUnitType());
            return null;
        }
    }

    @Override
    public Set<Unit> fetchUnitsAtLocation() {
        return Set.of(this);
    }
}
