/*
 * Copyright (c) 2009 - Jay Lawson (jaylawson39 at yahoo.com). All Rights Reserved.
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
package mekhq.campaign.personnel;

import static java.lang.Math.abs;
import static java.lang.Math.clamp;
import static java.lang.Math.floor;
import static java.lang.Math.max;
import static java.lang.Math.min;
import static java.lang.Math.round;
import static megamek.codeUtilities.StringUtility.isNullOrBlank;
import static megamek.common.compute.Compute.d6;
import static megamek.common.compute.Compute.randomInt;
import static megamek.common.enums.SkillLevel.REGULAR;
import static megamek.common.icons.Portrait.DEFAULT_IMAGE_WIDTH;
import static megamek.common.icons.Portrait.DEFAULT_PORTRAIT_FILENAME;
import static megamek.common.icons.Portrait.NO_PORTRAIT_NAME;
import static megamek.common.options.OptionsConstants.UNOFFICIAL_EI_IMPLANT;
import static megamek.common.units.Crew.DEATH;
import static mekhq.MHQConstants.BATTLE_OF_TUKAYYID;
import static mekhq.campaign.enums.DailyReportType.GENERAL;
import static mekhq.campaign.enums.DailyReportType.PERSONNEL;
import static mekhq.campaign.log.LogEntryType.ASSIGNMENT;
import static mekhq.campaign.log.LogEntryType.MEDICAL;
import static mekhq.campaign.log.LogEntryType.PATIENT;
import static mekhq.campaign.log.LogEntryType.PERFORMANCE;
import static mekhq.campaign.personnel.ATOWTraits.BLOODMARK;
import static mekhq.campaign.personnel.ATOWTraits.CONNECTIONS;
import static mekhq.campaign.personnel.ATOWTraits.CONNECTIONS_TARGET_NUMBER;
import static mekhq.campaign.personnel.ATOWTraits.EXTRA_INCOME;
import static mekhq.campaign.personnel.ATOWTraits.FAME;
import static mekhq.campaign.personnel.ATOWTraits.UNLUCKY;
import static mekhq.campaign.personnel.ATOWTraits.WEALTH;
import static mekhq.campaign.personnel.PersonnelOptions.*;
import static mekhq.campaign.personnel.education.EducationController.getAcademy;
import static mekhq.campaign.personnel.enums.BloodGroup.getRandomBloodGroup;
import static mekhq.campaign.personnel.familiarity.Familiarity.FAMILIARITY_THREE_HUNDRED;
import static mekhq.campaign.personnel.medical.BodyLocation.GENERIC;
import static mekhq.campaign.personnel.medical.BodyLocation.INTERNAL;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.AdvancedMedicalAlternate.getAllActiveInjuryEffects;
import static mekhq.campaign.personnel.skills.Aging.getFameAgeModifier;
import static mekhq.campaign.personnel.skills.Attributes.MAXIMUM_ATTRIBUTE_SCORE;
import static mekhq.campaign.personnel.skills.Attributes.MINIMUM_EDGE_SCORE;
import static mekhq.campaign.personnel.skills.InfantryGunnerySkills.INFANTRY_GUNNERY_SKILLS;
import static mekhq.campaign.personnel.skills.SkillModifierData.IGNORE_AGE;
import static mekhq.campaign.personnel.skills.SkillType.*;
import static mekhq.campaign.randomEvents.personalities.PersonalityController.generateReasoning;
import static mekhq.campaign.randomEvents.personalities.PersonalityController.getTraitIndex;
import static mekhq.campaign.reputation.chaosReputation.ChaosReputation.STARTING_REPUTATION_SCORE;
import static mekhq.utilities.MHQInternationalization.getFormattedText;
import static mekhq.utilities.MHQInternationalization.getFormattedTextAt;
import static mekhq.utilities.MHQInternationalization.getTextAt;
import static mekhq.utilities.ReportingUtilities.CLOSING_SPAN_TAG;
import static mekhq.utilities.ReportingUtilities.getAmazingColor;
import static mekhq.utilities.ReportingUtilities.getNegativeColor;
import static mekhq.utilities.ReportingUtilities.getPositiveColor;
import static mekhq.utilities.ReportingUtilities.getWarningColor;
import static mekhq.utilities.ReportingUtilities.spanOpeningWithCustomColor;

import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.swing.ImageIcon;

import jakarta.annotation.Nonnull;
import jakarta.annotation.Nullable;
import megamek.Version;
import megamek.client.generator.RandomNameGenerator;
import megamek.codeUtilities.MathUtility;
import megamek.codeUtilities.ObjectUtility;
import megamek.common.TargetRollModifier;
import megamek.common.TechConstants;
import megamek.common.battleArmor.BattleArmor;
import megamek.common.enums.Gender;
import megamek.common.enums.SkillLevel;
import megamek.common.equipment.HandheldWeapon;
import megamek.common.icons.Portrait;
import megamek.common.icons.portrait.BuiltPortraits;
import megamek.common.icons.portrait.PortraitImplantKind;
import megamek.common.options.IOption;
import megamek.common.options.IOptionGroup;
import megamek.common.options.OptionsConstants;
import megamek.common.options.PilotOptions;
import megamek.common.rolls.TargetRoll;
import megamek.common.units.*;
import megamek.common.util.fileUtils.AbstractDirectory;
import megamek.logging.MMLogger;
import mekhq.MHQStaticDirectoryManager;
import mekhq.MekHQ;
import mekhq.Utilities;
import mekhq.campaign.AbstractLocation;
import mekhq.campaign.Campaign;
import mekhq.campaign.ExtraData;
import mekhq.campaign.ForceHumanResources;
import mekhq.campaign.LocalPersonnel;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.events.persons.PersonChangedEvent;
import mekhq.campaign.events.persons.PersonStatusChangedEvent;
import mekhq.campaign.finances.Finances;
import mekhq.campaign.finances.Money;
import mekhq.campaign.finances.enums.TransactionType;
import mekhq.campaign.force.Formation;
import mekhq.campaign.location.AcademyCampusLocation;
import mekhq.campaign.location.ILocatable;
import mekhq.campaign.location.ILocation;
import mekhq.campaign.location.LocationNode;
import mekhq.campaign.location.LocationUtils;
import mekhq.campaign.log.LogEntry;
import mekhq.campaign.log.LogEntryFactory;
import mekhq.campaign.log.LogEntryType;
import mekhq.campaign.log.MedicalLogger;
import mekhq.campaign.log.PersonalLogger;
import mekhq.campaign.log.ServiceLogger;
import mekhq.campaign.parts.Part;
import mekhq.campaign.parts.PodSpace;
import mekhq.campaign.parts.Refit;
import mekhq.campaign.parts.SparePartTechSkills;
import mekhq.campaign.personnel.education.Academy;
import mekhq.campaign.personnel.enums.*;
import mekhq.campaign.personnel.enums.education.EducationLevel;
import mekhq.campaign.personnel.enums.education.EducationStage;
import mekhq.campaign.personnel.familiarity.Familiarity;
import mekhq.campaign.personnel.familyTree.Genealogy;
import mekhq.campaign.personnel.generator.BuiltPortraitGenerator;
import mekhq.campaign.personnel.generator.DefaultPersonnelGenerator;
import mekhq.campaign.personnel.generator.SingleSpecialAbilityGenerator;
import mekhq.campaign.personnel.medical.BodyLocation;
import mekhq.campaign.personnel.medical.advancedMedical.InjuryTypes;
import mekhq.campaign.personnel.medical.advancedMedical.InjuryUtil;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.AdvancedMedicalAlternate;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.AlternateInjuries;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.InjuryEffect;
import mekhq.campaign.personnel.medical.advancedMedicalAlternate.InjurySubType;
import mekhq.campaign.personnel.quartermaster.ArmorKitCatalog;
import mekhq.campaign.personnel.quartermaster.EquipmentKitCatalog;
import mekhq.campaign.personnel.quartermaster.KitSlot;
import mekhq.campaign.personnel.ranks.Rank;
import mekhq.campaign.personnel.ranks.RankSystem;
import mekhq.campaign.personnel.ranks.RankValidator;
import mekhq.campaign.personnel.ranks.Ranks;
import mekhq.campaign.personnel.skills.AttributeCheck;
import mekhq.campaign.personnel.skills.Attributes;
import mekhq.campaign.personnel.skills.InfantryGunnerySkills;
import mekhq.campaign.personnel.skills.Skill;
import mekhq.campaign.personnel.skills.SkillCheck;
import mekhq.campaign.personnel.skills.SkillModifierData;
import mekhq.campaign.personnel.skills.SkillType;
import mekhq.campaign.personnel.skills.Skills;
import mekhq.campaign.personnel.skills.enums.SkillAttribute;
import mekhq.campaign.personnel.skills.enums.SkillSubType;
import mekhq.campaign.randomEvents.personalities.Aggression;
import mekhq.campaign.randomEvents.personalities.Ambition;
import mekhq.campaign.randomEvents.personalities.Greed;
import mekhq.campaign.randomEvents.personalities.PersonalityController;
import mekhq.campaign.randomEvents.personalities.PersonalityQuirk;
import mekhq.campaign.randomEvents.personalities.PersonalityTraitType;
import mekhq.campaign.randomEvents.personalities.Reasoning;
import mekhq.campaign.randomEvents.personalities.Social;
import mekhq.campaign.randomEvents.prisoners.PrisonerStatus;
import mekhq.campaign.storyArc.StoryPortrait;
import mekhq.campaign.unit.Unit;
import mekhq.campaign.unit.enums.CrewSeat;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.Planet;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.work.IPartWork;
import mekhq.utilities.MHQXMLUtility;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 * @author Justin "Windchild" Bowen
 */
public class Person implements ILocatable {
    // region Variable Declarations
    public static final Map<Integer, Money> MEKWARRIOR_AERO_RANSOM_VALUES;
    public static final Map<Integer, Money> OTHER_RANSOM_VALUES;

    private static final String DELIMITER = "::";

    /**
     * Campaign Operations doesn't have a cap on Fatigue, but does stop tracking Fatigue at 17 points. With this in
     * mind, we have opted to set a cap on fatigue of 30. This is to ensure the player isn't placed in a situation where
     * a character could conceivably accumulate hundreds of Fatigue. At a certain point you can't get more tired
     */
    private static final int FATIGUE_CAP = 30;
    /**
     * Some modifiers can reduce Fatigue below 0, but fatigue cannot directly be reduced to below zero. We use this
     * constant to ensure this is the case.
     */
    private static final int FATIGUE_MINIMUM = 0;


    private PersonAwardController awardController;

    private LocationNode locationNode = new LocationNode(this);

    // region Family Variables
    // Lineage
    private final Genealogy genealogy;

    // region Procreation
    private LocalDate dueDate;
    private LocalDate expectedDueDate;
    // endregion Procreation
    // endregion Family Variables

    private UUID id;

    // region Name
    private transient String fullName; // this is a runtime variable, and shouldn't be saved
    private String preNominal;
    private String givenName;
    private String surname;
    private String postNominal;
    private String maidenName;
    private String callsign;
    // endregion Name

    private Gender gender;
    private BloodGroup bloodGroup;

    private Portrait portrait;

    private PersonnelRole primaryRole;
    private PersonnelRole secondaryRole;

    private ROMDesignation primaryDesignator;
    private ROMDesignation secondaryDesignator;

    private String biography;
    private LocalDate birthday;
    private int ageForAttributeModifiers;
    private LocalDate joinedCampaign;
    private LocalDate recruitment;
    private LocalDate lastRankChangeDate;
    private LocalDate dateOfDeath;
    private List<LogEntry> personnelLog;
    private List<LogEntry> medicalLog;
    private List<LogEntry> patientLog;
    private List<LogEntry> scenarioLog;
    private List<LogEntry> assignmentLog;
    private List<LogEntry> performanceLog;

    // this is used by autoAwards to abstract the support person of the year award
    private int autoAwardSupportPoints;

    private LocalDate retirement;
    private int loyalty;
    private int fatigue;
    private int permanentFatigue;
    private Boolean isRecoveringFromFatigue;
    private boolean isOnFatigueLeave;

    private Skills skills;
    private PersonnelOptions options;
    private boolean hasGainedVeterancySPA;
    private int toughness;
    private String armorKitName;
    private String intendedArmorKitName;
    private String repairKitName;
    private String intendedRepairKitName;
    private String secondaryKitName;
    private String intendedSecondaryKitName;
    private int chaosCampaignReputation;
    private int chaosCampaignCriminalRecord;
    private Attributes atowAttributes;

    // If new Traits are added, make sure to also add them to LifePathDataTraitLookup
    private int connections;
    private int wealth;
    private ExtraIncome extraIncome;
    private boolean hasPerformedExtremeExpenditure;
    private int fame;
    private int unlucky;
    private int bloodmark;
    private List<LocalDate> bloodhuntSchedule;

    private PersonnelStatus status;
    private int xp;
    private int totalXPEarnings;
    private int acquisitions;
    private Money salary;
    private Money totalEarnings;
    private int hits;
    private int hitsPrior;
    private PrisonerStatus prisonerStatus;

    // phenotype and background
    private Phenotype phenotype;
    private String bloodname;
    /**
     * The Bloodname House this warrior was bred from. Every trueborn has one; only those who win a Trial of Bloodright
     * earn the right to carry its name, which is what {@link #bloodname} records.
     */
    private String bloodhouse;

    /**
     * How this warrior's genetic legacy is used in their Clan's breeding program. Only a Bloodnamed trueborn's legacy
     * is ever in use, and the role does not follow from the warrior's own sex.
     */
    private GeneticLegacyRole geneticLegacyRole;
    private Faction originFaction;
    private Planet originPlanet;
    private LocalDate becomingBondsmanEndDate;

    // assignments
    private Unit unit;
    private UUID lastAssignedUnitId;
    private CrewSeat lastAssignedCrewSeat;
    private UUID doctorId;
    private List<Unit> techUnits;

    private int vocationalXPTimer;

    // days of rest
    private int daysToWaitForHealing;

    // Our rank
    private RankSystem rankSystem;
    private int rank;
    private int rankLevel;

    private ManeiDominiClass maneiDominiClass;
    private ManeiDominiRank maneiDominiRank;

    // stuff to track for support teams
    private int minutesLeft;
    private int overtimeLeft;
    private int nTasks;
    private boolean engineer;
    public static final int PRIMARY_ROLE_SUPPORT_TIME = 480;
    public static final int PRIMARY_ROLE_OVERTIME_SUPPORT_TIME = 240;
    public static final int SECONDARY_ROLE_SUPPORT_TIME = 240;
    public static final int SECONDARY_ROLE_OVERTIME_SUPPORT_TIME = 120;

    // region Advanced Medical
    private List<Injury> injuries;
    private List<String> planetaryInoculations;
    private List<String> canonDiseaseInoculations;
    // endregion Advanced Medical

    // region Against the Bot
    private int originalUnitWeight; // uses EntityWeightClass with 0 (Extra-Light) for no original unit
    public static final int TECH_IS1 = 0;
    public static final int TECH_IS2 = 1;
    public static final int TECH_CLAN = 2;
    private int originalUnitTech;
    private UUID originalUnitId;
    // endregion Against the Bot

    // region Education
    private EducationLevel eduHighestEducation;
    private String eduAcademyName;
    private String eduAcademySet;
    private String eduAcademyNameInSet;
    private String eduAcademyFaction;
    private int eduCourseIndex;
    private EducationStage eduEducationStage;
    private int eduJourneyTime;
    private int eduEducationTime;
    private int eduDaysOfTravel;
    private transient String legacyEduAcademySystem;
    private List<UUID> eduTagAlongs;
    private UUID eduOriginBaseId;
    private List<String> eduFailedApplications;
    private double trainingForceEducationTime;
    // endregion Education

    // region Chassis Familiarity
    private Map<String, Integer> chassisFamiliarity;
    // endregion Chassis Familiarity

    // region Personality
    private Aggression aggression;
    private int aggressionDescriptionIndex;
    private Ambition ambition;
    private int ambitionDescriptionIndex;
    private Greed greed;
    private int greedDescriptionIndex;
    private Social social;
    private int socialDescriptionIndex;
    private PersonalityQuirk personalityQuirk;
    private int personalityQuirkDescriptionIndex;
    private String personalityDescription;
    private String personalityInterviewNotes;
    private Reasoning reasoning;
    private int performanceExamScore;
    // endregion Personality

    // region SPAs
    private String storedGivenName;
    private String storedSurname;
    private int storedLoyalty;
    private Faction storedOriginFaction;
    private Aggression storedAggression;
    private int storedAggressionDescriptionIndex;
    private Ambition storedAmbition;
    private int storedAmbitionDescriptionIndex;
    private Greed storedGreed;
    private int storedGreedDescriptionIndex;
    private Social storedSocial;
    private int storedSocialDescriptionIndex;
    private PersonalityQuirk storedPersonalityQuirk;
    private int storedPersonalityQuirkDescriptionIndex;
    private Reasoning storedReasoning;
    private boolean sufferingFromClinicalParanoia;
    private boolean darkSecretRevealed;
    private LocalDate burnedConnectionsEndDate;
    // endregion SPAs

    // region Flags
    private boolean clanPersonnel;
    private boolean commander;
    private boolean secondInCommand;
    private boolean divorceable;
    private boolean founder; // +1 share if using shares system
    private boolean immortal;
    private boolean quickTrainIgnore;
    private boolean salvageSupervisor;
    private boolean leadNegotiator;
    // Senior appointments. Booleans in the same mould as secondInCommand and salvageSupervisor, so a
    // caller can ask "who is the CMO?" as a predicate rather than matching a string. A post is a
    // position within a command, distinct from rank (what someone is) and role (what they do).
    private boolean chiefMedicalOfficer;
    private boolean headTechnician;
    private boolean chiefAdministrator;
    // The head of one specific department, which their primary role identifies - a Mek Tech holding
    // this is the head Mek Tech. One flag rather than one per department, so adding a personnel role
    // does not mean adding a field here.
    private boolean departmentHead;
    private boolean underProtection;
    private boolean neverAssignMaintenanceAutomatically;
    private boolean coverIllicitMedicalExpenses;
    private boolean blockMaternityLeave;
    // this is a flag used in determine whether a person is a potential marriage candidate provided that they are not
    // married, are old enough, etc.
    @Deprecated(since = "0.50.10", forRemoval = true)
    private boolean marriageable;
    private boolean prefersMen;
    private boolean prefersWomen;
    // this is a flag used in random procreation to determine whether to attempt to
    // procreate
    private boolean wantsChildren;
    private boolean hidePersonality;
    // endregion Flags

    // Cache
    private transient Integer advancedAsTechContribution = null;

    // Generic extra data, for use with plugins and mods
    private ExtraData extraData;

    /** @deprecated Use {@link #RESOURCE_BUNDLE} instead for all new strings */
    @Deprecated(since = "0.50.10")
    private final static ResourceBundle resources = ResourceBundle.getBundle("mekhq.resources.Personnel",
          MekHQ.getMHQOptions().getLocale());
    private static final String RESOURCE_BUNDLE = "mekhq.resources.Personnel";
    private static final MMLogger LOGGER = MMLogger.create(Person.class);

    // <51.01 compatibility: Natural Aptitude used to be a pair of SPAs, before it became a property of each skill
    private static final String LEGACY_NATURAL_APTITUDE_GUNNERY = "aptitude_gunnery";
    private static final String LEGACY_NATURAL_APTITUDE_PILOTING = "aptitude_piloting";

    private transient boolean hasUnresolvedLegacyNaturalAptitudeGunnery;
    private transient boolean hasUnresolvedLegacyNaturalAptitudePiloting;

    // Compatibility: the Transport Negotiator SPA was removed once transport pay covered the real jump cost
    private static final String LEGACY_TRANSPORT_NEGOTIATOR = "unofficial_transport_negotiator";
    static final int LEGACY_TRANSPORT_NEGOTIATOR_XP_COST = 100;

    private transient boolean hasUnloggedTransportNegotiatorRefund;

    // initializes the AtB ransom values
    static {
        MEKWARRIOR_AERO_RANSOM_VALUES = new HashMap<>();

        // no official AtB rules for really inexperienced scrubs, but...
        MEKWARRIOR_AERO_RANSOM_VALUES.put(EXP_NONE, Money.of(2500));

        // no official AtB rules for really inexperienced scrubs, but...
        MEKWARRIOR_AERO_RANSOM_VALUES.put(EXP_ULTRA_GREEN, Money.of(5000));

        MEKWARRIOR_AERO_RANSOM_VALUES.put(EXP_GREEN, Money.of(10000));
        MEKWARRIOR_AERO_RANSOM_VALUES.put(EXP_REGULAR, Money.of(25000));
        MEKWARRIOR_AERO_RANSOM_VALUES.put(EXP_VETERAN, Money.of(50000));
        MEKWARRIOR_AERO_RANSOM_VALUES.put(EXP_ELITE, Money.of(100000));
        MEKWARRIOR_AERO_RANSOM_VALUES.put(EXP_HEROIC, Money.of(150000));
        MEKWARRIOR_AERO_RANSOM_VALUES.put(EXP_LEGENDARY, Money.of(200000));

        OTHER_RANSOM_VALUES = new HashMap<>();
        OTHER_RANSOM_VALUES.put(EXP_NONE, Money.of(1250));
        OTHER_RANSOM_VALUES.put(EXP_ULTRA_GREEN, Money.of(2500));
        OTHER_RANSOM_VALUES.put(EXP_GREEN, Money.of(5000));
        OTHER_RANSOM_VALUES.put(EXP_REGULAR, Money.of(10000));
        OTHER_RANSOM_VALUES.put(EXP_VETERAN, Money.of(25000));
        OTHER_RANSOM_VALUES.put(EXP_ELITE, Money.of(50000));
        OTHER_RANSOM_VALUES.put(EXP_HEROIC, Money.of(100000));
        OTHER_RANSOM_VALUES.put(EXP_LEGENDARY, Money.of(150000));
    }
    // endregion Variable Declarations

    // region Constructors
    public Person(final UUID id) {
        this.id = id;
        this.genealogy = new Genealogy(this);
    }

    public Person(final Campaign campaign) {
        this(RandomNameGenerator.UNNAMED, RandomNameGenerator.UNNAMED_SURNAME, campaign);
    }

    public Person(final Campaign campaign, final String factionCode) {
        this(RandomNameGenerator.UNNAMED, RandomNameGenerator.UNNAMED_SURNAME, campaign, factionCode);
    }

    public Person(final String givenName, final String surname, final Campaign campaign) {
        this(givenName, surname, campaign, campaign.getPlayerForce().getFaction().getShortName());
    }

    public Person(final String givenName, final String surname, final @Nullable Campaign campaign,
          final String factionCode) {
        this("", givenName, surname, "", campaign, factionCode);
    }

    /**
     * Primary Person constructor, variables are initialized in the exact same order as they are saved to the XML file
     *
     * @param preNominal  the person's pre-nominal
     * @param givenName   the person's given name
     * @param surname     the person's surname
     * @param postNominal the person's post-nominal
     * @param campaign    the campaign this person is a part of, or null (unit testing only)
     * @param factionCode the faction this person was borne into
     */
    public Person(final String preNominal, final String givenName, final String surname, final String postNominal,
          final @Nullable Campaign campaign, final String factionCode) {
        // We assign the variables in XML file order
        id = UUID.randomUUID();

        // region Name
        setPreNominalDirect(preNominal);
        setGivenNameDirect(givenName);
        setSurnameDirect(surname);
        setPostNominalDirect(postNominal);
        setMaidenName(null); // this is set to null to handle divorce cases
        setCallsignDirect("");
        // endregion Name

        primaryRole = PersonnelRole.NONE;
        secondaryRole = PersonnelRole.NONE;
        primaryDesignator = ROMDesignation.NONE;
        secondaryDesignator = ROMDesignation.NONE;
        setDateOfBirth(LocalDate.now());

        originFaction = Factions.getInstance().getFaction(factionCode);
        originPlanet = null;
        becomingBondsmanEndDate = null;
        phenotype = Phenotype.NONE;
        bloodname = "";
        bloodhouse = "";
        geneticLegacyRole = GeneticLegacyRole.NONE;
        biography = "";
        this.genealogy = new Genealogy(this);
        dueDate = null;
        expectedDueDate = null;
        setPortrait(new Portrait());
        setXPDirect(0);
        setTotalXPEarnings(0);
        daysToWaitForHealing = 0;
        setGender(Gender.MALE);
        setRankSystemDirect((campaign == null) ? null : campaign.getPlayerForce().getRankSystem());
        setRank(0);
        setRankLevel(0);
        setManeiDominiClassDirect(ManeiDominiClass.NONE);
        setManeiDominiRankDirect(ManeiDominiRank.NONE);
        nTasks = 0;
        doctorId = null;
        lastAssignedUnitId = null;
        lastAssignedCrewSeat = null;
        salary = Money.of(-1);
        totalEarnings = Money.of(0);
        status = PersonnelStatus.ACTIVE;
        prisonerStatus = PrisonerStatus.FREE;
        hits = 0;
        hitsPrior = 0;
        toughness = 0;
        armorKitName = ArmorKitCatalog.DEFAULT_ARMOR_KIT_NAME;
        chaosCampaignReputation = STARTING_REPUTATION_SCORE;
        chaosCampaignCriminalRecord = 0;
        hasGainedVeterancySPA = false;
        connections = 0;
        wealth = 0;
        extraIncome = ExtraIncome.ZERO;
        hasPerformedExtremeExpenditure = false;
        fame = 0;
        unlucky = 0;
        bloodmark = 0;
        bloodhuntSchedule = new ArrayList<>();
        atowAttributes = new Attributes();
        dateOfDeath = null;
        recruitment = null;
        joinedCampaign = null;
        lastRankChangeDate = null;
        autoAwardSupportPoints = 0;
        retirement = null;
        loyalty = 9;
        fatigue = 0;
        permanentFatigue = 0;
        isRecoveringFromFatigue = false;
        isOnFatigueLeave = false;
        skills = new Skills();
        options = new PersonnelOptions();
        techUnits = new ArrayList<>();
        chassisFamiliarity = new HashMap<>();
        personnelLog = new ArrayList<>();
        medicalLog = new ArrayList<>();
        patientLog = new ArrayList<>();
        scenarioLog = new ArrayList<>();
        assignmentLog = new ArrayList<>();
        performanceLog = new ArrayList<>();
        awardController = new PersonAwardController(this);
        injuries = new ArrayList<>();
        planetaryInoculations = new ArrayList<>();
        canonDiseaseInoculations = new ArrayList<>();
        originalUnitWeight = EntityWeightClass.WEIGHT_ULTRA_LIGHT;
        originalUnitTech = TECH_IS1;
        originalUnitId = null;
        acquisitions = 0;
        eduHighestEducation = EducationLevel.EARLY_CHILDHOOD;
        eduAcademyName = null;
        eduCourseIndex = 0;
        eduEducationStage = EducationStage.NONE;
        eduJourneyTime = 0;
        eduEducationTime = 0;
        eduDaysOfTravel = 0;
        eduTagAlongs = new ArrayList<>();
        eduOriginBaseId = null;
        eduFailedApplications = new ArrayList<>();
        eduAcademySet = null;
        eduAcademyNameInSet = null;
        eduAcademyFaction = null;
        trainingForceEducationTime = 0.0;
        aggression = Aggression.NONE;
        aggressionDescriptionIndex = randomInt(Aggression.MAXIMUM_VARIATIONS);
        ambition = Ambition.NONE;
        ambitionDescriptionIndex = randomInt(Ambition.MAXIMUM_VARIATIONS);
        greed = Greed.NONE;
        greedDescriptionIndex = randomInt(Greed.MAXIMUM_VARIATIONS);
        social = Social.NONE;
        socialDescriptionIndex = randomInt(Social.MAXIMUM_VARIATIONS);
        personalityQuirk = PersonalityQuirk.NONE;
        personalityQuirkDescriptionIndex = randomInt(PersonalityQuirk.MAXIMUM_VARIATIONS);
        reasoning = Reasoning.AVERAGE;
        performanceExamScore = 50;
        personalityDescription = "";
        personalityInterviewNotes = "";
        storedLoyalty = 0;
        storedAggression = Aggression.NONE;
        storedAggressionDescriptionIndex = 0;
        storedAmbition = Ambition.NONE;
        storedAmbitionDescriptionIndex = 0;
        storedGreed = Greed.NONE;
        storedGreedDescriptionIndex = 0;
        storedSocial = Social.NONE;
        storedSocialDescriptionIndex = 0;
        storedPersonalityQuirk = PersonalityQuirk.NONE;
        storedPersonalityQuirkDescriptionIndex = 0;
        storedReasoning = Reasoning.AVERAGE;
        sufferingFromClinicalParanoia = false;
        darkSecretRevealed = false;
        burnedConnectionsEndDate = null;

        // This assigns minutesLeft and overtimeLeft. Must be after skills to avoid an NPE.
        if (campaign != null) {
            // The reason for this paranoid checking is to allow us to Unit Test with real Person objects without
            // needing
            // to initialize CampaignOptions
            CampaignOptions campaignOptions = campaign.getCampaignOptions();

            if (campaignOptions != null) {
                resetMinutesLeft(campaignOptions.get(CampaignOption.TECHS_USE_ADMINISTRATION));
                salvageSupervisor = campaignOptions.get(CampaignOption.IS_ENABLE_SALVAGE_FLAG_BY_DEFAULT);
            }
        }
        underProtection = false;
        neverAssignMaintenanceAutomatically = false;
        coverIllicitMedicalExpenses = true;
        blockMaternityLeave = false;

        // region Flags
        setClanPersonnel(originFaction.isClan());
        setCommander(false);
        setSecondInCommand(false);
        setDivorceable(true);
        setFounder(false);
        setImmortal(false);
        setQuickTrainIgnore(false);
        setPrefersMen(false);
        setPrefersWomen(false);
        setWantsChildren(true);
        // endregion Flags

        extraData = new ExtraData();

        // Initialize Data based on these settings
        setFullName();
    }
    // endregion Constructors

    public Phenotype getPhenotype() {
        return phenotype;
    }

    public void setPhenotype(final Phenotype phenotype) {
        this.phenotype = phenotype;
    }

    public @Nullable String getBloodname() {
        return bloodname;
    }

    public void setBloodname(final String bloodname) {
        this.bloodname = bloodname;
        setFullName();
    }

    /**
     * The Bloodname House this warrior descends from, which every trueborn has whether or not they have won the right
     * to use its name.
     *
     * <p>Unlike {@link #getBloodname()} this does not form part of the warrior's name. A warrior of the
     * Ward House is not called Ward until they win a Trial of Bloodright.</p>
     *
     * @return the House's Bloodname, or an empty string for a freeborn or an unrecorded descent
     */
    public @Nullable String getBloodhouse() {
        return bloodhouse;
    }

    public void setBloodhouse(final String bloodhouse) {
        this.bloodhouse = bloodhouse;
    }

    /**
     * @return how this warrior's legacy is used in the breeding program; never {@code null}
     */
    public GeneticLegacyRole getGeneticLegacyRole() {
        return geneticLegacyRole;
    }

    /**
     * @param geneticLegacyRole the role to record; {@code null} is stored as {@link GeneticLegacyRole#NONE}
     */
    public void setGeneticLegacyRole(final @Nullable GeneticLegacyRole geneticLegacyRole) {
        this.geneticLegacyRole = (geneticLegacyRole == null) ? GeneticLegacyRole.NONE : geneticLegacyRole;
    }

    /**
     * @return {@code true} if this person descends from a recorded Bloodname House
     */
    public boolean hasBloodhouse() {
        return (bloodhouse != null) && !bloodhouse.isBlank();
    }

    public Faction getOriginFaction() {
        return originFaction;
    }

    public void setOriginFaction(final Faction originFaction) {
        this.originFaction = originFaction;
    }

    Faction getStoredOriginFaction() {
        return storedOriginFaction;
    }

    void setStoredOriginFaction(final Faction originFaction) {
        this.storedOriginFaction = originFaction;
    }

    public Planet getOriginPlanet() {
        return originPlanet;
    }

    public void setOriginPlanet(final Planet originPlanet) {
        this.originPlanet = originPlanet;
    }

    public LocalDate getBecomingBondsmanEndDate() {
        return becomingBondsmanEndDate;
    }

    public void setBecomingBondsmanEndDate(final LocalDate becomingBondsmanEndDate) {
        this.becomingBondsmanEndDate = becomingBondsmanEndDate;
    }

    public PrisonerStatus getPrisonerStatus() {
        return prisonerStatus;
    }

    /**
     * This requires expanded checks because a number of functionalities are strictly dependent on the current person's
     * prisoner status.
     *
     * @param campaign       the campaign the person is a part of
     * @param prisonerStatus The new prisoner status for the person in question
     * @param log            whether to log the change or not
     */
    public void setPrisonerStatus(final Campaign campaign, final PrisonerStatus prisonerStatus, final boolean log) {
        // This must be processed completely, as the unchanged prisoner status of Free
        // to Free is
        // used during recruitment

        final boolean freed = !getPrisonerStatus().isFree();
        final boolean isPrisoner = prisonerStatus.isCurrentPrisoner();
        setPrisonerStatusDirect(prisonerStatus);

        // Now, we need to fix values and ranks based on the Person's status
        switch (prisonerStatus) {
            case PRISONER:
            case PRISONER_DEFECTOR:
            case BECOMING_BONDSMAN:
                setRecruitment(null);
                setLastRankChangeDate(null);
                if (log) {
                    if (isPrisoner) {
                        ServiceLogger.madePrisoner(this,
                              campaign.getLocalDate(),
                              campaign.getPlayerForce().getName(),
                              "");
                    } else {
                        ServiceLogger.madeBondsman(this,
                              campaign.getLocalDate(),
                              campaign.getPlayerForce().getName(),
                              "");
                    }
                }
                break;
            case BONDSMAN:
                LocalDate today = campaign.getLocalDate();
                setRecruitment(today);
                setLastRankChangeDate(today);
                break;
            case FREE:
                if (!getPrimaryRole().isDependent()) {
                    setRecruitment(campaign.getLocalDate());
                    setLastRankChangeDate(campaign.getLocalDate());
                }

                if (log) {
                    if (freed) {
                        ServiceLogger.freed(this, campaign.getLocalDate(), campaign.getPlayerForce().getName(), "");
                    } else {
                        ServiceLogger.joined(this, campaign.getLocalDate(), campaign.getPlayerForce().getName(), "");
                    }
                }
                break;
        }

        if (!prisonerStatus.isFree()) {
            if (getUnit() != null) {
                getUnit().remove(this, true);
            }
        }

        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    /**
     * This is public for unit testing reasons
     *
     * @param prisonerStatus the person's new prisoner status
     */
    public void setPrisonerStatusDirect(final PrisonerStatus prisonerStatus) {
        this.prisonerStatus = prisonerStatus;
    }

    // region Text Getters
    public String pregnancyStatus() {
        return isPregnant() ? " (Pregnant)" : "";
    }
    // endregion Text Getters

    // region Name

    /**
     * @return the person's full name
     */
    public String getFullName() {
        return fullName;
    }

    /**
     * @return a hyperlinked string for the person's name
     */
    public String getHyperlinkedName() {
        return String.format("<a href='PERSON:%s'>%s</a>", getId(), getFullName());
    }

    /**
     * This is used to create the full name of the person, based on their first and last names
     */
    public void setFullName() {
        final String lastName = getLastName();
        setFullNameDirect(getFirstName() +
                                (getCallsign().isBlank() ? "" : (" \"" + getCallsign() + '"')) +
                                (lastName.isBlank() ? "" : ' ' + lastName));
    }

    /**
     * @param fullName this sets the full name to be equal to the input string. This can ONLY be called by
     *                 {@link Person#setFullName()} or its overrides.
     */
    protected void setFullNameDirect(final String fullName) {
        this.fullName = fullName;
    }

    /**
     * @return a String containing the person's first name including their pre-nominal
     */
    public String getFirstName() {
        return (getPreNominal().isBlank() ? "" : (getPreNominal() + ' ')) + getGivenName();
    }

    /**
     * Return a full last name which may be a bloodname or a surname with or without a post-nominal. A bloodname will
     * overrule a surname, but we do not disallow surnames for clan personnel, if the player wants to input them
     *
     * @return a String of the person's last name
     */
    public String getLastName() {
        String lastName = !isNullOrBlank(getBloodname()) ?
                                getBloodname() :
                                !isNullOrBlank(getSurname()) ? getSurname() : "";
        if (!isNullOrBlank(getPostNominal())) {
            lastName += (lastName.isBlank() ? "" : " ") + getPostNominal();
        }
        return lastName;
    }

    /**
     * @return the person's pre-nominal
     */
    public String getPreNominal() {
        return preNominal;
    }

    /**
     * @param preNominal the person's new pre-nominal
     */
    public void setPreNominal(final String preNominal) {
        setPreNominalDirect(preNominal);
        setFullName();
    }

    protected void setPreNominalDirect(final String preNominal) {
        this.preNominal = preNominal;
    }

    /**
     * @return the person's given name
     */
    public String getGivenName() {
        return givenName;
    }

    /**
     * @param givenName the person's new given name
     */
    public void setGivenName(final String givenName) {
        setGivenNameDirect(givenName);
        setFullName();
    }

    protected void setGivenNameDirect(final String givenName) {
        this.givenName = givenName;
    }

    String getStoredGivenName() {
        return storedGivenName;
    }

    void setStoredGivenName(String storedGivenName) {
        this.storedGivenName = storedGivenName;
    }

    /**
     * @return the person's surname
     */
    public String getSurname() {
        return surname;
    }

    /**
     * @param surname the person's new surname
     */
    public void setSurname(final String surname) {
        setSurnameDirect(surname);
        setFullName();
    }

    protected void setSurnameDirect(final String surname) {
        this.surname = surname;
    }

    String getStoredSurname() {
        return storedSurname;
    }

    void setStoredSurname(String storedSurname) {
        this.storedSurname = storedSurname;
    }

    /**
     * @return the person's post-nominal
     */
    public String getPostNominal() {
        return postNominal;
    }

    /**
     * @param postNominal the person's new post-nominal
     */
    public void setPostNominal(final String postNominal) {
        setPostNominalDirect(postNominal);
        setFullName();
    }

    protected void setPostNominalDirect(final String postNominal) {
        this.postNominal = postNominal;
    }

    /**
     * @return the person's maiden name
     */
    public @Nullable String getMaidenName() {
        return maidenName;
    }

    /**
     * @param maidenName the person's new maiden name
     */
    public void setMaidenName(final @Nullable String maidenName) {
        this.maidenName = maidenName;
    }

    /**
     * @return the person's callsign
     */
    public String getCallsign() {
        return callsign;
    }

    /**
     * @param callsign the person's new callsign
     */
    public void setCallsign(final String callsign) {
        setCallsignDirect(callsign);
        setFullName();
    }

    protected void setCallsignDirect(final String callsign) {
        this.callsign = callsign;
    }

    /**
     * This method is used to migrate names from being a joined name to split between given name and surname, as part of
     * the Personnel changes in MekHQ 0.47.4, and is used to migrate from MM-style names to MHQ-style names
     *
     * @param text text containing the name to be migrated
     */
    public void migrateName(final String text) {
        // How this works:
        // Takes the input name, and splits it into individual parts.
        // Then, it depends on whether the person is Clan or not.
        // For Clan names:
        // Takes the input name, and assumes that person does not have a surname
        // Bloodnames are assumed to have been assigned by MekHQ
        // For Inner Sphere names:
        // Depending on the length of the resulting array, the name is processed
        // differently
        // Array of length 1: the name is assumed to not have a surname, just a given
        // name
        // Array of length 2: the name is assumed to be a given name and a surname
        // Array of length 3: the name is assumed to be a given name and two surnames
        // Array of length 4+: the name is assumed to be as many given names as possible
        // and two surnames
        //
        // Then, the full name is set
        final String[] name = text.trim().split("\\s+");
        final StringBuilder givenName = new StringBuilder(name[0]);

        if (isClanPersonnel()) {
            if (name.length > 1) {
                int i;
                for (i = 1; i < name.length - 1; i++) {
                    givenName.append(' ').append(name[i]);
                }

                if (!(!isNullOrBlank(getBloodname()) && getBloodname().equals(name[i]))) {
                    givenName.append(' ').append(name[i]);
                }
            }
        } else {
            if (name.length == 2) {
                setSurnameDirect(name[1]);
            } else if (name.length == 3) {
                setSurnameDirect(name[1] + ' ' + name[2]);
            } else if (name.length > 3) {
                int i;
                for (i = 1; i < name.length - 2; i++) {
                    givenName.append(' ').append(name[i]);
                }
                setSurnameDirect(name[i] + ' ' + name[i + 1]);
            }
        }

        if ((getSurname() == null) || getSurname().equals(RandomNameGenerator.UNNAMED_SURNAME)) {
            setSurnameDirect("");
        }

        setGivenNameDirect(givenName.toString());
        setFullName();
    }
    // endregion Names

    /**
     * Retrieves the portrait object associated with this entity.
     *
     * <p>Consider using {@link #getPortraitImageIconWithFallback(boolean)}, instead.</p>
     *
     * @return the {@link Portrait} object representing the visual representation of this entity
     */
    public Portrait getPortrait() {
        return portrait;
    }

    /**
     * Retrieves the portrait image for a given entity, with optional fallback behavior.
     *
     * <p>If the portrait is absent, matches a default/placeholder filename or its image isn't installed, and
     * {@code useOriginFactionBackup} is {@code true}, a fallback image derived from the origin faction's logo is
     * returned instead. If the portrait is absent and no faction backup is requested, an empty {@link ImageIcon} is
     * returned.</p>
     *
     * <p><b>Warning:</b> Do not attempt to manually scale the {@link ImageIcon} returned by this method, it will be
     * very blurry. Instead, use {@link #getPortraitImageIconWithFallback(boolean, Integer)}.</p>
     *
     * @param useOriginFactionBackup if {@code true}, returns the origin faction's logo as a fallback when the portrait
     *                               is absent, set to a default/placeholder or its image isn't installed
     *
     * @return the entity's portrait icon; a faction fallback icon if the portrait is default/absent and
     *       {@code useOriginFactionBackup} is {@code true}; or an empty {@link ImageIcon} if the portrait is absent and
     *       no fallback is requested
     *
     * @author Illiani
     * @since 0.50.10
     */
    public ImageIcon getPortraitImageIconWithFallback(boolean useOriginFactionBackup) {
        return getPortraitImageIconWithFallback(useOriginFactionBackup, null);
    }

    /**
     * Retrieves the portrait image for a given entity, with optional scaling and fallback behavior.
     *
     * <p>If the portrait is absent, matches a default/placeholder filename or its image isn't installed, and
     * {@code useOriginFactionBackup} is {@code true}, a fallback image derived from the origin faction's logo is
     * returned instead. If the portrait is absent and no faction backup is requested, an empty {@link ImageIcon} is
     * returned.</p>
     *
     * @param useOriginFactionBackup if {@code true}, returns the origin faction's logo as a fallback when the portrait
     *                               is absent, set to a default/placeholder or its image isn't installed
     * @param targetPixelWidth       the desired width in pixels to scale the image to, or {@code null} to return the
     *                               image sized based on {@link Portrait#DEFAULT_IMAGE_WIDTH}.
     *
     * @return the entity's portrait icon, scaled to {@code targetPixelWidth} if specified; a faction fallback icon if
     *       the portrait is default/absent and {@code useOriginFactionBackup} is {@code true}; or an empty
     *       {@link ImageIcon} if the portrait is absent and no fallback is requested
     *
     * @author Illiani
     * @since 0.50.10
     */
    public ImageIcon getPortraitImageIconWithFallback(boolean useOriginFactionBackup,
          @Nullable Integer targetPixelWidth) {
        if (useOriginFactionBackup && !hasPortraitImage()) {
            return targetPixelWidth == null ?
                         getFallbackPortrait(DEFAULT_IMAGE_WIDTH) :
                         getFallbackPortrait(targetPixelWidth);
        }

        if (portrait == null) {
            return new ImageIcon();
        }

        return targetPixelWidth == null ?
                     portrait.getImageIcon(DEFAULT_IMAGE_WIDTH) :
                     portrait.getImageIcon(targetPixelWidth);
    }

    /**
     * @return {@code true} when this person has no portrait of their own (none, or a default/placeholder one)
     *
     * @see #hasPortraitImage()
     */
    public boolean hasDefaultPortrait() {
        if (portrait == null) {
            return true;
        }
        String portraitFileName = portrait.getFilename();
        return portraitFileName == null
                     || portraitFileName.equalsIgnoreCase(DEFAULT_PORTRAIT_FILENAME)
                     || portraitFileName.equalsIgnoreCase(NO_PORTRAIT_NAME);
    }

    /**
     * Whether this person has a portrait of their own whose image is installed. A portrait keeps its reference when
     * its image is missing, for example from a portrait collection that isn't installed, so it shows again once the
     * image is back.
     *
     * @return {@code true} when this person has a non-default portrait and its image can be found, so
     *       {@link #getPortraitImageIconWithFallback(boolean)} shows it instead of their origin faction's logo
     */
    public boolean hasPortraitImage() {
        if (hasDefaultPortrait()) {
            return false;
        }
        // A built portrait has no file of its own; it only needs the parts it is made from
        if (BuiltPortraits.isBuilt(portrait) && BuiltPortraits.isAvailable()) {
            return true;
        }
        AbstractDirectory portraits = MHQStaticDirectoryManager.getPortraits();
        if (portraits == null) {
            return false;
        }
        String category = portrait.hasDefaultCategory() ? "" : portrait.getCategory();
        String filename = portrait.getFilename();
        if (containsPortrait(portraits, category, filename)) {
            return true;
        }
        // Like the loaders, only story portraits also look in the user's story arc portraits
        return (portrait instanceof StoryPortrait)
                     && containsPortrait(MHQStaticDirectoryManager.getUserStoryPortraits(), category, filename);
    }

    private static boolean containsPortrait(@Nullable AbstractDirectory directory, String category,
          String filename) {
        AbstractDirectory categoryDirectory = (directory == null) ? null : directory.getCategory(category);
        return (categoryDirectory != null) && categoryDirectory.getItems().containsKey(filename);
    }

    private ImageIcon getFallbackPortrait(int targetPixelWidth) {
        return Factions.getFactionLogoWithScaling(birthday.getYear(), originFaction.getShortName(),
              targetPixelWidth);
    }


    public void setPortrait(final Portrait portrait) {
        this.portrait = Objects.requireNonNull(portrait, "Illegal assignment: cannot have a null Portrait");
    }

    // region Personnel Roles
    public PersonnelRole getPrimaryRole() {
        return primaryRole;
    }

    /**
     * Use {@link #setPrimaryRole(LocalDate, PersonnelRole)} instead
     */
    @Deprecated(since = "0.50.07") // we need to remove the uses before removal
    public void setPrimaryRole(final Campaign campaign, final PersonnelRole primaryRole) {
        // don't need to do any processing for no changes
        if (primaryRole == getPrimaryRole()) {
            return;
        }

        // Now, we can perform the time in service and last rank change tracking change for dependents
        if (!primaryRole.isCivilian() && recruitment == null) {
            setRecruitment(campaign.getLocalDate());
            setLastRankChangeDate(campaign.getLocalDate());
        }

        // Finally, we can set the primary role
        setPrimaryRoleDirect(primaryRole);

        // A retrained character no longer fits the seat they left
        clearLastAssignedUnit();

        // and trigger the update event
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    /**
     * Sets the primary role for this person as of the given date.
     *
     * <p>If the new primary role differs from the current primary role, this method updates internal state as
     * follows:</p>
     * <ul>
     *     <li>If the new role is not civilian and this person does not already have a recruitment date, assigns
     *     the provided date as both recruitment and last-rank-change dates.</li>
     *     <li>Updates the person's primary role to the provided value.</li>
     *     <li>Triggers a {@link PersonChangedEvent} so that relevant systems are notified of the change.</li>
     * </ul>
     *
     * <p><b>Usage tip:</b> If it’s unclear whether this person is eligible for the new role, call
     * {@code canPerformRole(LocalDate, PersonnelRole, boolean)} before this method.</p>
     *
     * @param today       the current in-game date, used for setting recruitment and rank-change dates if required
     * @param primaryRole the new {@link PersonnelRole} to be set as primary for this person
     */
    public void setPrimaryRole(final LocalDate today, final PersonnelRole primaryRole) {
        // don't need to do any processing for no changes
        if (primaryRole == getPrimaryRole()) {
            return;
        }

        // Now, we can perform the time in service and last rank change tracking change for dependents
        if (!primaryRole.isCivilian() && recruitment == null) {
            setRecruitment(today);
            setLastRankChangeDate(today);
        }

        // Finally, we can set the primary role
        setPrimaryRoleDirect(primaryRole);

        // A retrained character no longer fits the seat they left
        clearLastAssignedUnit();

        // and trigger the update event
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }


    public void setPrimaryRoleDirect(final PersonnelRole primaryRole) {
        this.primaryRole = primaryRole;
    }

    public PersonnelRole getSecondaryRole() {
        return secondaryRole;
    }

    public void setSecondaryRole(final PersonnelRole secondaryRole) {
        if (secondaryRole == getSecondaryRole()) {
            return;
        }

        setSecondaryRoleDirect(secondaryRole);
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    public void setSecondaryRoleDirect(final PersonnelRole secondaryRole) {
        this.secondaryRole = secondaryRole;
    }

    /**
     * This is used to determine if a person has a specific role as either their primary OR their secondary role
     *
     * @param role the role to determine
     *
     * @return true if the person has the specific role either as their primary or secondary role
     */
    public boolean hasRole(final PersonnelRole role) {
        return (getPrimaryRole() == role) || (getSecondaryRole() == role);
    }

    /**
     * @return true if the person has a primary or secondary combat role
     */
    public boolean hasCombatRole() {
        return getPrimaryRole().isCombat() || getSecondaryRole().isCombat();
    }

    /**
     * @param excludeUnmarketable whether to exclude the unmarketable roles from the comparison
     *
     * @return true if the person has a primary or secondary support role
     */
    public boolean hasSupportRole(final boolean excludeUnmarketable) {
        return getPrimaryRole().isSupport(excludeUnmarketable) || getSecondaryRole().isSupport(excludeUnmarketable);
    }

    public String getRoleDesc() {
        return getRoleDesc("");
    }

    /**
     * Builds the primary and secondary role description, placing a tech specialization suffix next to the profession it
     * belongs to rather than at the end, so a Mek Tech with a secondary profession reads
     * {@code Mek Tech (Myomer)/Medic}.
     *
     * @param specializationSuffix the specialization, already formatted with its brackets and leading space, or an
     *                             empty string if there is none
     *
     * @return the role description with the suffix following the technician profession
     *
     * @author Illiani
     * @since 0.51.01
     */
    public String getRoleDesc(String specializationSuffix) {
        String role = getPrimaryRoleDesc();
        if (getPrimaryRole().isTech()) {
            role += specializationSuffix;
        }
        if (!getSecondaryRole().isNone()) {
            role += '/' + getSecondaryRoleDesc();
            if (!getPrimaryRole().isTech() && getSecondaryRole().isTech()) {
                role += specializationSuffix;
            }
        }
        return role;
    }

    /**
     * The senior posts this person holds, abbreviated for display alongside their name - "CMO", "HT", "CA". A person
     * may hold more than one, in which case they are comma separated.
     *
     * @return the abbreviations, or an empty string if this person holds no senior post
     */
    public String getSeniorAppointmentAbbreviations() {
        return joinSeniorAppointments("seniorAppointment.chiefMedicalOfficer.abbreviation",
              "seniorAppointment.headTechnician.abbreviation",
              "seniorAppointment.chiefAdministrator.abbreviation");
    }

    /**
     * The senior posts this person holds, written out in full - "Chief Medical Officer", "Head Technician", "Chief
     * Administrator". A person may hold more than one, in which case they are comma separated.
     *
     * @return the post names, or an empty string if this person holds no senior post
     */
    public String getSeniorAppointmentTitles() {
        return joinSeniorAppointments("seniorAppointment.chiefMedicalOfficer.title",
              "seniorAppointment.headTechnician.title",
              "seniorAppointment.chiefAdministrator.title");
    }

    /**
     * Joins the resource strings for whichever senior posts this person holds, in a fixed order so the display does not
     * reorder itself between refreshes.
     *
     * @param chiefMedicalOfficerKey resource key used when this person is the chief medical officer
     * @param headTechnicianKey      resource key used when this person is the head technician
     * @param chiefAdministratorKey  resource key used when this person is the chief administrator
     *
     * @return the joined strings, or an empty string if this person holds no senior post
     */
    private String joinSeniorAppointments(String chiefMedicalOfficerKey, String headTechnicianKey,
          String chiefAdministratorKey) {
        StringJoiner joiner = new StringJoiner(", ");
        if (isChiefMedicalOfficer()) {
            joiner.add(getTextAt(RESOURCE_BUNDLE, chiefMedicalOfficerKey));
        }
        if (isHeadTechnician()) {
            joiner.add(getTextAt(RESOURCE_BUNDLE, headTechnicianKey));
        }
        if (isChiefAdministrator()) {
            joiner.add(getTextAt(RESOURCE_BUNDLE, chiefAdministratorKey));
        }
        if (isDepartmentHead()) {
            joiner.add(getDepartmentHeadTitle());
        }
        return joiner.toString();
    }

    /**
     * The department head title for this person, built from the department their primary role names - a Mek Tech
     * becomes "Head Mek Tech".
     *
     * @return the derived title, or an empty string if this person heads no department
     */
    public String getDepartmentHeadTitle() {
        if (!isDepartmentHead()) {
            return "";
        }
        return getFormattedTextAt(RESOURCE_BUNDLE, "seniorAppointment.departmentHead.title",
              getPrimaryRole().getLabel(isClanPersonnel()));
    }

    public String getPrimaryRoleDesc() {
        String bgPrefix = "";
        if (isClanPersonnel()) {
            bgPrefix = getPhenotype().getShortName() + ' ';
        }
        return bgPrefix + getPrimaryRole().getLabel(isClanPersonnel());
    }

    /**
     * Builds a formatted description string of this person's primary and secondary roles as they should appear in UI
     * lists and reports.
     *
     * <p>The returned description may include several special-case behaviors:</p>
     * <ul>
     *     <li>If the person is not employed, a black dot prefix ({@code \u25CF}) is added.</li>
     *     <li>The primary role description is determined first. If the primary role is a civilian subtype:
     *     <ul>
     *         <li>If the role is {@code NONE}, the description is emphasized by being converted to uppercase
     *         (error-state indicator).</li>
     *         <li>If the person is a dependent:
     *         <ul>
     *             <li>If their status marks them as a student, the status label is used.</li>
     *             <li>If they qualify as a child as of the supplied date, the localized "child" label is used.</li>
     *             <li>Otherwise, the normal civilian description is used.</li>
     *         </ul>
     *         </li>
     *         <li>All other civilian primary roles use their normal description.</li>
     *     </ul>
     *     </li>
     *     <li>If a secondary role exists (i.e., is not {@code NONE}), it is appended to the result after {@code "/"}.
     *     Secondary roles do not require special handling for civilian subtypes.</li>
     * </ul>
     *
     * @param today the current in-campaign date, used to determine whether the person qualifies as a child for
     *              dependent-role labeling
     *
     * @return a formatted role description string combining primary and (if present) secondary roles, with all
     *       applicable special-case rules applied
     *
     * @author Illiani
     * @since 0.50.06
     */
    public String getFormatedRoleDescriptions(LocalDate today) {
        return getFormatedRoleDescriptions(today, "");
    }

    /**
     * As {@link #getFormatedRoleDescriptions(LocalDate)}, with a tech specialization suffix placed directly after the
     * technician profession it applies to - the primary role if that is a tech role, otherwise the secondary role.
     *
     * @param today                the current in-campaign date
     * @param specializationSuffix the specialization, already formatted with its brackets and leading space, or an
     *                             empty string if there is none
     *
     * @return the formatted role description
     *
     * @author Illiani
     * @since 0.51.01
     */
    public String getFormatedRoleDescriptions(LocalDate today, String specializationSuffix) {
        StringBuilder description = new StringBuilder();

        // Add dot prefix if unemployed
        if (!isEmployed()) {
            description.append("\u25CF ");
        }

        // Handle primary role
        String primaryDesc = getPrimaryRoleDesc();
        if (primaryRole.isSubType(PersonnelRoleSubType.CIVILIAN)) {
            if (primaryRole.isNone()) {
                // Error state: emphasize
                description.append(primaryDesc.toUpperCase());
            } else if (primaryRole.isDependent()) {
                String label;

                if (status.isStudent()) {
                    label = status.getLabel();
                } else if (isChild(today)) {
                    label = resources.getString("relationChild.text");
                } else {
                    label = primaryDesc;
                }

                description.append(label);
            } else {
                description.append(primaryDesc);
            }
        } else {
            description.append(primaryDesc);
        }

        boolean specializationOnPrimary = primaryRole.isTech();
        if (specializationOnPrimary) {
            description.append(specializationSuffix);
        }

        // Handle secondary role
        if (!secondaryRole.isNone()) {
            description.append(" / ");
            description.append(getSecondaryRoleDesc());
            if (!specializationOnPrimary && secondaryRole.isTech()) {
                description.append(specializationSuffix);
            }
        }

        return description.toString();
    }

    public String getSecondaryRoleDesc() {
        return getSecondaryRole().getLabel(isClanPersonnel());
    }

    /**
     * Determines if this person can perform the specified {@link PersonnelRole} as either a primary or secondary role
     * on the given date.
     *
     * <p>For primary roles, certain constraints are enforced, such as uniqueness compared to the secondary role and
     * limitations based on the type of role (e.g., tech, medical, administrator).</p>
     *
     * <p>For secondary roles, different restrictions apply, including the ability to always select "None" and
     * disallowing dependent roles.</p>
     *
     * <p>Additionally, the person's age and required skill sets are considered to ensure eligibility for the chosen
     * role.</p>
     *
     * @param today   the {@link LocalDate} representing the current date, used for age-based checks
     * @param role    the {@link PersonnelRole} being considered for assignment
     * @param primary {@code true} to check eligibility as a primary role, {@code false} for secondary
     *
     * @return {@code true} if the person is eligible to perform the given role as specified; {@code false} otherwise
     */
    public boolean canPerformRole(LocalDate today, final PersonnelRole role, final boolean primary) {
        if (primary) {
            // Primary Role:
            // 1) Can always be Dependent
            // 2) Cannot be None
            // 3) Cannot be equal to the secondary role
            // 4) Cannot be astech role if the secondary role is a tech role
            // 5) Cannot be a medical if the secondary role is one of the medical staff roles
            // 6) Cannot be an admin role if the secondary role is one of the administrator roles
            if (role.isDependent()) {
                return true;
            }

            if (role.isNone()) {
                return false;
            }

            if (role == secondaryRole) {
                return false;
            }

            if (role.isAstech() && secondaryRole.isTechSecondary()) {
                return false;
            }

            if (role.isMedicalStaff() && secondaryRole.isMedicalStaff()) {
                return false;
            }

            if (role.isAdministrator() && secondaryRole.isAdministrator()) {
                return false;
            }
        } else {
            // Secondary Role:
            // 1) Can always be None
            // 2) Cannot be Dependent
            // 3) Cannot be equal to the primary role
            // 4) Cannot be a tech role if the primary role is Astech
            // 5) Cannot be a medical role if the primary role is one of the medical staff roles
            // 6) Cannot be an admin role if the primary role is one of the administrator roles
            if (role.isNone()) {
                return true;
            }

            if (role.isDependent()) {
                return false;
            }

            if (role == primaryRole) {
                return false;
            }

            if (role.isTechSecondary() && primaryRole.isAstech()) {
                return false;
            }

            if (role.isMedicalStaff() && primaryRole.isMedicalStaff()) {
                return false;
            }

            if (role.isAdministrator() && primaryRole.isAdministrator()) {
                return false;
            }
        }

        if (isChild(today)) {
            return false;
        }

        List<String> skillsForProfession = role.getSkillsForProfession();
        return switch (role) {
            case SOLDIER -> INFANTRY_GUNNERY_SKILLS.stream().anyMatch(this::hasSkill);
            case BATTLE_ARMOUR -> hasSkill(S_GUN_BA);
            case VESSEL_CREW -> hasSkill(S_TECH_VESSEL);
            case MEK_TECH -> hasSkill(S_TECH_MEK);
            case AERO_TEK -> hasSkill(S_TECH_AERO);
            case BA_TECH -> hasSkill(S_TECH_BA);
            case DOCTOR -> hasSkill(S_SURGERY);
            case ADMINISTRATOR -> hasSkill(S_ADMIN);
            case ADULT_ENTERTAINER -> {
                // A character under the age of 18 should never have access to this profession
                if (isChild(today, true)) {
                    yield false;
                } else {
                    yield hasSkill(S_ART_OTHER) && hasSkill(S_ACTING);
                }
            }
            case LUXURY_COMPANION -> {
                // A character under the age of 18 should never have access to this profession
                if (isChild(today, true)) {
                    yield false;
                } else {
                    yield hasSkill(S_ACTING) && hasSkill(S_PROTOCOLS);
                }
            }
            default -> {
                for (String skillName : skillsForProfession) {
                    if (!hasSkill(skillName)) {
                        yield false;
                    }
                }

                yield true;
            }
        };
    }

    /**
     * Validates and updates the primary and secondary roles of this person for the given campaign.
     *
     * <p>This method checks if the current primary and secondary roles can be performed based on the campaign's
     * local date. If the person is not eligible for their primary role, it will be set to
     * {@link PersonnelRole#DEPENDENT}. If they cannot perform their secondary role, it will be set to
     * {@link PersonnelRole#NONE}.
     *
     * @param campaign the {@link Campaign} context used for validation, particularly the local date
     */
    public void validateRoles(Campaign campaign) {
        if (!primaryRole.isNone()) {
            boolean canPerform = canPerformRole(campaign.getLocalDate(), primaryRole, true);

            if (!canPerform) {
                setPrimaryRole(campaign, PersonnelRole.DEPENDENT);
            }
        }

        if (!secondaryRole.isNone()) {
            boolean canPerform = canPerformRole(campaign.getLocalDate(), secondaryRole, false);

            if (!canPerform) {
                setSecondaryRole(PersonnelRole.NONE);
            }
        }
    }

    // endregion Personnel Roles

    public PersonnelStatus getStatus() {
        return status;
    }

    public boolean isActive() {
        return status.isActive();
    }

    /**
     * Applies a forced loyalty change to all eligible personnel in the campaign.
     *
     * <p>This method iterates through all personnel in the given {@link Campaign} and, for each person who is
     * neither departed from the unit nor currently a prisoner, calls {@link Person#performForcedDirectionLoyaltyChange}
     * with the specified parameters. After all changes, if the campaign is using loyalty modifiers, a report about the
     * group loyalty change is added to the campaign reports.</p>
     *
     * @param campaign   the {@link Campaign} whose personnel will have their loyalty modified
     * @param isPositive {@code true} for a positive loyalty direction change, {@code false} for negative
     * @param isMajor    {@code true} for a major loyalty change, {@code false} for minor
     */
    public static void performMassForcedDirectionLoyaltyChange(Campaign campaign, boolean isPositive,
          boolean isMajor) {
        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
            if (person.getStatus().isDepartedUnit()) {
                continue;
            }

            if (person.getPrisonerStatus().isCurrentPrisoner()) {
                continue;
            }

            person.performForcedDirectionLoyaltyChange(campaign, isPositive, isMajor, false);
        }

        if (campaign.getCampaignOptions().get(CampaignOption.USE_LOYALTY_MODIFIERS)) {
            campaign.addReport(PERSONNEL, String.format(resources.getString("loyaltyChangeGroup.text"),
                  "<span color=" + getWarningColor() + "'>",
                  CLOSING_SPAN_TAG));
        }
    }

    /**
     * This is used to change the person's PersonnelStatus
     *
     * @param campaign the campaign the person is part of
     * @param today    the current date
     * @param status   the person's new PersonnelStatus
     */
    public void changeStatus(final Campaign campaign, final LocalDate today, final PersonnelStatus status) {
        changeStatus(campaign, today, status, true);
    }

    /**
     * This is used to change the person's PersonnelStatus
     *
     * @param campaign      the campaign the person is part of
     * @param today         the current date
     * @param status        the person's new PersonnelStatus
     * @param canCheatDeath {@code false} if this death is deliberate (for example, set manually by the player or
     *                      scripted by a Story Arc) and must not be averted by Twist of Fate
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void changeStatus(final Campaign campaign, final LocalDate today, final PersonnelStatus status,
          final boolean canCheatDeath) {
        if (status == getStatus()) { // no change means we don't need to process anything
            return;
        } else if (getStatus().isDead() && !status.isDead()) {
            // remove date of death for resurrection
            setDateOfDeath(null);
            campaign.addReport(PERSONNEL,
                  String.format(resources.getString("resurrected.report"), getHyperlinkedFullTitle()));
            ServiceLogger.resurrected(this, today);
        }

        if (canCheatDeath && status.isDead() && attemptToCheatDeath(campaign, status)) {
            return;
        }

        switch (status) {
            case ACTIVE -> {
                if (getStatus().isMIA()) {
                    campaign.addReport(PERSONNEL, String.format(resources.getString("recoveredMIA.report"),
                          getHyperlinkedFullTitle()));
                    ServiceLogger.recoveredMia(this, today);
                } else if (getStatus().isPoW()) {
                    campaign.addReport(PERSONNEL, String.format(resources.getString("recoveredPoW.report"),
                          getHyperlinkedFullTitle()));
                    ServiceLogger.recoveredPoW(this, campaign.getLocalDate());
                } else if (getStatus().isOnLeave() || getStatus().isOnMaternityLeave()) {
                    campaign.addReport(PERSONNEL, String.format(resources.getString("returnedFromLeave.report"),
                          getHyperlinkedFullTitle()));
                    ServiceLogger.returnedFromLeave(this, campaign.getLocalDate());
                } else if (getStatus().isStudent()) {
                    campaign.addReport(PERSONNEL, String.format(resources.getString("returnedFromEducation.report"),
                          getHyperlinkedFullTitle(),
                          getEduAcademyName(),
                          getEduAcademyNameInSet(),
                          getEduAcademyFaction()));
                    ServiceLogger.returnedFromEducation(this, campaign.getLocalDate());
                } else if (getStatus().isMissing()) {
                    campaign.addReport(PERSONNEL, String.format(resources.getString("returnedFromMissing.report"),
                          getHyperlinkedFullTitle()));
                    ServiceLogger.returnedFromMissing(this, campaign.getLocalDate());
                } else if (getStatus().isAwol()) {
                    campaign.addReport(PERSONNEL, String.format(resources.getString("returnedFromAWOL.report"),
                          getHyperlinkedFullTitle()));
                    ServiceLogger.returnedFromAWOL(this, campaign.getLocalDate());
                } else {
                    campaign.addReport(PERSONNEL,
                          String.format(resources.getString("rehired.report"), getHyperlinkedFullTitle()));
                    ServiceLogger.rehired(this, today);
                }
                setRetirement(null);
            }
            case RETIRED -> {
                campaign.addReport(PERSONNEL, String.format(status.getReportText(), getHyperlinkedFullTitle()));
                ServiceLogger.retired(this, today);

                setRetirement(today);
            }
            case RESIGNED -> {
                campaign.addReport(PERSONNEL, String.format(status.getReportText(), getHyperlinkedFullTitle()));
                ServiceLogger.resigned(this, today);

                setRetirement(today);
            }
            case DESERTED -> {
                campaign.addReport(PERSONNEL, String.format(status.getReportText(), getHyperlinkedFullTitle()));
                ServiceLogger.deserted(this, today);

                setRetirement(today);
            }
            case DEFECTED -> {
                campaign.addReport(PERSONNEL, String.format(status.getReportText(), getHyperlinkedFullTitle()));
                ServiceLogger.defected(this, today);

                setRetirement(today);
            }
            case CAMP_FOLLOWER, SACKED -> {
                campaign.addReport(PERSONNEL, String.format(status.getReportText(), getHyperlinkedFullTitle()));
                ServiceLogger.sacked(this, today);

                setRetirement(today);
            }
            case LEFT -> {
                campaign.addReport(PERSONNEL, String.format(status.getReportText(), getHyperlinkedFullTitle()));
                ServiceLogger.left(this, today);

                setRetirement(today);
            }
            case STUDENT -> {
                // log entries and reports are handled by the education package
                // (mekhq/campaign/personnel/education)
            }
            case PREGNANCY_COMPLICATIONS -> {
                campaign.getPlayerForce()
                      .getHumanResources()
                      .getProcreation()
                      .processPregnancyComplications(campaign, campaign.getLocalDate(), this);
                campaign.addReport(PERSONNEL, String.format(status.getReportText(), getHyperlinkedFullTitle()));
                ServiceLogger.changedStatus(this, campaign.getLocalDate(), status);
            }
            default -> {
                campaign.addReport(PERSONNEL, String.format(status.getReportText(), getHyperlinkedFullTitle()));
                ServiceLogger.changedStatus(this, campaign.getLocalDate(), status);
            }
        }

        setStatus(status);
        // Whatever the new status, this person is no longer on the leave fatigue sent them on. Fatigue leave sets the
        // flag again after this status change.
        setIsOnFatigueLeave(false);

        if (status.isDead()) {

            setDateOfDeath(today);

            if ((genealogy.hasSpouse()) && (!genealogy.getSpouse().getStatus().isDead())) {
                campaign.getPlayerForce()
                      .getHumanResources()
                      .getDivorce()
                      .widowed(campaign, campaign.getLocalDate(), this);
            }

            // log death across genealogy
            if (genealogy.hasChildren()) {
                for (Person child : genealogy.getChildren()) {
                    if (!child.getStatus().isDead()) {
                        if (!child.getGenealogy().hasLivingParents()) {
                            ServiceLogger.orphaned(child, campaign.getLocalDate());
                        } else if (child.getGenealogy().hasLivingParents()) {
                            PersonalLogger.RelativeHasDied(child,
                                  this,
                                  resources.getString("relationParent.text"),
                                  campaign.getLocalDate());
                        }
                    }
                }
            }

            if (genealogy.hasLivingParents()) {
                for (Person parent : genealogy.getParents()) {
                    if (!parent.getStatus().isDead()) {
                        PersonalLogger.RelativeHasDied(parent,
                              this,
                              resources.getString("relationChild.text"),
                              campaign.getLocalDate());
                    }
                }
            }
        }

        if (status.isActiveFlexible()) {
            // Check Pregnancy
            if (isPregnant() && getDueDate().isBefore(today)) {
                campaign.getPlayerForce().getHumanResources().getProcreation().birth(campaign, getDueDate(), this);
            }

            // Runs before the status change event below, so the Support Teams reconciler sees this person already
            // seated and does not move them into a support squad instead
            if (status.isActive()) {
                returnToLastAssignedUnit(campaign);
            }
        } else {
            if (!status.isInfirmaryEligible()) {
                setDoctorId(null, campaign.getCampaignOptions().get(CampaignOption.NATURAL_HEALING_WAITING_PERIOD));
            }

            // If we're assigned to a unit, remove us from it, remembering where we were so we can return later
            Unit currentUnit = getUnit();
            if (currentUnit != null) {
                rememberLastAssignedUnit(currentUnit);
                currentUnit.remove(this, true);
            }

            // Clear Tech Setup
            removeAllTechJobs(campaign);
        }

        // release the commander flag.
        if ((isCommander()) && (status.isDepartedUnit())) {
            if ((!status.isResigned()) && (!status.isRetired())) {
                leadershipMassChangeLoyalty(campaign);
            }

            setCommander(false);

            // promote second in command
            Person secondInCommand = campaign.getPlayerForce().getHumanResources()
                                           .getSecondInCommand(campaign.getCampaignOptions(),
                                                 campaign.getPlayerForce().isClanForce(),
                                                 campaign.getLocalDate());
            if (secondInCommand != null) {
                secondInCommand.setSecondInCommand(false);
                secondInCommand.setCommander(true);

                String secondInCommandHyperlink = secondInCommand.getHyperlinkedFullTitle();
                campaign.addReport(PERSONNEL, getFormattedText("removedSecondInCommand.format",
                      secondInCommandHyperlink));
                campaign.addReport(PERSONNEL, getFormattedText("setAsCommander.format",
                      secondInCommandHyperlink));

                campaign.getPlayerForce().getHumanResources().personUpdated(campaign, secondInCommand);
            }
        }

        // release the second-in-command flag.
        if (isSecondInCommand() && status.isDepartedUnit()) {
            setSecondInCommand(false);
            campaign.addReport(PERSONNEL, getFormattedText("removedSecondInCommand.format",
                  getHyperlinkedFullTitle()));
        }

        if (isLeadNegotiator() && status.isDepartedUnit()) {
            setLeadNegotiator(false);
            campaign.addReport(PERSONNEL, getFormattedText("removedLeadNegotiator.format",
                  getHyperlinkedFullTitle()));
        }

        // clean up the save entry
        this.setEduAcademyName(null);
        this.setEduAcademyFaction(null);
        this.setEduAcademySet(null);
        this.setEduAcademyNameInSet(null);
        this.setEduAcademySystem(null);
        this.setEduCourseIndex(0);
        this.setEduEducationStage(EducationStage.NONE);
        this.setEduJourneyTime(0);
        this.setEduEducationTime(0);
        this.setEduDaysOfTravel(0);
        this.setEduOriginBaseId(null);

        for (UUID tagAlongId : eduTagAlongs) {
            Person tagAlong = campaign.getPlayerForce().getHumanResources().getPerson(tagAlongId);

            // camp followers were never placed on leave, so they must not be made active (employed)
            if (tagAlong != null && tagAlong.getStatus().isOnLeave()) {
                tagAlong.changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.ACTIVE);
            }
        }
        this.setEduTagAlongs(new ArrayList<>());

        MekHQ.triggerEvent(new PersonStatusChangedEvent(this));

        // Deliberately the last step, so everything that reacts to the death still finds the prisoner on the roster
        removeFromRosterIfDeadPrisoner(campaign);
    }

    /**
     * Determines whether this person died while being held prisoner by the campaign. Bondsmen, and those becoming
     * bondsmen, are not considered to be prisoners.
     *
     * @return {@code true} if this person is a prisoner, and is dead
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isDeadPrisoner() {
        return getStatus().isDead() && getPrisonerStatus().isCurrentPrisoner();
    }

    /**
     * Removes this person from the campaign roster if they are a prisoner who has died.
     *
     * <p>Dead prisoners have no further part to play in the campaign. Were they left on the roster, the player could
     * still free, execute, or ransom them.</p>
     *
     * <p>Does nothing if this person isn't on the roster, which avoids processing the removal again should their cause
     * of death be changed after they have already been removed.</p>
     *
     * @param campaign the campaign holding this person prisoner
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void removeFromRosterIfDeadPrisoner(Campaign campaign) {
        if (!isDeadPrisoner()) {
            return;
        }

        ForceHumanResources humanResources = campaign.getPlayerForce().getHumanResources();
        if (humanResources.getPerson(getId()) == this) {
            // The death itself has already been reported
            humanResources.removePerson(campaign, this, false);
        }
    }

    /**
     * Attempts to have this person survive a death of the given cause through Twist of Fate, spending Edge and healing
     * their lethal wounds if successful.
     *
     * <p>This is called automatically by {@link #changeStatus(Campaign, LocalDate, PersonnelStatus)}. Call it
     * directly only when death has to be announced before the status is changed; in that case, if it fails, change the
     * status with {@code canCheatDeath} set to {@code false} so a second attempt is not made.</p>
     *
     * @param campaign     the current campaign
     * @param causeOfDeath the {@link PersonnelStatus} the person is about to die with
     *
     * @return {@code true} if the person cheated death and remains alive
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean attemptToCheatDeath(Campaign campaign, PersonnelStatus causeOfDeath) {
        LocalDate today = campaign.getLocalDate();
        CampaignOptions campaignOptions = campaign.getCampaignOptions();

        boolean isUseTwistOfFateSurvival = campaignOptions.get(CampaignOption.USE_TWIST_OF_FATE_SURVIVAL);
        if (!isUseTwistOfFateSurvival) {
            return false;
        }

        if (!isEligibleToCheatDeath(causeOfDeath)) {
            return false;
        }

        if (canUseTwistOfFateSurvival()) {
            boolean isUseAdvancedMedical = campaignOptions.isUseAdvancedMedical();
            int choiceEnumeration = isUseAdvancedMedical ? 1 : 0;

            String report = getFormattedTextAt(RESOURCE_BUNDLE, "twistOfFate.escapedDeath",
                  getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(getAmazingColor()),
                  CLOSING_SPAN_TAG,
                  choiceEnumeration);

            campaign.addReport(PERSONNEL, report);
            PersonalLogger.cheatedDeath(this, today);

            healLethalWounds(campaign, today);

            return true;
        }

        return false;
    }

    /**
     * Determines whether this person could survive a death of the given cause through Twist of Fate.
     *
     * <p>Voluntary deaths, deaths of people who are already dead, have left the unit, or are prisoners cannot be
     * averted. Nor can deaths where the person's unhealable (permanent) injuries would still be lethal on their own; in
     * that case no Edge is spent.</p>
     *
     * @param causeOfDeath the {@link PersonnelStatus} the person is about to die with
     *
     * @return {@code true} if the person may cheat this death
     *
     * @author Illiani
     * @since 0.51.01
     */
    private boolean isEligibleToCheatDeath(PersonnelStatus causeOfDeath) {
        if (causeOfDeath.isSeppuku() || causeOfDeath.isBondsref() || causeOfDeath.isSuicide()) {
            return false;
        }

        if (getStatus().isDepartedUnit() || getPrisonerStatus().isCurrentPrisoner()) {
            return false;
        }

        int unhealableSeverity = 0;
        for (Injury injury : injuries) {
            if (!isHealableByTwistOfFate(injury)) {
                if (injury.getType().impliesDead(injury.getLocation())) {
                    return false;
                }
                unhealableSeverity += injury.getHits();
            }
        }

        return unhealableSeverity < DEATH;
    }

    private static boolean isHealableByTwistOfFate(Injury injury) {
        return !injury.isPermanent() && !injury.getSubType().isPermanentModification();
    }

    /**
     * Heals this person's lethal wounds after they have cheated death, so that they are no longer dead by the standards
     * of any death check.
     *
     * <p>Also used when a person has already cheated death, but further injuries were applied afterward (for
     * example, combat hits being converted into injuries under Advanced Medical once the scenario is resolved).</p>
     *
     * @param campaign the current campaign
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void healExcessInjuriesAfterCheatingDeath(Campaign campaign) {
        healLethalWounds(campaign, campaign.getLocalDate());
    }

    private void healLethalWounds(Campaign campaign, LocalDate today) {
        boolean wasHealed = healExcessHits(campaign);
        wasHealed |= healFatalInjuries(campaign, today);
        wasHealed |= healExcessInjuries(campaign, today);

        if (wasHealed) {
            MekHQ.triggerEvent(new PersonChangedEvent(this));
        }
    }

    private boolean healFatalInjuries(Campaign campaign, LocalDate today) {
        boolean wasHealed = false;
        for (Injury injury : getInjuries()) {
            if (isHealableByTwistOfFate(injury) && injury.getType().impliesDead(injury.getLocation())) {
                healInjuryByTwistOfFate(campaign, today, injury);
                wasHealed = true;
            }
        }

        return wasHealed;
    }

    private boolean healExcessInjuries(Campaign campaign, LocalDate today) {
        ArrayList<Injury> potentiallyHealedInjuries = new ArrayList<>();
        for (Injury injury : getInjuries()) {
            if (isHealableByTwistOfFate(injury) && injury.getHits() > 0) {
                potentiallyHealedInjuries.add(injury);
            }
        }

        boolean wasHealed = false;
        while (!potentiallyHealedInjuries.isEmpty() && getTotalInjurySeverity() >= DEATH) {
            Injury randomInjury = ObjectUtility.getRandomItem(potentiallyHealedInjuries);
            potentiallyHealedInjuries.remove(randomInjury);
            healInjuryByTwistOfFate(campaign, today, randomInjury);
            wasHealed = true;
        }

        return wasHealed;
    }

    private void healInjuryByTwistOfFate(Campaign campaign, LocalDate today, Injury injury) {
        clearSpecificInjury(today, injury);

        String injuryHealingReport = getFormattedTextAt(RESOURCE_BUNDLE, "twistOfFate.miracle.injury",
              getHyperlinkedFullTitle(),
              injury.getName());
        campaign.addReport(PERSONNEL, injuryHealingReport);

        if (injuries.isEmpty()) {
            doctorId = null;
        }
    }

    /**
     * Reduces this person's hits so that, combined with their injuries, they are below the death threshold. Hits are
     * healed before injuries, so that no injury is healed when healing hits alone would suffice.
     */
    private boolean healExcessHits(Campaign campaign) {
        int injurySeverity = getTotalInjurySeverity() - hits;
        int maximumSurvivableHits = max(0, DEATH - 1 - injurySeverity);
        if (hits > maximumSurvivableHits) {
            int hitsHealed = hits - maximumSurvivableHits;
            int hitsHealedEnumeration = hitsHealed == 1 ? 0 : 1;

            String hitHealingReport = getFormattedTextAt(RESOURCE_BUNDLE, "twistOfFate.miracle.hits",
                  getHyperlinkedFullTitle(),
                  hitsHealed,
                  hitsHealedEnumeration);
            campaign.addReport(PERSONNEL, hitHealingReport);

            hits = maximumSurvivableHits;
            return true;
        }

        return false;
    }

    /**
     * Performs a randomized loyalty change for an individual
     *
     * @param campaign  The current campaign
     * @param isMajor   Flag to indicate if the loyalty change is major.
     * @param isVerbose Flag to indicate if the change should be individually posted to the campaign report.
     */
    public void performRandomizedLoyaltyChange(Campaign campaign, boolean isMajor, boolean isVerbose) {
        int originalLoyalty = loyalty;

        Consumer<Integer> applyLoyaltyChange = (roll) -> {
            switch (roll) {
                case 1, 2, 3 -> changeLoyalty(-3);
                case 4 -> changeLoyalty(-2);
                case 5, 6 -> changeLoyalty(-1);
                case 15, 16 -> changeLoyalty(1);
                case 17 -> changeLoyalty(2);
                case 18 -> changeLoyalty(3);
                default -> {
                }
            }
        };

        int roll = d6(3);
        int secondRoll = d6(3);

        // if this is a major change, we use whichever result is furthest from the
        // midpoint (9)
        if (isMajor) {
            roll = abs(roll - 9) > abs(secondRoll - 9) ? roll : secondRoll;
        }

        applyLoyaltyChange.accept(roll);

        if (isVerbose && originalLoyalty != loyalty) {
            reportLoyaltyChange(campaign, originalLoyalty);
        }
    }

    /**
     * Performs a loyalty change where the results will always be neutral or positive, or neutral or negative.
     *
     * @param campaign   the current campaign
     * @param isPositive a boolean indicating whether the loyalty change should be positive or negative
     * @param isMajor    a boolean indicating whether a major loyalty change should be performed in addition to the
     *                   initial change
     * @param isVerbose  a boolean indicating whether the method should generate a report if the loyalty has changed
     */
    public void performForcedDirectionLoyaltyChange(Campaign campaign, boolean isPositive, boolean isMajor,
          boolean isVerbose) {
        int originalLoyalty = loyalty;

        Consumer<Integer> applyLoyaltyChange = (roll) -> {
            int changeValue = switch (roll) {
                case 1, 2, 3, 18 -> 3;
                case 4, 17 -> 2;
                case 5, 6, 15, 16 -> 1;
                default -> 0;
            };

            if (changeValue > 0) {
                changeLoyalty(isPositive ? changeValue : -changeValue);
            }
        };

        applyLoyaltyChange.accept(d6(3));

        if (isMajor) {
            applyLoyaltyChange.accept(d6(3));
        }

        if ((isVerbose) && (originalLoyalty != loyalty)) {
            reportLoyaltyChange(campaign, originalLoyalty);
        }
    }

    /**
     * If the current character is the campaign commander, adjust loyalty across the entire unit.
     *
     * @param campaign The current campaign
     */
    private void leadershipMassChangeLoyalty(Campaign campaign) {
        for (Person person : campaign.getPlayerForce().getHumanResources().getPersonnel()) {
            if (person.getStatus().isDepartedUnit()) {
                continue;
            }

            if (person.getPrisonerStatus().isCurrentPrisoner()) {
                continue;
            }

            person.performRandomizedLoyaltyChange(campaign, false, false);
        }

        if (campaign.getCampaignOptions().get(CampaignOption.USE_LOYALTY_MODIFIERS)) {
            campaign.addReport(PERSONNEL, String.format(resources.getString("loyaltyChangeGroup.text"),
                  spanOpeningWithCustomColor(getWarningColor()),
                  CLOSING_SPAN_TAG));
        }
    }

    /**
     * Reports the change in loyalty.
     *
     * @param campaign        The campaign for which the loyalty change is being reported.
     * @param originalLoyalty The original loyalty value before the change.
     */
    private void reportLoyaltyChange(Campaign campaign, int originalLoyalty) {
        if (!campaign.getCampaignOptions().get(CampaignOption.USE_LOYALTY_MODIFIERS)) {
            return;
        }

        StringBuilder changeString = new StringBuilder();
        String color;

        // choose the color and string based on the loyalty comparison.
        if (originalLoyalty > loyalty) {
            color = getNegativeColor();
            changeString.append(resources.getString("loyaltyChangeNegative.text"));
        } else {
            color = getPositiveColor();
            changeString.append(resources.getString("loyaltyChangePositive.text"));
        }

        String report = String.format(resources.getString("loyaltyChangeReport.text"),
              getHyperlinkedFullTitle(),
              "<span color=" + color + "'>",
              changeString,
              CLOSING_SPAN_TAG);

        campaign.addReport(PERSONNEL, report);
    }

    /**
     * This is used to directly set the Person's PersonnelStatus without any processing
     *
     * @param status the person's new status
     */
    public void setStatus(final PersonnelStatus status) {
        this.status = status;
    }

    public int getVocationalXPTimer() {
        return vocationalXPTimer;
    }

    public void setVocationalXPTimer(final int vocationalXPTimer) {
        this.vocationalXPTimer = vocationalXPTimer;
    }

    public int getDaysToWaitForHealing() {
        return daysToWaitForHealing;
    }

    public void setDaysToWaitForHealing(final int daysToWaitForHealing) {
        this.daysToWaitForHealing = daysToWaitForHealing;
    }

    public void setGender(final Gender gender) {
        this.gender = gender;
    }

    public Gender getGender() {
        return gender;
    }

    public void setBloodGroup(final BloodGroup bloodGroup) {
        this.bloodGroup = bloodGroup;
    }

    /**
     * Retrieves the blood group of the person. If the blood group has not been set, it generates a random blood group
     * using {@link BloodGroup#getRandomBloodGroup()}.
     *
     * @return The {@link BloodGroup} of the entity. If no blood group is previously assigned, a random one is generated
     *       and returned.
     */
    public BloodGroup getBloodGroup() {
        if (bloodGroup == null) {
            bloodGroup = getRandomBloodGroup();
        }

        return bloodGroup;
    }

    /**
     * Sets the date of birth (the date they are born) for the person.
     *
     * @param birthday the person's new date of birth
     */
    public void setDateOfBirth(final LocalDate birthday) {
        this.birthday = birthday;
    }

    /**
     * Returns the date a person was born.
     *
     * @return a LocalDate representing the person's date of birth
     */
    public LocalDate getDateOfBirth() {
        return birthday;
    }

    /**
     * Retrieves the birthday for a person, with the year set to the same as the provided year.
     *
     * @param currentYear the current in-game year
     *
     * @return the birthday with the year updated to match the provided year
     */
    public LocalDate getBirthday(int currentYear) {
        return birthday.withYear(currentYear);
    }

    /**
     * Returns the age value used when calculating age-based attribute modifiers.
     *
     * <p>This value may differ from the character's actual age if aging effects are disabled (for example, when
     * {@code IGNORE_AGE} is used). Systems that apply attribute penalties or bonuses due to aging should reference this
     * value rather than the raw character age.</p>
     *
     * @return the age used for determining attribute-based aging modifiers
     */
    public int getAgeForAttributeModifiers() {
        return ageForAttributeModifiers;
    }

    /**
     * Sets the age value used when calculating age-based attribute modifiers.
     *
     * <p>This value may differ from the character's actual age if aging effects are disabled (for example, when
     * {@code IGNORE_AGE} is used). Systems that apply attribute penalties or bonuses due to aging should reference this
     * value rather than the raw character age.</p>
     *
     * @param ageForAttributeModifiers the age to use when determining aging-related attribute modifiers
     */
    public void setAgeForAttributeModifiers(final int ageForAttributeModifiers) {
        this.ageForAttributeModifiers = ageForAttributeModifiers;
    }


    public @Nullable LocalDate getDateOfDeath() {
        return dateOfDeath;
    }

    public void setDateOfDeath(final @Nullable LocalDate dateOfDeath) {
        this.dateOfDeath = dateOfDeath;
    }

    public int getAge(LocalDate today) {
        // Get age based on year
        if (getDateOfDeath() != null) {
            // use date of death instead of birthday
            today = getDateOfDeath();
        }

        return Math.toIntExact(ChronoUnit.YEARS.between(getDateOfBirth(), today));
    }

    public @Nullable LocalDate getJoinedCampaign() {
        return joinedCampaign;
    }

    public void setJoinedCampaign(final @Nullable LocalDate joinedCampaign) {
        this.joinedCampaign = joinedCampaign;
    }

    public @Nullable LocalDate getRecruitment() {
        return recruitment;
    }

    /**
     * Sets the recruitment (join) date for this entity.
     * <p>
     * If the provided date is not {@code null}, the entity is marked as employed.
     * </p>
     *
     * @param recruitment the date the entity was recruited, or {@code null} to unset
     */
    public void setRecruitment(final @Nullable LocalDate recruitment) {
        if (recruitment == null) {
            status = PersonnelStatus.CAMP_FOLLOWER;
        }

        this.recruitment = recruitment;
    }

    public String getTimeInService(final Campaign campaign) {
        // Get time in service based on year
        if (getRecruitment() == null) {
            // use "" they haven't been recruited
            return "";
        }

        LocalDate today = campaign.getLocalDate();

        // If the person is dead, we only care about how long they spent in service to
        // the company
        if (getDateOfDeath() != null) {
            // use date of death instead of the current day
            today = getDateOfDeath();
        }

        return campaign.getCampaignOptions()
                     .get(CampaignOption.TIME_IN_SERVICE_DISPLAY_FORMAT)
                     .getDisplayFormattedOutput(getRecruitment(), today);
    }

    /**
     * @param campaign the current Campaign
     *
     * @return how many years a character has spent employed in the campaign, factoring in date of death and retirement
     */
    public long getYearsInService(final Campaign campaign) {
        // Get time in service based on year
        if (getRecruitment() == null) {
            return 0;
        }

        LocalDate today = campaign.getLocalDate();

        // If the person is dead or has left the unit, we only care about how long they
        // spent in service to the company
        if (getRetirement() != null) {
            today = getRetirement();
        } else if (getDateOfDeath() != null) {
            today = getDateOfDeath();
        }

        return ChronoUnit.YEARS.between(getRecruitment(), today);
    }

    public @Nullable LocalDate getLastRankChangeDate() {
        return lastRankChangeDate;
    }

    public void setLastRankChangeDate(final @Nullable LocalDate lastRankChangeDate) {
        this.lastRankChangeDate = lastRankChangeDate;
    }

    public String getTimeInRank(final Campaign campaign) {
        if (getLastRankChangeDate() == null) {
            return "";
        }

        LocalDate today = campaign.getLocalDate();

        // If the person is dead, we only care about how long it was from their last
        // promotion till they died
        if (getDateOfDeath() != null) {
            // use date of death instead of the current day
            today = getDateOfDeath();
        }

        return campaign.getCampaignOptions()
                     .get(CampaignOption.TIME_IN_RANK_DISPLAY_FORMAT)
                     .getDisplayFormattedOutput(getLastRankChangeDate(), today);
    }

    public long getYearsSinceJoiningCampaign(final Campaign campaign) {
        // Get time in service based on year
        if (getJoinedCampaign() == null) {
            return 0;
        }

        LocalDate today = campaign.getLocalDate();

        // If the person is dead or has left the unit, we only care about how long they
        // spent in service to the company
        if (getRetirement() != null) {
            today = getRetirement();
        } else if (getDateOfDeath() != null) {
            today = getDateOfDeath();
        }

        return ChronoUnit.YEARS.between(getJoinedCampaign(), today);
    }

    public void setId(final UUID id) {
        this.id = id;
    }

    public UUID getId() {
        return id;
    }

    /**
     * Checks if the person is considered a child based on their age and today's date.
     *
     * <p>This method uses the default context where the person is not being checked
     * for procreation-specific thresholds.</p>
     *
     * @param today the current date to calculate the age against
     *
     * @return {@code true} if the person's age is less than 16; {@code false} otherwise
     */
    public boolean isChild(final LocalDate today) {
        return isChild(today, false);
    }

    /**
     * Checks if the person is considered a child based on their age, today's date, and procreation status.
     *
     * @param today the current date to calculate the age against
     * @param use18 if {@code true}, the threshold considers a person a child if their age is less than 18; otherwise,
     *              the default age threshold of 16 applies
     *
     * @return {@code true} if the person's age is less than the specified threshold (procreation or default),
     *       {@code false} otherwise
     */
    public boolean isChild(final LocalDate today, boolean use18) {
        int age = getAge(today);
        return age < (use18 ? 18 : 16);
    }

    public Genealogy getGenealogy() {
        return genealogy;
    }

    // region autoAwards
    public int getAutoAwardSupportPoints() {
        return autoAwardSupportPoints;
    }

    public void setAutoAwardSupportPoints(final int autoAwardSupportPoints) {
        this.autoAwardSupportPoints = autoAwardSupportPoints;
    }

    public void changeAutoAwardSupportPoints(int change) {
        autoAwardSupportPoints += change;
    }
    // endregion autoAwards

    // region Turnover and Retention
    public @Nullable LocalDate getRetirement() {
        return retirement;
    }

    public void setRetirement(final @Nullable LocalDate retirement) {
        this.retirement = retirement;
    }

    /**
     * Use {@link #getBaseLoyalty()} instead.
     */
    @Deprecated(since = "0.50.07", forRemoval = true)
    public int getLoyalty() {
        return getBaseLoyalty();
    }

    /**
     * This method returns the character's base loyalty score.
     *
     * <p><b>Usage:</b> In most cases you will want to use {@link #getAdjustedLoyalty(Faction, boolean)} instead.</p>
     *
     * @return the loyalty value as an {@link Integer}
     */
    public int getBaseLoyalty() {
        return loyalty;
    }

    /**
     * Calculates and returns the adjusted loyalty value for the given campaign faction.
     *
     * @param campaignFaction                     the campaign {@link Faction} being compared with the origin
     *                                            {@link Faction}
     * @param isAlternativeAdvancedMedicalEnabled {@code true} if advanced medical's alternate mode is enabled
     *
     * @return the loyalty value adjusted based on the provided campaign {@link Faction}
     *
     * @author Illiani
     * @since 0.50.07
     */
    public int getAdjustedLoyalty(Faction campaignFaction, boolean isAlternativeAdvancedMedicalEnabled) {
        final int LOYALTY_PENALTY_FOR_ANARCHIST = -2;

        boolean campaignFactionMatchesOriginFaction = originFaction.equals(campaignFaction);
        boolean isClanFaction = campaignFaction.isClan();
        boolean isMercenaryFaction = campaignFaction.isMercenary();
        boolean isPirateFaction = campaignFaction.isPirate();

        int modifier = 0;
        boolean hasHatredForAuthority = options.booleanOption(COMPULSION_ANARCHIST);
        if (hasHatredForAuthority) {
            modifier += commander ? 0 : LOYALTY_PENALTY_FOR_ANARCHIST;
        }

        boolean hasFactionPride = options.booleanOption(COMPULSION_FACTION_PRIDE);
        if (hasFactionPride) {
            modifier += campaignFactionMatchesOriginFaction ? 1 : -2;
        }

        boolean hasFactionLoyalty = options.booleanOption(COMPULSION_FACTION_LOYALTY);
        if (hasFactionLoyalty) {
            modifier += campaignFactionMatchesOriginFaction ? 1 : -4;
        }

        boolean hasOtherFactionDislike = options.booleanOption(COMPULSION_OTHER_FACTION_DISLIKE);
        if (hasOtherFactionDislike) {
            modifier += !campaignFactionMatchesOriginFaction ? -1 : 0;
        }

        boolean hasParentFactionDislike = options.booleanOption(COMPULSION_PARENT_FACTION_DISLIKE);
        if (hasParentFactionDislike) {
            modifier += campaignFactionMatchesOriginFaction ? -1 : 0;
        }

        boolean hasInnerSphereHate = options.booleanOption(COMPULSION_INNER_SPHERE_HATE);
        if (hasInnerSphereHate) {
            modifier += !isClanFaction ? -2 : 0;
        }

        boolean hasClanHate = options.booleanOption(COMPULSION_CLAN_HATE);
        if (hasClanHate) {
            modifier += isClanFaction ? -2 : 0;
        }

        boolean hasOtherFactionHate = options.booleanOption(COMPULSION_OTHER_FACTION_HATE);
        if (hasOtherFactionHate) {
            modifier += !campaignFactionMatchesOriginFaction ? -2 : 0;
        }

        boolean hasParentFactionHate = options.booleanOption(COMPULSION_PARENT_FACTION_HATE);
        if (hasParentFactionHate) {
            modifier += campaignFactionMatchesOriginFaction ? -2 : 0;
        }

        boolean hasMercenaryHate = options.booleanOption(COMPULSION_MERCENARY_HATE);
        if (hasMercenaryHate) {
            modifier += isMercenaryFaction ? -2 : 0;
        }

        boolean hasPirateHate = options.booleanOption(COMPULSION_PIRATE_HATE);
        if (hasPirateHate) {
            modifier += isPirateFaction ? -2 : 0;
        }

        boolean hasBodyModAddiction = options.booleanOption(COMPULSION_BODY_MOD_ADDICTION);
        if (isAlternativeAdvancedMedicalEnabled && hasBodyModAddiction) {
            boolean hasProsthetic = false;
            for (Injury injury : getPermanentInjuries()) {
                InjurySubType injurySubType = injury.getSubType();
                if (injurySubType.isPermanentModification()) {
                    hasProsthetic = true;
                    break;
                }
            }

            modifier += hasProsthetic ? 0 : -2;
        }

        return loyalty + modifier;
    }

    public void setLoyalty(int loyalty) {
        this.loyalty = loyalty;
    }

    /**
     * Changes the loyalty value for the current person by the specified amount. Positive values increase loyalty, while
     * negative values decrease loyalty.
     *
     * @param change The amount to change the loyalty value by.
     */
    public void changeLoyalty(int change) {
        this.loyalty += change;
    }

    /**
     * @param loyaltyModifier the loyalty modifier
     *
     * @return the name corresponding to an individual's loyalty modifier.
     *
     * @throws IllegalStateException if an unexpected value is passed for loyaltyModifier
     */
    public static String getLoyaltyName(int loyaltyModifier) {
        return switch (loyaltyModifier) {
            case -3 -> "Devoted";
            case -2 -> "Loyal";
            case -1 -> "Reliable";
            case 0 -> "Neutral";
            case 1 -> "Unreliable";
            case 2 -> "Disloyal";
            case 3 -> "Treacherous";
            default -> throw new IllegalStateException(
                  "Unexpected value in mekhq/campaign/personnel/Person.java/getLoyaltyName: " + loyaltyModifier);
        };
    }

    int getStoredLoyalty() {
        return storedLoyalty;
    }

    void setStoredLoyalty(int storedLoyalty) {
        this.storedLoyalty = storedLoyalty;
    }

    /**
     * Retrieves the fatigue value for the current person.
     *
     * <p><b>Usage:</b> This method gets the character's raw fatigue score. Generally you likely want to use
     * {@link #getAdjustedFatigue()} instead, as that includes adjustments for the character's SPAs and Flaws.</p>
     *
     * @return The character's raw fatigue value
     */
    public int getFatigueDirect() {
        return fatigue;
    }

    /**
     * Retrieves the adjusted fatigue value for the current person.
     *
     * <p>This method modifies raw Fatigue based on the presence of Fatigue effecting SPAs or Flaws.</p>
     *
     * @return The adjusted fatigue value after accounting for the person's SPAs and Flaws
     */
    public int getAdjustedFatigue() {
        boolean hasDobrowskiSyndrome = options.booleanOption(UNOFFICIAL_DOBROWSKI_SYNDROME);

        int modifier = 0;

        if (hasDobrowskiSyndrome) {
            modifier += 2;
        }

        int adjustedFatigue = fatigue + modifier;
        return clamp(adjustedFatigue, FATIGUE_MINIMUM, FATIGUE_CAP);
    }

    public void setFatigue(final int fatigue) {
        this.fatigue = fatigue;
    }

    public int getPermanentFatigue() {
        return permanentFatigue;
    }

    public void changePermanentFatigue(final int delta) {
        permanentFatigue += delta;
    }

    /**
     * Adjusts the current fatigue level by the specified amount, applying an SPA fatigue multiplier where applicable.
     *
     * <p>This method modifies the fatigue level based on the given {@code delta} value. Positive values, which
     * indicate an increase in fatigue, are scaled by the result of {@link #getFatigueMultiplier()} and rounded down
     * using {@link Math#floor(double)}, to a minimum of 1. Negative values, which indicate a reduction in fatigue, are
     * applied directly without modification.</p>
     *
     * @param delta The amount to adjust the fatigue by. Positive values represent fatigue gain and are scaled by the
     *              fatigue multiplier, while negative values represent fatigue reduction and are applied as-is.
     */
    public void changeFatigue(int delta) {
        changeFatigue(delta, true);
    }

    /**
     * Adjusts the current fatigue level by the specified amount.
     *
     * <p>If {@code isApplyMultiplier} is {@code true}, positive values are scaled by the result of
     * {@link #getFatigueMultiplier()} and rounded down, to a minimum of 1. Otherwise, and for all negative values, the
     * change is applied as-is.</p>
     *
     * @param delta             The amount to adjust the fatigue by.
     * @param isApplyMultiplier {@code true} if fatigue gain should be scaled by the character's fatigue multiplier
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void changeFatigue(int delta, boolean isApplyMultiplier) {
        if ((delta > 0) && isApplyMultiplier) {
            // Only fatigue gain is modified by SPAs, not reduction.
            delta = max(1, (int) floor(delta * getFatigueMultiplier()));
        }

        fatigue += delta;

        fatigue = clamp(fatigue, FATIGUE_MINIMUM, FATIGUE_CAP);
    }

    public boolean getIsRecoveringFromFatigue() {
        return isRecoveringFromFatigue;
    }

    public void setIsRecoveringFromFatigue(final boolean isRecoveringFromFatigue) {
        this.isRecoveringFromFatigue = isRecoveringFromFatigue;
    }

    /**
     * Whether this person was sent on leave because their fatigue reached the campaign's leave threshold. Only this
     * leave ends by itself once their fatigue has recovered; leave for any other reason is left alone.
     *
     * <p>Any change of personnel status clears this flag.</p>
     *
     * @return {@code true} if this person is on leave because of fatigue
     *
     * @author Illiani
     * @since 0.51.01
     */
    public boolean isOnFatigueLeave() {
        return isOnFatigueLeave;
    }

    /**
     * @param isOnFatigueLeave {@code true} if this person has just been sent on leave because of fatigue
     *
     * @author Illiani
     * @see #isOnFatigueLeave()
     * @since 0.51.01
     */
    public void setIsOnFatigueLeave(final boolean isOnFatigueLeave) {
        this.isOnFatigueLeave = isOnFatigueLeave;
    }

    /**
     * Calculates the fatigue multiplier for a character based on their traits and fitness-related options.
     *
     * <p>The calculation is influenced by the following conditions:</p>
     * <ul>
     *     <li><b>{@code FLAW_GLASS_JAW}</b>: If set, increases the multiplier by 1.</li>
     *     <li><b>{@code ATOW_TOUGHNESS}</b>: If set, decreases the multiplier by 1.</li>
     *     <li>Both {@code FLAW_GLASS_JAW} and {@code ATOW_TOUGHNESS} cannot modify the multiplier if both are
     *     present, as they cancel each other out.</li>
     *     <li><b>{@code ATOW_FIT}</b>: If set, decreases the multiplier by 1.</li>
     *     <li><b>{@code FLAW_UNFIT}</b>: If set, increases the multiplier by 1.</li>
     *     <li>Both {@code ATOW_FIT} and {@code FLAW_UNFIT}, when present simultaneously, cancel each other out and
     *     do not affect the multiplier.</li>
     * </ul>
     *
     * <p>After calculating the initial multiplier, the following adjustments are applied:</p>
     * <ul>
     *     <li>If the resulting multiplier equals {@code 0}, it is set to {@code 0.5} to avoid zeroing Fatigue.</li>
     *     <li>If the resulting multiplier is less than {@code 0}, it is set to a minimum value of {@code 0.25}.</li>
     * </ul>
     *
     * @return the calculated fatigue multiplier, adjusted based on the character's traits and options
     *
     * @author Illiani
     * @since 0.50.05
     */
    private double getFatigueMultiplier() {
        double fatigueMultiplier = 1;

        // Glass Jaw and Toughness
        boolean hasGlassJaw = options.booleanOption(FLAW_GLASS_JAW);
        boolean hasToughness = options.booleanOption(ATOW_TOUGHNESS);
        boolean modifyForGlassJawToughness = !(hasGlassJaw && hasToughness);

        if (modifyForGlassJawToughness) {
            fatigueMultiplier += (hasGlassJaw ? 1 : 0);
            fatigueMultiplier -= (hasToughness ? 1 : 0);
        }

        // Fit and Unfit
        boolean hasFit = options.booleanOption(ATOW_FIT);
        boolean hasUnfit = options.booleanOption(FLAW_UNFIT);
        boolean modifyForFitness = !(hasFit && hasUnfit);

        if (modifyForFitness) {
            fatigueMultiplier += (hasUnfit ? 1 : 0);
            fatigueMultiplier -= (hasFit ? 1 : 0);
        }

        // Conclusion
        if (fatigueMultiplier == 0) {
            fatigueMultiplier = 0.5;
        } else if (fatigueMultiplier < 0) {
            fatigueMultiplier = 0.25;
        }

        return fatigueMultiplier;
    }
    // region Turnover and Retention

    // region Pregnancy
    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(final LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public LocalDate getExpectedDueDate() {
        return expectedDueDate;
    }

    public void setExpectedDueDate(final LocalDate expectedDueDate) {
        this.expectedDueDate = expectedDueDate;
    }

    public String getDueDateAsString(final Campaign campaign) {
        final LocalDate date = campaign.getCampaignOptions().get(CampaignOption.DISPLAY_TRUE_DUE_DATE) ?
                                     getDueDate() :
                                     getExpectedDueDate();
        return (date == null) ? "" : MekHQ.getMHQOptions().getDisplayFormattedDate(date);
    }

    public boolean isPregnant() {
        return dueDate != null;
    }
    // endregion Pregnancy

    // region Experience

    /**
     * @return the current experience points (XP) of the character.
     */
    public int getXP() {
        return xp;
    }

    /**
     * Awards experience points (XP) to the character and optionally tracks the total XP earnings if enabled.
     *
     * <p>This method increments the current XP by the specified amount and, if the campaign
     * option for tracking total XP earnings is enabled, updates the total XP earnings as well.</p>
     *
     * @param campaign the {@link Campaign} instance providing the campaign options
     * @param delta    the amount of XP to be awarded
     */
    public void awardXP(final Campaign campaign, final int delta) {
        this.xp = max(0, delta + xp);
        if (campaign.getCampaignOptions().get(CampaignOption.TRACK_TOTAL_XP_EARNINGS)) {
            changeTotalXPEarnings(delta);
        }
    }

    /**
     * Spends (deducts) experience points (XP) from the character's current XP total.
     *
     * <p>This method decrements the current XP by the specified amount.</p>
     *
     * <p><b>Usage:</b> this method should only be used when the act of spending XP cannot change the characters'
     * experience level (green, veteran, etc.). In <b>all</b> other instances {@link #spendXPOnSkills(Campaign, int)}
     * must be used.</p>
     *
     * @param xp the amount of XP to deduct
     */
    public void spendXP(final int xp) {
        this.xp -= xp;
    }

    /**
     * Processes spending XP on skill upgrades for the character and checks for veterancy SPA (Special Personnel
     * Ability) gain.
     *
     * <p>Deducts the specified XP amount, and if campaign options and the character's veteran status allow, attempts
     * to assign a veterancy special ability. Triggers relevant events and logs a report if a SPA is gained.</p>
     *
     * @param campaign the campaign context for skill and SPA gain rules
     * @param xp       the amount of XP to spend
     *
     * @author Illiani
     * @since 0.50.10
     */
    public void spendXPOnSkills(final Campaign campaign, final int xp) {
        spendXP(xp); // Process spending of XP as normal

        // Check whether we need to process the veterancy SPA gain
        processVeterancyAwards(campaign);
    }

    public void processVeterancyAwards(Campaign campaign) {
        CampaignOptions campaignOptions = campaign.getCampaignOptions();
        boolean isUseAbilities = campaignOptions.get(CampaignOption.USE_ABILITIES);
        boolean isUseVeterancySPA = campaignOptions.get(CampaignOption.AWARD_VETERANCY_SP_AS);
        if (hasGainedVeterancySPA || !isUseAbilities || !isUseVeterancySPA) {
            return;
        }

        // Is the character a veteran in their primary profession?
        int experienceLevel = getExperienceLevel(campaignOptions,
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate(),
              false,
              true);
        if (experienceLevel < EXP_VETERAN) {
            return;
        }

        boolean isIgnoreSPAEligibility = !campaignOptions.get(CampaignOption.AWARD_RELEVANT_VETERANCY_SP_AS);
        SingleSpecialAbilityGenerator singleSpecialAbilityGenerator = new SingleSpecialAbilityGenerator();
        String spaGained = singleSpecialAbilityGenerator.rollSPA(campaign, this, true, isIgnoreSPAEligibility, true,
              false);
        if (spaGained == null) {
            return;
        } else {
            hasGainedVeterancySPA = true;
        }

        String spaGainedMessage = getVeterancyAwardReport(spaGained);
        campaign.addReport(PERSONNEL, spaGainedMessage);
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    /**
     * Generates a formatted report string describing the veterancy SPA award for a person.
     *
     * <p>Removes any specialization or extra information in parentheses from the SPA name, applies color formatting
     * to the SPA, and returns a localized report message string suitable for display in the daily report.</p>
     *
     * @param spaGained the name of the SPA gained (may include specialization in parentheses)
     *
     * @return a formatted, localized report string announcing the award
     *
     * @author Illiani
     * @since 0.50.10
     */
    public String getVeterancyAwardReport(String spaGained) {
        String spaGainedClean = spaGained.replaceAll("\\s*\\([^)]*\\)", "");
        String veteranColor = MekHQ.getMHQOptions().getFontColorSkillVeteranHexColor();
        String amazingColor = getWarningColor(); // We use warning as it can be a positive or negative event
        return String.format(resources.getString("Person.veterancySPA.gain"),
              getHyperlinkedFullTitle(), spanOpeningWithCustomColor(veteranColor), CLOSING_SPAN_TAG,
              spanOpeningWithCustomColor(amazingColor), spaGainedClean, CLOSING_SPAN_TAG);
    }

    /**
     * Sets the current experience points (XP) for the character and optionally tracks the adjustment in total XP
     * earnings if enabled.
     *
     * <p>This method updates the current XP to the specified value. If the campaign option for tracking total XP
     * earnings is enabled, it also calculates and updates the total XP earnings based on the difference between the new
     * and current XP values.</p>
     *
     * @param campaign the {@link Campaign} instance providing the campaign options
     * @param xp       the new XP value to set
     */
    public void setXP(final Campaign campaign, final int xp) {
        if (campaign.getCampaignOptions().get(CampaignOption.TRACK_TOTAL_XP_EARNINGS)) {
            changeTotalXPEarnings(xp - getXP());
        }
        setXPDirect(xp);
    }

    /**
     * Directly sets the experience points (XP) for the entity without adjusting total XP earnings tracking.
     *
     * <p>This method updates the XP value directly, bypassing any optional campaign-related tracking logic.</p>
     *
     * <p><b>Usage:</b> Generally this should only be used in special circumstances, as it bypasses the tracking of
     * experience point gains. For most use cases {@code #awardXP()} or {@code #setXP()} are preferred.</p>
     *
     * @param xp the new XP value to set
     */
    public void setXPDirect(final int xp) {
        this.xp = xp;
    }

    public int getTotalXPEarnings() {
        return totalXPEarnings;
    }

    public void changeTotalXPEarnings(final int xp) {
        setTotalXPEarnings(getTotalXPEarnings() + xp);
    }

    public void setTotalXPEarnings(final int totalXPEarnings) {
        this.totalXPEarnings = totalXPEarnings;
    }
    // endregion Experience

    public int getAcquisitions() {
        return acquisitions;
    }

    public void setAcquisition(final int acquisitions) {
        this.acquisitions = acquisitions;
    }

    public void incrementAcquisition() {
        acquisitions++;
    }

    public void setDoctorId(final @Nullable UUID doctorId, final int daysToWaitForHealing) {
        this.doctorId = doctorId;
        this.daysToWaitForHealing = daysToWaitForHealing;
    }

    public void decrementDaysToWaitForHealing() {
        if (daysToWaitForHealing > 0) {
            daysToWaitForHealing--;
        }
    }

    public boolean isDeployed() {
        return (getUnit() != null) && (getUnit().getScenarioId() != -1);
    }

    @Override
    public boolean canBeManuallyDispatched() {
        // A deployed person is committed to a scenario, and a student is tied to their academy campus.
        return !isDeployed() && !getStatus().isStudent();
    }

    public String getBiography() {
        return biography;
    }

    public void setBiography(final String biography) {
        this.biography = biography;
    }

    public EducationLevel getEduHighestEducation() {
        return eduHighestEducation;
    }

    public void setEduHighestEducation(final EducationLevel eduHighestEducation) {
        this.eduHighestEducation = eduHighestEducation;
    }

    /**
     * Returns an estimated journey time in days to or from the academy.
     *
     * <p>This value is a snapshot recorded at enrollment or journey-start and may not reflect the
     * actual remaining travel time. The person's {@link AbstractLocation} (accessible via
     * {@link #getCurrentLocation()}) holds the authoritative travel state including the live
     * {@link mekhq.campaign.JumpPath}.</p>
     */
    public int getEduJourneyTime() {
        return eduJourneyTime;
    }

    public void setEduJourneyTime(final int eduJourneyTime) {
        this.eduJourneyTime = eduJourneyTime;
    }

    /**
     * Returns an estimated count of days elapsed since the person began their current journey.
     *
     * <p>This counter is incremented each day during JOURNEY_TO_CAMPUS and JOURNEY_FROM_CAMPUS
     * stages as a rough progress indicator. The person's {@link AbstractLocation} (accessible via
     * {@link #getCurrentLocation()}) holds the authoritative travel state including the live
     * {@link mekhq.campaign.JumpPath}.</p>
     */
    public int getEduDaysOfTravel() {
        return eduDaysOfTravel;
    }

    public void setEduDaysOfTravel(final int eduDaysOfTravel) {
        this.eduDaysOfTravel = eduDaysOfTravel;
    }

    /**
     * Increments the number of educational travel days by 1.
     *
     * <p>See {@link #getEduDaysOfTravel()} for caveats about accuracy.</p>
     */
    public void incrementEduDaysOfTravel() {
        this.eduDaysOfTravel++;
    }

    /**
     * Returns the ID of the planetary system where the person's academy campus is located.
     *
     * <p>The primary source is the location tree: this walks the person's parent chain to find
     * the nearest {@link AcademyCampusLocation}, then returns the system ID from its parent {@link AbstractLocation}
     * (typically a {@link mekhq.campaign.FixedLocation}).</p>
     *
     * <p>If no campus node is reachable in the tree — for example, during JOURNEY_FROM_CAMPUS,
     * a local-academy transit before campus arrival, or when loading a pre-location-tree save file — this falls back to
     * a transient value populated from the legacy {@code eduAcademySystem} XML tag.</p>
     *
     * @return the campus system ID, or {@code null} if not derivable from either source
     */
    public @Nullable String getEduAcademySystem() {
        for (ILocation cursor = getParentLocation(); cursor != null; cursor = cursor.getParentLocation()) {
            if (cursor instanceof AcademyCampusLocation) {
                ILocation campusParent = cursor.getParentLocation();
                if (campusParent instanceof AbstractLocation location) {
                    PlanetarySystem system = location.getCurrentSystem();
                    if (system != null) {
                        return system.getId();
                    }
                }
                return legacyEduAcademySystem;
            }
        }
        return legacyEduAcademySystem;
    }

    public void setEduAcademySystem(final String academySystem) {
        // The authoritative source is the location tree (see getEduAcademySystem()).
        // This value is stored transiently as a fallback for callers that set the system
        // before a travel CurrentLocation is established (e.g. test setup, enrollment).
        // It is not persisted to XML.
        this.legacyEduAcademySystem = academySystem;
    }

    public List<UUID> getEduTagAlongs() {
        return eduTagAlongs;
    }

    public void setEduTagAlongs(final List<UUID> eduTagAlongs) {
        this.eduTagAlongs = eduTagAlongs;
    }

    public void addEduTagAlong(final UUID tagAlong) {
        this.eduTagAlongs.add(tagAlong);
    }

    /**
     * Returns the id of the {@link mekhq.campaign.base.PlayerBase} this person left from to attend an academy, or
     * {@code null} if they left from the main force. Students return here once their education ends.
     */
    public @Nullable UUID getEduOriginBaseId() {
        return eduOriginBaseId;
    }

    public void setEduOriginBaseId(final @Nullable UUID eduOriginBaseId) {
        this.eduOriginBaseId = eduOriginBaseId;
    }

    public List<String> getEduFailedApplications() {
        return eduFailedApplications;
    }

    public void addEduFailedApplications(final String failedApplication) {
        eduFailedApplications.add(failedApplication);
    }

    public int getEduEducationTime() {
        return eduEducationTime;
    }

    public void setEduEducationTime(final int eduEducationTime) {
        this.eduEducationTime = eduEducationTime;
    }

    public String getEduAcademyNameInSet() {
        return eduAcademyNameInSet;
    }

    public void setEduAcademyNameInSet(final String eduAcademyNameInSet) {
        this.eduAcademyNameInSet = eduAcademyNameInSet;
    }

    public String getEduAcademyFaction() {
        return eduAcademyFaction;
    }

    public void setEduAcademyFaction(final String eduAcademyFaction) {
        this.eduAcademyFaction = eduAcademyFaction;
    }

    public Integer getEduCourseIndex() {
        return eduCourseIndex;
    }

    public void setEduCourseIndex(final Integer eduCourseIndex) {
        this.eduCourseIndex = eduCourseIndex;
    }

    public EducationStage getEduEducationStage() {
        return eduEducationStage;
    }

    public void setEduEducationStage(final EducationStage eduEducationStage) {
        this.eduEducationStage = eduEducationStage;
    }

    public String getEduAcademyName() {
        return eduAcademyName;
    }

    public void setEduAcademyName(final String eduAcademyName) {
        this.eduAcademyName = eduAcademyName;
    }

    public void setEduAcademySet(final String eduAcademySet) {
        this.eduAcademySet = eduAcademySet;
    }

    public String getEduAcademySet() {
        return eduAcademySet;
    }

    public double getTrainingForceEducationTime() {
        return trainingForceEducationTime;
    }

    public void setTrainingForceEducationTime(final double trainingForceEducationTime) {
        this.trainingForceEducationTime = trainingForceEducationTime;
    }

    public void changeTrainingForceEducationTime(final double delta) {
        this.trainingForceEducationTime = max(0.0, trainingForceEducationTime + delta);
    }

    public Aggression getAggression() {
        return aggression;
    }

    public void setAggression(final Aggression aggression) {
        this.aggression = aggression;
    }

    public int getAggressionDescriptionIndex() {
        return aggressionDescriptionIndex;
    }

    /**
     * Sets the index value for the {@link Aggression} description.
     *
     * @param aggressionDescriptionIndex The index value to set for the aggression description. It will be clamped to
     *                                   ensure it remains within the valid range.
     */
    public void setAggressionDescriptionIndex(final int aggressionDescriptionIndex) {
        this.aggressionDescriptionIndex = clamp(aggressionDescriptionIndex, 0, Aggression.MAXIMUM_VARIATIONS - 1);
    }

    Aggression getStoredAggression() {
        return storedAggression;
    }

    void setStoredAggression(Aggression storedAggression) {
        this.storedAggression = storedAggression;
    }

    int getStoredAggressionDescriptionIndex() {
        return storedAggressionDescriptionIndex;
    }

    void setStoredAggressionDescriptionIndex(int storedAggressionDescriptionIndex) {
        this.storedAggressionDescriptionIndex = storedAggressionDescriptionIndex;
    }

    public Ambition getAmbition() {
        return ambition;
    }

    public void setAmbition(final Ambition ambition) {
        this.ambition = ambition;
    }

    public int getAmbitionDescriptionIndex() {
        return ambitionDescriptionIndex;
    }

    /**
     * Sets the index value for the {@link Ambition} description.
     *
     * @param ambitionDescriptionIndex The index value to set for the Ambition description. It will be clamped to ensure
     *                                 it remains within the valid range.
     */
    public void setAmbitionDescriptionIndex(final int ambitionDescriptionIndex) {
        this.ambitionDescriptionIndex = clamp(ambitionDescriptionIndex, 0, Ambition.MAXIMUM_VARIATIONS - 1);
    }

    Ambition getStoredAmbition() {
        return storedAmbition;
    }

    void setStoredAmbition(Ambition storedAmbition) {
        this.storedAmbition = storedAmbition;
    }

    int getStoredAmbitionDescriptionIndex() {
        return storedAmbitionDescriptionIndex;
    }

    void setStoredAmbitionDescriptionIndex(int storedAmbitionDescriptionIndex) {
        this.storedAmbitionDescriptionIndex = storedAmbitionDescriptionIndex;
    }

    public Greed getGreed() {
        return greed;
    }

    public void setGreed(final Greed greed) {
        this.greed = greed;
    }

    public int getGreedDescriptionIndex() {
        return greedDescriptionIndex;
    }

    /**
     * Sets the index value for the {@link Greed} description.
     *
     * @param greedDescriptionIndex The index value to set for the Greed description. It will be clamped to ensure it
     *                              remains within the valid range.
     */
    public void setGreedDescriptionIndex(final int greedDescriptionIndex) {
        this.greedDescriptionIndex = clamp(greedDescriptionIndex, 0, Greed.MAXIMUM_VARIATIONS - 1);
    }

    Greed getStoredGreed() {
        return storedGreed;
    }

    void setStoredGreed(Greed storedGreed) {
        this.storedGreed = storedGreed;
    }

    int getStoredGreedDescriptionIndex() {
        return storedGreedDescriptionIndex;
    }

    void setStoredGreedDescriptionIndex(int storedGreedDescriptionIndex) {
        this.storedGreedDescriptionIndex = storedGreedDescriptionIndex;
    }

    public Social getSocial() {
        return social;
    }

    public void setSocial(final Social social) {
        this.social = social;
    }

    public int getSocialDescriptionIndex() {
        return socialDescriptionIndex;
    }

    /**
     * Sets the index value for the {@link Social} description.
     *
     * @param socialDescriptionIndex The index value to set for the Social description. It will be clamped to ensure it
     *                               remains within the valid range.
     */
    public void setSocialDescriptionIndex(final int socialDescriptionIndex) {
        this.socialDescriptionIndex = clamp(socialDescriptionIndex, 0, Social.MAXIMUM_VARIATIONS - 1);
    }

    Social getStoredSocial() {
        return storedSocial;
    }

    void setStoredSocial(Social storedSocial) {
        this.storedSocial = storedSocial;
    }

    int getStoredSocialDescriptionIndex() {
        return storedSocialDescriptionIndex;
    }

    void setStoredSocialDescriptionIndex(int storedSocialDescriptionIndex) {
        this.storedSocialDescriptionIndex = storedSocialDescriptionIndex;
    }

    public PersonalityQuirk getPersonalityQuirk() {
        return personalityQuirk;
    }

    public void setPersonalityQuirk(final PersonalityQuirk personalityQuirk) {
        this.personalityQuirk = personalityQuirk;
    }

    public int getPersonalityQuirkDescriptionIndex() {
        return personalityQuirkDescriptionIndex;
    }

    /**
     * Sets the index value for the {@link PersonalityQuirk} description.
     *
     * @param personalityQuirkDescriptionIndex The index value to set for the quirk description. It will be clamped to
     *                                         ensure it remains within the valid range.
     */
    public void setPersonalityQuirkDescriptionIndex(final int personalityQuirkDescriptionIndex) {
        this.personalityQuirkDescriptionIndex = clamp(personalityQuirkDescriptionIndex,
              0,
              PersonalityQuirk.MAXIMUM_VARIATIONS - 1);
    }

    PersonalityQuirk getStoredPersonalityQuirk() {
        return storedPersonalityQuirk;
    }

    void setStoredPersonalityQuirk(PersonalityQuirk storedPersonalityQuirk) {
        this.storedPersonalityQuirk = storedPersonalityQuirk;
    }

    int getStoredPersonalityQuirkDescriptionIndex() {
        return storedPersonalityQuirkDescriptionIndex;
    }

    void setStoredPersonalityQuirkDescriptionIndex(int storedPersonalityQuirkDescriptionIndex) {
        this.storedPersonalityQuirkDescriptionIndex = storedPersonalityQuirkDescriptionIndex;
    }

    public Reasoning getReasoning() {
        return reasoning;
    }

    public void setReasoning(final Reasoning reasoning) {
        this.reasoning = reasoning;
    }

    public int getPerformanceExamScore() {
        return performanceExamScore;
    }

    public void setPerformanceExamScore(final int performanceExamScore) {
        this.performanceExamScore = performanceExamScore;
    }

    @Deprecated(since = "0.50.07", forRemoval = true)
    public int getReasoningDescriptionIndex() {
        return 0;
    }

    @Deprecated(since = "0.50.07", forRemoval = true)
    public void setReasoningDescriptionIndex(final int reasoningDescriptionIndex) {
    }

    Reasoning getStoredReasoning() {
        return storedReasoning;
    }

    void setStoredReasoning(Reasoning storedReasoning) {
        this.storedReasoning = storedReasoning;
    }

    @Deprecated(since = "0.50.07", forRemoval = true)
    int getStoredReasoningDescriptionIndex() {
        return 0;
    }

    @Deprecated(since = "0.50.07", forRemoval = true)
    void setStoredReasoningDescriptionIndex(int storedReasoningDescriptionIndex) {
    }

    public String getPersonalityDescription() {
        return personalityDescription;
    }

    public void setPersonalityDescription(final String personalityDescription) {
        this.personalityDescription = personalityDescription;
    }

    public String getPersonalityInterviewNotes() {
        return personalityInterviewNotes;
    }

    public void setPersonalityInterviewNotes(final String personalityInterviewNotes) {
        this.personalityInterviewNotes = personalityInterviewNotes;
    }

    public boolean isSufferingFromClinicalParanoia() {
        return sufferingFromClinicalParanoia;
    }

    public void setSufferingFromClinicalParanoia(final boolean sufferingFromClinicalParanoia) {
        this.sufferingFromClinicalParanoia = sufferingFromClinicalParanoia;
    }

    public boolean isDarkSecretRevealed() {
        return darkSecretRevealed;
    }

    public void setDarkSecretRevealed(final boolean darkSecretRevealed) {
        this.darkSecretRevealed = darkSecretRevealed;
    }

    public @Nullable LocalDate getBurnedConnectionsEndDate() {
        return burnedConnectionsEndDate;
    }

    public void setBurnedConnectionsEndDate(final @Nullable LocalDate burnedConnectionsEndDate) {
        this.burnedConnectionsEndDate = burnedConnectionsEndDate;
    }

    // region Flags
    public boolean isClanPersonnel() {
        return clanPersonnel;
    }

    public void setClanPersonnel(final boolean clanPersonnel) {
        this.clanPersonnel = clanPersonnel;
    }

    /**
     * @return true if the person is the campaign commander, false otherwise.
     */
    public boolean isCommander() {
        return commander;
    }

    /**
     * Flags the person as the campaign commander.
     */
    public void setCommander(final boolean commander) {
        this.commander = commander;
    }

    public boolean isSecondInCommand() {
        return secondInCommand;
    }

    public void setSecondInCommand(final boolean secondInCommand) {
        this.secondInCommand = secondInCommand;
    }

    public boolean isDivorceable() {
        return divorceable;
    }

    public void setDivorceable(final boolean divorceable) {
        this.divorceable = divorceable;
    }

    public boolean isFounder() {
        return founder;
    }

    public void setFounder(final boolean founder) {
        this.founder = founder;
    }

    public boolean isImmortal() {
        return immortal;
    }

    public void setImmortal(final boolean immortal) {
        this.immortal = immortal;
    }

    public boolean isQuickTrainIgnore() {
        return quickTrainIgnore;
    }

    public void setQuickTrainIgnore(final boolean quickTrainIgnore) {
        this.quickTrainIgnore = quickTrainIgnore;
    }

    public boolean isSalvageSupervisor() {
        return salvageSupervisor;
    }

    public void setSalvageSupervisor(final boolean salvageSupervisor) {
        this.salvageSupervisor = salvageSupervisor;
    }

    /** @return whether this person is the command's lead negotiator, put forward by default at contract negotiations */
    public boolean isLeadNegotiator() {
        return leadNegotiator;
    }

    public void setLeadNegotiator(final boolean leadNegotiator) {
        this.leadNegotiator = leadNegotiator;
    }

    /** @return whether this person is the command's chief medical officer */
    public boolean isChiefMedicalOfficer() {
        return chiefMedicalOfficer;
    }

    public void setChiefMedicalOfficer(final boolean chiefMedicalOfficer) {
        this.chiefMedicalOfficer = chiefMedicalOfficer;
    }

    /** @return whether this person is the command's head technician */
    public boolean isHeadTechnician() {
        return headTechnician;
    }

    public void setHeadTechnician(final boolean headTechnician) {
        this.headTechnician = headTechnician;
    }

    /** @return whether this person is the command's chief administrator */
    public boolean isChiefAdministrator() {
        return chiefAdministrator;
    }

    public void setChiefAdministrator(final boolean chiefAdministrator) {
        this.chiefAdministrator = chiefAdministrator;
    }

    /**
     * Whether this person heads the department their primary role names - the head Mek Tech, the head logistics
     * administrator, and so on. Which department is not stored: it is whichever their primary role identifies, so the
     * two can never disagree.
     *
     * @return {@code true} if this person heads their department
     */
    public boolean isDepartmentHead() {
        return departmentHead;
    }

    public void setDepartmentHead(final boolean departmentHead) {
        this.departmentHead = departmentHead;
    }

    public boolean isUnderProtection() {
        return underProtection;
    }

    public void setUnderProtection(final boolean underProtection) {
        this.underProtection = underProtection;
    }

    public boolean isNeverAssignMaintenanceAutomatically() {
        return neverAssignMaintenanceAutomatically;
    }

    public void setNeverAssignMaintenanceAutomatically(final boolean neverAssignMaintenanceAutomatically) {
        this.neverAssignMaintenanceAutomatically = neverAssignMaintenanceAutomatically;
    }

    public boolean isCoverIllicitMedicalExpenses() {
        return coverIllicitMedicalExpenses;
    }

    public void setCoverIllicitMedicalExpenses(final boolean coverIllicitMedicalExpenses) {
        this.coverIllicitMedicalExpenses = coverIllicitMedicalExpenses;
    }

    public boolean isBlockMaternityLeave() {
        return blockMaternityLeave;
    }

    public void setBlockMaternityLeave(final boolean blockMaternityLeave) {
        this.blockMaternityLeave = blockMaternityLeave;
    }

    public boolean isEmployed() {
        return status != PersonnelStatus.CAMP_FOLLOWER;
    }

    /**
     * Determines whether this person is open to marriage or romantic relationships.
     *
     * <p>A person is considered marriageable if they have romantic interest in at least one gender (men, women, or
     * both). Aromantic/asexual individuals who prefer neither gender are not marriageable.</p>
     *
     * @return {@code true} if the person has romantic interest in men, women, or both; {@code false} if
     *       aromantic/asexual
     */
    public boolean isMarriageable() {
        return isPrefersMen() || isPrefersWomen();
    }

    @Deprecated(since = "0.50.10", forRemoval = true)
    public void setMarriageable(final boolean marriageable) {
        this.marriageable = marriageable;
    }

    public boolean isPrefersMen() {
        return prefersMen;
    }

    public void setPrefersMen(final boolean prefersMen) {
        this.prefersMen = prefersMen;
    }

    public boolean isPrefersWomen() {
        return prefersWomen;
    }

    public void setPrefersWomen(final boolean prefersWomen) {
        this.prefersWomen = prefersWomen;
    }

    public boolean isWantsChildren() {return wantsChildren;}

    public void setWantsChildren(final boolean wantsChildren) {this.wantsChildren = wantsChildren;}

    public boolean isHidePersonality() {
        return hidePersonality;
    }

    public void setHidePersonality(final boolean hidePersonality) {
        this.hidePersonality = hidePersonality;
    }
    // endregion Flags

    public ExtraData getExtraData() {
        return extraData;
    }

    // region File I/O
    public void writeToXML(final PrintWriter pw, int indent, final Campaign campaign) {
        MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "person", "id", id, "type", getClass());
        indent = writeToXMLHeadless(pw, indent, campaign);
        MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "person");
    }

    public int writeToXMLHeadless(PrintWriter pw, int indent, Campaign campaign) {
        try {
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "id", id.toString());

            // region Name
            if (!isNullOrBlank(getPreNominal())) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "preNominal", getPreNominal());
            }
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "givenName", getGivenName());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "surname", getSurname());
            if (!isNullOrBlank(getPostNominal())) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "postNominal", getPostNominal());
            }

            if (getMaidenName() != null) { // this is only a != null comparison because empty is a use case for divorce
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "maidenName", getMaidenName());
            }

            if (!isNullOrBlank(getCallsign())) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "callsign", getCallsign());
            }
            // endregion Name

            // Always save the primary role
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "primaryRole", getPrimaryRole().name());
            if (!getSecondaryRole().isNone()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "secondaryRole", getSecondaryRole().name());
            }

            if (primaryDesignator != ROMDesignation.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "primaryDesignator", primaryDesignator.name());
            }

            if (secondaryDesignator != ROMDesignation.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "secondaryDesignator", secondaryDesignator.name());
            }

            // Always save the person's origin faction
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "faction", originFaction.getShortName());
            if (originPlanet != null) {
                MHQXMLUtility.writeSimpleXMLAttributedTag(pw, indent,
                      "planetId",
                      "systemId",
                      originPlanet.getParentSystem().getId(),
                      originPlanet.getId());
            }

            if (becomingBondsmanEndDate != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "becomingBondsmanEndDate", becomingBondsmanEndDate);
            }

            if (!getPhenotype().isNone()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "phenotype", getPhenotype().name());
            }

            if (!isNullOrBlank(bloodname)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "bloodname", bloodname);
            }
            // Written only when set, so a campaign with no Clan personnel writes the save it always did
            // and one from an older build loads with no descent recorded rather than a wrong one.
            if (!isNullOrBlank(bloodhouse)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "bloodhouse", bloodhouse);
            }

            // As above: written only when the legacy is actually in use, so nothing changes for a
            // campaign without Clan personnel and an older save loads with no role rather than a
            // wrong one.
            if (geneticLegacyRole.isInUse()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "geneticLegacyRole", geneticLegacyRole.name());
            }

            if (!isNullOrBlank(biography)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "biography", biography);
            }

            if (vocationalXPTimer > 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "vocationalXPTimer", vocationalXPTimer);
            }

            if (!genealogy.isEmpty()) {
                genealogy.writeToXML(pw, indent);
            }
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "dueDate", getDueDate());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "expectedDueDate", getExpectedDueDate());
            getPortrait().writeToXML(pw, indent);
            if (getXP() != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "xp", getXP());
            }

            if (getTotalXPEarnings() != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "totalXPEarnings", getTotalXPEarnings());
            }

            if (daysToWaitForHealing != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "daysToWaitForHealing", daysToWaitForHealing);
            }
            // Always save the person's gender, as it would otherwise get confusing fast
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "gender", getGender().name());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "bloodGroup", getBloodGroup().name());
            if (!getRankSystem().equals(campaign.getPlayerForce().getRankSystem())) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "rankSystem", getRankSystem().getCode());
            }
            // Always save a person's rank
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "rank", getRankNumeric());
            if (getRankLevel() != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "rankLevel", getRankLevel());
            }

            if (!getManeiDominiClass().isNone()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "maneiDominiClass", getManeiDominiClass().name());
            }

            if (!getManeiDominiRank().isNone()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "maneiDominiRank", getManeiDominiRank().name());
            }

            if (nTasks > 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "nTasks", nTasks);
            }

            // Empty check is to self-correct instances where we didn't cleanly remove the doctor following injuries
            // getting healed
            if (!injuries.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "doctorId", doctorId);
            }

            if (getUnit() != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "unitId", getUnit().getId());
            }

            if ((lastAssignedUnitId != null) && (lastAssignedCrewSeat != null)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "lastAssignedUnitId", lastAssignedUnitId);
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "lastAssignedCrewSeat", lastAssignedCrewSeat.name());
            }

            if (!salary.equals(Money.of(-1))) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "salary", salary);
            }

            if (!totalEarnings.equals(Money.of(0))) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "totalEarnings", totalEarnings);
            }
            // Always save a person's status, to make it easy to parse the personnel saved
            // data
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "status", status.name());
            if (prisonerStatus != PrisonerStatus.FREE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "prisonerStatus", prisonerStatus.name());
            }

            if (hits > 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "hits", hits);
            }

            if (hitsPrior > 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "hitsPrior", hitsPrior);
            }

            if (toughness != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "toughness", toughness);
            }

            if ((armorKitName != null) && !armorKitName.equals(ArmorKitCatalog.DEFAULT_ARMOR_KIT_NAME)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "armorKitName", armorKitName);
            }

            if (intendedArmorKitName != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "intendedArmorKitName", intendedArmorKitName);
            }

            if (repairKitName != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "repairKitName", repairKitName);
            }

            if (intendedRepairKitName != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "intendedRepairKitName", intendedRepairKitName);
            }

            if (secondaryKitName != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "secondaryKitName", secondaryKitName);
            }

            if (intendedSecondaryKitName != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "intendedSecondaryKitName", intendedSecondaryKitName);
            }

            if (chaosCampaignReputation != STARTING_REPUTATION_SCORE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "chaosCampaignReputation", chaosCampaignReputation);
            }

            if (chaosCampaignCriminalRecord != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "chaosCampaignCriminalRecord", chaosCampaignCriminalRecord);
            }

            if (hasGainedVeterancySPA) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "hasGainedVeterancySPA", hasGainedVeterancySPA);
            }

            if (connections != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "connections", connections);
            }

            if (wealth != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "wealth", wealth);
            }

            if (!ExtraIncome.ZERO.equals(extraIncome)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "extraIncome", extraIncome.name());
            }

            if (hasPerformedExtremeExpenditure) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "hasPerformedExtremeExpenditure", true);
            }

            if (fame != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "fame", fame);
            }

            if (unlucky != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "unlucky", unlucky);
            }

            if (bloodmark != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "bloodmark", bloodmark);
            }

            if (!bloodhuntSchedule.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "bloodhuntSchedule");
                for (LocalDate attemptDate : bloodhuntSchedule) {
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "attemptDate", attemptDate);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "bloodhuntSchedule");
            }

            MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "atowAttributes");
            atowAttributes.writeAttributesToXML(pw, indent);
            MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "atowAttributes");

            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "minutesLeft", minutesLeft);

            if (overtimeLeft > 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "overtimeLeft", overtimeLeft);
            }
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "birthday", getDateOfBirth());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "ageForAttributeModifiers", ageForAttributeModifiers);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "deathday", getDateOfDeath());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "recruitment", getRecruitment());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "joinedCampaign", getJoinedCampaign());

            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "lastRankChangeDate", getLastRankChangeDate());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "autoAwardSupportPoints", getAutoAwardSupportPoints());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "retirement", getRetirement());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "loyalty", getBaseLoyalty());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "fatigue", getFatigueDirect());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "permanentFatigue", getPermanentFatigue());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "isRecoveringFromFatigue", getIsRecoveringFromFatigue());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "isOnFatigueLeave", isOnFatigueLeave());
            for (Skill skill : skills.getSkills()) {
                skill.writeToXML(pw, indent);
            }

            if (countOptions(PersonnelOptions.LVL3_ADVANTAGES) > 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent,
                      "advantages",
                      getOptionList(DELIMITER, PersonnelOptions.LVL3_ADVANTAGES));
            }

            if (countOptions(PersonnelOptions.EDGE_ADVANTAGES) > 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent,
                      "edge",
                      getOptionList(DELIMITER, PersonnelOptions.EDGE_ADVANTAGES));
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "edgeAvailable", getCurrentEdge());
            }

            // Enhanced imaging is an implant held in a group of its own rather than with the Manei
            // Domini implants, and writing only that group dropped it: an implanted Clan warrior
            // reloaded without their implant. It is written into the same tag because the reader
            // restores each entry by looking its name up across every group, so both groups come back
            // from one tag and a save written before this still loads.
            String implantList = implantOptionList();
            if (!implantList.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "implants", implantList);
            }

            if (!techUnits.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "techUnitIds");
                for (Unit unit : techUnits) {
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "id", unit.getId());
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "techUnitIds");
            }

            if (!personnelLog.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "personnelLog");
                for (LogEntry entry : personnelLog) {
                    entry.writeToXML(pw, indent);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "personnelLog");
            }

            if (!medicalLog.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "medicalLog");
                for (LogEntry entry : medicalLog) {
                    entry.writeToXML(pw, indent);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "medicalLog");
            }

            if (!patientLog.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "patientLog");
                for (LogEntry entry : patientLog) {
                    entry.writeToXML(pw, indent);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "patientLog");
            }

            if (!scenarioLog.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "scenarioLog");
                for (LogEntry entry : scenarioLog) {
                    entry.writeToXML(pw, indent);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "scenarioLog");
            }

            if (!assignmentLog.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "assignmentLog");
                for (LogEntry entry : assignmentLog) {
                    entry.writeToXML(pw, indent);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "assignmentLog");
            }

            if (!performanceLog.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "performanceLog");
                for (LogEntry entry : performanceLog) {
                    entry.writeToXML(pw, indent);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "performanceLog");
            }

            if (!getAwardController().getAwards().isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "awards");
                for (Award award : getAwardController().getAwards()) {
                    award.writeToXML(pw, indent);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "awards");
            }

            if (!injuries.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "injuries");
                for (Injury injury : injuries) {
                    injury.writeToXml(pw, indent);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "injuries");
            }

            if (!planetaryInoculations.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "planetaryInoculations");
                for (String planetaryInoculation : planetaryInoculations) {
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "planetaryInoculation", planetaryInoculation);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "planetaryInoculations");
            }

            if (!canonDiseaseInoculations.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "canonDiseaseInoculations");
                for (String planetaryInoculation : canonDiseaseInoculations) {
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "canonDiseaseInoculation", planetaryInoculation);
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "canonDiseaseInoculations");
            }

            if (!chassisFamiliarity.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "chassisFamiliarity");
                for (Map.Entry<String, Integer> entry : chassisFamiliarity.entrySet()) {
                    MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "familiarity");
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "chassis", entry.getKey());
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "value", entry.getValue());
                    MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "familiarity");
                }
                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "chassisFamiliarity");
            }

            if (originalUnitWeight != EntityWeightClass.WEIGHT_ULTRA_LIGHT) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "originalUnitWeight", originalUnitWeight);
            }

            if (originalUnitTech != TECH_IS1) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "originalUnitTech", originalUnitTech);
            }
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "originalUnitId", originalUnitId);
            if (acquisitions != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "acquisitions", acquisitions);
            }

            if (eduHighestEducation != EducationLevel.EARLY_CHILDHOOD) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduHighestEducation", eduHighestEducation.name());
            }

            if (eduJourneyTime != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduJourneyTime", eduJourneyTime);
            }

            if (eduDaysOfTravel != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduDaysOfTravel", eduDaysOfTravel);
            }

            if (!eduTagAlongs.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "eduTagAlongs");

                for (UUID tagAlong : eduTagAlongs) {
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "tagAlong", tagAlong.toString());
                }

                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "eduTagAlongs");
            }

            if (eduOriginBaseId != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduOriginBaseId", eduOriginBaseId);
            }

            if (!eduTagAlongs.isEmpty()) {
                MHQXMLUtility.writeSimpleXMLOpenTag(pw, indent++, "eduFailedApplications");

                for (String failedApplication : eduFailedApplications) {
                    MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduFailedApplication", failedApplication);
                }

                MHQXMLUtility.writeSimpleXMLCloseTag(pw, --indent, "eduFailedApplications");
            }

            if (eduAcademyNameInSet != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduAcademyNameInSet", eduAcademyNameInSet);
            }

            if (eduAcademyFaction != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduAcademyFaction", eduAcademyFaction);
            }

            if (eduAcademySet != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduAcademySet", eduAcademySet);
            }

            if (eduAcademyName != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduAcademyName", eduAcademyName);
            }

            if (eduCourseIndex != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduCourseIndex", eduCourseIndex);
            }

            if (eduEducationStage != EducationStage.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduEducationStage", eduEducationStage.toString());
            }

            if (eduEducationTime != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "eduEducationTime", eduEducationTime);
            }

            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "trainingForceEducationTime", trainingForceEducationTime);

            if (aggression != Aggression.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "aggression", aggression.name());
            }

            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "aggressionDescriptionIndex", aggressionDescriptionIndex);

            if (ambition != Ambition.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "ambition", ambition.name());
            }

            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "ambitionDescriptionIndex", ambitionDescriptionIndex);

            if (greed != Greed.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "greed", greed.name());
            }

            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "greedDescriptionIndex", greedDescriptionIndex);

            if (social != Social.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "social", social.name());
            }

            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "socialDescriptionIndex", socialDescriptionIndex);

            if (personalityQuirk != PersonalityQuirk.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "personalityQuirk", personalityQuirk.name());
            }

            MHQXMLUtility.writeSimpleXMLTag(pw, indent,
                  "personalityQuirkDescriptionIndex",
                  personalityQuirkDescriptionIndex);

            if (reasoning != Reasoning.AVERAGE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "reasoning", reasoning.ordinal());
            }

            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "performanceExamScore", performanceExamScore);

            if (!isNullOrBlank(personalityDescription)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "personalityDescription", personalityDescription);
            }

            if (!isNullOrBlank(personalityInterviewNotes)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "personalityInterviewNotes", personalityInterviewNotes);
            }

            if (!isNullOrBlank(storedGivenName)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedGivenName", storedGivenName);
            }

            if (!isNullOrBlank(storedSurname)) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedSurname", storedSurname);
            }

            if (storedLoyalty != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedLoyalty", storedLoyalty);
            }

            if (storedOriginFaction != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedOriginFaction", storedOriginFaction.getShortName());
            }

            if (storedAggression != Aggression.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedAggression", storedAggression.name());
            }

            if (storedAggressionDescriptionIndex != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw,
                      indent,
                      "storedAggressionDescriptionIndex",
                      storedAggressionDescriptionIndex);
            }

            if (storedAmbition != Ambition.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedAmbition", storedAmbition.name());
            }

            if (storedAmbitionDescriptionIndex != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw,
                      indent,
                      "storedAmbitionDescriptionIndex",
                      storedAmbitionDescriptionIndex);
            }

            if (storedGreed != Greed.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedGreed", storedGreed.name());
            }

            if (storedGreedDescriptionIndex != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedGreedDescriptionIndex", storedGreedDescriptionIndex);
            }

            if (storedSocial != Social.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedSocial", storedSocial.name());
            }

            if (storedSocialDescriptionIndex != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw,
                      indent,
                      "storedSocialDescriptionIndex",
                      storedSocialDescriptionIndex);
            }

            if (storedPersonalityQuirk != PersonalityQuirk.NONE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedPersonalityQuirk", storedPersonalityQuirk.name());
            }

            if (storedPersonalityQuirkDescriptionIndex != 0) {
                MHQXMLUtility.writeSimpleXMLTag(pw,
                      indent,
                      "storedPersonalityQuirkDescriptionIndex",
                      storedPersonalityQuirkDescriptionIndex);
            }

            if (storedReasoning != Reasoning.AVERAGE) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "storedReasoning", storedReasoning.name());
            }

            if (sufferingFromClinicalParanoia) {
                MHQXMLUtility.writeSimpleXMLTag(pw,
                      indent,
                      "sufferingFromClinicalParanoia",
                      sufferingFromClinicalParanoia);
            }

            if (darkSecretRevealed) {
                MHQXMLUtility.writeSimpleXMLTag(pw,
                      indent,
                      "darkSecretRevealed",
                      darkSecretRevealed);
            }

            if (burnedConnectionsEndDate != null) {
                MHQXMLUtility.writeSimpleXMLTag(pw,
                      indent,
                      "burnedConnectionsEndDate",
                      burnedConnectionsEndDate);
            }

            // region Flags
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "clanPersonnel", isClanPersonnel());
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "commander", commander);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "secondInCommand", secondInCommand);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "divorceable", divorceable);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "founder", founder);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "immortal", immortal);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "quickTrainIgnore", quickTrainIgnore);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "salvageSupervisor", salvageSupervisor);
            if (leadNegotiator) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "leadNegotiator", true);
            }
            if (chiefMedicalOfficer) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "chiefMedicalOfficer", true);
            }
            if (headTechnician) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "headTechnician", true);
            }
            if (chiefAdministrator) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "chiefAdministrator", true);
            }
            if (departmentHead) {
                MHQXMLUtility.writeSimpleXMLTag(pw, indent, "departmentHead", true);
            }
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "underProtection", underProtection);
            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "neverAssignMaintenanceAutomatically",
                  neverAssignMaintenanceAutomatically);
            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "coverIllicitMedicalExpenses",
                  coverIllicitMedicalExpenses);
            MHQXMLUtility.writeSimpleXMLTag(pw,
                  indent,
                  "blockMaternityLeave",
                  blockMaternityLeave);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "marriageable", marriageable);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "prefersMen", prefersMen);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "prefersWomen", prefersWomen);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "wantsChildren", wantsChildren);
            MHQXMLUtility.writeSimpleXMLTag(pw, indent, "hidePersonality", hidePersonality);
            // endregion Flags

            if (!extraData.isEmpty()) {
                extraData.writeToXml(pw);
            }
        } catch (Exception ex) {
            LOGGER.error(ex, "Failed to write {} to the XML File", getFullName());
            throw ex; // we want to rethrow to ensure that the save fails
        }
        return indent;
    }

    public static Person generateInstanceFromXML(Node wn, Campaign campaign, Version version) {
        Person person = new Person(campaign);
        LocalDate today = campaign.getLocalDate();

        try {
            // Okay, now load Person-specific fields!
            NodeList nl = wn.getChildNodes();

            String advantages = null;
            String edge = null;
            String implants = null;
            boolean hasFatigueLeaveFlag = false;

            for (int x = 0; x < nl.getLength(); x++) {
                Node wn2 = nl.item(x);
                String nodeName = wn2.getNodeName();

                if (nodeName.equalsIgnoreCase("preNominal")) {
                    person.setPreNominalDirect(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("givenName")) {
                    person.setGivenNameDirect(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("surname")) {
                    person.setSurnameDirect(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("postNominal")) {
                    person.setPostNominalDirect(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("maidenName")) {
                    person.setMaidenName(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("callsign")) {
                    person.setCallsignDirect(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("faction")) {
                    person.setOriginFaction(Factions.getInstance().getFaction(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("planetId")) {
                    String systemId = "", planetId = "";
                    try {
                        systemId = wn2.getAttributes().getNamedItem("systemId").getTextContent().trim();
                        planetId = wn2.getTextContent().trim();
                        PlanetarySystem ps = campaign.getSystemById(systemId);
                        Planet p = null;
                        if (ps == null) {
                            ps = campaign.getSystemByName(systemId);
                        }
                        if (ps != null) {
                            p = ps.getPlanetById(planetId);
                        }
                        person.originPlanet = p;
                    } catch (NullPointerException e) {
                        LOGGER.error("Error loading originPlanet for {}, {}", systemId, planetId, e);
                    }
                } else if (nodeName.equalsIgnoreCase("becomingBondsmanEndDate")) {
                    person.becomingBondsmanEndDate = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("phenotype")) {
                    person.phenotype = Phenotype.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("bloodname")) {
                    person.bloodname = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("bloodhouse")) {
                    person.bloodhouse = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("geneticLegacyRole")) {
                    person.geneticLegacyRole = GeneticLegacyRole.parseFromString(wn2.getTextContent());
                } else if (nodeName.equalsIgnoreCase("biography")) {
                    person.biography = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("primaryRole")) {
                    final PersonnelRole primaryRole = PersonnelRole.fromString(wn2.getTextContent().trim());
                    person.setPrimaryRoleDirect(primaryRole);
                } else if (nodeName.equalsIgnoreCase("secondaryRole")) {
                    person.setSecondaryRoleDirect(PersonnelRole.fromString(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("acquisitions")) {
                    person.acquisitions = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("primaryDesignator")) {
                    person.primaryDesignator = ROMDesignation.parseFromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("secondaryDesignator")) {
                    person.secondaryDesignator = ROMDesignation.parseFromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("daysToWaitForHealing")) {
                    person.daysToWaitForHealing = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("vocationalXPTimer")) {
                    person.vocationalXPTimer = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("id")) {
                    person.id = UUID.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("genealogy")) {
                    person.getGenealogy().fillFromXML(wn2.getChildNodes());
                } else if (nodeName.equalsIgnoreCase("dueDate")) {
                    person.dueDate = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("expectedDueDate")) {
                    person.expectedDueDate = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase(Portrait.XML_TAG)) {
                    person.setPortrait(Portrait.parseFromXML(wn2));
                } else if (nodeName.equalsIgnoreCase("xp")) {
                    person.setXPDirect(MathUtility.parseInt(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("totalXPEarnings")) {
                    person.setTotalXPEarnings(MathUtility.parseInt(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("nTasks")) {
                    person.nTasks = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("hits")) {
                    person.hits = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("hitsPrior")) {
                    person.hitsPrior = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("gender")) {
                    person.setGender(Gender.parseFromString(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("bloodGroup")) {
                    person.setBloodGroup(BloodGroup.fromString(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("rankSystem")) {
                    final RankSystem rankSystem = Ranks.getRankSystemFromCode(wn2.getTextContent().trim());

                    if (rankSystem != null) {
                        person.setRankSystemDirect(rankSystem);
                    }
                } else if (nodeName.equalsIgnoreCase("rank")) {
                    person.setRank(MathUtility.parseInt(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("rankLevel")) {
                    person.setRankLevel(MathUtility.parseInt(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("maneiDominiClass")) {
                    person.setManeiDominiClassDirect(ManeiDominiClass.parseFromString(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("maneiDominiRank")) {
                    person.setManeiDominiRankDirect(ManeiDominiRank.parseFromString(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("doctorId")) {
                    if (!wn2.getTextContent().equals("null")) {
                        person.doctorId = UUID.fromString(wn2.getTextContent().trim());
                    }
                } else if (nodeName.equalsIgnoreCase("unitId")) {
                    if (!wn2.getTextContent().equals("null")) {
                        person.unit = new PersonUnitRef(UUID.fromString(wn2.getTextContent().trim()));
                    }
                } else if (nodeName.equalsIgnoreCase("lastAssignedUnitId")) {
                    person.lastAssignedUnitId = UUID.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("lastAssignedCrewSeat")) {
                    person.lastAssignedCrewSeat = CrewSeat.parseFromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("status")) {
                    person.setStatus(PersonnelStatus.fromString(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("prisonerStatus")) {
                    person.prisonerStatus = PrisonerStatus.parseFromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("salary")) {
                    person.salary = Money.fromXmlString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("totalEarnings")) {
                    person.totalEarnings = Money.fromXmlString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("minutesLeft")) {
                    person.minutesLeft = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("overtimeLeft")) {
                    person.overtimeLeft = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("birthday")) {
                    person.birthday = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("ageForAttributeModifiers")) {
                    person.ageForAttributeModifiers = MathUtility.parseInt(wn2.getTextContent().trim(), IGNORE_AGE);
                } else if (nodeName.equalsIgnoreCase("deathday")) {
                    person.dateOfDeath = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("recruitment")) {
                    person.recruitment = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("joinedCampaign")) {
                    person.joinedCampaign = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("lastRankChangeDate")) {
                    person.lastRankChangeDate = MHQXMLUtility.parseDate(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("autoAwardSupportPoints")) {
                    person.setAutoAwardSupportPoints(MathUtility.parseInt(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("retirement")) {
                    person.setRetirement(MHQXMLUtility.parseDate(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("loyalty")) {
                    person.loyalty = MathUtility.parseInt(wn2.getTextContent(), 9);
                } else if (nodeName.equalsIgnoreCase("fatigue")) {
                    person.fatigue = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("permanentFatigue")) {
                    person.permanentFatigue = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("isRecoveringFromFatigue")) {
                    person.isRecoveringFromFatigue = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("isOnFatigueLeave")) {
                    hasFatigueLeaveFlag = true;
                    person.isOnFatigueLeave = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("advantages")) {
                    advantages = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("edge")) {
                    edge = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("implants")) {
                    implants = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("toughness")) {
                    person.toughness = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("armorKitName")) {
                    person.armorKitName = wn2.getTextContent().trim();
                } else if (nodeName.equalsIgnoreCase("intendedArmorKitName")) {
                    person.intendedArmorKitName = wn2.getTextContent().trim();
                } else if (nodeName.equalsIgnoreCase("repairKitName")) {
                    person.repairKitName = wn2.getTextContent().trim();
                } else if (nodeName.equalsIgnoreCase("intendedRepairKitName")) {
                    person.intendedRepairKitName = wn2.getTextContent().trim();
                } else if (nodeName.equalsIgnoreCase("secondaryKitName")) {
                    person.secondaryKitName = wn2.getTextContent().trim();
                } else if (nodeName.equalsIgnoreCase("intendedSecondaryKitName")) {
                    person.intendedSecondaryKitName = wn2.getTextContent().trim();
                } else if (nodeName.equalsIgnoreCase("chaosCampaignReputation")) {
                    person.chaosCampaignReputation = MathUtility.parseInt(wn2.getTextContent().trim(),
                          STARTING_REPUTATION_SCORE);
                } else if (nodeName.equalsIgnoreCase("chaosCampaignCriminalRecord")) {
                    person.chaosCampaignCriminalRecord = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("hasGainedVeterancySPA")) {
                    person.hasGainedVeterancySPA = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("connections")) {
                    person.connections = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("wealth")) {
                    person.wealth = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("extraIncome")) {
                    person.extraIncome = ExtraIncome.extraIncomeParseFromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("hasPerformedExtremeExpenditure")) {
                    person.hasPerformedExtremeExpenditure = Boolean.parseBoolean(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("reputation")) {
                    // <51.01 compatibility handler
                    person.fame = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("fame")) {
                    person.fame = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("unlucky")) {
                    person.unlucky = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("bloodmark")) {
                    person.bloodmark = MathUtility.parseInt(wn2.getTextContent());
                } else if (nodeName.equalsIgnoreCase("bloodhuntSchedule")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("attemptDate")) {
                            LOGGER.error("(techUnitIds) Unknown node type not loaded in bloodhuntSchedule nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }
                        person.addBloodhuntDate(LocalDate.parse(wn3.getTextContent().trim()));
                    }
                } else if (nodeName.equalsIgnoreCase("atowAttributes")) {
                    person.atowAttributes = new Attributes().generateAttributesFromXML(wn2);
                } else if (nodeName.equalsIgnoreCase("pilotHits")) {
                    person.hits = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("skill")) {
                    Skill s = Skill.generateInstanceFromXML(wn2);
                    if ((s != null) && (s.getType() != null)) {
                        person.skills.addSkill(s.getType().getName(), s);
                    }
                } else if (nodeName.equalsIgnoreCase("techUnitIds")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("id")) {
                            LOGGER.error("(techUnitIds) Unknown node type not loaded in techUnitIds nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }
                        person.addTechUnit(new PersonUnitRef(UUID.fromString(wn3.getTextContent().trim())));
                    }
                } else if (nodeName.equalsIgnoreCase("personnelLog")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("logEntry")) {
                            LOGGER.error("(personnelLog) Unknown node type not loaded in personnel logEntry nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }

                        final LogEntry logEntry = LogEntryFactory.getInstance().generateInstanceFromXML(wn3);
                        if (logEntry != null) {
                            LogEntryType logEntryType = logEntry.getType();
                            String logEntryDescription = logEntry.getDesc();
                            if (logEntryType == MEDICAL) {
                                person.addMedicalLogEntry(logEntry);
                            } else {
                                Map<String, LogEntryType> logMap = new HashMap<>();
                                logMap.put("Assigned to", ASSIGNMENT); // <50.07 compatibility
                                logMap.put("Reassigned to", ASSIGNMENT); // <50.07 compatibility
                                logMap.put("Removed from", ASSIGNMENT); // <50.07 compatibility
                                logMap.put("Added to", ASSIGNMENT); // <50.07 compatibility
                                logMap.put("Changed edge to", PERFORMANCE); // <50.07 compatibility
                                logMap.put("Gained", PERFORMANCE); // <50.07 compatibility
                                logMap.put("Improved", PERFORMANCE); // <50.07 compatibility
                                logMap.put("injuries, gaining", PERFORMANCE); // <50.07 compatibility
                                logMap.put("XP from successful medical work", PERFORMANCE); // <50.07 compatibility
                                logMap.put("Successfully treated", PATIENT); // <50.07 compatibility

                                boolean logEntryWasReassigned = false;
                                for (Map.Entry<String, LogEntryType> entry : logMap.entrySet()) {
                                    if (logEntryDescription.contains(entry.getKey())) {
                                        LogEntryType newType = entry.getValue();
                                        logEntry.setType(newType);

                                        switch (newType) {
                                            case ASSIGNMENT -> person.addAssignmentLogEntry(logEntry);
                                            case PERFORMANCE -> person.addPerformanceLogEntry(logEntry);
                                            case PATIENT -> person.addPatientLogEntry(logEntry);
                                        }

                                        logEntryWasReassigned = true;
                                        break;
                                    }
                                }

                                if (!logEntryWasReassigned) {
                                    person.addPersonalLogEntry(logEntry);
                                }
                            }
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("medicalLog")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("logEntry")) {
                            LOGGER.error("(medicalLog) Unknown node type not loaded in personnel logEntry nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }

                        final LogEntry logEntry = LogEntryFactory.getInstance().generateInstanceFromXML(wn3);
                        if (logEntry != null) {
                            person.addMedicalLogEntry(logEntry);
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("patientLog")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("logEntry")) {
                            LOGGER.error("(patientLog) Unknown node type not loaded in personnel logEntry nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }

                        final LogEntry logEntry = LogEntryFactory.getInstance().generateInstanceFromXML(wn3);
                        if (logEntry != null) {
                            person.addPatientLogEntry(logEntry);
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("scenarioLog")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("logEntry")) {
                            LOGGER.error("Unknown node type not loaded in scenario logEntry nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }

                        final LogEntry logEntry = LogEntryFactory.getInstance().generateInstanceFromXML(wn3);
                        if (logEntry != null) {
                            person.addScenarioLogEntry(logEntry);
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("assignmentLog")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("logEntry")) {
                            LOGGER.error("(assignmentLog) Unknown node type not loaded in scenario logEntry nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }

                        final LogEntry logEntry = LogEntryFactory.getInstance().generateInstanceFromXML(wn3);
                        if (logEntry != null) {
                            person.addAssignmentLogEntry(logEntry);
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("performanceLog")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("logEntry")) {
                            LOGGER.error("(performanceLog) Unknown node type not loaded in scenario logEntry nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }

                        final LogEntry logEntry = LogEntryFactory.getInstance().generateInstanceFromXML(wn3);
                        if (logEntry != null) {
                            String logEntryDescription = logEntry.getDesc();

                            if (logEntryDescription.contains("Successfully treated")) {
                                logEntry.setType(PATIENT);
                                person.addPatientLogEntry(logEntry);
                            } else {
                                person.addPerformanceLogEntry(logEntry);
                            }
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("awards")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("award")) {
                            LOGGER.error("Unknown node type not loaded in personnel award log nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }

                        person.getAwardController()
                              .addAwardFromXml(AwardsFactory.getInstance().generateNewFromXML(wn3));
                    }
                } else if (nodeName.equalsIgnoreCase("injuries")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("injury")) {
                            LOGGER.error("Unknown node type not loaded in injury nodes: {}", wn3.getNodeName());
                            continue;
                        }
                        person.injuries.add(Injury.generateInstanceFromXML(wn3));
                    }
                    person.injuries.stream()
                          .filter(inj -> (null == inj.getStart()))
                          .forEach(inj -> inj.setStart(today.minusDays(inj.getOriginalTime() - inj.getTime())));
                } else if (nodeName.equalsIgnoreCase("planetaryInoculations")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("planetaryInoculation")) {
                            LOGGER.error("Unknown node type not loaded in Planetary Inoculations nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }
                        person.planetaryInoculations.add(wn3.getTextContent());
                    }
                } else if (nodeName.equalsIgnoreCase("canonDiseaseInoculations")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        // If it's not an element node, we ignore it.
                        if (wn3.getNodeType() != Node.ELEMENT_NODE) {
                            continue;
                        }

                        if (!wn3.getNodeName().equalsIgnoreCase("canonDiseaseInoculation")) {
                            LOGGER.error("Unknown node type not loaded in Canon Disease Inoculations nodes: {}",
                                  wn3.getNodeName());
                            continue;
                        }
                        person.canonDiseaseInoculations.add(wn3.getTextContent());
                    }
                } else if (nodeName.equalsIgnoreCase("chassisFamiliarity")) {
                    NodeList nl2 = wn2.getChildNodes();
                    for (int y = 0; y < nl2.getLength(); y++) {
                        Node wn3 = nl2.item(y);
                        if ((wn3.getNodeType() != Node.ELEMENT_NODE)
                                  || !wn3.getNodeName().equalsIgnoreCase("familiarity")) {
                            continue;
                        }
                        String chassis = null;
                        int value = 0;
                        NodeList nl3 = wn3.getChildNodes();
                        for (int z = 0; z < nl3.getLength(); z++) {
                            Node wn4 = nl3.item(z);
                            if (wn4.getNodeName().equalsIgnoreCase("chassis")) {
                                chassis = wn4.getTextContent().trim();
                            } else if (wn4.getNodeName().equalsIgnoreCase("value")) {
                                value = MathUtility.parseInt(wn4.getTextContent().trim());
                            }
                        }
                        if ((chassis != null) && !chassis.isBlank() && (value > 0)) {
                            person.chassisFamiliarity.put(chassis, Math.min(value, FAMILIARITY_THREE_HUNDRED));
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("originalUnitWeight")) {
                    person.originalUnitWeight = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("originalUnitTech")) {
                    person.originalUnitTech = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("originalUnitId")) {
                    person.originalUnitId = UUID.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduHighestEducation")) {
                    person.eduHighestEducation = EducationLevel.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduJourneyTime")) {
                    person.eduJourneyTime = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduDaysOfTravel")) {
                    person.eduDaysOfTravel = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduAcademySystem")) {
                    // Legacy tag — academy system is now derived from the location tree.
                    // Stored transiently so mid-journey persons on old saves can still function.
                    person.legacyEduAcademySystem = wn2.getTextContent().trim();
                } else if (nodeName.equalsIgnoreCase("eduTagAlongs")) {
                    if (nodeName.equalsIgnoreCase("eduTagAlongs")) {
                        NodeList uuidNodes = wn2.getChildNodes();

                        for (int j = 0; j < uuidNodes.getLength(); j++) {
                            Node uuidNode = uuidNodes.item(j);

                            if (uuidNode.getNodeName().equalsIgnoreCase("tagAlong")) {
                                String uuidString = uuidNode.getTextContent();

                                UUID uuid = UUID.fromString(uuidString);

                                person.eduTagAlongs.add(uuid);
                            }
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("eduOriginBaseId")) {
                    try {
                        person.eduOriginBaseId = UUID.fromString(wn2.getTextContent().trim());
                    } catch (IllegalArgumentException ex) {
                        // the student will fall back to returning to the main force
                        LOGGER.warn("Invalid eduOriginBaseId '{}' for {}; ignoring", wn2.getTextContent().trim(),
                              person.getFullName());
                    }
                } else if (nodeName.equalsIgnoreCase("eduFailedApplications")) {
                    if (nodeName.equalsIgnoreCase("eduFailedApplications")) {
                        NodeList nodes = wn2.getChildNodes();

                        for (int j = 0; j < nodes.getLength(); j++) {
                            Node node = nodes.item(j);

                            if (node.getNodeName().equalsIgnoreCase("eduFailedApplication")) {
                                person.eduFailedApplications.add(node.getTextContent().trim());
                            }
                        }
                    }
                } else if (nodeName.equalsIgnoreCase("eduAcademyName")) {
                    person.eduAcademyName = String.valueOf(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduAcademySet")) {
                    person.eduAcademySet = String.valueOf(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduAcademyNameInSet")) {
                    String academyNameInSet = wn2.getTextContent().trim();
                    // Compatibility handler
                    if (academyNameInSet != null) {
                        person.eduAcademyNameInSet = switch (academyNameInSet) {
                            case "Boot Camp" -> "Bootcamp"; // <50.10 compatibility handler
                            case "In-House Boot Camp" -> "In-House Bootcamp"; // <50.10 compatibility handler
                            case "Aitutaki Academy" -> "Aitutaki Academy (Officer)"; // <50.10 compatibility handler
                            case "Coventry Military Academy" ->
                                  "Coventry Military Academy [3060]"; // <50.10 compatibility handler
                            case "Coventry Military Academy (Officer)" ->
                                  "Coventry Military Academy (Officer) [3060]"; // <50.10 compatibility handler
                            default -> academyNameInSet;
                        };
                    } else {
                        person.eduAcademyNameInSet = null;
                    }
                } else if (nodeName.equalsIgnoreCase("eduAcademyFaction")) {
                    person.eduAcademyFaction = String.valueOf(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduCourseIndex")) {
                    person.eduCourseIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduEducationStage")) {
                    person.eduEducationStage = EducationStage.parseFromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("eduEducationTime")) {
                    person.eduEducationTime = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("trainingForceEducationTime")) {
                    person.trainingForceEducationTime = MathUtility.parseDouble(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("aggression")) {
                    person.aggression = Aggression.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("aggressionDescriptionIndex")) {
                    person.aggressionDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("ambition")) {
                    person.ambition = Ambition.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("ambitionDescriptionIndex")) {
                    person.ambitionDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("greed")) {
                    person.greed = Greed.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("greedDescriptionIndex")) {
                    person.greedDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("social")) {
                    person.social = Social.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("socialDescriptionIndex")) {
                    person.socialDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("personalityQuirk")) {
                    person.personalityQuirk = PersonalityQuirk.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("personalityQuirkDescriptionIndex")) {
                    person.personalityQuirkDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if ((nodeName.equalsIgnoreCase("reasoning"))) {
                    Reasoning parsedReasoning = Reasoning.fromString(wn2.getTextContent().trim());
                    person.reasoning = parsedReasoning;

                    if (version.isLowerThan(new Version("0.50.10"))) { // <50.10 compatibility handler
                        person.performanceExamScore = parsedReasoning.getExamScore();
                    }
                } else if (nodeName.equalsIgnoreCase("performanceExamScore")) {
                    person.performanceExamScore = MathUtility.parseInt(wn2.getTextContent().trim(), 50);
                } else if (nodeName.equalsIgnoreCase("personalityDescription")) {
                    person.personalityDescription = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("personalityInterviewNotes")) {
                    person.personalityInterviewNotes = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("storedGivenName")) {
                    person.storedGivenName = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("storedSurname")) {
                    person.storedSurname = wn2.getTextContent();
                } else if (nodeName.equalsIgnoreCase("storedLoyalty")) {
                    person.storedLoyalty = MathUtility.parseInt(wn2.getTextContent().trim(), 9);
                } else if (nodeName.equalsIgnoreCase("storedOriginFaction")) {
                    person.storedOriginFaction = Factions.getInstance().getFaction(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedAggression")) {
                    person.storedAggression = Aggression.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedAggressionDescriptionIndex")) {
                    person.storedAggressionDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedAmbition")) {
                    person.storedAmbition = Ambition.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedAmbitionDescriptionIndex")) {
                    person.storedAmbitionDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedGreed")) {
                    person.storedGreed = Greed.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedGreedDescriptionIndex")) {
                    person.storedGreedDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedSocial")) {
                    person.storedSocial = Social.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedSocialDescriptionIndex")) {
                    person.storedSocialDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedPersonalityQuirk")) {
                    person.storedPersonalityQuirk = PersonalityQuirk.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedPersonalityQuirkDescriptionIndex")) {
                    person.storedPersonalityQuirkDescriptionIndex = MathUtility.parseInt(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("storedReasoning")) {
                    person.storedReasoning = Reasoning.fromString(wn2.getTextContent().trim());
                } else if (nodeName.equalsIgnoreCase("sufferingFromClinicalParanoia")) {
                    person.setSufferingFromClinicalParanoia(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("darkSecretRevealed")) {
                    person.setDarkSecretRevealed(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("burnedConnectionsEndDate")) {
                    person.setBurnedConnectionsEndDate(LocalDate.parse(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("clanPersonnel")) {
                    person.setClanPersonnel(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("commander")) {
                    person.setCommander(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("secondInCommand")) {
                    person.setSecondInCommand(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("divorceable")) {
                    person.setDivorceable(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("founder")) {
                    person.setFounder(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("immortal")) {
                    person.setImmortal(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("quickTrainIgnore")) {
                    person.setQuickTrainIgnore(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("salvageSupervisor")) {
                    person.setSalvageSupervisor(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("leadNegotiator")) {
                    person.setLeadNegotiator(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("chiefMedicalOfficer")) {
                    person.setChiefMedicalOfficer(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("headTechnician")) {
                    person.setHeadTechnician(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("chiefAdministrator")) {
                    person.setChiefAdministrator(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("departmentHead")) {
                    person.setDepartmentHead(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("underProtection")) {
                    person.setUnderProtection(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("neverAssignMaintenanceAutomatically")) {
                    person.setNeverAssignMaintenanceAutomatically(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("coverIllicitMedicalExpenses")) {
                    person.setCoverIllicitMedicalExpenses(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("blockMaternityLeave")) {
                    person.setBlockMaternityLeave(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("marriageable")) { // Legacy: <50.10
                    boolean marriageable = Boolean.parseBoolean(wn2.getTextContent().trim());
                    CampaignOptions campaignOptions = campaign.getCampaignOptions();
                    sexualityCompatibilityHandler(marriageable,
                          person,
                          campaignOptions.get(CampaignOption.NO_INTEREST_IN_RELATIONSHIPS_DICE_SIZE),
                          campaignOptions.get(CampaignOption.INTERESTED_IN_SAME_SEX_DICE_SIZE),
                          campaignOptions.get(CampaignOption.INTERESTED_IN_BOTH_SEXES_DICE_SIZE));
                } else if (nodeName.equalsIgnoreCase("prefersMen")) {
                    person.setPrefersMen(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("prefersWomen")) {
                    person.setPrefersWomen(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("tryingToConceive")) { // <51.0 compatibility handler
                    person.setWantsChildren(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("wantsChildren")) {
                    person.setWantsChildren(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("hidePersonality")) {
                    person.setHidePersonality(Boolean.parseBoolean(wn2.getTextContent().trim()));
                } else if (nodeName.equalsIgnoreCase("extraData")) {
                    person.extraData = ExtraData.createFromXml(wn2);
                }
            }

            person.setFullName(); // this sets the name based on the loaded values

            // <0.51.01.16 compatibility handler: older saves didn't record why someone was on leave. They returned
            // from any leave once their fatigue had recovered, so we keep that for anyone already on leave who is
            // still recovering from fatigue.
            if (!hasFatigueLeaveFlag && person.getStatus().isOnLeave() && person.getIsRecoveringFromFatigue()) {
                person.isOnFatigueLeave = true;
            }

            boolean hasLegacyNaturalAptitudeGunnery = false;
            boolean hasLegacyNaturalAptitudePiloting = false;
            if ((advantages != null) && !advantages.isBlank()) {
                StringTokenizer st = new StringTokenizer(advantages, DELIMITER);
                while (st.hasMoreTokens()) {
                    String adv = st.nextToken();
                    String advName = Crew.parseAdvantageName(adv);
                    Object value = Crew.parseAdvantageValue(adv);

                    // <51.01 compatibility handler: the retired Natural Aptitude SPAs are converted below
                    if (LEGACY_NATURAL_APTITUDE_GUNNERY.equals(advName)) {
                        hasLegacyNaturalAptitudeGunnery = true;
                        continue;
                    } else if (LEGACY_NATURAL_APTITUDE_PILOTING.equals(advName)) {
                        hasLegacyNaturalAptitudePiloting = true;
                        continue;
                    } else if (LEGACY_TRANSPORT_NEGOTIATOR.equals(advName)) {
                        person.refundLegacyTransportNegotiator();
                        continue;
                    }

                    try {
                        person.getOptions().getOption(advName).setValue(value);
                    } catch (Exception e) {
                        LOGGER.warn("Error restoring advantage: {}", adv);
                    }
                }
            }
            // Skills have been loaded by now, so the aptitudes have somewhere to go
            person.convertLegacyNaturalAptitudes(hasLegacyNaturalAptitudeGunnery, hasLegacyNaturalAptitudePiloting);

            if ((edge != null) && !edge.isBlank()) {
                List<String> edgeOptionList = getEdgeTriggersList();
                // this prevents an error caused by the Option Group name being included in the
                // list of options for that group
                edgeOptionList.remove(0);

                updateOptions(edge, person, edgeOptionList);
                removeUnusedEdgeTriggers(person, edgeOptionList);
            }

            if ((implants != null) && !implants.isBlank()) {
                StringTokenizer st = new StringTokenizer(implants, DELIMITER);
                while (st.hasMoreTokens()) {
                    String adv = st.nextToken();
                    String advName = Crew.parseAdvantageName(adv);
                    Object value = Crew.parseAdvantageValue(adv);

                    try {
                        person.getOptions().getOption(advName).setValue(value);
                    } catch (Exception e) {
                        LOGGER.error("Error restoring implants: {}", adv);
                    }
                }
            }

            // Fixing Prisoner Ranks - 0.47.X Fix
            if (person.getRankNumeric() < 0) {
                person.setRank(0);
            }

            if (person.getJoinedCampaign() == null) {
                person.setJoinedCampaign(today);
            }

            // Self-correcting Education course index
            selfCorrectEducationCourseIndexes(campaign, person);
        } catch (Exception e) {
            LOGGER.error(e, "Failed to read person {} from file", person.getFullName());
            person = null;
        }

        if (person != null) {
            // < 0.51.00 compatibility handler
            if (!campaign.getVersion().isHigherThan(new Version("0.51.0"))) {
                CampaignOptions campaignOptions = campaign.getCampaignOptions();
                int healingPeriod = campaignOptions.get(CampaignOption.NATURAL_HEALING_WAITING_PERIOD);
                boolean isUseAdvancedMedical = campaignOptions.isUseAdvancedMedical();

                if (isUseAdvancedMedical) {
                    person.clearDoctorAssignmentForCharacterWithOnlyPermanentInjuries(isUseAdvancedMedical,
                          healingPeriod);
                }
            }
        }

        return person;
    }

    /**
     * In 0.51.0 we introduced a change that removed characters who only have permanent injuries from the assignments.
     * This method exists to avoid 'ghost patients', patients that take up doctor patient assignments but aren't visible
     * in the Infirmary UI.
     *
     * @param isUseAdvancedMedical        whether Advanced Medical (or Alternate Advanced Medical) are enabled. Used to
     *                                    facilitate an early exit to avoid unassigning doctors in campaigns that only
     *                                    use TW-scale 'Hits'.
     * @param naturalHealingWaitingPeriod the waiting period (in days) between healing checks
     *
     * @author Illiani
     * @since 0.51.0
     */
    public void clearDoctorAssignmentForCharacterWithOnlyPermanentInjuries(boolean isUseAdvancedMedical,
          int naturalHealingWaitingPeriod) {
        if (!isUseAdvancedMedical) {
            return;
        }

        List<Injury> nonPermanentInjuries = getNonPermanentInjuries();
        if (nonPermanentInjuries.isEmpty()) {
            setDoctorId(null, naturalHealingWaitingPeriod);
        }
    }

    /**
     * Ensures that a person's education course index is valid for their assigned academy and corrects it if necessary.
     *
     * <p>This method retrieves the {@link Academy} associated with the person's stored academy identifier. If the
     * academy exists, the person's current course index is compared against the academy's valid range. If the value
     * falls outside that range, it is clamped to the nearest valid index. The corrected value is written back to the
     * {@link Person}, and a report entry is added to the {@link Campaign} describing the adjustment.</p>
     *
     * <p>If the academy reference is {@code null}, no correction is performed. Such issues are expected to be caught
     * later during campaign loading. It's important to note that a {@code null} is not necessarily indicative of a
     * problem. A character not enrolled in any academy will have a {@code null} {@link Academy}.</p>
     *
     * @param campaign the campaign used to record correction reports
     * @param person   the person whose education course index should be validated and corrected
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void selfCorrectEducationCourseIndexes(Campaign campaign, Person person) {
        Academy academy = getAcademy(person.getEduAcademySet(), person.getEduAcademyNameInSet());

        // If academy is null due to an actual issue this will be picked up later in the campaign loading process.
        if (academy != null) {
            int currentCourseIndex = person.eduCourseIndex;
            int adjustedCourseIndex = academy.getAdjustedCourseIndex(currentCourseIndex);
            if (currentCourseIndex != adjustedCourseIndex) {
                person.setEduCourseIndex(adjustedCourseIndex);
                campaign.addReport(PERSONNEL, getFormattedTextAt(RESOURCE_BUNDLE, "Person.education.transfer",
                      spanOpeningWithCustomColor(getWarningColor()), CLOSING_SPAN_TAG,
                      person.getHyperlinkedFullTitle(), academy.getQualifications().get(adjustedCourseIndex)));
            }
        }
    }

    /**
     * Updates skills and role for personnel with deprecated vehicle professions.
     *
     * <p>This method is used during XML loading to migrate legacy vehicle roles to the new vehicle crew system.</p>
     *
     * <p>It...</p>
     * <ul>
     *   <li>Determines the appropriate new vehicle crew role based on the old role</li>
     *   <li>Adds missing driving and gunnery skills at appropriate levels</li>
     *   <li>Updates the person's role (primary or secondary) to the new profession</li>
     * </ul>
     *
     * <p>For {@link PersonnelRole#VEHICLE_GUNNER}, {@link PersonnelRole#COMBAT_TECHNICIAN} or
     * {@link PersonnelRole#VEHICLE_CREW}, the new role is determined by examining the person's currently assigned
     * entity. If no entity is assigned, defaults to ground vehicle crew.</p>
     *
     * <p>Skills are added at level 3 if the complementary skill is missing, otherwise they are added at the same
     * level as the existing complementary skill.</p>
     *
     * @param today     the current date
     * @param person    the person whose skills and role should be updated
     * @param role      the deprecated role to migrate from
     * @param isPrimary whether this is the person's primary role (true) or secondary role (false)
     *
     * @return {@code true} if skills or profession was updated, {@code false} if no update was needed
     *
     * @author Illiani
     * @since 0.50.10
     */
    public static boolean updateSkillsForVehicleProfessions(LocalDate today, Person person, PersonnelRole role,
          boolean isPrimary) {
        PersonnelRole newProfession = null;
        String drivingSkillType = null;
        String gunnerySkillType = S_GUN_VEE;

        switch (role) {
            case VTOL_PILOT -> {
                newProfession = PersonnelRole.VEHICLE_CREW_VTOL;
                drivingSkillType = S_PILOT_VTOL;
            }
            case NAVAL_VEHICLE_DRIVER -> {
                newProfession = PersonnelRole.VEHICLE_CREW_NAVAL;
                drivingSkillType = S_PILOT_NVEE;
            }
            case GROUND_VEHICLE_DRIVER -> {
                newProfession = PersonnelRole.VEHICLE_CREW_GROUND;
                drivingSkillType = S_PILOT_GVEE;
            }
            case VEHICLE_GUNNER, VEHICLE_CREW, COMBAT_TECHNICIAN -> {
                // Vehicle gunners need special handling to guesstimate what they should be. We base this on the unit
                // they are currently assigned to.
                Entity assignedEntity = person.getEntityFromUnit();
                if (assignedEntity != null) {
                    if (assignedEntity instanceof VTOL) {
                        newProfession = PersonnelRole.VEHICLE_CREW_VTOL;
                        drivingSkillType = S_PILOT_VTOL;
                    } else if (assignedEntity.getMovementMode().isMarine()) {
                        newProfession = PersonnelRole.VEHICLE_CREW_NAVAL;
                        drivingSkillType = S_PILOT_NVEE;
                    } else {
                        newProfession = PersonnelRole.VEHICLE_CREW_GROUND;
                        drivingSkillType = S_PILOT_GVEE;
                    }
                }

                // Fallback
                if (newProfession == null) {
                    newProfession = PersonnelRole.VEHICLE_CREW_GROUND;
                    drivingSkillType = S_PILOT_GVEE;
                }
            }
            default -> { // Not a vehicle profession
                return false;
            }
        }

        Skill drivingSkill = person.getSkill(drivingSkillType);
        Skill gunnerySkill = person.getSkill(gunnerySkillType);

        int drivingTargetLevel = gunnerySkill == null ? 1 : gunnerySkill.getLevel();
        int gunneryTargetLevel = drivingSkill == null ? 1 : drivingSkill.getLevel();

        if (gunnerySkill == null) {
            person.addSkill(gunnerySkillType, gunneryTargetLevel, 0);
        }

        if (drivingSkill == null) {
            person.addSkill(drivingSkillType, drivingTargetLevel, 0);
        }

        if (isPrimary) {
            person.setPrimaryRole(today, newProfession);
        } else {
            person.setSecondaryRole(newProfession);
        }

        return true;
    }

    /**
     * Configures a person's sexual orientation preferences based on their marriageability status and weighted random
     * probabilities.
     *
     * <p>For non-marriageable characters, all romantic preferences are disabled. For marriageable characters,
     * orientation is determined through sequential probability checks using the provided dice sizes, which represent
     * the denominators for calculating the chance of each orientation (e.g., a die size of 100 means a 1% chance).</p>
     *
     * <p>The orientation determination follows this priority order:</p>
     * <ol>
     *     <li>Aromantic/asexual (no interest in relationships)</li>
     *     <li>Homosexual (interested in the same sex)</li>
     *     <li>Bisexual/pansexual (interested in both sexes)</li>
     *     <li>Heterosexual (default if no other orientation is rolled)</li>
     * </ol>
     *
     * <p>Default percentile chances of each sexuality are viewable in
     * {@link DefaultPersonnelGenerator#determineOrientation(Person, int, int, int)}</p>
     *
     * @param marriageable                      {@code true} if the person is eligible for romantic relationships;
     *                                          {@code false} otherwise
     * @param person                            the {@link Person} whose orientation preferences are being configured
     * @param noInterestInRelationshipsDiceSize dice size for aromantic/asexual orientation (checked first)
     * @param interestedInSameSexDiceSize       dice size for homosexual orientation (checked second)
     * @param interestedInBothSexesDiceSize     dice size for bisexual/pansexual orientation (checked third)
     *
     * @author Illiani
     * @since 0.50.10
     */
    private static void sexualityCompatibilityHandler(boolean marriageable, Person person,
          int noInterestInRelationshipsDiceSize,
          int interestedInSameSexDiceSize, int interestedInBothSexesDiceSize) {
        if (!marriageable) {
            person.setPrefersMen(false);
            person.setPrefersWomen(false);
        } else {
            DefaultPersonnelGenerator.determineOrientation(person, noInterestInRelationshipsDiceSize,
                  interestedInSameSexDiceSize, interestedInBothSexesDiceSize);
        }
    }
    // endregion File I/O

    public void setSalary(final Money salary) {
        this.salary = salary;
    }

    /** Use {@link #getSalary(CampaignOptions, boolean, LocalDate)} instead */
    @Deprecated(since = "0.51.01")
    public Money getSalary(final Campaign campaign) {
        return getSalary(campaign.getCampaignOptions(),
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate());
    }

    /**
     * Calculates and returns the salary for this person based on campaign rules and status.
     *
     * <p>The method applies the following logic:</p>
     * <ul>
     *     <li>If the person is not free (e.g., a prisoner), returns a zero salary.</li>
     *     <li>If a positive or zero custom salary has been set, it is used directly.</li>
     *     <li>If the salary is negative, the standard salary is calculated based on campaign options and the
     *     person's roles, skills, and attributes:</li>
     *     <li>Base salaries are taken from the campaign options, according to primary and secondary roles.</li>
     *     <li>If the person is specialized infantry with applicable unit and specialization, a multiplier is
     *     applied to the primary base salary.</li>
     *     <li>An experience-level multiplier is applied to both primary and secondary salaries based on the
     *     person's skills.</li>
     *     <li>Additional multipliers for specializations (e.g., anti-mek skill) may also apply.</li>
     *     <li>Secondary role salaries are halved and only applied if not disabled via campaign options.</li>
     *     <li>The base salaries for primary and secondary roles are summed.</li>
     *     <li>If the person's rank provides a pay multiplier, the calculated total is multiplied accordingly.</li>
     * </ul>
     *
     * <p>The method does not currently account for era modifiers or crew type (e.g., DropShip, JumpShip, WarShip).</p>
     *
     * @param campaignOptions The current {@link CampaignOptions} used to determine relevant options and settings.
     * @param isClanCampaign  {@code true} if the campaign belongs to a Clan faction
     * @param today           The current in-game date
     *
     * @return A {@link Money} object representing the person's salary according to current campaign rules and their
     *       status.
     */
    public Money getSalary(final CampaignOptions campaignOptions, final boolean isClanCampaign, final LocalDate today) {
        if (!getPrisonerStatus().isFree()) {
            return Money.zero();
        }

        if (!isEmployed()) {
            return Money.zero();
        }

        if (salary.isPositiveOrZero()) {
            return salary;
        }

        // If the salary is negative, then use the standard amounts
        Money primaryBase = campaignOptions.get(CampaignOption.ROLE_BASE_SALARIES)[getPrimaryRole().ordinal()];

        // SpecInf is a special case, this needs to be applied first to bring base
        // salary up to RAW.
        if (getPrimaryRole().isSoldierOrBattleArmour()) {
            if ((getUnit() != null) &&
                      getUnit().isConventionalInfantry() &&
                      ((ConvInfantry) getUnit().getEntity()).hasSpecialization()) {
                primaryBase = primaryBase.multipliedBy(campaignOptions
                                                             .get(CampaignOption.SALARY_SPECIALIST_INFANTRY_MULTIPLIER));
            }
        }

        // Experience multiplier
        primaryBase = primaryBase.multipliedBy(campaignOptions
                                                     .get(CampaignOption.SALARY_XP_MULTIPLIERS)
                                                     .get(getSkillLevel(campaignOptions, isClanCampaign, today, false,
                                                           true)));

        // Specialization multiplier
        if (getPrimaryRole().isSoldierOrBattleArmour()) {
            if (hasSkill(S_ANTI_MEK)) {
                primaryBase = primaryBase.multipliedBy(campaignOptions.get(CampaignOption.SALARY_ANTI_MEK_MULTIPLIER));
            }
        }

        // CamOps doesn't cover secondary roles, so we just half the base salary of the
        // secondary role.
        Money secondaryBase = Money.zero();

        if (!campaignOptions.get(CampaignOption.DISABLE_SECONDARY_ROLE_SALARY)) {
            secondaryBase = campaignOptions.get(CampaignOption.ROLE_BASE_SALARIES)[getSecondaryRole().ordinal()].dividedBy(
                  2);

            // SpecInf is a special case, this needs to be applied first to bring base
            // salary up to RAW.
            if (getSecondaryRole().isSoldierOrBattleArmour()) {
                if (hasSkill(S_ANTI_MEK)) {
                    secondaryBase = secondaryBase.multipliedBy(campaignOptions
                                                                     .get(CampaignOption.SALARY_ANTI_MEK_MULTIPLIER));
                }
            }

            // Experience modifier
            secondaryBase = secondaryBase.multipliedBy(campaignOptions
                                                             .get(CampaignOption.SALARY_XP_MULTIPLIERS)
                                                             .get(getSkillLevel(campaignOptions,
                                                                   isClanCampaign,
                                                                   today,
                                                                   true,
                                                                   true)));

            // Specialization
            if (getSecondaryRole().isSoldierOrBattleArmour()) {
                if (hasSkill(S_ANTI_MEK)) {
                    secondaryBase = secondaryBase.multipliedBy(campaignOptions.get(CampaignOption.SALARY_ANTI_MEK_MULTIPLIER));
                }
            }
        }

        // TODO: distinguish DropShip, JumpShip, and WarShip crew
        // TODO: Add era mod to salary calc..
        if (getRank().getPayMultiplier() > 0) {
            return primaryBase.plus(secondaryBase).multipliedBy(getRank().getPayMultiplier());
        } else {
            return primaryBase.plus(secondaryBase);
        }
    }

    /**
     * Retrieves a list of edge triggers from PilotOptions.
     *
     * @return a List of edge triggers. If no edge triggers are found, an empty List is returned.
     */
    private static List<String> getEdgeTriggersList() {
        Enumeration<IOptionGroup> groups = new PilotOptions().getGroups();

        while (groups.hasMoreElements()) {
            IOptionGroup group = groups.nextElement();

            if (group.getKey().equals(PilotOptions.EDGE_ADVANTAGES)) {
                return Collections.list(group.getOptionNames());
            }
        }

        return new ArrayList<>();
    }

    /**
     * Updates the status of Edge Triggers based on those stored in edgeTriggers
     *
     * @param edgeTriggers   the string containing edge triggers delimited by "::"
     * @param retVal         the person to update
     * @param edgeOptionList the list of edge triggers to remove
     */
    private static void updateOptions(String edgeTriggers, Person retVal, List<String> edgeOptionList) {
        StringTokenizer st = new StringTokenizer(edgeTriggers, DELIMITER);

        while (st.hasMoreTokens()) {
            String trigger = st.nextToken();
            String savedTriggerName = Crew.parseAdvantageName(trigger);
            Object value = Crew.parseAdvantageValue(trigger);

            for (String triggerName : resolveEdgeTriggerNames(savedTriggerName)) {
                try {
                    retVal.getOptions().getOption(triggerName).setValue(value);
                    edgeOptionList.remove(triggerName);
                } catch (Exception exception) {
                    LOGGER.error("Error restoring edge trigger: {}", trigger);
                }
            }
        }
    }

    /**
     * Maps an edge trigger name as it was saved to the option names it sets today.
     *
     * <p>The single "admin acquisition failed" trigger was split into three by how badly the roll missed. A save that
     * still carries the old name applies its value to all three, which is what the old single switch did.</p>
     *
     * @param savedTriggerName the trigger name read from the save
     *
     * @return the current option names the saved value applies to
     */
    static List<String> resolveEdgeTriggerNames(String savedTriggerName) {
        if (PersonnelOptions.EDGE_ADMIN_ACQUIRE_FAIL_LEGACY.equals(savedTriggerName)) {
            return List.of(PersonnelOptions.EDGE_ADMIN_ACQUIRE_FAIL_OTHER,
                  PersonnelOptions.EDGE_ADMIN_ACQUIRE_FAIL_EIGHT,
                  PersonnelOptions.EDGE_ADMIN_ACQUIRE_FAIL_ELEVEN);
        }
        return List.of(savedTriggerName);
    }

    /**
     * Explicitly disables unused Edge triggers
     *
     * @param retVal         the person for whom the triggers are disabled
     * @param edgeOptionList the list of edge triggers to be processed
     */
    private static void removeUnusedEdgeTriggers(Person retVal, List<String> edgeOptionList) {
        for (String edgeTrigger : edgeOptionList) {
            String advName = Crew.parseAdvantageName(edgeTrigger);

            try {
                retVal.getOptions().getOption(advName).setValue(false);
            } catch (Exception e) {
                LOGGER.error("Error disabling edge trigger: {}", edgeTrigger);
            }
        }
    }

    /**
     * @return the person's total earnings
     */
    public Money getTotalEarnings() {
        return totalEarnings;
    }

    /**
     * This is used to pay a person. Preventing negative payments is intentional to ensure we don't accidentally change
     * someone when trying to give them money. To charge a person, implement a new method. (And then add a @see here)
     *
     * @param money the amount of money to add to their total earnings
     */
    public void payPerson(final Money money) {
        if (money.isPositiveOrZero()) {
            totalEarnings = getTotalEarnings().plus((money));
        }
    }

    /**
     * This is used to pay a person their share value based on the value of a single share
     *
     * @param campaign     the campaign the person is a part of
     * @param money        the value of a single share
     * @param sharesForAll whether all personnel have shares
     */
    public void payPersonShares(final Campaign campaign, final Money money, final boolean sharesForAll) {
        final int shares = getNumShares(campaign, sharesForAll);
        if (shares > 0) {
            payPerson(money.multipliedBy(shares));
        }
    }

    // region Ranks
    public RankSystem getRankSystem() {
        return rankSystem;
    }

    public void setRankSystem(final RankValidator rankValidator, final RankSystem rankSystem) {
        setRankSystemDirect(rankSystem);
        rankValidator.checkPersonRank(this);
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    private void setRankSystemDirect(final RankSystem rankSystem) {
        this.rankSystem = rankSystem;
    }

    public Rank getRank() {
        return getRankSystem().getRank(getRankNumeric());
    }

    /**
     * Retrieves the index of the character's rank
     *
     * @return the numeric value of the rank as an {@link Integer}
     */
    public int getRankNumeric() {
        return rank;
    }

    public void setRank(final int rank) {
        this.rank = rank;
    }

    /**
     * Retrieves the character's rank <b>sublevel</b>. Predominantly used in ComStar rank styles.
     *
     * <p><b>Important:</b> You almost always want to use {@link #getRankNumeric()} instead.</p>
     *
     * @return the rank level as an integer
     */
    public int getRankLevel() {
        return rankLevel;
    }

    public void setRankLevel(final int rankLevel) {
        this.rankLevel = rankLevel;
    }

    public void changeRank(final Campaign campaign, final int rankNumeric, final int rankLevel, final boolean report) {
        final int oldRankNumeric = getRankNumeric();
        final int oldRankLevel = getRankLevel();
        setRank(rankNumeric);
        setRankLevel(rankLevel);

        if (getPrisonerStatus().isFree() && !getPrimaryRole().isDependent()) {
            setLastRankChangeDate(campaign.getLocalDate());
        } else {
            setLastRankChangeDate(null);
        }

        campaign.getPlayerForce().getHumanResources().assignRandomPortraitOnRankChange(campaign, this);
        campaign.getPlayerForce().getHumanResources().personUpdated(campaign, this);

        if (report) {
            if ((rankNumeric > oldRankNumeric) || ((rankNumeric == oldRankNumeric) && (rankLevel > oldRankLevel))) {
                ServiceLogger.promotedTo(this, campaign.getLocalDate());
            } else if ((rankNumeric < oldRankNumeric) || (rankLevel < oldRankLevel)) {
                ServiceLogger.demotedTo(this, campaign.getLocalDate());
            }
        }
    }

    public String getRankName() {
        final Profession profession = Profession.getProfessionFromPersonnelRole(getPrimaryRole());
        String rankName = getRank().getName(profession.getProfession(getRankSystem(), getRank()));

        // Manei Domini Additions
        if (getRankSystem().isUseManeiDomini()) {
            if (!getManeiDominiClass().isNone()) {
                rankName = getManeiDominiClass() + " " + rankName;
            }

            if (!getManeiDominiRank().isNone()) {
                rankName += " " + getManeiDominiRank();
            }
        }

        if (getRankSystem().isUseROMDesignation()) {
            rankName += ROMDesignation.getComStarBranchDesignation(this);
        }

        // Rank Level Modifications
        if (getRankLevel() > 0) {
            rankName += Utilities.getRomanNumeralsFromArabicNumber(rankLevel, true);
        }

        // Prisoner Status Modifications
        rankName = rankName.equalsIgnoreCase("None") ?
                         getPrisonerStatus().getTitleExtension() :
                         getPrisonerStatus().getTitleExtension() + ' ' + rankName;

        // We have our name, return it
        return rankName.trim();
    }

    public ManeiDominiClass getManeiDominiClass() {
        return maneiDominiClass;
    }

    public void setManeiDominiClass(final ManeiDominiClass maneiDominiClass) {
        setManeiDominiClassDirect(maneiDominiClass);
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    private void setManeiDominiClassDirect(final ManeiDominiClass maneiDominiClass) {
        this.maneiDominiClass = maneiDominiClass;
    }

    public ManeiDominiRank getManeiDominiRank() {
        return maneiDominiRank;
    }

    public void setManeiDominiRank(final ManeiDominiRank maneiDominiRank) {
        setManeiDominiRankDirect(maneiDominiRank);
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    private void setManeiDominiRankDirect(final ManeiDominiRank maneiDominiRank) {
        this.maneiDominiRank = maneiDominiRank;
    }

    /**
     * Determines whether this person outranks another, taking into account the seniority rank for ComStar and WoB
     * ranks.
     *
     * @param other The <code>Person</code> to compare ranks with
     *
     * @return true if <code>other</code> has a lower rank, or if <code>other</code> is null.
     */
    public boolean outRanks(final @Nullable Person other) {
        if (other == null) {
            return true;
        } else if (getRankNumeric() == other.getRankNumeric()) {
            return getRankLevel() > other.getRankLevel();
        } else {
            return getRankNumeric() > other.getRankNumeric();
        }
    }

    /**
     * @deprecated Use {@link #outRanksUsingSkillTiebreaker(CampaignOptions, boolean, LocalDate, Person)} instead.
     */
    @Deprecated(since = "0.51.00")
    public boolean outRanksUsingSkillTiebreaker(Campaign campaign, @Nullable Person otherPerson) {
        return outRanksUsingSkillTiebreaker(
              campaign.getCampaignOptions(),
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate(),
              otherPerson);
    }

    /**
     * Checks if the current person outranks another person using a skill tiebreaker. If the other person is null, it is
     * considered that the current person outranks them. If both persons have the same rank numeric value, the rank
     * level is compared. If both persons have the same rank numeric value and rank level, the experience levels are
     * compared.
     *
     * @param campaignOptions the campaign options used to calculate experience levels
     * @param isClanCampaign  whether the campaign is a Clan campaign
     * @param today           the current in-game date, used for aging effects
     * @param otherPerson     the other person to compare ranks with
     *
     * @return true if the current person outranks the other person, false otherwise
     */
    public boolean outRanksUsingSkillTiebreaker(final CampaignOptions campaignOptions, final boolean isClanCampaign,
          final LocalDate today, @Nullable Person otherPerson) {
        if (otherPerson == null) {
            return true;
        } else if (getRankNumeric() == otherPerson.getRankNumeric()) {
            if (getRankLevel() > otherPerson.getRankLevel()) {
                return true;
            } else if (getRankLevel() < otherPerson.getRankLevel()) {
                return false;
            } else {
                if (getExperienceLevel(campaignOptions, isClanCampaign, today, false, true) ==
                          otherPerson.getExperienceLevel(campaignOptions, isClanCampaign, today, false, true)) {
                    return getExperienceLevel(campaignOptions, isClanCampaign, today, true, true) >
                                 otherPerson.getExperienceLevel(campaignOptions, isClanCampaign, today, true, true);
                } else {
                    return getExperienceLevel(campaignOptions, isClanCampaign, today, false, true) >
                                 otherPerson.getExperienceLevel(campaignOptions, isClanCampaign, today, false, true);
                }
            }
        } else {
            return getRankNumeric() > otherPerson.getRankNumeric();
        }
    }
    // endregion Ranks

    @Override
    public String toString() {
        return getFullName();
    }

    /**
     * Two people are determined to be equal if they have the same id
     *
     * @param object The object to check if it is equal to the person or not
     *
     * @return True if they have the same id, otherwise false
     */
    @Override
    public boolean equals(final @Nullable Object object) {
        if (this == object) {
            return true;
        } else if (!(object instanceof Person)) {
            return false;
        } else {
            return getId().equals(((Person) object).getId());
        }
    }

    @Override
    public int hashCode() {
        return getId().hashCode();
    }

    /**
     * Returns the {@link SkillLevel} for this person's primary or secondary role, including injury effects.
     *
     * <p>Convenience overload of {@link #getSkillLevel(Campaign, boolean, boolean)} with
     * {@code excludeInjuryEffects = false}.</p>
     *
     * @param campaign  the campaign context
     * @param secondary {@code true} to evaluate the secondary role; {@code false} for the primary role
     *
     * @return the {@link SkillLevel} corresponding to this person's experience in the given role
     */
    public SkillLevel getSkillLevel(final Campaign campaign, final boolean secondary) {
        return getSkillLevel(campaign, secondary, false);
    }

    /**
     * Returns the {@link SkillLevel} for this person's primary or secondary role.
     *
     * <p>Delegates to {@link #getSkillLevel(CampaignOptions, boolean, LocalDate, boolean, boolean)} after unpacking
     * the required values from the {@link Campaign}.</p>
     *
     * @param campaign             the campaign context
     * @param secondary            {@code true} to evaluate the secondary role; {@code false} for the primary role
     * @param excludeInjuryEffects {@code true} to exclude injury modifiers from the calculation
     *
     * @return the {@link SkillLevel} corresponding to this person's experience in the given role
     */
    public SkillLevel getSkillLevel(final Campaign campaign, final boolean secondary,
          final boolean excludeInjuryEffects) {
        return getSkillLevel(campaign.getCampaignOptions(),
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate(),
              secondary,
              excludeInjuryEffects);
    }

    /**
     * Returns the {@link SkillLevel} for this person's primary or secondary role without a full {@link Campaign}
     * reference.
     *
     * <p>Equivalent to {@link #getSkillLevel(Campaign, boolean, boolean)} but accepts explicit options and date
     * parameters, useful when a {@link Campaign} instance is not available.</p>
     *
     * @param campaignOptions      the campaign options controlling skill calculations
     * @param isClanCampaign       {@code true} if the campaign uses Clan rules
     * @param today                the current in-game date, used for aging and other time-sensitive modifiers
     * @param secondary            {@code true} to evaluate the secondary role; {@code false} for the primary role
     * @param excludeInjuryEffects {@code true} to exclude injury modifiers from the calculation
     *
     * @return the {@link SkillLevel} corresponding to this person's experience in the given role
     */
    public SkillLevel getSkillLevel(final CampaignOptions campaignOptions, final boolean isClanCampaign,
          final LocalDate today, final boolean secondary, final boolean excludeInjuryEffects) {
        return Skills.SKILL_LEVELS[getExperienceLevel(campaignOptions,
              isClanCampaign,
              today,
              secondary,
              excludeInjuryEffects) + 1];
    }

    /**
     * Determines the experience level of a person in their current profession.
     *
     * <p>The calculation varies depending on the person's role and campaign options:</p>
     * <ul>
     *     <li>
     *         <b>MekWarriors and Vehicle Crews:</b> If artillery usage is enabled in the campaign, the better of their
     *         gunnery skill and Artillery is used in place of their gunnery skill. Otherwise, uses the profession's
     *         associated skills and campaign averaging option.
     *     </li>
     *     <li>
     *         <b>Vehicle Crew:</b> Returns the highest experience level among a specific set of technical and support skills.
     *     </li>
     *     <li>
     *         <b>Administrators:</b> Averages the Administrator skill and (optionally) Negotiation skills,
     *         depending on campaign options. If all selected skills are untrained, returns {@link SkillType#EXP_NONE}.
     *         Otherwise, returns the average, floored at 0.
     *     </li>
     *     <li>
     *         <b>All other roles:</b> Calculates the experience level using their associated skills and campaign averaging option.
     *     </li>
     * </ul>
     *
     * @param campaignOptions      the campaign options providing configuration
     * @param isClanCampaign       whether this is a Clan campaign
     * @param today                the current in-game date
     * @param secondary            if {@code true}, evaluates the person's secondary role; if {@code false}, evaluates
     *                             the primary role
     * @param excludeInjuryEffects if {@code true} injury effect modifiers will be excluded from calculations
     *
     * @return the calculated experience level for the relevant role, or {@link SkillType#EXP_NONE} if not qualified
     */
    public int getExperienceLevel(final CampaignOptions campaignOptions, final boolean isClanCampaign,
          final LocalDate today, final boolean secondary, boolean excludeInjuryEffects) {
        final boolean isAlternativeQualityAveraging = campaignOptions.get(CampaignOption.ALTERNATIVE_QUALITY_AVERAGING);
        final boolean isUseAgingEffects = campaignOptions.get(CampaignOption.USE_AGE_EFFECTS);

        final SkillModifierData skillModifierData = getSkillModifierData(isUseAgingEffects,
              isClanCampaign,
              today,
              excludeInjuryEffects);

        // Optional skills such as Admin for Techs are not counted towards the character's experience level, except
        // in the special case of Vehicle Gunners. So we only want to fetch the base professions.
        List<String> associatedSkillNames = getProfessionSkills(campaignOptions, secondary);


        return calculateExperienceLevelForProfession(associatedSkillNames, isAlternativeQualityAveraging,
              skillModifierData);
    }

    /**
     * Calculates the experience level for a profession based on the specified skill names and quality averaging
     * method.
     *
     * <p>If the provided list of skill names is empty, this method returns {@link SkillType#EXP_REGULAR} by default.
     * If any skill is missing or its type cannot be determined, {@link SkillType#EXP_NONE} is returned.</p>
     *
     * <ul>
     *     <li>
     *         <b>Standard Averaging:</b> If {@code isAlternativeQualityAveraging} is {@code false}, each provided
     *         skill is converted to an experience level using its own skill type's thresholds, and the experience
     *         level is the average of those, rounded down.
     *     </li>
     *     <li>
     *         <b>Alternative Quality Averaging:</b> If {@code isAlternativeQualityAveraging} is {@code true}, the
     *         method checks if all experience levels for the listed skills are equal. If they are, that shared
     *         experience level is returned. Otherwise, standard averaging is used as described above.
     *     </li>
     * </ul>
     *
     * @param skillNames                    list of skill names relevant to the profession
     * @param isAlternativeQualityAveraging if {@code true}, uses the alternative averaging method; if {@code false},
     *                                      uses standard averaging
     *
     * @return the determined experience level, or {@link SkillType#EXP_NONE} if an error occurs or prerequisite skills
     *       are missing
     *
     * @author Illiani
     * @since 0.50.06
     */
    private int calculateExperienceLevelForProfession(List<String> skillNames, boolean isAlternativeQualityAveraging,
          SkillModifierData skillModifierData) {
        if (skillNames.isEmpty()) {
            // If we're not tracking skills for this profession, it always counts as REGULAR
            return EXP_REGULAR;
        }
        int totalExperienceLevel = 0;
        boolean areAllEqual = true;
        Integer expectedExperienceLevel = null;

        for (String skillName : skillNames) {
            Skill skill = getSkill(skillName);
            if (skill == null) {
                // If a character is missing a skill, it means they're unqualified for a profession. They will lose
                // that profession the next time the campaign is loaded. We don't remove it here as that would
                // require passing in a bunch of extra information that is largely irrelevant.
                return EXP_NONE;
            }

            SkillType skillType = getType(skillName);
            if (skillType == null) {
                LOGGER.warn("Unable to find skill type for {}. Experience level assessment aborted", skillName);
                return EXP_NONE;
            }

            // Each skill is graded against its own thresholds, as different skill types can use different level
            // thresholds (e.g., Gunnery and Piloting). Averaging the raw skill levels and grading the result against
            // a single skill's thresholds would misjudge the profession.
            int individualExperienceLevel = skillType.getExperienceLevel(skill.getTotalSkillLevel(skillModifierData));
            totalExperienceLevel += individualExperienceLevel;

            if (isAlternativeQualityAveraging) {
                if (expectedExperienceLevel == null) {
                    expectedExperienceLevel = individualExperienceLevel;
                } else if (!expectedExperienceLevel.equals(individualExperienceLevel)) {
                    areAllEqual = false;
                }
            }
        }

        if (isAlternativeQualityAveraging && areAllEqual) {
            return expectedExperienceLevel;
        }

        return (int) floor((double) totalExperienceLevel / skillNames.size());
    }

    /**
     * Retrieves the skills associated with the character's profession. The skills returned depend on whether the
     * personnel's primary or secondary role is being queried and may also vary based on the campaign's configuration
     * settings, such as whether artillery skills are enabled. When artillery is enabled, the better of the profession's
     * gunnery skill and Artillery is used in place of the gunnery skill.
     *
     * @param campaignOptions the current {@link CampaignOptions}
     * @param secondary       a boolean indicating whether to retrieve skills for the secondary ({@code true}) or
     *                        primary ({@code false}) profession of the character
     *
     * @return a {@link List} of skill identifiers ({@link String}) associated with the personnel's role, possibly
     *       modified by campaign settings
     */
    public List<String> getProfessionSkills(final CampaignOptions campaignOptions, final boolean secondary) {
        final PersonnelRole profession = secondary ? getSecondaryRole() : getPrimaryRole();

        final boolean isAdminsHaveNegotiation = campaignOptions.get(CampaignOption.ADMINS_HAVE_NEGOTIATION);
        final boolean isDoctorsUseAdministration = campaignOptions.get(CampaignOption.DOCTORS_USE_ADMINISTRATION);
        final boolean isTechsUseAdministration = campaignOptions.get(CampaignOption.TECHS_USE_ADMINISTRATION);
        final boolean isUseArtillery = campaignOptions.get(CampaignOption.USE_ARTILLERY);
        final boolean isUseSmallArmsOnly = campaignOptions.get(CampaignOption.USE_SMALL_ARMS_ONLY);

        List<String> professionSkills = profession.getSkillsForProfession(isAdminsHaveNegotiation,
              isDoctorsUseAdministration,
              isTechsUseAdministration,
              isUseArtillery,
              !isUseSmallArmsOnly);

        // Soldiers need a special handler as only their best gunnery skill is used.
        if (profession.isSoldier()) {
            String bestSkill = InfantryGunnerySkills.getBestInfantryGunnerySkill(this, isUseSmallArmsOnly);
            professionSkills = List.of(bestSkill == null ? S_SMALL_ARMS : bestSkill);
        }

        if (professionSkills.contains(S_ARTILLERY)) {
            professionSkills = getProfessionSkillsWithBestGunnery(professionSkills);
        }

        return professionSkills;
    }

    /**
     * Replaces the gunnery and Artillery skills in a profession's skill list with whichever of the two is better.
     *
     * <p>Artillery is an alternative to a profession's normal gunnery skill, not an additional requirement. So only
     * the higher of the two counts towards the profession, and a character without Artillery simply uses their normal
     * gunnery skill.</p>
     *
     * @param professionSkills the profession's skills, including {@link SkillType#S_ARTILLERY}
     *
     * @return a new list where the gunnery skill is replaced by Artillery if Artillery is better, and Artillery is
     *       otherwise removed
     *
     * @author Illiani
     * @since 0.51.01
     */
    private List<String> getProfessionSkillsWithBestGunnery(List<String> professionSkills) {
        List<String> skillsWithBestGunnery = new ArrayList<>(professionSkills);
        skillsWithBestGunnery.remove(S_ARTILLERY);

        Skill artillerySkill = getSkill(S_ARTILLERY);
        if (artillerySkill == null) {
            return skillsWithBestGunnery;
        }

        int gunneryIndex = -1;
        for (String gunnerySkillName : List.of(S_GUN_MEK, S_GUN_VEE)) {
            gunneryIndex = skillsWithBestGunnery.indexOf(gunnerySkillName);
            if (gunneryIndex != -1) {
                break;
            }
        }

        if (gunneryIndex == -1) {
            return skillsWithBestGunnery;
        }

        Skill gunnerySkill = getSkill(skillsWithBestGunnery.get(gunneryIndex));
        SkillModifierData skillModifierData = getSkillModifierData();
        if ((gunnerySkill == null) || (artillerySkill.getTotalSkillLevel(skillModifierData) >
                                             gunnerySkill.getTotalSkillLevel(skillModifierData))) {
            skillsWithBestGunnery.set(gunneryIndex, S_ARTILLERY);
        }

        return skillsWithBestGunnery;
    }

    /**
     * @param campaign the campaign the person is a part of
     *
     * @return a full description in HTML format that will be used for the graphical display in the personnel table
     *       among other places
     */
    public String getFullDesc(final Campaign campaign) {
        String appointments = getSeniorAppointmentAbbreviations();
        String appointmentSuffix = appointments.isEmpty() ? "" : " (" + appointments + ')';
        return "<b>" + getFullTitle() + appointmentSuffix + "</b><br/>"
                     + getSkillLevel(campaign, false, true) + ' ' + getRoleDesc();
    }

    public String getHTMLTitle() {
        return String.format("<html><div id=\"%s\" style=\"white-space: nowrap;\">%s</div></html>",
              getId(),
              getFullTitle());
    }

    /**
     * Constructs and returns the full title by combining the rank and full name. If the rank is not available or an
     * exception occurs while retrieving it, the method will only return the full name.
     *
     * @return the full title as a combination of rank and full name, or just the full name if the rank is unavailable
     */
    public String getFullTitle() {
        String rank = "";

        try {
            rank = getRankName();

            if (!rank.isBlank()) {
                rank = rank + ' ';
            }
        } catch (Exception ignored) {
            // This try-catch exists to allow us to more easily test Person objects. Previously, if
            // a method included 'getFullTitle' it would break if the Person object hadn't been
            // assigned a Rank System.
        }

        return rank + getFullName();
    }

    /**
     * Returns the person's title (rank) and surname as a single string.
     *
     * <p>If the person has an assigned rank, the rank (followed by a space) will precede the surname. If no rank is
     * available, only the surname is returned. If an exception occurs while retrieving the rank (for example, if the
     * person has not been assigned a rank system), the method will ignore the exception and return only the
     * surname.</p>
     *
     * <p>This design ensures robust behavior for test cases and scenarios where the person may not have a rank
     * assignment.</p>
     *
     * @return a string containing the person's rank (if any) and surname
     *
     * @author Illiani
     * @since 0.50.06
     */
    public String getTitleAndSurname() {
        String rank = "";

        try {
            rank = getRankName();

            if (!rank.isBlank()) {
                rank = rank + ' ';
            }
        } catch (Exception ignored) {
            // This try-catch exists to allow us to more easily test Person objects. Previously, if
            // a method included 'getTitleAndSurname' it would break if the Person object hadn't been
            // assigned a Rank System.
        }

        return rank + getSurname();
    }

    public String makeHTMLRank() {
        return String.format("<html><div id=\"%s\">%s</div></html>", getId(), getRankName().trim());
    }

    public String getHyperlinkedFullTitle() {
        return String.format("<a href='PERSON:%s'>%s</a>", getId(), getFullTitle());
    }

    public String getFullTitleAndProfessions() {
        return getFullTitle() + " (" + getPrimaryRoleDesc() + " / " + getSecondaryRoleDesc() + ')';
    }

    /**
     * @return the primaryDesignator
     */
    public ROMDesignation getPrimaryDesignator() {
        return primaryDesignator;
    }

    /**
     * @param primaryDesignator the primaryDesignator to set
     */
    public void setPrimaryDesignator(final ROMDesignation primaryDesignator) {
        this.primaryDesignator = primaryDesignator;
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    /**
     * @return the secondaryDesignator
     */
    public ROMDesignation getSecondaryDesignator() {
        return secondaryDesignator;
    }

    /**
     * @param secondaryDesignator the secondaryDesignator to set
     */
    public void setSecondaryDesignator(final ROMDesignation secondaryDesignator) {
        this.secondaryDesignator = secondaryDesignator;
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    public int getHealingDifficulty(final Campaign campaign) {
        return campaign.getCampaignOptions().get(CampaignOption.TOUGHER_HEALING) ? max(0, getHits() - 2) : 0;
    }

    public TargetRollModifier getHealingMods(final Campaign campaign) {
        return new TargetRollModifier(getHealingDifficulty(campaign), "difficulty");
    }

    public String fail() {
        return " <font color='" + getNegativeColor() + "'><b>Failed to heal.</b></font>";
    }

    // region skill
    public boolean hasSkill(final @Nullable String skillName) {
        return skills.hasSkill(skillName);
    }

    public Skills getSkills() {
        return skills;
    }

    public @Nullable Skill getSkill(final @Nullable String skillName) {
        return skills.getSkill(skillName);
    }

    /**
     * Retrieves the experience level for a specified skill by name, with options to account for aging effects and
     * campaign type.
     *
     * <p>This method calculates the experience level for the given skill, applying adjustments based on aging effects,
     * campaign context, and the current date. If the skill is not found, {@code 0} is returned.</p>
     *
     * @param skillName         the name of the skill to retrieve
     * @param isUseAgingEffects {@code true} to include aging effects in fame adjustment, {@code false} otherwise
     * @param isClanCampaign    {@code true} if the context is a Clan campaign, {@code false} otherwise
     * @param today             the current date used for age-related calculations
     *
     * @return the corresponding experience level for the skill, or {@code 0} if the skill does not exist
     */
    public int getSkillLevel(final String skillName, boolean isUseAgingEffects, boolean isClanCampaign,
          LocalDate today) {
        final Skill skill = getSkill(skillName);
        SkillModifierData skillModifierData = getSkillModifierData(isUseAgingEffects, isClanCampaign, today);

        return (skill == null) ? 0 : skill.getExperienceLevel(skillModifierData);
    }

    /**
     * Returns the experience level for the specified skill, or {@code -1} if the skill is not present.
     *
     * <p>If the entity has the specified skill, this method retrieves the skill and returns its experience level,
     * potentially taking into account any configured options or attribute modifiers. Otherwise, it returns {@code -1}
     * to indicate that the skill is not available.</p>
     *
     * @param skillName the name of the skill to query
     *
     * @return the experience level of the skill, or {@code -1} if the skill is not found
     */
    public int getSkillLevelOrNegative(final String skillName, boolean isUseAgingEffects, boolean isClanCampaign,
          LocalDate today) {
        SkillModifierData skillModifierData = getSkillModifierData(isUseAgingEffects, isClanCampaign, today);
        return getSkillLevelOrNegative(skillName, skillModifierData);
    }

    /**
     * Returns the experience level for the specified skill using pre-built modifier data, or {@code -1} if the skill is
     * not present.
     *
     * @param skillName         the name of the skill to query
     * @param skillModifierData pre-computed modifier data to apply to the skill level
     *
     * @return the experience level of the skill, or {@code -1} if the skill is not found
     */
    public int getSkillLevelOrNegative(final String skillName, SkillModifierData skillModifierData) {
        if (hasSkill(skillName)) {
            return getSkill(skillName).getExperienceLevel(skillModifierData);
        } else {
            return -1;
        }
    }

    public void addSkill(final String skillName, final Skill skill) {
        skills.addSkill(skillName, skill);
    }

    public void addSkill(final String skillName, final int level, final int bonus) {
        skills.addSkill(skillName, new Skill(skillName, level, bonus));
    }

    public void removeSkill(final String skillName) {
        skills.removeSkill(skillName);
    }

    /**
     * @return the number of skills learned by the character.
     */
    public int getSkillNumber() {
        return skills.size();
    }

    /**
     * Returns a list of skill names that the current object possesses, filtered by the specified skill subtypes.
     *
     * <p>For each skill subtype provided, this method collects all skill names associated
     * with those subtypes, then adds to the result only those skills that the object is known to have (i.e., those for
     * which {@code hasSkill(skillName)} returns true).</p>
     *
     * @param skillSubTypes            the list of {@link SkillSubType} to use for filtering skills
     * @param treatAllTechSkillsAsTech Whether to treat all tech skills as tech skills, instead of their individual
     *                                 classifications
     *
     * @return a {@link List} of skill names that are both of the specified subtypes and known to the object
     *
     * @author Illiani
     * @since 0.50.06
     */
    public List<String> getKnownSkillsBySkillSubType(List<SkillSubType> skillSubTypes,
          boolean treatAllTechSkillsAsTech) {
        List<String> knownSkills = new ArrayList<>();
        for (String skillName : getSkillsBySkillSubType(skillSubTypes, treatAllTechSkillsAsTech)) {
            if (hasSkill(skillName)) {
                knownSkills.add(skillName);
            }
        }

        return knownSkills;
    }

    /**
     * Remove all skills
     */
    public void removeAllSkills() {
        skills.clear();
    }

    /**
     * Limit skills to the maximum of the given level
     */
    public void limitSkills(final int maxLevel) {
        for (final Skill skill : skills.getSkills()) {
            if (skill.getLevel() > maxLevel) {
                skill.setLevel(maxLevel);
            }
        }
    }

    public void improveSkill(final String skillName) {
        if (hasSkill(skillName)) {
            getSkill(skillName).improve();
        } else {
            addSkill(skillName, 0, 0);
        }
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    /**
     * Prepares a skill check based on individually passed options.
     *
     * <p>This method creates a {@code SkillCheck} instance which calculates the target number
     * for the skill check, based on the person's skill, aging effects, clan campaign rules, and the current date.</p>
     *
     * @param skillName         the name of the skill being checked, corresponding to a {@link SkillType}
     * @param isUseAgingEffects if {@code true}, considers aging effects during the check
     * @param isClanCampaign    if {@code true}, applies rules specific to clan campaigns
     * @param date              the current date, used for time-dependent logic
     *
     * @return prepared skill check
     */
    public SkillCheck checkSkill(String skillName, boolean isUseAgingEffects, boolean isClanCampaign, LocalDate date) {
        return new SkillCheck(this, skillName, isUseAgingEffects, isClanCampaign, date);
    }

    /**
     * Prepares a skill check based on the campaign's options.
     *
     * <p>Automatically extracts aging effect setting, clan campaign status, and the current date from
     * the provided {@link Campaign} context to calculate the target number.</p>
     *
     * @param skillName the name of the skill being checked, corresponding to a {@link SkillType}
     * @param campaign  the current {@link Campaign} context
     *
     * @return prepared skill check
     */
    public SkillCheck checkSkill(String skillName, Campaign campaign) {
        return new SkillCheck(this, skillName, campaign.getCampaignOptions().get(CampaignOption.USE_AGE_EFFECTS),
              campaign.getPlayerForce().isClanForce(), campaign.getLocalDate());
    }

    /**
     * Prepares an attribute check.
     *
     * <p>This method creates an {@link AttributeCheck} instance which calculates the target number
     * for the attribute check.</p>
     *
     * @param attribute the {@link SkillAttribute} to be checked
     *
     * @return prepared attribute check
     */
    public AttributeCheck checkAttribute(SkillAttribute attribute) {
        return new AttributeCheck(this, attribute);
    }

    /**
     * Prepares a double attribute check.
     *
     * <p>This method creates an {@link AttributeCheck} instance which calculates the target number
     * for the attribute check.</p>
     *
     * @param firstAttribute  first {@link SkillAttribute} to be checked
     * @param secondAttribute second {@link SkillAttribute} to be checked
     *
     * @return prepared attribute check
     */
    public AttributeCheck checkAttributes(SkillAttribute firstAttribute, SkillAttribute secondAttribute) {
        return new AttributeCheck(this, firstAttribute, secondAttribute);
    }

    /**
     * Calculates the cost to improve a specific skill, at a specified skill level, with an optional reasoning
     * multiplier.
     *
     * @param skillName        the name of the skill for which to calculate the improvement cost.
     * @param useReasoning     a boolean indicating whether to apply {@link Reasoning} cost multipliers.
     * @param targetSkillLevel The target skill level
     *
     * @return the cost to improve the skill, adjusted by the reasoning multiplier if applicable, or the cost for level
     *       0 if the specified skill does not currently exist.
     *
     * @author Illiani
     * @since 0.51.01
     */
    public int getCostToImprove(final String skillName, final boolean useReasoning, final int targetSkillLevel) {
        final SkillType skillType = getType(skillName);
        int cost = skillType.getCost(targetSkillLevel);

        double multiplier = getTalentBasedXpCostMultiplier(useReasoning, skillType);

        return (int) round(cost * multiplier);
    }

    /**
     * Calculates the cost to improve a specific skill, with an optional reasoning multiplier.
     *
     * <p>If the skill exists, the cost is based on its current level's improvement cost.</p>
     *
     * <p>If the skill does not exist, the method calculates the cost using the default cost for the skill type at
     * level 0.</p>
     *
     * @param skillName    the name of the skill for which to calculate the improvement cost.
     * @param useReasoning a boolean indicating whether to apply {@link Reasoning} cost multipliers.
     *
     * @return the cost to improve the skill, adjusted by the reasoning multiplier if applicable, or the cost for level
     *       0 if the specified skill does not currently exist.
     */
    public int getCostToImprove(final String skillName, final boolean useReasoning) {
        final Skill skill = getSkill(skillName);
        final SkillType skillType = getType(skillName);
        int cost = hasSkill(skillName) ? skill.getCostToImprove() : skillType.getCost(0);

        double multiplier = getTalentBasedXpCostMultiplier(useReasoning, skillType);

        return (int) round(cost * multiplier);
    }

    /**
     * Calculates the XP cost of gaining a Natural Aptitude in a skill, before the campaign's XP cost multiplier and
     * before any XP already put towards the aptitude. Like improving a skill, the cost is adjusted by the character's
     * Reasoning (optionally) and learning traits.
     *
     * @param skillName    the name of the skill
     * @param useReasoning whether to apply the Reasoning-based cost multiplier
     *
     * @return the cost, or {@link SkillType#DISABLED_SKILL_LEVEL} if a Natural Aptitude in the skill can't be bought
     *
     * @author Illiani
     * @since 0.51.01
     */
    public int getCostToGainNaturalAptitude(final String skillName, final boolean useReasoning) {
        final SkillType skillType = getType(skillName);
        if ((skillType == null) || !skillType.isNaturalAptitudePurchasable()) {
            return SkillType.DISABLED_SKILL_LEVEL;
        }

        double multiplier = getTalentBasedXpCostMultiplier(useReasoning, skillType);
        return (int) round(skillType.getNaturalAptitudeCost() * multiplier);
    }

    /**
     * @return the character's skills that have XP put towards gaining a Natural Aptitude they don't yet have, sorted by
     *       name
     *
     * @author Illiani
     * @since 0.51.01
     */
    public List<Skill> getInProgressNaturalAptitudes() {
        List<Skill> inProgressNaturalAptitudes = new ArrayList<>();
        for (Skill skill : skills.getSkills()) {
            if (!skill.getHasNaturalAptitude() && (skill.getNaturalAptitudeXpProgress() > 0)) {
                inProgressNaturalAptitudes.add(skill);
            }
        }

        inProgressNaturalAptitudes.sort(Comparator.comparing(s -> s.getType().getName()));

        return inProgressNaturalAptitudes;
    }

    /**
     * <51.01 compatibility handler. Converts the retired Natural Aptitude SPAs into per-skill Natural Aptitudes, free
     * of charge: the Gunnery SPA gives an aptitude in every Combat Gunnery skill the person has, and the Piloting SPA
     * in every Combat Piloting skill. If the person has no such skill, the SPA can't be converted and is flagged so the
     * player can be told; see {@link #reportUnresolvedLegacyNaturalAptitudes(Campaign)}.
     *
     * @param hasLegacyNaturalAptitudeGunnery  whether the person had the retired Gunnery SPA
     * @param hasLegacyNaturalAptitudePiloting whether the person had the retired Piloting SPA
     *
     * @author Illiani
     * @since 0.51.01
     */
    void convertLegacyNaturalAptitudes(boolean hasLegacyNaturalAptitudeGunnery,
          boolean hasLegacyNaturalAptitudePiloting) {
        if (hasLegacyNaturalAptitudeGunnery) {
            hasUnresolvedLegacyNaturalAptitudeGunnery = grantNaturalAptitudes(SkillSubType.COMBAT_GUNNERY) == 0;
        }

        if (hasLegacyNaturalAptitudePiloting) {
            hasUnresolvedLegacyNaturalAptitudePiloting = grantNaturalAptitudes(SkillSubType.COMBAT_PILOTING) == 0;
        }
    }

    /**
     * Gives the person a Natural Aptitude in every skill they have of the given sub-type.
     *
     * @param subType the skill sub-type
     *
     * @return the number of the person's skills of that sub-type, all of which now have a Natural Aptitude
     *
     * @author Illiani
     * @since 0.51.01
     */
    private int grantNaturalAptitudes(SkillSubType subType) {
        int skillCount = 0;
        for (Skill skill : skills.getSkills()) {
            SkillType skillType = skill.getType();
            if ((skillType != null) && (skillType.getSubType() == subType)) {
                skill.setHasNaturalAptitude(true);
                skillCount++;
            }
        }
        return skillCount;
    }

    /**
     * pre-51.01 compatibility handler. Tells the player, with an important report, about any retired Natural Aptitude
     * SPA this person had that couldn't be converted, so they can give the person a Natural Aptitude by hand. Each is
     * only reported once.
     *
     * @param campaign the campaign to report to
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void reportUnresolvedLegacyNaturalAptitudes(Campaign campaign) {
        if (hasUnresolvedLegacyNaturalAptitudeGunnery) {
            reportUnresolvedLegacyNaturalAptitude(campaign, "compatibility.naturalAptitude.gunnery");
            hasUnresolvedLegacyNaturalAptitudeGunnery = false;
        }

        if (hasUnresolvedLegacyNaturalAptitudePiloting) {
            reportUnresolvedLegacyNaturalAptitude(campaign, "compatibility.naturalAptitude.piloting");
            hasUnresolvedLegacyNaturalAptitudePiloting = false;
        }
    }

    /**
     * Compatibility handler. Gives back the XP the person spent on the removed Transport Negotiator SPA, at its
     * default cost. The refund is noted in their personal log by {@link #logLegacyTransportNegotiatorRefund(Campaign)}.
     */
    void refundLegacyTransportNegotiator() {
        setXPDirect(getXP() + LEGACY_TRANSPORT_NEGOTIATOR_XP_COST);
        hasUnloggedTransportNegotiatorRefund = true;
    }

    /**
     * Compatibility handler. Notes in the person's personal log that the removed Transport Negotiator SPA was
     * refunded (see {@link #refundLegacyTransportNegotiator()}). The note is only made once.
     *
     * @param campaign the campaign, for today's date
     */
    public void logLegacyTransportNegotiatorRefund(Campaign campaign) {
        if (hasUnloggedTransportNegotiatorRefund) {
            PersonalLogger.transportNegotiatorRefunded(this, LEGACY_TRANSPORT_NEGOTIATOR_XP_COST,
                  campaign.getLocalDate());
            hasUnloggedTransportNegotiatorRefund = false;
        }
    }

    private void reportUnresolvedLegacyNaturalAptitude(Campaign campaign, String skillGroupKey) {
        campaign.addReport(GENERAL, getFormattedTextAt(RESOURCE_BUNDLE,
              "compatibility.naturalAptitude.unresolved",
              spanOpeningWithCustomColor(getNegativeColor()), CLOSING_SPAN_TAG,
              getHyperlinkedFullTitle(),
              getTextAt(RESOURCE_BUNDLE, skillGroupKey)));
    }

    public double getTalentBasedXpCostMultiplier(boolean useReasoning, @Nullable SkillType skillType) {
        double multiplier = getReasoningXpCostMultiplier(useReasoning);

        if (options.booleanOption(FLAW_SLOW_LEARNER)) {
            multiplier += 0.2;
        }

        if (options.booleanOption(ATOW_FAST_LEARNER)) {
            multiplier -= 0.2;
        }

        if (skillType != null && skillType.isAffectedByGremlinsOrTechEmpathy()) {
            if (options.booleanOption(FLAW_GREMLINS)) {
                multiplier += 0.1;
            }

            if (options.booleanOption(ATOW_TECH_EMPATHY)) {
                multiplier -= 0.1;
            }
        }

        return multiplier;
    }
    // endregion skill

    // region Awards
    public PersonAwardController getAwardController() {
        return awardController;
    }
    // endregion Awards

    /**
     * Retrieves the current number of Core-scale 'hits'.
     *
     * <p><b>Note:</b> Generally you want to use {@link #getTotalInjurySeverity()} as that will correctly factor in
     * Hits from Advanced Medical injuries.</p>
     *
     * @return the total number of hits as an integer
     */
    public int getHits() {
        return hits;
    }

    public void setHits(final int hits) {
        this.hits = hits;
    }

    /**
     * @return the number of hits sustained prior to the last completed scenario.
     */
    public int getHitsPrior() {
        return hitsPrior;
    }

    /**
     * Sets the number of hits sustained prior to the last completed scenario.
     *
     * @param hitsPrior the new value for {@code hitsPrior}
     */
    public void setHitsPrior(final int hitsPrior) {
        this.hitsPrior = hitsPrior;
    }

    /**
     * @return <code>true</code> if the location (or any of its parent locations)
     *       has an injury which implies that the location (most likely a limb) is severed. By checking parents we can
     *       tell that they should be missing from the parent being severed, like a hand is missing if the corresponding
     *       arms is.
     */
    public boolean isLocationMissing(final @Nullable BodyLocation location) {
        return (location != null) &&
                     (getInjuriesByLocation(location).stream()
                            .anyMatch(injury -> injury.getType().impliesMissingLocation()) ||
                            isLocationMissing(location.getParent()));
    }

    public void heal() {
        hits = max(hits - 1, 0);
        if (!needsFixing()) {
            doctorId = null;
        }
    }

    public boolean needsFixing() {
        return (hits > 0) || needsAMFixing();
    }

    /**
     * @deprecated No longer in use
     */
    @Deprecated(since = "0.50.06", forRemoval = true)
    public String succeed() {
        heal();
        return " <font color='" +
                     getPositiveColor() +
                     "'><b>Successfully healed one hit.</b></font>";
    }

    // region Personnel Options
    public PersonnelOptions getOptions() {
        return options;
    }

    public void setOptions(final PersonnelOptions options) {
        this.options = options;
    }

    /**
     * @return the options of the given category that this pilot has
     */
    public Enumeration<IOption> getOptions(final String groupKey) {
        return options.getOptions(groupKey);
    }

    public int countOptions(final String groupKey) {
        int count = 0;

        for (final Enumeration<IOptionGroup> i = options.getGroups(); i.hasMoreElements(); ) {
            final IOptionGroup group = i.nextElement();

            if (!group.getKey().equalsIgnoreCase(groupKey)) {
                continue;
            }

            for (Enumeration<IOption> j = group.getOptions(); j.hasMoreElements(); ) {
                final IOption option = j.nextElement();

                if (option.booleanValue()) {
                    count++;
                }
            }
        }

        return count;
    }

    /**
     * Every implant this person carries, across the groups that hold them.
     *
     * <p>The Manei Domini implants and enhanced imaging sit in separate option groups but are one
     * thing to a reader and to the save file alike, so they are gathered here rather than at each of the two call sites
     * that would otherwise have to remember both.</p>
     *
     * @return the implants as a delimited list, empty if this person carries none
     */
    public String implantOptionList() {
        String maneiDomini = getOptionList(DELIMITER, PersonnelOptions.MD_ADVANTAGES);
        String enhancedImaging = getOptionList(DELIMITER, PilotOptions.EI_ADVANTAGES);
        if (maneiDomini.isEmpty()) {
            return enhancedImaging;
        }
        if (enhancedImaging.isEmpty()) {
            return maneiDomini;
        }
        return maneiDomini + DELIMITER + enhancedImaging;
    }

    /**
     * @return how many implants this person carries, across the groups that hold them
     */
    public int countImplants() {
        return countOptions(PersonnelOptions.MD_ADVANTAGES) + countOptions(PilotOptions.EI_ADVANTAGES);
    }

    /**
     * Returns a string of all the option "codes" for this pilot, for a given group, using sep as the separator
     */
    public String getOptionList(@Nullable String sep, final String groupKey) {
        final StringBuilder adv = new StringBuilder();

        if (sep == null) {
            sep = "";
        }

        for (final Enumeration<IOptionGroup> i = options.getGroups(); i.hasMoreElements(); ) {
            final IOptionGroup group = i.nextElement();
            if (!group.getKey().equalsIgnoreCase(groupKey)) {
                continue;
            }

            for (Enumeration<IOption> j = group.getOptions(); j.hasMoreElements(); ) {
                final IOption option = j.nextElement();

                if (option.booleanValue()) {
                    if (!adv.isEmpty()) {
                        adv.append(sep);
                    }

                    adv.append(option.getName());
                    if (IntStream.of(IOption.STRING, IOption.CHOICE, IOption.INTEGER)
                              .anyMatch(k -> (option.getType() == k))) {
                        adv.append(' ').append(option.stringValue());
                    }
                }
            }
        }

        return adv.toString();
    }

    /**
     * @return a html-coded list that says what abilities are enabled for this pilot
     */
    public @Nullable String getAbilityListAsString(final String type) {
        final StringBuilder abilityString = new StringBuilder();
        for (Enumeration<IOption> i = getOptions(type); i.hasMoreElements(); ) {
            final IOption ability = i.nextElement();
            if (ability.booleanValue()) {
                abilityString.append(Utilities.getOptionDisplayName(ability)).append("<br>");
            }
        }

        return (abilityString.isEmpty()) ? null : "<html>" + abilityString + "</html>";
    }

    /**
     * Every implant this person carries, named for display, across the groups that hold them.
     *
     * @return the implants as displayable HTML, or {@code null} if this person carries none
     */
    public @Nullable String getImplantListAsString() {
        String maneiDomini = getAbilityListAsString(PersonnelOptions.MD_ADVANTAGES);
        String enhancedImaging = getAbilityListAsString(PilotOptions.EI_ADVANTAGES);
        if (maneiDomini == null) {
            return enhancedImaging;
        }
        if (enhancedImaging == null) {
            return maneiDomini;
        }
        // Both arrive wrapped in their own <html> tags; splice them into one list.
        return maneiDomini.replace("</html>", "") + enhancedImaging.replace("<html>", "");
    }
    // endregion Personnel Options

    // region edge

    /**
     * Retrieves the edge value for the current person.
     *
     * <p><b>Usage:</b> This method gets the character's raw Edge score. Generally you likely want to use
     * {@link #getAdjustedEdge()} instead, as that includes adjustments for the character's {@code unlucky} trait.</p>
     *
     * @return The edge value defined in the person's options.
     */
    public int getEdge() {
        return atowAttributes.getAttribute(SkillAttribute.EDGE);
    }

    /**
     * Retrieves the adjusted edge value for the current person.
     *
     * <p>The adjusted Edge value is calculated by subtracting the person's level of bad luck (unlucky) and any
     * relevant SPAs from their base Edge value.</p>
     *
     * @return The adjusted edge value after accounting for the person's level of bad luck and SPAs.
     */
    public int getAdjustedEdge() {
        boolean hasTraumaticPast = options.booleanOption(COMPULSION_TRAUMATIC_PAST);
        boolean hasInForLife = options.booleanOption(FLAW_IN_FOR_LIFE);
        boolean hasDobrowskiSyndrome = options.booleanOption(UNOFFICIAL_DOBROWSKI_SYNDROME);

        int traumaticPastModifier = hasTraumaticPast ? -1 : 0;
        int inForLifeModifier = hasInForLife ? -1 : 0;
        int dobrowskiModifier = hasDobrowskiSyndrome ? -1 : 0;

        return getEdge() - unlucky + traumaticPastModifier + inForLifeModifier + dobrowskiModifier;
    }

    public void setEdge(final int edge) {
        atowAttributes.setAttributeScore(phenotype, options, SkillAttribute.EDGE, edge);
    }

    public void changeEdge(final int amount) {
        atowAttributes.changeEdge(amount);
    }

    /**
     * Adds permanent Edge without exceeding a campaign-defined maximum. Unlike {@link #setEdge(int)}, this method is
     * intended for progression and automated rewards rather than GM assignment.
     *
     * @param amount      the positive amount of Edge to add
     * @param maximumEdge the campaign-defined maximum permanent Edge
     *
     * @return the amount of Edge actually added
     */
    public int gainEdge(final int amount, final int maximumEdge) {
        if (amount <= 0) {
            return 0;
        }

        int previousEdge = getEdge();
        int effectiveMaximum = clamp(maximumEdge, MINIMUM_EDGE_SCORE, getAttributeCap(SkillAttribute.EDGE));
        if (previousEdge >= effectiveMaximum) {
            return 0;
        }

        setEdge(min(previousEdge + amount, effectiveMaximum));
        return getEdge() - previousEdge;
    }

    public boolean canGainEdge(final int maximumEdge) {
        int effectiveMaximum = clamp(maximumEdge, MINIMUM_EDGE_SCORE, getAttributeCap(SkillAttribute.EDGE));
        return getEdge() < effectiveMaximum;
    }

    /**
     * Resets edge points to the purchased level. Used for weekly refresh.
     */
    public void resetCurrentEdge() {
        setCurrentEdge(getAdjustedEdge());
    }

    /**
     * Sets edge points to the value 'currentEdge'. Used for weekly refresh.
     *
     * @param currentEdge - integer used to track this person's edge points available for the current week
     */
    public void setCurrentEdge(final int currentEdge) {
        atowAttributes.setCurrentEdge(currentEdge);
    }

    public void changeCurrentEdge(final int amount) {
        atowAttributes.changeCurrentEdge(amount);
    }

    public void spendEdge() {
        if (getCurrentEdge() > 0) {
            atowAttributes.changeCurrentEdge(-1);
            MekHQ.triggerEvent(new PersonChangedEvent(this));
        } else {
            LOGGER.error("Trying to spend edge, but it is at {}", getCurrentEdge(), new IllegalArgumentException());
        }
    }

    /**
     * Determines whether the "Twist of Fate Survival" ability can be used based on current permanent Edge.
     *
     * <p>If Twist of Fate Survival is enabled and the character has at least 1 permanent Edge, their permanent Edge
     * score is reduced by 1 and the method returns {@code true}. If the character's current Edge now exceeds their
     * maximum Edge attribute, their current Edge is reduced accordingly.</p>
     *
     * @return {@code true} if the ability can be used and the Edge attribute was reduced.
     */
    private boolean canUseTwistOfFateSurvival() {
        int permanentEdgeScore = getAttributeScore(SkillAttribute.EDGE);
        if (permanentEdgeScore > 0) {
            changeAttributeScore(SkillAttribute.EDGE, -1);
            permanentEdgeScore -= 1;
            if (getCurrentEdge() > permanentEdgeScore) {
                setCurrentEdge(permanentEdgeScore);
            }

            return true;
        }

        return false;
    }

    /**
     * @return this person's currently available edge points. Used for weekly refresh.
     */
    public int getCurrentEdge() {
        return atowAttributes.getCurrentEdge();
    }

    public int getUsedEdge() {
        int currentEdge = getCurrentEdge();
        int maximumEdge = getAdjustedEdge();

        return maximumEdge - currentEdge;
    }

    /**
     * This will set a specific edge trigger, regardless of the current status
     */
    public void setEdgeTrigger(final String name, final boolean status) {
        for (Enumeration<IOption> i = getOptions(PersonnelOptions.EDGE_ADVANTAGES); i.hasMoreElements(); ) {
            final IOption ability = i.nextElement();
            if (ability.getName().equals(name)) {
                ability.setValue(status);
            }
        }
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    /**
     * This will flip the boolean status of the current edge trigger
     *
     * @param name of the trigger condition
     */
    public void changeEdgeTrigger(final String name) {
        for (Enumeration<IOption> i = getOptions(PersonnelOptions.EDGE_ADVANTAGES); i.hasMoreElements(); ) {
            final IOption ability = i.nextElement();
            if (ability.getName().equals(name)) {
                ability.setValue(!ability.booleanValue());
            }
        }
        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    /**
     * @return a html-coded tooltip that says what edge will be used
     */
    public String getEdgeTooltip() {
        final StringBuilder stringBuilder = new StringBuilder();
        for (Enumeration<IOption> i = getOptions(PersonnelOptions.EDGE_ADVANTAGES); i.hasMoreElements(); ) {
            final IOption ability = i.nextElement();
            // yuck, it would be nice to have a more fool-proof way of identifying edge
            // triggers
            if (ability.getName().contains("edge_when") && ability.booleanValue()) {
                stringBuilder.append(ability.getDescription()).append("<br>");
            }
        }

        return stringBuilder.toString().isBlank() ? "No triggers set" : "<html>" + stringBuilder + "</html>";
    }
    // endregion edge

    /**
     * Determines if the user possesses the required skills and role to operate (pilot/drive) the given entity.
     *
     * <p>The method checks the type of the entity and validates whether the corresponding piloting skill and role
     * are assigned. Supported types include Land-Air Mek, Mek, VTOL, tank (including variants for marine and ground
     * modes), conventional fighter, small craft, jumpship, aerospace unit, battle armor, infantry, and ProtoMek.</p>
     *
     * @param entity                  the entity to check for piloting/driving capability. If {@code null}, returns
     *                                {@code false}.
     * @param isUseAltAdvancedMedical {@code true} if the campaign has Alternate Advanced Medical enabled
     * @param isUseImplants           {@code true} if the campaign has Implants enabled
     *
     * @return {@code true} if the user is qualified to pilot or drive the specified entity; {@code false} otherwise
     */
    public boolean canDrive(final Entity entity, final boolean isUseAltAdvancedMedical, final boolean isUseImplants) {
        if (entity == null) {
            return false;
        }

        if (entity instanceof LandAirMek) {
            return hasSkill(S_PILOT_MEK) && hasSkill(S_PILOT_AERO) && isRole(PersonnelRole.LAM_PILOT);
        } else if (entity instanceof Mek) {
            return hasSkill(S_PILOT_MEK) && isRole(PersonnelRole.MEKWARRIOR);
        } else if (entity instanceof VTOL) {
            return hasSkill(S_PILOT_VTOL) && isRole(PersonnelRole.VEHICLE_CREW_VTOL);
        } else if (entity instanceof Tank) {
            if (entity.getMovementMode().isMarine()) {
                return hasSkill(S_PILOT_NVEE) && isRole(PersonnelRole.VEHICLE_CREW_NAVAL);
            } else {
                return hasSkill(S_PILOT_GVEE) && isRole(PersonnelRole.VEHICLE_CREW_GROUND);
            }
        } else if (entity instanceof ConvFighter) {
            return hasSkill(S_PILOT_JET) && isRole(PersonnelRole.CONVENTIONAL_AIRCRAFT_PILOT);
        } else if ((entity instanceof SmallCraft) || (entity instanceof Jumpship)) {
            return hasSkill(S_PILOT_SPACE) && isRole(PersonnelRole.VESSEL_PILOT);
        } else if (entity instanceof Aero) {
            return hasSkill(S_PILOT_AERO) && isRole(PersonnelRole.AEROSPACE_PILOT);
        } else if (entity instanceof BattleArmor) {
            return hasSkill(S_GUN_BA) && isRole(PersonnelRole.BATTLE_ARMOUR);
        } else if (entity instanceof Infantry) {
            if (isRole(PersonnelRole.SOLDIER)) {
                for (String skill : INFANTRY_GUNNERY_SKILLS) {
                    if (hasSkill(skill)) {
                        return true;
                    }
                }
            }

            return false;
        } else if (entity instanceof ProtoMek) {
            boolean hasEIImplant = !isUseImplants ||
                                         !isUseAltAdvancedMedical ||
                                         options.booleanOption(UNOFFICIAL_EI_IMPLANT);
            return hasSkill(S_PILOT_PROTO) && isRole(PersonnelRole.PROTOMEK_PILOT) && hasEIImplant;
        } else {
            return false;
        }
    }

    /**
     * Determines if the user has the appropriate skills and role to operate the weapon systems (gun) of the given
     * entity.
     *
     * <p>This method evaluates the entity type and ensures that the required gunnery skill and role are present. It
     * supports a range of unit types such as Land-Air Mek, Mek, tank, conventional fighter, small craft, jumpship,
     * aerospace unit, battle armor, infantry, and ProtoMek.</p>
     *
     * @param entity the entity to check for gunnery capability. If {@code null}, returns {@code false}.
     *
     * @return {@code true} if the user is qualified to operate the weapons of the specified entity; {@code false}
     *       otherwise
     */
    public boolean canGun(final Entity entity) {
        if (entity == null) {
            return false;
        }

        if (entity instanceof LandAirMek) {
            return hasSkill(S_GUN_MEK) && hasSkill(S_GUN_AERO) && isRole(PersonnelRole.LAM_PILOT);
        } else if (entity instanceof Mek) {
            return hasSkill(S_GUN_MEK) && isRole(PersonnelRole.MEKWARRIOR);
        } else if (entity instanceof Tank) {
            if (entity.getMovementMode().isMarine()) {
                return hasSkill(S_GUN_VEE) && isRole(PersonnelRole.VEHICLE_CREW_NAVAL);
            } else if (entity.getMovementMode().isVTOL()) {
                return hasSkill(S_GUN_VEE) && isRole(PersonnelRole.VEHICLE_CREW_VTOL);
            } else {
                return hasSkill(S_GUN_VEE) && isRole(PersonnelRole.VEHICLE_CREW_GROUND);
            }
        } else if (entity instanceof ConvFighter) {
            return hasSkill(S_GUN_JET) && isRole(PersonnelRole.CONVENTIONAL_AIRCRAFT_PILOT);
        } else if ((entity instanceof SmallCraft) || (entity instanceof Jumpship)) {
            return hasSkill(S_GUN_SPACE) && isRole(PersonnelRole.VESSEL_GUNNER);
        } else if (entity instanceof Aero) {
            return hasSkill(S_GUN_AERO) && isRole(PersonnelRole.AEROSPACE_PILOT);
        } else if (entity instanceof BattleArmor) {
            return hasSkill(S_GUN_BA) && isRole(PersonnelRole.BATTLE_ARMOUR);
        } else if (entity instanceof Infantry) {
            if (isRole(PersonnelRole.SOLDIER)) {
                for (String skill : INFANTRY_GUNNERY_SKILLS) {
                    if (hasSkill(skill)) {
                        return true;
                    }
                }
            }

            return false;
        } else if (entity instanceof ProtoMek) {
            return hasSkill(S_GUN_PROTO) && isRole(PersonnelRole.PROTOMEK_PILOT);
        } else {
            return false;
        }
    }

    /**
     * Determines if the user holds the necessary technical skills to service or repair the specified entity.
     *
     * <p>The method inspects the entity type and checks for the corresponding technical profession required to perform
     * maintenance or repairs. Supported types include Mek, ProtoMek, DropShip, JumpShip, aerospace unit, battle armor,
     * and tank.</p>
     *
     * @param entity the entity to assess for technical capability. If {@code null}, returns {@code false}.
     *
     * @return {@code true} if the user is qualified to service or repair the given entity; {@code false} otherwise
     */
    public boolean canTech(final Entity entity) {
        if (entity == null) {
            return false;
        }

        if ((entity instanceof Mek) || (entity instanceof ProtoMek) || (entity instanceof HandheldWeapon)) {
            return isTechMek();
        } else if (entity instanceof Dropship || entity instanceof Jumpship) {
            return isTechLargeVessel();
        } else if (entity instanceof Aero) {
            return isTechAero();
        } else if (entity instanceof BattleArmor) {
            return isTechBA();
        } else if (entity instanceof Tank) {
            return isTechMechanic();
        } else if (entity.isConventionalInfantry()) {
            // Only reachable in practice when Techs maintain conventional infantry; otherwise the infantry look after
            // themselves and never take a Tech.
            return isTechMechanic();
        } else {
            return false;
        }
    }

    /**
     * Calculates the total available tech time per day for this person, including adjustments for skill level and
     * administrative support.
     *
     * @param isTechsUseAdministration whether techs benefit from administrative support personnel, which increases
     *                                 their available working time
     *
     * @return the total available tech time in minutes per day, rounded to the nearest minute
     */
    public int getDailyAvailableTechTime(final boolean isTechsUseAdministration) {
        return (int) round(PRIMARY_ROLE_SUPPORT_TIME * calculateTechTimeMultiplier(isTechsUseAdministration));
    }

    public int getMaintenanceTimeUsing() {
        return getTechUnits().stream()
                     .filter(unit -> !(unit.isRefitting() && unit.getRefit().getTech() == this))
                     // Units in salvage mode are not maintained, so they take none of the tech's time
                     .filter(unit -> !unit.isSalvage())
                     .mapToInt(Unit::getMaintenanceTime)
                     .sum();
    }

    public boolean isMothballing() {
        return isTech() && techUnits.stream().anyMatch(Unit::isMothballing);
    }

    /**
     * Determines whether this {@code Person} is considered "busy" based on their current status, unit assignment, and
     * associated tasks.
     *
     * <p>This method checks:</p>
     * <ol>
     *     <li>If the personnel is active (i.e., has an active {@link PersonnelStatus}).</li>
     *     <li>Special cases for units that are self-crewed, including activities such as
     *         mothballing, refitting, or undergoing repairs, during which crew members are
     *         considered busy.</li>
     *     <li>If the personnel is a technician, by reviewing their current tech assignments,
     *         such as units being mothballed, refitted, or repaired.</li>
     *     <li>If the personnel has a unit assignment and whether that unit is currently deployed.</li>
     * </ol>
     *
     * @return {@code true} if the person is deemed busy due to one of the above conditions; {@code false} otherwise.
     */
    public boolean isBusy() {
        // Personnel status
        if (!status.isActive()) {
            return false;
        }

        final boolean hasUnitAssignment = unit != null;
        final Entity entity = hasUnitAssignment ? unit.getEntity() : null;
        final boolean isSpecialCase = entity != null && unit.isSelfCrewed();

        // Special case handlers (self crewed units have their tech teams formed as a composite of their crew, so all
        // crew are considered to be busy during these states)
        if (isSpecialCase) {
            if (unit.isMothballing()) {
                return true;
            }

            if (unit.isRefitting()) {
                return true;
            }

            if (unit.isUnderRepair()) {
                return true;
            }
        }

        // Tech assignments
        if (isTech()) {
            for (Unit unit : techUnits) {
                Refit refit = unit.getRefit();
                boolean isActiveTech = refit != null && Objects.equals(refit.getTech(), this);

                if (unit.isMothballing() && isActiveTech) {
                    return true;
                }

                if (unit.isRefitting() && isActiveTech) {
                    return true;
                }

                if (unit.isUnderRepair()) {
                    for (Part part : unit.getParts()) {
                        if (Objects.equals(part.getTech(), this)) {
                            return true;
                        }
                    }
                }
            }
        }

        // Unit assignments
        if (hasUnitAssignment) {
            return unit.isDeployed();
        }

        return false;
    }

    public @Nullable Unit getUnit() {
        return unit;
    }

    public @Nullable Entity getEntityFromUnit() {
        if (unit == null) {
            return null;
        }

        return unit.getEntity();
    }

    public void setUnit(final @Nullable Unit unit) {
        this.unit = unit;
    }

    /**
     * @return the id of the unit this person was crewing when they went off active duty, or {@code null} if there is
     *       none to return to
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable UUID getLastAssignedUnitId() {
        return lastAssignedUnitId;
    }

    /**
     * @return the crew seat this person held in their last assigned unit, or {@code null} if there is none to return to
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable CrewSeat getLastAssignedCrewSeat() {
        return lastAssignedCrewSeat;
    }

    /**
     * Sets the unit and crew seat this person will try to return to when they next come back to active duty.
     *
     * @param lastAssignedUnitId   the id of the unit, or {@code null} to forget it
     * @param lastAssignedCrewSeat the seat they held in it, or {@code null} to forget it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setLastAssignedUnit(final @Nullable UUID lastAssignedUnitId,
          final @Nullable CrewSeat lastAssignedCrewSeat) {
        this.lastAssignedUnitId = lastAssignedUnitId;
        this.lastAssignedCrewSeat = lastAssignedCrewSeat;
    }

    /**
     * Forgets the unit this person would return to when they next come back to active duty.
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void clearLastAssignedUnit() {
        setLastAssignedUnit(null, null);
    }

    /**
     * Remembers the unit and seat this person is crewing, so they can return to it when they come back to active duty.
     *
     * @param currentUnit the unit this person is about to be removed from
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void rememberLastAssignedUnit(final Unit currentUnit) {
        CrewSeat crewSeat = currentUnit.getCrewSeat(this);
        if (crewSeat == null) {
            return;
        }

        setLastAssignedUnit(currentUnit.getId(), crewSeat);
    }

    /**
     * Returns this person to the unit and seat they held before they went off active duty, if they still can.
     *
     * <p>The return fails if the unit has left the campaign, is deployed, mothballed or elsewhere, or if someone
     * else has taken the seat. The remembered unit is forgotten either way, so a failed return is never retried
     * later.</p>
     *
     * @param campaign the campaign this person belongs to
     *
     * @author Illiani
     * @since 0.51.01
     */
    private void returnToLastAssignedUnit(final Campaign campaign) {
        final UUID unitId = lastAssignedUnitId;
        final CrewSeat crewSeat = lastAssignedCrewSeat;
        clearLastAssignedUnit();

        if ((unitId == null) || (crewSeat == null) || (getUnit() != null)) {
            return;
        }

        if (!getPrisonerStatus().isFreeOrBondsman()) {
            return;
        }

        final Unit lastUnit = campaign.getUnit(unitId);
        if (lastUnit == null) {
            LOGGER.info("{} cannot return to their last unit {}: it is no longer in the campaign", getFullName(),
                  unitId);
            return;
        }

        // A refitting unit keeps its crew, so returning to one is fine; deployed, mothballed and absent units are not
        final boolean canReturn = lastUnit.isAvailable(true)
                                        && lastUnit.hasOpenCrewSeat(crewSeat)
                                        && LocationUtils.areSameEffectiveLocation(lastUnit, this);
        if (canReturn) {
            lastUnit.addToCrewSeat(this, crewSeat);
        }

        if (lastUnit.equals(getUnit())) {
            campaign.addReport(PERSONNEL, getFormattedTextAt(RESOURCE_BUNDLE, "returnedToLastUnit.report",
                  getHyperlinkedFullTitle(), lastUnit.getHyperlinkedName()));
        } else {
            LOGGER.info("{} cannot return to their last unit {}: it is unavailable or the {} seat is taken",
                  getFullName(), lastUnit.getName(), crewSeat);
            campaign.addReport(PERSONNEL, getFormattedTextAt(RESOURCE_BUNDLE, "cannotReturnToLastUnit.report",
                  getHyperlinkedFullTitle(), lastUnit.getHyperlinkedName()));
        }
    }

    public void removeTechUnit(final Unit unit) {
        techUnits.remove(unit);
    }

    public void addTechUnit(final Unit unit) {
        Objects.requireNonNull(unit);

        if (!techUnits.contains(unit)) {
            techUnits.add(unit);
        }
    }

    public void clearTechUnits() {
        techUnits.clear();
    }

    public List<Unit> getTechUnits() {
        return Collections.unmodifiableList(techUnits);
    }

    // region Chassis Familiarity

    /**
     * @return an unmodifiable view of this character's accrued familiarity, keyed by (base) chassis name
     */
    public Map<String, Integer> getChassisFamiliarity() {
        return Collections.unmodifiableMap(chassisFamiliarity);
    }

    /**
     * @param chassis the base chassis name (e.g. {@code "Hunchback"})
     *
     * @return the character's current familiarity with that chassis (0 if none)
     */
    public int getChassisFamiliarity(final String chassis) {
        return chassisFamiliarity.getOrDefault(chassis, 0);
    }

    /**
     * Adds (or, with a negative amount, subtracts) familiarity for the given chassis. Blank chassis names and no-op
     * amounts are ignored. The cap is supplied by the caller from the active {@link Familiarity}, and different callers
     * pass different caps for the same character (training, for instance, caps a trainee at
     * {@link Familiarity#getTrainingCap()} and an educator at half that). A cap therefore limits what a gain can
     * <i>reach</i>; it never reduces familiarity the character has already earned. A positive amount consequently
     * leaves an above-cap value untouched rather than pulling it down to the cap, while a negative amount always
     * applies and bottoms out at 0.
     *
     * @param chassis the base chassis name
     * @param amount  the amount of familiarity to add
     * @param cap     the maximum familiarity a gain may raise this character to under the calling context
     */
    public void addChassisFamiliarity(final String chassis, final int amount, final int cap) {
        if ((chassis == null) || chassis.isBlank() || (amount == 0)) {
            return;
        }
        int current = getChassisFamiliarity(chassis);
        int updated;
        if (amount > 0) {
            updated = (current >= cap) ? current : Math.min(current + amount, cap);
        } else {
            updated = Math.max(current + amount, 0);
        }
        if (updated == 0) {
            chassisFamiliarity.remove(chassis);
        } else {
            chassisFamiliarity.put(chassis, updated);
        }
    }

    /**
     * Sets the character's familiarity with the given chassis to an absolute value, clamped to
     * {@code 0..}{@link Familiarity#FAMILIARITY_THREE_HUNDRED}; a value of 0 removes the entry. Intended for GM
     * editing.
     *
     * @param chassis the base chassis name
     * @param value   the familiarity value to set
     */
    public void setChassisFamiliarity(final String chassis, final int value) {
        if ((chassis == null) || chassis.isBlank()) {
            return;
        }
        int clamped = Math.clamp(value, 0, FAMILIARITY_THREE_HUNDRED);
        if (clamped == 0) {
            chassisFamiliarity.remove(chassis);
        } else {
            chassisFamiliarity.put(chassis, clamped);
        }
    }

    public int getChassisFamiliarityCombatBonus(Familiarity mode, boolean isGunnery) {
        Entity entity = getEntityFromUnit();
        if (!mode.isEnabled() ||
                  entity == null ||
                  !entity.isChassisFamiliarityEligible()) {
            return 0;
        }

        String chassis = entity.getChassis();
        int familiarity = getChassisFamiliarity(chassis);
        return isGunnery ? mode.getGunneryRepairBonus(familiarity) : mode.getPilotingMaintenanceBonus(familiarity);
    }

    public int getChassisFamiliarityTechBonus(Familiarity mode, @Nullable Entity entity, boolean isRepair) {
        if (!mode.isEnabled() ||
                  entity == null ||
                  !entity.isChassisFamiliarityEligible()) {
            return 0;
        }

        String chassis = entity.getChassis();
        int familiarity = getChassisFamiliarity(chassis);
        return isRepair ? mode.getGunneryRepairBonus(familiarity) : mode.getPilotingMaintenanceBonus(familiarity);
    }

    // endregion Chassis Familiarity

    public void removeAllTechJobs(final Campaign campaign) {
        // The person's jobs can be at any place, not just with the main force
        for (Unit unit : campaign.getAllUnits()) {
            if (equals(unit.getTech())) {
                unit.remove(this, true);
            }

            if ((unit.getRefit() != null) && equals(unit.getRefit().getTech())) {
                unit.getRefit().setTech(null);
            }

            for (PodSpace podSpace : unit.getPodSpace()) {
                if (equals(podSpace.getTech())) {
                    podSpace.cancelAssignment(true);
                }
            }
        }

        for (final Part part : campaign.getAllParts()) {
            if (equals(part.getTech())) {
                part.cancelAssignment(true);
            }
        }

        for (final Formation formation : campaign.getPlayerForce().getAllFormations()) {
            if (getId().equals(formation.getTechID())) {
                formation.setTechID(null);
            }
        }
    }

    public int getMinutesLeft() {
        return minutesLeft;
    }

    public void setMinutesLeft(final int minutesLeft) {
        this.minutesLeft = minutesLeft;
        if (engineer && (getUnit() != null)) {
            // set minutes for all crew members, except the engineer to not cause infinite recursion.
            getUnit().getActiveCrew().stream().filter(this::isNotSelf).forEach(p -> p.setMinutesLeft(minutesLeft));
        }
    }

    /**
     * Checks if the other person is not the same person as this person, easy right?
     *
     * @param p Person to check against
     *
     * @return true if the person is not the same person as this person
     */
    private boolean isNotSelf(Person p) {
        return !this.equals(p);
    }

    public int getOvertimeLeft() {
        return overtimeLeft;
    }

    public void setOvertimeLeft(final int overtimeLeft) {
        this.overtimeLeft = overtimeLeft;
        if (engineer && (getUnit() != null)) {
            getUnit().getActiveCrew().stream().filter(this::isNotSelf).forEach(p -> p.setOvertimeLeft(overtimeLeft));
        }
    }

    /**
     * Resets the available working time (minutes and overtime) for this person based on their role and administrative
     * support.
     *
     * @param isTechsUseAdministration whether techs benefit from administrative support personnel, which increases
     *                                 their available working time
     */
    public void resetMinutesLeft(boolean isTechsUseAdministration) {
        this.minutesLeft = PRIMARY_ROLE_SUPPORT_TIME;
        this.overtimeLeft = PRIMARY_ROLE_OVERTIME_SUPPORT_TIME;

        // When the administration option is enabled, every character's support time is adjusted by their own
        // Administration skill, not just technicians.
        if (isTechsUseAdministration) {
            double multiplier = calculateTechTimeMultiplier(isTechsUseAdministration);
            this.minutesLeft = (int) Math.round(minutesLeft * multiplier);
            this.overtimeLeft = (int) Math.round(overtimeLeft * multiplier);
        }
    }

    /**
     * Determines and returns the tech skill with the highest experience level possessed by this entity.
     *
     * <p>This method evaluates all available technical skills (such as Mek, Aero, Mechanic, and Battle Armor tech
     * skills) and selects the one with the greatest experience level. If multiple skills are present, the one with the
     * highest experience is returned. If no relevant tech skills are found, returns {@code null}.</p>
     *
     * @return the {@link Skill} object representing the highest-level technical skill, or {@code null} if none are
     *       present
     */
    public @Nullable Skill getBestTechSkill() {
        SkillModifierData skillModifierData = getSkillModifierData();

        Skill skill = null;
        int level = EXP_NONE;

        if (hasSkill(S_TECH_MEK) && getSkill(S_TECH_MEK).getExperienceLevel(skillModifierData) > level) {
            skill = getSkill(S_TECH_MEK);
            level = getSkill(S_TECH_MEK).getExperienceLevel(skillModifierData);
        }
        if (hasSkill(S_TECH_AERO) && getSkill(S_TECH_AERO).getExperienceLevel(skillModifierData) > level) {
            skill = getSkill(S_TECH_AERO);
            level = getSkill(S_TECH_AERO).getExperienceLevel(skillModifierData);
        }
        if (hasSkill(S_TECH_VEHICLE) &&
                  getSkill(S_TECH_VEHICLE).getExperienceLevel(skillModifierData) > level) {
            skill = getSkill(S_TECH_VEHICLE);
            level = getSkill(S_TECH_VEHICLE).getExperienceLevel(skillModifierData);
        }
        if (hasSkill(S_TECH_BA) && getSkill(S_TECH_BA).getExperienceLevel(skillModifierData) > level) {
            skill = getSkill(S_TECH_BA);
        }
        return skill;
    }

    public boolean isTech() {
        return isTechMek() || isTechAero() || isTechMechanic() || isTechBA();
    }

    /**
     * Checks if the person is a tech, includes mektek, mechanic, aerotek, BAtek and the non-cannon "large vessel tek"
     *
     * @return true if the person is a tech
     */
    public boolean isTechExpanded() {
        return isTechMek() ||
                     isTechAero() ||
                     isTechMechanic() ||
                     isTechBA() ||
                     isTechLargeVessel();
    }

    /**
     * Determines whether this person possesses any technician skill usable for repairing, maintaining, or replacing
     * unit parts, regardless of their assigned profession or role.
     *
     * <p>Unlike {@link #isTech()} and {@link #isTechExpanded()}, which additionally require a matching tech role, this
     * check is purely skill-based. It is used where eligibility to work on a part should depend on what the person can
     * actually do rather than on their job title - for example the repair tab's technician list.</p>
     *
     * @return {@code true} if the person has at least one of {@link SkillType#getTechSkills()}; {@code false} otherwise
     *
     * @see SkillType#getTechSkills()
     */
    public boolean hasTechSkill() {
        for (String techSkillName : SkillType.getTechSkills()) {
            if (hasSkill(techSkillName)) {
                return true;
            }
        }
        return false;
    }

    public boolean isTechLargeVessel() {
        boolean hasSkill = hasSkill(S_TECH_VESSEL);
        return hasSkill && (getPrimaryRole().isVesselCrew() || getSecondaryRole().isVesselCrew());
    }

    public boolean isTechMek() {
        boolean hasSkill = hasSkill(S_TECH_MEK);
        return hasSkill && (getPrimaryRole().isMekTech() || getSecondaryRole().isMekTech());
    }

    public boolean isTechAero() {
        boolean hasSkill = hasSkill(S_TECH_AERO);
        return hasSkill && (getPrimaryRole().isAeroTek() || getSecondaryRole().isAeroTek());
    }

    public boolean isTechMechanic() {
        boolean hasSkill = hasSkill(S_TECH_VEHICLE);
        return hasSkill && (getPrimaryRole().isMechanic() || getSecondaryRole().isMechanic());
    }

    public boolean isTechBA() {
        boolean hasSkill = hasSkill(S_TECH_BA);
        return hasSkill && (getPrimaryRole().isBATech() || getSecondaryRole().isBATech());
    }

    public boolean isAstech() {
        boolean hasSkill = hasSkill(S_ASTECH);
        return hasSkill && (getPrimaryRole().isAstech() || getSecondaryRole().isAstech());
    }

    /**
     * Checks whether this character satisfies the requirements for a given personnel role.
     *
     * <p>This method verifies that the specified role matches either the character's primary or secondary role, and
     * ensures the character possesses all the required skills for that profession. If any required skill is missing, a
     * warning is logged and the method returns {@code false}.</p>
     *
     * @param role the {@link PersonnelRole} to check against this character
     *
     * @return {@code true} if the character matches the specified role and has all necessary skills; {@code false}
     *       otherwise
     *
     * @author Illiani
     * @since 0.50.07
     */
    public boolean isRole(PersonnelRole role) {
        // Does the character have the appropriate role?
        if (!role.equals(getPrimaryRole()) && !role.equals(getSecondaryRole())) {
            return false;
        }

        // Do they have the skills for that role? This should be assumed, we include the check here as a safety net.
        for (String skillName : role.getSkillsForProfession()) {
            Skill skill = getSkill(skillName);
            if (skill == null) {
                LOGGER.warn("Unable to find skill {} needed for {} profession for {}",
                      skillName,
                      role.getLabel(false),
                      getFullTitle());
                return false;
            }
        }

        // If everything checks out, return true
        return true;
    }

    /**
     * Calculates the tech availability time multiplier for tasks based on the technician's experience level and
     * administration skill.
     *
     * <p>The method considers whether administration skills should be applied to improve efficiency. If
     * administration is enabled, the multiplier is adjusted based on the technician's baseline experience level and
     * their administration skill level.</p>
     *
     * @param isTechsUseAdministration {@code true} if administration skills are considered for task calculation;
     *                                 {@code false} otherwise.
     *
     * @return the calculated time multiplier, where:
     *       <ul>
     *         <li>1.0 indicates no adjustment is applied.</li>
     *         <li>Values greater or less than 1.0 adjust task times accordingly.</li>
     *       </ul>
     */
    public double calculateTechTimeMultiplier(boolean isTechsUseAdministration) {
        final double TECH_ADMINISTRATION_MULTIPLIER = 0.05;
        final int REGULAR_EXPERIENCE_LEVEL = REGULAR.getExperienceLevel();

        if (!isTechsUseAdministration) {
            return 1.0;
        }

        double administrationMultiplier = 1.0 - (TECH_ADMINISTRATION_MULTIPLIER * REGULAR_EXPERIENCE_LEVEL);

        Skill administration = skills.getSkill(S_ADMIN);
        int experienceLevel = SkillLevel.NONE.getExperienceLevel();

        if (administration != null) {
            SkillModifierData skillModifierData = getSkillModifierData();
            experienceLevel = administration.getExperienceLevel(skillModifierData);
        }

        administrationMultiplier += experienceLevel * TECH_ADMINISTRATION_MULTIPLIER;

        return administrationMultiplier;
    }

    public boolean isAdministrator() {
        return (getPrimaryRole().isAdministrator() || getSecondaryRole().isAdministrator());
    }

    public boolean isDoctor() {
        return hasSkill(S_SURGERY) && (getPrimaryRole().isDoctor() || getSecondaryRole().isDoctor());
    }

    /**
     * Calculates the medical capacity of a doctor based on their administrative skills, and the base number of hospital
     * beds they are responsible for. If the entity represented is not a doctor, the capacity is returned as 0.
     *
     * @param doctorsUseAdministration A flag indicating whether the doctor's administrative skills should be considered
     *                                 in the calculation. If {@code true}, administrative skills are included in the
     *                                 performance multiplier adjustment. If {@code false}, {@code baseBedCount} is
     *                                 returned, instead.
     * @param baseBedCount             The base number of hospital beds assigned to the doctor. This value is adjusted
     *                                 by the calculated multiplier to determine the doctor's effective capacity.
     *
     * @return The calculated medical capacity of the doctor, as an {@link Integer} representing their ability to
     *       effectively manage hospital beds. If the entity is not a doctor, returns {@code 0}.
     */
    public int getDoctorMedicalCapacity(final boolean doctorsUseAdministration, final int baseBedCount) {
        final double DOCTOR_ADMINISTRATION_MULTIPLIER = 0.2;
        final int REGULAR_EXPERIENCE_LEVEL = REGULAR.getExperienceLevel();

        if (!isDoctor()) {
            return 0;
        }

        if (!doctorsUseAdministration) {
            return baseBedCount;
        }

        double administrationMultiplier = 1.0 - (DOCTOR_ADMINISTRATION_MULTIPLIER * REGULAR_EXPERIENCE_LEVEL);

        Skill administration = skills.getSkill(S_ADMIN);
        int experienceLevel = SkillLevel.NONE.getExperienceLevel();

        if (administration != null) {
            SkillModifierData skillModifierData = getSkillModifierData();
            experienceLevel = administration.getExperienceLevel(skillModifierData);
        }

        administrationMultiplier += experienceLevel * DOCTOR_ADMINISTRATION_MULTIPLIER;

        return (int) round(baseBedCount * administrationMultiplier);
    }

    public boolean isSupport() {
        return !isCombat();
    }

    public boolean isCombat() {
        return getPrimaryRole().isCombat() || getSecondaryRole().isCombat();
    }

    public boolean isDependent() {
        return (getPrimaryRole().isDependent() || getSecondaryRole().isDependent());
    }

    public boolean isCivilian() {
        return (getPrimaryRole().isCivilian() && getSecondaryRole().isCivilian());
    }

    public boolean isTaskOvertime(final IPartWork partWork) {
        return (partWork.getTimeLeft() > getMinutesLeft()) && (getOvertimeLeft() > 0);
    }

    public @Nullable Skill getSkillForWorkingOn(final IPartWork part) {
        final Unit unit = part.getUnit();

        // Infantry don't need techs to reload or swap out their ammo
        boolean isForConventionalInfantry = unit != null && unit.isSelfMaintainedInfantry();
        if (isForConventionalInfantry) {
            SkillType mechanicSkillType = SkillType.getType(S_TECH_VEHICLE);
            return new Skill(S_TECH_VEHICLE, mechanicSkillType.getRegularLevel(), 0);
        }

        if (part instanceof Refit) {
            return getMaintenanceOrRefitSkill(unit);
        }

        // "Use global tech skills only" campaign option: repairs are resolved with the whole-unit global technician
        // skill (Tech/Mek, Tech/Vehicle, ...) instead of the granular specialist skill, for players who prefer the
        // classic single-skill model. Fall through to the normal specialist resolution when the tech has no global
        // skill that applies, so they can still work on the part with any specialist skill they do hold.
        Skill globalSkill = getGlobalTechSkillForWorkingOn(part);
        if (globalSkill != null) {
            return globalSkill;
        }

        SkillModifierData skillModifierData = getSkillModifierData();

        // Find the best skill the tech possesses among those the part accepts. Each part reports only its most
        // appropriate skill(s) via isRightTechType, so the granular specialist skill (e.g. Technician/Weapons) is
        // preferred wherever one applies, falling back to a "global" skill (Technician/Mek, etc.) only for parts that
        // map to no more specific skill.
        Skill skill = null;
        for (String techSkillName : SkillType.getTechSkills()) {
            if (part.isRightTechType(techSkillName) && hasSkill(techSkillName)) {
                Skill candidate = getSkill(techSkillName);
                if ((skill == null) ||
                          (skill.getFinalSkillValue(skillModifierData) >
                                 candidate.getFinalSkillValue(skillModifierData))) {
                    skill = candidate;
                }
            }
        }

        if (skill != null) {
            return skill;
        }

        // If we are still here then the tech doesn't have the right skill for this part, so return the highest of any
        // tech skill they do have (they will be working out of their specialty).
        for (String techSkillName : SkillType.getTechSkills()) {
            if (hasSkill(techSkillName)) {
                Skill candidate = getSkill(techSkillName);
                if ((skill == null) ||
                          (skill.getFinalSkillValue(skillModifierData) >
                                 candidate.getFinalSkillValue(skillModifierData))) {
                    skill = candidate;
                }
            }
        }

        return skill;
    }

    public @Nullable Skill getSkillForWorkingOn(final @Nullable Unit unit) {
        if (unit == null) {
            return null;
        } else if (((unit.getEntity() instanceof Mek) ||
                          (unit.getEntity() instanceof ProtoMek) ||
                          (unit.getEntity() instanceof HandheldWeapon)) && hasSkill(S_TECH_MEK)) {
            return getSkill(S_TECH_MEK);
        } else if ((unit.getEntity() instanceof BattleArmor) && hasSkill(S_TECH_BA)) {
            return getSkill(S_TECH_BA);
        } else if (((unit.getEntity() instanceof Tank) || (unit.getEntity() instanceof AbstractBuildingEntity)
                          || unit.isConventionalInfantry()) && hasSkill(S_TECH_VEHICLE)) {
            return getSkill(S_TECH_VEHICLE);
        } else if (((unit.getEntity() instanceof Dropship) || (unit.getEntity() instanceof Jumpship)) &&
                         hasSkill(S_TECH_VESSEL)) {
            return getSkill(S_TECH_VESSEL);
        } else if ((unit.getEntity() instanceof Aero) &&
                         !(unit.getEntity() instanceof Dropship) &&
                         !(unit.getEntity() instanceof Jumpship) &&
                         hasSkill(S_TECH_AERO)) {
            return getSkill(S_TECH_AERO);
        } else {
            return null;
        }
    }

    /**
     * Determines whether this person is of the appropriate technician <em>profession</em> to maintain or refit the
     * given unit - that is, they hold the matching tech role <b>and</b> the matching global technician skill for the
     * unit's type (Meks by Mek Techs, vehicles by Mechanics, and so on).
     *
     * <p>Unlike part repair - which is resolved by specialist skill regardless of profession - whole-unit maintenance
     * and refits are gated on profession, so this uses the role-aware {@link #isTechMek()}-style predicates rather than
     * a bare skill check. Conventional infantry are self-maintaining and always qualify.</p>
     *
     * @param unit the unit to be maintained or refit
     *
     * @return {@code true} if this person may maintain or refit the unit; {@code false} otherwise
     */
    public boolean isRightTechProfessionFor(final @Nullable Unit unit) {
        if ((unit == null) || (unit.getEntity() == null)) {
            return false;
        }

        if (unit.isSelfMaintainedInfantry()) {
            return true;
        }

        final String globalSkill = getGlobalTechSkillNameFor(unit);
        if (globalSkill == null) {
            return false;
        }

        return switch (globalSkill) {
            case S_TECH_MEK -> isTechMek();
            case S_TECH_BA -> isTechBA();
            case S_TECH_VESSEL -> isTechLargeVessel();
            case S_TECH_AERO -> isTechAero();
            case S_TECH_VEHICLE -> isTechMechanic();
            default -> false;
        };
    }

    /**
     * Returns the name of the whole-unit global technician skill used to maintain or refit the given unit, based purely
     * on the unit's type - independent of any person's skills or profession. This is the single source of truth for the
     * unit-type-to-global-skill mapping used by maintenance and refit logic.
     *
     * @param unit the unit whose maintenance/refit skill type is wanted
     *
     * @return the global technician skill name (e.g. {@link SkillType#S_TECH_MEK}), or {@code null} if the unit type
     *       has no associated global technician skill
     */
    public static @Nullable String getGlobalTechSkillNameFor(final @Nullable Unit unit) {
        if ((unit == null) || (unit.getEntity() == null)) {
            return null;
        }

        final Entity entity = unit.getEntity();
        if (entity instanceof Mek || entity instanceof ProtoMek || entity instanceof HandheldWeapon) {
            return S_TECH_MEK;
        } else if (entity instanceof BattleArmor) {
            return S_TECH_BA;
        } else if (entity instanceof Dropship || entity instanceof Jumpship) {
            return S_TECH_VESSEL;
        } else if (entity instanceof Aero) {
            return S_TECH_AERO;
        } else if (entity instanceof Tank || entity instanceof AbstractBuildingEntity || entity instanceof Infantry) {
            return S_TECH_VEHICLE;
        }

        return null;
    }

    /**
     * Returns the skill this person would use to maintain or refit the given unit, or {@code null} if they are not of
     * the appropriate profession to do so.
     *
     * <p>Maintenance and refits always use the whole-unit global technician skill for the unit's type (see
     * {@link #getSkillForWorkingOn(Unit)}), never a per-part specialist skill, and require the matching profession (see
     * {@link #isRightTechProfessionFor(Unit)}).</p>
     *
     * @param unit the unit to be maintained or refit
     *
     * @return the global technician skill to use, or {@code null} if this person cannot maintain/refit the unit
     */
    public @Nullable Skill getMaintenanceOrRefitSkill(final @Nullable Unit unit) {
        if ((unit != null) && unit.isSelfMaintainedInfantry()) {
            // Conventional infantry are self-maintaining and refit automatically; mirror the stock mechanic skill used
            // for them elsewhere so downstream automatic-success handling still has a non-null skill to work with.
            final SkillType vehicleSkillType = SkillType.getType(S_TECH_VEHICLE);
            return (vehicleSkillType == null) ? null : new Skill(S_TECH_VEHICLE, vehicleSkillType.getRegularLevel(), 0);
        }

        if (!isRightTechProfessionFor(unit)) {
            return null;
        }

        return getSkillForWorkingOn(unit);
    }

    public @Nullable Skill getSkillForWorkingOn(final @Nullable String skillName) {
        if (hasSkill(skillName)) {
            return getSkill(skillName);
        } else {
            return null;
        }
    }

    /**
     * Returns the highest effective tech skill level the person possesses.
     *
     * <p>This method considers every technician skill used for part work (see {@link SkillType#getTechSkills()}).</p>
     *
     * <p>For each skill the person has, the method computes its total effective level using the active
     * {@link SkillModifierData} and returns the maximum among them. If none of the skills are present,
     * {@link SkillType#EXP_NONE} is returned.</p>
     *
     * @return the highest total tech skill level across all tech skills, or {@link SkillType#EXP_NONE} if the person
     *       has none of them.
     */
    public int getBestTechLevel() {
        SkillModifierData modifierData = getSkillModifierData();
        int bestLevel = EXP_NONE;

        for (String techSkillName : SkillType.getTechSkills()) {
            Skill skill = getSkill(techSkillName);
            if (skill != null) {
                int level = skill.getTotalSkillLevel(modifierData);
                if (level > bestLevel) {
                    bestLevel = level;
                }
            }
        }

        return bestLevel;
    }

    public boolean isRightTechTypeFor(final IPartWork part) {
        // Conventional infantry handle their own gear: getSkillForWorkingOn returns a stock Technician/Vehicle skill
        // for them regardless of the part (e.g. reloading or swapping ammo), so any tech is the right type and no
        // wrong-type penalty should apply. This mirrors the conventional-infantry short-circuit there, and in
        // particular avoids penalizing that work for parts that map to a specialist skill such as
        // InfantryWeaponPart -> Technician/Weapons.
        final Unit unit = part.getUnit();
        if (unit != null && unit.isSelfMaintainedInfantry()) {
            return true;
        }

        // "Use global tech skills only" campaign option: part repairs are resolved with the whole-unit global
        // technician skill (Tech/Mek, Tech/Vehicle, ...) rather than the granular specialist skill (see
        // getSkillForWorkingOn(IPartWork)).
        if (getGlobalTechSkillForWorkingOn(part) != null) {
            return true;
        }

        // Otherwise a tech is the right type for a part if they possess any of the tech skills the part accepts. Parts
        // report their most appropriate skill via isRightTechType, so this naturally favors specialist skills while
        // still allowing a "global" skill (Technician/Mek, etc.) for parts that map to no more specific skill.
        for (String techSkillName : SkillType.getTechSkills()) {
            if (hasSkill(techSkillName) && part.isRightTechType(techSkillName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the global technician skill this person would use on a part when the "use global tech skills only"
     * campaign option is on.
     *
     * <p>A part on a unit uses the global skill for that unit's type (see {@link #getSkillForWorkingOn(Unit)}). A
     * spare part has no unit, so the best of the global skills that fit the part's type is used (see
     * {@link SparePartTechSkills}).</p>
     *
     * @param part the part to be worked on
     *
     * @return the global skill to use, or {@code null} if the option is off or the tech has no global skill that
     *       applies
     */
    private @Nullable Skill getGlobalTechSkillForWorkingOn(final IPartWork part) {
        final Unit unit = part.getUnit();
        if (unit != null) {
            return isUsingGlobalTechSkillsOnly(unit.getCampaign()) ? getSkillForWorkingOn(unit) : null;
        }

        if ((part instanceof Part sparePart) && isUsingGlobalTechSkillsOnly(sparePart.getCampaign())) {
            return getBestSkillOf(SparePartTechSkills.getGlobalTechSkills(sparePart));
        }
        return null;
    }

    private static boolean isUsingGlobalTechSkillsOnly(@Nullable Campaign campaign) {
        return (campaign != null) && campaign.getCampaignOptions().get(CampaignOption.USE_GLOBAL_TECH_SKILLS_ONLY);
    }

    /**
     * @param skillNames the skills to choose from
     *
     * @return the best of the given skills this person holds, or {@code null} if they hold none
     */
    private @Nullable Skill getBestSkillOf(List<String> skillNames) {
        SkillModifierData skillModifierData = getSkillModifierData();
        Skill bestSkill = null;
        for (String globalSkillName : skillNames) {
            Skill candidate = getSkill(globalSkillName);
            if ((candidate != null) && ((bestSkill == null)
                  || (bestSkill.getFinalSkillValue(skillModifierData)
                            > candidate.getFinalSkillValue(skillModifierData)))) {
                bestSkill = candidate;
            }
        }
        return bestSkill;
    }

    public @Nullable UUID getDoctorId() {
        return doctorId;
    }

    /**
     * Returns this character's effective Toughness value after applying all active injury-based modifiers.
     *
     * <p>This method sums the base Toughness with the Toughness modifiers from all currently active
     * {@link InjuryEffect InjuryEffects}. Ambidextrous is explicitly ignored in this calculation, as it does not impact
     * Toughness.</p>
     *
     * @return the modified Toughness value after all applicable injury effects are applied
     *
     * @author Illiani
     * @since 0.50.10
     */
    public int getAdjustedToughness() {
        int adjustedToughness = toughness;

        // Ambidextrous is irrelevant here
        for (InjuryEffect injuryEffect : getAllActiveInjuryEffects(false, injuries)) {
            adjustedToughness += injuryEffect.getToughnessModifier();
        }

        return adjustedToughness;
    }

    /**
     * Returns this character's unmodified, base Toughness value.
     *
     * <p>This value does not include any adjustments from injury effects or other modifiers. It represents the raw
     * Toughness rating found on the character.</p>
     *
     * <p><b>Usage:</b> generally you will want to call {@link #getAdjustedToughness()} instead.</p>
     *
     * @return the character's base Toughness
     */
    public int getDirectToughness() {
        return toughness;
    }


    public void setToughness(final int toughness) {
        this.toughness = toughness;
    }

    /**
     * Returns the internal name of the armor kit this person wears, both in their machine and after they leave it. A
     * person who has been issued nothing wears {@link ArmorKitCatalog#DEFAULT_ARMOR_KIT_NAME}.
     *
     * @return the person's armor kit internal name; never {@code null}
     */
    public String getArmorKitName() {
        return armorKitName;
    }

    /**
     * The armor kit this person is meant to wear but has not yet been issued, pending a kit arriving in their local
     * stores; {@code null} once they have it or were never waiting on one. The quartermaster fulfills these as kits
     * arrive.
     *
     * @return the internal name of the awaited kit, or {@code null}
     */
    public @Nullable String getIntendedArmorKitName() {
        return intendedArmorKitName;
    }

    public void setIntendedArmorKitName(final @Nullable String intendedArmorKitName) {
        this.intendedArmorKitName = intendedArmorKitName;
    }

    public void setArmorKitName(final String armorKitName) {
        this.armorKitName = (armorKitName == null) ? ArmorKitCatalog.DEFAULT_ARMOR_KIT_NAME : armorKitName;
    }

    /**
     * The kit in this person's primary kit slot, by MegaMek internal name, or {@code null} if the slot is empty. The
     * primary slot is the one filled by the default kit of the person's primary role. A person carries at most two
     * equipment kits (see {@link #getSecondaryKitName()}), separate from their armor kit; each grants a bonus to
     * certain skill rolls (see {@code EquipmentKitCatalog}).
     *
     * @return the primary-slot kit internal name, or {@code null}
     */
    public @Nullable String getRepairKitName() {
        return repairKitName;
    }

    public void setRepairKitName(final @Nullable String repairKitName) {
        this.repairKitName = repairKitName;
    }

    /**
     * The kit in this person's secondary kit slot, by MegaMek internal name, or {@code null} if the slot is empty. The
     * secondary slot is the one filled by the default kit of the person's secondary role.
     *
     * @return the secondary-slot kit internal name, or {@code null}
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable String getSecondaryKitName() {
        return secondaryKitName;
    }

    /**
     * @author Illiani
     * @since 0.51.01
     */
    public void setSecondaryKitName(final @Nullable String secondaryKitName) {
        this.secondaryKitName = secondaryKitName;
    }

    /**
     * @param slot the kit slot to read
     *
     * @return the kit internal name in that slot, or {@code null} if it is empty
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable String getKitName(final KitSlot slot) {
        return (slot == KitSlot.PRIMARY) ? getRepairKitName() : getSecondaryKitName();
    }

    /**
     * @param slot    the kit slot to fill
     * @param kitName the kit internal name to put in it, or {@code null} to empty it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setKitName(final KitSlot slot, final @Nullable String kitName) {
        if (slot == KitSlot.PRIMARY) {
            setRepairKitName(kitName);
        } else {
            setSecondaryKitName(kitName);
        }
    }

    /**
     * @param kitInternalName the MegaMek internal name of an equipment kit
     *
     * @return {@code true} if this person carries that kit in either kit slot
     */
    public boolean hasRepairKit(final String kitInternalName) {
        return (kitInternalName != null)
                     && (kitInternalName.equals(repairKitName) || kitInternalName.equals(secondaryKitName));
    }

    /**
     * The kit this person is meant to carry in their primary slot but has not yet been issued, pending a kit arriving
     * in stores; {@code null} once they have it or were never waiting on one. The quartermaster fulfills these as kits
     * arrive.
     *
     * @return the internal name of the awaited primary-slot kit, or {@code null}
     */
    public @Nullable String getIntendedRepairKitName() {
        return intendedRepairKitName;
    }

    public void setIntendedRepairKitName(final @Nullable String intendedRepairKitName) {
        this.intendedRepairKitName = intendedRepairKitName;
    }

    /**
     * The kit this person is meant to carry in their secondary slot but has not yet been issued; {@code null} once they
     * have it or were never waiting on one.
     *
     * @return the internal name of the awaited secondary-slot kit, or {@code null}
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable String getIntendedSecondaryKitName() {
        return intendedSecondaryKitName;
    }

    /**
     * @author Illiani
     * @since 0.51.01
     */
    public void setIntendedSecondaryKitName(final @Nullable String intendedSecondaryKitName) {
        this.intendedSecondaryKitName = intendedSecondaryKitName;
    }

    /**
     * @param slot the kit slot to read
     *
     * @return the internal name of the kit awaited for that slot, or {@code null}
     *
     * @author Illiani
     * @since 0.51.01
     */
    public @Nullable String getIntendedKitName(final KitSlot slot) {
        return (slot == KitSlot.PRIMARY) ? getIntendedRepairKitName() : getIntendedSecondaryKitName();
    }

    /**
     * @param slot    the kit slot the awaited kit is for
     * @param kitName the awaited kit internal name, or {@code null} to clear it
     *
     * @author Illiani
     * @since 0.51.01
     */
    public void setIntendedKitName(final KitSlot slot, final @Nullable String kitName) {
        if (slot == KitSlot.PRIMARY) {
            setIntendedRepairKitName(kitName);
        } else {
            setIntendedSecondaryKitName(kitName);
        }
    }

    public int getAdjustedReputation(boolean isUseAgingEffects, boolean isClanCampaign, LocalDate currentDate) {
        return getAdjustedReputation(isUseAgingEffects, isClanCampaign, currentDate, false);
    }

    public int getAdjustedReputation(boolean isUseAgingEffects, boolean isClanCampaign, LocalDate currentDate,
          boolean applyPersonality) {
        int fameContribution = getAdjustedFame(isUseAgingEffects, isClanCampaign, currentDate);

        if (options.booleanOption(DONT_YOU_KNOW_WHO_I_AM)) {
            fameContribution = (int) round(fameContribution * 1.25);
        } else if (options.booleanOption(CERTIFIED_NOBODY)) {
            fameContribution = (int) round(fameContribution * 0.75);
        }

        int connectionsContribution = getAdjustedConnections(false);

        if (options.booleanOption(IMPORTANT_FRIENDS)) {
            connectionsContribution = (int) round(connectionsContribution * 1.25);
        } else if (options.booleanOption(FORGETS_TO_REPLY)) {
            connectionsContribution = (int) round(connectionsContribution * 0.75);
        }

        int criminalRecordContribution = chaosCampaignCriminalRecord;

        if (options.booleanOption(BLAMELESS)) {
            criminalRecordContribution++;
        } else if (options.booleanOption(SCAPEGOAT)) {
            criminalRecordContribution = min(0, criminalRecordContribution - 1);
        }

        int baseReputationContribution = chaosCampaignReputation;

        if (options.booleanOption(GOOD_REPUTATION)) {
            baseReputationContribution++;
        } else if (options.booleanOption(BAD_REPUTATION)) {
            baseReputationContribution--;
        }

        int personalityContribution = PersonalityController.getPersonalityValue(applyPersonality,
              getAggression(),
              getAmbition(),
              getGreed(),
              getSocial());

        return baseReputationContribution +
                     criminalRecordContribution +
                     fameContribution +
                     connectionsContribution +
                     personalityContribution;
    }

    /** Generally you will want to call {@link #getAdjustedReputation(boolean, boolean, LocalDate)} instead */
    public int getReputationDirect() {
        return chaosCampaignReputation;
    }

    public void setReputationDirect(int chaosCampaignReputation) {
        this.chaosCampaignReputation = chaosCampaignReputation;
    }

    public void changeReputation(int delta) {
        chaosCampaignReputation += delta;
    }

    public int getCriminalRecord() {
        return chaosCampaignCriminalRecord;
    }

    public void setCriminalRecord(int chaosCampaignCriminalRecord) {
        this.chaosCampaignCriminalRecord = chaosCampaignCriminalRecord;
    }

    public void changeCriminalRecord(int delta) {
        this.chaosCampaignCriminalRecord = min(0, chaosCampaignCriminalRecord + delta);
    }

    public boolean getHasGainedVeterancySPA() {
        return hasGainedVeterancySPA;
    }

    public void setHasGainedVeterancySPA(final boolean hasGainedVeterancySPA) {
        this.hasGainedVeterancySPA = hasGainedVeterancySPA;
    }


    /**
     * Returns the character's base (unadjusted) Connections value.
     *
     * <p><b>Usage:</b> Generally, you want to use {@link #getAdjustedConnections(boolean)} instead as that includes
     * additional adjustments and modifiers.</p>
     *
     * @return the character's base Connections value
     */
    public int getConnections() {
        return connections;
    }

    /**
     * Calculates and returns the character's adjusted Connections value.
     *
     * <p>If the character has burned their Connections, their Connections value is fixed as 0.</p>
     *
     * <p>If the character is suffering from an episode of Clinical Paranoia, their Connections value is fixed as
     * 0.</p>
     *
     * <p>If the character has the {@link PersonnelOptions#COMPULSION_XENOPHOBIA} SPA their Connections value is
     * decreased by 1.</p>
     *
     * <p>If the character has the {@link PersonnelOptions#ATOW_CITIZENSHIP} SPA their Connections value is
     * increased by 1.</p>
     *
     * <p>If the character has the {@link PersonnelOptions#COMPULSION_MILD_PARANOIA} SPA their Connections value is
     * reduced by 1.</p>
     *
     * <p>The Connections value is clamped within the allowed minimum and maximum range before being returned.</p>
     *
     * @param excludeTemporaryAdjustments if {@code true} temporary adjustments, such as from paranoia or connections
     *                                    burning, are excluded from the returned value
     *
     * @return the character's Connections value, clamped within the minimum and maximum limits
     *
     * @author Illiani
     * @since 0.50.07
     */
    public int getAdjustedConnections(boolean excludeTemporaryAdjustments) {
        if (!excludeTemporaryAdjustments) {
            if (burnedConnectionsEndDate != null) {
                return 0;
            }

            if (sufferingFromClinicalParanoia) {
                return 0;
            }
        }

        boolean hasXenophobia = options.booleanOption(COMPULSION_XENOPHOBIA);
        int modifiers = (hasXenophobia ? -1 : 0);

        boolean hasCitizenship = options.booleanOption(ATOW_CITIZENSHIP);
        modifiers += (hasCitizenship ? 1 : 0);

        boolean hasMildParanoia = options.booleanOption(COMPULSION_MILD_PARANOIA);
        modifiers += (hasMildParanoia ? -1 : 0);

        boolean hasInForLife = options.booleanOption(FLAW_IN_FOR_LIFE);
        modifiers += (hasInForLife ? -1 : 0);

        modifiers += getDarkSecretModifier(false);

        return clamp(connections + modifiers, CONNECTIONS.getMinimum(), CONNECTIONS.getMaximum());
    }

    public void setConnections(final int connections) {
        this.connections = clamp(connections, CONNECTIONS.getMinimum(), CONNECTIONS.getMaximum());
    }

    /**
     * Adjusts the person's Connections score by the specified amount.
     *
     * <p>The change in connections can be positive or negative, depending on the provided delta value.</p>
     *
     * @param delta The amount by which to adjust the number of connections. A positive value increases the connections,
     *              while a negative value decreases them.
     */
    public void changeConnections(final int delta) {
        int newValue = connections + delta;
        connections = clamp(newValue, CONNECTIONS.getMinimum(), CONNECTIONS.getMaximum());
    }

    public int getWealth() {
        return wealth;
    }

    public void setWealth(final int wealth) {
        this.wealth = clamp(wealth, WEALTH.getMinimum(), WEALTH.getMaximum());
    }

    /**
     * Adjusts the person's wealth by the specified amount.
     *
     * <p>The change in wealth can be positive or negative, depending on the provided delta value.</p>
     *
     * @param delta The amount by which to adjust the wealth. A positive value increases the wealth, while a negative
     *              value decreases it.
     */
    public void changeWealth(final int delta) {
        int newValue = wealth + delta;
        wealth = clamp(newValue, WEALTH.getMinimum(), WEALTH.getMaximum());
    }

    public boolean isHasPerformedExtremeExpenditure() {
        return hasPerformedExtremeExpenditure;
    }

    public void setHasPerformedExtremeExpenditure(final boolean hasPerformedExtremeExpenditure) {
        this.hasPerformedExtremeExpenditure = hasPerformedExtremeExpenditure;
    }

    /**
     * Returns the current {@link ExtraIncome} value.
     *
     * @return the {@link ExtraIncome} object representing the current extra income setting.
     *
     * @author Illiani
     * @since 0.50.10
     */
    public ExtraIncome getExtraIncome() {
        return extraIncome;
    }

    /**
     * Returns the trait level associated with the current {@link ExtraIncome}.
     *
     * @return the integer trait level for the current extra income value.
     *
     * @author Illiani
     * @since 0.50.10
     */
    public int getExtraIncomeTraitLevel() {
        return extraIncome.getTraitLevel();
    }

    /**
     * Sets the {@link ExtraIncome} value based on a specified trait level.
     *
     * <p>The trait level is clamped to the allowed range before being converted into an {@link ExtraIncome}
     * object.</p>
     *
     * @param traitLevel the integer value representing the trait level to set for extra income.
     *
     * @author Illiani
     * @since 0.50.10
     */
    public void setExtraIncomeFromTraitLevel(final int traitLevel) {
        int newExtraIncomeTraitLevel = clamp(traitLevel, EXTRA_INCOME.getMinimum(), EXTRA_INCOME.getMaximum());
        extraIncome = ExtraIncome.extraIncomeParseFromInteger(newExtraIncomeTraitLevel);
    }

    /**
     * Directly assigns an {@link ExtraIncome} object.
     *
     * @param extraIncome the {@link ExtraIncome} instance to assign.
     *
     * @author Illiani
     * @since 0.50.10
     */
    public void setExtraIncomeDirect(final ExtraIncome extraIncome) {
        this.extraIncome = extraIncome;
    }

    /**
     * Retrieves the raw fame value of the character.
     *
     * <p>This method returns the unadjusted fame value associated with the character.</p>
     *
     * <p><b>Usage:</b> If aging effects are enabled, you likely want to use
     * {@link #getAdjustedFame(boolean, boolean, LocalDate)}   instead.</p>
     *
     * @return The raw fame value.
     */
    public int getFame() {
        return fame;
    }

    /**
     * Calculates the adjusted fame value for the character based on aging effects, the current campaign type, date, and
     * rank.
     *
     * <p>This method computes the character's fame by applying age-based modifiers, which depend on factors such
     * as whether aging effects are enabled, whether the campaign is clan-specific, the character's bloodname status,
     * and their rank in the clan hierarchy. If aging effects are disabled, the fame remains unchanged.</p>
     *
     * <p><b>Usage:</b> If aging effects are disabled, the result will be equivalent to the base fame value
     * provided by {@link #getFame()}.</p>
     *
     * @param isUseAgingEffects Indicates whether aging effects should be applied to the fame calculation.
     * @param isClanCampaign    Indicates whether the current campaign is specific to a clan.
     * @param today             The current date used to calculate the character's age.
     *
     * @return The adjusted fame value, accounting for factors like age, clan campaign status, bloodname possession, and
     *       rank. If aging effects are disabled, the base fame value is returned.
     */
    public int getAdjustedFame(boolean isUseAgingEffects, boolean isClanCampaign, LocalDate today) {
        final int PATHOLOGIC_RACISM_FAME_PENALTY = -2;

        // The age-based modifier is only applied when aging effects are enabled, so avoid the age lookup entirely
        // otherwise (today may be unavailable when aging is disabled).
        int modifiers = isUseAgingEffects ?
                              getFameAgeModifier(getAge(today),
                                    isClanCampaign,
                                    !isNullOrBlank(bloodname),
                                    getRankNumeric()) :
                              0;

        boolean hasRacism = options.booleanOption(COMPULSION_RACISM);
        modifiers -= hasRacism ? 1 : 0;

        boolean hasPathologicRacism = options.booleanOption(COMPULSION_PATHOLOGIC_RACISM);
        modifiers += hasPathologicRacism ? PATHOLOGIC_RACISM_FAME_PENALTY : 0;

        boolean hasXenophobia = options.booleanOption(COMPULSION_XENOPHOBIA);
        modifiers -= hasXenophobia ? 1 : 0;

        modifiers += getDarkSecretModifier(true);

        return clamp(fame + modifiers, FAME.getMinimum(), FAME.getMaximum());
    }

    public void setFame(final int fame) {
        this.fame = clamp(fame, FAME.getMinimum(), FAME.getMaximum());
    }

    /**
     * Adjusts the person's fame by the specified amount.
     *
     * <p>The change in fame can be positive or negative, depending on the provided delta value.</p>
     *
     * @param delta The amount by which to adjust the fame. A positive value increases the fame, while a negative value
     *              decreases it.
     */
    public void changeFame(final int delta) {
        int newValue = fame + delta;
        fame = clamp(newValue, FAME.getMinimum(), FAME.getMaximum());
    }

    public int getUnlucky() {
        return unlucky;
    }

    public void setUnlucky(final int unlucky) {
        this.unlucky = clamp(unlucky, UNLUCKY.getMinimum(), UNLUCKY.getMaximum());
    }

    public void changeUnlucky(final int delta) {
        int newValue = unlucky + delta;
        unlucky = clamp(newValue, UNLUCKY.getMinimum(), UNLUCKY.getMaximum());
    }

    public int getBloodmark() {
        return bloodmark;
    }

    public void setBloodmark(final int bloodmark) {
        this.bloodmark = clamp(bloodmark, BLOODMARK.getMinimum(), BLOODMARK.getMaximum());
    }

    public void changeBloodmark(final int delta) {
        int newValue = bloodmark + delta;
        bloodmark = clamp(newValue, BLOODMARK.getMinimum(), BLOODMARK.getMaximum());
    }

    public List<LocalDate> getBloodhuntSchedule() {
        return bloodhuntSchedule;
    }

    public void addBloodhuntDate(final LocalDate date) {
        bloodhuntSchedule.add(date);
    }

    public void removeBloodhuntDate(final LocalDate date) {
        bloodhuntSchedule.remove(date);
    }

    /**
     * Retrieves the character's {@link Attributes} object containing the character's attribute scores.
     *
     * <p><b>Usage:</b> In most cases you'll want to use {@link #getAttributeScore(SkillAttribute)} instead, as that
     * will allow you to jump straight to the exact score you need.</p>
     *
     * @return the character's {@link Attributes} object.
     *
     * @since 0.50.5
     */
    public Attributes getATOWAttributes() {
        return atowAttributes;
    }

    /**
     * Updates the score for a specific skill attribute.
     *
     * <p>This method sets the provided score for the given {@link SkillAttribute}. If the attribute is
     * <code>null</code> or represents "NONE", the method logs a warning and exits without making any changes.</p>
     *
     * <p>The actual attribute score update is delegated to the underlying attribute handler.</p>
     *
     * @param attribute The {@link SkillAttribute} to be updated. Must not be {@code null} or
     *                  {@link SkillAttribute#NO_ATTRIBUTE}.
     * @param newScore  The new score to assign to the specified skill attribute.
     *
     * @author Illiani
     * @since 0.50.05
     */
    public void setAttributeScore(final SkillAttribute attribute, final int newScore) {
        if (attribute == null || attribute == SkillAttribute.NO_ATTRIBUTE) {
            LOGGER.warn("(setAttributeScore) SkillAttribute is null or NONE.");
            return;
        }

        atowAttributes.setAttributeScore(phenotype, options, attribute, newScore);
    }

    /**
     * Retrieves the score of a specified attribute.
     *
     * @param attribute the {@link SkillAttribute} to retrieve the score for.
     *
     * @return the score of the specified attribute, or {@link Attributes#DEFAULT_ATTRIBUTE_SCORE} if the attribute is
     *       {@code NONE} or {@code null}.
     *
     * @since 0.50.5
     */
    public int getAttributeScore(final SkillAttribute attribute) {
        return atowAttributes.getAdjustedAttributeScore(attribute,
              getActiveInjuryEffects(),
              options,
              ageForAttributeModifiers);
    }

    /**
     * Retrieves the maximum allowed value (cap) for the specified {@link SkillAttribute}.
     *
     * <p>If the attribute is {@code null} or marked as {@link SkillAttribute#NO_ATTRIBUTE}, a default maximum
     * attribute score is returned, and a warning is logged.</p>
     *
     * <p>For valid attributes, this method delegates to
     * {@link Attributes#getAttributeCap(Phenotype, PersonnelOptions, SkillAttribute)}.</p>
     *
     * @param attribute The {@link SkillAttribute} for which the maximum value is being retrieved. Must not be
     *                  {@code null} or {@link SkillAttribute#NO_ATTRIBUTE}.
     *
     * @return The maximum allowed value (cap) for the given attribute. Returns the default maximum value if the input
     *       attribute is invalid.
     *
     * @author Illiani
     * @since 0.50.05
     */
    public int getAttributeCap(final SkillAttribute attribute) {
        if (attribute == null || attribute.isNoAttribute()) {
            LOGGER.warn("(getAttributeCap) SkillAttribute is null or NONE.");
            return MAXIMUM_ATTRIBUTE_SCORE;
        }

        return atowAttributes.getAttributeCap(phenotype, options, attribute);
    }

    /**
     * Retrieves the modifier value for a specified skill attribute. Equivalent to
     * <code>Skill.getIndividualAttributeModifier(person.getAttributeScore(attribute))</code>.
     *
     * @param attribute the skill attribute for which the modifier is to be calculated; if the attribute is null or
     *                  represents "none", a warning is logged and the method returns 0
     *
     * @return the calculated modifier value for the provided skill attribute, or 0 if the attribute is null or "none"
     *
     * @author Illiani
     * @since 0.51.00
     */
    public int getAttributeModifier(final SkillAttribute attribute) {
        if (attribute == null || attribute.isNoAttribute()) {
            LOGGER.warn("(getAttributeModifier) SkillAttribute is null or NONE.");
            return 0;
        }

        return atowAttributes.getAttributeModifier(attribute,
              getActiveInjuryEffects(),
              options,
              ageForAttributeModifiers);
    }

    /**
     * Sets the character's {@link Attributes} object which contains their ATOW Attribute scores.
     *
     * <p><b>Usage:</b> This completely wipes the character's attribute scores and is likely not the method you're
     * looking for. Consider{@link #changeAttributeScore(SkillAttribute, int)} if you just want to increment or
     * decrement a specific attribute by a certain value.</p>
     *
     * @param atowAttributes the {@link Attributes} object to set.
     *
     * @since 0.50.5
     */
    public void setATOWAttributes(final Attributes atowAttributes) {
        this.atowAttributes = atowAttributes;
    }

    /**
     * Modifies the score of a specified skill attribute by a given delta value.
     *
     * <p>This method adjusts the current score of the provided {@link SkillAttribute} by adding the specified delta
     * to it. If the attribute is {@code null} or {@link SkillAttribute#NO_ATTRIBUTE}, a warning is logged, and the
     * method exits without making any changes.</p>
     *
     * <p>The new score is computed as the sum of the current score and the delta, and it is passed
     * to {@link Attributes#setAttributeScore(Phenotype, PersonnelOptions, SkillAttribute, int)} to ensure it compiles
     * with the character's minimum and maximum attribute score values.</p>
     *
     * @param attribute The {@link SkillAttribute} whose score is to be modified. Must not be <code>null</code>.
     * @param delta     The value to add to the current score of the specified skill attribute.
     *
     * @author Illiani
     * @since 0.50.05
     */
    public void changeAttributeScore(final SkillAttribute attribute, final int delta) {
        if (attribute == null || attribute.isNoAttribute()) {
            LOGGER.warn("(changeAttributeScore) SkillAttribute is null or NONE.");
            return;
        }

        int current = atowAttributes.getBaseAttributeScore(attribute);
        int newScore = current + delta;

        setAttributeScore(attribute, newScore);
    }

    public void resetSkillTypes() {
        skills.getSkills().forEach(Skill::updateType);
    }

    public int getNTasks() {
        return nTasks;
    }

    public void setNTasks(final int nTasks) {
        this.nTasks = nTasks;
    }

    public void changeNTasks(int delta) {
        nTasks += delta;
    }

    /**
     * @deprecated use {@link #getPersonalLog()} instead.
     */
    @Deprecated(forRemoval = true, since = "0.50.5")
    public List<LogEntry> getPersonnelLog() {
        return getPersonalLog();
    }

    public List<LogEntry> getPersonalLog() {
        personnelLog.sort(Comparator.comparing(LogEntry::getDate));
        return personnelLog;
    }

    public List<LogEntry> getMedicalLog() {
        medicalLog.sort(Comparator.comparing(LogEntry::getDate));
        return medicalLog;
    }

    public List<LogEntry> getPatientLog() {
        patientLog.sort(Comparator.comparing(LogEntry::getDate));
        return patientLog;
    }

    public List<LogEntry> getScenarioLog() {
        scenarioLog.sort(Comparator.comparing(LogEntry::getDate));
        return scenarioLog;
    }

    public List<LogEntry> getAssignmentLog() {
        assignmentLog.sort(Comparator.comparing(LogEntry::getDate));
        return assignmentLog;
    }

    public List<LogEntry> getPerformanceLog() {
        performanceLog.sort(Comparator.comparing(LogEntry::getDate));
        return performanceLog;
    }

    /**
     * @deprecated use {@link #addPersonalLogEntry(LogEntry)} instead.
     */
    @Deprecated(forRemoval = true, since = "0.50.5")
    public void addLogEntry(final LogEntry entry) {
        addPersonalLogEntry(entry);
    }

    public void addPersonalLogEntry(final LogEntry entry) {
        personnelLog.add(entry);
    }

    public void addMedicalLogEntry(final LogEntry entry) {
        medicalLog.add(entry);
    }

    public void addPatientLogEntry(final LogEntry entry) {
        patientLog.add(entry);
    }

    public void addScenarioLogEntry(final LogEntry entry) {
        scenarioLog.add(entry);
    }

    public void addAssignmentLogEntry(final LogEntry entry) {
        assignmentLog.add(entry);
    }

    public void addPerformanceLogEntry(final LogEntry entry) {
        performanceLog.add(entry);
    }

    // region injuries

    /**
     * All methods below are for the Advanced Medical option
     */

    public List<Injury> getInjuries() {
        return new ArrayList<>(injuries);
    }

    public Set<InjuryType> getActiveInjuryTypes() {
        Set<InjuryType> activeInjuryTypes = new HashSet<>();

        for (Injury injury : injuries) {
            activeInjuryTypes.add(injury.getType());
        }

        return activeInjuryTypes;
    }

    public List<InjuryEffect> getActiveInjuryEffects() {
        boolean isAmbidextrous = options.booleanOption(ATOW_AMBIDEXTROUS);
        return AdvancedMedicalAlternate.getAllActiveInjuryEffects(isAmbidextrous, injuries);
    }

    /**
     * Calculates the total injury severity based on the hits and the severity of individual injuries.
     *
     * <p>The method combines the base hit count with the cumulative severity of all injuries by iterating through
     * the list of injuries and adding their respective hit values.</p>
     *
     * @return the total injury severity as an integer
     */
    public int getTotalInjurySeverity() {
        int totalSeverity = hits; // Normal hits should be included here
        for (Injury injury : injuries) {
            totalSeverity += injury.getHits();
        }

        return totalSeverity;
    }

    /**
     * Calculates a severity score for this person based on current hits and non-permanent injuries.
     *
     * <p>The returned value starts with the person's current {@code hits} value, then adds the hit contribution from
     * each injury that is <em>not</em> permanent. Permanent injuries are intentionally excluded from this
     * calculation.</p>
     *
     * @return the total severity score, consisting of {@code hits} plus the sum of {@link Injury#getHits()} for all
     *       non-permanent injuries
     *
     * @author Illiani
     * @since 0.50.11
     */
    public int getNonPermanentInjurySeverity() {
        int totalSeverity = hits;
        for (Injury injury : injuries) {
            if (!injury.isPermanent()) {
                totalSeverity += injury.getHits();
            }
        }

        return totalSeverity;
    }

    public List<Injury> getPermanentInjuries() {
        return injuries.stream().filter(Injury::isPermanent).collect(Collectors.toList());
    }

    public List<Injury> getProstheticInjuries() {
        return injuries.stream()
                     .filter(i -> i.getSubType().isPermanentModification())
                     .collect(Collectors.toList());
    }

    public List<Injury> getNonProstheticInjuries() {
        return injuries.stream()
                     .filter(i -> !i.getSubType().isPermanentModification())
                     .collect(Collectors.toList());
    }

    public boolean hasProstheticInjuryNoImplant(BodyLocation location) {
        for (Injury injury : getInjuriesByLocation(location)) {
            if (injury.getSubType().isProsthetic()) {
                return true;
            }
        }
        return false;
    }

    public List<Injury> getNonPermanentInjuries() {
        return injuries.stream()
                     .filter(i -> !i.isPermanent())
                     .collect(Collectors.toList());
    }

    /**
     * Removes all non-prosthetic injuries from this person.
     *
     * <p>Any injury whose subtype does <em>not</em> identify as a prosthetic is removed via
     * {@link #removeInjury(Injury, LocalDate)}. Prosthetic injuries are left intact. If removal results in the person
     * having no remaining injuries, the assigned {@code doctorId} is cleared.</p>
     *
     * <p>After modifications are complete, a {@link PersonChangedEvent} is fired to notify the campaign of the
     * update.</p>
     *
     * @author Illiani
     * @since 0.50.10
     */
    public void clearInjuriesExcludingProsthetics(LocalDate today) {
        for (Injury injury : new ArrayList<>(injuries)) {
            clearSpecificInjury(today, injury);
        }

        if (injuries.isEmpty()) {
            doctorId = null;
        }

        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    private void clearSpecificInjury(LocalDate today, Injury injury) {
        InjurySubType injurySubType = injury.getSubType();
        if (!injurySubType.isPermanentModification()) {
            removeInjury(injury, today);
        }
    }

    /**
     * Removes all prosthetic-related injuries from this person.
     *
     * <p>Any injury whose subtype identifies as a prosthetic is removed via {@link #removeInjury(Injury, LocalDate)}.
     * Non-prosthetic injuries remain untouched. If removal results in the person having no remaining injuries, the
     * assigned {@code doctorId} is cleared.</p>
     *
     * <p>After modifications are complete, a {@link PersonChangedEvent} is fired to notify the campaign of the
     * update.</p>
     *
     * @author Illiani
     * @since 0.50.10
     */
    public void clearProstheticInjuries(LocalDate today) {
        for (Injury injury : new ArrayList<>(injuries)) {
            InjurySubType injurySubType = injury.getSubType();
            if (injurySubType.isPermanentModification()) {
                removeInjury(injury, today);
            }
        }

        if (injuries.isEmpty()) {
            doctorId = null;
        }

        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    public void removeInjury(final Injury injury, final LocalDate today) {
        final Set<PortraitImplantKind> implantsBefore = BuiltPortraitGenerator.getInstalledImplants(this);
        injuries.remove(injury);

        // We need to make sure we also remove any associated abilities and implants
        AdvancedMedicalAlternate.removeAssociatedInjuryOptions(injury, injuries, options);
        BuiltPortraitGenerator.changeImplants(this, implantsBefore, BuiltPortraitGenerator.getInstalledImplants(this));

        InjuryType type = injury.getType();
        InjurySubType subType = injury.getSubType();
        if (subType.isCanonDisease()) {
            addCanonDiseaseInoculation(type.getSimpleName());
            MedicalLogger.specificAntibodies(this, today, type.getSimpleName());
        }

        MekHQ.triggerEvent(new PersonChangedEvent(this));
    }

    public boolean hasPlanetaryInoculation(String planetId) {
        return planetaryInoculations.contains(planetId);
    }

    public void addPlanetaryInoculation(String planetId) {
        if (!hasPlanetaryInoculation(planetId)) {
            planetaryInoculations.add(planetId);
        }
    }

    public boolean hasCanonDiseaseInoculation(String injuryTypeKey) {
        return canonDiseaseInoculations.contains(injuryTypeKey);
    }

    public void addCanonDiseaseInoculation(String injuryKey) {
        if (!hasCanonDiseaseInoculation(injuryKey)) {
            canonDiseaseInoculations.add(injuryKey);
        }
    }

    public void diagnose(final Campaign campaign, final int hits) {
        InjuryUtil.resolveAfterCombat(campaign, this, hits);
        InjuryUtil.resolveCombatDamage(campaign, this, hits);
        setHits(0);
    }

    public int getAbilityTimeModifier(final Campaign campaign) {
        int modifier = 100;
        if (campaign.getCampaignOptions().get(CampaignOption.USE_TOUGHNESS)) {
            if (getAdjustedToughness() == 1) {
                modifier -= 10;
            }
            if (getAdjustedToughness() > 1) {
                modifier -= 15;
            }
        } // TODO: Fully implement this for advanced healing

        if (getOptions().booleanOption(OptionsConstants.MISC_PAIN_RESISTANCE)) {
            modifier -= 15;
        } else if (getOptions().booleanOption(OptionsConstants.MISC_IRON_MAN)) {
            modifier -= 10;
        }

        return modifier;
    }

    public boolean hasInjury(final BodyLocation location) {
        return getInjuryByLocation(location) != null;
    }

    /**
     * Determines whether this entity has any non-permanent injuries that require medical attention.
     *
     * @return {@code true} if there is at least one non-permanent injury present; {@code false} otherwise
     */
    public boolean needsAMFixing() {
        boolean ignorePermanentInjuries = true;
        return hasInjuries(ignorePermanentInjuries);
    }

    /**
     * Calculates the total injury modifier for the pilot, based on the character's injuries and ambidextrous trait (if
     * present). This modifier can apply to either piloting or gunnery checks depending on the input parameter.
     *
     * <p>This method examines all injuries and their associated modifiers, distinguishing between left-side and
     * right-side injuries if the character is ambidextrous, and the injury implies a missing body location. If the
     * character is not ambidextrous, all modifiers are considered uniformly.</p>
     *
     * <p>The method performs the following steps:</p>
     * <ul>
     *    <li>If the character is ambidextrous and the injury implies a missing location:
     *        <ul>
     *            <li>Classifies injuries into left-side or right-side based on their body location.</li>
     *            <li>Adds associated modifiers to separate lists for left-side and right-side injuries.</li>
     *            <li>If injuries are only present on one side, the modifiers for the opposite side are removed.</li>
     *        </ul>
     *    </li>
     *    <li>If the character is not ambidextrous or the injury does not imply a missing body location all modifiers
     *    from all injuries are included without distinguishing between left and right sides.</li>
     * </ul>
     *
     * <p>After processing the injuries, the method calculates the total injury modifier by summing up the relevant
     * modifier values, taking into account whether the modifier applies to piloting or gunnery checks.</p>
     *
     * @param isPiloting A boolean value indicating whether the modifier calculation is for piloting checks
     *                   ({@code true}) or gunnery checks ({@code false}).
     *
     * @return The total injury modifier calculated from the character's injuries, specific to piloting or gunnery.
     *
     * @author Illiani
     * @since 0.50.05
     */
    public int getInjuryModifiers(boolean isPiloting) {
        boolean isAmbidextrous = options.booleanOption(ATOW_AMBIDEXTROUS);

        List<Modifier> leftSideModifiers = new ArrayList<>();
        List<Modifier> rightSideModifiers = new ArrayList<>();

        List<Modifier> allModifiers = new ArrayList<>();
        for (Injury injury : injuries) {
            boolean isLeftSide = false;
            boolean isRightSide = false;
            if (isAmbidextrous && injury.getType().impliesMissingLocation()) {
                BodyLocation location = injury.getLocation();
                if (location.isLimb()) {
                    if (location == BodyLocation.LEFT_ARM || location == BodyLocation.LEFT_HAND) {
                        isLeftSide = true;
                    } else if (location == BodyLocation.RIGHT_ARM || location == BodyLocation.RIGHT_HAND) {
                        isRightSide = true;
                    }
                }
            }

            for (Modifier modifier : injury.getModifiers()) {
                if (isAmbidextrous) {
                    if (isLeftSide) {
                        leftSideModifiers.add(modifier);
                    }

                    if (isRightSide) {
                        rightSideModifiers.add(modifier);
                    }
                }

                allModifiers.add(modifier);
            }
        }

        if (isAmbidextrous) {
            if (leftSideModifiers.isEmpty() && !rightSideModifiers.isEmpty()) {
                allModifiers.removeAll(rightSideModifiers);
            }

            if (rightSideModifiers.isEmpty() && !leftSideModifiers.isEmpty()) {
                allModifiers.removeAll(leftSideModifiers);
            }
        }

        return Modifier.calcTotalModifier(allModifiers.stream(),
              isPiloting ? ModifierValue.PILOTING : ModifierValue.GUNNERY);
    }

    /**
     * Determines whether the person has any injuries, possibly filtering by permanence.
     *
     * <ul>
     *     <li>If {@code permanentCheck} is {@code false}, this method returns {@code true} if the person has any
     *     recorded injuries with remaining recovery time greater than zero.</li>
     *     <li>If {@code permanentCheck} is {@code true}, it will return {@code true} only if the person has at least
     *     one injury that is non-permanent and has remaining recovery time greater than zero. Otherwise, it returns
     *     {@code false}.</li>
     * </ul>
     *
     * @param permanentCheck if {@code true}, only injuries that are not permanent or have time remaining are
     *                       considered; if {@code false}, any injury will be counted
     *
     * @return {@code true} if the person has injuries matching the specified criteria; {@code false} otherwise
     */
    public boolean hasInjuries(final boolean permanentCheck) {
        for (Injury injury : injuries) {
            if (injury.isPermanent() && permanentCheck) {
                continue;
            }

            if (injury.getTime() > 0) {
                return true;
            }
        }

        return false;
    }

    /**
     * Determines whether the character has any permanent, non-prosthetic injuries.
     *
     * <p>If {@code isUseAlternateAdvancedMedical} is {@code true} we check whether the character has
     * non-prosthetic permanent injuries. Otherwise we use legacy testing that just checks for permanent injuries.</p>
     *
     * @return Returns {@code true} if the character has no non-permanent injuries, has at least one permanent injury,
     *       and that injury is not a permanent modification, such as an implant.
     *
     * @author Illiani
     * @since 0.51.0
     */
    public boolean hasNonProstheticPermanentInjuries(boolean isUseAlternateAdvancedMedical) {
        if (isUseAlternateAdvancedMedical) {
            if (getNonPermanentInjurySeverity() > 0) {
                return false;
            }

            ArrayList<Injury> relevantInjuries = new ArrayList<>(injuries);
            relevantInjuries.removeAll(getProstheticInjuries());

            return !relevantInjuries.isEmpty();
        }

        return !injuries.isEmpty() &&
                     injuries.stream().noneMatch(injury -> !injury.isPermanent() || (injury.getTime() > 0));
    }

    public List<Injury> getInjuriesByLocation(final BodyLocation location) {
        return injuries.stream().filter(injury -> (injury.getLocation() == location)).collect(Collectors.toList());
    }

    // Returns only the first injury in a location
    public @Nullable Injury getInjuryByLocation(final BodyLocation location) {
        return injuries.stream().filter(injury -> (injury.getLocation() == location)).findFirst().orElse(null);
    }

    public void addInjury(final Injury injury) {
        final Set<PortraitImplantKind> implantsBefore = BuiltPortraitGenerator.getInstalledImplants(this);
        injuries.add(Objects.requireNonNull(injury));
        BuiltPortraitGenerator.changeImplants(this, implantsBefore, BuiltPortraitGenerator.getInstalledImplants(this));
        if (getUnit() != null) {
            getUnit().resetPilotAndEntity();
        }
    }
    // endregion injuries

    /* For use by Against the Bot Employee Turnover rolls */
    public int getOriginalUnitWeight() {
        return originalUnitWeight;
    }

    public void setOriginalUnitWeight(final int originalUnitWeight) {
        this.originalUnitWeight = originalUnitWeight;
    }

    public int getOriginalUnitTech() {
        return originalUnitTech;
    }

    public void setOriginalUnitTech(final int originalUnitTech) {
        this.originalUnitTech = originalUnitTech;
    }

    public UUID getOriginalUnitId() {
        return originalUnitId;
    }

    public void setOriginalUnitId(final UUID originalUnitId) {
        this.originalUnitId = originalUnitId;
    }

    public void setOriginalUnit(final Unit unit) {
        if (unit == null) {
            originalUnitId = null;
            originalUnitTech = 0;
            originalUnitWeight = 0;

            return;
        }

        originalUnitId = unit.getId();

        if (unit.getEntity().isClan()) {
            originalUnitTech = TECH_CLAN;
        } else if (unit.getEntity().getTechLevel() > TechConstants.T_INTRO_BOX_SET) {
            originalUnitTech = TECH_IS2;
        } else {
            originalUnitTech = TECH_IS1;
        }

        originalUnitWeight = unit.getEntity().getWeightClass();
    }

    /**
     * This is used to get the number of shares the person has
     *
     * @param campaign     the campaign the person is a part of
     * @param sharesForAll true if all combat and support personnel have shares, otherwise false if just MekWarriors
     *                     have shares
     *
     * @return the number of shares the person has
     */
    public int getNumShares(final Campaign campaign, final boolean sharesForAll) {
        if (!getStatus().isActive() ||
                  !getPrisonerStatus().isFree() ||
                  (!sharesForAll && !hasRole(PersonnelRole.MEKWARRIOR))) {
            return 0;
        }
        int shares = 1;
        if (isFounder()) {
            shares++;
        }
        shares += max(-1,
              getExperienceLevel(campaign.getCampaignOptions(),
                    campaign.getPlayerForce().isClanForce(),
                    campaign.getLocalDate(),
                    false,
                    true) - 2);

        if (getRank().isOfficer()) {
            final Profession profession = Profession.getProfessionFromPersonnelRole(getPrimaryRole());
            int rankOrder = getRankSystem().getOfficerCut();
            while ((rankOrder <= getRankNumeric()) && (rankOrder < Rank.RC_NUM)) {
                Rank rank = getRankSystem().getRanks().get(rankOrder);
                if (!rank.isEmpty(profession)) {
                    shares++;
                }
                rankOrder++;
            }
        }

        if (getOriginalUnitWeight() >= 1) {
            shares++;
        }

        if (getOriginalUnitWeight() >= 3) {
            shares++;
        }
        shares += getOriginalUnitTech();

        return shares;
    }

    public boolean isEngineer() {
        return engineer;
    }

    public void setEngineer(final boolean engineer) {
        this.engineer = engineer;
    }

    /**
     * @param campaign the campaign to get the ransom value based on
     *
     * @return the ransom value of this individual Useful for prisoner who you want to ransom or hand off to your
     *       employer in an AtB context
     */
    public Money getRansomValue(final Campaign campaign) {
        // MekWarriors and aero pilots are worth more than the other types of scrubs
        return (getPrimaryRole().isMekWarriorGrouping() || getPrimaryRole().isAerospacePilot() ?
                      MEKWARRIOR_AERO_RANSOM_VALUES :
                      OTHER_RANSOM_VALUES).get(getExperienceLevel(campaign.getCampaignOptions(),
              campaign.getPlayerForce().isClanForce(),
              campaign.getLocalDate(),
              false,
              true));
    }

    @Override
    public @Nonnull LocationNode getLocationNode() {
        return locationNode;
    }

    @Override
    public java.util.Set<Person> fetchPersonnelAtLocation() {
        return java.util.Set.of(this);
    }

    public List<Skill> getInProgressSkills() {
        Collection<Skill> allTrainedSkills = skills.getSkills();
        List<Skill> inProgressSkills = new ArrayList<>();

        for (Skill skill : allTrainedSkills) {
            if (skill.getXpProgress() > 0) {
                inProgressSkills.add(skill);
            }
        }

        inProgressSkills.sort(Comparator.comparing(s -> s.getType().getName()));

        return inProgressSkills;
    }

    public static class PersonUnitRef extends Unit {
        private PersonUnitRef(final UUID id) {
            setId(id);
        }
    }

    public void fixReferences(final Campaign campaign) {
        if (unit instanceof PersonUnitRef) {
            final UUID id = unit.getId();
            unit = campaign.getUnit(id);
            if (unit == null) {
                LOGGER.error("Person {} ('{}') references missing unit {}", getId(), getFullName(), id);
            }
        }

        for (int ii = techUnits.size() - 1; ii >= 0; --ii) {
            final Unit techUnit = techUnits.get(ii);
            if (techUnit instanceof PersonUnitRef) {
                final Unit realUnit = campaign.getUnit(techUnit.getId());
                if (realUnit != null) {
                    techUnits.set(ii, realUnit);
                } else {
                    LOGGER.error("Person {} ('{}') techs missing unit {}", getId(), getFullName(), techUnit.getId());
                    techUnits.remove(ii);
                }
            }
        }
    }

    /**
     * Generates the loyalty modifier for a given loyalty score.
     *
     * @param loyalty the person's loyalty score
     */
    public int getLoyaltyModifier(int loyalty) {
        if (loyalty < 1) {
            loyalty = 1;
        }

        return switch (loyalty) {
            case 1, 2, 3 -> 3;
            case 4 -> 2;
            case 5, 6 -> 1;
            case 7, 8, 9, 10, 11, 12, 13, 14 -> 0;
            case 15, 16 -> -1;
            case 17 -> -2;
            default -> -3;
        };
    }

    /**
     * Calculates the experience cost multiplier based on reasoning.
     *
     * <p>If reasoning adjustment is not enabled, the multiplier is 1 (no effect).</p>
     *
     * <p>Otherwise, the multiplier is determined by the reasoning score, where each point adjusts the cost by 2.5%.
     * A neutral reasoning score (resulting in a modifier of 0) will also return a multiplier of 1.</p>
     *
     * @param useReasoningXpCostMultiplier a {@link Boolean} indicating whether to apply the reasoning-based adjustment
     *                                     to the experience cost.
     *
     * @return the experience cost multiplier: - `1` if reasoning adjustment is disabled or {@link Reasoning} is
     *       neutral. - A value adjusted by the formula `1 - (score * 0.025)` otherwise.
     */
    public double getReasoningXpCostMultiplier(final boolean useReasoningXpCostMultiplier) {
        Reasoning reasoning = getReasoning();

        if (!useReasoningXpCostMultiplier || reasoning.isAverageType()) {
            return 1;
        }

        double reasoningMultiplier = 0.025; // each rank in Reasoning should adjust costs by 2.5%

        int score = reasoning.getReasoningScore();
        double modifier = score * reasoningMultiplier;

        if (modifier == 0) { // neutral reasoning
            return 1;
        } else {
            return 1 - modifier;
        }
    }

    /**
     * Removes all skills from the collection that match the specified subtype.
     *
     * <p>Iterates safely over the current list of skills, removing each skill whose type corresponds to the given
     * {@link SkillSubType}.</p>
     *
     * @param subType the {@code SkillSubType} to remove from the collection
     *
     * @author Illiani
     * @since 0.50.06
     */
    public void removeAllSkillsOfSubType(SkillSubType subType) {
        // We make an iteration safe list so we can easily remove skills during the loop
        List<Skill> allSkills = new ArrayList<>(skills.getSkills());
        for (Skill skill : allSkills) {
            SkillType skillType = skill.getType();

            if (skillType.isSubTypeOf(subType)) {
                removeSkill(skillType.getName());
            }
        }
    }

    public void updateTimeData(LocalDate today) {
        boolean updateRecruitment = recruitment == null;
        boolean updateLastRankChange = lastRankChangeDate == null;

        // Nothing to update
        if (!updateRecruitment && !updateLastRankChange) {
            return;
        }

        if (isEmployed()) {
            LocalDate estimatedJoinDate = null;
            for (LogEntry logEntry : getPersonalLog()) {
                if (estimatedJoinDate == null) {
                    // If by some nightmare there is no Joined date just use the first entry.
                    estimatedJoinDate = logEntry.getDate();
                }
                if (logEntry.getDesc().startsWith("Joined ") ||
                          logEntry.getDesc().startsWith("Freed ") ||
                          logEntry.getDesc().startsWith("Promoted ") ||
                          logEntry.getDesc().startsWith("Demoted ")) {
                    estimatedJoinDate = logEntry.getDate();
                    break;
                }
            }

            if (estimatedJoinDate != null) {
                if (updateRecruitment) {
                    recruitment = estimatedJoinDate;
                }
                if (updateLastRankChange) {
                    lastRankChangeDate = estimatedJoinDate;
                }
                return;
            }

            if (joinedCampaign != null) {
                if (updateRecruitment) {
                    recruitment = null;
                }
                if (updateLastRankChange) {
                    lastRankChangeDate = null;
                }
                recruitment = joinedCampaign;
                return;
            }

            recruitment = today;
        }
    }

    /**
     * Resolves a gambling compulsion for the current person and adjusts their wealth accordingly.
     *
     * <p>If the person has the gambling compulsion option enabled, this method performs a d6 roll to determine
     * whether wealth is gained, lost, or unchanged, and formats the result as a localized string with appropriate
     * styling. If the gambling compulsion option is not present, the method returns an empty string.</p>
     *
     * <p>On a roll of 6, the person's wealth increases; on a roll of 4 or 5, it remains unchanged; and on a roll of
     * 1, 2, or 3, the person's wealth decreases.</p>
     *
     * @return a formatted localized result {@link String} reflecting the outcome, or an empty {@link String} if not
     *       applicable
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String gambleWealth() {
        boolean hasGamblingCompulsion = options.booleanOption(COMPULSION_GAMBLING);
        if (!hasGamblingCompulsion) {
            return "";
        }

        String key;
        String color;

        int roll = d6();
        switch (roll) {
            case 4, 5 -> {
                key = "neutral";
                color = getWarningColor();
            }
            case 6 -> {
                changeWealth(1);
                key = "success";
                color = getPositiveColor();
            }
            default -> { // 1, 2, 3
                changeWealth(-1);
                key = "failure";
                color = getNegativeColor();
            }
        }

        return String.format(resources.getString("gambling." + key), getHyperlinkedFullTitle(),
              spanOpeningWithCustomColor(color), CLOSING_SPAN_TAG, wealth);
    }

    /**
     * Processes the effects of discontinuation syndrome.
     *
     * <p>This method applies the symptoms and risks associated with compulsive addiction discontinuation, adjusted
     * by campaign options and current conditions:</p>
     *
     * <ul>
     *   <li>If Advanced Medical is available, {@link InjuryTypes#DISCONTINUATION_SYNDROME} is added; otherwise, Hits
     *   are incremented.</li>
     *   <li>If Fatigue is enabled, the character's Fatigue level increases.</li>
     *   <li>If the number of injuries or cumulative hits exceeds a defined threshold, the entity's status is changed
     *   to {@link PersonnelStatus#MEDICAL_COMPLICATIONS} (killed).</li>
     * </ul>
     *
     * @param campaign                the active {@link Campaign} in which the discontinuation syndrome is processed
     * @param useAdvancedMedical      {@code true} if Advanced Medical is enabled
     * @param isUseAltAdvancedMedical {@code true} if Alt Advanced Medical is enabled
     * @param useFatigue              {@code true} if Fatigue should be increased
     * @param fatigueRate             the user-defined rate at which fatigue is gained
     * @param hasCompulsionAddiction  specifies if the character has the {@link PersonnelOptions#COMPULSION_ADDICTION}
     *                                Flaw.
     * @param failedWillpowerCheck    {@code true} if the character failed the check to resist their compulsion
     *
     * @author Illiani
     * @since 0.50.07
     */
    public void processDiscontinuationSyndrome(Campaign campaign, boolean useAdvancedMedical,
          boolean isUseAltAdvancedMedical, boolean useFatigue, int fatigueRate,
          // These boolean are here to ensure that we only ever pass in valid personnel
          boolean hasCompulsionAddiction, boolean failedWillpowerCheck) {
        final int FATIGUE_INCREASE = 2;

        if (hasCompulsionAddiction && failedWillpowerCheck) {
            if (useAdvancedMedical) {
                Injury injury;
                if (isUseAltAdvancedMedical &&
                          // These injury types don't stack
                          !AdvancedMedicalAlternate.hasInjuryOfType(injuries,
                                AlternateInjuries.DISCONTINUATION_SYNDROME)) {
                    injury = AlternateInjuries.DISCONTINUATION_SYNDROME.newInjury(campaign, this, GENERIC, 1);
                } else {
                    injury = InjuryTypes.DISCONTINUATION_SYNDROME.newInjury(campaign, this, INTERNAL, 1);
                }

                if (injury != null) {
                    addInjury(injury);
                }
            } else {
                hits++;
            }

            if (useFatigue) {
                changeFatigue(FATIGUE_INCREASE * fatigueRate);
            }

            int severity = getTotalInjurySeverity();
            if (severity >= DEATH) {
                changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.MEDICAL_COMPLICATIONS);
            }
        }
    }

    /**
     * Processes the effects of crippling flashbacks.
     *
     * <p>If the personnel has flashbacks and fails a willpower check, this method determines the outcome:</p>
     * <ul>
     *     <li>If advanced medical care is available, a new injury related to crippling flashbacks is added.</li>
     *     <li>Otherwise, the personnel takes additional damage (hits).</li>
     * </ul>
     *
     * <p>If the number of injuries or hits exceeds a predefined threshold, the character's status is updated to
     * {@link PersonnelStatus#MEDICAL_COMPLICATIONS} (killed).</p>
     *
     * @param campaign                The current campaign context.
     * @param useAdvancedMedical      {@code true} if advanced medical care is enabled
     * @param isUseAltAdvancedMedical {@code true} if advanced medical's alt mode is enabled
     * @param hasFlashbacks           {@code true} if the personnel is suffering from flashbacks.
     * @param failedWillpowerCheck    {@code true} if the personnel failed their willpower check due to flashbacks.
     *
     * @author Illiani
     * @since 0.50.07
     */
    public void processCripplingFlashbacks(Campaign campaign, boolean useAdvancedMedical,
          boolean isUseAltAdvancedMedical,
          // These boolean are here to ensure that we only ever pass in valid personnel
          boolean hasFlashbacks, boolean failedWillpowerCheck) {

        if (hasFlashbacks && failedWillpowerCheck) {
            if (useAdvancedMedical) {
                Injury injury;
                if (isUseAltAdvancedMedical &&
                          // These injury types don't stack
                          !AdvancedMedicalAlternate.hasInjuryOfType(injuries, AlternateInjuries.CRIPPLING_FLASHBACKS)) {
                    injury = AlternateInjuries.CRIPPLING_FLASHBACKS.newInjury(campaign, this, GENERIC, 1);
                } else {
                    injury = InjuryTypes.CRIPPLING_FLASHBACKS.newInjury(campaign, this, INTERNAL, 1);
                }
                addInjury(injury);
            } else {
                hits += 1;
            }

            if (!isUseAltAdvancedMedical && getTotalInjurySeverity() >= DEATH) {
                changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.MEDICAL_COMPLICATIONS);
            }
        }
    }

    /**
     * Processes the occurrence of a split personality event.
     *
     * <p>If the subject has split personality and fails a willpower check, an alternative personality is generated
     * (if needed), the personality is switched, and a description of the resulting personality is written using the
     * {@link PersonalityController}.</p>
     *
     * @param hasSplitPersonality  {@code true} if the subject is susceptible to having a split personality
     * @param failedWillpowerCheck {@code true} if the subject failed the willpower check prompting the split
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String processSplitPersonality(boolean hasSplitPersonality, boolean failedWillpowerCheck) {
        if (hasSplitPersonality && failedWillpowerCheck) {
            String originalName = getHyperlinkedFullTitle();

            if (isNullOrBlank(storedGivenName)) {
                generateAlternativePersonality();
            }

            switchPersonality();
            PersonalityController.writePersonalityDescription(this);

            return String.format(resources.getString("compulsion.personalityChange"), originalName,
                  spanOpeningWithCustomColor(getWarningColor()), CLOSING_SPAN_TAG, getFullTitle());
        }

        return "";
    }

    /**
     * Generates an alternative set of personality attributes (name, faction, traits) for the character.
     *
     * <p>This involves selecting a new faction of origin, generating a new name based on the faction, and creating a
     * set of alternative personality characteristics.</p>
     *
     * @author Illiani
     * @since 0.50.07
     */
    private void generateAlternativePersonality() {
        Faction chosenFaction = generateSplitPersonalityOriginFaction();
        generateSplitPersonalityName(chosenFaction);
        generateSplitPersonalityPersonalityCharacteristics();
        storedLoyalty = d6(3);
    }

    /**
     * Generates alternative personality traits and applies them to the stored split personality profile.
     *
     * <p>Traits are randomly selected from {@link Aggression}, {@link Ambition}, {@link Greed}, and {@link Social},
     * with potential for up to four traits total. Additional characteristics such as a {@link PersonalityQuirk} trait
     * and {@link Reasoning} characteristics are randomly determined and stored.</p>
     *
     * @author Illiani
     * @see PersonalityController#generatePersonality(Person)
     * @since 0.50.07
     */
    private void generateSplitPersonalityPersonalityCharacteristics() {
        setStoredAggression(Aggression.NONE);
        setStoredAmbition(Ambition.NONE);
        setStoredGreed(Greed.NONE);
        setStoredSocial(Social.NONE);
        setStoredReasoning(Reasoning.AVERAGE);
        setStoredPersonalityQuirk(PersonalityQuirk.NONE);

        // Then we generate a new personality
        List<PersonalityTraitType> possibleTraits = new ArrayList<>();
        possibleTraits.add(PersonalityTraitType.AGGRESSION);
        possibleTraits.add(PersonalityTraitType.AMBITION);
        possibleTraits.add(PersonalityTraitType.GREED);
        possibleTraits.add(PersonalityTraitType.SOCIAL);
        possibleTraits.add(PersonalityTraitType.PERSONALITY_QUIRK);

        int iterations = 2;

        while (iterations != 0 && !possibleTraits.isEmpty()) {
            PersonalityTraitType pickedTrait = ObjectUtility.getRandomItem(possibleTraits);
            possibleTraits.remove(pickedTrait);
            iterations--;

            switch (pickedTrait) {
                case AGGRESSION -> {
                    String traitIndex = getTraitIndex(Aggression.MAJOR_TRAITS_START_INDEX);
                    setStoredAggression(Aggression.fromString(traitIndex));
                    setStoredAggressionDescriptionIndex(randomInt(Aggression.MAXIMUM_VARIATIONS));
                }
                case AMBITION -> {
                    String traitIndex = getTraitIndex(Ambition.MAJOR_TRAITS_START_INDEX);
                    setStoredAmbition(Ambition.fromString(traitIndex));
                    setStoredAmbitionDescriptionIndex(randomInt(Ambition.MAXIMUM_VARIATIONS));
                }
                case GREED -> {
                    String traitIndex = getTraitIndex(Greed.MAJOR_TRAITS_START_INDEX);
                    setStoredGreed(Greed.fromString(traitIndex));
                    setStoredGreedDescriptionIndex(randomInt(Greed.MAXIMUM_VARIATIONS));
                }
                case SOCIAL -> {
                    String traitIndex = getTraitIndex(Social.MAJOR_TRAITS_START_INDEX);
                    setStoredSocial(Social.fromString(traitIndex));
                    setStoredSocialDescriptionIndex(randomInt(Social.MAXIMUM_VARIATIONS));
                }
                case PERSONALITY_QUIRK -> {
                    int traitRoll = randomInt(PersonalityQuirk.values().length) + 1;
                    String traitIndex = String.valueOf(traitRoll);
                    setStoredPersonalityQuirk(PersonalityQuirk.fromString(traitIndex));
                    setStoredPersonalityQuirkDescriptionIndex(randomInt(PersonalityQuirk.MAXIMUM_VARIATIONS));
                }
                default -> {}
            }
        }

        // Always generate Reasoning
        int reasoningRoll = randomInt(8346);
        storedReasoning = generateReasoning(reasoningRoll);
    }

    /**
     * Generates a new split personality name based on the provided faction.
     *
     * <p>Uses the random name generator to assign a given name and surname appropriate to the gender, personnel
     * type, and the supplied faction's short name; stores the results.</p>
     *
     * @param chosenFaction the {@link Faction} selected as the origin of the split personality
     *
     * @author Illiani
     * @since 0.50.07
     */
    private void generateSplitPersonalityName(Faction chosenFaction) {
        RandomNameGenerator.getInstance().generate(gender, clanPersonnel, chosenFaction.getShortName());

        String[] name = RandomNameGenerator.getInstance().generateGivenNameSurnameSplit(gender,
              clanPersonnel,
              chosenFaction.getShortName());
        storedGivenName = name[0];
        storedSurname = name[1];
    }

    /**
     * Randomly selects and returns a new faction to be used as the origin for a split personality.
     *
     * <p>Considers all active factions at the time of the subject's birthday, applying faction- and
     * personnel-specific constraints, then randomly chooses one and stores it.</p>
     *
     * @return the chosen {@link Faction} for the split personality's origin
     *
     * @author Illiani
     * @since 0.50.07
     */
    private Faction generateSplitPersonalityOriginFaction() {
        Set<Faction> possibleNewFaction = new HashSet<>();
        Collection<Faction> allActiveFactions = Factions.getInstance().getActiveFactions(birthday);
        for (Faction faction : allActiveFactions) {
            if (faction.isClan() &&
                      birthday.isBefore(BATTLE_OF_TUKAYYID) &&
                      !clanPersonnel) {
                continue;
            }
            possibleNewFaction.add(faction);
        }

        Faction chosenFaction = ObjectUtility.getRandomItem(possibleNewFaction);
        storedOriginFaction = chosenFaction;
        return chosenFaction;
    }

    /**
     * Switches the primary and stored personality attributes of the subject.
     *
     * <p>This method exchanges all major personal attributes, such as name, loyalty, origin faction, personality
     * traits, and their associated descriptions, between the primary and split personality profiles.</p>
     *
     * @author Illiani
     * @since 0.50.07
     */
    void switchPersonality() {
        String transitionaryGivenName = givenName;
        setGivenName(storedGivenName);
        storedGivenName = transitionaryGivenName;

        String transitionarySurname = surname;
        setSurname(storedSurname);
        storedSurname = transitionarySurname;

        int transitionaryLoyalty = loyalty;
        loyalty = storedLoyalty;
        storedLoyalty = transitionaryLoyalty;

        Faction transitionaryOriginFaction = originFaction;
        originFaction = storedOriginFaction;
        storedOriginFaction = transitionaryOriginFaction;

        Aggression transitionaryAggression = aggression;
        aggression = storedAggression;
        storedAggression = transitionaryAggression;

        int transitionaryAggressionDescriptionIndex = aggressionDescriptionIndex;
        aggressionDescriptionIndex = storedAggressionDescriptionIndex;
        storedAggressionDescriptionIndex = transitionaryAggressionDescriptionIndex;

        Ambition transitionaryAmbition = ambition;
        ambition = storedAmbition;
        storedAmbition = transitionaryAmbition;

        int transitionaryAmbitionDescriptionIndex = ambitionDescriptionIndex;
        ambitionDescriptionIndex = storedAmbitionDescriptionIndex;
        storedAmbitionDescriptionIndex = transitionaryAmbitionDescriptionIndex;

        Greed transitionaryGreed = greed;
        greed = storedGreed;
        storedGreed = transitionaryGreed;

        int transitionaryGreedDescriptionIndex = greedDescriptionIndex;
        greedDescriptionIndex = storedGreedDescriptionIndex;
        storedGreedDescriptionIndex = transitionaryGreedDescriptionIndex;

        Social transitionarySocial = social;
        social = storedSocial;
        storedSocial = transitionarySocial;

        int transitionarySocialDescriptionIndex = socialDescriptionIndex;
        socialDescriptionIndex = storedSocialDescriptionIndex;
        storedSocialDescriptionIndex = transitionarySocialDescriptionIndex;

        PersonalityQuirk transitionaryPersonalityQuirk = personalityQuirk;
        personalityQuirk = storedPersonalityQuirk;
        storedPersonalityQuirk = transitionaryPersonalityQuirk;

        int transitionaryPersonalityQuirkDescriptionIndex = personalityQuirkDescriptionIndex;
        personalityQuirkDescriptionIndex = storedPersonalityQuirkDescriptionIndex;
        storedPersonalityQuirkDescriptionIndex = transitionaryPersonalityQuirkDescriptionIndex;

        Reasoning transitionaryReasoning = reasoning;
        reasoning = storedReasoning;
        storedReasoning = transitionaryReasoning;
    }

    /**
     * Processes the effects of childlike regression on the character, applying injuries or health complications based
     * on specified conditions.
     *
     * <p>If the character has childlike regression and fails a willpower check, the method will apply either an
     * injury (using advanced medical rules) or increment the number of "hits" (using basic rules). If the total number
     * of injuries or hits exceeds a defined threshold, the personnel status is changed to indicate medical
     * complications (killed).</p>
     *
     * @param campaign                the {@link Campaign} context in which the effects are processed
     * @param useAdvancedMedical      {@code true} to use advanced medical injury processing
     * @param isUseAltAdvancedMedical {@code true} if advanced medical's alt mode is enabled
     * @param hasRegression           {@code true} if the character is affected by childlike regression
     * @param failedWillpowerCheck    {@code true} if the character failed their willpower check
     */
    public String processChildlikeRegression(Campaign campaign, boolean useAdvancedMedical,
          boolean isUseAltAdvancedMedical,
          // These boolean are here to ensure that we only ever pass in valid personnel
          boolean hasRegression, boolean failedWillpowerCheck) {

        if (hasRegression && failedWillpowerCheck) {
            if (useAdvancedMedical) {
                Injury injury;
                if (isUseAltAdvancedMedical &&
                          // These injury types don't stack
                          !AdvancedMedicalAlternate.hasInjuryOfType(injuries, AlternateInjuries.CHILDLIKE_REGRESSION)) {
                    injury = AlternateInjuries.CHILDLIKE_REGRESSION.newInjury(campaign, this, GENERIC, 1);
                } else {
                    injury = InjuryTypes.CHILDLIKE_REGRESSION.newInjury(campaign, this, INTERNAL, 1);
                }
                addInjury(injury);
            } else {
                hits += 1;
            }

            if (!isUseAltAdvancedMedical && getTotalInjurySeverity() >= DEATH) {
                changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.MEDICAL_COMPLICATIONS);
            }

            return String.format(resources.getString("compulsion.regression"), getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(getWarningColor()), CLOSING_SPAN_TAG);
        }

        return "";
    }

    /**
     * Processes a potential catatonia episode fthe character, applying relevant effects and status changes.
     *
     * <p>If both {@code hasCatatonia} and {@code failedWillpowerCheck} are {@code true}, this method applies an
     * injury if advanced medical is used, or increments physical trauma otherwise. If the total number of injuries or
     * trauma exceeds a predefined death threshold, the person's status is changed to indicate medical complications. In
     * either case, the method returns a formatted string describing the catatonia episode. If the conditions are not
     * met, it returns an empty string.</p>
     *
     * @param campaign                the current campaign context
     * @param useAdvancedMedical      {@code true} to use advanced medical rules, {@code false} otherwise
     * @param isUseAltAdvancedMedical {@code true} to use alt advanced medical rules, {@code false} otherwise
     * @param hasCatatonia            {@code true} if the person is suffering from catatonia
     * @param failedWillpowerCheck    {@code true} if the person failed their willpower check
     *
     * @return description of the resulting catatonia episode, or an empty string if no episode occurred
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String processCatatonia(Campaign campaign, boolean useAdvancedMedical, boolean isUseAltAdvancedMedical,
          // These boolean are here to ensure that we only ever pass in valid personnel
          boolean hasCatatonia, boolean failedWillpowerCheck) {
        if (hasCatatonia && failedWillpowerCheck) {
            if (useAdvancedMedical) {
                Injury injury;
                if (isUseAltAdvancedMedical &&
                          // These injury types don't stack
                          !AdvancedMedicalAlternate.hasInjuryOfType(injuries, AlternateInjuries.CATATONIA)) {
                    injury = AlternateInjuries.CATATONIA.newInjury(campaign, this, GENERIC, 1);
                } else {
                    injury = InjuryTypes.CATATONIA.newInjury(campaign, this, INTERNAL, 1);
                }
                addInjury(injury);
            } else {
                hits += 1;
            }

            if (!isUseAltAdvancedMedical && getTotalInjurySeverity() >= DEATH) {
                changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.MEDICAL_COMPLICATIONS);
            }

            return String.format(resources.getString("compulsion.catatonia"), getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(getNegativeColor()), CLOSING_SPAN_TAG);
        }

        return "";
    }

    /**
     * Processes the effects of "confusion" for a personnel based on their mental state.
     *
     * <p>If the personnel has both "madness confusion" and has failed a willpower check, applies random damage
     * (injury or hit points depending on the medical system in use), and changes their status to medical complications
     * if the number of injuries or hits exceeds a set threshold.</p>
     *
     * <p>Returns a formatted warning message describing the confusion compulsion, or an empty string if no action
     * was taken.</p>
     *
     * @param campaign                The current campaign instance, used for logging and state updates.
     * @param useAdvancedMedical      Whether the advanced medical system should be used.
     * @param isUseAltAdvancedMedical {@code true} to use alt advanced medical rules, {@code false} otherwise
     * @param hasMadnessConfusion     Indicates if the personnel is afflicted with madness-induced confusion.
     * @param failedWillpowerCheck    Indicates if the required willpower check was failed.
     *
     * @return A formatted string with the confusion compulsion warning, or an empty string if not applicable.
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String processConfusion(Campaign campaign, boolean useAdvancedMedical, boolean isUseAltAdvancedMedical,
          // These boolean are here to ensure that we only ever pass in valid personnel
          boolean hasMadnessConfusion, boolean failedWillpowerCheck) {
        if (hasMadnessConfusion && failedWillpowerCheck) {
            if (isUseAltAdvancedMedical) {
                Injury injury = AlternateInjuries.TERRIBLE_BRUISES.newInjury(campaign, this, GENERIC, 1);
                addInjury(injury);
            } else if (useAdvancedMedical) {
                InjuryUtil.resolveCombatDamage(campaign, this, 1);
            } else {
                hits++;
            }

            if (!isUseAltAdvancedMedical && getTotalInjurySeverity() >= DEATH) {
                changeStatus(campaign, campaign.getLocalDate(), PersonnelStatus.MEDICAL_COMPLICATIONS);
            }

            return String.format(resources.getString("compulsion.confusion"), getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(getWarningColor()), CLOSING_SPAN_TAG);
        }

        return "";
    }


    /**
     * Processes the effects of a berserker frenzy event for a character, potentially injuring themselves and other
     * victims.
     *
     * <p>If the character has the berserker trait and fails a willpower check, this method determines who is
     * affected by the frenzy (including the character and other victims depending on deployment). Each affected person
     * may receive one or two wounds, applied either as advanced medical injuries or as simple hit increments.</p>
     *
     * <p>If the number of injuries or hits for any victim exceeds a defined threshold, the status for that person
     * is updated to reflect medical complications (for the berserker) or homicide (for other victims). A formatted
     * message describing the frenzy is returned.</p>
     *
     * @param campaign             the campaign context used for looking up personnel, applying wounds, and updating
     *                             statuses
     * @param useAdvancedMedical   if {@code true}, applies wounds using the advanced medical system; otherwise,
     *                             increments hits directly
     * @param hasBerserker         if {@code true}, indicates the character is capable of berserker frenzy
     * @param failedWillpowerCheck if {@code true}, indicates the character failed their willpower check to resist
     *                             frenzy
     *
     * @return a formatted message describing the frenzy if one occurs, or an empty string if there is no effect
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String processBerserkerFrenzy(Campaign campaign, boolean useAdvancedMedical,
          // These boolean are here to ensure that we only ever pass in valid personnel
          boolean hasBerserker, boolean failedWillpowerCheck) {

        if (hasBerserker && failedWillpowerCheck) {
            if (randomInt(4) != 0) { // the character was restrained before they could do harm
                return String.format(resources.getString("compulsion.berserker.restrained"), getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(getWarningColor()), CLOSING_SPAN_TAG);
            }

            LocalDate today = campaign.getLocalDate();
            Set<Person> victims = new HashSet<>();
            List<Person> allActivePersonnel = campaign.getPlayerForce()
                                                    .getHumanResources()
                                                    .getActivePersonnel(true, true);

            if (isDeployed() && unit != null) {
                getLocalVictims(today, allActivePersonnel, victims);
            } else {
                getNonDeployedVictims(today, allActivePersonnel, victims);
            }

            // The berserker hurts themselves
            victims.add(this);

            boolean isUseAltAdvancedMedical = campaign.getCampaignOptions()
                                                    .get(CampaignOption.USE_ALTERNATIVE_ADVANCED_MEDICAL);
            for (Person victim : victims) {
                if (useAdvancedMedical) {
                    if (isUseAltAdvancedMedical) {
                        Injury injury = AlternateInjuries.TERRIBLE_BRUISES.newInjury(campaign, this, GENERIC, 1);
                        addInjury(injury);
                    } else {
                        InjuryUtil.resolveCombatDamage(campaign, victim, 1);
                    }
                } else {
                    int currentHits = victim.getHits();
                    victim.setHits(currentHits + 1);
                }

                if (!isUseAltAdvancedMedical && getTotalInjurySeverity() >= DEATH) {
                    victim.changeStatus(campaign, campaign.getLocalDate(), victim.equals(this) ?
                                                                                 PersonnelStatus.MEDICAL_COMPLICATIONS :
                                                                                 PersonnelStatus.HOMICIDE);
                }
            }

            return String.format(resources.getString("compulsion.berserker.normal"), getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(getNegativeColor()), CLOSING_SPAN_TAG);
        }

        return "";
    }

    /**
     * Determines whether a personnel member is suffering from clinical paranoia based on their condition and willpower
     * check, and returns a formatted warning message if applicable.
     *
     * <p>If both {@code hasClinicalParanoia} and {@code failedWillpowerCheck} are {@code true}, this method sets the
     * internal state indicating the member is suffering from clinical paranoia and returns a warning message.
     * Otherwise, it resets the state and returns an empty string.</p>
     *
     * @param hasClinicalParanoia  {@code true} if the personnel member has the clinical paranoia condition
     * @param failedWillpowerCheck {@code true} if the personnel member failed their willpower check
     *
     * @return A formatted warning message if clinical paranoia applies, or an empty string otherwise
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String processClinicalParanoia(
          // These boolean are here to ensure that we only ever pass in valid personnel
          boolean hasClinicalParanoia, boolean failedWillpowerCheck) {
        if (hasClinicalParanoia && failedWillpowerCheck) {
            sufferingFromClinicalParanoia = true;
            return String.format(resources.getString("compulsion.clinicalParanoia"), getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(getWarningColor()), CLOSING_SPAN_TAG);
        }

        sufferingFromClinicalParanoia = false;
        return "";
    }

    /**
     * Processes a hysteria episode for the character.
     *
     * <p>If both {@code hasHysteria} and {@code failedWillpowerCheck} are {@code true}, this method randomly
     * determines (via die roll) which type of episode occurs: berserker frenzy, confusion, or clinical paranoia. The
     * appropriate episode handler is called, and its result returned as a description string. When the episode is not
     * paranoia, any paranoia flag is cleared. Otherwise, if the conditions are not met, returns an empty string.</p>
     *
     * @param campaign              the current campaign context
     * @param useAdvancedMedical    {@code true} to use advanced medical rules, {@code false} otherwise
     * @param useAltAdvancedMedical {@code true} to use alternate advanced medical rules, {@code false} otherwise
     * @param hasHysteria           {@code true} if the person is suffering from hysteria
     * @param failedWillpowerCheck  {@code true} if the person failed their willpower check
     *
     * @return description of the resulting episode, or an empty string if no episode occurred
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String processHysteria(Campaign campaign, boolean useAdvancedMedical, boolean useAltAdvancedMedical,
          // These boolean are here to ensure that we only ever pass in valid personnel
          boolean hasHysteria, boolean failedWillpowerCheck) {

        if (hasHysteria && failedWillpowerCheck) {
            int roll = d6(1);
            String report = switch (roll) {
                case 1, 2 -> processBerserkerFrenzy(campaign, useAdvancedMedical, true, true);
                case 3, 4 -> processConfusion(campaign, useAdvancedMedical, useAltAdvancedMedical, true, true);
                case 5, 6 -> processClinicalParanoia(true, true);
                default -> throw new IllegalStateException("Unexpected value: " + roll);
            };

            // Reset paranoia
            if (roll < 5) {
                sufferingFromClinicalParanoia = false;
            }

            return report;
        }

        return "";
    }

    /**
     * Selects random victims from the list of all active, non-deployed personnel and adds them to the provided set of
     * victims.
     *
     * <p>The number of victims selected is determined by a single six-sided die roll. For each count, a random
     * non-deployed person is chosen from the available pool and added to the victims set. Once chosen, a victim will
     * not be selected again.</p>
     *
     * @param today              The current in-game date, used to determine if a potential victim is a child (so they
     *                           can be excluded)
     * @param allActivePersonnel the list of all active personnel, including both deployed and non-deployed
     * @param victims            the set to which randomly selected non-deployed victims will be added
     *
     * @author Illiani
     * @since 0.50.07
     */
    private void getNonDeployedVictims(LocalDate today, List<Person> allActivePersonnel, Set<Person> victims) {
        Set<Person> potentialVictims = new HashSet<>();

        for (Person bystander : allActivePersonnel) {
            if (bystander.isChild(today) || bystander.isDeployed()) {
                continue;
            }

            potentialVictims.add(bystander);
        }

        potentialVictims.remove(this);

        int roll = d6(1);
        for (int i = 0; i < roll; ++i) {
            if (potentialVictims.isEmpty()) {
                break;
            }

            Person victim = ObjectUtility.getRandomItem(potentialVictims);
            potentialVictims.remove(victim);
            victims.add(victim);
        }
    }

    /**
     * Selects random victims from deployed personnel who are in the same scenario as the caller and adds them to the
     * provided set of victims.
     *
     * <p>Only personnel currently deployed in the same scenario (as determined by matching scenario IDs) are
     * eligible to be selected. The number of victims chosen is based on a single six-sided die roll. For each count, a
     * random eligible person is added to the victims set; once chosen, a victim will not be selected again.</p>
     *
     * @param today              The current in-game date, used to determine if a potential victim is a child (so they
     *                           can be excluded)
     * @param allActivePersonnel the list of all active personnel, including both deployed and non-deployed
     * @param victims            the set to which randomly selected victims from the same scenario will be added
     *
     * @author Illiani
     * @since 0.50.07
     */
    private void getLocalVictims(LocalDate today, List<Person> allActivePersonnel, Set<Person> victims) {
        Set<Person> potentialVictims = new HashSet<>();

        int scenarioId = unit.getScenarioId();
        for (Person bystander : allActivePersonnel) {
            if (bystander.isChild(today)) {
                continue;
            }

            Unit bystanderUnit = bystander.getUnit();
            if (bystanderUnit != null) {
                if (scenarioId == bystanderUnit.getScenarioId()) {
                    potentialVictims.add(bystander);
                }
            }
        }

        potentialVictims.remove(this);

        int roll = d6(1);
        for (int i = 0; i < roll; ++i) {
            if (potentialVictims.isEmpty()) {
                break;
            }

            Person victim = ObjectUtility.getRandomItem(potentialVictims);
            potentialVictims.remove(victim);
            victims.add(victim);
        }
    }

    /**
     * Determines whether a character's dark secret is revealed based on a die roll, configured modifiers, and campaign
     * options.
     *
     * <p>If the character does not have a dark secret, an empty string is returned. Otherwise, a target number is
     * assembled using base and optional modifiers, and a 2d6 roll is made.</p>
     *
     * <p>If the roll meets or exceeds the target, the dark secret is revealed, relevant state is updated, and a
     * formatted report message is returned (with content and styling based on the severity of the secret).</p>
     *
     * <p>If the secret is not revealed, returns an empty string.</p>
     *
     * @param hasDarkSecret {@code true} if the character has a dark secret. Should be the return value of
     *                      {@link #hasDarkSecret()}
     * @param forceReveal   {@code true} if the reveal should be forced without a die roll.
     *
     * @return a formatted HTML string with the reveal message if the secret is revealed, or an empty string otherwise
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String isDarkSecretRevealed(boolean hasDarkSecret, boolean forceReveal) {
        // This boolean is here to ensure that we only ever pass in valid personnel
        if (!hasDarkSecret || darkSecretRevealed) {
            return "";
        } else {
            final int BASE_TARGET_NUMBER = 10;
            final int ALTERNATE_ID_MODIFIER = 2;

            TargetRoll targetRoll = new TargetRoll();
            targetRoll.addModifier(BASE_TARGET_NUMBER, "BASE_TARGET_NUMBER");

            if (options.booleanOption(ATOW_ALTERNATE_ID)) {
                targetRoll.addModifier(ALTERNATE_ID_MODIFIER, "ALTERNATE_ID_MODIFIER");
            }

            int roll = d6(2);
            int targetNumber = targetRoll.getValue();

            LOGGER.info("Dark Secret reveal roll for {}: {} vs. target number: {}", getFullTitle(), roll, targetNumber);

            boolean isDarkSecretRevealed = forceReveal || (roll >= targetNumber);

            String report = "";
            if (isDarkSecretRevealed) {
                LOGGER.info("Dark Secret revealed for {}!", getFullTitle());
                darkSecretRevealed = true;

                String dialogKey = "darkSecret.revealed.";
                String color = getWarningColor();
                if (options.booleanOption(DARK_SECRET_TRIVIAL)) {
                    dialogKey += "trivial";
                } else if (options.booleanOption(DARK_SECRET_SIGNIFICANT)) {
                    dialogKey += "significant";
                } else if (options.booleanOption(DARK_SECRET_MAJOR)) {
                    dialogKey += "major";
                    color = getNegativeColor();
                } else if (options.booleanOption(DARK_SECRET_SEVERE)) {
                    dialogKey += "severe";
                    color = getNegativeColor();
                } else {
                    dialogKey += "extreme";
                    color = getNegativeColor();
                }

                report = String.format(resources.getString(dialogKey), spanOpeningWithCustomColor(color),
                      CLOSING_SPAN_TAG, getHyperlinkedFullTitle());
            }

            return report;
        }
    }

    /**
     * Determines whether any dark secret options are enabled for this entity.
     *
     * @return {@code true} if the entity has any dark secret SPA enabled; {@code false} otherwise
     *
     * @author Illiani
     * @since 0.50.07
     */
    public boolean hasDarkSecret() {
        return options.booleanOption(DARK_SECRET_TRIVIAL)
                     || options.booleanOption(DARK_SECRET_SIGNIFICANT)
                     || options.booleanOption(DARK_SECRET_MAJOR)
                     || options.booleanOption(DARK_SECRET_SEVERE)
                     || options.booleanOption(DARK_SECRET_EXTREME);
    }

    /**
     * Calculates the modifier associated with a character's Dark Secret.
     *
     * <p>If the dark secret is not revealed and the character does not have a dark secret, the modifier is 0.
     * Otherwise, returns a value based on enabled options and the type of modifier requested (fame or other).</p>
     *
     * @param isFame {@code true} to retrieve the Fame modifier; {@code false} to retrieve the Connections modifier.
     *
     * @return the appropriate Dark Secret modifier, or 0 if no relevant option is enabled or the secret is not
     *       present/revealed.
     *
     * @author Illiani
     * @since 0.50.07
     */
    public int getDarkSecretModifier(final boolean isFame) {
        // Only apply modifiers if the character has a dark secret AND it is revealed; otherwise, return 0
        if (!darkSecretRevealed || !hasDarkSecret()) {
            return 0;
        }

        // If the dark secret is revealed, calculate the appropriate modifier
        for (Map.Entry<String, int[]> entry : DARK_SECRET_MODIFIERS.entrySet()) {
            if (options.booleanOption(entry.getKey())) {
                return isFame ? entry.getValue()[0] : entry.getValue()[1];
            }
        }

        return 0;
    }

    /**
     * Reestablishes connections if the cooldown has expired.
     *
     * <p>If burned connections exist and the specified date is after the cooldown period, this method clears the
     * burned connections state and returns a formatted message  indicating that connections have been
     * reestablished.</p>
     *
     * @param today the current date to check against the cooldown period
     *
     * @return a formatted message if connections are reestablished, or an empty string if not
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String checkForConnectionsReestablishContact(LocalDate today) {
        if (burnedConnectionsEndDate != null && burnedConnectionsEndDate.isBefore(today)) {
            burnedConnectionsEndDate = null;

            return String.format(resources.getString("connections.reestablished"), getHyperlinkedFullTitle(),
                  spanOpeningWithCustomColor(getPositiveColor()), CLOSING_SPAN_TAG);
        }
        return "";
    }

    /**
     * Attempts to generate wealth using connections for the given date and campaign finances.
     *
     * <p>Only commanders with active connections are eligible. If successful, a random roll is made to determine if
     * wealth is generated, which is then added to the provided finances. Returns a formatted message if a wealth gain
     * occurs, or an empty string if no wealth is generated.</p>
     *
     * @param today            the current date for the wealth check
     * @param campaignFinances the finances object in which to credit any gained wealth
     *
     * @return a formatted message if wealth is gained, or an empty string if not
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String performConnectionsWealthCheck(LocalDate today, Finances campaignFinances) {
        // Non-commanders can't use their connections to generate wealth
        if (!commander) {
            return "";
        }

        if (burnedConnectionsEndDate != null) {
            LOGGER.info("Connections burned for {} unable to gain Connections wealth", getFullTitle());
            return "";
        }

        int adjustedConnections = getAdjustedConnections(false);
        ConnectionsLevel connectionsLevel = ConnectionsLevel.parseConnectionsLevelFromInt(adjustedConnections);

        if (!ConnectionsLevel.CONNECTIONS_ZERO.equals(connectionsLevel)) {
            Money donation = connectionsLevel.getWealth();
            if (donation.isPositive()) {
                int roll = d6(2);
                LOGGER.info("Rolling to use connections to gain money {} {} vs. {}", getFullTitle(), roll,
                      CONNECTIONS_TARGET_NUMBER);
                if (roll >= CONNECTIONS_TARGET_NUMBER) {
                    campaignFinances.credit(TransactionType.WEALTH, today, donation,
                          resources.getString("connections.transaction"));
                    return String.format(resources.getString("connections.wealth"), getHyperlinkedFullTitle(),
                          spanOpeningWithCustomColor(getPositiveColor()), CLOSING_SPAN_TAG, donation.toAmountString());
                }
            } else {
                LOGGER.info("Connections too low to generate Wealth");
            }
        }

        return "";
    }

    /**
     * Checks if there is a chance for the connections to be burned on the given date.
     *
     * <p>If the person has non-zero connections, a burn roll is performed. If the roll is equal to or below the burn
     * chance, the connections are burned for a random number of months starting from the given date. Returns a
     * formatted message if connections are burned, or an empty string otherwise.</p>
     *
     * @param today the current date to perform the burn check
     *
     * @return a formatted message if connections are burned, or an empty string if not
     *
     * @author Illiani
     * @since 0.50.07
     */
    public String checkForBurnedContacts(LocalDate today) {
        int adjustedConnections = getAdjustedConnections(false);
        ConnectionsLevel connectionsLevel = ConnectionsLevel.parseConnectionsLevelFromInt(adjustedConnections);

        if (!ConnectionsLevel.CONNECTIONS_ZERO.equals(connectionsLevel)) {
            int roll = d6(2);
            int burnChance = connectionsLevel.getBurnChance();
            LOGGER.info("Rolling to burn connections for {} {} vs. {}", getFullTitle(), roll, burnChance);
            if (roll <= connectionsLevel.getBurnChance()) {
                burnedConnectionsEndDate = today.plusMonths(d6(1));
                return String.format(resources.getString("connections.burned"), getHyperlinkedFullTitle(),
                      spanOpeningWithCustomColor(getNegativeColor()), CLOSING_SPAN_TAG);
            }
        }
        return "";
    }

    /**
     * Checks whether the character should lose the Illiterate flaw.
     *
     * <p>If the Illiterate flaw is not currently active, this method returns immediately. Otherwise, it inspects the
     * character's Languages skill. If the character has no Languages skill, the flaw remains.</p>
     *
     * <p>If the character's base Languages skill level is greater than or equal to
     * {@code ILLITERACY_LANGUAGES_THRESHOLD}, the Illiterate flaw is removed by setting its option value to
     * {@code false}.</p>
     *
     * @author Illiani
     * @since 0.50.10
     */
    public void checkForIlliterateRemoval() {
        if (!options.booleanOption(FLAW_ILLITERATE)) {
            return;
        }

        Skill languages = skills.getSkill(S_LANGUAGES);
        if (languages == null) {
            return;
        }

        int baseLevel = languages.getLevel();
        if (baseLevel >= ILLITERACY_LANGUAGES_THRESHOLD) {
            options.getOption(FLAW_ILLITERATE).setValue(false);
        }
    }

    /**
     * Retrieves skill modifier data for this person with default settings.
     *
     * <p>This is a convenience method that calls {@link #getSkillModifierData(boolean)} with exclude injury effects
     * disabled.</p>
     *
     * @return a {@link SkillModifierData} object containing the calculated skill modifiers
     *
     * @author Illiani
     * @since 0.50.10
     */
    public SkillModifierData getSkillModifierData() {
        return getSkillModifierData(false);
    }

    /**
     * Gets skill modifier data for this person without fame adjustments.
     *
     * <p>This is a convenience method that returns skill modifier data with:</p>
     * <ul>
     *   <li>Personnel options (character traits and abilities)</li>
     *   <li>Attributes (physical and mental stats)</li>
     *   <li>Active injury effects (considering ambidextrous trait)</li>
     *   <li>Adjusted fame set to 0 (no fame modifier)</li>
     *   <li>Illiteracy status</li>
     * </ul>
     *
     * <p>Use {@link #getSkillModifierData(boolean, boolean, LocalDate)} if fame adjustments based on age,
     * campaign type, and rank are needed.</p>
     *
     * @param excludeInjuryEffects {@code true} to ignore all skill modifiers from injury effects.
     *
     * @return a {@link SkillModifierData} object with fame set to 0
     *
     * @author Illiani
     * @since 0.50.10
     */
    public SkillModifierData getSkillModifierData(boolean excludeInjuryEffects) {
        boolean isAmbidextrous = options.booleanOption(PersonnelOptions.ATOW_AMBIDEXTROUS);
        List<InjuryEffect> injuryEffects = excludeInjuryEffects ? new ArrayList<>() :
                                                 getAllActiveInjuryEffects(isAmbidextrous,
                                                       injuries);
        return new SkillModifierData(options, atowAttributes, 0, injuryEffects, ageForAttributeModifiers,
              EquipmentKitCatalog.kitSkillBonuses(this));
    }

    /**
     * Retrieves skill modifier data for this person based on campaign settings and current date.
     *
     * <p>This is a convenience method that calls the full
     * {@link #getSkillModifierData(boolean, boolean, LocalDate, boolean)} method with the exclude injury modifiers flag
     * set to {@code false}.
     *
     * @param isUseAgingEffects {@code true} if aging effects should be applied to skill modifiers
     * @param isClanCampaign    {@code true} if this is a Clan campaign, {@code false} otherwise
     * @param today             the current date to use for calculating age-based modifiers
     *
     * @return a {@link SkillModifierData} object containing the calculated skill modifiers
     *
     * @author Illiani
     * @since 0.50.10
     */
    public SkillModifierData getSkillModifierData(boolean isUseAgingEffects, boolean isClanCampaign, LocalDate today) {
        return getSkillModifierData(isUseAgingEffects, isClanCampaign, today, false);
    }

    /**
     * Gets skill modifier data for this person, including all factors that affect skill checks.
     *
     * <p>This aggregates various character properties into a single data object:</p>
     * <ul>
     *   <li>Personnel options (character traits and abilities)</li>
     *   <li>Attributes (physical and mental stats)</li>
     *   <li>Active injury effects (considering ambidextrous trait)</li>
     *   <li>Adjusted fame (affected by age, campaign type, and rank)</li>
     *   <li>Illiteracy status</li>
     * </ul>
     *
     * @param isUseAgingEffects    whether aging effects should be applied to fame
     * @param isClanCampaign       whether this is a Clan campaign (affects fame calculation)
     * @param today                the current campaign date (used for age-based calculations)
     * @param excludeInjuryEffects {@code true} to ignore all skill modifiers from injury effects.
     *
     * @return a {@link SkillModifierData} object containing all relevant modifiers
     *
     * @author Illiani
     * @since 0.50.10
     */
    public SkillModifierData getSkillModifierData(boolean isUseAgingEffects, boolean isClanCampaign, LocalDate today,
          boolean excludeInjuryEffects) {
        int adjustedFame = getAdjustedFame(isUseAgingEffects, isClanCampaign, today);

        boolean isAmbidextrous = options.booleanOption(PersonnelOptions.ATOW_AMBIDEXTROUS);
        List<InjuryEffect> injuryEffects = excludeInjuryEffects ?
                                                 new ArrayList<>() :
                                                 getAllActiveInjuryEffects(isAmbidextrous,
                                                       injuries);

        return new SkillModifierData(options,
              atowAttributes,
              adjustedFame,
              injuryEffects,
              ageForAttributeModifiers,
              EquipmentKitCatalog.kitSkillBonuses(this));
    }

    /**
     * Calculates the individual AsTech contribution for a person based on their {@link SkillType#S_ASTECH} skill.
     *
     * <p>If the person has the {@link SkillType#S_ASTECH} skill, this returns their total skill level considering
     * all modifiers. If the skill is absent, returns {@code 0}.</p>
     *
     * @return the total skill level for {@link SkillType#S_ASTECH}, or {@code 0} if not present
     *
     * @since 0.50.11
     */
    public int getAdvancedAsTechContribution() {
        int contribution;
        if (advancedAsTechContribution == null) {
            Skill asTechSkill = getSkill(S_ASTECH);
            if (asTechSkill != null) {
                // It is possible for very poorly skilled characters to actually be a detriment to their teams. This is
                // by design.
                SkillModifierData skillModifierData = getSkillModifierData();
                int totalSkillLevel = asTechSkill.getTotalSkillLevel(skillModifierData);
                contribution = (int) floor(totalSkillLevel / Campaign.ASSISTANT_SKILL_LEVEL_DIVIDER);
            } else {
                contribution = 0;
            }
            setAdvancedAsTechContribution(contribution);
        } else {
            contribution = advancedAsTechContribution;
        }
        return contribution;
    }

    public void invalidateAdvancedAsTechContribution() {
        advancedAsTechContribution = null;
    }

    public void setAdvancedAsTechContribution(int contribution) {
        advancedAsTechContribution = contribution;
    }

    @Override
    public boolean setParent(ILocation parent) {
        ILocation oldParent = getParentLocation();
        if (ILocatable.super.setParent(parent)) {
            if (oldParent instanceof LocalPersonnel personnel) {
                personnel.remove(getId());
            }
            if (parent instanceof LocalPersonnel personnel) {
                personnel.put(getId(), this);
            }
            return true;
        }
        return false;
    }
}
