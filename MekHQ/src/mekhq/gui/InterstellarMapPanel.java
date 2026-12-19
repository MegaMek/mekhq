/*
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
package mekhq.gui;

import static java.lang.Math.min;
import static mekhq.campaign.enums.DailyReportType.GENERAL;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.CanonicalDiseaseType.getAllActiveBioweapons;
import static mekhq.campaign.personnel.medical.advancedMedicalAlternate.CanonicalDiseaseType.getAllActiveDiseases;
import static mekhq.campaign.universe.Faction.MERCENARY_FACTION_CODE;
import static mekhq.gui.baseComponents.hud.HudStyle.wholePointFont;

import java.awt.*;
import java.awt.MultipleGradientPaint.CycleMethod;
import java.awt.event.*;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.*;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicMenuItemUI;
import javax.swing.plaf.basic.BasicMenuUI;
import javax.vecmath.Vector2d;

import jakarta.annotation.Nullable;
import megamek.SuiteOptions;
import megamek.client.ui.util.FontHandler;
import megamek.client.ui.util.UIUtil;
import megamek.codeUtilities.ObjectUtility;
import megamek.common.universe.FactionTag;
import megamek.logging.MMLogger;
import mekhq.MHQConstants;
import mekhq.MekHQ;
import mekhq.campaign.Campaign;
import mekhq.campaign.JumpPath;
import mekhq.campaign.NavigationRouteAnalysis;
import mekhq.campaign.NavigationRouteAnalysis.LegAssessment;
import mekhq.campaign.NavigationRouteAnalysis.PathAssessment;
import mekhq.campaign.NavigationRouteAnalysis.Severity;
import mekhq.campaign.base.PlayerBase;
import mekhq.campaign.campaignOptions.CampaignOption;
import mekhq.campaign.campaignOptions.CampaignOptions;
import mekhq.campaign.mission.contract.AbstractContract;
import mekhq.campaign.mission.scenarios.Scenario;
import mekhq.campaign.personnel.InjuryType;
import mekhq.campaign.universe.Faction;
import mekhq.campaign.universe.Factions;
import mekhq.campaign.universe.HPGLink;
import mekhq.campaign.universe.PlanetarySystem;
import mekhq.campaign.universe.SocioIndustrialData;
import mekhq.campaign.universe.StarType;
import mekhq.campaign.universe.Systems;
import mekhq.campaign.universe.enums.CapitalType;
import mekhq.campaign.universe.enums.HPGRating;
import mekhq.campaign.universe.factionHints.FactionHints;
import mekhq.campaign.universe.factionStanding.FactionStandingUtilities;
import mekhq.campaign.universe.factionStanding.FactionStandings;
import mekhq.gui.baseComponents.ImmersiveCheckBox;
import mekhq.gui.baseComponents.ImmersiveComboBox;
import mekhq.gui.baseComponents.ImmersiveRadioButton;
import mekhq.gui.baseComponents.ImmersiveSpinner;
import mekhq.gui.dialog.PlanetarySystemEditorDialog;
import mekhq.gui.utilities.MultiLineTooltip;
import mekhq.utilities.MHQInternationalization;

/**
 * This is not functional yet. Just testing things out. A lot of this code is borrowed from InterstellarMap.java in
 * MekWars
 *
 * @author Jay Lawson (jaylawson39 at yahoo.com)
 */
public class InterstellarMapPanel extends JPanel {
    private static final MMLogger LOGGER = MMLogger.create(InterstellarMapPanel.class);
    private static final String RESOURCE_BUNDLE = "mekhq.resources.CampaignGUI";
    private static final int MATERIAL_EDIT_SYMBOL = 0xE3C9;

    interface RoutePlanningHandler {
        void plotRoute(PlanetarySystem destination);

        void appendWaypoint(PlanetarySystem destination);

        void trimRouteAt(PlanetarySystem destination);

        void removeWaypoint(PlanetarySystem waypoint);

        void clearPlannedRoute();

        void cancelCurrentTrip();

        boolean hasPlannedRoute();

        boolean hasActiveTrip();

        boolean canTrimRouteAt(PlanetarySystem system);

        boolean isRequestedWaypoint(PlanetarySystem system);
    }

    private static final RoutePlanningHandler NO_ROUTE_PLANNING_HANDLER = new RoutePlanningHandler() {
        @Override
        public void plotRoute(PlanetarySystem destination) {
        }

        @Override
        public void appendWaypoint(PlanetarySystem destination) {
        }

        @Override
        public void trimRouteAt(PlanetarySystem destination) {
        }

        @Override
        public void removeWaypoint(PlanetarySystem waypoint) {
        }

        @Override
        public void clearPlannedRoute() {
        }

        @Override
        public void cancelCurrentTrip() {
        }

        @Override
        public boolean hasPlannedRoute() {
            return false;
        }

        @Override
        public boolean hasActiveTrip() {
            return false;
        }

        @Override
        public boolean canTrimRouteAt(PlanetarySystem system) {
            return false;
        }

        @Override
        public boolean isRequestedWaypoint(PlanetarySystem system) {
            return false;
        }
    };

    static final String CURRENT_LOCATION_ICON_PATH =
          "data/images/universe/default_jumpship_fleet.png";
        static final int CURRENT_LOCATION_ICON_SIZE = 34;
    private static final Color MAP_BACKGROUND_TOP = new Color(5, 12, 21);
    private static final Color MAP_BACKGROUND_BOTTOM = MAP_BACKGROUND_TOP;
    private static final Color MAP_GRID_MINOR = new Color(35, 66, 82, 45);
    private static final Color MAP_GRID_MAJOR = new Color(50, 91, 108, 75);
    private static final Color PLANNED_ROUTE_COLOR = new Color(65, 210, 224);
    private static final Color ACTIVE_ROUTE_COLOR = new Color(235, 166, 66);
    private static final Color ACTIVE_ROUTE_FLOW_COLOR = new Color(255, 226, 154);
    private static final Color MAP_POPUP_BACKGROUND = new Color(7, 16, 27);
    private static final Color MAP_POPUP_SELECTION_BACKGROUND = new Color(18, 45, 56);
    private static final Color MAP_POPUP_BORDER = new Color(35, 66, 82);
    private static final Color MAP_POPUP_TEXT = new Color(218, 231, 235);
    private static final Color MAP_POPUP_DISABLED_TEXT = new Color(132, 153, 161);
    private static final Color MAP_POPUP_SELECTION_TEXT = new Color(65, 210, 224);
    private static final Color CURRENT_LOCATION_COLOR = new Color(255, 190, 82);
    private static final Color SELECTED_SYSTEM_COLOR = ACTIVE_ROUTE_COLOR;
    private static final Color HOVERED_SYSTEM_COLOR = PLANNED_ROUTE_COLOR;
    private static final Color SYSTEM_LABEL_COLOR = new Color(218, 231, 235);
    private static final Color OPERATION_MARKER_COLOR = new Color(239, 170, 54);
    private static final Color URGENT_OPERATION_COLOR = new Color(255, 220, 122);
    private static final Color HPG_CLASS_A_COLOR = new Color(89, 226, 238);
    private static final Color HPG_CLASS_B_COLOR = new Color(105, 175, 255);
    static final Color HPG_CLASS_A_LINK_COLOR = new Color(89, 226, 238, 185);
        private static final Map<HpgBadgeTextKey, HpgBadgeText> HPG_BADGE_TEXT_CACHE =
            new java.util.LinkedHashMap<>();
    static final Color HPG_CLASS_B_LINK_COLOR = new Color(86, 132, 205, 105);
    private static final Color HPG_CLASS_C_COLOR = new Color(242, 184, 72);
    private static final Color HPG_CLASS_D_COLOR = new Color(234, 86, 86);
    private static final Color REACHABILITY_DEEP_COLOR = new Color(126, 169, 188);
    private static final Color NAVIGATION_CAUTION_COLOR = new Color(242, 184, 72);
    private static final Color NAVIGATION_BLOCKED_COLOR = new Color(234, 86, 86);
    private static final Color MEASUREMENT_COLOR = new Color(218, 231, 235);
    private static final int LAYER_ANIMATION_DELAY_MS = 16;
    private static final long LAYER_ANIMATION_DURATION_NS = 260_000_000L;
    private static final long MAP_MODE_ANIMATION_DURATION_NS = 300_000_000L;
    private static final int SELECTION_ANIMATION_DELAY_MS = 16;
    static final long SELECTION_ANIMATION_DURATION_NS = 260_000_000L;
    private static final int PROPOSED_ROUTE_ANIMATION_DELAY_MS = 16;
    private static final long PROPOSED_ROUTE_BASE_LEG_DURATION_NS = 400_000_000L;
    private static final long PROPOSED_ROUTE_MIN_LEG_DURATION_NS = 90_000_000L;
    private static final int TRAVEL_ANIMATION_DELAY_MS = 16;
    private static final int SYSTEM_DIVE_ANIMATION_DELAY_MS = 16;
    private static final int ZOOM_SETTLE_DELAY_MS = 180;
    private static final int AMBIENT_ANIMATION_DELAY_MS = 33;
    private static final double ACTIVE_ROUTE_FLOW_MAP_UNITS_PER_SECOND = 13.75;
    private static final double ACTIVE_ROUTE_FLOW_TAIL_SPACING = 3.5;
    private static final int ACTIVE_ROUTE_FLOW_TAIL_LENGTH = 4;
    private static final double JUMP_CHARGE_SHIMMER_PERIOD_SECONDS = 2.4;
    private static final int ZOOM_ANIMATION_DELAY_MS = 16;
    private static final long ZOOM_ANIMATION_DURATION_NS = 200_000_000L;
    private static final int TILE_LINE_MARGIN = 8;
    private static final int MAX_SCALED_FACTION_LOGOS = 256;
    private static final double MINIMUM_MAP_SCALE = 0.1;
    private static final double MAXIMUM_MAP_SCALE = 10.0;
    private static final double STATIC_AMBIENT_PHASE_SECONDS = 0.0;
    private static final long SYSTEM_DIVE_ANIMATION_DURATION_NS = 700_000_000L;
    private static final double SYSTEM_DIVE_MINIMUM_TARGET_SCALE = 18.0;
    private static final double SYSTEM_DIVE_MAXIMUM_TARGET_SCALE = 48.0;
    static final long ROUTE_ACTIVATION_DURATION_NS = 550_000_000L;
    static final long SYSTEM_HOP_DURATION_NS = 820_000_000L;
    private static final long SYSTEM_HOP_MAX_STEP_NS = 34_000_000L;
    static final double SYSTEM_HOP_DEPARTURE_END_PROGRESS = 0.34;
    static final double SYSTEM_HOP_ARRIVAL_START_PROGRESS = 0.64;
    private static final double FULL_CIRCLE_RADIANS = Math.PI * 2.0;
    private static final Color LAYER_CONTROL_BACKGROUND = new Color(5, 13, 23, 230);
    private static final Color LAYER_CONTROL_BORDER = new Color(65, 210, 224, 105);
    private static final Color LAYER_CONTROL_TEXT = new Color(198, 214, 220);
    private static final Color LAYER_CONTROL_BUTTON_HOVER = new Color(18, 45, 56, 245);
    private static final Color LAYER_CONTROL_BUTTON_PRESSED = new Color(33, 73, 82, 255);
    private static final Color LAYER_CONTROL_BUTTON_ICON = new Color(125, 230, 238);
    private static final Color NAVIGATION_UTILITY_BACKGROUND = new Color(15, 30, 43);
    private static final int MAP_LEGEND_DIALOG_MARGIN = 16;
    private static final int MAP_LEGEND_BUTTON_SIZE = 24;
    private static final Color MAP_LEGEND_BACKGROUND = new Color(5, 13, 23);
    private static final Color MAP_LEGEND_MUTED_TEXT = new Color(158, 179, 187);
    private static final Color MAP_LEGEND_TITLE_BACKGROUND = new Color(17, 64, 78);
    private static final Color MAP_LEGEND_TITLE_FOREGROUND = new Color(222, 235, 239);
    private static final Color PLAYER_BASE_COLOR = new Color(87, 214, 190);
    private static final Color PLAYER_BASE_DARK = new Color(4, 19, 25, 235);
    private static final Color NAVIGATION_INSTRUMENT_SHADOW = new Color(3, 8, 15, 215);
    private static final int NAVIGATION_INSTRUMENT_MARGIN = 14;
    private static final int NAVIGATION_INSTRUMENT_WIDTH = 280;
    private static final int NAVIGATION_INSTRUMENT_HEIGHT = 118;
    private static final int NAVIGATION_COMPASS_CENTER_X = 104;
    private static final int NAVIGATION_COMPASS_CENTER_Y = 36;
    private static final int NAVIGATION_COMPASS_RADIUS = 15;
    private static final int NAVIGATION_SCALE_BAR_INSET = 4;
    private static final int NAVIGATION_SCALE_BAR_WIDTH = 170;
    private static final int NAVIGATION_SCALE_BAR_Y = 96;
    private static final MathContext NAVIGATION_DISTANCE_FORMAT = new MathContext(3, RoundingMode.HALF_UP);
    private static final Stroke CONTRACT_SEARCH_RANGE_RING_STROKE = new BasicStroke(3.0f,
          BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[] { 8, 6 }, 0);
    private static final Stroke PLANETARY_ACQUISITION_RANGE_RING_STROKE = new BasicStroke(3.0f,
          BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 0, new float[] { 9, 4, 2, 4 }, 0);
    private static final Stroke JUMP_RANGE_RING_STROKE = new BasicStroke(3.0f, BasicStroke.CAP_BUTT,
          BasicStroke.JOIN_BEVEL);
    private static final Stroke HPG_RANGE_RING_STROKE = new BasicStroke(1.5f, BasicStroke.CAP_BUTT,
          BasicStroke.JOIN_BEVEL, 0, new float[] { 2, 5 }, 0);
    private static final Color HPG_RANGE_RING_COLOR = new Color(0, 100, 50);
    private static final int GRID_TARGET_SPACING = 96;
    private static final long MAX_CACHED_RENDER_LAYER_PIXELS = 16_777_216L;
    private static final int STAR_MAP_EXPORT_SIZE = 8192;
    private static final int RETAINED_CARTOGRAPHY_MAX_OVERSCAN = 1024;
    private static final ExecutorService RETAINED_TERRITORY_RENDERER =
          Executors.newSingleThreadExecutor(runnable -> {
              Thread thread = new Thread(runnable, "MekHQ retained territory renderer");
              thread.setDaemon(true);
              return thread;
          });
    private static final double TERRITORY_HEX_SIZE = 30.0;
    private static final double TERRITORY_HEX_SPACING_X = TERRITORY_HEX_SIZE * Math.sqrt(3) / 2.0;
    private static final double TERRITORY_HEX_RADIUS = TERRITORY_HEX_SIZE / Math.sqrt(3);
    private static final int TERRITORY_HEX_MARGIN = 2;
        private static final BasicStroke TERRITORY_CONTOUR_SOFTENING_STROKE = new BasicStroke(5.0f,
                    BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    private static final Color TERRITORY_BORDER_DARK = new Color(2, 6, 10, 175);
    private static final Color TERRITORY_NEUTRAL_EDGE = new Color(198, 211, 214, 145);
    private static final Color TERRITORY_POCKET_FILL = new Color(1, 5, 9, 70);
    private static final Color ADMINISTRATIVE_BOUNDARY_DARK = new Color(2, 6, 10, 205);
    private static final double TERRITORY_LAYER_OPACITY = 0.72;
    private static final double FACTION_LOGO_OPACITY = 0.34;
    private static final int FACTION_LOGO_MIN_SIZE = 36;
    private static final int FACTION_LOGO_COMPACT_MIN_SIZE = 24;
    private static final int FACTION_LOGO_MAX_SIZE = 100;
    private static final int FACTION_LOGO_COLLISION_PADDING = 8;
    private static final BufferedImage CURRENT_LOCATION_ICON = loadCurrentLocationIcon();

    public enum MapMode {
        FACTION,
        TECHNOLOGY,
        INDUSTRY,
        RAW_MATERIALS,
        OUTPUT,
        AGRICULTURE,
        POPULATION,
        HPG,
        RECHARGE_STATIONS,
        ACADEMIES,
        HIRING_HALLS,
        DISEASE_OUTBREAKS;

        public String resourceKey() {
            return "map.layer." + switch (this) {
                case FACTION -> "faction";
                case TECHNOLOGY -> "technology";
                case INDUSTRY -> "industry";
                case RAW_MATERIALS -> "rawMaterials";
                case OUTPUT -> "output";
                case AGRICULTURE -> "agriculture";
                case POPULATION -> "population";
                case HPG -> "hpg";
                case RECHARGE_STATIONS -> "recharge";
                case ACADEMIES -> "academies";
                case HIRING_HALLS -> "hiringHalls";
                case DISEASE_OUTBREAKS -> "diseases";
            };
        }
    }

    private enum MapModeTransitionCacheStage {
        INACTIVE,
        CARTOGRAPHY,
        SYSTEMS,
        PREVIOUS,
        TARGET,
        READY
    }

    public enum HpgNetworkDetail {
        CLASS_A("map.overlay.hpgDetail.classA.text"),
        CLASS_A_B("map.overlay.hpgDetail.classAB.text"),
        ALL_STATIONS("map.overlay.hpgDetail.all.text");

        private final String labelKey;

        HpgNetworkDetail(String labelKey) {
            this.labelKey = labelKey;
        }

        boolean includes(HPGRating rating) {
            return switch (rating) {
                case A -> true;
                case B -> this != CLASS_A;
                case C, D -> this == ALL_STATIONS;
                case X -> false;
            };
        }

        @Override
        public String toString() {
            return MHQInternationalization.getTextAt(RESOURCE_BUNDLE, labelKey);
        }
    }

    enum CapitalDisplayDetail {
        NATIONAL("map.overlay.capitalDetail.national.text"),
        NATIONAL_REGION("map.overlay.capitalDetail.region.text"),
        ALL("map.overlay.capitalDetail.all.text");

        private final String labelKey;

        CapitalDisplayDetail(String labelKey) {
            this.labelKey = labelKey;
        }

        boolean includes(CapitalType capitalType) {
            return switch (capitalType) {
                case NATIONAL -> true;
                case REGION -> this != NATIONAL;
                case DISTRICT -> this == ALL;
                case NONE -> false;
            };
        }

        @Override
        public String toString() {
            return MHQInternationalization.getTextAt(RESOURCE_BUNDLE, labelKey);
        }
    }

    enum AdministrativeDisplayDetail {
        REGIONS("map.overlay.administrativeDetail.regions.text"),
        REGIONS_AND_DISTRICTS("map.overlay.administrativeDetail.districts.text");

        private final String labelKey;

        AdministrativeDisplayDetail(String labelKey) {
            this.labelKey = labelKey;
        }

        boolean includes(AdministrativeBoundaryLevel level) {
            return (level == AdministrativeBoundaryLevel.REGION) || (this == REGIONS_AND_DISTRICTS);
        }

        @Override
        public String toString() {
            return MHQInternationalization.getTextAt(RESOURCE_BUNDLE, labelKey);
        }
    }

    enum RouteMarkerState {
        NONE,
        PLANNED,
        ACTIVE
    }

    enum NavigationMarkerShape {
        CIRCLE,
        SQUARE,
        HEXAGON,
        TRIANGLE,
        DIAMOND
    }

    enum NavigationMarkerTone {
        IMMEDIATE,
        DEEP,
        CAUTION,
        BLOCKED
    }

    record ReachabilityMarkerStyle(NavigationMarkerShape shape, NavigationMarkerTone tone) {
    }

    static ReachabilityMarkerStyle reachabilityMarkerStyle(int minimumHops, Severity severity,
          boolean blockedFrontier) {
        if (blockedFrontier || (severity == Severity.BLOCKED)) {
            return new ReachabilityMarkerStyle(NavigationMarkerShape.DIAMOND, NavigationMarkerTone.BLOCKED);
        }
        if (severity == Severity.CAUTION) {
            return new ReachabilityMarkerStyle(NavigationMarkerShape.TRIANGLE, NavigationMarkerTone.CAUTION);
        }
        return switch (minimumHops) {
            case 1 -> new ReachabilityMarkerStyle(NavigationMarkerShape.CIRCLE,
                  NavigationMarkerTone.IMMEDIATE);
            case 2 -> new ReachabilityMarkerStyle(NavigationMarkerShape.SQUARE, NavigationMarkerTone.DEEP);
            default -> new ReachabilityMarkerStyle(NavigationMarkerShape.HEXAGON, NavigationMarkerTone.DEEP);
        };
    }

    static BasicStroke reachabilityMarkerStroke(NavigationMarkerTone tone) {
        if (tone == NavigationMarkerTone.BLOCKED) {
            return new BasicStroke(2.2f, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER,
                  10.0f, new float[] { 4, 3 }, 0);
        }
        return new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
    }

    record RouteConstraintMarker(int legIndex, PlanetarySystem destination, LegAssessment assessment,
                                 boolean brokenSegment) {
    }

    static List<RouteConstraintMarker> routeConstraintMarkers(List<PlanetarySystem> routeSystems,
          PathAssessment assessment) {
        if ((routeSystems == null) || (assessment == null) || (routeSystems.size() < 2)) {
            return List.of();
        }
        int legCount = Math.min(routeSystems.size() - 1, assessment.legs().size());
        List<RouteConstraintMarker> markers = new ArrayList<>();
        for (int legIndex = 0; legIndex < legCount; legIndex++) {
            LegAssessment leg = assessment.legs().get(legIndex);
            if ((leg.severity() == Severity.CAUTION) || (leg.severity() == Severity.BLOCKED)) {
                markers.add(new RouteConstraintMarker(legIndex, routeSystems.get(legIndex + 1), leg,
                      leg.severity() == Severity.BLOCKED));
            }
        }
        return List.copyOf(markers);
    }

    record MeasurementState(boolean enabled, @Nullable PlanetarySystem start, @Nullable PlanetarySystem end) {
        static MeasurementState inactive() {
            return new MeasurementState(false, null, null);
        }

        static MeasurementState active() {
            return new MeasurementState(true, null, null);
        }

        MeasurementClick click(@Nullable PlanetarySystem system) {
            if (!enabled) {
                return new MeasurementClick(this, false);
            }
            if (system == null) {
                return new MeasurementClick(this, true);
            }
            if ((start == null) || (end != null)) {
                return new MeasurementClick(new MeasurementState(true, system, null), true);
            }
            return new MeasurementClick(new MeasurementState(true, start, system), true);
        }
    }

    record MeasurementClick(MeasurementState state, boolean consumed) {
    }

    static Rectangle clampMeasurementLabel(Rectangle viewport, Dimension labelSize, Point preferredCenter,
          List<Rectangle> exclusions) {
        int margin = Math.max(1, UIUtil.scaleForGUI(8));
        int gap = Math.max(1, UIUtil.scaleForGUI(6));
        int width = Math.min(labelSize.width, Math.max(1, viewport.width - (margin * 2)));
        int height = Math.min(labelSize.height, Math.max(1, viewport.height - (margin * 2)));
        int minimumX = viewport.x + margin;
        int maximumX = Math.max(minimumX, viewport.x + viewport.width - margin - width);
        int minimumY = viewport.y + margin;
        int maximumY = Math.max(minimumY, viewport.y + viewport.height - margin - height);
        int x = Math.clamp(preferredCenter.x - (width / 2), minimumX, maximumX);
        int y = Math.clamp(preferredCenter.y - height - gap, minimumY, maximumY);
        Rectangle label = new Rectangle(x, y, width, height);

        for (Rectangle exclusion : exclusions) {
            if ((exclusion == null) || !label.intersects(exclusion)) {
                continue;
            }
            int above = exclusion.y - gap - height;
            if (above >= minimumY) {
                label.y = above;
            } else {
                int right = exclusion.x + exclusion.width + gap;
                int left = exclusion.x - gap - width;
                label.x = right <= maximumX ? right : Math.max(minimumX, left);
            }
        }
        label.x = Math.clamp(label.x, minimumX, maximumX);
        label.y = Math.clamp(label.y, minimumY, maximumY);
        return label;
    }

    record TerritoryHex(int column, int row) {
    }

    enum TerritorySemantic {
        SOVEREIGN,
        DISPUTED,
        UNCLAIMED_EXTERIOR,
        UNCLAIMED_POCKET,
        ENCLAVE
    }

    enum AdministrativeBoundaryLevel {
        REGION,
        DISTRICT
    }

    record AdministrativeKey(Faction faction, List<String> path) {
        AdministrativeKey {
            path = List.copyOf(path);
            if (path.isEmpty()) {
                throw new IllegalArgumentException("Administrative path cannot be empty");
            }
        }

        String region() {
            return path.getFirst();
        }
    }

    record TerritoryClassification(List<Faction> factions, List<PlanetarySystem> evidenceSystems) {
        TerritoryClassification {
            factions = List.copyOf(factions);
            evidenceSystems = List.copyOf(evidenceSystems);
        }
    }

    record AdministrativeBoundary(AdministrativeBoundaryLevel level, List<Faction> factions, Shape shape,
          double minMapX, double maxMapX, double minMapY, double maxMapY) {
        AdministrativeBoundary {
            factions = List.copyOf(factions);
        }
    }

    private record AdministrativeBoundaryGroup(AdministrativeBoundaryLevel level, List<Faction> factions) {
        AdministrativeBoundaryGroup {
            factions = List.copyOf(factions);
        }
    }

    record TerritoryCell(TerritoryHex hex, double centerX, double centerY, List<Faction> factions,
          @Nullable AdministrativeKey administration) {
        TerritoryCell(TerritoryHex hex, double centerX, double centerY, List<Faction> factions) {
            this(hex, centerX, centerY, factions, null);
        }
    }

    record TerritoryComponent(Faction faction, TerritoryHex anchorHex, double anchorX, double anchorY,
          int cellCount, int interiorDepth, double minMapX, double maxMapX, double minMapY, double maxMapY) {
    }

    record TerritoryContour(List<Faction> factions, TerritorySemantic semantic, Shape shape, Paint paint,
          int cellCount, double minMapX, double maxMapX, double minMapY, double maxMapY) {
    }

    record TerritoryAtlas(LocalDate date, int minColumn, int maxColumn, int minRow, int maxRow,
            Map<TerritoryHex, TerritoryCell> cells, List<TerritoryContour> contours,
            List<TerritoryComponent> components, List<AdministrativeBoundary> administrativeBoundaries) {
        TerritoryAtlas(LocalDate date, int minColumn, int maxColumn, int minRow, int maxRow,
              Map<TerritoryHex, TerritoryCell> cells, List<TerritoryContour> contours,
              List<TerritoryComponent> components) {
            this(date, minColumn, maxColumn, minRow, maxRow, cells, contours, components, List.of());
        }
    }

    record RenderViewKey(int width, int height, long centerXBits, long centerYBits, long scaleBits,
          long pixelScaleBits) {
        static RenderViewKey create(int width, int height, double centerX, double centerY, double scale) {
            return create(width, height, centerX, centerY, scale, 1.0);
        }

        static RenderViewKey create(int width, int height, double centerX, double centerY, double scale,
              double pixelScale) {
            return new RenderViewKey(width, height, Double.doubleToLongBits(centerX),
                  Double.doubleToLongBits(centerY), Double.doubleToLongBits(scale),
                  Double.doubleToLongBits(pixelScale));
        }

        double pixelScale() {
            return Double.longBitsToDouble(pixelScaleBits);
        }

        double scale() {
            return Double.longBitsToDouble(scaleBits);
        }

        double centerX() {
            return Double.longBitsToDouble(centerXBits);
        }

        double centerY() {
            return Double.longBitsToDouble(centerYBits);
        }

        double screenX(double mapX) {
            return (width / 2.0) + ((mapX + centerX()) * scale());
        }

        double screenY(double mapY) {
            return (height / 2.0) - ((mapY - centerY()) * scale());
        }
    }

    record MapQueryBounds(double minX, double minY, double maxX, double maxY) {
    }

    static MapQueryBounds retainedSystemQueryBounds(RenderViewKey viewKey, int overscan, double renderExtent) {
        double scale = Double.longBitsToDouble(viewKey.scaleBits());
        double centerX = Double.longBitsToDouble(viewKey.centerXBits());
        double centerY = Double.longBitsToDouble(viewKey.centerYBits());
        double screenMargin = overscan + renderExtent;
        double minX = (-screenMargin - (viewKey.width() / 2.0)) / scale - centerX;
        double maxX = (viewKey.width() + screenMargin - (viewKey.width() / 2.0)) / scale - centerX;
        double minY = ((viewKey.height() / 2.0) - viewKey.height() - screenMargin) / scale + centerY;
        double maxY = ((viewKey.height() / 2.0) + screenMargin) / scale + centerY;
        return new MapQueryBounds(minX, minY, maxX, maxY);
    }

    static double viewportMarkerQueryExtent(double systemSize, boolean hpgVisible) {
        double extent = systemSize * 2.0;
        if (hpgVisible) {
            SystemMarkerLayout layout = SystemMarkerLayout.create(
                  0.0, 0.0, systemSize, RouteMarkerState.ACTIVE, false, false);
            double radius = hpgStationMarkerRadius(systemSize, HPGRating.A);
            extent = Math.max(extent, -layout.hpgStationAnchor(radius).x + radius + 3.0);
        }
        return extent;
    }

        static MapQueryBounds viewportSystemQueryBounds(RenderViewKey viewKey, double markerExtent,
                    double rightVisualExtent) {
        double scale = Double.longBitsToDouble(viewKey.scaleBits());
        double centerX = Double.longBitsToDouble(viewKey.centerXBits());
        double centerY = Double.longBitsToDouble(viewKey.centerYBits());
                double rightExtent = Math.max(markerExtent, rightVisualExtent);
        double minX = (-rightExtent - (viewKey.width() / 2.0)) / scale - centerX;
        double maxX = (viewKey.width() + markerExtent - (viewKey.width() / 2.0)) / scale - centerX;
        double minY = ((viewKey.height() / 2.0) - viewKey.height() - markerExtent) / scale + centerY;
        double maxY = ((viewKey.height() / 2.0) + markerExtent) / scale + centerY;
        return new MapQueryBounds(minX, minY, maxX, maxY);
    }

    record MapCenter(double x, double y) {
    }

    record SystemDiveFrame(double centerX, double centerY, double scale) {
    }

        static double boundedMapScale(double scale) {
            return Math.clamp(scale, MINIMUM_MAP_SCALE, MAXIMUM_MAP_SCALE);
        }

    record TerritoryRenderKey(RenderViewKey viewKey, LocalDate date, long dataRevision) {
    }

    /** Draw offsets are physical pixels relative to the view origin. */
    record PannableRenderLayer(BufferedImage image, int drawX, int drawY, double pixelScale) {
        PannableRenderLayer(BufferedImage image, int drawX, int drawY) {
            this(image, drawX, drawY, 1.0);
        }
    }

        /** The overscan is in physical pixels of the rendered view's pixel scale. */
        record PannableRenderLayerSnapshot<K>(K key, RenderViewKey renderedView,
            BufferedImage image, int overscan) {
        }

    record FactionLogoRenderKey(TerritoryRenderKey territoryKey, int majorMinimumSize,
          int compactMinimumSize, int maximumSize, int collisionPadding, int shadowOffset) {
    }

    record TerritoryDataKey(LocalDate date, long dataRevision) {
    }

    record AdministrativeRenderKey(TerritoryDataKey dataKey, AdministrativeDisplayDetail detail) {
    }

            record RetainedCartographyRenderRequest(RetainedCartographyKey key, RenderViewKey viewKey,
                int overscan, TerritoryAtlas atlas, double territoryAlpha) {
        }

        record RetainedCartographyKey(TerritoryDataKey dataKey, MapMode mapMode,
            HpgNetworkDetail hpgNetworkDetail, boolean showEmptySystems, long territoryAlphaBits,
                long factionLogoAlphaBits, long hpgNetworkAlphaBits, long systemContactAlphaBits,
                long systemDetailAlphaBits, long serviceAlphaBits, long systemSizeBits,
                int logoMajorMinimumSize, int logoCompactMinimumSize, int logoMaximumSize,
                int logoCollisionPadding, int logoShadowOffset) {
            RetainedCartographyKey territoryOnly() {
                return new RetainedCartographyKey(dataKey, MapMode.FACTION,
                      HpgNetworkDetail.CLASS_A_B, false, territoryAlphaBits,
                      0L, 0L, 0L, 0L, 0L, 0L, 0, 0, 0, 0, 0);
            }
        }

    record RetainedNavigationKey(RetainedCartographyKey cartographyKey,
          List<String> proposedRouteSystemIds, List<String> activeRouteSystemIds,
            long reachabilityRevision, @Nullable AdministrativeDisplayDetail administrativeDetail) {
        RetainedNavigationKey {
            proposedRouteSystemIds = List.copyOf(proposedRouteSystemIds);
            activeRouteSystemIds = List.copyOf(activeRouteSystemIds);
        }
    }

    record SystemRenderDataKey(LocalDate date, long dataRevision) {
    }

    record MapPresentationData(Map<String, StrategicMarker> strategicMarkers,
          Map<String, Integer> playerBaseCounts, Set<Faction> contractEmployers,
          Set<Faction> contractTargets) {
        MapPresentationData {
            strategicMarkers = Map.copyOf(strategicMarkers);
            playerBaseCounts = Map.copyOf(playerBaseCounts);
            contractEmployers = Set.copyOf(contractEmployers);
            contractTargets = Set.copyOf(contractTargets);
        }

        static MapPresentationData empty() {
            return new MapPresentationData(Map.of(), Map.of(), Set.of(), Set.of());
        }
    }

        record SystemRenderData(Set<Faction> factions, List<Color> factionColors, List<Faction> capitalFactions,
            CapitalType capitalType, boolean empty, long population, HPGRating hpgRating, String printableName,
            @Nullable String stellarDetail) {
          static SystemRenderData create(PlanetarySystem system, LocalDate date,
              Map<Faction, String> capitals, @Nullable Faction mercenaryFaction,
              @Nullable String mercenaryCapitalSystem) {
            Set<Faction> datedFactions = system.getFactionSet(date);
            Set<Faction> factions = datedFactions == null ? Set.of() : Set.copyOf(datedFactions);
            List<Faction> orderedFactions = new ArrayList<>(factions);
            orderedFactions.sort(Comparator.comparing(Faction::getShortName));
            List<Color> factionColors = new ArrayList<>(orderedFactions.size());
            boolean empty = true;
            for (Faction faction : orderedFactions) {
                factionColors.add(faction.getColor());
                if (!faction.is(FactionTag.ABANDONED)) {
                    empty = false;
                }
            }
            String stellarDetail = system.getStar() == null ? null : "  [" + system.getStar() + "]";
            return new SystemRenderData(factions, List.copyOf(factionColors),
                resolveDatedCapitalFactions(factions, capitals, system.getId(), mercenaryFaction,
                    mercenaryCapitalSystem), system.getCapitalType(date), empty, system.getPopulation(date),
                ObjectUtility.nonNull(system.getHPG(date), HPGRating.X), system.getPrintableName(date),
                stellarDetail);
        }
    }

    static final class SystemSpatialIndex {
        private record IndexedSystem(int ordinal, double x, double y) {
        }

        private final List<PlanetarySystem> systems;
        private final List<IndexedSystem> systemsByX;
        private final Map<String, Integer> ordinalsById;

        SystemSpatialIndex(List<PlanetarySystem> systems) {
            this.systems = List.copyOf(systems);
            systemsByX = new ArrayList<>(systems.size());
            ordinalsById = new HashMap<>(systems.size());
            for (int ordinal = 0; ordinal < systems.size(); ordinal++) {
                PlanetarySystem system = systems.get(ordinal);
                systemsByX.add(new IndexedSystem(ordinal, system.getX(), system.getY()));
                ordinalsById.put(system.getId(), ordinal);
            }
            systemsByX.sort(Comparator.comparingDouble(IndexedSystem::x)
                  .thenComparingInt(IndexedSystem::ordinal));
        }

        List<PlanetarySystem> query(double minX, double minY, double maxX, double maxY,
              @Nullable PlanetarySystem firstRequired, @Nullable PlanetarySystem secondRequired) {
            BitSet matches = new BitSet(systems.size());
            for (int index = lowerBound(minX); index < systemsByX.size(); index++) {
                IndexedSystem indexedSystem = systemsByX.get(index);
                if (indexedSystem.x() > maxX) {
                    break;
                }
                if ((indexedSystem.y() >= minY) && (indexedSystem.y() <= maxY)) {
                    matches.set(indexedSystem.ordinal());
                }
            }
            includeRequired(matches, firstRequired);
            includeRequired(matches, secondRequired);

            List<PlanetarySystem> result = new ArrayList<>(matches.cardinality());
            for (int ordinal = matches.nextSetBit(0); ordinal >= 0; ordinal = matches.nextSetBit(ordinal + 1)) {
                result.add(systems.get(ordinal));
            }
            return result;
        }

        private int lowerBound(double x) {
            int low = 0;
            int high = systemsByX.size();
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (systemsByX.get(middle).x() < x) {
                    low = middle + 1;
                } else {
                    high = middle;
                }
            }
            return low;
        }

        private void includeRequired(BitSet matches, @Nullable PlanetarySystem requiredSystem) {
            Integer ordinal = requiredSystem == null ? null : ordinalsById.get(requiredSystem.getId());
            if (ordinal != null) {
                matches.set(ordinal);
            }
        }
    }

    record RenderCacheDiagnostics(int backgroundRenderCount, int territoryRenderCount,
          int factionLogoRenderCount, int territoryPreparationCount, boolean backgroundImageRetained,
          boolean territoryImageRetained, boolean factionLogoImageRetained) {
    }

    static final class RenderLayerCache<K> {
        private K key;
        private BufferedImage image;
        private int renderCount;

        BufferedImage getOrRender(K requestedKey, int width, int height, Consumer<Graphics2D> renderer) {
            boolean hasMatchingDimensions = (image != null) && (image.getWidth() == width)
                  && (image.getHeight() == height);
            if (hasMatchingDimensions && requestedKey.equals(key)) {
                return image;
            }

            BufferedImage renderedImage;
            if (hasMatchingDimensions) {
                renderedImage = image;
            } else {
                clear();
                renderedImage = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
            }
            Graphics2D graphics = renderedImage.createGraphics();
            try {
                graphics.setComposite(AlphaComposite.Clear);
                graphics.fillRect(0, 0, width, height);
                graphics.setComposite(AlphaComposite.SrcOver);
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                renderer.accept(graphics);
            } catch (RuntimeException exception) {
                renderedImage.flush();
                key = null;
                image = null;
                throw exception;
            } finally {
                graphics.dispose();
            }
            key = requestedKey;
            image = renderedImage;
            renderCount++;
            return renderedImage;
        }

        void clear() {
            if (image != null) {
                image.flush();
            }
            key = null;
            image = null;
        }

        int getRenderCount() {
            return renderCount;
        }

        boolean hasImage() {
            return image != null;
        }
    }

    static final class PannableRenderLayerCache<K> {
        private K key;
        private RenderViewKey renderedView;
        private BufferedImage image;
        private int overscan;
        private int renderCount;
        private int reuseCount;
        private int stripRefreshCount;
        private int fullRenderCount;

        PannableRenderLayer getOrRender(K requestedKey, RenderViewKey requestedView, int requestedOverscan,
              Consumer<Graphics2D> renderer) {
                        return getOrRender(requestedKey, requestedView, requestedOverscan, 0, renderer);
                }

                PannableRenderLayer getOrRender(K requestedKey, RenderViewKey requestedView, int requestedOverscan,
                            int requiredMargin, Consumer<Graphics2D> renderer) {
                        if ((requiredMargin < 0) || (requiredMargin > requestedOverscan)) {
                                throw new IllegalArgumentException("Required margin must fit within overscan");
                        }
                    PannableRenderLayer availableLayer = getOrRefresh(
                          requestedKey, requestedView, requestedOverscan, requiredMargin, renderer);
                    if (availableLayer != null) {
                        return availableLayer;
            }

            double pixelScale = requestedView.pixelScale();
            int deviceOverscan = deviceOverscan(requestedOverscan, pixelScale);
            int width = deviceExtent(requestedView.width(), pixelScale) + (deviceOverscan * 2);
            int height = deviceExtent(requestedView.height(), pixelScale) + (deviceOverscan * 2);
            boolean hasMatchingDimensions = (image != null) && (image.getWidth() == width)
                  && (image.getHeight() == height);
            BufferedImage renderedImage;
            if (hasMatchingDimensions) {
                renderedImage = image;
            } else {
                clear();
                renderedImage = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
            }
            Graphics2D graphics = renderedImage.createGraphics();
            try {
                graphics.setComposite(AlphaComposite.Clear);
                graphics.fillRect(0, 0, width, height);
                graphics.setComposite(AlphaComposite.SrcOver);
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.translate(deviceOverscan, deviceOverscan);
                graphics.scale(pixelScale, pixelScale);
                renderer.accept(graphics);
            } catch (RuntimeException exception) {
                renderedImage.flush();
                key = null;
                renderedView = null;
                image = null;
                throw exception;
            } finally {
                graphics.dispose();
            }
            key = requestedKey;
            renderedView = requestedView;
            image = renderedImage;
            overscan = deviceOverscan;
            renderCount++;
            fullRenderCount++;
            return new PannableRenderLayer(image, -overscan, -overscan, pixelScale);
        }

        @Nullable PannableRenderLayer getOrRefresh(K requestedKey, RenderViewKey requestedView,
              int requestedOverscan, int requiredMargin, Consumer<Graphics2D> renderer) {
            if ((requiredMargin < 0) || (requiredMargin > requestedOverscan)) {
                throw new IllegalArgumentException("Required margin must fit within overscan");
            }
            PannableRenderLayer cachedLayer = getReusableLayer(
                  requestedKey, requestedView, requestedOverscan, requiredMargin);
            if (cachedLayer != null) {
                reuseCount++;
                return cachedLayer;
            }
            return refreshForPan(requestedKey, requestedView, requestedOverscan, renderer);
        }

        void install(K requestedKey, RenderViewKey requestedView, int requestedOverscan,
              BufferedImage renderedImage) {
            double pixelScale = requestedView.pixelScale();
            int deviceOverscan = deviceOverscan(requestedOverscan, pixelScale);
            int expectedWidth = deviceExtent(requestedView.width(), pixelScale) + (deviceOverscan * 2);
            int expectedHeight = deviceExtent(requestedView.height(), pixelScale) + (deviceOverscan * 2);
            if ((renderedImage.getWidth() != expectedWidth) || (renderedImage.getHeight() != expectedHeight)) {
                throw new IllegalArgumentException("Prepared raster dimensions do not match the requested view");
            }
            if ((image != null) && (image != renderedImage)) {
                image.flush();
            }
            key = requestedKey;
            renderedView = requestedView;
            image = renderedImage;
            overscan = deviceOverscan;
            renderCount++;
            fullRenderCount++;
        }

        @Nullable PannableRenderLayerSnapshot<K> snapshot(K requestedKey) {
            PannableRenderLayerSnapshot<K> snapshot = snapshot();
            if ((snapshot == null) || !requestedKey.equals(snapshot.key())) {
                return null;
            }
            return snapshot;
        }

        @Nullable PannableRenderLayerSnapshot<K> snapshot() {
            if ((image == null) || (renderedView == null) || (key == null)) {
                return null;
            }
            return new PannableRenderLayerSnapshot<>(key, renderedView, image, overscan);
        }

          private @Nullable PannableRenderLayer refreshForPan(K requestedKey, RenderViewKey requestedView,
              int requestedOverscan, Consumer<Graphics2D> renderer) {
            Point pixelDelta = getPixelPanDelta(requestedKey, requestedView, requestedOverscan);
            if ((pixelDelta == null) || ((pixelDelta.x == 0) && (pixelDelta.y == 0))
                || (Math.abs(pixelDelta.x) >= image.getWidth())
                || (Math.abs(pixelDelta.y) >= image.getHeight())) {
                return null;
            }

            int retainedWidth = image.getWidth() - Math.abs(pixelDelta.x);
            int retainedHeight = image.getHeight() - Math.abs(pixelDelta.y);
            int sourceX = Math.max(0, -pixelDelta.x);
            int sourceY = Math.max(0, -pixelDelta.y);
            int retainedX = Math.max(0, pixelDelta.x);
            int retainedY = Math.max(0, pixelDelta.y);
            Area exposedArea = new Area(new Rectangle(0, 0, image.getWidth(), image.getHeight()));
            exposedArea.subtract(new Area(new Rectangle(retainedX, retainedY, retainedWidth, retainedHeight)));

            Graphics2D graphics = image.createGraphics();
            try {
                graphics.setComposite(AlphaComposite.Src);
                graphics.copyArea(sourceX, sourceY, retainedWidth, retainedHeight,
                    pixelDelta.x, pixelDelta.y);
                graphics.setClip(exposedArea);
                graphics.setComposite(AlphaComposite.Clear);
                graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
                graphics.setComposite(AlphaComposite.SrcOver);
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.translate(overscan, overscan);
                exposedArea.transform(AffineTransform.getTranslateInstance(-overscan, -overscan));
                graphics.setClip(exposedArea);
                double pixelScale = requestedView.pixelScale();
                graphics.scale(pixelScale, pixelScale);
                renderer.accept(graphics);
            } catch (RuntimeException exception) {
                clear();
                throw exception;
            } finally {
                graphics.dispose();
            }
            key = requestedKey;
            renderedView = requestedView;
            renderCount++;
            stripRefreshCount++;
            return new PannableRenderLayer(image, -overscan, -overscan, requestedView.pixelScale());
          }

                private @Nullable PannableRenderLayer getReusableLayer(K requestedKey, RenderViewKey requestedView,
                            int requestedOverscan, int requiredMargin) {
            Point pixelDelta = getPixelPanDelta(requestedKey, requestedView, requestedOverscan);
                        int reusableMargin = overscan - deviceOverscan(requiredMargin, requestedView.pixelScale());
                        if ((pixelDelta == null) || (Math.abs(pixelDelta.x) > reusableMargin)
                                || (Math.abs(pixelDelta.y) > reusableMargin)) {
                return null;
            }
            return new PannableRenderLayer(image, pixelDelta.x - overscan, pixelDelta.y - overscan,
                  requestedView.pixelScale());
          }

          private @Nullable Point getPixelPanDelta(K requestedKey, RenderViewKey requestedView,
              int requestedOverscan) {
            if ((image == null) || (renderedView == null) || !requestedKey.equals(key)
                || (deviceOverscan(requestedOverscan, requestedView.pixelScale()) != overscan)
                || (requestedView.width() != renderedView.width())
                || (requestedView.height() != renderedView.height())
                || (requestedView.scaleBits() != renderedView.scaleBits())
                || (requestedView.pixelScaleBits() != renderedView.pixelScaleBits())) {
                return null;
            }

            double scale = Double.longBitsToDouble(requestedView.scaleBits()) * requestedView.pixelScale();
            double deltaX = (Double.longBitsToDouble(requestedView.centerXBits())
                - Double.longBitsToDouble(renderedView.centerXBits())) * scale;
            double deltaY = (Double.longBitsToDouble(requestedView.centerYBits())
                - Double.longBitsToDouble(renderedView.centerYBits())) * scale;
            int pixelDeltaX = (int) Math.rint(deltaX);
            int pixelDeltaY = (int) Math.rint(deltaY);
            if (!Double.isFinite(deltaX) || !Double.isFinite(deltaY)
                || (Math.abs(deltaX - pixelDeltaX) > 0.000_001)
                || (Math.abs(deltaY - pixelDeltaY) > 0.000_001)) {
                return null;
            }
            return new Point(pixelDeltaX, pixelDeltaY);
        }

        void clear() {
            if (image != null) {
                image.flush();
            }
            key = null;
            renderedView = null;
            image = null;
            overscan = 0;
        }

        int getRenderCount() {
            return renderCount;
        }

        int getReuseCount() {
            return reuseCount;
        }

        int getStripRefreshCount() {
            return stripRefreshCount;
        }

        int getFullRenderCount() {
            return fullRenderCount;
        }

        boolean hasImage() {
            return image != null;
        }
    }

    static final class PreparedRenderData<K, V> {
        private K key;
        private V value;
        private int preparationCount;

        V prepare(K requestedKey, Supplier<V> preparer) {
            if ((value != null) && requestedKey.equals(key)) {
                return value;
            }
            V preparedValue = preparer.get();
            key = requestedKey;
            value = preparedValue;
            preparationCount++;
            return preparedValue;
        }

        @Nullable V get(K requestedKey) {
            return ((value != null) && requestedKey.equals(key)) ? value : null;
        }

        void clear() {
            key = null;
            value = null;
        }

        int getPreparationCount() {
            return preparationCount;
        }

        @Nullable K getKey() {
            return key;
        }
    }

    static int deviceExtent(int logicalExtent, double pixelScale) {
        return (int) Math.ceil((logicalExtent * pixelScale) - 0.000_001);
    }

    static int deviceOverscan(int logicalOverscan, double pixelScale) {
        return (int) Math.floor((logicalOverscan * pixelScale) + 0.000_001);
    }

    static double devicePixelScale(AffineTransform transform) {
        double scale = transform.getScaleX();
        boolean uniform = (transform.getShearX() == 0.0) && (transform.getShearY() == 0.0)
              && (Math.abs(scale - transform.getScaleY()) < 0.000_001);
        return (uniform && Double.isFinite(scale) && (scale > 0.0)) ? scale : 1.0;
    }

    /**
     * Aligns the user-space origin to a whole physical pixel and removes the display scale so physical-resolution
     * rasters are copied without resampling. Falls back to scaling the raster when the target scale differs.
     */
    static void prepareLayerBlit(Graphics2D graphics, double pixelScale) {
        AffineTransform transform = graphics.getTransform();
        if ((transform.getShearX() == 0.0) && (transform.getShearY() == 0.0)
              && (Math.abs(transform.getScaleX() - pixelScale) < 0.000_001)
              && (Math.abs(transform.getScaleY() - pixelScale) < 0.000_001)) {
            graphics.setTransform(AffineTransform.getTranslateInstance(
                  roundDeviceTranslation(transform.getTranslateX()),
                  roundDeviceTranslation(transform.getTranslateY())));
        } else {
            graphics.scale(1.0 / pixelScale, 1.0 / pixelScale);
        }
    }

    static void drawLayerImage(Graphics2D graphics, PannableRenderLayer layer) {
        Graphics2D layerGraphics = (Graphics2D) graphics.create();
        try {
            prepareLayerBlit(layerGraphics, layer.pixelScale());
            layerGraphics.drawImage(layer.image(), layer.drawX(), layer.drawY(), null);
        } finally {
            layerGraphics.dispose();
        }
    }

    static void drawRenderLayer(Graphics2D graphics, BufferedImage image, double alpha) {
        drawRenderLayer(graphics, image, 0, 0, alpha);
    }

    static void drawRenderLayer(Graphics2D graphics, BufferedImage image, int x, int y, double alpha) {
        paintLayerWithAlpha(graphics, alpha, layerGraphics -> layerGraphics.drawImage(image, x, y, null));
    }

    static void drawRenderLayer(Graphics2D graphics, BufferedImage image, double pixelScale, double alpha) {
        paintLayerWithAlpha(graphics, alpha, layerGraphics -> {
            prepareLayerBlit(layerGraphics, pixelScale);
            layerGraphics.drawImage(image, 0, 0, null);
        });
    }

    static void drawPannableRenderLayer(Graphics2D graphics, PannableRenderLayer layer,
          int width, int height, double alpha) {
        int sourceX = -layer.drawX();
        int sourceY = -layer.drawY();
        int deviceWidth = deviceExtent(width, layer.pixelScale());
        int deviceHeight = deviceExtent(height, layer.pixelScale());
        paintLayerWithAlpha(graphics, alpha, layerGraphics -> {
            prepareLayerBlit(layerGraphics, layer.pixelScale());
            layerGraphics.drawImage(layer.image(), 0, 0, deviceWidth, deviceHeight,
                  sourceX, sourceY, sourceX + deviceWidth, sourceY + deviceHeight, null);
        });
    }

        static AffineTransform transformPannableSnapshot(
            PannableRenderLayerSnapshot<?> snapshot, RenderViewKey requestedView) {
          RenderViewKey renderedView = snapshot.renderedView();
          double renderedScale = Double.longBitsToDouble(renderedView.scaleBits());
          double requestedScale = Double.longBitsToDouble(requestedView.scaleBits());
          double scaleRatio = requestedScale / renderedScale;
          double renderedCenterX = Double.longBitsToDouble(renderedView.centerXBits());
          double renderedCenterY = Double.longBitsToDouble(renderedView.centerYBits());
          double requestedCenterX = Double.longBitsToDouble(requestedView.centerXBits());
          double requestedCenterY = Double.longBitsToDouble(requestedView.centerYBits());
          double renderedPixelScale = renderedView.pixelScale();
          double translateX = requestedView.width() / 2.0
              - (scaleRatio * renderedView.width() / 2.0)
              + ((requestedCenterX - renderedCenterX) * requestedScale)
              - (scaleRatio * snapshot.overscan() / renderedPixelScale);
          double translateY = requestedView.height() / 2.0
              - (scaleRatio * renderedView.height() / 2.0)
              + ((requestedCenterY - renderedCenterY) * requestedScale)
              - (scaleRatio * snapshot.overscan() / renderedPixelScale);
          AffineTransform transform = AffineTransform.getTranslateInstance(translateX, translateY);
          transform.scale(scaleRatio / renderedPixelScale, scaleRatio / renderedPixelScale);
          return transform;
        }

    static void drawPannableSnapshot(Graphics2D graphics, PannableRenderLayerSnapshot<?> snapshot,
          RenderViewKey requestedView, double alpha) {
        AffineTransform transform = transformPannableSnapshot(snapshot, requestedView);
        paintLayerWithAlpha(graphics, alpha, layerGraphics -> {
            layerGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                  RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            layerGraphics.drawImage(snapshot.image(), transform, null);
        });
    }

        private record FactionLogoKey(int gameYear, String factionCode) {
        }

        private record ScaledFactionLogoKey(FactionLogoKey logoKey, int width, int height) {
        }

        private record FactionLogoImage(BufferedImage tinted, BufferedImage shadow) {
        }

        private record FactionLogoCandidate(TerritoryComponent component, int priority, double projectedArea,
            Rectangle2D.Double bounds, FactionLogoImage image) {
        }

        static final class StaticCartographyPreparationQueue<K> {
            private final BooleanSupplier isShowing;
            private final Consumer<Runnable> eventLoopScheduler;
            private final Consumer<K> preparer;
            private K latestRequest;
            private boolean dispatchPending;

            StaticCartographyPreparationQueue(BooleanSupplier isShowing, Consumer<Runnable> eventLoopScheduler,
                  Consumer<K> preparer) {
                this.isShowing = isShowing;
                this.eventLoopScheduler = eventLoopScheduler;
                this.preparer = preparer;
            }

            void request(K requestedKey) {
                if (!isShowing.getAsBoolean()) {
                    return;
                }
                latestRequest = requestedKey;
                if (dispatchPending) {
                    return;
                }
                dispatchPending = true;
                eventLoopScheduler.accept(this::dispatch);
            }

            void cancel() {
                latestRequest = null;
            }

            private void dispatch() {
                dispatchPending = false;
                K requestedKey = latestRequest;
                latestRequest = null;
                if ((requestedKey != null) && isShowing.getAsBoolean()) {
                    preparer.accept(requestedKey);
                }
            }
        }

        static final class LatestBackgroundPreparationQueue<K, V> {
            private final BooleanSupplier isActive;
            private final Consumer<Runnable> backgroundScheduler;
            private final Consumer<Runnable> eventLoopScheduler;
            private final Function<K, V> preparer;
            private final BiConsumer<K, V> installer;
            private final BiConsumer<K, Throwable> failureHandler;
            private final Consumer<V> discarder;
            private K pendingRequest;
            private K inFlightRequest;
            private boolean workerRunning;
            private long generation;
            private long inFlightGeneration;

            LatestBackgroundPreparationQueue(BooleanSupplier isActive,
                  Consumer<Runnable> backgroundScheduler, Consumer<Runnable> eventLoopScheduler,
                  Function<K, V> preparer, BiConsumer<K, V> installer,
                  BiConsumer<K, Throwable> failureHandler, Consumer<V> discarder) {
                this.isActive = isActive;
                this.backgroundScheduler = backgroundScheduler;
                this.eventLoopScheduler = eventLoopScheduler;
                this.preparer = preparer;
                this.installer = installer;
                this.failureHandler = failureHandler;
                this.discarder = discarder;
            }

            void request(K requestedKey) {
                if (!isActive.getAsBoolean()) {
                    return;
                }
                if (requestedKey.equals(pendingRequest)) {
                    dispatchIfIdle();
                    return;
                }
                if (requestedKey.equals(inFlightRequest) && (inFlightGeneration == generation)) {
                    pendingRequest = null;
                    return;
                }
                pendingRequest = requestedKey;
                dispatchIfIdle();
            }

            void cancel() {
                pendingRequest = null;
                generation++;
            }

            private void dispatchIfIdle() {
                if (workerRunning || (pendingRequest == null) || !isActive.getAsBoolean()) {
                    return;
                }
                K request = pendingRequest;
                pendingRequest = null;
                inFlightRequest = request;
                workerRunning = true;
                long requestGeneration = generation;
                inFlightGeneration = requestGeneration;
                backgroundScheduler.accept(() -> prepare(request, requestGeneration));
            }

            private void prepare(K request, long requestGeneration) {
                V preparedValue = null;
                Throwable failure = null;
                try {
                    preparedValue = preparer.apply(request);
                } catch (RuntimeException | Error exception) {
                    failure = exception;
                }
                V completedValue = preparedValue;
                Throwable completedFailure = failure;
                eventLoopScheduler.accept(() -> complete(
                      request, requestGeneration, completedValue, completedFailure));
            }

            private void complete(K request, long requestGeneration, V preparedValue,
                  @Nullable Throwable failure) {
                workerRunning = false;
                inFlightRequest = null;
                boolean resultIsCurrent = (requestGeneration == generation)
                      && isActive.getAsBoolean() && (pendingRequest == null);
                if (resultIsCurrent) {
                    if (failure == null) {
                        installer.accept(request, preparedValue);
                    } else {
                        failureHandler.accept(request, failure);
                    }
                } else if (failure == null) {
                    discarder.accept(preparedValue);
                }
                dispatchIfIdle();
            }
        }

            record SemanticZoomProfile(double territoryAlpha, double factionLogoAlpha,
                double systemContactAlpha, double strategicContactAlpha, double systemDetailAlpha,
                double detailedOverlayAlpha,
                double ordinaryLabelAlpha,
                double routeLabelAlpha, double routeBadgeAlpha, double hpgNetworkAlpha,
                double capitalAlpha, double missionOperationAlpha,
                    double urgentOperationAlpha, double currentLocationAlpha, double serviceAlpha,
                    double stellarDetailAlpha) {
        static SemanticZoomProfile create(double scale, double semanticReference) {
            double boundedReference = Math.clamp(semanticReference, 2.4, 3.6);
            double atlasEnd = Math.clamp(boundedReference / 3.0, 0.8, 1.0);
            double navigationEnd = Math.clamp(boundedReference * 0.8, 2.4, 3.0);
            double navigationAlpha = fadeBetween(scale, atlasEnd, navigationEnd);
            double systemDetailStart = Math.clamp(boundedReference * 1.1, 3.0, 4.0);
            double fullSystemDetail = Math.clamp(boundedReference * 1.6, 4.2, 5.6);
            double systemDetailAlpha = fadeBetween(scale, systemDetailStart, fullSystemDetail);
            double ordinaryLabelStart = Math.clamp(boundedReference * 1.2, 3.4, 4.2);
            double ordinaryLabelAlpha = fadeBetween(scale, ordinaryLabelStart, fullSystemDetail);
            double stellarDetailAlpha = fadeBetween(scale,
                  Math.max(systemDetailStart, fullSystemDetail - 0.6), fullSystemDetail);
            double territoryAlpha = TERRITORY_LAYER_OPACITY;

            return new SemanticZoomProfile(
                  territoryAlpha,
                  1.0 - navigationAlpha,
                  1.0 - systemDetailAlpha,
                  1.0 - systemDetailAlpha,
                  systemDetailAlpha,
                  navigationAlpha,
                  ordinaryLabelAlpha,
                  navigationAlpha,
                  fadeBetween(navigationAlpha, 0.35, 0.85),
                  interpolate(0.65, 1.0, navigationAlpha),
                  interpolate(0.75, 1.0, navigationAlpha),
                  navigationAlpha,
                  interpolate(0.68, 1.0, navigationAlpha),
                  systemDetailAlpha,
                  systemDetailAlpha,
                  stellarDetailAlpha);
        }
    }

    record TerritoryVisualProfile(double secondaryDetailAlpha, double disputedBandWidth) {
        /**
         * Disputed-territory stripes have a fixed width on the map, so they scale with the zoom instead of being redrawn
         * at a new phase for every zoom level.
         */
        static final double DISPUTED_BAND_WIDTH_LIGHT_YEARS = 4.0;

        static TerritoryVisualProfile create(double scale) {
            double detailAlpha = fadeBetween(scale, 1.8, 3.2);
            return new TerritoryVisualProfile(detailAlpha, DISPUTED_BAND_WIDTH_LIGHT_YEARS * scale);
        }
    }

    record SystemMarkerLayout(double centerX, double centerY, double size,
          RouteMarkerState routeState, boolean selected, boolean hovered, double ownershipRadius,
          double navigationRadius, double selectedRadius, double hoveredRadius, double externalOrbitRadius) {
        static SystemMarkerLayout create(double centerX, double centerY, double size,
              RouteMarkerState routeState, boolean selected, boolean hovered) {
            double ownershipRadius = size + 2.8;
            double selectedRadius = ownershipRadius + 3.0;
            double hoveredRadius = selectedRadius + 3.0;
            double navigationOrbitRadius = navigationClearanceRadius(hoveredRadius) + 1.25;
            double navigationRadius = switch (routeState) {
                case NONE -> 0.0;
                case PLANNED, ACTIVE -> navigationOrbitRadius;
            };
            double externalOrbitRadius = Math.hypot(hoveredRadius, hoveredRadius) + 0.55;
            if (routeState != RouteMarkerState.NONE) {
                externalOrbitRadius = navigationOrbitRadius;
            }
            return new SystemMarkerLayout(centerX, centerY, size, routeState, selected, hovered,
                  ownershipRadius, navigationRadius, selectedRadius, hoveredRadius, externalOrbitRadius);
        }

        double navigationClearanceRadius() {
            return navigationClearanceRadius(hoveredRadius);
        }

        private static double navigationClearanceRadius(double hoveredRadius) {
            return Math.hypot(hoveredRadius, hoveredRadius) + 0.55 + 3.0;
        }

        Point2D.Double operationAnchor() {
            return operationAnchor(operationMarkerRadius(size, 1.0), 1.0);
        }

        Point2D.Double operationAnchor(double expansion) {
            return operationAnchor(operationMarkerRadius(size, 1.0), expansion);
        }

        Point2D.Double operationAnchor(double markerRadius, double expansion) {
            double radialOffset = externalOrbitRadius + markerRadius + externalOrbitGap(3.0, 4.0);
            return expandedAnchor(diagonalAnchor(-1.0, -1.0, radialOffset), expansion);
        }

        Point2D.Double playerBaseAnchor(double markerRadius, double expansion) {
            double compactOffset = ownershipRadius + markerRadius + 1.5;
            double detailedOffset = externalOrbitRadius + markerRadius + externalOrbitGap(3.0, 4.0);
            Point2D.Double compactAnchor = diagonalAnchor(-1.0, 1.0, compactOffset);
            Point2D.Double detailedAnchor = diagonalAnchor(-1.0, 1.0, detailedOffset);
            double clampedExpansion = Math.clamp(expansion, 0.0, 1.0);
            return new Point2D.Double(interpolate(compactAnchor.x, detailedAnchor.x, clampedExpansion),
                  interpolate(compactAnchor.y, detailedAnchor.y, clampedExpansion));
        }

        double overrideRadius() {
            return ownershipRadius + 2.5;
        }

        double orthogonalExternalOrbitRadius() {
            return routeState == RouteMarkerState.NONE
                  ? hoveredRadius + 0.55
                  : externalOrbitRadius;
        }

        Point2D.Double gmEditedAnchor() {
            return gmEditedAnchor(1.0);
        }

        Point2D.Double gmEditedAnchor(double expansion) {
            double verticalRadius = gmEditedMarkerSize(size) / 2.0 + 1.2;
            return expandedAnchor(new Point2D.Double(centerX,
                  centerY + orthogonalExternalOrbitRadius() + verticalRadius
                        + externalOrbitGap(3.0, 4.0)), expansion);
        }

        Point2D.Double capitalAnchor(int markerIndex, int markerCount) {
            return capitalAnchor(markerIndex, markerCount, 1.0);
        }

        Point2D.Double capitalAnchor(int markerIndex, int markerCount, double expansion) {
            Rectangle2D.Double markerBounds = capitalBandMarkerBounds(new Point2D.Double(), size);
            double markerSpacing = markerBounds.width + 2.0;
            double horizontalOffset = (markerIndex - ((markerCount - 1) / 2.0)) * markerSpacing;
            double bandShift = 0.0;
            if (markerCount > 1) {
                double rightmostX = centerX + (((markerCount - 1) / 2.0) * markerSpacing);
                double shipLeft = shipAnchor().x - (CURRENT_LOCATION_ICON_SIZE / 2.0);
                bandShift = Math.min(0.0,
                      shipLeft - 2.0 - (rightmostX + (markerBounds.width / 2.0)));
            }
            return expandedAnchor(new Point2D.Double(centerX + horizontalOffset + bandShift,
                centerY - orthogonalExternalOrbitRadius() - (markerBounds.height / 2.0)
                      - externalOrbitGap(3.0, 4.0)), expansion);
        }

        Point2D.Double routeBadgeAnchor(double badgeDiameter) {
            return routeBadgeAnchor(badgeDiameter, 1.0);
        }

        Point2D.Double routeBadgeAnchor(double badgeDiameter, double expansion) {
            double radialOffset = externalOrbitRadius + (badgeDiameter / 2.0)
                  + externalOrbitGap(3.0, 4.0);
            return expandedAnchor(diagonalAnchor(1.0, 1.0, radialOffset), expansion);
        }

        Point2D.Double routeStatusAnchor(double markerRadius) {
            return routeStatusAnchor(markerRadius, 1.0);
        }

        Point2D.Double routeStatusAnchor(double markerRadius, double expansion) {
            double slotSeparation = Math.max(18.0, size * 1.25);
            double radialOffset = externalOrbitRadius + markerRadius + slotSeparation;
            return expandedAnchor(new Point2D.Double(centerX + radialOffset, centerY), expansion);
        }

        Point2D.Double hpgStationAnchor(double markerRadius) {
            double radialOffset = externalOrbitRadius + markerRadius + externalOrbitGap(3.0, 4.0);
            return new Point2D.Double(centerX - radialOffset, centerY);
        }

        double routeStatusLabelX(double markerRadius) {
            return routeStatusAnchor(markerRadius).x + markerRadius + 3.0;
        }

        Point2D.Double shipAnchor() {
            return shipAnchor(1.0);
        }

        Point2D.Double shipAnchor(double expansion) {
            double iconClearance = CURRENT_LOCATION_ICON_SIZE / 2.0;
            double radialOffset = externalOrbitRadius + iconClearance + externalOrbitGap(3.0, 5.0);
            Point2D.Double detailedAnchor = diagonalAnchor(1.0, -1.0, radialOffset);
            if (CURRENT_LOCATION_ICON == null) {
                return expandedAnchor(detailedAnchor, expansion);
            }
            double halfIconSize = CURRENT_LOCATION_ICON_SIZE / 2.0;
            Point2D.Double alignedDetailedAnchor = new Point2D.Double(
                  Math.round(detailedAnchor.x - halfIconSize) + halfIconSize,
                  Math.round(detailedAnchor.y - halfIconSize) + halfIconSize);
            return expandedAnchor(alignedDetailedAnchor, expansion);
        }

        double labelX() {
            return centerX + Math.max(size * 1.8, hoveredRadius + 3.0);
        }

        private double externalOrbitGap(double compactGap, double expandedGap) {
            double expansion = Math.clamp((size - 3.0) / 8.0, 0.0, 1.0);
            return interpolate(compactGap, expandedGap, expansion);
        }

          private Point2D.Double diagonalAnchor(double horizontalDirection, double verticalDirection,
              double radialOffset) {
            double componentOffset = radialOffset / Math.sqrt(2.0);
            return new Point2D.Double(centerX + (horizontalDirection * componentOffset),
                  centerY + (verticalDirection * componentOffset));
        }

          private Point2D.Double expandedAnchor(Point2D.Double detailedAnchor, double expansion) {
            double clampedExpansion = Math.clamp(expansion, 0.0, 1.0);
            return new Point2D.Double(interpolate(centerX, detailedAnchor.x, clampedExpansion),
                interpolate(centerY, detailedAnchor.y, clampedExpansion));
          }
    }

        private SystemMarkerLayout createSystemMarkerLayout(PlanetarySystem system, double size,
                    RouteMarkerState routeState) {
                return createSystemMarkerLayout(system, size, routeState, null);
        }

        private SystemMarkerLayout createSystemMarkerLayout(PlanetarySystem system, double size,
                    RouteMarkerState routeState, @Nullable PlanetarySystem hoveredSystem) {
                boolean selected = isSameSystem(system, selectedSystem);
                boolean hovered = isSelectionAnimationTarget(system)
                            || (!selected && isSameSystem(system, hoveredSystem));
                return SystemMarkerLayout.create(map2scrX(system.getX()), map2scrY(system.getY()), size,
                            routeState, selected, hovered);
        }

    private static final Vector2d[] BASE_HEX_COORDS = {
          new Vector2d(1.0, 0.0),
          new Vector2d(Math.cos(Math.PI / 3.0), Math.sin(Math.PI / 3.0)),
          new Vector2d(Math.cos(2.0 * Math.PI / 3.0), Math.sin(2.0 * Math.PI / 3.0)),
          new Vector2d(-1.0, 0.0),
          new Vector2d(Math.cos(4.0 * Math.PI / 3.0), Math.sin(4.0 * Math.PI / 3.0)),
          new Vector2d(Math.cos(5.0 * Math.PI / 3.0), Math.sin(5.0 * Math.PI / 3.0))
    };

    private final JLayeredPane pane;
    private final JPanel mapPanel;
    private final JPanel optionControl;
    private final JViewport optionView;
    private final JPanel optionPanel;

    // Map view options
    private final JRadioButton optFactions;
    private final JRadioButton optTech;
    private final JRadioButton optIndustry;
    private final JRadioButton optRawMaterials;
    private final JRadioButton optOutput;
    private final JRadioButton optAgriculture;
    private final JRadioButton optPopulation;
    private final JRadioButton optHPG;
    private final JRadioButton optRecharge;
    private final JRadioButton optAcademies;
    private final JRadioButton optHiringHalls;
    private final JRadioButton optDiseases;

    private final JCheckBox optEmptySystems;
    private final JCheckBox optHPGNetwork;
    private final ImmersiveComboBox<HpgNetworkDetail> optHpgNetworkDetail;
    private final JCheckBox optCapitals;
    private final JCheckBox optRechargeMarkers;
    private final ImmersiveComboBox<CapitalDisplayDetail> optCapitalDetail;
    private final JCheckBox optTerritory;
    private final JCheckBox optEmblems;
    private final JCheckBox optAdministrativeBoundaries;
    private final ImmersiveComboBox<AdministrativeDisplayDetail> optAdministrativeDetail;
    private final JCheckBox optOperations;
    private final JCheckBox optReachability;
    private final ImmersiveSpinner reachabilityHops;
    private final JCheckBox optMeasureDistance;

    private final Timer layerAnimationTimer;
    private final Timer selectionAnimationTimer;
    private final Timer proposedRouteAnimationTimer;
    private final Timer travelAnimationTimer;
    private final Timer systemDiveAnimationTimer;
    private final Timer zoomSettlingTimer;
    private final Timer zoomAnimationTimer;
    private final Timer ambientAnimationTimer;
    private final long ambientAnimationEpoch = System.nanoTime();
    private RoutePulse routePulse;
    private Rectangle routePulseRepaintBounds;
    private Rectangle currentLocationAmbientBounds;
    private boolean currentLocationCharging;
    private Rectangle2D currentLocationShipBounds;
    private Point2D.Double currentLocationRingCenter;
    private double currentLocationRingRadius;
    private NextJumpProgressKey nextJumpProgressKey;
    private NextJumpStatus nextJumpStatus;
    private int lastNavigationLightState = -1;
    private long zoomAnimationStartTime;
    private double zoomAnimationStartScale;
    private double zoomAnimationTargetScale;
    private double zoomAnchorScreenX;
    private double zoomAnchorScreenY;
    private double zoomAnchorMapX;
    private double zoomAnchorMapY;
    private boolean optionPanelHidden;
    private Component layerControlsInvoker;
    private boolean layerDismissalListenerInstalled;
    private final AWTEventListener layerDismissalListener = this::dismissLayersOnOutsideClick;
    private JDialog mapLegendDialog;
    private boolean optionPanelAnimating;
    private long optionPanelAnimationStartTime;
    private long optionPanelAnimationDuration;
    private double optionPanelAnimationStartExpansion;
    private double optionPanelAnimationTargetExpansion;
    private double optionPanelExpansion;
    private boolean territoryLayerAnimating;
    private boolean territoryLayerSettling;
    private long territoryLayerAnimationStartTime;
    private long territoryLayerAnimationDuration;
    private double territoryLayerAnimationStartAlpha = 1.0;
    private double territoryLayerAnimationTargetAlpha = 1.0;
    private double territoryLayerAlpha = 1.0;
    private boolean hpgNetworkLayerAnimating;
    private long hpgNetworkLayerAnimationStartTime;
    private long hpgNetworkLayerAnimationDuration;
    private double hpgNetworkLayerAnimationStartAlpha;
    private double hpgNetworkLayerAnimationTargetAlpha;
    private double hpgNetworkLayerAlpha;
    private boolean operationsLayerAnimating;
    private long operationsLayerAnimationStartTime;
    private long operationsLayerAnimationDuration;
    private double operationsLayerAnimationStartAlpha = 1.0;
    private double operationsLayerAnimationTargetAlpha = 1.0;
    private double operationsLayerAlpha = 1.0;
    private boolean mapModeAnimating;
    private long mapModeAnimationStartTime;
    private long mapModeAnimationDuration;
    private double mapModeAnimationStartProgress = 1.0;
    private double mapModeAnimationProgress = 1.0;
    private MapMode previousMapMode = MapMode.FACTION;
    private MapMode targetMapMode = MapMode.FACTION;
        private MapModeTransitionCacheStage mapModeTransitionCacheStage =
            MapModeTransitionCacheStage.INACTIVE;
        private boolean mapModeTransitionSettling;

    private ArrayList<PlanetarySystem> systems;
    private SystemSpatialIndex systemSpatialIndex;

    private JumpPath jumpPath;
    private Campaign campaign;
    private final InnerStellarMapConfig conf = new InnerStellarMapConfig();
    private final CampaignGUI hqView;
    private PlanetarySystem selectedSystem = null;
    private String selectionAnimationSystemId = null;
    private long selectionAnimationStartTime;
    private double selectionAnimationProgress = 1.0;
    private long proposedRouteAnimationStartTime;
    private long proposedRouteAnimationDuration;
    private double proposedRouteAnimationProgress = 1.0;
    private boolean travelVisualStateInitialized;
    private String observedCurrentSystemId;
    private List<String> observedActiveRouteSystemIds = List.of();
    private boolean observedActiveRouteExists;
    private List<String> cachedProposedRouteSystemIds = List.of();
    private List<String> activatingRouteSystemIds = List.of();
    private long routeActivationStartTime;
    private double routeActivationProgress = 1.0;
    private String systemHopOriginId;
    private String systemHopDestinationId;
    private long systemHopLastTickTime;
    private double systemHopProgress = 1.0;
    private long systemDiveAnimationStartTime;
    private double systemDiveStartCenterX;
    private double systemDiveStartCenterY;
    private double systemDiveStartScale;
    private double systemDiveTargetCenterX;
    private double systemDiveTargetCenterY;
    private double systemDiveTargetScale;
    private double systemDiveAnimationProgress = 1.0;
    private PlanetarySystem systemDiveTarget;
    private SystemDiveFrame systemDiveReturnFrame;
    private boolean systemDiveReturning;
    private Runnable systemDiveCompletion;
    private boolean zoomInteractionActive;
    private NavigationRouteAnalysis.Reachability cachedReachability;
    private long reachabilityRevision;
    private PathAssessment cachedProposedRouteAssessment = emptyPathAssessment();
    private PathAssessment cachedActiveRouteAssessment = emptyPathAssessment();
    private MeasurementState measurementState = MeasurementState.inactive();
    private PlanetarySystem measurementHoverSystem;
    private LegAssessment cachedMeasurementAssessment;
    private Point lastMousePos = null;
    private int mouseMod = 0;
    private final MapPointerGesture mapPointerGesture = new MapPointerGesture();
    private double paintPixelScale = 1.0;
    private RoutePlanningHandler routePlanningHandler = NO_ROUTE_PLANNING_HANDLER;

    private transient double minX;
    private transient double minY;
    private transient double maxX;
    private transient double maxY;
    private transient LocalDate now;
    private final PreparedRenderData<TerritoryDataKey, TerritoryAtlas> preparedTerritoryAtlas =
          new PreparedRenderData<>();
    private final PreparedRenderData<SystemRenderDataKey, Map<String, SystemRenderData>> preparedSystemRenderData =
          new PreparedRenderData<>();
    private final RenderLayerCache<RenderViewKey> backgroundRenderCache = new RenderLayerCache<>();
        private final PannableRenderLayerCache<TerritoryDataKey> territoryRenderCache =
            new PannableRenderLayerCache<>();
        private final PannableRenderLayerCache<AdministrativeRenderKey> administrativeRenderCache =
                    new PannableRenderLayerCache<>();
    private final PannableRenderLayerCache<RetainedCartographyKey> retainedCartographyRenderCache =
          new PannableRenderLayerCache<>();
        private final PannableRenderLayerCache<RetainedCartographyKey> retainedSystemArtRenderCache =
            new PannableRenderLayerCache<>();
        private final PannableRenderLayerCache<RetainedNavigationKey> retainedNavigationRenderCache =
                    new PannableRenderLayerCache<>();
        private final PannableRenderLayerCache<RetainedNavigationKey> mapModeTransitionBaseRenderCache =
            new PannableRenderLayerCache<>();
        private final PannableRenderLayerCache<RetainedCartographyKey> mapModeTransitionSystemRenderCache =
            new PannableRenderLayerCache<>();
        private final PannableRenderLayerCache<RetainedCartographyKey> previousMapModeRenderCache =
            new PannableRenderLayerCache<>();
        private final PannableRenderLayerCache<RetainedCartographyKey> targetMapModeRenderCache =
            new PannableRenderLayerCache<>();
    private final RenderLayerCache<FactionLogoRenderKey> factionLogoRenderCache = new RenderLayerCache<>();
    private final MapTileLayer baseTiles = new MapTileLayer(true, TILE_LINE_MARGIN, this::repaintMapPanel);
    private final MapTileLayer administrativeTiles = new MapTileLayer(false, TILE_LINE_MARGIN,
          this::repaintMapPanel);
    private final MapTileLayer hpgTiles = new MapTileLayer(false, TILE_LINE_MARGIN, this::repaintMapPanel);
    private final MapTileLayer starTiles = new MapTileLayer(false, 0, this::repaintMapPanel);
    private final MapTileLayer mapModeArtTiles = new MapTileLayer(false, 0, this::repaintMapPanel);
    private boolean tiledMapActive;
    /** Outlaw marker state per system id, valid for {@link #outlawCacheInputs}. Accessed on the event thread only. */
    private final Map<String, Boolean> outlawedSystems = new HashMap<>();
    private @Nullable OutlawCacheInputs outlawCacheInputs;
    private Map<String, Double> outlawCacheRegard = Map.of();
    private Map<String, Double> outlawCacheClimateRegard = Map.of();
    private final StaticCartographyPreparationQueue<TerritoryDataKey> territoryPreparationQueue =
          new StaticCartographyPreparationQueue<>(this::isShowing, SwingUtilities::invokeLater,
                this::prepareRequestedStaticCartography);
            private final LatestBackgroundPreparationQueue<RetainedCartographyRenderRequest, BufferedImage>
                retainedCartographyPreparationQueue = new LatestBackgroundPreparationQueue<>(this::isShowing,
                RETAINED_TERRITORY_RENDERER::execute, SwingUtilities::invokeLater,
                    InterstellarMapPanel::renderRetainedCartographyTerritory,
                    this::installRetainedCartography, (request, failure) ->
                        LOGGER.error("Failed to prepare retained cartography raster", failure), BufferedImage::flush);
                private boolean retainedCartographyProvisional;
    private long cartographyDataRevision;
    private final Map<FactionLogoKey, FactionLogoImage> factionLogoImages = new HashMap<>();
    private final Map<ScaledFactionLogoKey, FactionLogoImage> scaledFactionLogoImages =
          new LinkedHashMap<>(64, 0.75f, true) {
              @Override
              protected boolean removeEldestEntry(Map.Entry<ScaledFactionLogoKey, FactionLogoImage> eldest) {
                  return size() > MAX_SCALED_FACTION_LOGOS;
              }
          };
    private final Set<FactionLogoKey> missingFactionLogoImages = new HashSet<>();
    private @Nullable TerritoryAtlas factionLogoLayoutAtlas;
    private @Nullable FactionLogoLayoutKey factionLogoLayoutKey;
    private List<PlacedFactionLogo> factionLogoLayout = List.of();
    private MapPresentationData mapPresentationData = MapPresentationData.empty();
    private Map<String, SystemRenderData> systemLabelWidthRenderData = Map.of();
    private Font systemLabelWidthFont;
    private FontRenderContext systemLabelWidthFontRenderContext;
    private double maximumSystemLabelWidth;

    public InterstellarMapPanel(Campaign campaign, CampaignGUI view) {
        this.campaign = campaign;
        systems = this.campaign.getSystems();
        systemSpatialIndex = new SystemSpatialIndex(systems);
        refreshMapPresentationData();
        hqView = view;
        jumpPath = new JumpPath();
        optionPanelHidden = true;
        layerAnimationTimer = new Timer(LAYER_ANIMATION_DELAY_MS, e -> updateLayerAnimations());
        layerAnimationTimer.setCoalesce(true);
        selectionAnimationTimer = new Timer(SELECTION_ANIMATION_DELAY_MS, e -> updateSelectionAnimation());
        selectionAnimationTimer.setCoalesce(true);
                proposedRouteAnimationTimer = new Timer(PROPOSED_ROUTE_ANIMATION_DELAY_MS,
              e -> updateProposedRouteAnimation());
                proposedRouteAnimationTimer.setCoalesce(true);
                travelAnimationTimer = new Timer(TRAVEL_ANIMATION_DELAY_MS, e -> updateTravelAnimations());
                travelAnimationTimer.setCoalesce(true);
                systemDiveAnimationTimer = new Timer(SYSTEM_DIVE_ANIMATION_DELAY_MS,
              e -> updateSystemDiveAnimation());
                systemDiveAnimationTimer.setCoalesce(true);
            zoomSettlingTimer = new Timer(ZOOM_SETTLE_DELAY_MS, e -> finishZoomInteraction());
            zoomSettlingTimer.setRepeats(false);
            zoomAnimationTimer = new Timer(ZOOM_ANIMATION_DELAY_MS, e -> updateZoomAnimation());
            zoomAnimationTimer.setCoalesce(true);
            ambientAnimationTimer = new Timer(AMBIENT_ANIMATION_DELAY_MS, e -> updateAmbientAnimation());
            ambientAnimationTimer.setCoalesce(true);
            ToolTipManager.sharedInstance().registerComponent(this);

        setBorder(BorderFactory.createLineBorder(Color.black));

        addKeyListener(new KeyAdapter() {
            /** Handle the key pressed event from the text field. */
            @Override
            public void keyPressed(KeyEvent e) {
                int keyCode = e.getKeyCode();
                if ((keyCode == KeyEvent.VK_ESCAPE) && measurementState.enabled()) {
                    stopMeasuring();
                    return;
                }
                boolean moved = false;
                if (keyCode == KeyEvent.VK_LEFT) {
                    cancelZoomAnimation();
                    conf.centerY -= 1.0;
                    moved = true;
                }
                if (keyCode == KeyEvent.VK_RIGHT) {
                    cancelZoomAnimation();
                    conf.centerY += 1.0;
                    moved = true;
                }
                if (keyCode == KeyEvent.VK_DOWN) {
                    cancelZoomAnimation();
                    conf.centerX += 1.0;
                    moved = true;
                }
                if (keyCode == KeyEvent.VK_UP) {
                    cancelZoomAnimation();
                    conf.centerX -= 1.0;
                    moved = true;
                }
                if (moved) {
                    repaint();
                }
            }
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                lastMousePos = new Point(e.getX(), e.getY());
                Map<String, SystemRenderData> renderData =
                      getPreparedSystemRenderData(campaign.getLocalDate());
                if (findHoveredSystem(getSystemMarkerSize(), renderData) != null) {
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                lastMousePos = null;
                if (measurementState.enabled() && (measurementState.end() == null)) {
                    measurementHoverSystem = null;
                    cachedMeasurementAssessment = null;
                }
                repaint();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                maybeShowPopup(e);
                mouseMod = 0;
                if ((e.getButton() == MouseEvent.BUTTON1) && mapPointerGesture.release(e.getPoint())
                      && !e.isPopupTrigger()) {
                    handleMapClick(e);
                }
            }

            @Override
            public void mousePressed(MouseEvent e) {
                maybeShowPopup(e);
                mouseMod = e.getButton();
                if (mouseMod == MouseEvent.BUTTON1) {
                    mapPointerGesture.press(e.getPoint());
                }
            }

            public void maybeShowPopup(MouseEvent e) {
                if (e.isPopupTrigger()) {
                    final Point popupAnchor = new Point(e.getPoint());
                    final PlanetarySystem popupSystem = findSystemAt(popupAnchor);
                    JPopupMenu popup = new JPopupMenu();
                    JMenuItem item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.zoomIn.text"));
                    item.addActionListener(ae -> zoom(1.5, popupAnchor));
                    popup.add(item);
                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.zoomOut.text"));
                    item.addActionListener(ae -> zoom(0.5, popupAnchor));
                    popup.add(item);
                    JMenu centerM = new JMenu(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.center.text"));
                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.center.selected.text"));
                    item.setEnabled(selectedSystem != null);
                    if (selectedSystem != null) {
                        // only add if there is a planet to center on
                        item.addActionListener(ae -> center(selectedSystem));
                    }
                    centerM.add(item);
                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.center.current.text"));
                    item.setEnabled(InterstellarMapPanel.this.campaign.getCurrentSystem() != null);
                    if (InterstellarMapPanel.this.campaign.getCurrentSystem() != null) {
                        // only add if there is a planet to center on
                        item.addActionListener(evt -> {
                            selectSystem(InterstellarMapPanel.this.campaign.getCurrentSystem(), true);
                            center(InterstellarMapPanel.this.campaign.getCurrentSystem());
                        });
                    }
                    centerM.add(item);
                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.center.terra.text"));
                    item.addActionListener(evt -> {
                        cancelZoomAnimation();
                        conf.centerX = 0.0;
                        conf.centerY = 0.0;
                        repaint();
                    });
                    centerM.add(item);
                    popup.add(centerM);
                      popup.addSeparator();
                      popup.add(createRoutePlanningMenuItem("map.route.plotHere",
                          popupSystem != null,
                          () -> routePlanningHandler.plotRoute(popupSystem)));
                      popup.add(createRoutePlanningMenuItem("map.route.appendWaypoint",
                          popupSystem != null,
                          () -> routePlanningHandler.appendWaypoint(popupSystem)));
                      popup.add(createRoutePlanningMenuItem("map.route.trimHere",
                          (popupSystem != null)
                              && routePlanningHandler.canTrimRouteAt(popupSystem),
                          () -> routePlanningHandler.trimRouteAt(popupSystem)));
                      popup.add(createRoutePlanningMenuItem("map.route.removeWaypoint",
                          (popupSystem != null)
                              && routePlanningHandler.isRequestedWaypoint(popupSystem),
                          () -> routePlanningHandler.removeWaypoint(popupSystem)));
                      popup.add(createRoutePlanningMenuItem("map.route.clear",
                          routePlanningHandler.hasPlannedRoute(),
                          routePlanningHandler::clearPlannedRoute));
                      popup.addSeparator();
                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.cancelTrip.text"));
                    item.setEnabled(routePlanningHandler.hasActiveTrip());
                    item.addActionListener(evt -> routePlanningHandler.cancelCurrentTrip());
                    popup.add(item);
                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.save.text"));
                    item.setEnabled(true);
                    item.addActionListener(evt -> {
                        try {
                            Optional<File> file = FileDialogs.saveStarMap(hqView.getFrame());
                            if (file.isPresent()) {
                                ImageIO.write(renderStarMapImage(STAR_MAP_EXPORT_SIZE), "png", file.get());
                            }
                        } catch (Exception ex) {
                            LOGGER.error("", ex);
                        }
                    });
                    popup.add(item);
                    JMenu menuGM = new JMenu(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.gm.text"));
                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.gm.move.text"));
                      item.setEnabled((selectedSystem != null)
                          && InterstellarMapPanel.this.campaign.isGM());
                    if (selectedSystem != null) {
                        // only add if there is a planet to center on
                        item.addActionListener(evt -> {
                            InterstellarMapPanel.this.campaign.getPlayerForce()
                                  .getDetachmentLocationManager()
                                  .moveToPlanetarySystem(InterstellarMapPanel.this.campaign, selectedSystem);
                                routePlanningHandler.clearPlannedRoute();
                            center(selectedSystem);
                        });
                    }
                    menuGM.add(item);

                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.gm.editSystem.text"));
                                            item.setEnabled((selectedSystem != null)
                          && InterstellarMapPanel.this.campaign.isGM());
                    if (selectedSystem != null) {
                        final PlanetarySystem editTarget = selectedSystem;
                        item.addActionListener(evt -> openPlanetarySystemEditor(editTarget));
                    }
                    menuGM.add(item);

                    item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.gm.recharge.text"));
                    item.setEnabled(InterstellarMapPanel.this.campaign.getPlayerForce()
                                          .getForceDetachment()
                                          .getCurrentLocation()
                                          .isRecharging(InterstellarMapPanel.this.campaign) &&
                                          InterstellarMapPanel.this.campaign.isGM());
                    item.addActionListener(evt -> {
                        InterstellarMapPanel.this.campaign.getPlayerForce().getForceDetachment().getCurrentLocation()
                              .chargeFully(InterstellarMapPanel.this.campaign);
                        InterstellarMapPanel.this.campaign.addReport(GENERAL,
                            MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.gm.recharge.report"));
                    });
                    menuGM.add(item);

                    popup.add(menuGM);
                    styleNavigationPopup(popup);
                    popup.show(e.getComponent(), e.getX() + 10, e.getY() + 10);
                }
            }

            private void handleMapClick(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON1) {
                    PlanetarySystem target = findSystemAt(e.getPoint());
                    if (handleNavigationClick(target, e.getModifiersEx(), e.getClickCount())) {
                        return;
                    }
                    if (target == null) {
                        return;
                    }
                    if (e.getClickCount() >= 2) {
                        startSystemDive(target,
                              () -> hqView.getNavigationTab().getMapTab().switchPlanetaryMap(target));
                    } else {
                        changeSelectedSystem(target);
                        repaint();
                    }
                }
            }
        });

        addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (mouseMod != MouseEvent.BUTTON1) {
                    return;
                }
                Point delta = mapPointerGesture.drag(e.getPoint());
                if (delta != null) {
                    cancelZoomAnimation();
                    conf.centerX += delta.x / conf.scale;
                    conf.centerY += delta.y / conf.scale;
                    lastMousePos = e.getPoint();
                    repaint();
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                double systemSize = getSystemMarkerSize();
                Map<String, SystemRenderData> renderData =
                      getPreparedSystemRenderData(campaign.getLocalDate());
                PlanetarySystem previousHoveredSystem = findHoveredSystem(systemSize, renderData);
                if (lastMousePos == null) {
                    lastMousePos = new Point(e.getX(), e.getY());
                } else {
                    lastMousePos.x = e.getX();
                    lastMousePos.y = e.getY();
                }
                PlanetarySystem hoveredSystem = findHoveredSystem(systemSize, renderData);
                boolean hoverChanged = !isSameSystem(previousHoveredSystem, hoveredSystem);
                boolean measurementChanged = false;
                if (measurementState.enabled() && (measurementState.start() != null)
                      && (measurementState.end() == null)) {
                    if (!isSameSystem(measurementHoverSystem, hoveredSystem)) {
                        measurementHoverSystem = hoveredSystem;
                        refreshMeasurementAssessment();
                        measurementChanged = true;
                    }
                }
                if (hoverChanged || measurementChanged) {
                    repaint();
                }
            }
        });

        getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(
              KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "stopMeasuring");
        getActionMap().put("stopMeasuring", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (measurementState.enabled()) {
                    stopMeasuring();
                }
            }
        });

        addMouseWheelListener(new MouseAdapter() {
            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                zoom(Math.pow(1.175, -1 * e.getWheelRotation()), e.getPoint());
            }
        });

        pane = new JLayeredPane();
        mapPanel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                double pixelScale = alignToDevicePixels(g2);
                double preciseCenterX = conf.centerX;
                double preciseCenterY = conf.centerY;
                double snappedCenterX = snapToDevicePixel(preciseCenterX, conf.scale * pixelScale,
                      pixelScale * getWidth() / 2.0);
                double snappedCenterY = snapToDevicePixel(preciseCenterY, conf.scale * pixelScale,
                      pixelScale * getHeight() / 2.0);
                conf.centerX = snappedCenterX;
                conf.centerY = snappedCenterY;
                paintPixelScale = pixelScale;
                try {
                    paintMap(g2, pixelScale);
                } finally {
                    // Keep sub-pixel camera precision so repeated drags do not accumulate rounding.
                    if (conf.centerX == snappedCenterX) {
                        conf.centerX = preciseCenterX;
                    }
                    if (conf.centerY == snappedCenterY) {
                        conf.centerY = preciseCenterY;
                    }
                    g2.dispose();
                }
            }

            private void paintMap(Graphics g, double pixelScale) {
                now = InterstellarMapPanel.this.campaign.getLocalDate();
                refreshTravelVisualState();
                Graphics2D g2 = (Graphics2D) g;
                double ambientElapsedSeconds = STATIC_AMBIENT_PHASE_SECONDS;
                routePulse = null;
                currentLocationAmbientBounds = null;
                currentLocationShipBounds = null;
                currentLocationRingCenter = null;
                currentLocationCharging = false;
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    RenderViewKey renderViewKey = getMapCanvasViewKey(pixelScale);
                double size = getSystemMarkerSize();

                    final Stroke thick = new BasicStroke(1.35f, BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND);
                    final Stroke dashed = new BasicStroke(0.8f, BasicStroke.CAP_BUTT,
                        BasicStroke.JOIN_BEVEL, 10.0f, new float[] { 8.0f, 8.0f }, 0.0f);

                    TerritoryAtlas atlas = getPreparedTerritoryAtlas(now);
                    TerritoryRenderKey territoryRenderKey = atlas == null ? null
                        : new TerritoryRenderKey(renderViewKey, now, cartographyDataRevision);
                Map<String, SystemRenderData> systemRenderData = getPreparedSystemRenderData(now);
                PlanetarySystem hoveredSystem = findHoveredSystem(size, systemRenderData);
                double semanticZoomReference = getSemanticZoomReference(conf.showPlanetNamesThreshold);
                    SemanticZoomProfile semanticZoom = SemanticZoomProfile.create(conf.scale, semanticZoomReference);
                                        CapitalDisplayDetail capitalDisplayDetail = ObjectUtility.nonNull(
                          (CapitalDisplayDetail) optCapitalDetail.getSelectedItem(), CapitalDisplayDetail.NATIONAL);
                    double markerQueryExtent = viewportMarkerQueryExtent(size, hpgNetworkLayerAlpha > 0.0);
                      double rightVisualExtent = markerQueryExtent;
                      if (semanticZoom.ordinaryLabelAlpha() > 0.0) {
                        SystemMarkerLayout queryLayout = SystemMarkerLayout.create(
                            0.0, 0.0, size, RouteMarkerState.NONE, false, false);
                        rightVisualExtent = queryLayout.labelX()
                            + getMaximumSystemLabelWidth(g2, systemRenderData);
                      }
                    MapQueryBounds viewportQueryBounds = viewportSystemQueryBounds(
                          renderViewKey, markerQueryExtent, rightVisualExtent);
                    minX = viewportQueryBounds.minX();
                    minY = viewportQueryBounds.minY();
                    maxX = viewportQueryBounds.maxX();
                    maxY = viewportQueryBounds.maxY();
                    double visibleHpgNetworkAlpha = hpgNetworkLayerAlpha * semanticZoom.hpgNetworkAlpha();
                      HpgNetworkDetail hpgNetworkDetail = effectiveHpgNetworkDetail(
                          (HpgNetworkDetail) optHpgNetworkDetail.getSelectedItem(), conf.scale,
                          semanticZoomReference);

                boolean tiledMap = !isPaintingForPrint() && (atlas != null) && (territoryRenderKey != null);
                MapTileLayer.Camera tileCamera = MapTileLayer.Camera.of(getWidth(), getHeight(), conf.centerX,
                      conf.centerY, conf.scale, pixelScale);
                TileFrame tileFrame = new TileFrame(atlas, systemRenderData,
                      new TerritoryDataKey(now, cartographyDataRevision), semanticZoomReference, tileCamera,
                      getCameraDestination(pixelScale, tileCamera),
                      zoomAnimationTimer.isRunning() ? MapTileLayer.RequestMode.VISIBLE_ONLY
                            : MapTileLayer.RequestMode.WITH_PREFETCH);
                if (tiledMap) {
                    enterTiledMap();
                    territoryLayerSettling = false;
                    prepareTiledTransitions(tileFrame);
                    paintTiledBase(g2, tileFrame);
                    paintTiledFactionLogos(g2, tileFrame,
                          semanticZoom.factionLogoAlpha() * getFactionMapModeAlpha() * FACTION_LOGO_OPACITY);
                } else {
                    tiledMapActive = false;
                    paintStaticCartographyBackground(g2, renderViewKey);
                }

                Arc2D.Double arc = new Arc2D.Double();
                CampaignOptions campaignOptions = InterstellarMapPanel.this.campaign.getCampaignOptions();

                // Draw auras around a selected planet
                if (selectedSystem != null) {
                    final double x = map2scrX(selectedSystem.getX());
                    final double y = map2scrY(selectedSystem.getY());
                    // Contract Search Radius Aura
                      if (!campaignOptions.get(CampaignOption.CONTRACT_MARKET_METHOD).isNone()
                              && MekHQ.getMHQOptions().getInterstellarMapShowContractSearchRadius()) {
                        final double z = map2scrX(selectedSystem.getX()
                                                        +
                                              campaignOptions.get(CampaignOption.CONTRACT_SEARCH_RADIUS));
                        final double contractSearchRadius = z - x;
                        g2.setPaint(MekHQ.getMHQOptions().getInterstellarMapContractSearchRadiusColour());
                        g2.setStroke(CONTRACT_SEARCH_RANGE_RING_STROKE);
                        arc.setArcByCenter(x, y, contractSearchRadius, 0, 360, Arc2D.OPEN);
                        g2.draw(arc);
                    }

                    // Acquisition Search Radius Aura
                    if (campaignOptions.get(CampaignOption.USE_PLANETARY_ACQUISITION)
                              && MekHQ.getMHQOptions().getInterstellarMapShowPlanetaryAcquisitionRadius()
                              && (conf.scale > MekHQ.getMHQOptions()
                                                     .getInterstellarMapShowPlanetaryAcquisitionRadiusMinimumZoom())) {
                        final double z = map2scrX(selectedSystem.getX()
                                                        + (MHQConstants.MAX_JUMP_RADIUS
                                                                 *
                                                                     campaignOptions.get(
                                                                         CampaignOption.MAX_JUMPS_PLANETARY_ACQUISITION)));
                        final double acquisitionRadius = z - x;
                        g2.setPaint(MekHQ.getMHQOptions().getInterstellarMapPlanetaryAcquisitionRadiusColour());
                        g2.setStroke(PLANETARY_ACQUISITION_RANGE_RING_STROKE);
                        arc.setArcByCenter(x, y, acquisitionRadius, 0, 360, Arc2D.OPEN);
                        g2.draw(arc);
                    }

                    // Jump Radius Aura
                    if (MekHQ.getMHQOptions().getInterstellarMapShowJumpRadius()
                              && (conf.scale > MekHQ.getMHQOptions().getInterstellarMapShowJumpRadiusMinimumZoom())) {
                        final double z = map2scrX(selectedSystem.getX() + MHQConstants.MAX_JUMP_RADIUS);
                        final double jumpRadius = z - x;
                        g2.setPaint(MekHQ.getMHQOptions().getInterstellarMapJumpRadiusColour());
                        g2.setStroke(JUMP_RANGE_RING_STROKE);
                        arc.setArcByCenter(x, y, jumpRadius, 0, 360, Arc2D.OPEN);
                        g2.draw(arc);
                    }

                    if (visibleHpgNetworkAlpha > 0.0) {
                        paintLayerWithAlpha(g2, visibleHpgNetworkAlpha, hpgGraphics -> {
                            final double z = map2scrX(selectedSystem.getX() + 50);
                            final double jumpRadius = z - x;
                            hpgGraphics.setPaint(HPG_RANGE_RING_COLOR);
                            hpgGraphics.setStroke(HPG_RANGE_RING_STROKE);
                            arc.setArcByCenter(x, y, jumpRadius, 0, 360, Arc2D.OPEN);
                            hpgGraphics.draw(arc);
                        });
                    }
                }

                double visibleTerritoryAlpha = territoryLayerAlpha * semanticZoom.territoryAlpha();
                double visibleFactionLogoAlpha = semanticZoom.factionLogoAlpha() * getFactionMapModeAlpha();
                JumpPath activeJumpPath = getActiveJumpPath();
                boolean showRouteActivation = isRouteActivationAnimating();
                List<PlanetarySystem> activeRouteSystems = showRouteActivation
                      ? resolveRouteSystems(activatingRouteSystemIds)
                      : getPathSystems(activeJumpPath);
                if (showRouteActivation && (activeRouteSystems.size() != activatingRouteSystemIds.size())) {
                    showRouteActivation = false;
                    activeRouteSystems = getPathSystems(activeJumpPath);
                }
                int revealedProposedRouteSystemCount = showRouteActivation
                      ? 0
                      : getRevealedProposedRouteSystemCount();
                        boolean useRetainedMapModeTransition = !tiledMap && canUseRetainedMapModeTransition(
                            atlas != null, mapModeAnimating || mapModeTransitionSettling,
                        territoryLayerAnimating || hpgNetworkLayerAnimating,
                        proposedRouteAnimationTimer.isRunning(), showRouteActivation)
                        && (territoryRenderKey != null)
                        && (renderLayerOverscan(territoryRenderKey.viewKey().width(),
                            territoryRenderKey.viewKey().height(),
                            territoryRenderKey.viewKey().pixelScale()) > 0);
                        if (!tiledMap && mapModeAnimating && isPreparingMapModeTransition()
                            && !useRetainedMapModeTransition) {
                          mapModeTransitionCacheStage = MapModeTransitionCacheStage.READY;
                          mapModeAnimationStartTime = System.nanoTime();
                        }
                                        boolean useRetainedCartography = canUseRetainedCartography(
                                            atlas != null, hasActiveRetainedCartographyAnimation());
                    boolean scaleChanging = isZoomInteractionActive();
                                        boolean supportingLayerAnimating = territoryLayerAnimating || territoryLayerSettling
                                                || hpgNetworkLayerAnimating;
                    boolean useMergedNavigation = !tiledMap && canUseMergedNavigation(useRetainedCartography,
                                                supportingLayerAnimating, proposedRouteAnimationTimer.isRunning(), showRouteActivation,
                                                scaleChanging);
                    boolean useRetainedNavigation = useMergedNavigation || useRetainedMapModeTransition;
                    boolean useRetainedSystemArt = tiledMap || canUseRetainedSystemArt(
                        useRetainedCartography, useRetainedMapModeTransition,
                        supportingLayerAnimating, scaleChanging);
                if (!useRetainedNavigation) {
                    retainedNavigationRenderCache.clear();
                }
                if (useRetainedMapModeTransition) {
                    paintRetainedMapModeTransition(g2, atlas, territoryRenderKey, systemRenderData,
                          previousMapMode, targetMapMode, hpgNetworkDetail, size,
                          visibleTerritoryAlpha, semanticZoom.factionLogoAlpha() * FACTION_LOGO_OPACITY,
                          visibleHpgNetworkAlpha, semanticZoom, thick, dashed, activeRouteSystems,
                          revealedProposedRouteSystemCount, mapModeAnimationProgress);
                } else if (useMergedNavigation && (territoryRenderKey != null)) {
                    paintRetainedNavigationLayer(g2, atlas, territoryRenderKey, systemRenderData,
                          targetMapMode, hpgNetworkDetail, size, visibleTerritoryAlpha,
                          visibleFactionLogoAlpha * FACTION_LOGO_OPACITY, visibleHpgNetworkAlpha,
                          semanticZoom, thick, dashed, activeRouteSystems,
                          revealedProposedRouteSystemCount);
                } else if (!tiledMap && useRetainedCartography && (territoryRenderKey != null)) {
                    paintRetainedCartographyLayer(g2, atlas, territoryRenderKey,
                          targetMapMode, hpgNetworkDetail, size, visibleTerritoryAlpha,
                          visibleFactionLogoAlpha * FACTION_LOGO_OPACITY,
                          visibleHpgNetworkAlpha, semanticZoom);
                } else if (!tiledMap && (atlas != null) && (territoryRenderKey != null)
                      && (visibleTerritoryAlpha > 0.0)) {
                      paintStaticTerritoryLayer(g2, atlas, territoryRenderKey, visibleTerritoryAlpha);
                }
                    if (!tiledMap && territoryLayerSettling && (atlas != null) && (territoryRenderKey != null)) {
                      continueTerritoryLayerSettling(atlas, territoryRenderKey, targetMapMode,
                          hpgNetworkDetail, size, visibleTerritoryAlpha,
                          visibleFactionLogoAlpha * FACTION_LOGO_OPACITY,
                          visibleHpgNetworkAlpha, semanticZoom);
                    }
                        if (!tiledMap && !useRetainedCartography && !useRetainedMapModeTransition
                            && (atlas != null) && (territoryRenderKey != null)
                            && (visibleFactionLogoAlpha > 0.0)) {
                    FactionLogoRenderKey factionLogoRenderKey = createFactionLogoRenderKey(territoryRenderKey);
                    paintStaticFactionLogoLayer(g2, atlas, factionLogoRenderKey,
                          visibleFactionLogoAlpha * FACTION_LOGO_OPACITY);
                }
                    if (!tiledMap && !useRetainedNavigation && optAdministrativeBoundaries.isSelected()
                        && (atlas != null) && (territoryRenderKey != null)) {
                      AdministrativeDisplayDetail administrativeDetail = ObjectUtility.nonNull(
                          (AdministrativeDisplayDetail) optAdministrativeDetail.getSelectedItem(),
                          AdministrativeDisplayDetail.REGIONS);
                      paintAdministrativeBoundaryLayer(g2, atlas, territoryRenderKey, administrativeDetail);
                    }
                    if (tiledMap) {
                        paintTiledOverlays(g2, tileFrame);
                    }

                if (!useRetainedNavigation) {
                    drawReachability(g2, size, semanticZoom.detailedOverlayAlpha(), systemRenderData);
                }

                if (!useRetainedNavigation && !showRouteActivation) {
                      drawProposedRoute(g2, arc, size, revealedProposedRouteSystemCount,
                          semanticZoom.detailedOverlayAlpha());
                }

                                if (!tiledMap && !useRetainedNavigation && (visibleHpgNetworkAlpha > 0.0)) {
                                        paintLayerWithAlpha(g2, visibleHpgNetworkAlpha,
                                                    hpgGraphics -> InterstellarMapPanel.this.drawHpgNetworkLayer(hpgGraphics,
                                                                thick, dashed, hpgNetworkDetail));
                }

                if (!useRetainedNavigation && !activeRouteSystems.isEmpty()) {
                    drawActiveRoute(g2, arc, activeRouteSystems, size,
                          showRouteActivation ? routeActivationProgress : 1.0,
                          semanticZoom.detailedOverlayAlpha());
                    if (!showRouteActivation && !isPaintingForPrint()) {
                        drawActiveRouteFlow(g2, activeRouteSystems);
                    }
                }
                    if (!tiledMap && shouldPaintSeparateSystemArt(useRetainedSystemArt, useRetainedNavigation)
                        && (territoryRenderKey != null)) {
                    paintRetainedSystemArtLayer(g2, territoryRenderKey, systemRenderData,
                          targetMapMode, hpgNetworkDetail, size, visibleTerritoryAlpha,
                          visibleFactionLogoAlpha * FACTION_LOGO_OPACITY,
                          visibleHpgNetworkAlpha, semanticZoom);
                }
                if (tiledMap) {
                    paintTiledSystemArt(g2, tileFrame);
                }

                                Set<PlanetarySystem> activeRouteWaypoints = new HashSet<>(activeRouteSystems);
                                Set<PlanetarySystem> routeWaypoints = new HashSet<>();
                                for (int systemIndex = 0;
                                            systemIndex < revealedProposedRouteSystemCount;
                                            systemIndex++) {
                                        routeWaypoints.add(jumpPath.get(systemIndex));
                                }
                routeWaypoints.addAll(activeRouteSystems);

                PlanetarySystem currentSystem = InterstellarMapPanel.this.campaign.getCurrentSystem();
                Set<String> priorityLabelSystemIds = new HashSet<>();
                if (selectedSystem != null) {
                    priorityLabelSystemIds.add(selectedSystem.getId());
                }
                if (currentSystem != null) {
                    priorityLabelSystemIds.add(currentSystem.getId());
                }
                if (!activeRouteSystems.isEmpty()) {
                    priorityLabelSystemIds.add(activeRouteSystems.getLast().getId());
                }
                if (!showRouteActivation && !jumpPath.isEmpty()
                      && (revealedProposedRouteSystemCount >= jumpPath.size())) {
                                        priorityLabelSystemIds.add(jumpPath.get(jumpPath.size() - 1).getId());
                }

                    MapPresentationData presentationData = mapPresentationData;
                    Map<String, StrategicMarker> strategicMarkers = presentationData.strategicMarkers();
                    Map<String, Integer> playerBaseCounts = presentationData.playerBaseCounts();

                boolean isUseFactionStandingOutlawing =
                            campaign.getCampaignOptions().isUseFactionStandingOutlawedSafe();
                Faction campaignFaction = campaign.getPlayerForce().getFaction();
                FactionStandings factionStandings = campaign.getPlayerForce().getFactionStandings();
                LocalDate today = campaign.getLocalDate();
                Set<Faction> contractEmployers = presentationData.contractEmployers();
                Set<Faction> contractTargets = presentationData.contractTargets();

                FactionHints factionHints = FactionHints.getInstance();
                if (isUseFactionStandingOutlawing) {
                    validateOutlawCache(new OutlawCacheInputs(campaignFaction, factionStandings, today,
                          presentationData, systemRenderData, factionHints));
                }

                Graphics2D previousMapModeGraphics = null;
                Graphics2D targetMapModeGraphics = g2;
                if (mapModeAnimating) {
                    previousMapModeGraphics = createLayerGraphicsWithAlpha(g2, 1.0 - mapModeAnimationProgress);
                    targetMapModeGraphics = createLayerGraphicsWithAlpha(g2, mapModeAnimationProgress);
                }

                MapQueryBounds markerBounds = clipSystemQueryBounds(g2.getClipBounds(), markerQueryExtent,
                      rightVisualExtent);
                List<PlanetarySystem> viewportSystems = systemSpatialIndex.query(
                      markerBounds.minX(), markerBounds.minY(), markerBounds.maxX(), markerBounds.maxY(),
                      currentSystem, selectedSystem);
                List<PlanetarySystem> renderedSystems = new ArrayList<>(viewportSystems.size());
                List<SystemMarkerLayout> renderedSystemLayouts = new ArrayList<>(viewportSystems.size());
                for (PlanetarySystem system : viewportSystems) {
                    SystemRenderData renderData = systemRenderData.get(system.getId());
                    boolean routeWaypoint = routeWaypoints.contains(system);
                    boolean requiredNavigationSystem = routeWaypoint
                          || isSameSystem(system, currentSystem)
                          || isSameSystem(system, selectedSystem);
                    if (shouldRenderSystem(true, renderData.empty(), optEmptySystems.isSelected(),
                          requiredNavigationSystem)) {
                        renderedSystems.add(system);
                        double x = map2scrX(system.getX());
                        double y = map2scrY(system.getY());
                        boolean systemEmpty = renderData.empty();
                        RouteMarkerState routeMarkerState = activeRouteWaypoints.contains(system)
                            ? RouteMarkerState.ACTIVE
                            : (routeWaypoint ? RouteMarkerState.PLANNED : RouteMarkerState.NONE);
                        SystemMarkerLayout markerLayout = createSystemMarkerLayout(system, size, routeMarkerState,
                            hoveredSystem);
                        renderedSystemLayouts.add(markerLayout);
                        boolean showRouteContact = systemEmpty && routeWaypoint && !optEmptySystems.isSelected();
                                                boolean showSystemArt = !systemEmpty || optEmptySystems.isSelected()
                            || isSameSystem(system, currentSystem)
                            || isSameSystem(system, selectedSystem)
                                                        || routeWaypoint;
                        boolean systemArtRetained = useRetainedSystemArt
                            && (!systemEmpty || optEmptySystems.isSelected());
                        if (showRouteContact) {
                            drawNavigationContact(g2, arc, x, y, size);
                                        } else if (!systemArtRetained && showSystemArt
                                            && (semanticZoom.systemDetailAlpha() > 0.0)) {
                                                    drawIntrinsicStar(g2, arc, system, x, y, markerLayout.size(),
                                                          semanticZoom.systemDetailAlpha());
                        }

                        if (previousMapModeGraphics != null) {
                            drawMapModeOverlay(previousMapModeGraphics, arc, system, renderData, markerLayout,
                                                          showSystemArt, showRouteContact, previousMapMode,
                                                          semanticZoom.systemContactAlpha(), semanticZoom.systemDetailAlpha(),
                                                          semanticZoom.serviceAlpha(), !systemArtRetained);
                        }
                        if (targetMapModeGraphics != null) {
                            drawMapModeOverlay(targetMapModeGraphics, arc, system, renderData, markerLayout,
                                                          showSystemArt, showRouteContact, targetMapMode,
                                                          semanticZoom.systemContactAlpha(), semanticZoom.systemDetailAlpha(),
                                                          semanticZoom.serviceAlpha(), !systemArtRetained);
                        }
                        if (optCapitals.isSelected()) {
                            drawCapitalHierarchyOverlay(g2, system, markerLayout, renderData,
                                  capitalDisplayDetail, semanticZoom.systemDetailAlpha(),
                                  semanticZoom.capitalAlpha(), semanticZoom.detailedOverlayAlpha());
                        }
                        if (optRechargeMarkers.isSelected() && system.getNumberRechargeStations(now) > 0) {
                            paintLayerWithAlpha(g2, semanticZoom.serviceAlpha(), markerGraphics ->
                                drawRechargeStationMarker(markerGraphics, markerLayout,
                                    system.getNumberRechargeStations(now)));
                        }

                        StrategicMarker strategicMarker = strategicMarkers.get(system.getId());
                        double markerOperationsAlpha = visibleOperationAlpha(
                              operationsLayerAlpha, semanticZoom, strategicMarker);
                        if (markerOperationsAlpha > 0.0) {
                            double operationExpansion = semanticZoom.systemDetailAlpha();
                            if (strategicMarker.hasActiveScenario()) {
                                paintLayerWithAlpha(g2, markerOperationsAlpha * (1.0 - operationExpansion),
                                    markerGraphics -> drawStrategicOperationMarker(markerGraphics, markerLayout));
                            }
                            double detailedOperationAlpha = strategicMarker.hasActiveScenario()
                                  ? markerOperationsAlpha * operationExpansion
                                  : markerOperationsAlpha;
                            paintLayerWithAlpha(g2, detailedOperationAlpha,
                                markerGraphics -> drawOperationMarker(markerGraphics, markerLayout,
                                    strategicMarker, operationExpansion));
                        }

                        // Outlaw status image
                        if (isUseFactionStandingOutlawing) {
                            Boolean isOutlawedInSystem = outlawedSystems.get(system.getId());
                            if (isOutlawedInSystem == null) {
                                isOutlawedInSystem = !FactionStandingUtilities.canEnterTargetSystem(campaignFaction,
                                      factionStandings, null, renderData.population(), renderData.factions(), today,
                                      contractEmployers, contractTargets, factionHints);
                                outlawedSystems.put(system.getId(), isOutlawedInSystem);
                            }
                            if (isOutlawedInSystem) {
                                  drawRestrictedSystemMarker(g2, markerLayout,
                                      semanticZoom.detailedOverlayAlpha());
                            }
                        }

                        if (campaign.hasPlanetarySystemOverride(system.getId())
                            && (semanticZoom.serviceAlpha() > 0.0)) {
                            paintLayerWithAlpha(g2, semanticZoom.serviceAlpha(),
                                  markerGraphics -> drawGmEditedSystemMarker(markerGraphics, markerLayout,
                                      semanticZoom.serviceAlpha()));
                        }

                        boolean isCurrentSystem = isSameSystem(system, currentSystem);
                        int playerBaseCount = playerBaseCounts.getOrDefault(system.getId(), 0);
                        if (playerBaseCount > 0) {
                            drawPlayerBaseMarker(g2, markerLayout, playerBaseCount,
                                  semanticZoom.systemDetailAlpha());
                        }
                        if (isCurrentSystem && (semanticZoom.strategicContactAlpha() > 0.0)) {
                            paintLayerWithAlpha(g2, semanticZoom.strategicContactAlpha(),
                                  markerGraphics -> drawStrategicCurrentLocationMarker(markerGraphics, markerLayout));
                        }
                        boolean isSelectionAnimating = isSelectionAnimationTarget(system);
                        if ((hoveredSystem != null) && hoveredSystem.equals(system)
                            && !isSameSystem(system, selectedSystem)) {
                            paintLayerWithAlpha(g2, 1.0 - semanticZoom.detailedOverlayAlpha(),
                                  markerGraphics -> drawStrategicFocusMarker(markerGraphics, markerLayout,
                                      HOVERED_SYSTEM_COLOR));
                            paintLayerWithAlpha(g2, semanticZoom.detailedOverlayAlpha(),
                                  markerGraphics -> drawHoveredSystemMarker(markerGraphics, markerLayout));
                        }
                        if ((selectedSystem != null) && selectedSystem.equals(system)) {
                            paintLayerWithAlpha(g2, 1.0 - semanticZoom.detailedOverlayAlpha(),
                                  markerGraphics -> drawStrategicFocusMarker(markerGraphics, markerLayout,
                                      SELECTED_SYSTEM_COLOR));
                            if (isSelectionAnimating) {
                                paintLayerWithAlpha(g2, semanticZoom.detailedOverlayAlpha(),
                                      markerGraphics -> drawSelectionAnimationMarker(markerGraphics, markerLayout,
                                          selectionAnimationProgress));
                            } else {
                                paintLayerWithAlpha(g2, semanticZoom.detailedOverlayAlpha(),
                                      markerGraphics -> drawSelectedSystemMarker(markerGraphics, markerLayout,
                                          system.getId(), ambientElapsedSeconds));
                            }
                        }
                        if ((semanticZoom.currentLocationAlpha() > 0.0) && !isSystemHopAnimating()
                            && isCurrentSystem) {
                            paintCurrentLocation(g2, markerLayout, semanticZoom.systemDetailAlpha(),
                                  semanticZoom.currentLocationAlpha());
                        }
                        HPGRating hpgRating = renderData.hpgRating();
                        double hpgStationAlpha = hpgStationMarkerAlpha(hpgRating,
                            semanticZoom.detailedOverlayAlpha(), semanticZoom.systemDetailAlpha());
                        if ((visibleHpgNetworkAlpha > 0.0) && hpgNetworkDetail.includes(hpgRating)
                            && (hpgStationAlpha > 0.0)) {
                            paintLayerWithAlpha(g2,
                                visibleHpgNetworkAlpha * hpgStationAlpha,
                                  markerGraphics -> drawHpgStationMarker(markerGraphics, markerLayout, hpgRating));
                        }
                    }
                }

                if ((semanticZoom.currentLocationAlpha() > 0.0) && isSystemHopAnimating()) {
                      double hopMarkerSize = size;
                    paintLayerWithAlpha(g2, semanticZoom.currentLocationAlpha(),
                          markerGraphics -> drawSystemHopMarker(markerGraphics, hopMarkerSize, hoveredSystem));
                }

                if (previousMapModeGraphics != null) {
                    previousMapModeGraphics.dispose();
                }
                if (targetMapModeGraphics != g2) {
                    targetMapModeGraphics.dispose();
                }

                if (!activeRouteSystems.isEmpty()) {
                    drawActiveRouteWaypointBadges(g2, activeRouteSystems, size,
                          showRouteActivation ? routeActivationProgress : 1.0, hoveredSystem,
                          semanticZoom.routeBadgeAlpha());
                }
                if (!showRouteActivation) {
                    drawRouteWaypointBadges(g2, jumpPath, size, PLANNED_ROUTE_COLOR,
                          revealedProposedRouteSystemCount, hoveredSystem, semanticZoom.routeBadgeAlpha());
                }

                if (!activeRouteSystems.isEmpty()) {
                    drawRouteConstraints(g2, activeRouteSystems, cachedActiveRouteAssessment, size,
                          activeRouteSystems.size(), RouteMarkerState.ACTIVE, semanticZoom.routeBadgeAlpha());
                }
                if (!showRouteActivation) {
                    drawRouteConstraints(g2, getPathSystems(jumpPath), cachedProposedRouteAssessment, size,
                          revealedProposedRouteSystemCount, RouteMarkerState.PLANNED,
                          semanticZoom.routeBadgeAlpha());
                }

                    Set<PlanetarySystem> routeStatusDestinations = new HashSet<>();
                for (RouteConstraintMarker marker : routeConstraintMarkers(activeRouteSystems,
                      cachedActiveRouteAssessment)) {
                    if ((marker.legIndex() + 2) <= activeRouteSystems.size()) {
                        routeStatusDestinations.add(marker.destination());
                    }
                }
                    if (!showRouteActivation) {
                    for (RouteConstraintMarker marker : routeConstraintMarkers(getPathSystems(jumpPath),
                          cachedProposedRouteAssessment)) {
                        if ((marker.legIndex() + 2) <= revealedProposedRouteSystemCount) {
                            routeStatusDestinations.add(marker.destination());
                        }
                    }
                    }

                // cycle through planets again and assign names - to make sure names go on
                // outside
                for (int systemIndex = 0; systemIndex < renderedSystems.size(); systemIndex++) {
                    PlanetarySystem system = renderedSystems.get(systemIndex);
                    SystemRenderData renderData = systemRenderData.get(system.getId());
                    boolean routeWaypoint = routeWaypoints.contains(system);
                        double y = map2scrY(system.getY());
                        boolean isPriorityLabel = priorityLabelSystemIds.contains(system.getId())
                            || isSameSystem(system, hoveredSystem);
                        double baseLabelAlpha = isPriorityLabel
                            ? 1.0
                            : (routeWaypoint
                                ? semanticZoom.routeLabelAlpha()
                                : semanticZoom.ordinaryLabelAlpha());
                        if (baseLabelAlpha > 0.0) {
                            String planetName = renderData.printableName();
                            String stellarDetail = renderData.stellarDetail();
                                SystemMarkerLayout markerLayout = renderedSystemLayouts.get(systemIndex);
                                double markerRadius = Math.max(5.0, size * 0.9);
                                  double ordinaryLabelX = markerLayout.labelX();
                                final float xPos = (float) (routeStatusDestinations.contains(system)
                                    ? interpolate(ordinaryLabelX, markerLayout.routeStatusLabelX(markerRadius),
                                        semanticZoom.routeBadgeAlpha())
                                    : ordinaryLabelX);
                            final float yPos = (float) y;
                            drawSystemLabel(g2, planetName, stellarDetail, xPos, yPos,
                                  isPriorityLabel ? Color.WHITE : SYSTEM_LABEL_COLOR, baseLabelAlpha,
                                  semanticZoom.stellarDetailAlpha() * baseLabelAlpha);
                        }
                }

                NavigationInstrumentLayout instrumentLayout = createNavigationInstrumentLayout(
                      getWidth(), getHeight(), conf.scale);
                drawReachabilityAnnotation(g2, size, semanticZoom.detailedOverlayAlpha());
                    drawMeasurement(g2, instrumentLayout);
                drawNavigationInstrument(g2, instrumentLayout);
                drawSystemDiveOverlay(g2, getWidth(), getHeight());
                if (mapModeTransitionSettling) {
                    finishSettledMapModeTransitionFrame();
                }
                updateAmbientAnimationTimer();
            }
        };
        pane.add(mapPanel, Integer.valueOf(1));

        optionPanel = new JPanel();
        optionPanel.setLayout(new BoxLayout(optionPanel, BoxLayout.Y_AXIS));
                optionPanel.setOpaque(false);
                optionPanel.setBorder(BorderFactory.createEmptyBorder(UIUtil.scaleForGUI(7), UIUtil.scaleForGUI(8),
                            UIUtil.scaleForGUI(6), UIUtil.scaleForGUI(8)));

                JPanel optionHeader = new JPanel();
                optionHeader.setLayout(new BoxLayout(optionHeader, BoxLayout.X_AXIS));
                optionHeader.setOpaque(false);
                optionHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
                optionHeader.add(createLabel(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.layer.heading.text")));
                optionPanel.add(optionHeader);

                                                                optFactions = createOptionRadioButton("map.layer.faction", MapMode.FACTION);
        optionPanel.add(optFactions);
                                        optTech = createOptionRadioButton("map.layer.technology", MapMode.TECHNOLOGY);
        optionPanel.add(optTech);
                                        optIndustry = createOptionRadioButton("map.layer.industry", MapMode.INDUSTRY);
        optionPanel.add(optIndustry);
                                            optRawMaterials = createOptionRadioButton("map.layer.rawMaterials", MapMode.RAW_MATERIALS);
        optionPanel.add(optRawMaterials);
                                        optOutput = createOptionRadioButton("map.layer.output", MapMode.OUTPUT);
        optionPanel.add(optOutput);
                                            optAgriculture = createOptionRadioButton("map.layer.agriculture", MapMode.AGRICULTURE);
        optionPanel.add(optAgriculture);
                                        optPopulation = createOptionRadioButton("map.layer.population", MapMode.POPULATION);
        optionPanel.add(optPopulation);
                                        optHPG = createOptionRadioButton("map.layer.hpg", MapMode.HPG);
        optionPanel.add(optHPG);
                                            optRecharge = createOptionRadioButton("map.layer.recharge", MapMode.RECHARGE_STATIONS);
        optionPanel.add(optRecharge);
                                        optAcademies = createOptionRadioButton("map.layer.academies", MapMode.ACADEMIES);
        optionPanel.add(optAcademies);
                                            optHiringHalls = createOptionRadioButton("map.layer.hiringHalls", MapMode.HIRING_HALLS);
        optionPanel.add(optHiringHalls);
                                            optDiseases = createOptionRadioButton("map.layer.diseases", MapMode.DISEASE_OUTBREAKS);
        optionPanel.add(optDiseases);

        ButtonGroup colorChoice = new ButtonGroup();
        colorChoice.add(optFactions);
        colorChoice.add(optTech);
        colorChoice.add(optIndustry);
        colorChoice.add(optRawMaterials);
        colorChoice.add(optOutput);
        colorChoice.add(optAgriculture);
        colorChoice.add(optPopulation);
        colorChoice.add(optHPG);
        colorChoice.add(optRecharge);
        colorChoice.add(optAcademies);
        colorChoice.add(optHiringHalls);
        colorChoice.add(optDiseases);
        // factions by default
        optFactions.setSelected(true);

        optionPanel.add(Box.createRigidArea(new Dimension(0, UIUtil.scaleForGUI(7))));
        optionPanel.add(createOptionDivider());
        optionPanel.add(Box.createRigidArea(new Dimension(0, UIUtil.scaleForGUI(7))));
        optionPanel.add(createLabel(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.heading.text")));
        optEmptySystems = createOptionCheckBox("map.overlay.emptySystems");
        optEmptySystems.setSelected(false);
        optEmptySystems.addActionListener(e -> repaint());
        optionPanel.add(optEmptySystems);
        optTerritory = createOptionCheckBox("map.overlay.territory");
        optTerritory.setSelected(true);
        optTerritory.addActionListener(e -> startTerritoryLayerAnimation());
        optionPanel.add(optTerritory);
        optEmblems = createOptionCheckBox("map.overlay.emblems");
        optEmblems.setSelected(true);
        optEmblems.addActionListener(event -> {
            clearRenderLayerCaches();
            repaint();
        });
        optionPanel.add(optEmblems);
        optAdministrativeBoundaries = createOptionCheckBox("map.overlay.administrative");
        optAdministrativeBoundaries.setSelected(false);
          Dimension administrativeCheckSize = new Dimension(UIUtil.scaleForGUI(190),
              optAdministrativeBoundaries.getPreferredSize().height);
          optAdministrativeBoundaries.setPreferredSize(administrativeCheckSize);
          optAdministrativeBoundaries.setMinimumSize(administrativeCheckSize);
          optAdministrativeBoundaries.setMaximumSize(administrativeCheckSize);
        optAdministrativeDetail = new LayerControlComboBox<>(AdministrativeDisplayDetail.values());
        optAdministrativeDetail.setSelectedItem(AdministrativeDisplayDetail.REGIONS);
        optAdministrativeDetail.setEnabled(false);
        Dimension administrativeDetailSize = new Dimension(UIUtil.scaleForGUI(148),
              optAdministrativeBoundaries.getPreferredSize().height);
        optAdministrativeDetail.setPreferredSize(administrativeDetailSize);
        optAdministrativeDetail.setMinimumSize(administrativeDetailSize);
        optAdministrativeDetail.setMaximumSize(administrativeDetailSize);
          configureLayerControlTooltip(optAdministrativeDetail, MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.administrative.text"),
              MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.administrativeDetail.toolTipText"));
        optAdministrativeDetail.addActionListener(event -> {
            administrativeRenderCache.clear();
            repaint();
        });
        optAdministrativeBoundaries.addActionListener(event -> {
            optAdministrativeDetail.setEnabled(optAdministrativeBoundaries.isSelected());
            repaint();
        });
        JPanel administrativeControl = new JPanel();
        administrativeControl.setLayout(new BoxLayout(administrativeControl, BoxLayout.X_AXIS));
        administrativeControl.setOpaque(false);
        administrativeControl.setAlignmentX(Component.LEFT_ALIGNMENT);
          administrativeControl.setMaximumSize(new Dimension(Integer.MAX_VALUE,
              optAdministrativeBoundaries.getPreferredSize().height));
        administrativeControl.add(optAdministrativeBoundaries);
        administrativeControl.add(Box.createHorizontalGlue());
        administrativeControl.add(optAdministrativeDetail);
        optionPanel.add(administrativeControl);
                optRechargeMarkers = createOptionCheckBox("map.overlay.rechargeStations");
                optRechargeMarkers.addActionListener(event -> repaint());
                optionPanel.add(optRechargeMarkers);
                optCapitals = createOptionCheckBox("map.overlay.capitals");
                optCapitals.setSelected(true);
                optCapitalDetail = new LayerControlComboBox<>(CapitalDisplayDetail.values());
                optCapitalDetail.setSelectedItem(CapitalDisplayDetail.NATIONAL);
                Dimension capitalDetailSize = new Dimension(UIUtil.scaleForGUI(148),
                            optCapitals.getPreferredSize().height);
                optCapitalDetail.setPreferredSize(capitalDetailSize);
                optCapitalDetail.setMinimumSize(capitalDetailSize);
                optCapitalDetail.setMaximumSize(capitalDetailSize);
                                  configureLayerControlTooltip(optCapitalDetail, MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.capitals.text"),
                                      MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.capitalDetail.toolTipText"));
                optCapitalDetail.addActionListener(event -> repaint());
                optCapitals.addActionListener(event -> {
            optCapitalDetail.setEnabled(optCapitals.isSelected());
            repaint();
                });
                JPanel capitalControl = new JPanel();
                capitalControl.setLayout(new BoxLayout(capitalControl, BoxLayout.X_AXIS));
                capitalControl.setOpaque(false);
                capitalControl.setAlignmentX(Component.LEFT_ALIGNMENT);
                capitalControl.setMaximumSize(new Dimension(Integer.MAX_VALUE,
                    optCapitals.getPreferredSize().height));
                capitalControl.add(optCapitals);
                capitalControl.add(Box.createHorizontalGlue());
                capitalControl.add(optCapitalDetail);
                optionPanel.add(capitalControl);
                optHPGNetwork = createOptionCheckBox("map.overlay.hpgNetwork");
                    optHpgNetworkDetail = new LayerControlComboBox<>(HpgNetworkDetail.values());
        optHpgNetworkDetail.setSelectedItem(HpgNetworkDetail.CLASS_A_B);
        optHpgNetworkDetail.setEnabled(false);
          Dimension hpgDetailSize = new Dimension(UIUtil.scaleForGUI(148),
                            optHPGNetwork.getPreferredSize().height);
          optHpgNetworkDetail.setPreferredSize(hpgDetailSize);
          optHpgNetworkDetail.setMinimumSize(hpgDetailSize);
          optHpgNetworkDetail.setMaximumSize(hpgDetailSize);
          configureLayerControlTooltip(optHpgNetworkDetail, MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.hpgNetwork.text"),
              MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.hpgDetail.toolTipText"));
        optHpgNetworkDetail.addActionListener(event -> repaint());
        optHPGNetwork.addActionListener(e -> {
            optHpgNetworkDetail.setEnabled(optHPGNetwork.isSelected());
            startHpgNetworkLayerAnimation();
        });
          JPanel hpgControl = new JPanel();
          hpgControl.setLayout(new BoxLayout(hpgControl, BoxLayout.X_AXIS));
          hpgControl.setOpaque(false);
          hpgControl.setAlignmentX(Component.LEFT_ALIGNMENT);
          hpgControl.setMaximumSize(new Dimension(Integer.MAX_VALUE,
              optHPGNetwork.getPreferredSize().height));
          hpgControl.add(optHPGNetwork);
          hpgControl.add(Box.createHorizontalGlue());
          hpgControl.add(optHpgNetworkDetail);
          optionPanel.add(hpgControl);
        optOperations = createOptionCheckBox("map.overlay.operations");
        optOperations.setSelected(true);
        optOperations.addActionListener(e -> startOperationsLayerAnimation());
        optionPanel.add(optOperations);
          optReachability = createOptionCheckBox("map.overlay.reachability");
          reachabilityHops = new LayerControlSpinner(new SpinnerNumberModel(1, 1,
              NavigationRouteAnalysis.MAXIMUM_REACHABILITY_HOPS, 1));
          reachabilityHops.setEditor(new JSpinner.NumberEditor(reachabilityHops, "0"));
          Dimension hopSpinnerSize = new Dimension(UIUtil.scaleForGUI(64),
              optReachability.getPreferredSize().height);
          reachabilityHops.setPreferredSize(hopSpinnerSize);
          reachabilityHops.setMinimumSize(hopSpinnerSize);
          reachabilityHops.setMaximumSize(hopSpinnerSize);
          String hopLabelText = MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.reachability.hops.text");
          String hopTooltip = MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.reachability.hops.toolTipText");
          configureLayerControlTooltip(reachabilityHops, hopLabelText, hopTooltip);
          reachabilityHops.setEnabled(false);
          reachabilityHops.addChangeListener(event -> {
            if (optReachability.isSelected()) {
                refreshReachability();
                repaint();
            }
          });
          JPanel reachabilityControl = new JPanel();
          reachabilityControl.setLayout(new BoxLayout(reachabilityControl, BoxLayout.X_AXIS));
          reachabilityControl.setOpaque(false);
          reachabilityControl.setAlignmentX(Component.LEFT_ALIGNMENT);
          reachabilityControl.setMaximumSize(new Dimension(Integer.MAX_VALUE,
              optReachability.getPreferredSize().height));
          reachabilityControl.add(optReachability);
          reachabilityControl.add(Box.createHorizontalGlue());
          JLabel hopLabel = new JLabel(hopLabelText);
          hopLabel.setForeground(LAYER_CONTROL_TEXT);
          hopLabel.setFont(wholePointFont(hopLabel.getFont(), Font.PLAIN, 0.78f));
          hopLabel.setLabelFor(reachabilityHops);
          reachabilityControl.add(hopLabel);
          reachabilityControl.add(Box.createRigidArea(new Dimension(UIUtil.scaleForGUI(4), 0)));
          reachabilityControl.add(reachabilityHops);
          optionPanel.add(reachabilityControl);
          optReachability.addActionListener(event -> {
              reachabilityHops.setEnabled(optReachability.isSelected());
              refreshReachability();
              repaint();
          });
          optMeasureDistance = createOptionCheckBox("map.overlay.measure");
          optMeasureDistance.addActionListener(event -> {
            measurementState = optMeasureDistance.isSelected()
                ? MeasurementState.active()
                : MeasurementState.inactive();
            measurementHoverSystem = null;
            cachedMeasurementAssessment = null;
            repaint();
          });
          optionPanel.add(optMeasureDistance);

        optionView = new JViewport();
        optionView.setOpaque(false);
          optionView.setView(optionPanel);

          optionControl = new JPanel(null);
          optionControl.setOpaque(true);
          optionControl.setBackground(LAYER_CONTROL_BACKGROUND);
          optionControl.setBorder(BorderFactory.createLineBorder(LAYER_CONTROL_BORDER,
              Math.max(1, UIUtil.scaleForGUI(1))));
          optionControl.add(optionView);
          optionControl.setVisible(!optionPanelHidden);

          pane.add(optionControl, Integer.valueOf(10));

        add(pane);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                updateAnimationVisibility();
                updateLayerDismissalListener();
                requestStaticCartographyPreparation();
            }
        });
    }

        static boolean shouldRenderSystem(boolean visibleInViewport, boolean systemEmpty,
                    boolean showEmptySystems, boolean requiredNavigationSystem) {
                return visibleInViewport && (!systemEmpty || showEmptySystems || requiredNavigationSystem);
        }

        static boolean canUseRetainedCartography(boolean territoryReady,
              boolean retainedCartographyAnimating) {
            return territoryReady && !retainedCartographyAnimating;
    }

          static boolean canUseRetainedMapModeTransition(boolean territoryReady,
              boolean mapModeAnimating, boolean otherRetainedLayerAnimating,
              boolean proposedRouteAnimating, boolean routeActivationAnimating) {
            return territoryReady && mapModeAnimating && !otherRetainedLayerAnimating
                && !proposedRouteAnimating && !routeActivationAnimating;
          }

                    static boolean canUseMergedNavigation(boolean retainedCartography, boolean supportingLayerAnimating,
                            boolean proposedRouteAnimating, boolean routeActivationAnimating, boolean scaleChanging) {
                        return retainedCartography && !supportingLayerAnimating && !proposedRouteAnimating
                                && !routeActivationAnimating && !scaleChanging;
          }

                    static boolean canUseRetainedSystemArt(boolean retainedCartography,
                            boolean retainedMapModeTransition, boolean supportingLayerAnimating,
                            boolean scaleChanging) {
                        return retainedMapModeTransition
                                    || ((retainedCartography || supportingLayerAnimating) && !scaleChanging);
        }

        static boolean shouldPaintSeparateSystemArt(boolean retainedSystemArt, boolean retainedNavigation) {
            return retainedSystemArt && !retainedNavigation;
        }

        private boolean hasActiveRetainedCartographyAnimation() {
            return territoryLayerAnimating || territoryLayerSettling
                  || mapModeAnimating;
    }

    @Override
    public void addNotify() {
        super.addNotify();
        updateAnimationVisibility();
        updateLayerDismissalListener();
        requestStaticCartographyPreparation();
    }

    @Override
    public void removeNotify() {
        Toolkit.getDefaultToolkit().removeAWTEventListener(layerDismissalListener);
        layerDismissalListenerInstalled = false;
        zoomSettlingTimer.stop();
        zoomInteractionActive = false;
        zoomAnimationTimer.stop();
        ambientAnimationTimer.stop();
        travelAnimationTimer.stop();
        suspendSystemDiveAnimation();
        disposeMapLegendDialog();
        territoryPreparationQueue.cancel();
        clearRenderLayerCaches();
        super.removeNotify();
    }

    private boolean isZoomInteractionActive() {
        return zoomInteractionActive;
    }

    private void finishZoomInteraction() {
        zoomSettlingTimer.stop();
        if (!zoomInteractionActive) {
            return;
        }
        zoomInteractionActive = false;
        retainedSystemArtRenderCache.clear();
        retainedNavigationRenderCache.clear();
        repaint();
    }

    private void updateAnimationVisibility() {
        if (isShowing()) {
            settleTravelVisualState();
        } else {
            travelAnimationTimer.stop();
        }
    }

    private void settleTravelVisualState() {
        travelAnimationTimer.stop();
        observedCurrentSystemId = getCurrentSystemId();
        observedActiveRouteSystemIds = getPathSystemIds(getActiveJumpPath());
        observedActiveRouteExists = !observedActiveRouteSystemIds.isEmpty();
        cachedProposedRouteSystemIds = List.of();
        activatingRouteSystemIds = List.of();
        routeActivationProgress = 1.0;
        systemHopOriginId = null;
        systemHopDestinationId = null;
        systemHopProgress = 1.0;
        travelVisualStateInitialized = true;
    }

    private void refreshTravelVisualState() {
        if (campaign == null) {
            return;
        }
        if (!travelVisualStateInitialized) {
            settleTravelVisualState();
            return;
        }

        String currentSystemId = getCurrentSystemId();
        List<String> activeRouteSystemIds = getPathSystemIds(getActiveJumpPath());
        boolean activeRouteExists = !activeRouteSystemIds.isEmpty();
        if (isRouteActivationAnimating() && !activatingRouteSystemIds.equals(activeRouteSystemIds)) {
            finishRouteActivation();
        }
        if (activeRouteExists && !observedActiveRouteExists) {
            if ((activeRouteSystemIds.size() > 1) && activeRouteSystemIds.equals(cachedProposedRouteSystemIds)) {
                startRouteActivation(activeRouteSystemIds);
            }
            cachedProposedRouteSystemIds = List.of();
        }
        if (!java.util.Objects.equals(currentSystemId, observedCurrentSystemId)
              && (activeRouteExists || observedActiveRouteExists)) {
            startSystemHop(observedCurrentSystemId, currentSystemId);
        }
        observedCurrentSystemId = currentSystemId;
        observedActiveRouteSystemIds = activeRouteSystemIds;
        observedActiveRouteExists = activeRouteExists;
    }

    private void startRouteActivation(List<String> routeSystemIds) {
        activatingRouteSystemIds = List.copyOf(routeSystemIds);
        routeActivationStartTime = System.nanoTime();
        routeActivationProgress = 0.0;
        startTravelAnimationTimerIfVisible();
    }

    private void finishRouteActivation() {
        activatingRouteSystemIds = List.of();
        routeActivationProgress = 1.0;
    }

    private void startSystemHop(@Nullable String originId, @Nullable String destinationId) {
        if ((originId == null) || (destinationId == null) || originId.equals(destinationId)
              || (campaign.getSystemById(originId) == null) || (campaign.getSystemById(destinationId) == null)) {
            return;
        }
        systemHopOriginId = originId;
        systemHopDestinationId = destinationId;
        systemHopLastTickTime = System.nanoTime();
        systemHopProgress = 0.0;
        startTravelAnimationTimerIfVisible();
    }

    private void startTravelAnimationTimerIfVisible() {
        if (isShowing() && !travelAnimationTimer.isRunning()) {
            travelAnimationTimer.start();
        }
    }

    private void updateTravelAnimations() {
        if (!isShowing()) {
            travelAnimationTimer.stop();
            return;
        }

        long nowNanos = System.nanoTime();
        if (isRouteActivationAnimating()) {
            routeActivationProgress = Math.min(1.0,
                  (double) (nowNanos - routeActivationStartTime) / ROUTE_ACTIVATION_DURATION_NS);
            if (routeActivationProgress >= 1.0) {
                finishRouteActivation();
            }
        }
        if (isSystemHopAnimating()) {
            // Day processing can stall the EDT; cap each step so the departure is never skipped.
            long stepNanos = Math.min(nowNanos - systemHopLastTickTime, SYSTEM_HOP_MAX_STEP_NS);
            systemHopLastTickTime = nowNanos;
            systemHopProgress = Math.min(1.0, systemHopProgress + ((double) stepNanos / SYSTEM_HOP_DURATION_NS));
            if (systemHopProgress >= 1.0) {
                systemHopOriginId = null;
                systemHopDestinationId = null;
            }
        }
        if (!isRouteActivationAnimating() && !isSystemHopAnimating()) {
            travelAnimationTimer.stop();
        }
        mapPanel.repaint();
    }

    private boolean isRouteActivationAnimating() {
        return (routeActivationProgress < 1.0) && (activatingRouteSystemIds.size() > 1);
    }

    private boolean isSystemHopAnimating() {
        return (systemHopProgress < 1.0) && (systemHopOriginId != null) && (systemHopDestinationId != null);
    }

    private @Nullable JumpPath getActiveJumpPath() {
        if (campaign == null) {
            return null;
        }
        return campaign.getPlayerForce().getForceDetachment().getCurrentLocation().getJumpPath();
    }

    private @Nullable String getCurrentSystemId() {
        PlanetarySystem currentSystem = campaign == null ? null : campaign.getCurrentSystem();
        return currentSystem == null ? null : currentSystem.getId();
    }

    static JTabbedPane createMapLegendTabbedPane() {
        return InterstellarMapLegend.createTabbedPane(InterstellarMapPanel::paintMapLegendSymbol);
    }

    private static void paintMapLegendSymbol(Graphics2D graphics, InterstellarMapLegend.Symbol symbol) {
        switch (symbol) {
            case FACTION_OWNERSHIP -> paintLegendFactionOwnership(graphics);
            case LAYER_TECHNOLOGY -> paintLegendCategoricalLayer(graphics, List.of(
                new Color(51, 51, 51), new Color(68, 1, 84), new Color(59, 82, 139),
                new Color(33, 144, 140), new Color(93, 200, 99), new Color(253, 231, 37)));
            case LAYER_INDUSTRY -> paintLegendCategoricalLayer(graphics, List.of(
                new Color(0, 0, 4), new Color(81, 18, 124), new Color(182, 54, 121),
                new Color(251, 136, 97), new Color(252, 253, 191)));
            case LAYER_RAW_MATERIALS -> paintLegendCategoricalLayer(graphics, List.of(
                new Color(13, 8, 135), new Color(126, 3, 168), new Color(204, 70, 120),
                new Color(248, 148, 65), new Color(240, 249, 33)));
            case LAYER_OUTPUT -> paintLegendCategoricalLayer(graphics, List.of(
                new Color(0, 0, 4), new Color(86, 15, 110), new Color(187, 55, 84),
                new Color(249, 140, 10), new Color(252, 255, 164)));
            case LAYER_AGRICULTURE -> paintLegendCategoricalLayer(graphics, List.of(
                new Color(0, 32, 77), new Color(66, 77, 107), new Color(124, 123, 120),
                new Color(188, 175, 111), new Color(255, 234, 70)));
            case LAYER_POPULATION -> paintLegendCategoricalLayer(graphics, List.of(
                new Color(68, 1, 84), new Color(72, 40, 120), new Color(62, 74, 137),
                new Color(49, 104, 142), new Color(38, 130, 142), new Color(31, 158, 137),
                new Color(53, 183, 121), new Color(109, 205, 89), new Color(180, 222, 44),
                new Color(253, 231, 37)));
            case LAYER_HPG -> paintLegendCategoricalLayer(graphics, List.of(Color.BLACK,
                new Color(84, 84, 84), new Color(168, 168, 168), new Color(222, 73, 104),
                new Color(252, 253, 191)));
            case HPG_STATIONS -> paintLegendHpgStations(graphics);
            case LAYER_RECHARGE_STATIONS -> paintLegendCategoricalLayer(graphics, List.of(
                new Color(128, 128, 128), new Color(225, 100, 98), new Color(240, 249, 33)));
            case LAYER_ACADEMIES -> paintLegendCategoricalLayer(graphics, List.of(Color.BLACK,
                new Color(38, 130, 142), new Color(31, 158, 137), new Color(53, 183, 121),
                new Color(109, 205, 89), new Color(180, 222, 44), new Color(253, 231, 37)));
            case LAYER_HIRING_HALLS -> paintLegendCategoricalLayer(graphics, List.of(Color.BLACK,
                new Color(187, 55, 84), new Color(249, 140, 10), new Color(253, 231, 37),
                new Color(93, 200, 99)));
            case LAYER_DISEASE_OUTBREAKS -> paintLegendCategoricalLayer(graphics, List.of(Color.BLACK,
                new Color(253, 231, 37), new Color(249, 140, 10), new Color(187, 55, 84),
                new Color(126, 3, 168)));
            case FACTION_EMBLEM -> paintLegendFactionEmblem(graphics);
            case SELECTED_SYSTEM -> paintLegendSelectedSystem(graphics);
            case HOVERED_SYSTEM -> paintLegendHoveredSystem(graphics);
            case CURRENT_FLEET -> paintLegendCurrentFleet(graphics);
            case PLAYER_BASE -> drawPlayerBaseGlyph(graphics, new Point2D.Double(32, 19), 8.0, 2, 1.0);
            case PLANNED_ROUTE -> paintLegendPlannedRoute(graphics);
            case ACTIVE_ROUTE -> paintLegendActiveRoute(graphics);
            case WAYPOINT_BADGE -> paintLegendWaypointBadge(graphics);
            case REACHABILITY -> paintLegendReachability(graphics);
            case REACHABILITY_CAUTION -> paintLegendReachabilityCaution(graphics);
            case REACHABILITY_BLOCKED -> paintLegendReachabilityBlocked(graphics);
            case ROUTE_CAUTION -> paintLegendRouteCaution(graphics);
            case ROUTE_BLOCKED -> paintLegendRouteBlocked(graphics);
            case MEASUREMENT -> paintLegendMeasurement(graphics);
            case CONTRACT_SEARCH_RADIUS -> paintLegendRangeRing(graphics,
                MekHQ.getMHQOptions().getInterstellarMapContractSearchRadiusColour(),
                CONTRACT_SEARCH_RANGE_RING_STROKE);
            case PLANETARY_ACQUISITION_RADIUS -> paintLegendRangeRing(graphics,
                MekHQ.getMHQOptions().getInterstellarMapPlanetaryAcquisitionRadiusColour(),
                PLANETARY_ACQUISITION_RANGE_RING_STROKE);
            case JUMP_RADIUS -> paintLegendSolidRangeRing(graphics,
                MekHQ.getMHQOptions().getInterstellarMapJumpRadiusColour());
            case HPG_RANGE -> paintLegendRangeRing(graphics, HPG_RANGE_RING_COLOR, HPG_RANGE_RING_STROKE);
            case CAPITAL_HIERARCHY -> paintLegendCapitalHierarchy(graphics);
            case OPERATION -> paintLegendOperation(graphics);
            case RESTRICTED_SYSTEM -> paintLegendRestrictedSystem(graphics);
            case GM_EDITED_SYSTEM -> paintLegendGmEditedSystem(graphics);
            case HPG_NETWORK -> paintLegendHpgNetwork(graphics);
            case ADMINISTRATIVE_BOUNDARIES -> paintLegendAdministrativeBoundaries(graphics);
            case SOVEREIGN_TERRITORY -> paintLegendTerritorySemantic(graphics,
                TerritorySemantic.SOVEREIGN);
            case DISPUTED_TERRITORY -> paintLegendTerritorySemantic(graphics,
                TerritorySemantic.DISPUTED);
            case UNCLAIMED_POCKET -> paintLegendTerritorySemantic(graphics,
                TerritorySemantic.UNCLAIMED_POCKET);
            case ENCLAVE -> paintLegendTerritorySemantic(graphics, TerritorySemantic.ENCLAVE);
        }
    }

    private static void paintLegendRangeRing(Graphics2D graphics, Color color, Stroke stroke) {
        graphics.setPaint(color);
        graphics.setStroke(stroke);
        graphics.draw(new Ellipse2D.Double(16, 3, 32, 32));
        paintLegendRangeRingCenter(graphics);
    }

    private static void paintLegendSolidRangeRing(Graphics2D graphics, Color color) {
        Area ring = new Area(new Ellipse2D.Double(16, 3, 32, 32));
        ring.subtract(new Area(new Ellipse2D.Double(19, 6, 26, 26)));
        graphics.setPaint(color);
        graphics.fill(ring);
        paintLegendRangeRingCenter(graphics);
    }

    private static void paintLegendAdministrativeBoundaries(Graphics2D graphics) {
        Color factionColor = new Color(70, 156, 220);
        graphics.setPaint(ADMINISTRATIVE_BOUNDARY_DARK);
          graphics.setStroke(new BasicStroke(3.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        graphics.draw(new Line2D.Double(8, 12, 56, 12));
          graphics.setPaint(withAlpha(factionColor, 215));
          graphics.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        graphics.draw(new Line2D.Double(8, 12, 56, 12));
        graphics.setPaint(ADMINISTRATIVE_BOUNDARY_DARK);
          graphics.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10.0f,
              new float[] { 4.0f, 5.0f }, 0.0f));
        graphics.draw(new Line2D.Double(8, 27, 56, 27));
          graphics.setPaint(withAlpha(factionColor, 165));
          graphics.setStroke(new BasicStroke(1.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 10.0f,
              new float[] { 4.0f, 5.0f }, 0.0f));
        graphics.draw(new Line2D.Double(8, 27, 56, 27));
    }

    private static void paintLegendRangeRingCenter(Graphics2D graphics) {
        graphics.setPaint(SELECTED_SYSTEM_COLOR);
        graphics.fill(new Ellipse2D.Double(30, 17, 4, 4));
    }

    private static void paintLegendFactionOwnership(Graphics2D graphics) {
        Arc2D.Double arc = new Arc2D.Double();
          drawNavigationContact(graphics, arc, 18, 19, 6);
          drawFactionOwnershipRing(graphics, arc,
              SystemMarkerLayout.create(18, 19, 7.2, RouteMarkerState.NONE, false, false),
              List.of(new Color(232, 112, 84)));
          drawNavigationContact(graphics, arc, 46, 19, 6);
          drawFactionOwnershipRing(graphics, arc,
              SystemMarkerLayout.create(46, 19, 7.2, RouteMarkerState.NONE, false, false),
              List.of(new Color(88, 170, 230), new Color(114, 196, 126), new Color(232, 112, 84)));
    }

    private static void paintLegendCategoricalLayer(Graphics2D graphics, List<Color> colors) {
        double swatchWidth = 48.0 / colors.size();
        for (int index = 0; index < colors.size(); index++) {
            graphics.setPaint(colors.get(index));
            graphics.fill(new Rectangle2D.Double(8 + (index * swatchWidth), 10, swatchWidth, 18));
        }
        graphics.setPaint(withAlpha(Color.WHITE, 130));
        graphics.setStroke(new BasicStroke(0.8f));
        graphics.draw(new Rectangle2D.Double(8, 10, 48, 18));
    }

    private static void paintLegendFactionEmblem(Graphics2D graphics) {
        GeneralPath emblem = new GeneralPath();
        emblem.moveTo(32, 5);
        emblem.lineTo(48, 12);
        emblem.lineTo(44, 29);
        emblem.lineTo(32, 35);
        emblem.lineTo(20, 29);
        emblem.lineTo(16, 12);
        emblem.closePath();
        graphics.setPaint(withAlpha(Color.BLACK, 150));
        graphics.translate(2, 2);
        graphics.fill(emblem);
        graphics.translate(-2, -2);
        graphics.setPaint(withAlpha(new Color(88, 170, 230), 105));
        graphics.fill(emblem);
        graphics.setPaint(withAlpha(new Color(205, 232, 240), 120));
        graphics.setStroke(new BasicStroke(1.2f));
        graphics.draw(emblem);
        graphics.draw(new Line2D.Double(23, 18, 41, 18));
        graphics.draw(new Line2D.Double(32, 9, 32, 30));
    }

    private static void paintLegendSelectedSystem(Graphics2D graphics) {
        Arc2D.Double arc = new Arc2D.Double();
        drawNavigationContact(graphics, arc, 32, 19, 7);
        SystemMarkerLayout layout = SystemMarkerLayout.create(32, 19, 7,
              RouteMarkerState.NONE, true, false);
        drawSelectedSystemMarker(graphics, layout, "legend", 0.0);
    }

    private static void paintLegendHoveredSystem(Graphics2D graphics) {
        Arc2D.Double arc = new Arc2D.Double();
        drawNavigationContact(graphics, arc, 32, 19, 7);
        SystemMarkerLayout layout = SystemMarkerLayout.create(32, 19, 7,
              RouteMarkerState.NONE, false, true);
        drawHoveredSystemMarker(graphics, layout);
    }

    private static void paintLegendCurrentFleet(Graphics2D graphics) {
        Arc2D.Double contact = new Arc2D.Double();
        drawNavigationContact(graphics, contact, 25, 23, 4);
        if (CURRENT_LOCATION_ICON == null) {
            drawJumpShipIcon(graphics, 45, 10, 0.0);
        } else {
            graphics.drawImage(CURRENT_LOCATION_ICON, 34, 0, 26, 26, null);
        }
    }

    private Map<String, Integer> playerBaseCountsBySystem() {
        Map<String, Integer> counts = new HashMap<>();
        for (PlayerBase base : campaign.getCampaignLocationManager().getPlayerBases()) {
            if ((base.getCurrentLocation() != null) && (base.getCurrentLocation().getCurrentSystem() != null)) {
                counts.merge(base.getCurrentLocation().getCurrentSystem().getId(), 1, Integer::sum);
            }
        }
        return counts;
    }

    private static void drawPlayerBaseMarker(Graphics2D graphics, SystemMarkerLayout layout, int count,
          double detailAlpha) {
        double detailedRadius = Math.max(5.0, Math.min(8.0, layout.size() * 0.72));
        double radius = interpolate(4.2, detailedRadius, detailAlpha);
        Point2D.Double anchor = layout.playerBaseAnchor(radius, detailAlpha);
        drawPlayerBaseGlyph(graphics, anchor, radius, count, detailAlpha);
    }

    static void drawPlayerBaseGlyph(Graphics2D graphics, Point2D.Double anchor, double radius, int count,
          double countAlpha) {
        Stroke oldStroke = graphics.getStroke();
        Font oldFont = graphics.getFont();
        Paint oldPaint = graphics.getPaint();
        try {
            double left = anchor.x - radius;
            double top = anchor.y - radius;
            double width = radius * 2.0;
            double roofY = top + (radius * 0.55);
            GeneralPath base = new GeneralPath();
            base.moveTo(left, roofY);
            base.lineTo(anchor.x, top);
            base.lineTo(left + width, roofY);
            base.lineTo(left + (width * 0.84), roofY);
            base.lineTo(left + (width * 0.84), top + (radius * 1.7));
            base.lineTo(left + (width * 0.16), top + (radius * 1.7));
            base.lineTo(left + (width * 0.16), roofY);
            base.closePath();
            graphics.setPaint(PLAYER_BASE_DARK);
            graphics.setStroke(new BasicStroke(3.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(base);
            graphics.setPaint(PLAYER_BASE_COLOR);
            graphics.fill(base);
            graphics.setStroke(new BasicStroke(1.2f));
            graphics.draw(base);

            if ((count > 1) && (countAlpha > 0.0)) {
                String countText = Integer.toString(count);
                graphics.setFont(oldFont.deriveFont(Font.BOLD, (float) Math.min(9.0, Math.max(7.0, radius * 1.1))));
                double badgeRadius = radius * 0.58;
                double badgeX = anchor.x + (radius * 0.4);
                double badgeY = anchor.y + (radius * 0.4);
                graphics.setPaint(withAlpha(PLAYER_BASE_DARK, (int) Math.round(255 * countAlpha)));
                graphics.fill(new Ellipse2D.Double(badgeX - badgeRadius, badgeY - badgeRadius,
                      badgeRadius * 2.0, badgeRadius * 2.0));
                graphics.setPaint(withAlpha(PLAYER_BASE_COLOR, (int) Math.round(255 * countAlpha)));
                graphics.draw(new Ellipse2D.Double(badgeX - badgeRadius, badgeY - badgeRadius,
                      badgeRadius * 2.0, badgeRadius * 2.0));
                Point2D.Double baseline = centeredGlyphBaseline(graphics, countText, badgeX, badgeY);
                graphics.drawString(countText, (float) baseline.x, (float) baseline.y);
            }
        } finally {
            graphics.setStroke(oldStroke);
            graphics.setFont(oldFont);
            graphics.setPaint(oldPaint);
        }
    }

    private static void paintLegendCapitalHierarchy(Graphics2D graphics) {
        Arc2D.Double contact = new Arc2D.Double();
        Color capitalColor = new Color(232, 112, 84);
        for (int index = 0; index < 3; index++) {
            double x = 17 + (index * 15);
            drawNavigationContact(graphics, contact, x, 28, 3);
        }
        drawCapitalHierarchyMarker(graphics, new Point2D.Double(17, 10), 7,
              CapitalType.NATIONAL, capitalColor);
        drawCapitalHierarchyMarker(graphics, new Point2D.Double(32, 10), 7,
              CapitalType.REGION, capitalColor);
        drawCapitalHierarchyMarker(graphics, new Point2D.Double(47, 10), 7,
              CapitalType.DISTRICT, capitalColor);
    }

    private static void paintLegendPlannedRoute(Graphics2D graphics) {
        graphics.setPaint(PLANNED_ROUTE_COLOR);
        graphics.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0,
              new float[] { 7, 5 }, 0));
          graphics.draw(new Line2D.Double(5, 19, 38, 19));
          graphics.draw(new Ellipse2D.Double(24, 5, 28, 28));
          drawNavigationContact(graphics, new Arc2D.Double(), 38, 19, 4);
    }

    private static void paintLegendActiveRoute(Graphics2D graphics) {
        graphics.setPaint(ACTIVE_ROUTE_COLOR);
        graphics.setStroke(new BasicStroke(3.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          graphics.draw(new Line2D.Double(5, 19, 38, 19));
          graphics.draw(new Ellipse2D.Double(24, 5, 28, 28));
          drawNavigationContact(graphics, new Arc2D.Double(), 38, 19, 4);
        graphics.setPaint(withAlpha(ACTIVE_ROUTE_COLOR, 75));
          graphics.fill(new Ellipse2D.Double(12, 15, 8, 8));
        graphics.setPaint(ACTIVE_ROUTE_FLOW_COLOR);
          graphics.fill(new Ellipse2D.Double(14.3, 17.3, 3.4, 3.4));
    }

    private static void paintLegendWaypointBadge(Graphics2D graphics) {
          drawNavigationContact(graphics, new Arc2D.Double(), 27, 16, 4);
          graphics.setPaint(withAlpha(MAP_BACKGROUND_BOTTOM, 235));
          graphics.fill(new Ellipse2D.Double(40, 20, 16, 16));
          graphics.setPaint(PLANNED_ROUTE_COLOR);
          graphics.setFont(graphics.getFont().deriveFont(Font.BOLD, 10.0f));
          graphics.drawString("2", 45, 32);
    }

    private static void paintLegendReachability(Graphics2D graphics) {
        NavigationMarkerShape[] shapes = { NavigationMarkerShape.CIRCLE, NavigationMarkerShape.SQUARE,
                                          NavigationMarkerShape.HEXAGON };
        double[] centers = { 10.0, 32.0, 54.0 };
        Arc2D.Double contact = new Arc2D.Double();
        Font oldFont = graphics.getFont();
        graphics.setFont(oldFont.deriveFont(Font.BOLD, 7.0f));
        FontMetrics metrics = graphics.getFontMetrics();
        for (int index = 0; index < shapes.length; index++) {
            Color color = index == 0 ? PLANNED_ROUTE_COLOR : REACHABILITY_DEEP_COLOR;
            String shell = Integer.toString(index + 1);
            graphics.setPaint(color);
            graphics.setStroke(new BasicStroke(1.8f));
            graphics.draw(createNavigationMarkerShape(shapes[index], centers[index], 21, 6));
            graphics.drawString(shell, (float) (centers[index] - (metrics.stringWidth(shell) / 2.0)), 9);
            drawNavigationContact(graphics, contact, centers[index], 21, 2.2);
        }
        graphics.setFont(oldFont);
    }

    private static void paintLegendReachabilityCaution(Graphics2D graphics) {
        drawNavigationContact(graphics, new Arc2D.Double(), 32, 20, 4);
        graphics.setPaint(NAVIGATION_CAUTION_COLOR);
        graphics.setStroke(new BasicStroke(2.2f));
        graphics.draw(createNavigationMarkerShape(NavigationMarkerShape.TRIANGLE, 32, 20, 15));
    }

    private static void paintLegendReachabilityBlocked(Graphics2D graphics) {
        drawNavigationContact(graphics, new Arc2D.Double(), 32, 19, 4);
        graphics.setPaint(NAVIGATION_BLOCKED_COLOR);
        graphics.setStroke(reachabilityMarkerStroke(NavigationMarkerTone.BLOCKED));
        graphics.draw(createNavigationMarkerShape(NavigationMarkerShape.DIAMOND, 32, 19, 15));
    }

    private static void paintLegendRouteCaution(Graphics2D graphics) {
        graphics.setPaint(PLANNED_ROUTE_COLOR);
        graphics.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0,
              new float[] { 7, 5 }, 0));
        graphics.draw(new Line2D.Double(5, 19, 29, 19));
        drawNavigationContact(graphics, new Arc2D.Double(), 29, 19, 4);
        graphics.setPaint(NAVIGATION_CAUTION_COLOR);
        graphics.setStroke(new BasicStroke(2.2f));
        graphics.draw(createNavigationMarkerShape(NavigationMarkerShape.TRIANGLE, 53, 19, 7));
    }

    private static void paintLegendRouteBlocked(Graphics2D graphics) {
        graphics.setPaint(NAVIGATION_BLOCKED_COLOR);
        graphics.setStroke(new BasicStroke(3.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL,
              0, new float[] { 5, 5 }, 0));
        graphics.draw(new Line2D.Double(5, 19, 29, 19));
        drawNavigationContact(graphics, new Arc2D.Double(), 29, 19, 4);
        graphics.setPaint(NAVIGATION_BLOCKED_COLOR);
        graphics.setStroke(new BasicStroke(2.2f));
        graphics.draw(createNavigationMarkerShape(NavigationMarkerShape.DIAMOND, 53, 19, 7));
    }

    private static void paintLegendMeasurement(Graphics2D graphics) {
        graphics.setPaint(MEASUREMENT_COLOR);
        graphics.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
              0, new float[] { 9, 4, 2, 4 }, 0));
        graphics.draw(new Line2D.Double(12, 19, 52, 19));
        graphics.setStroke(new BasicStroke(2.0f));
        graphics.draw(createNavigationMarkerShape(NavigationMarkerShape.CIRCLE, 12, 19, 5));
        graphics.draw(createNavigationMarkerShape(NavigationMarkerShape.DIAMOND, 52, 19, 5));
        drawNavigationContact(graphics, new Arc2D.Double(), 12, 19, 2.5);
        drawNavigationContact(graphics, new Arc2D.Double(), 52, 19, 2.5);
    }

    private static void paintLegendOperation(Graphics2D graphics) {
          SystemMarkerLayout urgentLayout = SystemMarkerLayout.create(46, 32, 2,
              RouteMarkerState.NONE, false, false);
          drawNavigationContact(graphics, new Arc2D.Double(), 46, 32, 4);
          drawOperationMarker(graphics, urgentLayout, new StrategicMarker(3, 1));
    }

    private static void paintLegendRestrictedSystem(Graphics2D graphics) {
        SystemMarkerLayout layout = SystemMarkerLayout.create(32, 19, 9,
              RouteMarkerState.NONE, false, false);
        drawNavigationContact(graphics, new Arc2D.Double(), 32, 19, 9);
        drawRestrictedSystemMarker(graphics, layout);
    }

    private static void paintLegendGmEditedSystem(Graphics2D graphics) {
        drawNavigationContact(graphics, new Arc2D.Double(), 32, 8, 7);
        drawGmEditedSystemMarker(graphics, new Point2D.Double(32, 28), 7);
    }

    private static void paintLegendHpgNetwork(Graphics2D graphics) {
          graphics.setPaint(HPG_CLASS_A_LINK_COLOR);
          graphics.setStroke(new BasicStroke(1.35f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(new Line2D.Double(5, 12, 59, 12));
        graphics.draw(new Ellipse2D.Double(8, 7, 10, 10));
          graphics.setPaint(HPG_CLASS_B_LINK_COLOR);
          graphics.setStroke(new BasicStroke(0.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 10.0f,
              new float[] { 8.0f, 8.0f }, 0.0f));
        graphics.draw(new Line2D.Double(5, 27, 59, 27));
        graphics.draw(new Ellipse2D.Double(46, 22, 10, 10));
    }

    private static void paintLegendHpgStations(Graphics2D graphics) {
        HPGRating[] ratings = { HPGRating.A, HPGRating.B, HPGRating.C, HPGRating.D };
        for (int index = 0; index < ratings.length; index++) {
            drawHpgStationBadge(graphics, new Point2D.Double(9 + (index * 15), 19), 6.0, ratings[index]);
        }
    }

    private static void paintLegendTerritorySemantic(Graphics2D graphics, TerritorySemantic semantic) {
        Shape territory = createLegendHex(32, 19, 14);
        Color factionColor = new Color(88, 170, 230);
        if (semantic == TerritorySemantic.UNCLAIMED_POCKET) {
            graphics.setPaint(TERRITORY_POCKET_FILL);
        } else if (semantic == TerritorySemantic.DISPUTED) {
            graphics.setPaint(new GradientPaint(18, 19, new Color(232, 112, 84, 110),
                  46, 19, new Color(88, 170, 230, 110), true));
        } else {
            graphics.setPaint(withAlpha(factionColor, 100));
        }
        graphics.fill(territory);

        switch (semantic) {
            case SOVEREIGN -> drawSovereignBoundary(graphics, territory, factionColor);
            case DISPUTED -> {
                paintLegendDisputedHatch(graphics, territory);
                graphics.setPaint(TERRITORY_BORDER_DARK);
                graphics.setStroke(new BasicStroke(3.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                graphics.draw(territory);
                graphics.setPaint(TERRITORY_NEUTRAL_EDGE);
                graphics.setStroke(new BasicStroke(1.4f, BasicStroke.CAP_BUTT,
                      BasicStroke.JOIN_ROUND, 0, new float[] { 7.0f, 4.0f }, 0));
                graphics.draw(territory);
            }
            case UNCLAIMED_POCKET -> drawUnclaimedPocketBoundary(graphics, territory, 1.0);
            case ENCLAVE -> drawEnclaveBoundary(graphics, territory, factionColor, 1.0);
            case UNCLAIMED_EXTERIOR -> {
            }
        }
    }

    private static void paintLegendDisputedHatch(Graphics2D graphics, Shape territory) {
        Graphics2D hatchGraphics = (Graphics2D) graphics.create();
        try {
            hatchGraphics.clip(territory);
            hatchGraphics.setStroke(new BasicStroke(1.2f));
            Color[] colors = { new Color(232, 112, 84), new Color(88, 170, 230) };
            int colorIndex = 0;
            for (int hatchX = 8; hatchX < 56; hatchX += 8) {
                hatchGraphics.setPaint(colors[colorIndex++ % colors.length]);
                hatchGraphics.draw(new Line2D.Double(hatchX, 34, hatchX + 30, 4));
            }
        } finally {
            hatchGraphics.dispose();
        }
    }

    private static GeneralPath createLegendHex(double centerX, double centerY, double radius) {
        GeneralPath hex = new GeneralPath();
        for (int vertex = 0; vertex < 6; vertex++) {
            double angle = Math.toRadians(60 * vertex);
            double x = centerX + (Math.cos(angle) * radius);
            double y = centerY + (Math.sin(angle) * radius);
            if (vertex == 0) {
                hex.moveTo(x, y);
            } else {
                hex.lineTo(x, y);
            }
        }
        hex.closePath();
        return hex;
    }

    private static List<String> getPathSystemIds(@Nullable JumpPath path) {
        if ((path == null) || path.isEmpty()) {
            return List.of();
        }
        List<String> systemIds = new ArrayList<>(path.size());
        for (PlanetarySystem system : path.getSystems()) {
            systemIds.add(system.getId());
        }
        return List.copyOf(systemIds);
    }

    private static List<PlanetarySystem> getPathSystems(@Nullable JumpPath path) {
        return ((path == null) || path.isEmpty()) ? List.of() : List.copyOf(path.getSystems());
    }

    private List<PlanetarySystem> resolveRouteSystems(List<String> systemIds) {
        List<PlanetarySystem> routeSystems = new ArrayList<>(systemIds.size());
        for (String systemId : systemIds) {
            PlanetarySystem system = campaign.getSystemById(systemId);
            if (system == null) {
                return List.of();
            }
            routeSystems.add(system);
        }
        return List.copyOf(routeSystems);
    }

    static JButton createMapLegendButton() {
        JButton legendButton = new JButton() {
            @Override
            protected void paintComponent(Graphics graphics) {
                paintMapLegendButton(graphics, this);
            }
        };
        Dimension buttonSize = UIUtil.scaleForGUI(MAP_LEGEND_BUTTON_SIZE, MAP_LEGEND_BUTTON_SIZE);
          String accessibleText = MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.legend.button.text");
        configureNavigationUtilityButton(legendButton, buttonSize, accessibleText, accessibleText,
              MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.legend.button.accessibleDescription"));
        return legendButton;
    }

    private static void paintMapLegendButton(Graphics graphics, AbstractButton legendButton) {
        Graphics2D buttonGraphics = (Graphics2D) graphics.create();
        try {
            buttonGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            paintNavigationUtilityButton(buttonGraphics, legendButton);

            double centerX = legendButton.getWidth() / 2.0;
            double centerY = legendButton.getHeight() / 2.0;
            double radius = Math.max(5.0, Math.min(legendButton.getWidth(), legendButton.getHeight()) * 0.3);
            buttonGraphics.setPaint(legendButton.isEnabled()
                  ? LAYER_CONTROL_BUTTON_ICON : LAYER_CONTROL_TEXT.darker());
            buttonGraphics.setStroke(new BasicStroke(Math.max(1.2f, UIUtil.scaleForGUI(1))));
            buttonGraphics.draw(new Ellipse2D.Double(centerX - radius, centerY - radius,
                  radius * 2.0, radius * 2.0));
            double glyphWidth = Math.max(1.4, UIUtil.scaleForGUI(1));
            buttonGraphics.setStroke(new BasicStroke((float) glyphWidth, BasicStroke.CAP_ROUND,
                  BasicStroke.JOIN_ROUND));
            buttonGraphics.draw(new Line2D.Double(centerX, centerY - 0.5,
                  centerX, centerY + (radius * 0.52)));
            buttonGraphics.fill(new Ellipse2D.Double(centerX - (glyphWidth / 2.0),
                  centerY - (radius * 0.58), glyphWidth, glyphWidth));

        } finally {
            buttonGraphics.dispose();
        }
    }

    static void configureNavigationUtilityButton(JButton button, Dimension buttonSize, String toolTipText,
          String accessibleName, String accessibleDescription) {
                setNavigationUtilityButtonSize(button, buttonSize);
        button.setMargin(new Insets(0, 0, 0, 0));
        button.setBorder(null);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setOpaque(false);
        button.setRolloverEnabled(true);
        button.setFocusable(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setToolTipText(toolTipText);
        button.getAccessibleContext().setAccessibleName(accessibleName);
        button.getAccessibleContext().setAccessibleDescription(accessibleDescription);
        button.putClientProperty("navigationUtilityButton", Boolean.TRUE);
    }

    static JButton createNavigationUtilityIconButton(int symbolCodePoint, int buttonSize, String toolTipText,
          String accessibleName, String accessibleDescription) {
        JButton button = new JButton() {
            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D buttonGraphics = (Graphics2D) graphics.create();
                paintNavigationUtilityButton(buttonGraphics, this);
                buttonGraphics.dispose();
                super.paintComponent(graphics);
            }
        };
        button.setIcon(FontHandler.symbolIcon(symbolCodePoint, UIUtil.scaleForGUI(18), LAYER_CONTROL_BUTTON_ICON));
        button.setIconTextGap(0);
        configureNavigationUtilityButton(button, new Dimension(buttonSize, buttonSize), toolTipText,
              accessibleName, accessibleDescription);
        return button;
    }

    static void setNavigationUtilityButtonSize(JButton button, Dimension buttonSize) {
        button.setPreferredSize(buttonSize);
        button.setMinimumSize(buttonSize);
        button.setMaximumSize(buttonSize);
    }

    static void paintNavigationUtilityButton(Graphics2D graphics, AbstractButton button) {
        ButtonModel model = button.getModel();
        Color background = model.isPressed() ? LAYER_CONTROL_BUTTON_PRESSED
              : model.isRollover() ? LAYER_CONTROL_BUTTON_HOVER : NAVIGATION_UTILITY_BACKGROUND;
        graphics.setPaint(background);
        graphics.fillRect(0, 0, button.getWidth(), button.getHeight());
        graphics.setPaint(model.isRollover() || button.isFocusOwner()
              ? LAYER_CONTROL_BUTTON_ICON : LAYER_CONTROL_BORDER);
          float strokeWidth = Math.max(1, UIUtil.scaleForGUI(1));
          double borderInset = strokeWidth / 2.0;
          graphics.setStroke(new BasicStroke(strokeWidth));
          graphics.draw(new Rectangle2D.Double(borderInset, borderInset,
              button.getWidth() - strokeWidth, button.getHeight() - strokeWidth));
    }

    public void toggleMapLegendDialog() {
        toggleMapLegendDialog(this);
    }

    void toggleMapLegendDialog(Component invoker) {
        if ((mapLegendDialog != null) && mapLegendDialog.isDisplayable()) {
            disposeMapLegendDialog();
            return;
        }
        mapLegendDialog = null;

        Window owner = SwingUtilities.getWindowAncestor(invoker);
        JDialog dialog = new JDialog(owner, MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.legend.dialog.title"), Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.getRootPane().putClientProperty("JRootPane.titleBarBackground", MAP_LEGEND_TITLE_BACKGROUND);
        dialog.getRootPane().putClientProperty("JRootPane.titleBarForeground", MAP_LEGEND_TITLE_FOREGROUND);

        JTabbedPane tabbedPane = createMapLegendTabbedPane();
        JPanel dialogContent = new JPanel(new BorderLayout());
        dialogContent.setOpaque(true);
        dialogContent.setBackground(MAP_LEGEND_BACKGROUND);
        int contentPadding = UIUtil.scaleForGUI(8);
        dialogContent.setBorder(BorderFactory.createEmptyBorder(contentPadding, contentPadding,
              contentPadding, contentPadding));
        dialogContent.add(tabbedPane, BorderLayout.CENTER);
        dialog.setContentPane(dialogContent);
        installMapLegendDialogCloseBinding(dialog);
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                if (mapLegendDialog == dialog) {
                    mapLegendDialog = null;
                }
            }
        });
        mapLegendDialog = dialog;

        dialog.pack();
        // The map panel is hidden while the planetary system view is displayed, so fall back to the component that
        // opened the dialog for screen placement
        Component relativeTo = mapPanel.isShowing() ? mapPanel : invoker;
        Rectangle availableBounds = getMapLegendDialogBounds(owner, relativeTo);
        Dimension packedSize = dialog.getSize();
        dialog.setSize(Math.min(packedSize.width, availableBounds.width),
              Math.min(packedSize.height, availableBounds.height));
        dialog.setLocationRelativeTo(relativeTo);
        constrainToBounds(dialog, availableBounds);
        dialog.setVisible(true);
        SwingUtilities.invokeLater(() -> {
            if (dialog.isVisible()) {
                tabbedPane.requestFocusInWindow();
            }
        });
    }

    void closeMapUtilityWindows() {
        disposeMapLegendDialog();
    }

    private static void installMapLegendDialogCloseBinding(JDialog dialog) {
        String actionName = "closeMapLegendDialog";
        JRootPane rootPane = dialog.getRootPane();
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
              .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), actionName);
        rootPane.getActionMap().put(actionName, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                dialog.dispose();
            }
        });
    }

    private static Rectangle getMapLegendDialogBounds(@Nullable Window owner, Component screenReference) {
        Rectangle bounds = getUsableScreenBounds(screenReference);
        if ((owner != null) && owner.isShowing()) {
            Rectangle ownerBounds = bounds.intersection(owner.getBounds());
            if (!ownerBounds.isEmpty()) {
                bounds = ownerBounds;
            }
        }
        int margin = UIUtil.scaleForGUI(MAP_LEGEND_DIALOG_MARGIN);
        if ((bounds.width > (margin * 2)) && (bounds.height > (margin * 2))) {
            bounds.grow(-margin, -margin);
        }
        return bounds;
    }

    private static void constrainToBounds(Window window, Rectangle bounds) {
        int maximumX = bounds.x + bounds.width - window.getWidth();
        int maximumY = bounds.y + bounds.height - window.getHeight();
        int x = Math.max(bounds.x, Math.min(window.getX(), maximumX));
        int y = Math.max(bounds.y, Math.min(window.getY(), maximumY));
        window.setLocation(x, y);
    }

    private void disposeMapLegendDialog() {
        JDialog dialog = mapLegendDialog;
        mapLegendDialog = null;
        if (dialog != null) {
            dialog.dispose();
        }
    }

    private static Rectangle getUsableScreenBounds(Component component) {
        GraphicsConfiguration configuration = component.getGraphicsConfiguration();
        if (configuration == null) {
            // Components that are not part of a displayed hierarchy have no graphics configuration
            configuration = GraphicsEnvironment.getLocalGraphicsEnvironment()
                  .getDefaultScreenDevice()
                  .getDefaultConfiguration();
        }
        Rectangle usableScreen = new Rectangle(configuration.getBounds());
        Insets screenInsets = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        usableScreen.x += screenInsets.left;
        usableScreen.y += screenInsets.top;
        usableScreen.width -= screenInsets.left + screenInsets.right;
        usableScreen.height -= screenInsets.top + screenInsets.bottom;
        return usableScreen;
    }

    private void startOptionPanelAnimation() {
        optionControl.setVisible(true);
        long currentTime = System.nanoTime();
        advanceLayerAnimations(currentTime);
        optionPanelAnimationStartExpansion = optionPanelExpansion;
        optionPanelAnimationTargetExpansion = optionPanelHidden ? 0.0 : 1.0;
        double remainingDistance = Math.abs(optionPanelAnimationTargetExpansion - optionPanelExpansion);
        optionPanelAnimationDuration = getScaledLayerAnimationDuration(remainingDistance);
        optionPanelAnimationStartTime = currentTime;
        optionPanelAnimating = remainingDistance > 0.0;
        startLayerAnimationTimerIfNeeded();
        updateOptionViewBounds(getWidth(), getHeight());
        repaint();
    }

    /** Opens or closes the map layer drawer while preserving its current choices. */
    public void toggleLayerControls() {
        optionPanelHidden = !optionPanelHidden;
        startOptionPanelAnimation();
        updateLayerDismissalListener();
    }

    void toggleLayerControls(Component invoker) {
        layerControlsInvoker = invoker;
        toggleLayerControls();
    }

    private void updateLayerDismissalListener() {
        boolean shouldListen = !optionPanelHidden && isShowing();
        if (shouldListen == layerDismissalListenerInstalled) {
            return;
        }
        if (shouldListen) {
            Toolkit.getDefaultToolkit().addAWTEventListener(layerDismissalListener, AWTEvent.MOUSE_EVENT_MASK);
        } else {
            Toolkit.getDefaultToolkit().removeAWTEventListener(layerDismissalListener);
        }
        layerDismissalListenerInstalled = shouldListen;
    }

    private void dismissLayersOnOutsideClick(AWTEvent event) {
        if (!(event instanceof MouseEvent mouseEvent) || (mouseEvent.getID() != MouseEvent.MOUSE_PRESSED)
              || optionPanelHidden || !isShowing()) {
            return;
        }
        Component source = mouseEvent.getComponent();
        if ((SwingUtilities.getWindowAncestor(source) == SwingUtilities.getWindowAncestor(this))
              && !isLayerControlInteraction(source, optionControl, layerControlsInvoker)) {
            optionPanelHidden = true;
            startOptionPanelAnimation();
            updateLayerDismissalListener();
        }
    }

    static boolean isLayerControlInteraction(Component source, Component control, @Nullable Component invoker) {
        Component candidate = source;
        while (candidate != null) {
            if ((candidate == control) || (candidate == invoker)) {
                return true;
            }
            candidate = candidate instanceof JPopupMenu popup ? popup.getInvoker() : candidate.getParent();
        }
        return false;
    }

    private void startTerritoryLayerAnimation() {
        long currentTime = System.nanoTime();
        advanceLayerAnimations(currentTime);
        territoryLayerSettling = false;
        territoryLayerAnimationStartAlpha = territoryLayerAlpha;
        territoryLayerAnimationTargetAlpha = optTerritory.isSelected() ? 1.0 : 0.0;
        double remainingDistance = Math.abs(territoryLayerAnimationTargetAlpha - territoryLayerAlpha);
        territoryLayerAnimationDuration = getScaledLayerAnimationDuration(remainingDistance);
        territoryLayerAnimationStartTime = currentTime;
        territoryLayerAnimating = remainingDistance > 0.0;
        startLayerAnimationTimerIfNeeded();
        repaint();
    }

    private void startHpgNetworkLayerAnimation() {
        long currentTime = System.nanoTime();
        advanceLayerAnimations(currentTime);
        hpgNetworkLayerAnimationStartAlpha = hpgNetworkLayerAlpha;
        hpgNetworkLayerAnimationTargetAlpha = optHPGNetwork.isSelected() ? 1.0 : 0.0;
        double remainingDistance = Math.abs(hpgNetworkLayerAnimationTargetAlpha - hpgNetworkLayerAlpha);
        hpgNetworkLayerAnimationDuration = getScaledLayerAnimationDuration(remainingDistance);
        hpgNetworkLayerAnimationStartTime = currentTime;
        hpgNetworkLayerAnimating = remainingDistance > 0.0;
        startLayerAnimationTimerIfNeeded();
        repaint();
    }

    private void startOperationsLayerAnimation() {
        long currentTime = System.nanoTime();
        advanceLayerAnimations(currentTime);
        operationsLayerAnimationStartAlpha = operationsLayerAlpha;
        operationsLayerAnimationTargetAlpha = optOperations.isSelected() ? 1.0 : 0.0;
        double remainingDistance = Math.abs(operationsLayerAnimationTargetAlpha - operationsLayerAlpha);
        operationsLayerAnimationDuration = getScaledLayerAnimationDuration(remainingDistance);
        operationsLayerAnimationStartTime = currentTime;
        operationsLayerAnimating = remainingDistance > 0.0;
        startLayerAnimationTimerIfNeeded();
        repaint();
    }

    private void startMapModeAnimation(MapMode selectedMode) {
        long currentTime = System.nanoTime();
        advanceLayerAnimations(currentTime);
        if (selectedMode == targetMapMode) {
            return;
        }

        MapMode oldMode = targetMapMode;
        boolean reversingActiveTransition = mapModeAnimating && (selectedMode == previousMapMode);
        double startProgress = 0.0;
        if (reversingActiveTransition) {
            MapMode outgoingMode = targetMapMode;
            startProgress = 1.0 - mapModeAnimationProgress;
            previousMapMode = outgoingMode;
        } else {
            previousMapMode = mapModeAnimating
                  ? dominantMapMode(previousMapMode, targetMapMode, mapModeAnimationProgress)
                  : targetMapMode;
        }
        targetMapMode = selectedMode;
        mapModeAnimationStartProgress = startProgress;
        mapModeAnimationProgress = startProgress;
        mapModeAnimationDuration = Math.max(1L,
              Math.round(MAP_MODE_ANIMATION_DURATION_NS * (1.0 - startProgress)));
        mapModeAnimationStartTime = currentTime;
        mapModeAnimating = previousMapMode != targetMapMode;
          mapModeTransitionSettling = false;
          clearMapModeTransitionRenderCaches();
          mapModeTransitionCacheStage = reversingActiveTransition
              ? MapModeTransitionCacheStage.READY
              : MapModeTransitionCacheStage.CARTOGRAPHY;
        startLayerAnimationTimerIfNeeded();
        repaint();
                firePropertyChange("mapMode", oldMode, selectedMode);
    }

    static MapMode dominantMapMode(MapMode previousMode, MapMode targetMode, double transitionProgress) {
        return transitionProgress < 0.5 ? previousMode : targetMode;
    }

    private void startLayerAnimationTimerIfNeeded() {
        if (hasActiveLayerAnimation() && !layerAnimationTimer.isRunning()) {
            layerAnimationTimer.start();
        }
    }

    private static long getScaledLayerAnimationDuration(double remainingDistance) {
        return Math.max(1L, Math.round(LAYER_ANIMATION_DURATION_NS * remainingDistance));
    }

    private void updateLayerAnimations() {
        boolean changed = advanceLayerAnimations(System.nanoTime());
        if (!hasActiveLayerAnimation()) {
            layerAnimationTimer.stop();
        }
        if (changed) {
            updateOptionViewBounds(getWidth(), getHeight());
            repaint();
        }
    }

    private boolean advanceLayerAnimations(long currentTime) {
        boolean changed = false;
        if (optionPanelAnimating) {
            double elapsedProgress = getAnimationProgress(currentTime, optionPanelAnimationStartTime,
                  optionPanelAnimationDuration);
            optionPanelExpansion = interpolate(optionPanelAnimationStartExpansion,
                  optionPanelAnimationTargetExpansion, easeInOutCubic(elapsedProgress));
            if (elapsedProgress >= 1.0) {
                optionPanelExpansion = optionPanelAnimationTargetExpansion;
                optionPanelAnimating = false;
                optionControl.setVisible(!optionPanelHidden);
            }
            changed = true;
        }
        if (territoryLayerAnimating) {
            double elapsedProgress = getAnimationProgress(currentTime, territoryLayerAnimationStartTime,
                  territoryLayerAnimationDuration);
            territoryLayerAlpha = interpolate(territoryLayerAnimationStartAlpha,
                  territoryLayerAnimationTargetAlpha, easeInOutCubic(elapsedProgress));
            if (elapsedProgress >= 1.0) {
                territoryLayerAlpha = territoryLayerAnimationTargetAlpha;
                territoryLayerAnimating = false;
                territoryLayerSettling = true;
            }
            changed = true;
        }
        if (hpgNetworkLayerAnimating) {
            double elapsedProgress = getAnimationProgress(currentTime, hpgNetworkLayerAnimationStartTime,
                  hpgNetworkLayerAnimationDuration);
            hpgNetworkLayerAlpha = interpolate(hpgNetworkLayerAnimationStartAlpha,
                  hpgNetworkLayerAnimationTargetAlpha, easeInOutCubic(elapsedProgress));
            if (elapsedProgress >= 1.0) {
                hpgNetworkLayerAlpha = hpgNetworkLayerAnimationTargetAlpha;
                hpgNetworkLayerAnimating = false;
            }
            changed = true;
        }
        if (operationsLayerAnimating) {
            double elapsedProgress = getAnimationProgress(currentTime, operationsLayerAnimationStartTime,
                  operationsLayerAnimationDuration);
            operationsLayerAlpha = interpolate(operationsLayerAnimationStartAlpha,
                  operationsLayerAnimationTargetAlpha, easeInOutCubic(elapsedProgress));
            if (elapsedProgress >= 1.0) {
                operationsLayerAlpha = operationsLayerAnimationTargetAlpha;
                operationsLayerAnimating = false;
            }
            changed = true;
        }
        if (mapModeAnimating) {
            if (!isPreparingMapModeTransition()) {
                double elapsedProgress = getAnimationProgress(currentTime, mapModeAnimationStartTime,
                    mapModeAnimationDuration);
                mapModeAnimationProgress = interpolate(mapModeAnimationStartProgress, 1.0,
                    easeInOutCubic(elapsedProgress));
                if (elapsedProgress >= 1.0) {
                  mapModeAnimationProgress = 1.0;
                  previousMapMode = targetMapMode;
                  mapModeAnimating = false;
                  mapModeTransitionSettling = true;
                }
            }
            changed = true;
        }
        return changed;
    }

    private boolean hasActiveLayerAnimation() {
        return optionPanelAnimating || territoryLayerAnimating || hpgNetworkLayerAnimating
              || operationsLayerAnimating || mapModeAnimating;
    }

    private static double getAnimationProgress(long currentTime, long startTime, long duration) {
        return Math.min(1.0, (double) (currentTime - startTime) / duration);
    }

    private boolean isPreparingMapModeTransition() {
          return (mapModeTransitionCacheStage == MapModeTransitionCacheStage.CARTOGRAPHY)
              || (mapModeTransitionCacheStage == MapModeTransitionCacheStage.SYSTEMS)
              || (mapModeTransitionCacheStage == MapModeTransitionCacheStage.PREVIOUS)
              || (mapModeTransitionCacheStage == MapModeTransitionCacheStage.TARGET);
    }

    private void finishSettledMapModeTransitionFrame() {
        mapModeTransitionSettling = false;
        mapModeTransitionCacheStage = MapModeTransitionCacheStage.INACTIVE;
        clearMapModeTransitionRenderCaches();
        repaint();
    }

    private static void paintLayerWithAlpha(Graphics2D graphics, double alpha,
          Consumer<Graphics2D> layerPainter) {
        Graphics2D layerGraphics = createLayerGraphicsWithAlpha(graphics, alpha);
        try {
            layerPainter.accept(layerGraphics);
        } finally {
            layerGraphics.dispose();
        }
    }

    private static Graphics2D createLayerGraphicsWithAlpha(Graphics2D graphics, double alpha) {
        Graphics2D layerGraphics = (Graphics2D) graphics.create();
        layerGraphics.setComposite(deriveCompositeWithAlpha(layerGraphics.getComposite(), alpha));
        return layerGraphics;
    }

    private static Composite deriveCompositeWithAlpha(Composite composite, double alpha) {
        float clampedAlpha = (float) Math.clamp(alpha, 0.0, 1.0);
        if (composite instanceof AlphaComposite alphaComposite) {
            return alphaComposite.derive(alphaComposite.getAlpha() * clampedAlpha);
        }
        return AlphaComposite.SrcOver.derive(clampedAlpha);
    }

    private void updateOptionViewBounds(int containerWidth, int containerHeight) {
        if ((containerWidth <= 0) || (containerHeight <= 0)) {
            return;
        }

        Dimension preferredSize = optionPanel.getPreferredSize();
        Insets controlInsets = optionControl.getInsets();
        int collapsedWidth = 0;
        int collapsedHeight = 0;
        int expandedWidth = Math.max(collapsedWidth,
              preferredSize.width + controlInsets.left + controlInsets.right);
        int expandedHeight = Math.max(collapsedHeight,
              preferredSize.height + controlInsets.top + controlInsets.bottom);
        int controlMargin = UIUtil.scaleForGUI(10);
        int availableWidth = Math.max(1, containerWidth - (controlMargin * 2));
        int availableHeight = Math.max(1, containerHeight - (controlMargin * 2));
        expandedWidth = Math.min(expandedWidth, availableWidth);
        expandedHeight = Math.min(expandedHeight, availableHeight);
        collapsedWidth = Math.min(collapsedWidth, expandedWidth);
        collapsedHeight = Math.min(collapsedHeight, expandedHeight);
        int viewportWidth = (int) Math.round(interpolate(collapsedWidth, expandedWidth, optionPanelExpansion));
        int viewportHeight = (int) Math.round(interpolate(collapsedHeight, expandedHeight, optionPanelExpansion));

        Rectangle controlBounds = new Rectangle(
              Math.max(0, containerWidth - controlMargin - viewportWidth),
              Math.max(0, containerHeight - controlMargin - viewportHeight), viewportWidth, viewportHeight);
        int contentWidth = Math.max(0, viewportWidth - controlInsets.left - controlInsets.right);
        int contentHeight = Math.max(0, viewportHeight - controlInsets.top - controlInsets.bottom);
        int expandedContentWidth = Math.max(0, expandedWidth - controlInsets.left - controlInsets.right);
        int expandedContentHeight = Math.max(0, expandedHeight - controlInsets.top - controlInsets.bottom);
        Dimension viewSize = new Dimension(expandedContentWidth, expandedContentHeight);
        Rectangle viewBounds = new Rectangle(controlInsets.left, controlInsets.top, contentWidth, contentHeight);
        Point viewPosition = new Point(0, 0);
        if (isOptionViewLayoutCurrent(optionControl, optionView, controlBounds, viewSize, viewBounds, viewPosition)) {
            return;
        }

        optionControl.setBounds(controlBounds);
        optionView.setViewSize(viewSize);
        optionView.setBounds(viewBounds);
        optionView.setViewPosition(viewPosition);
        optionControl.revalidate();
        optionView.revalidate();
    }

    static boolean isOptionViewLayoutCurrent(JPanel control, JViewport view, Rectangle controlBounds,
          Dimension viewSize, Rectangle viewBounds, Point viewPosition) {
        return controlBounds.equals(control.getBounds()) && viewSize.equals(view.getViewSize())
              && viewBounds.equals(view.getBounds()) && viewPosition.equals(view.getViewPosition());
    }

    public void setCampaign(Campaign campaign) {
        this.campaign = campaign;
        refreshSystemsFromCampaign();
        settleTravelVisualState();
        refreshNavigationAnalysis();
        repaint();
    }

    /** Refreshes immutable navigation snapshots after explicit campaign, route, date, or option changes. */
    public void refreshNavigationAnalysis() {
        refreshMapPresentationData();
        refreshRouteAssessments();
        refreshReachability();
        refreshMeasurementAssessment();
        repaint();
    }

    public void refreshPresentationData() {
        refreshMapPresentationData();
        repaint();
    }

    private void refreshRouteAssessments() {
        cachedProposedRouteAssessment = assessPath(jumpPath, true);
        cachedActiveRouteAssessment = assessPath(getActiveJumpPath(), false);
    }

    private PathAssessment assessPath(@Nullable JumpPath path, boolean includeRequestedStops) {
        if ((campaign == null) || (path == null) || (path.size() < 2)) {
            return emptyPathAssessment();
        }
        List<PlanetarySystem> requestedStops = includeRequestedStops
                                                     ? path.getSystems().stream()
                                                           .skip(1)
                                                           .filter(routePlanningHandler::isRequestedWaypoint)
                                                           .toList()
                                                     : List.of();
        PathAssessment assessment = requestedStops.isEmpty()
                                              ? campaign.assessNavigationPath(path.getSystems(),
                                                    campaign.isUseCommandCircuit())
                                              : campaign.assessNavigationPath(path.getSystems(), requestedStops,
                                                    destinationIndex -> campaign.isUseCommandCircuit());
        return assessment == null ? emptyPathAssessment() : assessment;
    }

    private void refreshReachability() {
        reachabilityRevision++;
        if ((campaign == null) || !optReachability.isSelected()) {
            cachedReachability = null;
            return;
        }
        PlanetarySystem anchor = selectedSystem == null ? campaign.getCurrentSystem() : selectedSystem;
        if (anchor == null) {
            cachedReachability = null;
            return;
        }
        cachedReachability = campaign.calculateNavigationReachability(anchor,
              ((Number) reachabilityHops.getValue()).intValue(), campaign.isUseCommandCircuit());
    }

    private void refreshMeasurementAssessment() {
        PlanetarySystem target = measurementState.end() == null
              ? measurementHoverSystem
              : measurementState.end();
        if ((campaign == null) || (measurementState.start() == null) || (target == null)) {
            cachedMeasurementAssessment = null;
            return;
        }
        cachedMeasurementAssessment = campaign.assessNavigationLeg(measurementState.start(), target,
              campaign.isUseCommandCircuit());
    }

    void stopMeasuring() {
        measurementState = MeasurementState.inactive();
        measurementHoverSystem = null;
        cachedMeasurementAssessment = null;
        optMeasureDistance.setSelected(false);
        repaint();
    }

    private static PathAssessment emptyPathAssessment() {
        return new PathAssessment(List.of(), Severity.CLEAR);
    }

    private void refreshSystemsFromCampaign() {
        String selectedSystemId = selectedSystem == null ? null : selectedSystem.getId();
        this.systems = campaign.getSystems();
        systemSpatialIndex = new SystemSpatialIndex(systems);
        refreshMapPresentationData();
        cartographyDataRevision++;
        territoryPreparationQueue.cancel();
        preparedTerritoryAtlas.clear();
        preparedSystemRenderData.clear();
        clearRenderLayerCaches();
        clearFactionLogoImages();
        requestStaticCartographyPreparation();
        if (selectedSystemId != null) {
            selectSystem(campaign.getSystemById(selectedSystemId), false);
        }
    }

    public void setJumpPath(@Nullable JumpPath path) {
        setProposedJumpPath(path);
    }

    private void setProposedJumpPath(@Nullable JumpPath path) {
        List<String> previousRouteSystemIds = getPathSystemIds(jumpPath);
        jumpPath = path == null ? new JumpPath() : path;
        List<String> proposedRouteSystemIds = getPathSystemIds(jumpPath);
        if (!proposedRouteSystemIds.isEmpty()) {
            cachedProposedRouteSystemIds = proposedRouteSystemIds;
        } else if (!previousRouteSystemIds.equals(getPathSystemIds(getActiveJumpPath()))) {
            cachedProposedRouteSystemIds = List.of();
        }
        if (jumpPath.size() > 1) {
            startProposedRouteAnimation();
        } else {
            stopProposedRouteAnimation();
        }
        refreshTravelVisualState();
        if (proposedRouteSystemIds.isEmpty()) {
            cachedProposedRouteSystemIds = List.of();
        }
        refreshRouteAssessments();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        int width = getWidth();
        int height = getHeight();
        pane.setBounds(0, 0, width, height);
        mapPanel.setBounds(0, 0, width, height);
        updateOptionViewBounds(width, height);

        super.paintComponent(g);
    }

    private JLabel createLabel(String text) {
        JLabel label = new JLabel(text);
        label.setOpaque(false);
        label.setForeground(PLANNED_ROUTE_COLOR);
        label.setFont(wholePointFont(label.getFont(), Font.BOLD, 0.85f));
        label.setBorder(BorderFactory.createEmptyBorder(0, UIUtil.scaleForGUI(2), UIUtil.scaleForGUI(3), 0));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return (label);
    }

    private JPanel createOptionDivider() {
        JPanel divider = new JPanel();
        divider.setOpaque(true);
        divider.setBackground(LAYER_CONTROL_BORDER);
        divider.setPreferredSize(new Dimension(UIUtil.scaleForGUI(150), UIUtil.scaleForGUI(1)));
        divider.setMaximumSize(new Dimension(Integer.MAX_VALUE, UIUtil.scaleForGUI(1)));
        divider.setAlignmentX(Component.LEFT_ALIGNMENT);
        return divider;
    }

    private JCheckBox createOptionCheckBox(String resourceKey) {
        String optionText = MHQInternationalization.getTextAt(RESOURCE_BUNDLE, resourceKey + ".text");
        JCheckBox checkBox = new LayerControlCheckBox(optionText);
        checkBox.setForeground(LAYER_CONTROL_TEXT);
        checkBox.setPreferredSize(UIUtil.scaleForGUI(150, 20));
        checkBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        configureLayerControlTooltip(checkBox, optionText, MHQInternationalization.getTextAt(RESOURCE_BUNDLE, resourceKey + ".toolTipText"));
        return checkBox;
    }

    private JRadioButton createOptionRadioButton(String resourceKey, MapMode mapMode) {
        String optionText = MHQInternationalization.getTextAt(RESOURCE_BUNDLE, resourceKey + ".text");
        JRadioButton radioButton = new LayerControlRadioButton(optionText);
        radioButton.setForeground(LAYER_CONTROL_TEXT);
        radioButton.setPreferredSize(UIUtil.scaleForGUI(150, 20));
        radioButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        configureLayerControlTooltip(radioButton, optionText, MHQInternationalization.getTextAt(RESOURCE_BUNDLE, resourceKey + ".toolTipText"));
        radioButton.addActionListener(e -> {
            if (radioButton.isSelected()) {
                startMapModeAnimation(mapMode);
            }
        });
        return radioButton;
    }

    private static void configureLayerControlTooltip(JComponent component, String accessibleName,
          String tooltipText) {
                component.setToolTipText(MultiLineTooltip.splitToolTip(tooltipText));
        component.getAccessibleContext().setAccessibleName(accessibleName);
        component.getAccessibleContext().setAccessibleDescription(tooltipText);
    }

    private static JToolTip createLayerControlTooltip(JComponent component) {
        JToolTip tooltip = new JToolTip();
        tooltip.setComponent(component);
        tooltip.setOpaque(true);
        tooltip.setBackground(MAP_POPUP_BACKGROUND);
        tooltip.setForeground(MAP_POPUP_TEXT);
        tooltip.setFont(component.getFont());
        tooltip.setBorder(BorderFactory.createCompoundBorder(
              BorderFactory.createLineBorder(LAYER_CONTROL_BORDER, Math.max(1, UIUtil.scaleForGUI(1))),
              BorderFactory.createEmptyBorder(UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(8),
                    UIUtil.scaleForGUI(5), UIUtil.scaleForGUI(8))));
        return tooltip;
    }

    private static final class LayerControlCheckBox extends ImmersiveCheckBox {
        private LayerControlCheckBox(String text) {
            super(text);
        }

        @Override
        public JToolTip createToolTip() {
            return createLayerControlTooltip(this);
        }
    }

    private static final class LayerControlRadioButton extends ImmersiveRadioButton {
        private LayerControlRadioButton(String text) {
            super(text);
        }

        @Override
        public JToolTip createToolTip() {
            return createLayerControlTooltip(this);
        }
    }

    private static final class LayerControlComboBox<E> extends ImmersiveComboBox<E> {
        private LayerControlComboBox(E[] items) {
            super(items);
        }

        @Override
        public JToolTip createToolTip() {
            return createLayerControlTooltip(this);
        }
    }

    private static final class LayerControlSpinner extends ImmersiveSpinner {
        private LayerControlSpinner(SpinnerModel model) {
            super(model);
        }

        @Override
        public JToolTip createToolTip() {
            return createLayerControlTooltip(this);
        }
    }

    private void selectMapMode(MapMode mapMode) {
        switch (mapMode) {
            case FACTION -> optFactions.setSelected(true);
            case TECHNOLOGY -> optTech.setSelected(true);
            case INDUSTRY -> optIndustry.setSelected(true);
            case RAW_MATERIALS -> optRawMaterials.setSelected(true);
            case OUTPUT -> optOutput.setSelected(true);
            case AGRICULTURE -> optAgriculture.setSelected(true);
            case POPULATION -> optPopulation.setSelected(true);
            case HPG -> optHPG.setSelected(true);
            case RECHARGE_STATIONS -> optRecharge.setSelected(true);
            case ACADEMIES -> optAcademies.setSelected(true);
            case HIRING_HALLS -> optHiringHalls.setSelected(true);
            case DISEASE_OUTBREAKS -> optDiseases.setSelected(true);
        }
    }

    private static void setupHexPath(@Nullable GeneralPath path, double centerX, double centerY, double radius) {
        if (null == path) {
            return;
        }
        radius *= Math.sqrt(4.0 / 3.0);
        path.reset();
        path.moveTo(centerX + radius * BASE_HEX_COORDS[0].x, centerY + radius * BASE_HEX_COORDS[0].y);
        for (int i = 1; i < 6; ++i) {
            path.lineTo(centerX + radius * BASE_HEX_COORDS[i].x, centerY + radius * BASE_HEX_COORDS[i].y);
        }
        path.closePath();
    }

    private void paintStaticCartographyBackground(Graphics2D graphics, RenderViewKey renderViewKey) {
        drawMapBackground(graphics, renderViewKey.width(), renderViewKey.height());
    }

    private void paintStaticTerritoryLayer(Graphics2D graphics, TerritoryAtlas atlas,
          TerritoryRenderKey renderKey, double alpha) {
        RenderViewKey viewKey = renderKey.viewKey();
        int overscan = renderLayerOverscan(viewKey.width(), viewKey.height(), viewKey.pixelScale());
        if (overscan == 0) {
            territoryRenderCache.clear();
            paintLayerWithAlpha(graphics, alpha, layerGraphics -> drawTerritoryLayer(layerGraphics, atlas));
            return;
        }
        TerritoryDataKey dataKey = new TerritoryDataKey(renderKey.date(), renderKey.dataRevision());
        PannableRenderLayer territory = territoryRenderCache.getOrRender(dataKey, viewKey, overscan,
              layerGraphics -> drawTerritoryLayer(layerGraphics, atlas, overscan));
          drawPannableRenderLayer(graphics, territory, viewKey.width(), viewKey.height(), alpha);
    }

    private @Nullable AdministrativeDisplayDetail selectedAdministrativeDetail() {
        return optAdministrativeBoundaries.isSelected()
              ? ObjectUtility.nonNull((AdministrativeDisplayDetail) optAdministrativeDetail.getSelectedItem(),
                    AdministrativeDisplayDetail.REGIONS)
              : null;
    }

    private void drawSelectedAdministrativeBoundaries(Graphics2D graphics, TerritoryAtlas atlas,
          RenderViewKey viewKey, int overscan) {
        AdministrativeDisplayDetail detail = selectedAdministrativeDetail();
        if (detail != null) {
            drawAdministrativeBoundaryLayer(graphics, atlas, viewKey, overscan, detail);
        }
    }

        private void paintAdministrativeBoundaryLayer(Graphics2D graphics, TerritoryAtlas atlas,
            TerritoryRenderKey renderKey, AdministrativeDisplayDetail detail) {
          RenderViewKey viewKey = renderKey.viewKey();
          int overscan = renderLayerOverscan(viewKey.width(), viewKey.height(), viewKey.pixelScale());
          if (overscan == 0) {
            administrativeRenderCache.clear();
            drawAdministrativeBoundaryLayer(graphics, atlas, viewKey, 0, detail);
            return;
          }
          AdministrativeRenderKey administrativeKey = new AdministrativeRenderKey(
              new TerritoryDataKey(renderKey.date(), renderKey.dataRevision()), detail);
          PannableRenderLayer boundaries = administrativeRenderCache.getOrRender(
              administrativeKey, viewKey, overscan,
              layerGraphics -> drawAdministrativeBoundaryLayer(layerGraphics, atlas, viewKey, overscan, detail));
          drawPannableRenderLayer(graphics, boundaries, viewKey.width(), viewKey.height(), 1.0);
        }

        private void paintRetainedMapModeTransition(Graphics2D graphics, TerritoryAtlas atlas,
            TerritoryRenderKey renderKey, Map<String, SystemRenderData> systemRenderData,
            MapMode previousMode, MapMode targetMode, HpgNetworkDetail hpgNetworkDetail,
            double systemSize, double territoryAlpha, double factionLogoAlpha,
            double hpgNetworkAlpha, SemanticZoomProfile semanticZoom, Stroke thick,
            Stroke dashed, List<PlanetarySystem> activeRouteSystems,
            int revealedProposedRouteSystemCount, double transitionProgress) {
          territoryRenderCache.clear();
          factionLogoRenderCache.clear();
          retainedSystemArtRenderCache.clear();
          RenderViewKey viewKey = renderKey.viewKey();
          FactionLogoRenderKey factionLogoRenderKey = createFactionLogoRenderKey(renderKey);
          int overscan = renderLayerOverscan(viewKey.width(), viewKey.height(), viewKey.pixelScale());
          RetainedCartographyKey stableCartographyKey = createRetainedCartographyKey(
              renderKey, targetMode, hpgNetworkDetail, systemSize, territoryAlpha,
              0.0, hpgNetworkAlpha, semanticZoom, factionLogoRenderKey);
          RetainedNavigationKey stableKey = new RetainedNavigationKey(stableCartographyKey,
              getPathSystemIds(jumpPath), getSystemIds(activeRouteSystems), reachabilityRevision,
              selectedAdministrativeDetail());
          PannableRenderLayer cartographyLayer = getRetainedCartographyLayer(
              stableCartographyKey, viewKey,
              retainedCartographyOverscan(viewKey.width(), viewKey.height(), viewKey.pixelScale()), overscan,
              atlas, territoryAlpha);
                    if (mapModeTransitionCacheStage == MapModeTransitionCacheStage.CARTOGRAPHY) {
            mapModeTransitionBaseRenderCache.getOrRender(
                stableKey, viewKey, overscan,
                layerGraphics -> drawRetainedMapModeTransitionBase(layerGraphics, cartographyLayer,
                                        atlas, viewKey, overscan,
                                        systemRenderData, hpgNetworkDetail, systemSize,
                                        hpgNetworkAlpha, semanticZoom, thick, dashed,
                    activeRouteSystems, revealedProposedRouteSystemCount));
                        mapModeTransitionCacheStage = MapModeTransitionCacheStage.SYSTEMS;
                        paintRetainedMapModeTransitionSource(graphics, atlas, renderKey, systemRenderData,
                                previousMode, hpgNetworkDetail, systemSize, territoryAlpha, factionLogoAlpha,
                                hpgNetworkAlpha, semanticZoom, thick, dashed, activeRouteSystems,
                                revealedProposedRouteSystemCount);
                        repaint();
                        return;
                    }
                    if (mapModeTransitionCacheStage == MapModeTransitionCacheStage.SYSTEMS) {
                        mapModeTransitionSystemRenderCache.getOrRender(
                                stableCartographyKey, viewKey, overscan,
                                layerGraphics -> drawRetainedSystemArt(layerGraphics, systemRenderData,
                                        targetMode, systemSize, semanticZoom, overscan, true, false));
            mapModeTransitionCacheStage = MapModeTransitionCacheStage.PREVIOUS;
            paintRetainedMapModeTransitionSource(graphics, atlas, renderKey, systemRenderData,
                previousMode, hpgNetworkDetail, systemSize, territoryAlpha, factionLogoAlpha,
                hpgNetworkAlpha, semanticZoom, thick, dashed, activeRouteSystems,
                revealedProposedRouteSystemCount);
            repaint();
            return;
          }
          if (mapModeTransitionCacheStage == MapModeTransitionCacheStage.PREVIOUS) {
            getRetainedMapModeEndpoint(previousMapModeRenderCache, atlas, renderKey,
                factionLogoRenderKey, systemRenderData, previousMode, hpgNetworkDetail,
                systemSize, factionLogoAlpha, semanticZoom, overscan);
            mapModeTransitionCacheStage = MapModeTransitionCacheStage.TARGET;
            paintRetainedMapModeTransitionSource(graphics, atlas, renderKey, systemRenderData,
                previousMode, hpgNetworkDetail, systemSize, territoryAlpha, factionLogoAlpha,
                hpgNetworkAlpha, semanticZoom, thick, dashed, activeRouteSystems,
                revealedProposedRouteSystemCount);
            repaint();
            return;
          }
          if (mapModeTransitionCacheStage == MapModeTransitionCacheStage.TARGET) {
            getRetainedMapModeEndpoint(targetMapModeRenderCache, atlas, renderKey,
                factionLogoRenderKey, systemRenderData, targetMode, hpgNetworkDetail,
                systemSize, factionLogoAlpha, semanticZoom, overscan);
            mapModeTransitionCacheStage = MapModeTransitionCacheStage.READY;
            mapModeAnimationStartTime = System.nanoTime();
            paintRetainedMapModeTransitionSource(graphics, atlas, renderKey, systemRenderData,
                previousMode, hpgNetworkDetail, systemSize, territoryAlpha, factionLogoAlpha,
                hpgNetworkAlpha, semanticZoom, thick, dashed, activeRouteSystems,
                revealedProposedRouteSystemCount);
            repaint();
            return;
          }
          PannableRenderLayer stableLayer = mapModeTransitionBaseRenderCache.getOrRender(
              stableKey, viewKey, overscan,
              layerGraphics -> drawRetainedMapModeTransitionBase(layerGraphics, cartographyLayer,
                  atlas, viewKey, overscan,
                  systemRenderData, hpgNetworkDetail, systemSize,
                  hpgNetworkAlpha, semanticZoom, thick, dashed,
                  activeRouteSystems, revealedProposedRouteSystemCount));
          drawPannableRenderLayer(graphics, stableLayer, viewKey.width(), viewKey.height(), 1.0);
          PannableRenderLayer systemLayer = mapModeTransitionSystemRenderCache.getOrRender(
              stableCartographyKey, viewKey, overscan,
              layerGraphics -> drawRetainedSystemArt(layerGraphics, systemRenderData,
                  targetMode, systemSize, semanticZoom, overscan, true, false));
          drawPannableRenderLayer(graphics, systemLayer, viewKey.width(), viewKey.height(), 1.0);
          PannableRenderLayer previousLayer = getRetainedMapModeEndpoint(
              previousMapModeRenderCache, atlas, renderKey,
              factionLogoRenderKey, systemRenderData, previousMode, hpgNetworkDetail,
              systemSize, factionLogoAlpha, semanticZoom, overscan);
          drawPannableRenderLayer(graphics, previousLayer, viewKey.width(), viewKey.height(),
              1.0 - transitionProgress);
          PannableRenderLayer targetLayer = getRetainedMapModeEndpoint(
              targetMapModeRenderCache, atlas, renderKey,
              factionLogoRenderKey, systemRenderData, targetMode, hpgNetworkDetail,
              systemSize, factionLogoAlpha, semanticZoom, overscan);
          drawPannableRenderLayer(graphics, targetLayer, viewKey.width(), viewKey.height(),
              transitionProgress);
        }

        private void paintRetainedMapModeTransitionSource(Graphics2D graphics,
            TerritoryAtlas atlas, TerritoryRenderKey renderKey,
            Map<String, SystemRenderData> systemRenderData, MapMode mapMode,
            HpgNetworkDetail hpgNetworkDetail, double systemSize, double territoryAlpha,
            double factionLogoAlpha, double hpgNetworkAlpha, SemanticZoomProfile semanticZoom,
            Stroke thick, Stroke dashed, List<PlanetarySystem> activeRouteSystems,
            int revealedProposedRouteSystemCount) {
          double sourceFactionLogoAlpha = mapMode == MapMode.FACTION ? factionLogoAlpha : 0.0;
          paintRetainedNavigationLayer(graphics, atlas, renderKey, systemRenderData,
              mapMode, hpgNetworkDetail, systemSize, territoryAlpha, sourceFactionLogoAlpha,
              hpgNetworkAlpha, semanticZoom, thick, dashed, activeRouteSystems,
              revealedProposedRouteSystemCount);
        }

        private void drawRetainedMapModeTransitionBase(Graphics2D graphics,
                        PannableRenderLayer cartographyLayer,
            TerritoryAtlas atlas, RenderViewKey viewKey, int overscan,
            Map<String, SystemRenderData> systemRenderData,
                        HpgNetworkDetail hpgNetworkDetail, double systemSize,
            double hpgNetworkAlpha, SemanticZoomProfile semanticZoom, Stroke thick,
            Stroke dashed, List<PlanetarySystem> activeRouteSystems,
                        int revealedProposedRouteSystemCount) {
                    drawLayerImage(graphics, cartographyLayer);
                  drawSelectedAdministrativeBoundaries(graphics, atlas, viewKey, overscan);
          drawReachability(graphics, systemSize, semanticZoom.detailedOverlayAlpha(), systemRenderData);
          drawProposedRoute(graphics, new Arc2D.Double(), systemSize,
              revealedProposedRouteSystemCount, semanticZoom.detailedOverlayAlpha());
          if (hpgNetworkAlpha > 0.0) {
            paintLayerWithAlpha(graphics, hpgNetworkAlpha,
                layerGraphics -> drawHpgNetworkLayer(layerGraphics, thick, dashed,
                    hpgNetworkDetail, false));
          }
          if (!activeRouteSystems.isEmpty()) {
            drawActiveRoute(graphics, new Arc2D.Double(), activeRouteSystems, systemSize,
                1.0, semanticZoom.detailedOverlayAlpha());
          }
        }

        private PannableRenderLayer getRetainedMapModeEndpoint(
            PannableRenderLayerCache<RetainedCartographyKey> cache, TerritoryAtlas atlas,
            TerritoryRenderKey renderKey, FactionLogoRenderKey factionLogoRenderKey,
            Map<String, SystemRenderData> systemRenderData, MapMode mapMode,
            HpgNetworkDetail hpgNetworkDetail, double systemSize,
            double factionLogoAlpha, SemanticZoomProfile semanticZoom, int overscan) {
          RenderViewKey viewKey = renderKey.viewKey();
          double endpointFactionLogoAlpha = mapMode == MapMode.FACTION ? factionLogoAlpha : 0.0;
          RetainedCartographyKey key = createRetainedCartographyKey(
              renderKey, mapMode, hpgNetworkDetail, systemSize, 0.0,
              endpointFactionLogoAlpha, 0.0, semanticZoom, factionLogoRenderKey);
          return cache.getOrRender(
              key, viewKey, overscan, layerGraphics -> {
                if (endpointFactionLogoAlpha > 0.0) {
                  paintLayerWithAlpha(layerGraphics, endpointFactionLogoAlpha,
                      logoGraphics -> drawFactionLogoLayer(logoGraphics, atlas,
                          factionLogoRenderKey, false));
                }
                drawRetainedSystemArt(layerGraphics, systemRenderData, mapMode,
                    systemSize, semanticZoom, overscan, false, true);
              });
        }

        private void paintRetainedNavigationLayer(Graphics2D graphics, TerritoryAtlas atlas,
            TerritoryRenderKey renderKey, Map<String, SystemRenderData> systemRenderData,
            MapMode mapMode, HpgNetworkDetail hpgNetworkDetail, double systemSize,
            double territoryAlpha, double factionLogoAlpha, double hpgNetworkAlpha,
            SemanticZoomProfile semanticZoom, Stroke thick, Stroke dashed,
            List<PlanetarySystem> activeRouteSystems, int revealedProposedRouteSystemCount) {
          territoryRenderCache.clear();
          factionLogoRenderCache.clear();
          retainedSystemArtRenderCache.clear();
          RenderViewKey viewKey = renderKey.viewKey();
          FactionLogoRenderKey factionLogoRenderKey = createFactionLogoRenderKey(renderKey);
          int overscan = renderLayerOverscan(viewKey.width(), viewKey.height(), viewKey.pixelScale());
          int cartographyOverscan = retainedCartographyOverscan(viewKey.width(), viewKey.height(),
              viewKey.pixelScale());
          if ((overscan == 0) || (cartographyOverscan == 0)) {
                        clearRetainedCartographyRenderCache();
            retainedNavigationRenderCache.clear();
            drawRetainedNavigationLayer(graphics, null, atlas, factionLogoRenderKey, systemRenderData,
                mapMode, hpgNetworkDetail, systemSize, territoryAlpha, factionLogoAlpha,
                hpgNetworkAlpha, semanticZoom, thick, dashed, activeRouteSystems,
                revealedProposedRouteSystemCount, 0);
            return;
          }

          RetainedCartographyKey cartographyKey = createRetainedCartographyKey(
              renderKey, mapMode, hpgNetworkDetail, systemSize, territoryAlpha,
              factionLogoAlpha, hpgNetworkAlpha, semanticZoom, factionLogoRenderKey);
          RetainedCartographyKey baseCartographyKey = createRetainedCartographyKey(
              renderKey, mapMode, hpgNetworkDetail, systemSize, territoryAlpha,
              0.0, hpgNetworkAlpha, semanticZoom, factionLogoRenderKey);
          PannableRenderLayer cartographyLayer = getRetainedCartographyLayer(
              baseCartographyKey, viewKey, cartographyOverscan, overscan, atlas, territoryAlpha);
          RetainedNavigationKey key = new RetainedNavigationKey(cartographyKey,
              getPathSystemIds(jumpPath), getSystemIds(activeRouteSystems), reachabilityRevision,
              selectedAdministrativeDetail());
          PannableRenderLayer retainedLayer = retainedNavigationRenderCache.getOrRender(
              key, viewKey, overscan,
              layerGraphics -> drawRetainedNavigationLayer(layerGraphics, cartographyLayer,
                  atlas, factionLogoRenderKey,
                  systemRenderData, mapMode, hpgNetworkDetail, systemSize, territoryAlpha,
                  factionLogoAlpha, hpgNetworkAlpha, semanticZoom, thick, dashed,
                  activeRouteSystems, revealedProposedRouteSystemCount, overscan));
          drawPannableRenderLayer(graphics, retainedLayer, viewKey.width(), viewKey.height(), 1.0);
        }

        private void drawRetainedNavigationLayer(Graphics2D graphics,
            @Nullable PannableRenderLayer cartographyLayer, TerritoryAtlas atlas,
            FactionLogoRenderKey factionLogoRenderKey,
            Map<String, SystemRenderData> systemRenderData, MapMode mapMode,
            HpgNetworkDetail hpgNetworkDetail, double systemSize, double territoryAlpha,
            double factionLogoAlpha, double hpgNetworkAlpha, SemanticZoomProfile semanticZoom,
            Stroke thick, Stroke dashed, List<PlanetarySystem> activeRouteSystems,
            int revealedProposedRouteSystemCount, int overscan) {
                    if (cartographyLayer == null) {
                        drawRetainedCartographyLayer(graphics, atlas, factionLogoRenderKey,
                                territoryAlpha, 0.0, overscan);
                    } else {
                        drawLayerImage(graphics, cartographyLayer);
                    }
                    if (factionLogoAlpha > 0.0) {
                      paintLayerWithAlpha(graphics, factionLogoAlpha,
                          layerGraphics -> drawFactionLogoLayer(layerGraphics, atlas,
                              factionLogoRenderKey, false));
                    }
          drawSelectedAdministrativeBoundaries(graphics, atlas,
              factionLogoRenderKey.territoryKey().viewKey(), overscan);
          drawReachability(graphics, systemSize, semanticZoom.detailedOverlayAlpha(), systemRenderData);
          drawProposedRoute(graphics, new Arc2D.Double(), systemSize,
              revealedProposedRouteSystemCount, semanticZoom.detailedOverlayAlpha());
          if (hpgNetworkAlpha > 0.0) {
            paintLayerWithAlpha(graphics, hpgNetworkAlpha,
                layerGraphics -> drawHpgNetworkLayer(layerGraphics, thick, dashed,
                    hpgNetworkDetail, false));
          }
          if (!activeRouteSystems.isEmpty()) {
            drawActiveRoute(graphics, new Arc2D.Double(), activeRouteSystems, systemSize,
                1.0, semanticZoom.detailedOverlayAlpha());
          }
          drawRetainedSystemArt(graphics, systemRenderData, mapMode, systemSize,
              semanticZoom, overscan);
        }

        private static List<String> getSystemIds(List<PlanetarySystem> routeSystems) {
          return routeSystems.stream().map(PlanetarySystem::getId).toList();
        }

        private RetainedCartographyKey createRetainedCartographyKey(TerritoryRenderKey renderKey,
            MapMode mapMode, HpgNetworkDetail hpgNetworkDetail, double systemSize,
            double territoryAlpha, double factionLogoAlpha, double hpgNetworkAlpha,
            SemanticZoomProfile semanticZoom, FactionLogoRenderKey factionLogoRenderKey) {
          return new RetainedCartographyKey(
              new TerritoryDataKey(renderKey.date(), renderKey.dataRevision()), mapMode,
              hpgNetworkDetail, optEmptySystems.isSelected(), Double.doubleToLongBits(territoryAlpha),
              Double.doubleToLongBits(factionLogoAlpha), Double.doubleToLongBits(hpgNetworkAlpha),
              Double.doubleToLongBits(semanticZoom.systemContactAlpha()),
              Double.doubleToLongBits(semanticZoom.systemDetailAlpha()),
              Double.doubleToLongBits(semanticZoom.serviceAlpha()), Double.doubleToLongBits(systemSize),
              factionLogoRenderKey.majorMinimumSize(), factionLogoRenderKey.compactMinimumSize(),
              factionLogoRenderKey.maximumSize(), factionLogoRenderKey.collisionPadding(),
              factionLogoRenderKey.shadowOffset());
        }

          private void continueTerritoryLayerSettling(TerritoryAtlas atlas,
              TerritoryRenderKey renderKey, MapMode mapMode, HpgNetworkDetail hpgNetworkDetail,
              double systemSize, double territoryAlpha, double factionLogoAlpha,
              double hpgNetworkAlpha, SemanticZoomProfile semanticZoom) {
            RenderViewKey viewKey = renderKey.viewKey();
            FactionLogoRenderKey factionLogoRenderKey = createFactionLogoRenderKey(renderKey);
            RetainedCartographyKey key = createRetainedCartographyKey(renderKey, mapMode,
                hpgNetworkDetail, systemSize, territoryAlpha, 0.0,
                hpgNetworkAlpha, semanticZoom, factionLogoRenderKey).territoryOnly();
            PannableRenderLayerSnapshot<RetainedCartographyKey> exactLayer =
                retainedCartographyRenderCache.snapshot(key);
            if ((exactLayer != null) && exactLayer.renderedView().equals(viewKey)) {
                territoryLayerSettling = false;
                mapPanel.repaint();
                return;
            }

            int overscan = retainedCartographyOverscan(viewKey.width(), viewKey.height(), viewKey.pixelScale());
            if (overscan == 0) {
                territoryLayerSettling = false;
                return;
            }
            retainedCartographyPreparationQueue.request(new RetainedCartographyRenderRequest(
                key, viewKey, overscan, atlas, territoryAlpha));
          }

        private void paintRetainedCartographyLayer(Graphics2D graphics, TerritoryAtlas atlas,
            TerritoryRenderKey renderKey,
            MapMode mapMode, HpgNetworkDetail hpgNetworkDetail, double systemSize,
                double territoryAlpha, double factionLogoAlpha, double hpgNetworkAlpha,
                SemanticZoomProfile semanticZoom) {
                    territoryRenderCache.clear();
          RenderViewKey viewKey = renderKey.viewKey();
              FactionLogoRenderKey factionLogoRenderKey = createFactionLogoRenderKey(renderKey);
                    int overscan = retainedCartographyOverscan(viewKey.width(), viewKey.height(),
                        viewKey.pixelScale());
          if (overscan == 0) {
                        clearRetainedCartographyRenderCache();
                drawRetainedCartographyLayer(graphics, atlas,
                    factionLogoRenderKey, territoryAlpha, 0.0, 0);
                paintStaticFactionLogoLayer(graphics, atlas, factionLogoRenderKey,
                    factionLogoAlpha);
            return;
          }

          RetainedCartographyKey key = createRetainedCartographyKey(
              renderKey, mapMode, hpgNetworkDetail, systemSize, territoryAlpha,
              0.0, hpgNetworkAlpha, semanticZoom, factionLogoRenderKey);
          if (isZoomInteractionActive()) {
              paintActiveZoomCartographyLayer(graphics, key, viewKey, overscan, atlas, territoryAlpha);
              if (factionLogoAlpha > 0.0) {
                paintLayerWithAlpha(graphics, factionLogoAlpha,
                    layerGraphics -> drawFactionLogoLayer(layerGraphics, atlas,
                        factionLogoRenderKey));
              }
              return;
          }
          PannableRenderLayer retainedLayer = getRetainedCartographyLayer(
              key, viewKey, overscan, 0, atlas, territoryAlpha);
          drawPannableRenderLayer(graphics, retainedLayer, viewKey.width(), viewKey.height(), 1.0);
          paintStaticFactionLogoLayer(graphics, atlas, factionLogoRenderKey, factionLogoAlpha);
        }

        private void paintActiveZoomCartographyLayer(Graphics2D graphics, RetainedCartographyKey key,
              RenderViewKey viewKey, int overscan, TerritoryAtlas atlas, double territoryAlpha) {
                        key = key.territoryOnly();
            RetainedCartographyRenderRequest request = new RetainedCartographyRenderRequest(
                key, viewKey, overscan, atlas, territoryAlpha);
            PannableRenderLayer availableLayer = retainedCartographyRenderCache.getOrRefresh(
                  key, viewKey, overscan, 0,
                layerGraphics -> drawRetainedCartographyTerritory(
                    layerGraphics, atlas, viewKey, territoryAlpha, overscan));
            if (availableLayer != null) {
                drawPannableRenderLayer(graphics, availableLayer, viewKey.width(), viewKey.height(), 1.0);
                return;
            }

            PannableRenderLayerSnapshot<RetainedCartographyKey> previousLayer =
                  retainedCartographyRenderCache.snapshot();
            retainedCartographyPreparationQueue.request(request);
            if ((previousLayer != null) && previousLayer.key().dataKey().equals(key.dataKey())) {
                retainedCartographyProvisional = true;
                drawPannableSnapshot(graphics, previousLayer, viewKey, 1.0);
            } else {
                drawRetainedCartographyTerritory(graphics, atlas, viewKey, territoryAlpha, 0);
            }
        }

        private PannableRenderLayer getRetainedCartographyLayer(RetainedCartographyKey key,
                        RenderViewKey viewKey, int overscan, int requiredMargin,
            TerritoryAtlas atlas, double territoryAlpha) {
            key = key.territoryOnly();
            RetainedCartographyRenderRequest request = new RetainedCartographyRenderRequest(
                  key, viewKey, overscan, atlas, territoryAlpha);
            PannableRenderLayer availableLayer = retainedCartographyRenderCache.getOrRefresh(
                key, viewKey, overscan, requiredMargin,
                layerGraphics -> drawRetainedCartographyTerritory(
                    layerGraphics, atlas, viewKey, territoryAlpha, overscan));
            if (availableLayer != null) {
                if (retainedCartographyProvisional) {
                    retainedCartographyPreparationQueue.request(request);
                }
                return availableLayer;
            }

            PannableRenderLayerSnapshot<RetainedCartographyKey> previousLayer =
                retainedCartographyRenderCache.snapshot();
            retainedCartographyPreparationQueue.request(request);
            double pixelScale = viewKey.pixelScale();
            int deviceOverscan = deviceOverscan(overscan, pixelScale);
            BufferedImage fallbackImage = new BufferedImage(
                deviceExtent(viewKey.width(), pixelScale) + (deviceOverscan * 2),
                deviceExtent(viewKey.height(), pixelScale) + (deviceOverscan * 2),
                BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D fallbackGraphics = fallbackImage.createGraphics();
            try {
                fallbackGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                fallbackGraphics.translate(deviceOverscan, deviceOverscan);
                fallbackGraphics.scale(pixelScale, pixelScale);
                if ((previousLayer != null)
                    && previousLayer.key().dataKey().equals(key.dataKey())) {
                  drawPannableSnapshot(fallbackGraphics, previousLayer, viewKey, 1.0);
                }
            } finally {
                fallbackGraphics.dispose();
            }
            retainedCartographyRenderCache.install(key, viewKey, overscan, fallbackImage);
            retainedCartographyProvisional = true;
            return new PannableRenderLayer(fallbackImage, -deviceOverscan, -deviceOverscan, pixelScale);
        }

        private void drawRetainedCartographyLayer(Graphics2D graphics, TerritoryAtlas atlas,
            FactionLogoRenderKey factionLogoRenderKey, double territoryAlpha,
            double factionLogoAlpha, int overscan) {
                    drawRetainedCartographyTerritory(graphics, atlas,
                            factionLogoRenderKey.territoryKey().viewKey(), territoryAlpha, overscan);
              if (factionLogoAlpha > 0.0) {
                paintLayerWithAlpha(graphics, factionLogoAlpha,
                    layerGraphics -> drawFactionLogoLayer(layerGraphics, atlas,
                        factionLogoRenderKey, false));
              }
        }

                    private static void drawRetainedCartographyTerritory(Graphics2D graphics,
                            TerritoryAtlas atlas, RenderViewKey viewKey, double territoryAlpha, int overscan) {
                        if (territoryAlpha > 0.0) {
                            paintLayerWithAlpha(graphics, territoryAlpha,
                                    layerGraphics -> drawTerritoryLayer(layerGraphics, atlas, viewKey, overscan));
                        }
                    }

          static BufferedImage renderRetainedCartographyTerritory(
              RetainedCartographyRenderRequest request) {
            double pixelScale = request.viewKey().pixelScale();
            int deviceOverscan = deviceOverscan(request.overscan(), pixelScale);
            int width = deviceExtent(request.viewKey().width(), pixelScale) + (deviceOverscan * 2);
            int height = deviceExtent(request.viewKey().height(), pixelScale) + (deviceOverscan * 2);
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D graphics = image.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.translate(deviceOverscan, deviceOverscan);
                graphics.scale(pixelScale, pixelScale);
                drawRetainedCartographyTerritory(graphics, request.atlas(), request.viewKey(),
                    request.territoryAlpha(), request.overscan());
                return image;
            } catch (RuntimeException | Error exception) {
                image.flush();
                throw exception;
            } finally {
                graphics.dispose();
            }
          }

          private void installRetainedCartography(RetainedCartographyRenderRequest request,
              BufferedImage image) {
            double unit = conf.scale * paintPixelScale;
            RenderViewKey currentView = RenderViewKey.create(mapPanel.getWidth(), mapPanel.getHeight(),
                snapToDevicePixel(conf.centerX, unit, paintPixelScale * mapPanel.getWidth() / 2.0),
                snapToDevicePixel(conf.centerY, unit, paintPixelScale * mapPanel.getHeight() / 2.0), conf.scale,
                paintPixelScale);
            TerritoryDataKey currentDataKey = new TerritoryDataKey(
                campaign.getLocalDate(), cartographyDataRevision);
            if (!request.viewKey().equals(currentView)
                || !request.key().dataKey().equals(currentDataKey)) {
                image.flush();
                mapPanel.repaint();
                return;
            }
            retainedCartographyRenderCache.install(
                request.key(), request.viewKey(), request.overscan(), image);
            retainedCartographyProvisional = false;
            retainedNavigationRenderCache.clear();
            mapModeTransitionBaseRenderCache.clear();
            mapPanel.repaint();
          }

            private void paintRetainedSystemArtLayer(Graphics2D graphics, TerritoryRenderKey renderKey,
                Map<String, SystemRenderData> systemRenderData, MapMode mapMode,
                HpgNetworkDetail hpgNetworkDetail, double systemSize, double territoryAlpha,
                double factionLogoAlpha, double hpgNetworkAlpha, SemanticZoomProfile semanticZoom) {
              RenderViewKey viewKey = renderKey.viewKey();
              FactionLogoRenderKey factionLogoRenderKey = createFactionLogoRenderKey(renderKey);
              int overscan = renderLayerOverscan(viewKey.width(), viewKey.height(), viewKey.pixelScale());
              if (overscan == 0) {
                retainedSystemArtRenderCache.clear();
                drawRetainedSystemArt(graphics, systemRenderData, mapMode, systemSize, semanticZoom, 0);
                return;
              }

              RetainedCartographyKey key = new RetainedCartographyKey(
                  new TerritoryDataKey(renderKey.date(), renderKey.dataRevision()), mapMode,
                  hpgNetworkDetail, optEmptySystems.isSelected(), 0L, 0L, 0L,
                  Double.doubleToLongBits(semanticZoom.systemContactAlpha()),
                  Double.doubleToLongBits(semanticZoom.systemDetailAlpha()),
                  Double.doubleToLongBits(semanticZoom.serviceAlpha()), Double.doubleToLongBits(systemSize),
                  factionLogoRenderKey.majorMinimumSize(), factionLogoRenderKey.compactMinimumSize(),
                  factionLogoRenderKey.maximumSize(), factionLogoRenderKey.collisionPadding(),
                  factionLogoRenderKey.shadowOffset());
              PannableRenderLayer retainedLayer = retainedSystemArtRenderCache.getOrRender(
                  key, viewKey, overscan,
                  layerGraphics -> drawRetainedSystemArt(layerGraphics, systemRenderData, mapMode,
                      systemSize, semanticZoom, overscan));
              drawPannableRenderLayer(graphics, retainedLayer, viewKey.width(), viewKey.height(), 1.0);
            }

        private void drawRetainedSystemArt(Graphics2D graphics,
            Map<String, SystemRenderData> systemRenderData, MapMode mapMode,
            double systemSize, SemanticZoomProfile semanticZoom, int overscan) {
          drawRetainedSystemArt(graphics, systemRenderData, mapMode, systemSize,
              semanticZoom, overscan, true, true);
        }

    record BaseTileContent(TerritoryDataKey dataKey, boolean territory) {
    }

    record AdministrativeTileContent(TerritoryDataKey dataKey, AdministrativeDisplayDetail detail) {
    }

    record HpgTileContent(TerritoryDataKey dataKey, @Nullable HpgNetworkDetail selectedHpgDetail,
          long semanticReferenceBits) {
    }

    /** Star art; a null map mode selects the intrinsic stars, otherwise that mode's contacts and rings. */
    record SystemArtTileContent(TerritoryDataKey dataKey, @Nullable MapMode mapMode, boolean showEmptySystems,
          long semanticReferenceBits, long minimumDotSizeBits, long maximumDotSizeBits) {
    }

    /** A faction logo placed in global physical pixels for one zoom level; sources are scaled while drawing. */
    private record PlacedFactionLogo(FactionLogoKey logoKey, FactionLogoImage source, int deviceX, int deviceY,
          int deviceWidth, int deviceHeight, int shadowOffset) {
    }

    private record FactionLogoLayoutKey(int year, long scaleBits, long pixelScaleBits, int majorMinimumSize,
          int compactMinimumSize, int maximumSize, int collisionPadding, int shadowOffset) {
    }

    record HpgTileLink(double primaryX, double primaryY, double secondaryX, double secondaryY, boolean classA) {
    }

    private record AnalyticalColorKey(TerritoryDataKey dataKey, MapMode mapMode) {
    }

    private AnalyticalColorKey analyticalColorKey;
    private Map<String, Color> analyticalColors = Map.of();

    private Map<String, Color> getAnalyticalSystemColors(TerritoryDataKey dataKey, MapMode mapMode) {
        if (mapMode == MapMode.FACTION) {
            return Map.of();
        }
        AnalyticalColorKey key = new AnalyticalColorKey(dataKey, mapMode);
        if (!key.equals(analyticalColorKey)) {
            Map<String, Color> colors = new HashMap<>();
            for (PlanetarySystem system : systems) {
                colors.put(system.getId(), getSystemColor(system, mapMode));
            }
            analyticalColors = Map.copyOf(colors);
            analyticalColorKey = key;
        }
        return analyticalColors;
    }

    /** Inputs shared by the tile layers for one painted frame. */
    private record TileFrame(@Nullable TerritoryAtlas atlas, Map<String, SystemRenderData> systemRenderData,
          TerritoryDataKey dataKey, double semanticReference, MapTileLayer.Camera camera,
          MapTileLayer.Camera target, MapTileLayer.RequestMode requestMode) {
    }

    private static BaseTileContent baseTileContent(TileFrame frame, boolean territory) {
        return new BaseTileContent(frame.dataKey(), territory);
    }

    private static MapTileLayer.LevelSource baseTileSource(TileFrame frame, BaseTileContent content) {
        return (scale, pixelScale) -> createBaseTileRenderer(frame.atlas(), content, scale);
    }

    private HpgTileContent hpgTileContent(TileFrame frame) {
        return new HpgTileContent(frame.dataKey(), (HpgNetworkDetail) optHpgNetworkDetail.getSelectedItem(),
              Double.doubleToLongBits(frame.semanticReference()));
    }

    private SystemArtTileContent systemArtTileContent(TileFrame frame, @Nullable MapMode mapMode) {
        return new SystemArtTileContent(frame.dataKey(), mapMode, optEmptySystems.isSelected(),
              Double.doubleToLongBits(frame.semanticReference()), Double.doubleToLongBits(conf.minDotSize),
              Double.doubleToLongBits(conf.maxDotSize));
    }

    private MapTileLayer.LevelSource systemArtTileSource(TileFrame frame, SystemArtTileContent content) {
        return (scale, pixelScale) -> createSystemArtTileRenderer(frame.systemRenderData(), content, scale);
    }

    /** The territory variants composited for the current fade: absent, present, or both. */
    private List<Boolean> visibleTerritoryVariants() {
        if (territoryLayerAlpha >= 1.0) {
            return List.of(true);
        }
        return territoryLayerAlpha <= 0.0 ? List.of(false) : List.of(false, true);
    }

    /**
     * Holds layer fades at their starting point until the tiles they fade towards are ready, so a fade never starts
     * by blocking on, or flashing in place of, tiles that have not been rendered yet.
     */
    private void prepareTiledTransitions(TileFrame frame) {
        if (territoryLayerAnimating) {
            BaseTileContent without = baseTileContent(frame, false);
            BaseTileContent with = baseTileContent(frame, true);
            boolean ready = baseTiles.prepare(without, baseTileSource(frame, without), frame.target())
                  & baseTiles.prepare(with, baseTileSource(frame, with), frame.target());
            if (!ready) {
                territoryLayerAnimationStartTime = System.nanoTime();
                territoryLayerAlpha = territoryLayerAnimationStartAlpha;
            }
        }
        if (hpgNetworkLayerAnimating && (hpgNetworkLayerAnimationTargetAlpha > 0.0)) {
            HpgTileContent content = hpgTileContent(frame);
            if (!hpgTiles.prepare(content, (scale, pixelScale) -> createHpgTileRenderer(content, scale),
                  frame.target())) {
                hpgNetworkLayerAnimationStartTime = System.nanoTime();
                hpgNetworkLayerAlpha = hpgNetworkLayerAnimationStartAlpha;
            }
        }
        if (mapModeAnimating && isPreparingMapModeTransition()) {
            SystemArtTileContent art = systemArtTileContent(frame, targetMapMode);
            boolean ready = mapModeArtTiles.prepare(art, systemArtTileSource(frame, art), frame.target());
            for (boolean territory : visibleTerritoryVariants()) {
                BaseTileContent base = baseTileContent(frame, territory);
                ready &= baseTiles.prepare(base, baseTileSource(frame, base), frame.target());
            }
            if (ready) {
                mapModeTransitionCacheStage = MapModeTransitionCacheStage.READY;
                mapModeAnimationStartTime = System.nanoTime();
            }
        }
    }

    private void paintTiledBase(Graphics2D graphics, TileFrame frame) {
        for (boolean territory : visibleTerritoryVariants()) {
            double variantAlpha = (territory && (territoryLayerAlpha < 1.0)) ? territoryLayerAlpha : 1.0;
            BaseTileContent content = baseTileContent(frame, territory);
            paintTileLayer(graphics, baseTiles, content, baseTileSource(frame, content), frame, variantAlpha,
                  MAP_BACKGROUND_TOP);
        }
    }

    /**
     * Draws the faction logos every frame on top of the base tiles. Logos keep a capped on-screen size and fade with
     * the zoom, so tiles of another zoom level stretched into place during a zoom would show them at the wrong size
     * and opacity until the exact tiles arrive.
     */
    private void paintTiledFactionLogos(Graphics2D graphics, TileFrame frame, double alpha) {
        if ((alpha <= 0.0) || (frame.atlas() == null) || !optEmblems.isSelected()) {
            return;
        }
        MapTileLayer.Camera camera = frame.camera();
        List<PlacedFactionLogo> logos = placedFactionLogos(frame.atlas(), frame.dataKey().date().getYear(),
              camera.scale(), camera.pixelScale());
        if (logos.isEmpty()) {
            return;
        }
        Graphics2D deviceGraphics = createLayerGraphicsWithAlpha(graphics, alpha);
        boolean zooming = frame.requestMode() == MapTileLayer.RequestMode.VISIBLE_ONLY;
        try {
            prepareLayerBlit(deviceGraphics, camera.pixelScale());
            deviceGraphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                  RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int offsetX = (int) Math.rint(camera.offsetX());
            int offsetY = (int) Math.rint(camera.offsetY());
            for (PlacedFactionLogo logo : logos) {
                int x = logo.deviceX() + offsetX;
                int y = logo.deviceY() + offsetY;
                if ((x + logo.deviceWidth() + logo.shadowOffset() <= 0)
                      || (y + logo.deviceHeight() + logo.shadowOffset() <= 0)
                      || (x >= camera.deviceWidth()) || (y >= camera.deviceHeight())) {
                    continue;
                }
                FactionLogoImage image = factionLogoImage(logo, !zooming);
                if ((image.tinted().getWidth() == logo.deviceWidth())
                      && (image.tinted().getHeight() == logo.deviceHeight())) {
                    deviceGraphics.drawImage(image.shadow(), x + logo.shadowOffset(), y + logo.shadowOffset(), null);
                    deviceGraphics.drawImage(image.tinted(), x, y, null);
                } else {
                    deviceGraphics.drawImage(image.shadow(), x + logo.shadowOffset(), y + logo.shadowOffset(),
                          logo.deviceWidth(), logo.deviceHeight(), null);
                    deviceGraphics.drawImage(image.tinted(), x, y, logo.deviceWidth(), logo.deviceHeight(), null);
                }
            }
        } finally {
            deviceGraphics.dispose();
        }
    }

    /**
     * Returns the logo at its exact drawn size when that is cached or {@code createExact} allows it. While a zoom
     * changes logo sizes every frame, a cached reduction is scaled instead, so no image is created per frame.
     */
    private FactionLogoImage factionLogoImage(PlacedFactionLogo logo, boolean createExact) {
        ScaledFactionLogoKey exactKey = new ScaledFactionLogoKey(logo.logoKey(), logo.deviceWidth(),
              logo.deviceHeight());
        FactionLogoImage exact = scaledFactionLogoImages.get(exactKey);
        if (exact != null) {
            return exact;
        }
        return createExact
              ? getScaledFactionLogoImage(logo.logoKey(), logo.source(), logo.deviceWidth(), logo.deviceHeight())
              : factionLogoMipmap(logo);
    }

    /** Returns the smallest power-of-two reduction of the logo that is still at least its drawn size. */
    private FactionLogoImage factionLogoMipmap(PlacedFactionLogo logo) {
        FactionLogoImage source = logo.source();
        int width = source.tinted().getWidth();
        int height = source.tinted().getHeight();
        while ((width > 1) && (height > 1) && ((width + 1) / 2 >= logo.deviceWidth())
              && ((height + 1) / 2 >= logo.deviceHeight())) {
            width = (width + 1) / 2;
            height = (height + 1) / 2;
        }
        return (width == source.tinted().getWidth())
              ? source
              : getScaledFactionLogoImage(logo.logoKey(), source, width, height);
    }

    private List<PlacedFactionLogo> placedFactionLogos(TerritoryAtlas atlas, int year, double scale,
          double pixelScale) {
        FactionLogoLayoutKey key = new FactionLogoLayoutKey(year, Double.doubleToLongBits(scale),
              Double.doubleToLongBits(pixelScale),
              Math.max(1, UIUtil.scaleForGUI(FACTION_LOGO_MIN_SIZE)),
              Math.max(1, UIUtil.scaleForGUI(FACTION_LOGO_COMPACT_MIN_SIZE)),
              Math.max(1, UIUtil.scaleForGUI(FACTION_LOGO_MAX_SIZE)),
              Math.max(1, UIUtil.scaleForGUI(FACTION_LOGO_COLLISION_PADDING)),
              Math.max(1, UIUtil.scaleForGUI(2)));
        if ((atlas != factionLogoLayoutAtlas) || !key.equals(factionLogoLayoutKey)) {
            factionLogoLayout = layoutFactionLogos(atlas, key, scale, pixelScale);
            factionLogoLayoutAtlas = atlas;
            factionLogoLayoutKey = key;
        }
        return factionLogoLayout;
    }

    private void paintTiledOverlays(Graphics2D graphics, TileFrame frame) {
        AdministrativeDisplayDetail administrativeDetail = selectedAdministrativeDetail();
        if (administrativeDetail != null) {
            AdministrativeTileContent content = new AdministrativeTileContent(frame.dataKey(), administrativeDetail);
            paintTileLayer(graphics, administrativeTiles, content,
                  (scale, pixelScale) -> createAdministrativeTileRenderer(frame.atlas(), content), frame, 1.0, null);
        }
        if (hpgNetworkLayerAlpha > 0.0) {
            HpgTileContent content = hpgTileContent(frame);
            paintTileLayer(graphics, hpgTiles, content, (scale, pixelScale) -> createHpgTileRenderer(content, scale),
                  frame, hpgNetworkLayerAlpha, null);
        }
    }

    private void paintTiledSystemArt(Graphics2D graphics, TileFrame frame) {
        SystemArtTileContent stars = systemArtTileContent(frame, null);
        paintTileLayer(graphics, starTiles, stars, systemArtTileSource(frame, stars), frame, 1.0, null);
        if (mapModeAnimating) {
            paintMapModeArt(graphics, frame, previousMapMode, 1.0 - mapModeAnimationProgress);
            paintMapModeArt(graphics, frame, targetMapMode, mapModeAnimationProgress);
        } else {
            paintMapModeArt(graphics, frame, targetMapMode, 1.0);
        }
    }

    private void paintMapModeArt(Graphics2D graphics, TileFrame frame, MapMode mapMode, double alpha) {
        SystemArtTileContent content = systemArtTileContent(frame, mapMode);
        paintTileLayer(graphics, mapModeArtTiles, content, systemArtTileSource(frame, content), frame, alpha, null);
    }

    private static void paintTileLayer(Graphics2D graphics, MapTileLayer layer, Object content,
          MapTileLayer.LevelSource source, TileFrame frame, double alpha, @Nullable Color holeFill) {
        if (alpha <= 0.0) {
            return;
        }
        Graphics2D layerGraphics = alpha >= 1.0 ? graphics : createLayerGraphicsWithAlpha(graphics, alpha);
        try {
            layer.paint(layerGraphics, content, source, frame.camera(), frame.target(), frame.requestMode(), holeFill);
        } finally {
            if (layerGraphics != graphics) {
                layerGraphics.dispose();
            }
        }
    }

    private static MapTileLayer.TileRenderer createBaseTileRenderer(TerritoryAtlas atlas, BaseTileContent content,
          double scale) {
        double territoryAlpha = content.territory() ? TERRITORY_LAYER_OPACITY : 0.0;
        double gridSpacing = getGridSpacing(scale);
        return (graphics, context) -> {
            drawTileBackground(graphics, context.view(), gridSpacing);
            if (territoryAlpha > 0.0) {
                paintLayerWithAlpha(graphics, territoryAlpha,
                      layerGraphics -> drawTerritoryLayer(layerGraphics, atlas, context.view(), context.margin()));
            }
            return true;
        };
    }

    static void drawTileBackground(Graphics2D graphics, RenderViewKey view, double spacing) {
        graphics.setPaint(MAP_BACKGROUND_TOP);
        graphics.fillRect(0, 0, view.width(), view.height());
        double scale = view.scale();
        double left = (-view.width() / 2.0) / scale - view.centerX();
        double right = (view.width() / 2.0) / scale - view.centerX();
        double bottom = (-view.height() / 2.0) / scale + view.centerY();
        double top = (view.height() / 2.0) / scale + view.centerY();
        Stroke oldStroke = graphics.getStroke();
        graphics.setStroke(new BasicStroke(1.0f));
        Line2D.Double line = new Line2D.Double();
        for (long column = (long) Math.ceil(left / spacing) - 1; column <= (long) Math.floor(right / spacing) + 1;
              column++) {
            graphics.setPaint((Math.floorMod(column, 5) == 0) ? MAP_GRID_MAJOR : MAP_GRID_MINOR);
            double x = view.screenX(column * spacing);
            line.setLine(x, 0, x, view.height());
            graphics.draw(line);
        }
        for (long row = (long) Math.ceil(bottom / spacing) - 1; row <= (long) Math.floor(top / spacing) + 1; row++) {
            graphics.setPaint((Math.floorMod(row, 5) == 0) ? MAP_GRID_MAJOR : MAP_GRID_MINOR);
            double y = view.screenY(row * spacing);
            line.setLine(0, y, view.width(), y);
            graphics.draw(line);
        }
        graphics.setStroke(oldStroke);
    }

    /** Lays out faction logos for a whole zoom level in global physical pixels, resolving collisions. */
    private List<PlacedFactionLogo> layoutFactionLogos(TerritoryAtlas atlas, FactionLogoLayoutKey layoutKey,
          double scale, double pixelScale) {
        int year = layoutKey.year();
        int majorMinimumLogoSize = layoutKey.majorMinimumSize();
        int compactMinimumLogoSize = layoutKey.compactMinimumSize();
        int maximumLogoSize = Math.max(majorMinimumLogoSize, layoutKey.maximumSize());
        double projectedCellArea = TERRITORY_HEX_SPACING_X * TERRITORY_HEX_SIZE * scale * scale;
        List<FactionLogoCandidate> candidates = new ArrayList<>();
        for (TerritoryComponent component : atlas.components()) {
            int priority = getFactionLogoPriority(component.faction(), year);
            if (priority < 0) {
                continue;
            }
            double projectedArea = component.cellCount() * projectedCellArea;
            int minimumLogoSize = priority == 0 ? majorMinimumLogoSize : compactMinimumLogoSize;
            double minimumAreaFactor = switch (priority) {
                case 0 -> 4.0;
                case 1 -> 2.25;
                default -> 3.0;
            };
            double minimumExtentFactor = switch (priority) {
                case 0 -> 1.25;
                case 1 -> 0.9;
                default -> 1.0;
            };
            double projectedWidth = (component.maxMapX() - component.minMapX()) * scale;
            double projectedHeight = (component.maxMapY() - component.minMapY()) * scale;
            if ((projectedArea < minimumLogoSize * minimumLogoSize * minimumAreaFactor)
                  || (projectedWidth < minimumLogoSize * minimumExtentFactor)
                  || (projectedHeight < minimumLogoSize * minimumExtentFactor)) {
                continue;
            }
            double desiredSize = Math.sqrt(projectedArea) * (priority == 0 ? 0.5 : 0.65);
            double containmentFactor = priority == 0 ? 0.68 : 0.85;
            double containedSize = Math.min(projectedWidth * containmentFactor, projectedHeight * containmentFactor);
            int logoSize = resolveLogoSize(Math.min(Math.min(desiredSize, containedSize), maximumLogoSize),
                  minimumLogoSize, maximumLogoSize);
            if (logoSize < minimumLogoSize) {
                continue;
            }
            FactionLogoKey logoKey = new FactionLogoKey(year, component.faction().getShortName());
            FactionLogoImage sourceImage = getFactionLogoImage(component.faction(), logoKey);
            if (sourceImage == null) {
                continue;
            }
            int sourceWidth = sourceImage.tinted().getWidth();
            int sourceHeight = sourceImage.tinted().getHeight();
            int targetWidth = sourceWidth >= sourceHeight
                  ? logoSize
                  : Math.max(1, (int) Math.round(logoSize * (double) sourceWidth / sourceHeight));
            int targetHeight = sourceHeight >= sourceWidth
                  ? logoSize
                  : Math.max(1, (int) Math.round(logoSize * (double) sourceHeight / sourceWidth));
            double anchorX = component.anchorX() * scale;
            double anchorY = -component.anchorY() * scale;
            FactionLogoCandidate candidate = new FactionLogoCandidate(component, priority, projectedArea,
                  new Rectangle2D.Double(anchorX - targetWidth / 2.0, anchorY - targetHeight / 2.0,
                        targetWidth, targetHeight), sourceImage);
            candidates.add(candidate);
        }
        candidates.sort(Comparator.comparingInt(FactionLogoCandidate::priority)
              .thenComparing(Comparator.comparingDouble(FactionLogoCandidate::projectedArea).reversed())
              .thenComparing(candidate -> candidate.component().faction().getShortName())
              .thenComparingInt(candidate -> candidate.component().anchorHex().column())
              .thenComparingInt(candidate -> candidate.component().anchorHex().row()));
        int collisionPadding = layoutKey.collisionPadding();
        int shadowOffset = Math.max(1, (int) Math.round(layoutKey.shadowOffset() * pixelScale));
        List<Rectangle2D.Double> acceptedBounds = new ArrayList<>();
        List<PlacedFactionLogo> logos = new ArrayList<>();
        for (FactionLogoCandidate candidate : candidates) {
            Rectangle2D.Double bounds = candidate.bounds();
            Rectangle2D.Double paddedBounds = new Rectangle2D.Double(bounds.x - collisionPadding,
                  bounds.y - collisionPadding, bounds.width + collisionPadding * 2.0,
                  bounds.height + collisionPadding * 2.0);
            if (acceptedBounds.stream().anyMatch(accepted -> accepted.intersects(paddedBounds))) {
                continue;
            }
            acceptedBounds.add(paddedBounds);
            int deviceX = (int) Math.round(bounds.x * pixelScale);
            int deviceY = (int) Math.round(bounds.y * pixelScale);
            int deviceWidth = Math.max(1, (int) Math.round(bounds.width * pixelScale));
            int deviceHeight = Math.max(1, (int) Math.round(bounds.height * pixelScale));
            logos.add(new PlacedFactionLogo(new FactionLogoKey(year, candidate.component().faction().getShortName()),
                  candidate.image(), deviceX, deviceY, deviceWidth, deviceHeight, shadowOffset));
        }
        return List.copyOf(logos);
    }

    private static MapTileLayer.TileRenderer createAdministrativeTileRenderer(TerritoryAtlas atlas,
          AdministrativeTileContent content) {
        return (graphics, context) -> {
            drawAdministrativeBoundaryLayer(graphics, atlas, context.view(), context.margin(), content.detail());
            return true;
        };
    }

    /** HPG links at their zoom-dependent opacity; the layer's own fade is applied when tiles are composited. */
    private static MapTileLayer.TileRenderer createHpgTileRenderer(HpgTileContent content, double scale) {
        double semanticReference = Double.longBitsToDouble(content.semanticReferenceBits());
        double hpgAlpha = SemanticZoomProfile.create(scale, semanticReference).hpgNetworkAlpha();
        HpgNetworkDetail detail = effectiveHpgNetworkDetail(content.selectedHpgDetail(), scale, semanticReference);
        List<HpgTileLink> links = new ArrayList<>();
        if (hpgAlpha > 0.0) {
            for (HPGLink link : Systems.getInstance().getHPGNetwork(content.dataKey().date())) {
                if (detail.includes(link.rating())
                      && ((link.rating() == HPGRating.A) || (link.rating() == HPGRating.B))) {
                    links.add(new HpgTileLink(link.primary().getX(), link.primary().getY(),
                          link.secondary().getX(), link.secondary().getY(), link.rating() == HPGRating.A));
                }
            }
        }
        List<HpgTileLink> hpgLinks = List.copyOf(links);
        return (graphics, context) -> {
            if (hpgLinks.isEmpty()) {
                return false;
            }
            boolean[] drawn = new boolean[1];
            paintLayerWithAlpha(graphics, hpgAlpha,
                  layerGraphics -> drawn[0] = drawHpgTileLinks(layerGraphics, context, hpgLinks));
            return drawn[0];
        };
    }

    private static boolean drawHpgTileLinks(Graphics2D graphics, MapTileLayer.TileContext context,
          List<HpgTileLink> links) {
        RenderViewKey view = context.view();
        double margin = context.margin();
        Rectangle2D.Double bounds = new Rectangle2D.Double(-margin, -margin, view.width() + (2.0 * margin),
              view.height() + (2.0 * margin));
        Stroke thick = new BasicStroke(1.35f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);
        Stroke dashed = new BasicStroke(0.8f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL, 10.0f,
              new float[] { 8.0f, 8.0f }, 0.0f);
        Line2D.Double segment = new Line2D.Double();
        boolean drawn = false;
        for (HpgTileLink link : links) {
            segment.setLine(view.screenX(link.primaryX()), view.screenY(link.primaryY()),
                  view.screenX(link.secondaryX()), view.screenY(link.secondaryY()));
            if (!bounds.intersectsLine(segment)) {
                continue;
            }
            graphics.setPaint(link.classA() ? HPG_CLASS_A_LINK_COLOR : HPG_CLASS_B_LINK_COLOR);
            graphics.setStroke(link.classA() ? thick : dashed);
            graphics.draw(segment);
            drawn = true;
        }
        return drawn;
    }

    private MapTileLayer.TileRenderer createSystemArtTileRenderer(Map<String, SystemRenderData> systemRenderData,
          SystemArtTileContent content, double scale) {
        SemanticZoomProfile zoom = SemanticZoomProfile.create(scale,
              Double.longBitsToDouble(content.semanticReferenceBits()));
        double systemSize = Math.clamp(1 + 5 * Math.log(scale),
              Double.longBitsToDouble(content.minimumDotSizeBits()),
              Double.longBitsToDouble(content.maximumDotSizeBits()));
        MapMode mapMode = content.mapMode();
        boolean showEmptySystems = content.showEmptySystems();
        Map<String, Color> analyticalColors = mapMode == null
              ? Map.of()
              : getAnalyticalSystemColors(content.dataKey(), mapMode);
        SystemSpatialIndex spatialIndex = systemSpatialIndex;
        // Generous extent: a star culled from a neighbouring tile would leave a clipped aura at the tile border.
        double renderExtent = (Math.max(8.0, (systemSize * 2.4) + 3.0) * 1.5) + 4.0;
        double contactAlpha = zoom.systemContactAlpha();
        double detailAlpha = zoom.systemDetailAlpha();
        double serviceAlpha = zoom.serviceAlpha();
        return (graphics, context) -> {
            if ((mapMode == null) && (detailAlpha <= 0.0)) {
                return false;
            }
            RenderViewKey view = context.view();
            MapQueryBounds bounds = retainedSystemQueryBounds(view, context.margin(), renderExtent);
            Arc2D.Double arc = new Arc2D.Double();
            boolean drawn = false;
            for (PlanetarySystem system : spatialIndex.query(bounds.minX(), bounds.minY(), bounds.maxX(),
                  bounds.maxY(), null, null)) {
                SystemRenderData renderData = systemRenderData.get(system.getId());
                if ((renderData == null)
                      || !shouldRenderSystem(true, renderData.empty(), showEmptySystems, false)) {
                    continue;
                }
                double x = view.screenX(system.getX());
                double y = view.screenY(system.getY());
                if (mapMode == null) {
                    drawIntrinsicStar(graphics, arc, system, x, y, systemSize, detailAlpha);
                } else {
                    SystemMarkerLayout layout = SystemMarkerLayout.create(x, y, systemSize, RouteMarkerState.NONE,
                          false, false);
                    drawSystemMapModeArt(graphics, arc, renderData, layout, mapMode,
                          analyticalColors.get(system.getId()), contactAlpha, detailAlpha, serviceAlpha,
                          showEmptySystems);
                }
                drawn = true;
            }
            return drawn;
        };
    }

        private void drawRetainedSystemArt(Graphics2D graphics,
            Map<String, SystemRenderData> systemRenderData, MapMode mapMode,
            double systemSize, SemanticZoomProfile semanticZoom, int overscan,
            boolean drawIntrinsicArt, boolean drawMapModeArt) {
                    Shape renderClip = graphics.getClip();
                    double renderExtent = Math.max(8.0, (systemSize * 2.4) + 3.0);
          RenderViewKey viewKey = RenderViewKey.create(
              mapPanel.getWidth(), mapPanel.getHeight(), conf.centerX, conf.centerY, conf.scale);
          MapQueryBounds queryBounds = retainedSystemQueryBounds(viewKey, overscan, renderExtent);
          Arc2D.Double arc = new Arc2D.Double();
          for (PlanetarySystem system : systemSpatialIndex.query(
              queryBounds.minX(), queryBounds.minY(), queryBounds.maxX(), queryBounds.maxY(), null, null)) {
            SystemRenderData renderData = systemRenderData.get(system.getId());
            if (!shouldRenderSystem(true, renderData.empty(), optEmptySystems.isSelected(), false)) {
                continue;
            }
            double x = map2scrX(system.getX());
            double y = map2scrY(system.getY());
                        if ((renderClip != null) && !renderClip.intersects(
                                    x - renderExtent, y - renderExtent, renderExtent * 2.0, renderExtent * 2.0)) {
                                continue;
                        }
            SystemMarkerLayout layout = SystemMarkerLayout.create(
                x, y, systemSize, RouteMarkerState.NONE, false, false);
            if (drawIntrinsicArt && (semanticZoom.systemDetailAlpha() > 0.0)) {
                drawIntrinsicStar(graphics, arc, system, x, y, systemSize,
                    semanticZoom.systemDetailAlpha());
            }
            if (drawMapModeArt) {
              drawSystemMapModeArt(graphics, arc, system, renderData, layout, mapMode,
                  semanticZoom.systemContactAlpha(), semanticZoom.systemDetailAlpha(),
                  semanticZoom.serviceAlpha(), optEmptySystems.isSelected());
            }
          }
        }

    private void paintStaticFactionLogoLayer(Graphics2D graphics, TerritoryAtlas atlas,
          FactionLogoRenderKey renderKey, double alpha) {
        RenderViewKey viewKey = renderKey.territoryKey().viewKey();
        double pixelScale = viewKey.pixelScale();
        int deviceWidth = deviceExtent(viewKey.width(), pixelScale);
        int deviceHeight = deviceExtent(viewKey.height(), pixelScale);
        if (!canCacheRenderLayer(deviceWidth, deviceHeight)) {
            factionLogoRenderCache.clear();
            paintLayerWithAlpha(graphics, alpha,
                  layerGraphics -> drawFactionLogoLayer(layerGraphics, atlas, renderKey));
            return;
        }
        BufferedImage factionLogos = factionLogoRenderCache.getOrRender(renderKey, deviceWidth, deviceHeight,
              layerGraphics -> {
                  layerGraphics.scale(pixelScale, pixelScale);
                  drawFactionLogoLayer(layerGraphics, atlas, renderKey);
              });
        drawRenderLayer(graphics, factionLogos, pixelScale, alpha);
    }

    /** Rounds a camera center so that view translations are whole physical pixels. */
    static double snapToDevicePixel(double center, double devicePixelsPerMapUnit) {
        return snapToDevicePixel(center, devicePixelsPerMapUnit, 0.0);
    }

    /** Rounds a camera center so the view's physical-pixel offset, including half its extent, is a whole pixel. */
    static double snapToDevicePixel(double center, double devicePixelsPerMapUnit, double deviceHalfExtent) {
        if (!Double.isFinite(devicePixelsPerMapUnit) || (devicePixelsPerMapUnit <= 0.0)) {
            return center;
        }
        return (Math.rint((center * devicePixelsPerMapUnit) + deviceHalfExtent) - deviceHalfExtent)
              / devicePixelsPerMapUnit;
    }

    /** Moves the user-space origin to a whole physical pixel and returns the display pixel scale. */
    static double alignToDevicePixels(Graphics2D graphics) {
        AffineTransform transform = graphics.getTransform();
        double pixelScale = devicePixelScale(transform);
        if ((pixelScale == transform.getScaleX()) && (pixelScale == transform.getScaleY())) {
            graphics.setTransform(new AffineTransform(pixelScale, 0.0, 0.0, pixelScale,
                  roundDeviceTranslation(transform.getTranslateX()),
                  roundDeviceTranslation(transform.getTranslateY())));
        }
        return pixelScale;
    }

    /**
     * Rounds a device-space translation to a whole pixel, always rounding halves up. Swing paints small repaint
     * regions into buffers at other integer offsets, which keep the same fractional part but change the integer
     * part. {@link Math#rint} rounds halves to the even neighbour, so it could shift a partial repaint one physical
     * pixel away from the surrounding map at 150% display scaling and leave jagged seams behind animations.
     */
    static double roundDeviceTranslation(double translation) {
        return Math.floor(translation + 0.5);
    }

    static boolean canCacheRenderLayer(int width, int height) {
        return (width > 0) && (height > 0) && ((long) width * height <= MAX_CACHED_RENDER_LAYER_PIXELS);
    }

    static int renderLayerOverscan(int width, int height) {
        return renderLayerOverscan(width, height, 1.0);
    }

    /** Returns a logical overscan whose physical-resolution raster fits the pixel budget. */
    static int renderLayerOverscan(int width, int height, double pixelScale) {
        int deviceWidth = deviceExtent(width, pixelScale);
        int deviceHeight = deviceExtent(height, pixelScale);
        if (!canCacheRenderLayer(deviceWidth, deviceHeight)) {
            return 0;
        }
        int overscan = Math.min(512, Math.max(64, Math.min(width, height) / 3));
        while ((overscan > 0) && !canCacheRenderLayer(deviceWidth + (deviceOverscan(overscan, pixelScale) * 2),
              deviceHeight + (deviceOverscan(overscan, pixelScale) * 2))) {
            overscan /= 2;
        }
        return overscan;
    }

    static int retainedCartographyOverscan(int width, int height) {
        return retainedCartographyOverscan(width, height, 1.0);
    }

    static int retainedCartographyOverscan(int width, int height, double pixelScale) {
        int deviceWidth = deviceExtent(width, pixelScale);
        int deviceHeight = deviceExtent(height, pixelScale);
        if (!canCacheRenderLayer(deviceWidth, deviceHeight)) {
            return 0;
        }
        int overscan = RETAINED_CARTOGRAPHY_MAX_OVERSCAN;
        while ((overscan > 0) && !canCacheRenderLayer(deviceWidth + (deviceOverscan(overscan, pixelScale) * 2),
              deviceHeight + (deviceOverscan(overscan, pixelScale) * 2))) {
            overscan /= 2;
        }
        return overscan;
    }

    private FactionLogoRenderKey createFactionLogoRenderKey(TerritoryRenderKey territoryRenderKey) {
        return new FactionLogoRenderKey(territoryRenderKey,
              Math.max(1, UIUtil.scaleForGUI(FACTION_LOGO_MIN_SIZE)),
              Math.max(1, UIUtil.scaleForGUI(FACTION_LOGO_COMPACT_MIN_SIZE)),
              Math.max(1, UIUtil.scaleForGUI(FACTION_LOGO_MAX_SIZE)),
              Math.max(1, UIUtil.scaleForGUI(FACTION_LOGO_COLLISION_PADDING)),
              Math.max(1, UIUtil.scaleForGUI(2)));
    }

    private void drawTerritoryLayer(Graphics2D graphics, TerritoryAtlas atlas) {
        drawTerritoryLayer(graphics, atlas, 0);
    }

    private void drawTerritoryLayer(Graphics2D graphics, TerritoryAtlas atlas, int overscan) {
        RenderViewKey viewKey = RenderViewKey.create(
              mapPanel.getWidth(), mapPanel.getHeight(), conf.centerX, conf.centerY, conf.scale);
        drawTerritoryLayer(graphics, atlas, viewKey, overscan);
    }

    static void drawTerritoryLayer(Graphics2D graphics, TerritoryAtlas atlas,
          RenderViewKey viewKey, int overscan) {
        double scale = Double.longBitsToDouble(viewKey.scaleBits());
        double centerX = Double.longBitsToDouble(viewKey.centerXBits());
        double centerY = Double.longBitsToDouble(viewKey.centerYBits());
        double visibleMinX = (-overscan - (viewKey.width() / 2.0)) / scale - centerX;
        double visibleMaxX = (viewKey.width() + overscan - (viewKey.width() / 2.0)) / scale - centerX;
        double visibleMinY = ((viewKey.height() / 2.0) - viewKey.height() - overscan) / scale + centerY;
        double visibleMaxY = ((viewKey.height() / 2.0) + overscan) / scale + centerY;
        AffineTransform mapToScreen = new AffineTransform();
        mapToScreen.translate(viewKey.width() / 2.0, viewKey.height() / 2.0);
        mapToScreen.scale(scale, -scale);
        mapToScreen.translate(centerX, -centerY);
        TerritoryVisualProfile visualProfile = TerritoryVisualProfile.create(scale);
        for (TerritoryContour contour : atlas.contours()) {
            if ((contour.maxMapX() < visibleMinX) || (contour.minMapX() > visibleMaxX)
                  || (contour.maxMapY() < visibleMinY) || (contour.minMapY() > visibleMaxY)) {
                continue;
            }
            paintTerritoryContour(graphics, contour, mapToScreen, visualProfile);
        }
    }

    static void drawAdministrativeBoundaryLayer(Graphics2D graphics, TerritoryAtlas atlas,
          RenderViewKey viewKey, int overscan, AdministrativeDisplayDetail detail) {
        double scale = Double.longBitsToDouble(viewKey.scaleBits());
        double centerX = Double.longBitsToDouble(viewKey.centerXBits());
        double centerY = Double.longBitsToDouble(viewKey.centerYBits());
        double visibleMinX = (-overscan - (viewKey.width() / 2.0)) / scale - centerX;
        double visibleMaxX = (viewKey.width() + overscan - (viewKey.width() / 2.0)) / scale - centerX;
        double visibleMinY = ((viewKey.height() / 2.0) - viewKey.height() - overscan) / scale + centerY;
        double visibleMaxY = ((viewKey.height() / 2.0) + overscan) / scale + centerY;
        AffineTransform mapToScreen = new AffineTransform();
        mapToScreen.translate(viewKey.width() / 2.0, viewKey.height() / 2.0);
        mapToScreen.scale(scale, -scale);
        mapToScreen.translate(centerX, -centerY);
        for (AdministrativeBoundary boundary : atlas.administrativeBoundaries()) {
            if (!detail.includes(boundary.level()) || (boundary.maxMapX() < visibleMinX)
                  || (boundary.minMapX() > visibleMaxX) || (boundary.maxMapY() < visibleMinY)
                  || (boundary.minMapY() > visibleMaxY)) {
                continue;
            }
            paintAdministrativeBoundary(graphics, boundary, mapToScreen);
        }
    }

    private static void paintAdministrativeBoundary(Graphics2D graphics, AdministrativeBoundary boundary,
          AffineTransform mapToScreen) {
        Graphics2D boundaryGraphics = (Graphics2D) graphics.create();
        try {
            boundaryGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Shape screenShape = TransformedShapeView.of(boundary.shape(), mapToScreen);
            boolean region = boundary.level() == AdministrativeBoundaryLevel.REGION;
            float[] dash = region ? null : new float[] { 4.0f, 5.0f };
            boundaryGraphics.setPaint(ADMINISTRATIVE_BOUNDARY_DARK);
            boundaryGraphics.setStroke(new BasicStroke(region ? 3.8f : 2.6f, BasicStroke.CAP_BUTT,
                  BasicStroke.JOIN_ROUND, 10.0f, dash, 0.0f));
            boundaryGraphics.draw(screenShape);
            boundaryGraphics.setPaint(withAlpha(boundary.factions().getFirst().getColor(), region ? 215 : 165));
            boundaryGraphics.setStroke(new BasicStroke(region ? 1.8f : 1.0f, BasicStroke.CAP_BUTT,
                  BasicStroke.JOIN_ROUND, 10.0f, dash, 0.0f));
            boundaryGraphics.draw(screenShape);
            if (boundary.factions().size() > 1) {
                boundaryGraphics.setPaint(withAlpha(boundary.factions().get(1).getColor(), 240));
                boundaryGraphics.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_BUTT,
                      BasicStroke.JOIN_ROUND));
                boundaryGraphics.draw(screenShape);
            }
        } finally {
            boundaryGraphics.dispose();
        }
    }

    static void paintTerritoryContour(Graphics2D graphics, TerritoryContour contour,
          AffineTransform mapToScreen, TerritoryVisualProfile visualProfile) {
        if (contour.semantic() == TerritorySemantic.UNCLAIMED_EXTERIOR) {
            return;
        }

        Graphics2D territoryGraphics = (Graphics2D) graphics.create();
        try {
            territoryGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                  RenderingHints.VALUE_ANTIALIAS_ON);
            Shape screenShape = TransformedShapeView.of(contour.shape(), mapToScreen);
                        Shape renderClip = graphics.getClip();
                        Rectangle2D screenBounds = screenShape.getBounds2D();
                        double paintMargin = 4.0;
                        if ((renderClip != null) && !renderClip.intersects(
                                    screenBounds.getX() - paintMargin, screenBounds.getY() - paintMargin,
                                    screenBounds.getWidth() + (paintMargin * 2.0),
                                    screenBounds.getHeight() + (paintMargin * 2.0))) {
                                return;
                        }
            if (contour.semantic() == TerritorySemantic.UNCLAIMED_POCKET) {
                territoryGraphics.setPaint(TERRITORY_POCKET_FILL);
            } else if (contour.semantic() == TerritorySemantic.DISPUTED) {
                territoryGraphics.setPaint(createDisputedTerritoryPaint(
                        contour.factions(), visualProfile.secondaryDetailAlpha(),
                        visualProfile.disputedBandWidth(), mapToScreen.getTranslateX(),
                        mapToScreen.getTranslateY()));
            } else {
                territoryGraphics.setPaint(contour.paint());
            }
            territoryGraphics.fill(screenShape);

            switch (contour.semantic()) {
                case SOVEREIGN -> drawSovereignBoundary(territoryGraphics, screenShape,
                      contour.factions().getFirst().getColor());
                case DISPUTED -> drawDisputedTerritory(territoryGraphics, screenShape, contour.factions(),
                      visualProfile.secondaryDetailAlpha());
                case UNCLAIMED_POCKET -> drawUnclaimedPocketBoundary(territoryGraphics, screenShape,
                      visualProfile.secondaryDetailAlpha());
                case ENCLAVE -> drawEnclaveBoundary(territoryGraphics, screenShape,
                      contour.factions().getFirst().getColor(), visualProfile.secondaryDetailAlpha());
                case UNCLAIMED_EXTERIOR -> {
                }
            }
        } finally {
            territoryGraphics.dispose();
        }
    }

    private static void drawSovereignBoundary(Graphics2D graphics, Shape shape, Color factionColor) {
        graphics.setPaint(TERRITORY_BORDER_DARK);
        graphics.setStroke(new BasicStroke(2.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(shape);
        graphics.setPaint(withAlpha(factionColor, 170));
        graphics.setStroke(new BasicStroke(1.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(shape);
    }

    private static void drawDisputedTerritory(Graphics2D graphics, Shape shape, List<Faction> factions,
          double secondaryDetailAlpha) {
        graphics.setPaint(TERRITORY_BORDER_DARK);
          graphics.setStroke(new BasicStroke(3.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(shape);
        graphics.setPaint(TERRITORY_NEUTRAL_EDGE);
          graphics.setStroke(new BasicStroke(1.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 0,
              new float[] { 7.0f, 4.0f }, 0));
        graphics.draw(shape);
    }

        static Paint createDisputedTerritoryPaint(List<Faction> factions, double detailAlpha,
            double bandWidth) {
            return createDisputedTerritoryPaint(factions, detailAlpha, bandWidth, 0.0, 0.0);
        }

        /** The stripe pattern is anchored at the given screen position of the map origin so it stays world-fixed. */
        static Paint createDisputedTerritoryPaint(List<Faction> factions, double detailAlpha,
            double bandWidth, double anchorX, double anchorY) {
        if (factions.isEmpty()) {
            return new Color(0.0f, 0.0f, 0.0f, 0.25f);
        }

        float[] average = new float[3];
        for (Faction faction : factions) {
            float[] components = faction.getColor().getRGBColorComponents(null);
            average[0] += components[0] / factions.size();
            average[1] += components[1] / factions.size();
            average[2] += components[2] / factions.size();
        }

        int factionCount = factions.size();
        float[] fractions = new float[factionCount * 2];
        Color[] colors = new Color[factionCount * 2];
        float transitionWidth = 0.001f;
        for (int factionIndex = 0; factionIndex < factionCount; factionIndex++) {
            float start = (float) factionIndex / factionCount;
            float end = (float) (factionIndex + 1) / factionCount;
            fractions[factionIndex * 2] = factionIndex == 0 ? 0.0f : start + transitionWidth;
            fractions[factionIndex * 2 + 1] = factionIndex == factionCount - 1
                  ? 1.0f : end - transitionWidth;
            float[] faction = factions.get(factionIndex).getColor().getRGBColorComponents(null);
            Color bandColor = new Color(
                  (float) interpolate(average[0], faction[0], detailAlpha),
                  (float) interpolate(average[1], faction[1], detailAlpha),
                  (float) interpolate(average[2], faction[2], detailAlpha), 0.18f);
            colors[factionIndex * 2] = bandColor;
            colors[factionIndex * 2 + 1] = bandColor;
        }

        double period = bandWidth * factionCount;
        return new LinearGradientPaint(new Point2D.Double(anchorX, anchorY),
              new Point2D.Double(anchorX + (period * Math.cos(Math.PI / 6.0)),
                    anchorY + (period * Math.sin(Math.PI / 6.0))),
              fractions, colors, CycleMethod.REPEAT);
    }

    private static void drawUnclaimedPocketBoundary(Graphics2D graphics, Shape shape, double detailAlpha) {
        if (detailAlpha <= 0.0) {
            return;
        }
        graphics.setComposite(deriveCompositeWithAlpha(graphics.getComposite(), detailAlpha));
        graphics.setPaint(TERRITORY_NEUTRAL_EDGE);
        graphics.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0,
              new float[] { 1.0f, 5.0f }, 0));
        graphics.draw(shape);
    }

    private static void drawEnclaveBoundary(Graphics2D graphics, Shape shape, Color factionColor,
          double detailAlpha) {
        drawSovereignBoundary(graphics, shape, factionColor);
        if (detailAlpha <= 0.0) {
            return;
        }
        graphics.setComposite(deriveCompositeWithAlpha(graphics.getComposite(), detailAlpha));
        graphics.setPaint(withAlpha(factionColor, 150));
        graphics.setStroke(new BasicStroke(4.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(shape);
        graphics.setPaint(TERRITORY_BORDER_DARK);
        graphics.setStroke(new BasicStroke(2.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(shape);
        graphics.setPaint(withAlpha(factionColor, 180));
        graphics.setStroke(new BasicStroke(0.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(shape);
    }

    private void prepareStaticCartography() {
        if (campaign != null) {
            prepareStaticCartography(campaign.getLocalDate());
        }
    }

    private void prepareStaticCartography(LocalDate date) {
        TerritoryDataKey requestedKey = new TerritoryDataKey(date, cartographyDataRevision);
        if (preparedTerritoryAtlas.get(requestedKey) != null) {
            return;
        }

        TerritoryDataKey previousKey = preparedTerritoryAtlas.getKey();
        if ((previousKey != null) && (previousKey.date().getYear() != date.getYear())) {
            clearFactionLogoImages();
        }
        preparedTerritoryAtlas.prepare(requestedKey, () -> buildTerritoryAtlas(date));
        territoryRenderCache.clear();
        administrativeRenderCache.clear();
        clearRetainedCartographyRenderCache();
        retainedSystemArtRenderCache.clear();
        retainedNavigationRenderCache.clear();
        clearMapModeTransitionRenderCaches();
        factionLogoRenderCache.clear();
    }

    private @Nullable TerritoryAtlas getPreparedTerritoryAtlas(LocalDate date) {
        TerritoryDataKey requestedKey = new TerritoryDataKey(date, cartographyDataRevision);
        TerritoryAtlas atlas = preparedTerritoryAtlas.get(requestedKey);
        if (atlas == null) {
            scheduleTerritoryPreparation(requestedKey);
        }
        return atlas;
    }

    private Map<String, SystemRenderData> getPreparedSystemRenderData(LocalDate date) {
        SystemRenderDataKey key = new SystemRenderDataKey(date, cartographyDataRevision);
        return preparedSystemRenderData.prepare(key, () -> {
            Map<Faction, String> capitals = new HashMap<>();
            Faction mercenaryFaction = null;
            String mercenaryCapitalSystem = null;
            for (Faction faction : Factions.getInstance().getFactions()) {
                String capitalSystem = faction.getStartingPlanet(date);
                capitals.put(faction, capitalSystem);
                if ((mercenaryFaction == null) && MERCENARY_FACTION_CODE.equals(faction.getShortName())) {
                    mercenaryFaction = faction;
                    mercenaryCapitalSystem = capitalSystem;
                }
            }
            Map<String, SystemRenderData> renderData = new HashMap<>();
            for (PlanetarySystem system : systems) {
                renderData.put(system.getId(), SystemRenderData.create(system, date, capitals,
                      mercenaryFaction, mercenaryCapitalSystem));
            }
            return Map.copyOf(renderData);
        });
    }

    private double getMaximumSystemLabelWidth(Graphics2D graphics,
          Map<String, SystemRenderData> systemRenderData) {
        Font font = graphics.getFont();
        FontRenderContext fontRenderContext = graphics.getFontRenderContext();
        if ((systemRenderData == systemLabelWidthRenderData)
              && font.equals(systemLabelWidthFont)
              && fontRenderContext.equals(systemLabelWidthFontRenderContext)) {
            return maximumSystemLabelWidth;
        }

        FontMetrics metrics = graphics.getFontMetrics(font);
        double maximumWidth = 0.0;
        for (SystemRenderData renderData : systemRenderData.values()) {
            double width = metrics.stringWidth(renderData.printableName());
            if (renderData.stellarDetail() != null) {
                width += metrics.stringWidth(renderData.stellarDetail());
            }
            maximumWidth = Math.max(maximumWidth, width);
        }
        systemLabelWidthRenderData = systemRenderData;
        systemLabelWidthFont = font;
        systemLabelWidthFontRenderContext = fontRenderContext;
        maximumSystemLabelWidth = maximumWidth + 1.0;
        return maximumSystemLabelWidth;
    }

    private void scheduleTerritoryPreparation(TerritoryDataKey requestedKey) {
        territoryPreparationQueue.request(requestedKey);
    }

    void requestStaticCartographyPreparation() {
        if (campaign != null) {
            scheduleTerritoryPreparation(new TerritoryDataKey(campaign.getLocalDate(), cartographyDataRevision));
        }
    }

    private void prepareRequestedStaticCartography(TerritoryDataKey requestedKey) {
        if ((campaign == null) || (requestedKey.dataRevision() != cartographyDataRevision)
              || !requestedKey.date().equals(campaign.getLocalDate())) {
            return;
        }
        prepareStaticCartography(requestedKey.date());
        mapPanel.repaint();
    }

    void clearRenderLayerCaches() {
        backgroundRenderCache.clear();
        territoryRenderCache.clear();
        administrativeRenderCache.clear();
        clearRetainedCartographyRenderCache();
        retainedSystemArtRenderCache.clear();
        retainedNavigationRenderCache.clear();
        clearMapModeTransitionRenderCaches();
        factionLogoRenderCache.clear();
        baseTiles.clear();
        administrativeTiles.clear();
        hpgTiles.clear();
        starTiles.clear();
        mapModeArtTiles.clear();
    }

    private void repaintMapPanel() {
        if (mapPanel != null) {
            mapPanel.repaint();
        }
    }

    /** Releases the full-view rasters that tile layers replace, once per switch into tiled painting. */
    private void enterTiledMap() {
        if (tiledMapActive) {
            return;
        }
        tiledMapActive = true;
        territoryRenderCache.clear();
        administrativeRenderCache.clear();
        clearRetainedCartographyRenderCache();
        retainedSystemArtRenderCache.clear();
        retainedNavigationRenderCache.clear();
        factionLogoRenderCache.clear();
    }

    private void clearRetainedCartographyRenderCache() {
        retainedCartographyPreparationQueue.cancel();
        retainedCartographyRenderCache.clear();
        retainedCartographyProvisional = false;
    }

    private void clearMapModeTransitionRenderCaches() {
        mapModeTransitionBaseRenderCache.clear();
        mapModeTransitionSystemRenderCache.clear();
        previousMapModeRenderCache.clear();
        targetMapModeRenderCache.clear();
    }

    RenderCacheDiagnostics getRenderCacheDiagnostics() {
        return new RenderCacheDiagnostics(backgroundRenderCache.getRenderCount(),
              territoryRenderCache.getRenderCount() + retainedCartographyRenderCache.getRenderCount()
                  + retainedSystemArtRenderCache.getRenderCount()
                  + retainedNavigationRenderCache.getRenderCount()
                  + mapModeTransitionBaseRenderCache.getRenderCount()
                  + mapModeTransitionSystemRenderCache.getRenderCount()
                  + previousMapModeRenderCache.getRenderCount()
                  + targetMapModeRenderCache.getRenderCount(),
              factionLogoRenderCache.getRenderCount(),
              preparedTerritoryAtlas.getPreparationCount(), backgroundRenderCache.hasImage(),
              territoryRenderCache.hasImage() || retainedCartographyRenderCache.hasImage()
                  || retainedSystemArtRenderCache.hasImage() || retainedNavigationRenderCache.hasImage()
                  || mapModeTransitionBaseRenderCache.hasImage()
                  || mapModeTransitionSystemRenderCache.hasImage()
                  || previousMapModeRenderCache.hasImage() || targetMapModeRenderCache.hasImage(),
              factionLogoRenderCache.hasImage());
    }

    private TerritoryAtlas buildTerritoryAtlas(LocalDate date) {
        if (systems.isEmpty()) {
            return new TerritoryAtlas(date, 0, -1, 0, -1, Map.of(), List.of(), List.of(), List.of());
        }

        double systemMinX = systems.stream().mapToDouble(PlanetarySystem::getX).min().orElse(0.0);
        double systemMaxX = systems.stream().mapToDouble(PlanetarySystem::getX).max().orElse(0.0);
        double systemMinY = systems.stream().mapToDouble(PlanetarySystem::getY).min().orElse(0.0);
        double systemMaxY = systems.stream().mapToDouble(PlanetarySystem::getY).max().orElse(0.0);
        int minColumn = (int) Math.floor(systemMinX / TERRITORY_HEX_SPACING_X) - TERRITORY_HEX_MARGIN;
        int maxColumn = (int) Math.ceil(systemMaxX / TERRITORY_HEX_SPACING_X) + TERRITORY_HEX_MARGIN;
        int minRow = (int) Math.floor(systemMinY / TERRITORY_HEX_SIZE) - TERRITORY_HEX_MARGIN;
        int maxRow = (int) Math.ceil(systemMaxY / TERRITORY_HEX_SIZE) + TERRITORY_HEX_MARGIN;
        Faction independentFaction = Factions.getInstance().getFaction("IND");
        Map<TerritoryHex, TerritoryCell> cells = new HashMap<>();

        for (int column = minColumn; column <= maxColumn; column++) {
            for (int row = minRow; row <= maxRow; row++) {
                TerritoryHex hex = new TerritoryHex(column, row);
                double centerX = column * TERRITORY_HEX_SPACING_X;
                double centerY = row * TERRITORY_HEX_SIZE
                      + (column % 2) * TERRITORY_HEX_SIZE / 2.0;
                    TerritoryClassification classification = classifyTerritoryHex(
                        centerX, centerY, date, independentFaction);
                    AdministrativeKey administration = classifyAdministrativeKey(
                        classification.factions(), classification.evidenceSystems(), date, centerX, centerY);
                    cells.put(hex, new TerritoryCell(hex, centerX, centerY,
                        classification.factions(), administration));
            }
        }
        List<TerritoryContour> contours = buildTerritoryContours(cells);
        List<TerritoryComponent> components = buildTerritoryComponents(cells);
              List<AdministrativeBoundary> administrativeBoundaries = buildAdministrativeBoundaries(cells, contours);
              return new TerritoryAtlas(date, minColumn, maxColumn, minRow, maxRow, cells, contours, components,
                  administrativeBoundaries);
    }

    static List<TerritoryContour> buildTerritoryContours(Map<TerritoryHex, TerritoryCell> cells) {
        List<TerritoryCell> orderedCells = cells.values().stream()
              .sorted(Comparator.comparingInt((TerritoryCell cell) -> cell.hex().column())
                    .thenComparingInt(cell -> cell.hex().row()))
              .toList();
        Set<TerritoryHex> visited = new HashSet<>();
        List<TerritoryContour> contours = new ArrayList<>();

        for (TerritoryCell seed : orderedCells) {
            if (!visited.add(seed.hex())) {
                continue;
            }
            List<TerritoryCell> regionCells = new ArrayList<>();
            List<TerritoryHex> pending = new ArrayList<>();
            pending.add(seed.hex());
            for (int pendingIndex = 0; pendingIndex < pending.size(); pendingIndex++) {
                TerritoryHex hex = pending.get(pendingIndex);
                TerritoryCell cell = cells.get(hex);
                regionCells.add(cell);
                for (TerritoryHex neighborHex : getTerritoryNeighbors(hex)) {
                    TerritoryCell neighbor = cells.get(neighborHex);
                    if ((neighbor != null) && seed.factions().equals(neighbor.factions())
                          && visited.add(neighborHex)) {
                        pending.add(neighborHex);
                    }
                }
            }

            GeneralPath mergedCells = new GeneralPath();
            GeneralPath cellPath = new GeneralPath();
            for (TerritoryCell cell : regionCells) {
                setupHexPath(cellPath, cell.centerX(), cell.centerY(), TERRITORY_HEX_SIZE / 2.0);
                mergedCells.append(cellPath, false);
            }
            Area contourArea = new Area(mergedCells);
            contourArea.add(new Area(TERRITORY_CONTOUR_SOFTENING_STROKE.createStrokedShape(contourArea)));
            Rectangle2D bounds = contourArea.getBounds2D();
            TerritorySemantic semantic = classifyTerritorySemantic(seed.factions(), regionCells, cells);
            contours.add(new TerritoryContour(List.copyOf(seed.factions()), semantic, contourArea,
                  createTerritoryPaint(seed.factions()), regionCells.size(), bounds.getMinX(), bounds.getMaxX(),
                  bounds.getMinY(), bounds.getMaxY()));
        }
        return List.copyOf(contours);
    }

    private static TerritorySemantic classifyTerritorySemantic(List<Faction> factions,
          List<TerritoryCell> regionCells, Map<TerritoryHex, TerritoryCell> cells) {
        if (factions.size() > 1) {
            return TerritorySemantic.DISPUTED;
        }

        Set<TerritoryHex> regionHexes = new HashSet<>();
        for (TerritoryCell cell : regionCells) {
            regionHexes.add(cell.hex());
        }
        boolean touchesAtlasEdge = regionCells.stream()
              .flatMap(cell -> getTerritoryNeighbors(cell.hex()).stream())
              .anyMatch(neighborHex -> !cells.containsKey(neighborHex));
        if (factions.isEmpty()) {
            return touchesAtlasEdge ? TerritorySemantic.UNCLAIMED_EXTERIOR
                  : TerritorySemantic.UNCLAIMED_POCKET;
        }
        if (touchesAtlasEdge) {
            return TerritorySemantic.SOVEREIGN;
        }

        Faction owner = factions.getFirst();
        Faction surroundingOwner = null;
        for (TerritoryCell cell : regionCells) {
            for (TerritoryHex neighborHex : getTerritoryNeighbors(cell.hex())) {
                if (regionHexes.contains(neighborHex)) {
                    continue;
                }
                TerritoryCell neighbor = cells.get(neighborHex);
                if ((neighbor == null) || (neighbor.factions().size() != 1)
                      || owner.equals(neighbor.factions().getFirst())) {
                    return TerritorySemantic.SOVEREIGN;
                }
                if (surroundingOwner == null) {
                    surroundingOwner = neighbor.factions().getFirst();
                } else if (!surroundingOwner.equals(neighbor.factions().getFirst())) {
                    return TerritorySemantic.SOVEREIGN;
                }
            }
        }
        return surroundingOwner == null ? TerritorySemantic.SOVEREIGN : TerritorySemantic.ENCLAVE;
    }

    private static Paint createTerritoryPaint(List<Faction> factions) {
        if (factions.isEmpty()) {
            return new Color(0.0f, 0.0f, 0.0f, 0.18f);
        }
        if (factions.size() == 1) {
            Color factionColor = factions.getFirst().getColor();
            float[] colorComponents = factionColor.getComponents(null);
            return new Color(colorComponents[0], colorComponents[1], colorComponents[2], 0.16f);
        }

        float red = 0.0f;
        float green = 0.0f;
        float blue = 0.0f;
        for (Faction faction : factions) {
            float[] colorComponents = faction.getColor().getRGBColorComponents(null);
            red += colorComponents[0];
            green += colorComponents[1];
            blue += colorComponents[2];
        }
        float factionCount = factions.size();
        return new Color(red / factionCount, green / factionCount, blue / factionCount, 0.18f);
    }

    private TerritoryClassification classifyTerritoryHex(double centerX, double centerY, LocalDate date,
          Faction independentFaction) {
        GeneralPath path = new GeneralPath();
        setupHexPath(path, centerX, centerY, TERRITORY_HEX_SIZE / 2.0);
        List<PlanetarySystem> nearbySystems = Systems.getInstance().getNearbySystems(centerX, centerY,
              (int) Math.round(TERRITORY_HEX_SIZE * 1.3));
        Set<Faction> hexFactions = new HashSet<>();
        List<PlanetarySystem> evidenceSystems = new ArrayList<>();

        for (PlanetarySystem system : nearbySystems) {
            if (!isSystemEmpty(system, date) && path.contains(system.getX(), system.getY())) {
                evidenceSystems.add(system);
                Set<Faction> factions = new HashSet<>(system.getFactionSet(date));
                factions.remove(independentFaction);
                hexFactions.addAll(factions);
            }
        }
        if (hexFactions.isEmpty()) {
            evidenceSystems.clear();
            for (PlanetarySystem system : nearbySystems) {
                if (!isSystemEmpty(system, date)) {
                    evidenceSystems.add(system);
                    hexFactions.addAll(new HashSet<>(system.getFactionSet(date)));
                }
            }
        }
        if (hexFactions.size() > 1) {
            hexFactions.remove(independentFaction);
        }

        List<Faction> factions = hexFactions.stream()
              .sorted(Comparator.comparing(Faction::getShortName))
              .toList();
        return new TerritoryClassification(factions, evidenceSystems);
    }

    static @Nullable AdministrativeKey classifyAdministrativeKey(List<Faction> cellFactions,
          List<PlanetarySystem> evidenceSystems, LocalDate date, double centerX, double centerY) {
        if ((cellFactions.size() != 1) || evidenceSystems.isEmpty()) {
            return null;
        }
        Faction owner = cellFactions.getFirst();
        return evidenceSystems.stream()
              .filter(system -> {
                  Set<Faction> factions = system.getFactionSet(date);
                  return (factions != null) && (factions.size() == 1) && factions.contains(owner);
              })
              .filter(system -> {
                  List<String> path = system.getAdministration(date);
                  return !path.isEmpty() && path.stream()
                        .noneMatch(component -> (component == null) || component.isBlank());
              })
              .min(Comparator.comparingDouble((PlanetarySystem system) ->
                          Point2D.distanceSq(centerX, centerY, system.getX(), system.getY()))
                    .thenComparing(PlanetarySystem::getId))
              .map(system -> new AdministrativeKey(owner, system.getAdministration(date)))
              .orElse(null);
    }

    private static List<String> commonPrefix(List<String> first, List<String> second) {
        int commonLength = 0;
        int maximumLength = Math.min(first.size(), second.size());
        while ((commonLength < maximumLength) && first.get(commonLength).equals(second.get(commonLength))) {
            commonLength++;
        }
        return first.subList(0, commonLength);
    }

    static List<AdministrativeBoundary> buildAdministrativeBoundaries(
          Map<TerritoryHex, TerritoryCell> cells) {
        return buildAdministrativeBoundaries(cells, buildTerritoryContours(cells));
    }

    private static List<AdministrativeBoundary> buildAdministrativeBoundaries(
          Map<TerritoryHex, TerritoryCell> cells, List<TerritoryContour> contours) {
        Map<AdministrativeBoundaryGroup, GeneralPath> paths = new HashMap<>();
        List<TerritoryCell> orderedCells = cells.values().stream()
              .sorted(Comparator.comparingInt((TerritoryCell cell) -> cell.hex().column())
                    .thenComparingInt(cell -> cell.hex().row()))
              .toList();
        for (TerritoryCell cell : orderedCells) {
            if (cell.administration() == null) {
                continue;
            }
            for (TerritoryHex neighborHex : getTerritoryNeighbors(cell.hex())) {
                if (!isHexBefore(cell.hex(), neighborHex)) {
                    continue;
                }
                TerritoryCell neighbor = cells.get(neighborHex);
                if ((neighbor == null) || (neighbor.administration() == null)) {
                    continue;
                }
                AdministrativeKey first = cell.administration();
                AdministrativeKey second = neighbor.administration();
                if (!first.faction().equals(second.faction())) {
                    continue;
                }
                AdministrativeBoundaryLevel level;
                if (!first.region().equals(second.region())) {
                    level = AdministrativeBoundaryLevel.REGION;
                } else if (commonPrefix(first.path(), second.path()).size()
                      < Math.min(first.path().size(), second.path().size())) {
                    level = AdministrativeBoundaryLevel.DISTRICT;
                } else {
                    continue;
                }
                GeneralPath boundaryPath = paths.computeIfAbsent(
                      new AdministrativeBoundaryGroup(level, List.of(first.faction())), ignored -> new GeneralPath());
                appendSharedTerritoryEdge(boundaryPath, cell, neighbor, cells);
            }
        }

        List<AdministrativeBoundary> boundaries = new ArrayList<>();
        paths.entrySet().stream()
              .sorted(Comparator.comparing((Map.Entry<AdministrativeBoundaryGroup, GeneralPath> entry) ->
                          entry.getKey().level())
                    .thenComparing(entry -> entry.getKey().factions().getFirst().getShortName()))
              .forEach(entry -> {
                  Rectangle2D bounds = entry.getValue().getBounds2D();
                  boundaries.add(new AdministrativeBoundary(entry.getKey().level(), entry.getKey().factions(),
                        entry.getValue(),
                        bounds.getMinX(), bounds.getMaxX(), bounds.getMinY(), bounds.getMaxY()));
              });
        Map<Faction, List<TerritoryCell>> administeredCells = new HashMap<>();
        for (TerritoryCell cell : orderedCells) {
            if (cell.administration() != null) {
                administeredCells.computeIfAbsent(cell.administration().faction(), ignored -> new ArrayList<>())
                      .add(cell);
            }
        }
        for (TerritoryContour contour : contours) {
            if ((contour.semantic() != TerritorySemantic.SOVEREIGN)
                  && (contour.semantic() != TerritorySemantic.ENCLAVE)) {
                continue;
            }
            List<TerritoryCell> knownCells = administeredCells.get(contour.factions().getFirst());
            if ((knownCells != null) && knownCells.stream()
                  .anyMatch(cell -> contour.shape().contains(cell.centerX(), cell.centerY()))) {
                boundaries.add(new AdministrativeBoundary(AdministrativeBoundaryLevel.REGION, contour.factions(),
                      contour.shape(), contour.minMapX(), contour.maxMapX(), contour.minMapY(), contour.maxMapY()));
            }
        }
        return List.copyOf(boundaries);
    }

    private static void appendSharedTerritoryEdge(GeneralPath path, TerritoryCell first, TerritoryCell second,
          Map<TerritoryHex, TerritoryCell> cells) {
        double deltaX = second.centerX() - first.centerX();
        double deltaY = second.centerY() - first.centerY();
        double distance = Point2D.distance(0.0, 0.0, deltaX, deltaY);
        double halfEdge = TERRITORY_HEX_RADIUS / 2.0;
        double offsetX = -deltaY / distance * halfEdge;
        double offsetY = deltaX / distance * halfEdge;
        double midpointX = (first.centerX() + second.centerX()) / 2.0;
        double midpointY = (first.centerY() + second.centerY()) / 2.0;
        double startExtension = 0.0;
        double endExtension = 0.0;
        if (first.factions().equals(second.factions())) {
            List<TerritoryHex> secondNeighbors = getTerritoryNeighbors(second.hex());
            for (TerritoryHex neighborHex : getTerritoryNeighbors(first.hex())) {
                TerritoryCell neighbor = cells.get(neighborHex);
                if (!secondNeighbors.contains(neighborHex) || (neighbor == null)
                      || first.factions().equals(neighbor.factions())) {
                    continue;
                }
                double extension = TERRITORY_CONTOUR_SOFTENING_STROKE.getLineWidth() / Math.sqrt(3.0);
                double direction = (neighbor.centerX() - midpointX) * offsetX
                      + (neighbor.centerY() - midpointY) * offsetY;
                if (direction < 0.0) {
                    startExtension = extension;
                } else {
                    endExtension = extension;
                }
            }
        }
        path.moveTo(midpointX - offsetX * (1.0 + startExtension / halfEdge),
              midpointY - offsetY * (1.0 + startExtension / halfEdge));
        path.lineTo(midpointX + offsetX * (1.0 + endExtension / halfEdge),
              midpointY + offsetY * (1.0 + endExtension / halfEdge));
    }

    private List<TerritoryComponent> buildTerritoryComponents(Map<TerritoryHex, TerritoryCell> cells) {
        List<TerritoryCell> singleOwnerCells = cells.values().stream()
              .filter(cell -> cell.factions().size() == 1)
              .sorted(Comparator.comparingInt((TerritoryCell cell) -> cell.hex().column())
                    .thenComparingInt(cell -> cell.hex().row()))
              .toList();
        Set<TerritoryHex> visited = new HashSet<>();
        List<TerritoryComponent> components = new ArrayList<>();

        for (TerritoryCell seed : singleOwnerCells) {
            if (!visited.add(seed.hex())) {
                continue;
            }
            Faction faction = seed.factions().getFirst();
            List<TerritoryCell> componentCells = new ArrayList<>();
            List<TerritoryHex> pending = new ArrayList<>();
            pending.add(seed.hex());
            for (int pendingIndex = 0; pendingIndex < pending.size(); pendingIndex++) {
                TerritoryHex hex = pending.get(pendingIndex);
                TerritoryCell cell = cells.get(hex);
                componentCells.add(cell);
                for (TerritoryHex neighborHex : getTerritoryNeighbors(hex)) {
                    TerritoryCell neighbor = cells.get(neighborHex);
                    if ((neighbor != null) && (neighbor.factions().size() == 1)
                          && faction.equals(neighbor.factions().getFirst()) && visited.add(neighborHex)) {
                        pending.add(neighborHex);
                    }
                }
            }
            components.add(createTerritoryComponent(faction, componentCells));
        }
        return List.copyOf(components);
    }

    private TerritoryComponent createTerritoryComponent(Faction faction, List<TerritoryCell> cells) {
        Set<TerritoryHex> componentHexes = new HashSet<>();
        double centroidX = 0.0;
        double centroidY = 0.0;
        double minMapX = Double.POSITIVE_INFINITY;
        double maxMapX = Double.NEGATIVE_INFINITY;
        double minMapY = Double.POSITIVE_INFINITY;
        double maxMapY = Double.NEGATIVE_INFINITY;
        for (TerritoryCell cell : cells) {
            componentHexes.add(cell.hex());
            centroidX += cell.centerX();
            centroidY += cell.centerY();
            minMapX = Math.min(minMapX, cell.centerX() - TERRITORY_HEX_RADIUS);
            maxMapX = Math.max(maxMapX, cell.centerX() + TERRITORY_HEX_RADIUS);
            minMapY = Math.min(minMapY, cell.centerY() - TERRITORY_HEX_SIZE / 2.0);
            maxMapY = Math.max(maxMapY, cell.centerY() + TERRITORY_HEX_SIZE / 2.0);
        }
        centroidX /= cells.size();
        centroidY /= cells.size();

        Map<TerritoryHex, Integer> boundaryDistance = new HashMap<>();
        List<TerritoryHex> pending = new ArrayList<>();
        for (TerritoryCell cell : cells) {
            boolean boundary = getTerritoryNeighbors(cell.hex()).stream()
                  .anyMatch(neighbor -> !componentHexes.contains(neighbor));
            if (boundary) {
                boundaryDistance.put(cell.hex(), 0);
                pending.add(cell.hex());
            }
        }
        for (int pendingIndex = 0; pendingIndex < pending.size(); pendingIndex++) {
            TerritoryHex hex = pending.get(pendingIndex);
            int nextDistance = boundaryDistance.get(hex) + 1;
            for (TerritoryHex neighbor : getTerritoryNeighbors(hex)) {
                if (componentHexes.contains(neighbor) && !boundaryDistance.containsKey(neighbor)) {
                    boundaryDistance.put(neighbor, nextDistance);
                    pending.add(neighbor);
                }
            }
        }

        TerritoryCell anchor = null;
        int anchorDepth = -1;
        double anchorCentroidDistance = Double.POSITIVE_INFINITY;
        for (TerritoryCell cell : cells) {
            int depth = boundaryDistance.getOrDefault(cell.hex(), 0);
            double centroidDistance = Point2D.distanceSq(cell.centerX(), cell.centerY(), centroidX, centroidY);
            if ((depth > anchorDepth)
                  || ((depth == anchorDepth) && (centroidDistance < anchorCentroidDistance))
                  || ((depth == anchorDepth) && (centroidDistance == anchorCentroidDistance)
                        && isHexBefore(cell.hex(), anchor.hex()))) {
                anchor = cell;
                anchorDepth = depth;
                anchorCentroidDistance = centroidDistance;
            }
        }
        return new TerritoryComponent(faction, anchor.hex(), anchor.centerX(), anchor.centerY(), cells.size(),
              anchorDepth, minMapX, maxMapX, minMapY, maxMapY);
    }

    private static boolean isHexBefore(TerritoryHex first, TerritoryHex second) {
        return (first.column() < second.column())
              || ((first.column() == second.column()) && (first.row() < second.row()));
    }

    private static List<TerritoryHex> getTerritoryNeighbors(TerritoryHex hex) {
        int column = hex.column();
        int row = hex.row();
        int leftColumn = column - 1;
        int rightColumn = column + 1;
        double currentOffset = (column % 2) / 2.0;
        double leftOffset = (leftColumn % 2) / 2.0;
        double rightOffset = (rightColumn % 2) / 2.0;
        int leftLowerRow = row + (int) Math.round(currentOffset - leftOffset - 0.5);
        int leftUpperRow = row + (int) Math.round(currentOffset - leftOffset + 0.5);
        int rightLowerRow = row + (int) Math.round(currentOffset - rightOffset - 0.5);
        int rightUpperRow = row + (int) Math.round(currentOffset - rightOffset + 0.5);
        return List.of(new TerritoryHex(leftColumn, leftLowerRow), new TerritoryHex(leftColumn, leftUpperRow),
              new TerritoryHex(column, row - 1), new TerritoryHex(column, row + 1),
              new TerritoryHex(rightColumn, rightLowerRow), new TerritoryHex(rightColumn, rightUpperRow));
    }

    private double getFactionMapModeAlpha() {
        if (!mapModeAnimating) {
            return targetMapMode == MapMode.FACTION ? 1.0 : 0.0;
        }
        double previousAlpha = previousMapMode == MapMode.FACTION ? 1.0 - mapModeAnimationProgress : 0.0;
        double targetAlpha = targetMapMode == MapMode.FACTION ? mapModeAnimationProgress : 0.0;
        return previousAlpha + targetAlpha;
    }

    private void drawFactionLogoLayer(Graphics2D graphics, TerritoryAtlas atlas,
          FactionLogoRenderKey renderKey) {
          drawFactionLogoLayer(graphics, atlas, renderKey, true);
        }

        private void drawFactionLogoLayer(Graphics2D graphics, TerritoryAtlas atlas,
            FactionLogoRenderKey renderKey, boolean cullToViewport) {
        if (!optEmblems.isSelected()) {
            return;
        }
        int majorMinimumLogoSize = renderKey.majorMinimumSize();
        int compactMinimumLogoSize = renderKey.compactMinimumSize();
        int maximumLogoSize = Math.max(majorMinimumLogoSize, renderKey.maximumSize());
        int collisionPadding = renderKey.collisionPadding();
        double projectedCellArea = TERRITORY_HEX_SPACING_X * TERRITORY_HEX_SIZE
              * conf.scale * conf.scale;
        List<FactionLogoCandidate> candidates = new ArrayList<>();

        for (TerritoryComponent component : atlas.components()) {
            int priority = getFactionLogoPriority(component.faction(), renderKey.territoryKey().date().getYear());
            if (priority < 0) {
                continue;
            }
            double anchorX = map2scrX(component.anchorX());
            double anchorY = map2scrY(component.anchorY());

            double projectedArea = component.cellCount() * projectedCellArea;
            int minimumLogoSize = priority == 0 ? majorMinimumLogoSize : compactMinimumLogoSize;
            double minimumAreaFactor = switch (priority) {
                case 0 -> 4.0;
                case 1 -> 2.25;
                default -> 3.0;
            };
            double minimumExtentFactor = switch (priority) {
                case 0 -> 1.25;
                case 1 -> 0.9;
                default -> 1.0;
            };
            double minimumProjectedArea = minimumLogoSize * minimumLogoSize * minimumAreaFactor;
            double projectedWidth = (component.maxMapX() - component.minMapX()) * conf.scale;
            double projectedHeight = (component.maxMapY() - component.minMapY()) * conf.scale;
            if ((projectedArea < minimumProjectedArea) || (projectedWidth < minimumLogoSize * minimumExtentFactor)
                || (projectedHeight < minimumLogoSize * minimumExtentFactor)) {
                continue;
            }

            double desiredSize = Math.sqrt(projectedArea) * (priority == 0 ? 0.5 : 0.65);
            double containmentFactor = priority == 0 ? 0.68 : 0.85;
            double containedSize = Math.min(projectedWidth * containmentFactor,
                projectedHeight * containmentFactor);
            int logoSize = resolveLogoSize(Math.min(Math.min(desiredSize, containedSize), maximumLogoSize),
                  minimumLogoSize, maximumLogoSize);
            if (logoSize < minimumLogoSize) {
                continue;
            }

            FactionLogoKey logoKey = new FactionLogoKey(renderKey.territoryKey().date().getYear(),
                component.faction().getShortName());
            FactionLogoImage sourceImage = getFactionLogoImage(component.faction(), logoKey);
            if (sourceImage == null) {
                continue;
            }
            int sourceWidth = sourceImage.tinted().getWidth();
            int sourceHeight = sourceImage.tinted().getHeight();
            int targetWidth = sourceWidth >= sourceHeight
                  ? logoSize
                  : Math.max(1, (int) Math.round(logoSize * (double) sourceWidth / sourceHeight));
            int targetHeight = sourceHeight >= sourceWidth
                  ? logoSize
                  : Math.max(1, (int) Math.round(logoSize * (double) sourceHeight / sourceWidth));
            FactionLogoImage scaledImage = getScaledFactionLogoImage(logoKey, sourceImage, targetWidth, targetHeight);
            Rectangle2D.Double bounds = new Rectangle2D.Double(anchorX - targetWidth / 2.0,
                  anchorY - targetHeight / 2.0, targetWidth, targetHeight);
            if (cullToViewport && !isFactionLogoVisible(
                bounds, renderKey.shadowOffset(), mapPanel.getWidth(), mapPanel.getHeight())) {
                continue;
            }
            candidates.add(new FactionLogoCandidate(component, priority, projectedArea, bounds, scaledImage));
        }

        candidates.sort(Comparator.comparingInt(FactionLogoCandidate::priority)
              .thenComparing(Comparator.comparingDouble(FactionLogoCandidate::projectedArea).reversed())
              .thenComparing(candidate -> candidate.component().faction().getShortName())
              .thenComparingInt(candidate -> candidate.component().anchorHex().column())
              .thenComparingInt(candidate -> candidate.component().anchorHex().row()));
        List<Rectangle2D.Double> acceptedBounds = new ArrayList<>();
        int shadowOffset = renderKey.shadowOffset();
        Shape renderClip = graphics.getClip();
        for (FactionLogoCandidate candidate : candidates) {
            Rectangle2D.Double paddedBounds = new Rectangle2D.Double(
                  candidate.bounds().x - collisionPadding, candidate.bounds().y - collisionPadding,
                  candidate.bounds().width + collisionPadding * 2.0,
                  candidate.bounds().height + collisionPadding * 2.0);
            if (acceptedBounds.stream().anyMatch(accepted -> accepted.intersects(paddedBounds))) {
                continue;
            }
            acceptedBounds.add(paddedBounds);
                        if ((renderClip != null) && !renderClip.intersects(
                                    candidate.bounds().x, candidate.bounds().y,
                                    candidate.bounds().width + shadowOffset,
                                    candidate.bounds().height + shadowOffset)) {
                                continue;
                        }
            int imageX = (int) Math.round(candidate.bounds().x);
            int imageY = (int) Math.round(candidate.bounds().y);
            graphics.drawImage(candidate.image().shadow(), imageX + shadowOffset, imageY + shadowOffset, null);
            graphics.drawImage(candidate.image().tinted(), imageX, imageY, null);
        }
    }

    static boolean isFactionLogoVisible(Rectangle2D bounds, int shadowOffset,
          int viewportWidth, int viewportHeight) {
        return (bounds.getMaxX() + shadowOffset > 0.0)
              && (bounds.getMinX() < viewportWidth)
              && (bounds.getMaxY() + shadowOffset > 0.0)
              && (bounds.getMinY() < viewportHeight);
    }

    private static int getFactionLogoPriority(Faction faction) {
        if (faction.isIndependent() || faction.is(FactionTag.ABANDONED)) {
            return -1;
        }
        if (faction.isMajorOrSuperPower() || faction.isClan()) {
            return 0;
        }
        if (faction.isMinorPower() || faction.isPeriphery() || faction.isDeepPeriphery()) {
            return 1;
        }
        return faction.isPirate() ? 2 : -1;
    }

    static int getFactionLogoPriority(Faction faction, int gameYear) {
        int priority = getFactionLogoPriority(faction);
        if ((priority >= 0) || faction.isIndependent() || faction.is(FactionTag.ABANDONED)) {
            return priority;
        }
        return FactionMapLogo.hasIcon(gameYear, faction.getShortName()) ? 1 : -1;
    }

    static int resolveLogoSize(double size, int minimumSize, int maximumSize) {
        if (size < minimumSize) {
            return 0;
        }
        return Math.clamp((int) Math.round(size), minimumSize, maximumSize);
    }

    private @Nullable FactionLogoImage getFactionLogoImage(Faction faction, FactionLogoKey logoKey) {
        FactionLogoImage cachedImage = factionLogoImages.get(logoKey);
        if ((cachedImage != null) || missingFactionLogoImages.contains(logoKey)) {
            return cachedImage;
        }

        BufferedImage source = FactionMapLogo.load(logoKey.gameYear(), logoKey.factionCode());
        if (source == null) {
            missingFactionLogoImages.add(logoKey);
            return null;
        }

        int sourceWidth = source.getWidth();
        int sourceHeight = source.getHeight();
        Color factionColor = faction.getColor();
        int tintedRed = (factionColor.getRed() + 510) / 3;
        int tintedGreen = (factionColor.getGreen() + 510) / 3;
        int tintedBlue = (factionColor.getBlue() + 510) / 3;
        BufferedImage tinted = new BufferedImage(sourceWidth, sourceHeight, BufferedImage.TYPE_INT_ARGB);
        BufferedImage shadow = new BufferedImage(sourceWidth, sourceHeight, BufferedImage.TYPE_INT_ARGB);
        for (int imageY = 0; imageY < sourceHeight; imageY++) {
            for (int imageX = 0; imageX < sourceWidth; imageX++) {
                int alpha = source.getRGB(imageX, imageY) >>> 24;
                if (alpha == 0) {
                    continue;
                }
                tinted.setRGB(imageX, imageY,
                      (alpha << 24) | (tintedRed << 16) | (tintedGreen << 8) | tintedBlue);
                int shadowAlpha = (int) Math.round(alpha * 0.72);
                shadow.setRGB(imageX, imageY, shadowAlpha << 24);
            }
        }
        FactionLogoImage image = new FactionLogoImage(tinted, shadow);
        factionLogoImages.put(logoKey, image);
        return image;
    }

    private FactionLogoImage getScaledFactionLogoImage(FactionLogoKey logoKey, FactionLogoImage sourceImage,
          int width, int height) {
        ScaledFactionLogoKey scaledKey = new ScaledFactionLogoKey(logoKey, width, height);
        return scaledFactionLogoImages.computeIfAbsent(scaledKey, ignored -> new FactionLogoImage(
              scaleFactionLogoImage(sourceImage.tinted(), width, height),
              scaleFactionLogoImage(sourceImage.shadow(), width, height)));
    }

    private static BufferedImage scaleFactionLogoImage(BufferedImage source, int width, int height) {
        BufferedImage scaled = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return scaled;
    }

    private void clearFactionLogoImages() {
        factionLogoImages.clear();
        scaledFactionLogoImages.clear();
        missingFactionLogoImages.clear();
        factionLogoRenderCache.clear();
        factionLogoLayoutAtlas = null;
        factionLogoLayoutKey = null;
        factionLogoLayout = List.of();
    }

    static HpgNetworkDetail effectiveHpgNetworkDetail(HpgNetworkDetail selectedDetail, double scale,
          double semanticReference) {
        HpgNetworkDetail requestedDetail = ObjectUtility.nonNull(selectedDetail, HpgNetworkDetail.CLASS_A_B);
        double boundedReference = Math.clamp(semanticReference, 2.4, 3.6);
        double detailStart = Math.clamp(boundedReference * 0.8, 2.4, 3.0);
        double fullDetail = Math.clamp(boundedReference * 1.05, 2.8, 3.4);
        HpgNetworkDetail zoomLimit = scale < detailStart ? HpgNetworkDetail.CLASS_A
              : scale < fullDetail ? HpgNetworkDetail.CLASS_A_B : HpgNetworkDetail.ALL_STATIONS;
        return requestedDetail.ordinal() <= zoomLimit.ordinal() ? requestedDetail : zoomLimit;
    }

        private void drawHpgNetworkLayer(Graphics2D graphics, Stroke thick, Stroke dashed,
            HpgNetworkDetail detail) {
          drawHpgNetworkLayer(graphics, thick, dashed, detail, true);
        }

        private void drawHpgNetworkLayer(Graphics2D graphics, Stroke thick, Stroke dashed,
            HpgNetworkDetail detail, boolean cullToViewport) {
        Shape damageClip = graphics.getClip();
        if ((damageClip == null) && cullToViewport) {
            damageClip = new Rectangle(0, 0, mapPanel.getWidth(), mapPanel.getHeight());
        }
        Rectangle2D clipBounds = damageClip == null ? null : damageClip.getBounds2D();
        double strokeWidth = Math.max(thick instanceof BasicStroke solid ? solid.getLineWidth() : 4.0,
              dashed instanceof BasicStroke broken ? broken.getLineWidth() : 4.0);
        double margin = strokeWidth + 2.0;
        if (clipBounds != null) {
            clipBounds = new Rectangle2D.Double(clipBounds.getX() - margin, clipBounds.getY() - margin,
                  clipBounds.getWidth() + 2.0 * margin, clipBounds.getHeight() + 2.0 * margin);
        }
        Collection<HPGLink> hpgNetwork = Systems.getInstance().getHPGNetwork(now);
        Line2D.Double segment = new Line2D.Double();
        for (HPGLink link : hpgNetwork) {
            if (!detail.includes(link.rating())) {
                continue;
            }
            PlanetarySystem primary = link.primary();
            PlanetarySystem secondary = link.secondary();
            segment.setLine(map2scrX(primary.getX()), map2scrY(primary.getY()),
                  map2scrX(secondary.getX()), map2scrY(secondary.getY()));
            if (isHpgLinkVisible(segment, clipBounds) && hpgLinkIntersectsDamage(segment, damageClip, margin)) {
                if (link.rating() == HPGRating.A) {
                    graphics.setPaint(HPG_CLASS_A_LINK_COLOR);
                    graphics.setStroke(thick);
                    graphics.draw(segment);
                }
                if (link.rating() == HPGRating.B) {
                    graphics.setPaint(HPG_CLASS_B_LINK_COLOR);
                    graphics.setStroke(dashed);
                    graphics.draw(segment);
                }
            }
        }
    }

    static boolean isHpgLinkVisible(Line2D segment, @Nullable Rectangle2D clipBounds) {
        return (clipBounds == null) || clipBounds.intersectsLine(segment);
    }

    static boolean hpgLinkIntersectsDamage(Line2D segment, @Nullable Shape damageClip, double margin) {
        return (damageClip == null) || damageClip.intersects(
              Math.min(segment.getX1(), segment.getX2()) - margin,
              Math.min(segment.getY1(), segment.getY2()) - margin,
              Math.abs(segment.getX2() - segment.getX1()) + 2.0 * margin,
              Math.abs(segment.getY2() - segment.getY1()) + 2.0 * margin);
    }

    private static void drawHpgStationMarker(Graphics2D graphics, SystemMarkerLayout layout,
          HPGRating rating) {
                double radius = hpgStationMarkerRadius(layout.size(), rating);
        Point2D.Double anchor = layout.hpgStationAnchor(radius);
          drawHpgStationBadge(graphics, anchor, radius, rating);
        }

        private static void drawHpgStationBadge(Graphics2D graphics, Point2D.Double anchor, double radius,
            HPGRating rating) {
        Shape badge = createRegularPolygon(anchor.x, anchor.y, radius, 6, 0.0);
        Paint oldPaint = graphics.getPaint();
        Stroke oldStroke = graphics.getStroke();
        Font oldFont = graphics.getFont();
        try {
            graphics.setPaint(withAlpha(Color.BLACK, 220));
            graphics.setStroke(new BasicStroke(4.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(badge);
            graphics.setPaint(hpgStationColor(rating));
            graphics.fill(badge);
            graphics.setPaint(withAlpha(Color.WHITE, 135));
            graphics.setStroke(new BasicStroke(1.0f));
            graphics.draw(badge);
            String ratingText = rating.name();
            HpgBadgeText badgeText = hpgBadgeText(oldFont, graphics.getFontRenderContext(), radius, rating);
            graphics.setFont(badgeText.font());
            graphics.setPaint(Color.BLACK);
            graphics.drawString(ratingText, (float) (anchor.x - badgeText.centerX()),
                (float) (anchor.y - badgeText.centerY()));
        } finally {
            graphics.setFont(oldFont);
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    private record HpgBadgeTextKey(Font baseFont, FontRenderContext context, float size, HPGRating rating) {
    }

    record HpgBadgeText(Font font, double centerX, double centerY) {
    }

    static synchronized HpgBadgeText hpgBadgeText(Font baseFont, FontRenderContext context,
          double radius, HPGRating rating) {
        float size = (float) Math.max(8.0, radius * 1.15);
        HpgBadgeTextKey key = new HpgBadgeTextKey(baseFont, context, size, rating);
        HpgBadgeText cached = HPG_BADGE_TEXT_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        Font font = baseFont.deriveFont(Font.BOLD, size);
        Rectangle2D bounds = font.createGlyphVector(context, rating.name()).getVisualBounds();
        HpgBadgeText text = new HpgBadgeText(font, bounds.getCenterX(), bounds.getCenterY());
        if (HPG_BADGE_TEXT_CACHE.size() >= 64) {
            HPG_BADGE_TEXT_CACHE.remove(HPG_BADGE_TEXT_CACHE.keySet().iterator().next());
        }
        HPG_BADGE_TEXT_CACHE.put(key, text);
        return text;
    }

    static double hpgStationMarkerAlpha(HPGRating rating, double navigationAlpha, double closeDetailAlpha) {
        return rating == HPGRating.A ? navigationAlpha : closeDetailAlpha;
    }

    static double hpgStationMarkerRadius(double systemSize, HPGRating rating) {
        double radius = Math.clamp(systemSize * 0.62, 6.0, 8.5);
        return rating == HPGRating.A ? radius : radius * 0.85;
    }

    static Color hpgStationColor(HPGRating rating) {
        return switch (rating) {
            case A -> HPG_CLASS_A_COLOR;
            case B -> HPG_CLASS_B_COLOR;
            case C -> HPG_CLASS_C_COLOR;
            case D -> HPG_CLASS_D_COLOR;
            case X -> MAP_POPUP_DISABLED_TEXT;
        };
    }

        private PlanetarySystem findHoveredSystem(double systemSize,
            Map<String, SystemRenderData> systemRenderData) {
        if ((lastMousePos == null) || (mouseMod == MouseEvent.BUTTON1)) {
            return null;
        }

        PlanetarySystem nearestSystem = null;
        double nearestDistance = Math.max(10.0, systemSize * 2.5);
          double mapX = scr2mapX(lastMousePos.x);
          double mapY = scr2mapY(lastMousePos.y);
          double mapRadius = nearestDistance / Math.max(conf.scale, 0.0001);
          for (PlanetarySystem system : systemSpatialIndex.query(mapX - mapRadius, mapY - mapRadius,
              mapX + mapRadius, mapY + mapRadius, null, null)) {
            if (!isSystemVisible(system, !optEmptySystems.isSelected(), systemRenderData.get(system.getId()))) {
                continue;
            }
            double distance = Point2D.distance(lastMousePos.x, lastMousePos.y,
                  map2scrX(system.getX()), map2scrY(system.getY()));
            if (distance <= nearestDistance) {
                nearestSystem = system;
                nearestDistance = distance;
            }
        }
        return nearestSystem;
    }

    private PlanetarySystem findSystemAt(Point point) {
        double systemSize = getSystemMarkerSize();
                Map<String, SystemRenderData> systemRenderData =
                            getPreparedSystemRenderData(campaign.getLocalDate());
        PlanetarySystem nearestSystem = null;
        double nearestDistance = Math.max(10.0, systemSize * 2.5);
                  double mapX = scr2mapX(point.x);
                  double mapY = scr2mapY(point.y);
                  double mapRadius = nearestDistance / Math.max(conf.scale, 0.0001);
                  for (PlanetarySystem system : systemSpatialIndex.query(mapX - mapRadius, mapY - mapRadius,
                      mapX + mapRadius, mapY + mapRadius, null, null)) {
                        if (!isSystemVisible(system, !optEmptySystems.isSelected(), systemRenderData.get(system.getId()))) {
                continue;
            }
            double distance = Point2D.distance(point.x, point.y,
                  map2scrX(system.getX()), map2scrY(system.getY()));
            if (distance <= nearestDistance) {
                nearestSystem = system;
                nearestDistance = distance;
            }
        }
        return nearestSystem;
    }

    private double getSystemMarkerSize() {
        return Math.clamp(1 + 5 * Math.log(conf.scale), conf.minDotSize, conf.maxDotSize);
    }

    private JMenuItem createRoutePlanningMenuItem(String resourceKey, boolean enabled, Runnable action) {
        JMenuItem item = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, resourceKey + ".text"));
        item.setToolTipText(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, resourceKey + ".toolTipText"));
        item.getAccessibleContext().setAccessibleName(item.getText());
        item.getAccessibleContext().setAccessibleDescription(item.getToolTipText());
        item.setEnabled(enabled);
        item.addActionListener(event -> action.run());
        return item;
    }

    static void styleNavigationPopup(JPopupMenu popup) {
        popup.setOpaque(true);
        popup.setBackground(MAP_POPUP_BACKGROUND);
        popup.setForeground(MAP_POPUP_TEXT);
        popup.setBorder(BorderFactory.createCompoundBorder(
              BorderFactory.createLineBorder(MAP_POPUP_BORDER),
              BorderFactory.createEmptyBorder(UIUtil.scaleForGUI(4), 0, UIUtil.scaleForGUI(4), 0)));
        for (Component component : popup.getComponents()) {
            if (component instanceof JMenu menu) {
                styleNavigationMenuItem(menu, new NavigationMenuUI());
                styleNavigationPopup(menu.getPopupMenu());
            } else if (component instanceof JMenuItem item) {
                styleNavigationMenuItem(item, new NavigationMenuItemUI());
            } else if (component instanceof JSeparator separator) {
                separator.setBackground(MAP_POPUP_BACKGROUND);
                separator.setForeground(MAP_POPUP_BORDER);
            }
        }
    }

    private static void styleNavigationMenuItem(JMenuItem item, BasicMenuItemUI menuItemUI) {
        item.setUI(menuItemUI);
        item.setOpaque(true);
        item.setBackground(MAP_POPUP_BACKGROUND);
        item.setForeground(MAP_POPUP_TEXT);
        item.setBorder(BorderFactory.createEmptyBorder(UIUtil.scaleForGUI(6), UIUtil.scaleForGUI(12),
              UIUtil.scaleForGUI(6), UIUtil.scaleForGUI(12)));
    }

    private static class NavigationMenuItemUI extends BasicMenuItemUI {
        @Override
        protected void installDefaults() {
            super.installDefaults();
            selectionBackground = MAP_POPUP_SELECTION_BACKGROUND;
            selectionForeground = MAP_POPUP_SELECTION_TEXT;
            disabledForeground = MAP_POPUP_DISABLED_TEXT;
        }
    }

    private static final class NavigationMenuUI extends BasicMenuUI {
        @Override
        protected void installDefaults() {
            super.installDefaults();
            selectionBackground = MAP_POPUP_SELECTION_BACKGROUND;
            selectionForeground = MAP_POPUP_SELECTION_TEXT;
            disabledForeground = MAP_POPUP_DISABLED_TEXT;
        }
    }

    /**
     * Star auras share one unit-radius paint per spectral color, because the JDK caches a gradient's color lookup
     * tables on the paint instance and rebuilding them for every star dominated tile allocation. The cache is
     * per thread, since that lookup cache is not safe to fill from several tile renderers at once.
     */
    private static final ThreadLocal<Map<Color, RadialGradientPaint>> STAR_AURA_PAINTS =
          ThreadLocal.withInitial(HashMap::new);

    private static RadialGradientPaint starAuraPaint(Color spectralColor) {
        return STAR_AURA_PAINTS.get().computeIfAbsent(spectralColor,
              color -> new RadialGradientPaint(new Point2D.Double(), 1.0f,
                    new float[] { 0.0f, 0.16f, 0.38f, 0.68f, 1.0f },
                    new Color[] {
                        withAlpha(brighten(color), 245),
                        withAlpha(color, 225),
                        withAlpha(color, 130),
                        withAlpha(color, 42),
                        withAlpha(color, 0)
                    }, CycleMethod.NO_CYCLE));
    }

    private static void drawIntrinsicStar(Graphics2D graphics, Arc2D.Double arc, PlanetarySystem system,
          double x, double y, double size, double alpha) {
        if (alpha <= 0.0) {
            return;
        }
        Paint oldPaint = graphics.getPaint();
        Composite oldComposite = graphics.getComposite();
        try {
            graphics.setComposite(deriveCompositeWithAlpha(oldComposite, alpha));
            Color spectralColor = getSpectralColor(system.getStar());
            double luminosityScale = getLuminosityClassVisualScale(system.getStar());
            double auraRadius = Math.max(2.0, size * 1.65) * luminosityScale;
            AffineTransform oldTransform = graphics.getTransform();
            graphics.translate(x, y);
            graphics.scale(auraRadius, auraRadius);
            graphics.setPaint(starAuraPaint(spectralColor));
            arc.setArcByCenter(0.0, 0.0, 1.0, 0, 360, Arc2D.OPEN);
            graphics.fill(arc);
            graphics.setTransform(oldTransform);

            double coreRadius = Math.max(0.65, size * 0.3) * luminosityScale;
            arc.setArcByCenter(x, y, coreRadius, 0, 360, Arc2D.OPEN);
            graphics.setPaint(withAlpha(brighten(spectralColor), 250));
            graphics.fill(arc);
        } finally {
            graphics.setComposite(oldComposite);
            graphics.setPaint(oldPaint);
        }
    }

    private static void drawNavigationContact(Graphics2D graphics, Arc2D.Double arc,
          double x, double y, double size) {
        Color contactColor = new Color(165, 184, 190);
        arc.setArcByCenter(x, y, Math.max(1.5, size * 0.9), 0, 360, Arc2D.OPEN);
        graphics.setPaint(withAlpha(contactColor, 55));
        graphics.fill(arc);
        arc.setArcByCenter(x, y, Math.max(0.8, size * 0.46), 0, 360, Arc2D.OPEN);
        graphics.setPaint(contactColor);
        graphics.fill(arc);
        arc.setArcByCenter(x, y, Math.max(0.35, size * 0.16), 0, 360, Arc2D.OPEN);
        graphics.setPaint(brighten(contactColor));
        graphics.fill(arc);
    }

    private static void drawStrategicContactCore(Graphics2D graphics, Arc2D.Double arc,
          SystemMarkerLayout layout, Color contactColor) {
        double contactRadius = Math.max(1.8, Math.min(3.2, layout.size() * 0.62));
        arc.setArcByCenter(layout.centerX(), layout.centerY(), contactRadius, 0, 360, Arc2D.OPEN);
        graphics.setPaint(contactColor);
        graphics.fill(arc);
    }

    static void drawStrategicContactCore(Graphics2D graphics, Arc2D.Double arc,
          SystemMarkerLayout layout, List<Color> contactColors) {
        if (contactColors.isEmpty()) {
            return;
        }
        Paint oldPaint = graphics.getPaint();
        try {
            double contactRadius = Math.max(1.8, Math.min(3.2, layout.size() * 0.62));
            double segmentExtent = 360.0 / contactColors.size();
            for (int colorIndex = 0; colorIndex < contactColors.size(); colorIndex++) {
                arc.setArcByCenter(layout.centerX(), layout.centerY(), contactRadius,
                      90.0 - ((colorIndex + 1) * segmentExtent), segmentExtent, Arc2D.PIE);
                graphics.setPaint(contactColors.get(colorIndex));
                graphics.fill(arc);
            }
        } finally {
            graphics.setPaint(oldPaint);
        }
    }

    /**
     * Everything the outlaw marker depends on. Regard values are compared by content, because faction standings
     * change in place.
     */
    private record OutlawCacheInputs(Faction campaignFaction, FactionStandings factionStandings, LocalDate today,
          MapPresentationData presentationData, Map<String, SystemRenderData> systemRenderData,
          FactionHints factionHints) {
        /** Compares by identity, except the date: the other inputs are replaced, not mutated, when they change. */
        boolean sameAs(@Nullable OutlawCacheInputs other) {
            return (other != null) && (campaignFaction == other.campaignFaction)
                  && (factionStandings == other.factionStandings) && today.equals(other.today)
                  && (presentationData == other.presentationData) && (systemRenderData == other.systemRenderData)
                  && (factionHints == other.factionHints);
        }
    }

    /** Clears the cached outlaw markers when any of their inputs has changed since they were computed. */
    private void validateOutlawCache(OutlawCacheInputs inputs) {
        FactionStandings standings = inputs.factionStandings();
        if (inputs.sameAs(outlawCacheInputs)
              && outlawCacheRegard.equals(standings.getAllFactionStandings())
              && outlawCacheClimateRegard.equals(standings.getAllClimateRegard())) {
            return;
        }
        outlawCacheInputs = inputs;
        outlawCacheRegard = new HashMap<>(standings.getAllFactionStandings());
        outlawCacheClimateRegard = new HashMap<>(standings.getAllClimateRegard());
        outlawedSystems.clear();
    }

    private void refreshMapPresentationData() {
        List<AbstractContract> activeContracts = campaign.getActiveContracts();
          // Accepted contracts that haven't started yet still grant system access, matching route planning
          mapPresentationData = createMapPresentationData(activeContracts, campaign.getActiveContracts(true),
              campaign.getActiveScenarios(), campaign::getContract, playerBaseCountsBySystem());
        }

        static MapPresentationData createMapPresentationData(List<AbstractContract> activeContracts,
            List<Scenario> activeScenarios, Function<java.util.UUID, AbstractContract> missionLookup,
            Map<String, Integer> playerBaseCounts) {
        return createMapPresentationData(activeContracts, activeContracts, activeScenarios, missionLookup,
              playerBaseCounts);
    }

    /**
     * @param activeContracts the started contracts used for operation markers
     * @param accessContracts the contracts whose employers and targets grant system access, including accepted
     *                        contracts that haven't started yet
     *
     * @author Illiani
     * @since 0.51.01
     */
    static MapPresentationData createMapPresentationData(List<AbstractContract> activeContracts,
          List<AbstractContract> accessContracts, List<Scenario> activeScenarios,
          Function<java.util.UUID, AbstractContract> missionLookup, Map<String, Integer> playerBaseCounts) {
        Set<Faction> contractEmployers = new HashSet<>();
        Set<Faction> contractTargets = new HashSet<>();
        for (AbstractContract contract : accessContracts) {
            contractEmployers.add(contract.getEmployerFaction());
            contractTargets.add(contract.getEnemyFaction());
        }
          return new MapPresentationData(
              buildStrategicMarkers(activeContracts, activeScenarios, missionLookup),
              playerBaseCounts, contractEmployers, contractTargets);
    }

        static Map<String, StrategicMarker> buildStrategicMarkers(List<AbstractContract> activeMissions,
            List<Scenario> activeScenarios, Function<java.util.UUID, AbstractContract> missionLookup) {
        Map<String, StrategicMarker> strategicMarkers = new HashMap<>();
          for (AbstractContract mission : activeMissions) {
            PlanetarySystem system = mission.getTargetSystem();
            if ((system == null) || (system.getId() == null)) {
                continue;
            }
            strategicMarkers.compute(system.getId(), (systemId, marker) -> marker == null
                  ? new StrategicMarker(1, 0)
                  : new StrategicMarker(marker.activeMissionCount() + 1, marker.activeScenarioCount()));
        }

        for (Scenario scenario : activeScenarios) {
            AbstractContract mission = missionLookup.apply(scenario.getMissionId());
            if (mission == null) {
                continue;
            }
            PlanetarySystem system = mission.getTargetSystem();
            if ((system == null) || (system.getId() == null)) {
                continue;
            }
            strategicMarkers.compute(system.getId(), (systemId, marker) -> marker == null
                  ? new StrategicMarker(0, 1)
                  : new StrategicMarker(marker.activeMissionCount(), marker.activeScenarioCount() + 1));
        }
        return Map.copyOf(strategicMarkers);
    }

    static double visibleOperationAlpha(double layerAlpha, SemanticZoomProfile semanticZoom,
          StrategicMarker marker) {
        if (marker == null) {
            return 0.0;
        }
        double semanticAlpha = marker.hasActiveScenario()
              ? semanticZoom.urgentOperationAlpha()
              : semanticZoom.missionOperationAlpha();
        return layerAlpha * semanticAlpha;
    }

    static void drawOperationMarker(Graphics2D graphics, SystemMarkerLayout layout,
          StrategicMarker marker) {
          drawOperationMarker(graphics, layout, marker, 1.0);
        }

        private static void drawOperationMarker(Graphics2D graphics, SystemMarkerLayout layout,
            StrategicMarker marker, double expansion) {
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        Font oldFont = graphics.getFont();
        try {
            boolean urgent = marker.hasActiveScenario();
            double hierarchyScale = urgent ? 1.2 : 1.0;
            double size = layout.size();
            double flagHeight = Math.max(6.0, size * 0.9) * hierarchyScale;
            double flagWidth = Math.max(8.0, size * 1.15) * hierarchyScale;
            Point2D.Double anchor = layout.operationAnchor(operationMarkerRadius(size, hierarchyScale), expansion);
            double mastX = anchor.x - (flagWidth / 2.0);
            double mastTopY = anchor.y - (flagHeight / 2.0);
            double mastBottomY = anchor.y + (flagHeight * 0.85);

            GeneralPath pennant = new GeneralPath();
            pennant.moveTo(mastX, mastTopY);
            pennant.lineTo(mastX + flagWidth, mastTopY + (flagHeight * 0.5));
            pennant.lineTo(mastX, mastTopY + flagHeight);
            pennant.closePath();
            Line2D.Double mast = new Line2D.Double(mastX, mastTopY, mastX, mastBottomY);

            if (urgent) {
                graphics.setPaint(URGENT_OPERATION_COLOR);
                graphics.fill(pennant);
            }
            graphics.setPaint(withAlpha(Color.BLACK, urgent ? 235 : 190));
            graphics.setStroke(new BasicStroke(urgent ? 4.6f : 3.8f,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(mast);
            graphics.draw(pennant);
            graphics.setPaint(urgent ? URGENT_OPERATION_COLOR : withAlpha(OPERATION_MARKER_COLOR, 210));
            graphics.setStroke(new BasicStroke(urgent ? 2.5f : 1.8f,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(mast);
            graphics.draw(pennant);

            if (marker.activeMissionCount() > 1) {
                String countText = Integer.toString(marker.activeMissionCount());
                Font countFont = oldFont.deriveFont(Font.BOLD,
                      Math.max(9.0f, Math.min(11.0f, oldFont.getSize2D())));
                graphics.setFont(countFont);
                double badgeHeight = Math.max(10.0, graphics.getFontMetrics().getAscent() + 2.0);
                double badgeWidth = Math.max(badgeHeight,
                    graphics.getFontMetrics().stringWidth(countText) + 6.0);
                double badgeX = mastX - badgeWidth - Math.max(4.0, size * 0.35);
                double badgeY = anchor.y - (badgeHeight / 2.0);
                java.awt.geom.RoundRectangle2D.Double badge = new java.awt.geom.RoundRectangle2D.Double(
                    badgeX, badgeY, badgeWidth, badgeHeight, badgeHeight, badgeHeight);
                graphics.setPaint(withAlpha(Color.BLACK, 225));
                graphics.setStroke(new BasicStroke(3.0f));
                graphics.draw(badge);
                graphics.setPaint(urgent ? URGENT_OPERATION_COLOR : OPERATION_MARKER_COLOR);
                graphics.fill(badge);
                graphics.setPaint(Color.BLACK);
                Point2D.Double baseline = centeredGlyphBaseline(graphics, countText,
                    badgeX + (badgeWidth / 2.0), badgeY + (badgeHeight / 2.0));
                graphics.drawString(countText, (float) baseline.x, (float) baseline.y);
            }
        } finally {
            graphics.setFont(oldFont);
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    private static double operationMarkerRadius(double systemSize, double hierarchyScale) {
        double halfWidth = Math.max(8.0, systemSize * 1.15) * hierarchyScale / 2.0;
        double lowerMastExtent = Math.max(6.0, systemSize * 0.9) * hierarchyScale * 0.85;
        return Math.hypot(halfWidth, lowerMastExtent);
    }

    private static void drawStrategicOperationMarker(Graphics2D graphics, SystemMarkerLayout layout) {
        double radius = Math.max(4.2, layout.size() * 0.72);
        Shape diamond = createRegularPolygon(layout.centerX(), layout.centerY(), radius, 4, 0.0);
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        try {
            graphics.setPaint(withAlpha(Color.BLACK, 225));
            graphics.setStroke(new BasicStroke(4.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(diamond);
            graphics.setPaint(URGENT_OPERATION_COLOR);
            graphics.fill(diamond);
            graphics.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.setPaint(withAlpha(Color.WHITE, 120));
            graphics.draw(diamond);
        } finally {
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    record StrategicMarker(int activeMissionCount, int activeScenarioCount) {
        boolean hasActiveScenario() {
            return activeScenarioCount > 0;
        }
    }

        private void drawCapitalHierarchyOverlay(Graphics2D graphics, PlanetarySystem system,
                    SystemMarkerLayout layout, SystemRenderData renderData, CapitalDisplayDetail displayDetail,
                    double detailAlpha, double capitalAlpha, double detailedOverlayAlpha) {
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        Composite oldComposite = graphics.getComposite();
        try {
            List<Faction> capitalFactions = renderData.capitalFactions();
            CapitalType capitalType = capitalFactions.isEmpty()
                  ? renderData.capitalType()
                  : CapitalType.NATIONAL;
            double visibleAlpha = capitalVisibilityAlpha(
                  capitalType, displayDetail, capitalAlpha, detailedOverlayAlpha);
            if (visibleAlpha > 0.0) {
                Composite capitalComposite = deriveCompositeWithAlpha(oldComposite, visibleAlpha);
                graphics.setComposite(capitalComposite);
                if (!capitalFactions.isEmpty()) {
                    for (int capitalIndex = 0; capitalIndex < capitalFactions.size(); capitalIndex++) {
                        Faction capitalFaction = capitalFactions.get(capitalIndex);
                        drawDatedCapitalMarker(graphics,
                              layout.capitalAnchor(capitalIndex, capitalFactions.size(), detailAlpha), layout.size(),
                              capitalFaction, system.getId(), system.getId());
                    }
                } else if (!capitalType.isNone()) {
                    Color markerColor = renderData.factionColors().isEmpty()
                          ? MAP_LEGEND_MUTED_TEXT
                          : renderData.factionColors().get(0);
                    drawCapitalHierarchyMarker(graphics, layout.capitalAnchor(0, 1, detailAlpha),
                          layout.size(), capitalType, markerColor);
                }
            }

        } finally {
            graphics.setComposite(oldComposite);
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    static double capitalVisibilityAlpha(CapitalType capitalType, CapitalDisplayDetail displayDetail,
          double capitalAlpha, double detailedOverlayAlpha) {
        if (!displayDetail.includes(capitalType)) {
            return 0.0;
        }
        return capitalType == CapitalType.DISTRICT
              ? capitalAlpha * detailedOverlayAlpha
              : capitalAlpha;
    }

    static void drawFactionOwnershipRing(Graphics2D graphics, Arc2D.Double arc,
          SystemMarkerLayout layout, List<Color> factionColors) {
        drawFactionOwnershipRing(graphics, arc, layout, factionColors, 1.0);
    }

    private static void drawFactionOwnershipRing(Graphics2D graphics, Arc2D.Double arc,
          SystemMarkerLayout layout, List<Color> factionColors, double alpha) {
        if (factionColors.isEmpty() || (alpha <= 0.0)) {
            return;
        }
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        Composite oldComposite = graphics.getComposite();
        try {
            double sharpenedAlpha = Math.min(1.0, alpha * 1.75);
            graphics.setComposite(deriveCompositeWithAlpha(oldComposite, sharpenedAlpha));
            arc.setArcByCenter(layout.centerX(), layout.centerY(), layout.ownershipRadius(),
                  0.0, 360.0, Arc2D.OPEN);
            graphics.setPaint(withAlpha(Color.BLACK, 210));
            graphics.setStroke(new BasicStroke(4.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            graphics.draw(arc);
            graphics.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            double segmentExtent = 360.0 / factionColors.size();
            for (int colorIndex = 0; colorIndex < factionColors.size(); colorIndex++) {
                graphics.setPaint(factionColors.get(colorIndex));
                arc.setArcByCenter(layout.centerX(), layout.centerY(), layout.ownershipRadius(),
                      90.0 - ((colorIndex + 1) * segmentExtent), segmentExtent, Arc2D.OPEN);
                graphics.draw(arc);
            }
        } finally {
            graphics.setComposite(oldComposite);
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    static List<Faction> resolveDatedCapitalFactions(@Nullable Set<Faction> owners,
          Map<Faction, String> capitals, String systemId) {
        Faction mercenaryFaction = null;
        String mercenaryCapitalSystem = null;
        for (Map.Entry<Faction, String> entry : capitals.entrySet()) {
            if (MERCENARY_FACTION_CODE.equals(entry.getKey().getShortName())) {
                mercenaryFaction = entry.getKey();
                mercenaryCapitalSystem = entry.getValue();
                break;
            }
        }
        return resolveDatedCapitalFactions(owners, capitals, systemId,
              mercenaryFaction, mercenaryCapitalSystem);
    }

    private static List<Faction> resolveDatedCapitalFactions(@Nullable Set<Faction> owners,
          Map<Faction, String> capitals, String systemId, @Nullable Faction mercenaryFaction,
          @Nullable String mercenaryCapitalSystem) {
        List<Faction> capitalFactions = new ArrayList<>();
        if (owners != null) {
            for (Faction owner : owners) {
                if (systemId.equals(capitals.get(owner))) {
                    capitalFactions.add(owner);
                }
            }
        }

          if ((mercenaryFaction != null) && systemId.equals(mercenaryCapitalSystem)
              && !capitalFactions.contains(mercenaryFaction)) {
            capitalFactions.add(mercenaryFaction);
        }
        capitalFactions.sort(Comparator.comparing(Faction::getShortName));
        return List.copyOf(capitalFactions);
    }

    static void drawFactionCapitalMarker(Graphics2D graphics, Point2D.Double anchor, double size,
          Faction faction) {
        drawNationalCapitalMarker(graphics, anchor, size, faction.getColor());
    }

    static void drawDatedCapitalMarker(Graphics2D graphics, Point2D.Double anchor, double size,
          Faction faction, String systemId, @Nullable String datedCapitalSystemId) {
        drawFactionCapitalMarker(graphics, anchor, size, faction);
    }

        static void drawCapitalHierarchyMarker(Graphics2D graphics, Point2D.Double anchor, double size,
                    CapitalType capitalType, Color color) {
                switch (capitalType) {
            case NATIONAL -> drawNationalCapitalMarker(graphics, anchor, size, color);
            case REGION -> drawAdministrativeCapitalMarker(graphics, anchor, size, color, true);
            case DISTRICT -> drawAdministrativeCapitalMarker(graphics, anchor, size, color, false);
            case NONE -> {
            }
        }
        }

        private static void drawAdministrativeCapitalMarker(Graphics2D graphics, Point2D.Double anchor,
                    double size, Color color, boolean regional) {
                double radius = regional ? nationalCapitalHalfWidth(size) : Math.max(3.0, size * 0.42);
                Shape marker = regional
                            ? createRadialStar(anchor, radius, radius * 0.32, 4)
                            : new Ellipse2D.Double(anchor.x - radius, anchor.y - radius, radius * 2.0, radius * 2.0);
                graphics.setPaint(withAlpha(Color.BLACK, 205));
                graphics.setStroke(new BasicStroke(regional ? nationalCapitalOutlineWidth(size) : 3.2f,
              BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                graphics.draw(marker);
                graphics.setPaint(color);
                graphics.fill(marker);
                graphics.setPaint(withAlpha(Color.WHITE, regional ? 115 : 90));
                graphics.setStroke(new BasicStroke(1.0f,
              BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                graphics.draw(marker);
        }

        private static GeneralPath createRadialStar(Point2D.Double anchor, double outerRadius,
                    double innerRadius, int rayCount) {
                GeneralPath star = new GeneralPath();
                for (int pointIndex = 0; pointIndex < rayCount * 2; pointIndex++) {
                        double radius = (pointIndex % 2 == 0) ? outerRadius : innerRadius;
                        double angle = -Math.PI / 2.0 + (pointIndex * Math.PI / rayCount);
                        double x = anchor.x + (Math.cos(angle) * radius);
                        double y = anchor.y + (Math.sin(angle) * radius);
                        if (pointIndex == 0) {
                                star.moveTo(x, y);
                        } else {
                                star.lineTo(x, y);
            }
                }
                star.closePath();
                return star;
        }

    static Rectangle2D.Double capitalBandMarkerBounds(Point2D.Double anchor, double markerSize) {
        return nationalCapitalMarkerBounds(anchor, markerSize);
    }

    static Rectangle2D.Double nationalCapitalMarkerBounds(Point2D.Double anchor, double markerSize) {
        double strokePadding = nationalCapitalOutlineWidth(markerSize) / 2.0;
        double halfWidth = nationalCapitalHalfWidth(markerSize) + strokePadding;
        double halfHeight = nationalCapitalHalfHeight(markerSize) + strokePadding;
        return new Rectangle2D.Double(anchor.x - halfWidth, anchor.y - halfHeight,
              halfWidth * 2.0, halfHeight * 2.0);
    }

    private static double nationalCapitalHalfWidth(double markerSize) {
        return Math.max(4.5, markerSize * 0.62);
    }

    private static double nationalCapitalHalfHeight(double markerSize) {
        return Math.max(4.5, markerSize * 0.62);
    }

    private static float nationalCapitalOutlineWidth(double markerSize) {
        return (float) Math.clamp(markerSize * 0.28, 2.2, 3.2);
    }

    static void drawNationalCapitalMarker(Graphics2D graphics, Point2D.Double anchor, double size,
          Color factionColor) {
        double outerRadius = nationalCapitalHalfWidth(size);
        Shape star = createFallbackStar(anchor, outerRadius);

        graphics.setPaint(withAlpha(Color.BLACK, 220));
        graphics.setStroke(new BasicStroke(nationalCapitalOutlineWidth(size), BasicStroke.CAP_ROUND,
              BasicStroke.JOIN_ROUND));
        graphics.draw(star);
        graphics.setPaint(factionColor);
        graphics.fill(star);
        graphics.setPaint(withAlpha(Color.WHITE, 85));
        graphics.setStroke(new BasicStroke(0.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(star);
    }

    private static GeneralPath createFallbackStar(Point2D.Double anchor, double outerRadius) {
        double innerRadius = outerRadius * 0.47;
        GeneralPath star = new GeneralPath();
        for (int pointIndex = 0; pointIndex < 10; pointIndex++) {
            double radius = (pointIndex % 2 == 0) ? outerRadius : innerRadius;
            double angle = Math.toRadians(-90.0 + (pointIndex * 36.0));
            double pointX = anchor.x + (Math.cos(angle) * radius);
            double pointY = anchor.y + (Math.sin(angle) * radius);
            if (pointIndex == 0) {
                star.moveTo(pointX, pointY);
            } else {
                star.lineTo(pointX, pointY);
            }
        }
        star.closePath();
        return star;
    }

    static void drawRestrictedSystemMarker(Graphics2D graphics, SystemMarkerLayout layout) {
        drawRestrictedSystemMarker(graphics, layout, 1.0);
    }

    private static void drawRestrictedSystemMarker(Graphics2D graphics, SystemMarkerLayout layout,
          double expansion) {
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        try {
            double radius = restrictedMarkerRadius(layout, expansion);
            double inset = radius * 0.72;
            float backgroundStroke = (float) interpolate(3.0, 5.0, expansion);
            float foregroundStroke = (float) interpolate(1.7, 2.7, expansion);
            Arc2D.Double ring = new Arc2D.Double();
            ring.setArcByCenter(layout.centerX(), layout.centerY(), radius, 0, 360, Arc2D.OPEN);
            graphics.setPaint(withAlpha(Color.BLACK, 220));
            graphics.setStroke(new BasicStroke(backgroundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(ring);
            graphics.draw(new Line2D.Double(layout.centerX() - inset, layout.centerY() + inset,
                  layout.centerX() + inset, layout.centerY() - inset));
            graphics.setPaint(NAVIGATION_BLOCKED_COLOR);
            graphics.setStroke(new BasicStroke(foregroundStroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(ring);
            graphics.draw(new Line2D.Double(layout.centerX() - inset, layout.centerY() + inset,
                  layout.centerX() + inset, layout.centerY() - inset));
        } finally {
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    static double restrictedMarkerRadius(SystemMarkerLayout layout, double expansion) {
        double strategicRadius = Math.max(3.8, Math.min(5.2, layout.size() * 0.75));
        return interpolate(strategicRadius, layout.overrideRadius(), Math.clamp(expansion, 0.0, 1.0));
    }

    static void drawGmEditedSystemMarker(Graphics2D graphics, SystemMarkerLayout layout) {
        drawGmEditedSystemMarker(graphics, layout, 1.0);
    }

    private static void drawGmEditedSystemMarker(Graphics2D graphics, SystemMarkerLayout layout,
          double expansion) {
        drawGmEditedSystemMarker(graphics, layout.gmEditedAnchor(expansion), layout.size());
    }

    private static void drawGmEditedSystemMarker(Graphics2D graphics, Point2D.Double anchor,
          double systemSize) {
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        try {
            Shape pencil = createCenteredMaterialSymbol(graphics, MATERIAL_EDIT_SYMBOL, anchor,
                  gmEditedMarkerSize(systemSize));
            if (pencil == null) {
                return;
            }
            graphics.setPaint(withAlpha(Color.BLACK, 225));
            graphics.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(pencil);
            graphics.setPaint(PLANNED_ROUTE_COLOR);
            graphics.fill(pencil);
            graphics.setPaint(withAlpha(Color.WHITE, 85));
            graphics.setStroke(new BasicStroke(0.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.draw(pencil);
        } finally {
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    private static double gmEditedMarkerSize(double systemSize) {
        return Math.max(16.0, systemSize * 1.1);
    }

    private static @Nullable Shape createCenteredMaterialSymbol(Graphics2D graphics, int codePoint,
          Point2D.Double anchor, double targetSize) {
        Font symbolFont = FontHandler.symbolFont().deriveFont((float) (targetSize * 1.5));
        if (!symbolFont.canDisplay(codePoint)) {
            return null;
        }
        GlyphVector glyph = symbolFont.createGlyphVector(graphics.getFontRenderContext(),
              Character.toString(codePoint));
        Rectangle2D bounds = glyph.getVisualBounds();
        if (bounds.isEmpty()) {
            return null;
        }
        double scale = targetSize / Math.max(bounds.getWidth(), bounds.getHeight());
        AffineTransform transform = new AffineTransform();
        transform.translate(anchor.x, anchor.y);
        transform.scale(scale, scale);
        transform.translate(-bounds.getCenterX(), -bounds.getCenterY());
        return transform.createTransformedShape(glyph.getOutline());
    }

    private void drawMapModeOverlay(Graphics2D graphics, Arc2D.Double arc, PlanetarySystem system,
          SystemRenderData renderData, SystemMarkerLayout layout, boolean showSystemArt,
                    boolean showRouteContact, MapMode mapMode, double strategicContactAlpha,
                    double systemDetailAlpha, double serviceAlpha, boolean drawSystemArt) {
        if (drawSystemArt && showSystemArt && !showRouteContact) {
            drawSystemMapModeArt(graphics, arc, system, renderData, layout, mapMode,
                  strategicContactAlpha, systemDetailAlpha, serviceAlpha,
                  optEmptySystems.isSelected());
        }
    }

    private void drawSystemMapModeArt(Graphics2D graphics, Arc2D.Double arc, PlanetarySystem system,
          SystemRenderData renderData, SystemMarkerLayout layout, MapMode mapMode,
          double strategicContactAlpha, double systemDetailAlpha, double serviceAlpha,
          boolean showEmptySystems) {
        drawSystemMapModeArt(graphics, arc, renderData, layout, mapMode,
              mapMode == MapMode.FACTION ? null : getSystemColor(system, mapMode), strategicContactAlpha,
              systemDetailAlpha, serviceAlpha, showEmptySystems);
    }

    /** Draws contact and map-mode rings from precomputed data; safe to call from tile workers. */
    private static void drawSystemMapModeArt(Graphics2D graphics, Arc2D.Double arc, SystemRenderData renderData,
          SystemMarkerLayout layout, MapMode mapMode, @Nullable Color analyticalColor,
          double strategicContactAlpha, double systemDetailAlpha, double serviceAlpha,
          boolean showEmptySystems) {
        if (strategicContactAlpha > 0.0) {
            Composite oldComposite = graphics.getComposite();
            graphics.setComposite(deriveCompositeWithAlpha(oldComposite, strategicContactAlpha));
            if ((mapMode == MapMode.FACTION) && !renderData.empty()) {
                drawStrategicContactCore(graphics, arc, layout, renderData.factionColors());
            } else {
                drawStrategicContactCore(graphics, arc, layout, renderData.empty()
                      ? new Color(105, 120, 128)
                      : ObjectUtility.nonNull(analyticalColor, Color.BLACK));
            }
            graphics.setComposite(oldComposite);
        }
        if (mapMode == MapMode.FACTION) {
            if (!renderData.empty()) {
                drawFactionOwnershipRing(graphics, arc, layout, renderData.factionColors(),
                      systemDetailAlpha);
            } else if (showEmptySystems) {
                drawAnalyticalOverlay(graphics, arc, layout, Color.DARK_GRAY, systemDetailAlpha);
            }
        } else {
            double analyticalAlpha = isServiceMapMode(mapMode) ? serviceAlpha : systemDetailAlpha;
            drawAnalyticalOverlay(graphics, arc, layout, ObjectUtility.nonNull(analyticalColor, Color.BLACK),
                  analyticalAlpha);
        }
    }

    static boolean isServiceMapMode(MapMode mapMode) {
        return switch (mapMode) {
            case RECHARGE_STATIONS, ACADEMIES, HIRING_HALLS, DISEASE_OUTBREAKS -> true;
            default -> false;
        };
    }

    static void drawAnalyticalOverlay(Graphics2D graphics, Arc2D.Double arc,
          SystemMarkerLayout layout, Color color, double alpha) {
        if (alpha <= 0.0) {
            return;
        }
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        Composite oldComposite = graphics.getComposite();
        try {
            graphics.setComposite(deriveCompositeWithAlpha(oldComposite, alpha));
            graphics.setPaint(color);
            graphics.setStroke(new BasicStroke(2.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            arc.setArcByCenter(layout.centerX(), layout.centerY(), layout.ownershipRadius(),
                  0, 360, Arc2D.OPEN);
            graphics.draw(arc);
        } finally {
            graphics.setComposite(oldComposite);
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

        private static void drawRouteWaypoint(Graphics2D graphics, Arc2D.Double arc, SystemMarkerLayout layout,
                    Color color) {
        Stroke oldStroke = graphics.getStroke();
                graphics.setStroke(new BasicStroke(layout.routeState() == RouteMarkerState.ACTIVE ? 2.5f : 1.8f));
        graphics.setPaint(color);
                arc.setArcByCenter(layout.centerX(), layout.centerY(), layout.navigationRadius(), 0, 360, Arc2D.OPEN);
        graphics.draw(arc);
        graphics.setStroke(oldStroke);
    }

    private void drawReachability(Graphics2D graphics, double systemSize, double alpha,
          Map<String, SystemRenderData> systemRenderData) {
        if ((cachedReachability == null) || (alpha <= 0.0)) {
            return;
        }

        paintLayerWithAlpha(graphics, alpha, markerGraphics -> {
            for (NavigationRouteAnalysis.ReachabilityEntry entry : cachedReachability.reachableSystems()) {
                if (shouldRenderOptionalSystemOverlay(entry.system(), systemRenderData)) {
                    drawReachabilityEntry(markerGraphics, entry, false, systemSize);
                }
            }
            for (NavigationRouteAnalysis.ReachabilityEntry entry : cachedReachability.blockedFrontier()) {
                if (shouldRenderOptionalSystemOverlay(entry.system(), systemRenderData)) {
                    drawReachabilityEntry(markerGraphics, entry, true, systemSize);
                }
            }
        });
    }

    private boolean shouldRenderOptionalSystemOverlay(PlanetarySystem system,
          Map<String, SystemRenderData> systemRenderData) {
        SystemRenderData renderData = systemRenderData.get(system.getId());
        return shouldRenderOptionalSystemOverlay(renderData != null && renderData.empty(),
              optEmptySystems.isSelected(), isSameSystem(system, selectedSystem),
              isSameSystem(system, campaign.getCurrentSystem()));
    }

    static boolean shouldRenderOptionalSystemOverlay(boolean systemEmpty, boolean showEmptySystems,
          boolean selectedSystem, boolean currentSystem) {
        return !systemEmpty || showEmptySystems || selectedSystem || currentSystem;
    }

    private void drawReachabilityEntry(Graphics2D graphics, NavigationRouteAnalysis.ReachabilityEntry entry,
          boolean blockedFrontier, double systemSize) {
        PlanetarySystem system = entry.system();
          SystemMarkerLayout layout = SystemMarkerLayout.create(map2scrX(system.getX()), map2scrY(system.getY()),
              systemSize, RouteMarkerState.NONE, false, false);
        ReachabilityMarkerStyle style = reachabilityMarkerStyle(entry.minimumHops(),
              entry.arrivalAssessment().severity(), blockedFrontier);
        Color color = markerColor(style.tone());
          BasicStroke markerStroke = reachabilityMarkerStroke(style.tone());
          double markerRadius = Math.max(6.0, navigationMarkerPathRadius(style.shape(),
              layout.navigationClearanceRadius(), markerStroke.getLineWidth()));
          Shape marker = createNavigationMarkerShape(style.shape(), layout.centerX(), layout.centerY(), markerRadius);
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        Font oldFont = graphics.getFont();
        try {
            graphics.setPaint(withAlpha(color, blockedFrontier ? 225 : 185));
            graphics.setStroke(markerStroke);
            graphics.draw(marker);
            if (!blockedFrontier && (style.tone() != NavigationMarkerTone.CAUTION)) {
                String shell = Integer.toString(entry.minimumHops());
                Font shellFont = oldFont.deriveFont(Font.BOLD,
                      Math.max(8.0f, Math.min(10.0f, oldFont.getSize2D() * 0.8f)));
                graphics.setFont(shellFont);
                graphics.setPaint(color);
                    graphics.drawString(shell, (float) (layout.centerX() + markerRadius + 2.0),
                        (float) (layout.centerY() - markerRadius + graphics.getFontMetrics().getAscent()));
            }
        } finally {
            graphics.setFont(oldFont);
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    private void drawReachabilityAnnotation(Graphics2D graphics, double systemSize, double alpha) {
        if ((cachedReachability == null) || (alpha <= 0.0)) {
            return;
        }
        PlanetarySystem anchor = cachedReachability.anchor();
          String annotation = MHQInternationalization.getFormattedTextAt(RESOURCE_BUNDLE, "map.reachability.anchor.format",
              anchor.getPrintableName(campaign.getLocalDate()), cachedReachability.maximumHops());
        Font oldFont = graphics.getFont();
        Paint oldPaint = graphics.getPaint();
        Font annotationFont = oldFont.deriveFont(Font.BOLD,
              Math.max(8.0f, Math.min(10.0f, oldFont.getSize2D() * 0.78f)));
        graphics.setFont(annotationFont);
        float x = (float) (map2scrX(anchor.getX()) + Math.max(9.0, systemSize * 1.8));
        float y = (float) (map2scrY(anchor.getY()) - Math.max(8.0, systemSize * 1.4));
          paintLayerWithAlpha(graphics, alpha,
              annotationGraphics -> drawNavigationText(annotationGraphics, annotation, x, y, PLANNED_ROUTE_COLOR));
        graphics.setFont(oldFont);
        graphics.setPaint(oldPaint);
    }

    private void drawRouteConstraints(Graphics2D graphics, List<PlanetarySystem> routeSystems,
            PathAssessment assessment, double systemSize, int visibleSystemCount, RouteMarkerState routeState,
            double markerAlpha) {
        List<RouteConstraintMarker> markers = routeConstraintMarkers(routeSystems, assessment);
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        try {
            for (RouteConstraintMarker marker : markers) {
                if ((marker.legIndex() + 2) > visibleSystemCount) {
                    continue;
                }
                PlanetarySystem origin = routeSystems.get(marker.legIndex());
                PlanetarySystem destination = marker.destination();
                if (marker.brokenSegment()) {
                    graphics.setPaint(NAVIGATION_BLOCKED_COLOR);
                    graphics.setStroke(new BasicStroke(3.0f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL,
                          0, new float[] { 5, 5 }, 0));
                    graphics.draw(new Line2D.Double(map2scrX(origin.getX()), map2scrY(origin.getY()),
                          map2scrX(destination.getX()), map2scrY(destination.getY())));
                }

                SystemMarkerLayout layout = createSystemMarkerLayout(destination, systemSize, routeState);
                double markerRadius = Math.max(5.0, systemSize * 0.9);
                    Point2D.Double anchor = layout.routeStatusAnchor(markerRadius, markerAlpha);
                NavigationMarkerShape shape = marker.brokenSegment()
                      ? NavigationMarkerShape.DIAMOND
                      : NavigationMarkerShape.TRIANGLE;
                if (markerAlpha > 0.0) {
                    paintLayerWithAlpha(graphics, markerAlpha, markerGraphics -> {
                        markerGraphics.setPaint(marker.brokenSegment()
                              ? NAVIGATION_BLOCKED_COLOR
                              : NAVIGATION_CAUTION_COLOR);
                        markerGraphics.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND,
                              BasicStroke.JOIN_ROUND));
                        markerGraphics.draw(createNavigationMarkerShape(shape, anchor.x, anchor.y, markerRadius));
                    });
                }
            }
        } finally {
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    private void drawMeasurement(Graphics2D graphics, NavigationInstrumentLayout instrumentLayout) {
        if (!measurementState.enabled() || (measurementState.start() == null)) {
            return;
        }
        PlanetarySystem start = measurementState.start();
        PlanetarySystem target = measurementState.end() == null
              ? measurementHoverSystem
              : measurementState.end();
        double startX = map2scrX(start.getX());
        double startY = map2scrY(start.getY());
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        Font oldFont = graphics.getFont();
        try {
            if (target != null) {
                double targetX = map2scrX(target.getX());
                double targetY = map2scrY(target.getY());
                graphics.setPaint(withAlpha(MEASUREMENT_COLOR, 210));
                graphics.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                      0, new float[] { 9, 4, 2, 4 }, 0));
                graphics.draw(new Line2D.Double(startX, startY, targetX, targetY));
                drawMeasurementEndpoint(graphics, startX, startY, "A", false);
                drawMeasurementEndpoint(graphics, targetX, targetY, "B", true);
                if (cachedMeasurementAssessment != null) {
                    drawMeasurementLabel(graphics, cachedMeasurementAssessment,
                          new Point((int) Math.round((startX + targetX) / 2.0),
                                (int) Math.round((startY + targetY) / 2.0)), instrumentLayout);
                }
            } else {
                drawMeasurementEndpoint(graphics, startX, startY, "A", false);
            }
        } finally {
            graphics.setFont(oldFont);
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    private static void drawMeasurementEndpoint(Graphics2D graphics, double x, double y, String label,
          boolean destination) {
        double radius = Math.max(5.0, UIUtil.scaleForGUI(5));
        graphics.setPaint(MEASUREMENT_COLOR);
        graphics.setStroke(new BasicStroke(2.0f));
        graphics.draw(createNavigationMarkerShape(destination ? NavigationMarkerShape.DIAMOND
              : NavigationMarkerShape.CIRCLE, x, y, radius));
        Font baseFont = graphics.getFont();
        graphics.setFont(baseFont.deriveFont(Font.BOLD, Math.max(9.0f, baseFont.getSize2D() * 0.78f)));
        graphics.drawString(label, (float) (x + radius + 3.0), (float) (y - radius - 1.0));
        graphics.setFont(baseFont);
    }

    private void drawMeasurementLabel(Graphics2D graphics, LegAssessment assessment, Point preferredCenter,
          NavigationInstrumentLayout instrumentLayout) {
          String labelText = formatMeasurement(assessment);
          Font labelFont = graphics.getFont().deriveFont(Font.BOLD,
              Math.max(9.0f, Math.min(11.0f, graphics.getFont().getSize2D() * 0.82f)));
          graphics.setFont(labelFont);
          FontMetrics metrics = graphics.getFontMetrics();
          Dimension labelSize = new Dimension(metrics.stringWidth(labelText) + UIUtil.scaleForGUI(12),
              metrics.getHeight() + UIUtil.scaleForGUI(6));
          List<Rectangle> exclusions = new ArrayList<>();
          if (instrumentLayout.visible()) {
            exclusions.add(instrumentLayout.bounds().getBounds());
          }
          if (optionControl.isVisible()) {
            exclusions.add(optionControl.getBounds());
          }
          Rectangle bounds = clampMeasurementLabel(new Rectangle(0, 0, getWidth(), getHeight()), labelSize,
              preferredCenter, exclusions);
          graphics.setPaint(withAlpha(MAP_BACKGROUND_BOTTOM, 225));
          graphics.fillRect(bounds.x, bounds.y, bounds.width, bounds.height);
          graphics.setPaint(MEASUREMENT_COLOR);
          graphics.drawString(labelText, bounds.x + UIUtil.scaleForGUI(6),
              bounds.y + UIUtil.scaleForGUI(3) + metrics.getAscent());
        }

        private String formatMeasurement(LegAssessment assessment) {
        NumberFormat numberFormat = NumberFormat.getNumberInstance(SuiteOptions.getNumberFormatLocale());
        numberFormat.setMaximumFractionDigits(3);
        numberFormat.setMinimumFractionDigits(0);
        String distance = numberFormat.format(assessment.facts().distanceLy());
        String jumps = NumberFormat.getIntegerInstance(SuiteOptions.getNumberFormatLocale())
                             .format(assessment.facts().minimumStandardJumps());
        String circuitSuffix = assessment.facts().commandCircuitAssumed()
              ? MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.measurement.circuitSuffix.text")
              : "";
          return MHQInternationalization.getFormattedTextAt(RESOURCE_BUNDLE, "map.measurement.label.format",
              distance, jumps, measurementStatusText(assessment, numberFormat), circuitSuffix);
    }

    private String measurementStatusText(LegAssessment assessment, NumberFormat numberFormat) {
        NavigationRouteAnalysis.FindingKind primaryFinding = assessment.primaryFindingKind();
        if (primaryFinding != null) {
            String key = switch (primaryFinding) {
                case OUT_OF_STANDARD_JUMP_RANGE -> "map.measurement.status.rangeBlocked.text";
                case ACCESS_DENIED -> "map.measurement.status.accessBlocked.text";
                case ABANDONED_DESTINATION_AVOIDED -> "map.measurement.status.emptyBlocked.text";
                case ABANDONED_DESTINATION_ALLOWED -> "map.measurement.status.emptyCaution.text";
                case RECHARGE_IMPOSSIBLE -> "map.measurement.status.rechargeBlocked.text";
                default -> "map.measurement.status.blocked.text";
            };
            return MHQInternationalization.getTextAt(RESOURCE_BUNDLE, key);
        }
        return MHQInternationalization.getFormattedTextAt(RESOURCE_BUNDLE, "map.measurement.status.clear.format",
              numberFormat.format(assessment.facts().rechargeHours()),
              assessment.facts().rechargeStationCount() > 0
                    ? MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.measurement.stationSuffix.text")
                    : "");
    }

    static Shape createNavigationMarkerShape(NavigationMarkerShape markerShape, double centerX,
          double centerY, double radius) {
        return switch (markerShape) {
            case CIRCLE -> new Ellipse2D.Double(centerX - radius, centerY - radius, radius * 2.0, radius * 2.0);
            case SQUARE -> new Rectangle2D.Double(centerX - radius, centerY - radius, radius * 2.0, radius * 2.0);
            case TRIANGLE -> createRegularPolygon(centerX, centerY, radius, 3, -Math.PI / 2.0);
            case DIAMOND -> createRegularPolygon(centerX, centerY, radius, 4, 0.0);
            case HEXAGON -> createRegularPolygon(centerX, centerY, radius, 6, 0.0);
        };
    }

    static double navigationMarkerPathRadius(NavigationMarkerShape markerShape, double innerClearanceRadius,
          double strokeWidth) {
        double pathInradius = innerClearanceRadius + (strokeWidth / 2.0);
        return switch (markerShape) {
            case CIRCLE, SQUARE -> pathInradius;
            case TRIANGLE -> pathInradius / Math.cos(Math.PI / 3.0);
            case DIAMOND -> pathInradius / Math.cos(Math.PI / 4.0);
            case HEXAGON -> pathInradius / Math.cos(Math.PI / 6.0);
        };
    }

    private static Shape createRegularPolygon(double centerX, double centerY, double radius, int sides,
          double rotation) {
        GeneralPath polygon = new GeneralPath();
        for (int vertex = 0; vertex < sides; vertex++) {
            double angle = rotation + ((FULL_CIRCLE_RADIANS * vertex) / sides);
            double x = centerX + (Math.cos(angle) * radius);
            double y = centerY + (Math.sin(angle) * radius);
            if (vertex == 0) {
                polygon.moveTo(x, y);
            } else {
                polygon.lineTo(x, y);
            }
        }
        polygon.closePath();
        return polygon;
    }

    static Color markerColor(NavigationMarkerTone tone) {
        return switch (tone) {
            case IMMEDIATE -> PLANNED_ROUTE_COLOR;
            case DEEP -> REACHABILITY_DEEP_COLOR;
            case CAUTION -> NAVIGATION_CAUTION_COLOR;
            case BLOCKED -> NAVIGATION_BLOCKED_COLOR;
        };
    }

    private void drawActiveRoute(Graphics2D graphics, Arc2D.Double arc, List<PlanetarySystem> routeSystems,
            double size, double activationProgress, double detailAlpha) {
        int legCount = routeSystems.size() - 1;
        double clampedProgress = Math.clamp(activationProgress, 0.0, 1.0);
        double routePosition = easeInOutCubic(clampedProgress) * Math.max(0, legCount);
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();

        for (int legIndex = 0; legIndex < legCount; legIndex++) {
            PlanetarySystem start = routeSystems.get(legIndex);
            PlanetarySystem end = routeSystems.get(legIndex + 1);
            double startX = map2scrX(start.getX());
            double startY = map2scrY(start.getY());
            double endX = map2scrX(end.getX());
            double endY = map2scrY(end.getY());
            double completedLegProgress = Math.clamp(routePosition - legIndex, 0.0, 1.0);
            double boundaryX = interpolate(startX, endX, completedLegProgress);
            double boundaryY = interpolate(startY, endY, completedLegProgress);

            if (completedLegProgress < 1.0) {
                graphics.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0,
                      new float[] { 8, 6 }, 0));
                graphics.setPaint(PLANNED_ROUTE_COLOR);
                graphics.draw(new Line2D.Double(boundaryX, boundaryY, endX, endY));
            }
            if (completedLegProgress > 0.0) {
                graphics.setStroke(new BasicStroke(3.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                graphics.setPaint(ACTIVE_ROUTE_COLOR);
                graphics.draw(new Line2D.Double(startX, startY, boundaryX, boundaryY));
            }
        }

        if ((clampedProgress > 0.0) && (clampedProgress < 1.0) && (legCount > 0) && (detailAlpha > 0.0)) {
            paintLayerWithAlpha(graphics, detailAlpha,
                  routeGraphics -> drawRouteActivationBoundary(routeGraphics, routeSystems, routePosition));
        }
        if (detailAlpha > 0.0) {
            paintLayerWithAlpha(graphics, detailAlpha, routeGraphics -> {
                for (int waypointIndex = 0; waypointIndex < routeSystems.size(); waypointIndex++) {
                    PlanetarySystem waypoint = routeSystems.get(waypointIndex);
                    double waypointActivation = getRouteWaypointActivation(routePosition, waypointIndex,
                          clampedProgress);
                    RouteMarkerState routeMarkerState = waypointActivation >= 0.5
                          ? RouteMarkerState.ACTIVE
                          : RouteMarkerState.PLANNED;
                    SystemMarkerLayout layout = createSystemMarkerLayout(waypoint, size, routeMarkerState);
                    drawRouteWaypoint(routeGraphics, arc, layout,
                          interpolateColor(PLANNED_ROUTE_COLOR, ACTIVE_ROUTE_COLOR, waypointActivation));
                }
            });
        }
        if (!routeSystems.isEmpty() && (detailAlpha < 1.0)) {
            SystemMarkerLayout destinationLayout = createSystemMarkerLayout(routeSystems.getLast(), size,
                  RouteMarkerState.ACTIVE);
            drawStrategicRouteEndpoint(graphics, destinationLayout, ACTIVE_ROUTE_COLOR, 1.0 - detailAlpha);
        }

        graphics.setStroke(oldStroke);
        graphics.setPaint(oldPaint);
    }

    private void drawRouteActivationBoundary(Graphics2D graphics, List<PlanetarySystem> routeSystems,
          double routePosition) {
        int legIndex = Math.min(routeSystems.size() - 2, (int) Math.floor(routePosition));
        double legProgress = routePosition - legIndex;
        PlanetarySystem start = routeSystems.get(legIndex);
        PlanetarySystem end = routeSystems.get(legIndex + 1);
        double boundaryX = interpolate(map2scrX(start.getX()), map2scrX(end.getX()), legProgress);
        double boundaryY = interpolate(map2scrY(start.getY()), map2scrY(end.getY()), legProgress);
        graphics.setPaint(withAlpha(ACTIVE_ROUTE_COLOR, 80));
        graphics.fill(new Ellipse2D.Double(boundaryX - 4.0, boundaryY - 4.0, 8.0, 8.0));
        graphics.setPaint(ACTIVE_ROUTE_FLOW_COLOR);
        graphics.fill(new Ellipse2D.Double(boundaryX - 1.7, boundaryY - 1.7, 3.4, 3.4));
    }

    static double getRouteWaypointActivation(double routePosition, int waypointIndex,
          double activationProgress) {
        if (activationProgress >= 1.0) {
            return 1.0;
        }
        double transitionLength = 0.18;
        if (waypointIndex == 0) {
            return Math.clamp(routePosition / transitionLength, 0.0, 1.0);
        }
        return Math.clamp((routePosition - waypointIndex + transitionLength) / transitionLength, 0.0, 1.0);
    }

    private void drawActiveRouteWaypointBadges(Graphics2D graphics, List<PlanetarySystem> routeSystems,
            double size, double activationProgress, @Nullable PlanetarySystem hoveredSystem, double alpha) {
        if (alpha <= 0.0) {
            return;
        }
        int legCount = routeSystems.size() - 1;
        double clampedProgress = Math.clamp(activationProgress, 0.0, 1.0);
        double routePosition = easeInOutCubic(clampedProgress) * Math.max(0, legCount);
        paintLayerWithAlpha(graphics, alpha, badgeGraphics -> {
            for (int waypointIndex = 1; waypointIndex < routeSystems.size(); waypointIndex++) {
                PlanetarySystem waypoint = routeSystems.get(waypointIndex);
                double waypointActivation = getRouteWaypointActivation(routePosition, waypointIndex, clampedProgress);
                RouteMarkerState routeMarkerState = waypointActivation >= 0.5
                    ? RouteMarkerState.ACTIVE
                    : RouteMarkerState.PLANNED;
                SystemMarkerLayout layout = createSystemMarkerLayout(waypoint, size, routeMarkerState, hoveredSystem);
                drawRouteWaypointBadge(badgeGraphics, layout,
                    interpolateColor(PLANNED_ROUTE_COLOR, ACTIVE_ROUTE_COLOR, waypointActivation), waypointIndex,
                    alpha);
            }
        });
    }

        private void drawProposedRoute(Graphics2D graphics, Arc2D.Double arc, double size,
                int revealedSystemCount, double detailAlpha) {
                if (jumpPath.isEmpty()) {
            return;
                }

                Stroke oldStroke = graphics.getStroke();
                graphics.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0,
                            new float[] { 8, 6 }, 0));
                PlanetarySystem origin = jumpPath.get(0);
                      SystemMarkerLayout originLayout = createSystemMarkerLayout(origin, size,
                          RouteMarkerState.PLANNED);
                      if (detailAlpha > 0.0) {
                        paintLayerWithAlpha(graphics, detailAlpha,
                            routeGraphics -> drawRouteWaypoint(routeGraphics, arc, originLayout,
                                PLANNED_ROUTE_COLOR));
                      }

                for (int systemIndex = 1; systemIndex < revealedSystemCount; systemIndex++) {
            PlanetarySystem systemA = jumpPath.get(systemIndex - 1);
            PlanetarySystem systemB = jumpPath.get(systemIndex);
            graphics.setPaint(PLANNED_ROUTE_COLOR);
            graphics.draw(new Line2D.Double(map2scrX(systemA.getX()), map2scrY(systemA.getY()),
                                    map2scrX(systemB.getX()), map2scrY(systemB.getY())));
            SystemMarkerLayout layout = createSystemMarkerLayout(systemB, size, RouteMarkerState.PLANNED);
            if (detailAlpha > 0.0) {
                paintLayerWithAlpha(graphics, detailAlpha,
                      routeGraphics -> drawRouteWaypoint(routeGraphics, arc, layout, PLANNED_ROUTE_COLOR));
            }
                }

                if (proposedRouteAnimationTimer.isRunning() && (revealedSystemCount < jumpPath.size())) {
            PlanetarySystem systemA = jumpPath.get(revealedSystemCount - 1);
            PlanetarySystem systemB = jumpPath.get(revealedSystemCount);
            double legProgress = getCurrentProposedRouteLegProgress();
            double startX = map2scrX(systemA.getX());
            double startY = map2scrY(systemA.getY());
            double endX = interpolate(startX, map2scrX(systemB.getX()), legProgress);
            double endY = interpolate(startY, map2scrY(systemB.getY()), legProgress);
            graphics.setPaint(PLANNED_ROUTE_COLOR);
            graphics.draw(new Line2D.Double(startX, startY, endX, endY));
        }
                if ((revealedSystemCount > 0) && (detailAlpha < 1.0)) {
                    int destinationIndex = Math.min(revealedSystemCount, jumpPath.size()) - 1;
                    SystemMarkerLayout destinationLayout = createSystemMarkerLayout(jumpPath.get(destinationIndex),
                          size, RouteMarkerState.PLANNED);
                    drawStrategicRouteEndpoint(graphics, destinationLayout, PLANNED_ROUTE_COLOR,
                          1.0 - detailAlpha);
                }
                graphics.setStroke(oldStroke);
        }

    private static void drawStrategicRouteEndpoint(Graphics2D graphics, SystemMarkerLayout layout, Color color,
          double alpha) {
        if (alpha <= 0.0) {
            return;
        }
        double radius = Math.max(4.2, layout.ownershipRadius() + 1.0);
        Ellipse2D.Double ring = new Ellipse2D.Double(layout.centerX() - radius, layout.centerY() - radius,
              radius * 2.0, radius * 2.0);
        paintLayerWithAlpha(graphics, alpha, endpointGraphics -> {
            endpointGraphics.setPaint(withAlpha(Color.BLACK, 220));
            endpointGraphics.setStroke(new BasicStroke(4.0f));
            endpointGraphics.draw(ring);
            endpointGraphics.setPaint(color);
            endpointGraphics.setStroke(new BasicStroke(1.8f));
            endpointGraphics.draw(ring);
        });
    }

        private void drawRouteWaypointBadges(Graphics2D graphics, JumpPath path, double size, Color color,
                  int visibleSystemCount, @Nullable PlanetarySystem hoveredSystem, double alpha) {
                if (alpha <= 0.0) {
            return;
        }
                int waypointLimit = Math.min(path.size(), visibleSystemCount);
                paintLayerWithAlpha(graphics, alpha, badgeGraphics -> {
                    int waypointNumber = 1;
                    for (int waypointIndex = 1; waypointIndex < waypointLimit; waypointIndex++) {
                        PlanetarySystem waypoint = path.get(waypointIndex);
                        if (!routePlanningHandler.isRequestedWaypoint(waypoint)) {
                            continue;
                        }
                        SystemMarkerLayout layout = createSystemMarkerLayout(waypoint, size, RouteMarkerState.PLANNED,
                              hoveredSystem);
                        drawRouteWaypointBadge(badgeGraphics, layout, color, waypointNumber++, alpha);
                    }
                });
    }

        private static void drawRouteWaypointBadge(Graphics2D graphics, SystemMarkerLayout layout, Color color,
            int waypointNumber, double expansion) {
        Font oldFont = graphics.getFont();
        Paint oldPaint = graphics.getPaint();
        Font badgeFont = oldFont.deriveFont(Font.BOLD, Math.max(9.0f, Math.min(11.0f, oldFont.getSize2D())));
        graphics.setFont(badgeFont);

        String badgeText = Integer.toString(waypointNumber);
        FontMetrics metrics = graphics.getFontMetrics();
          Rectangle2D textBounds = metrics.getStringBounds(badgeText, graphics);
          int badgeDiameter = Math.max(16,
              Math.max(metrics.getHeight() + 2, (int) Math.ceil(textBounds.getWidth()) + 8));
                Point2D.Double badgeAnchor = layout.routeBadgeAnchor(badgeDiameter, expansion);
                double badgeCenterX = badgeAnchor.x;
                double badgeCenterY = badgeAnchor.y;
        Ellipse2D.Double badge = new Ellipse2D.Double(badgeCenterX - (badgeDiameter / 2.0),
              badgeCenterY - (badgeDiameter / 2.0), badgeDiameter, badgeDiameter);

        graphics.setPaint(withAlpha(MAP_BACKGROUND_BOTTOM, 235));
        graphics.fill(badge);
        graphics.setPaint(color);
        Point2D.Double baseline = centeredGlyphBaseline(graphics, badgeText, badgeCenterX, badgeCenterY);
        graphics.drawString(badgeText, (float) baseline.x, (float) baseline.y);

        graphics.setFont(oldFont);
        graphics.setPaint(oldPaint);
    }

    static Point2D.Double centeredGlyphBaseline(Graphics2D graphics, String text,
          double centerX, double centerY) {
        GlyphVector glyphs = graphics.getFont().createGlyphVector(graphics.getFontRenderContext(), text);
        Rectangle2D visualBounds = glyphs.getVisualBounds();
        return new Point2D.Double(centerX - visualBounds.getCenterX(), centerY - visualBounds.getCenterY());
    }

    private static void drawSystemLabel(Graphics2D graphics, String baseText, @Nullable String suffix,
          float x, float y, Color color, double baseAlpha, double suffixAlpha) {
        drawOutlinedTextWithAlpha(graphics, baseText, x, y, color, baseAlpha);
        if ((suffix == null) || (suffixAlpha <= 0.0)) {
            return;
        }
        float suffixX = x + graphics.getFontMetrics().stringWidth(baseText);
        drawOutlinedTextWithAlpha(graphics, suffix, suffixX, y, color, suffixAlpha);
    }

    private static void drawOutlinedTextWithAlpha(Graphics2D graphics, String text, float x, float y,
          Color color, double alpha) {
        if (alpha <= 0.0) {
            return;
        }
        paintLayerWithAlpha(graphics, alpha, labelGraphics -> {
            labelGraphics.setPaint(Color.BLACK);
            labelGraphics.drawString(text, x - 1f, y - 1f);
            labelGraphics.drawString(text, x + 1f, y - 1f);
            labelGraphics.drawString(text, x + 1f, y + 1f);
            labelGraphics.drawString(text, x - 1f, y + 1f);
            labelGraphics.setPaint(color);
            labelGraphics.drawString(text, x, y);
        });
    }

    private static @Nullable BufferedImage loadCurrentLocationIcon() {
        try {
            BufferedImage source = ImageIO.read(new File(CURRENT_LOCATION_ICON_PATH));
            if (source == null) {
                LOGGER.error("Unable to read current-location JumpShip image: {}", CURRENT_LOCATION_ICON_PATH);
                return null;
            }

            BufferedImage tinted = new BufferedImage(source.getWidth(), source.getHeight(),
                  BufferedImage.TYPE_INT_ARGB);
            for (int imageY = 0; imageY < source.getHeight(); imageY++) {
                for (int imageX = 0; imageX < source.getWidth(); imageX++) {
                    int sourcePixel = source.getRGB(imageX, imageY);
                    int alpha = sourcePixel >>> 24;
                    if (alpha == 0) {
                        continue;
                    }
                    int red = (sourcePixel >>> 16) & 0xff;
                    int green = (sourcePixel >>> 8) & 0xff;
                    int blue = sourcePixel & 0xff;
                    int luminance = ((red * 54) + (green * 183) + (blue * 19)) >>> 8;
                    double shade = 0.35 + (luminance / 255.0 * 0.65);
                    int tintedRed = (int) Math.round(CURRENT_LOCATION_COLOR.getRed() * shade);
                    int tintedGreen = (int) Math.round(CURRENT_LOCATION_COLOR.getGreen() * shade);
                    int tintedBlue = (int) Math.round(CURRENT_LOCATION_COLOR.getBlue() * shade);
                    tinted.setRGB(imageX, imageY,
                          (alpha << 24) | (tintedRed << 16) | (tintedGreen << 8) | tintedBlue);
                }
            }

            BufferedImage scaled = new BufferedImage(CURRENT_LOCATION_ICON_SIZE, CURRENT_LOCATION_ICON_SIZE,
                  BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = scaled.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.translate(0, CURRENT_LOCATION_ICON_SIZE);
            graphics.rotate(-Math.PI / 2.0);
            graphics.drawImage(tinted, 0, 0, CURRENT_LOCATION_ICON_SIZE, CURRENT_LOCATION_ICON_SIZE, null);
            graphics.dispose();
            return scaled;
        } catch (IOException exception) {
            LOGGER.error("Unable to load current-location JumpShip image", exception);
            return null;
        }
    }

    private void paintCurrentLocation(Graphics2D graphics, SystemMarkerLayout layout, double expansion,
          double alpha) {
        Point2D.Double shipAnchor = layout.shipAnchor(expansion);
        double elapsedSeconds = getAmbientElapsedSeconds();
        NextJumpStatus status = isPaintingForPrint() ? null : getNextJumpStatus();
        double chargeProgress = status == null ? -1.0 : status.progress();
        paintLayerWithAlpha(graphics, alpha, shipGraphics -> {
            if (chargeProgress >= 0.0) {
                drawJumpChargeRing(shipGraphics, layout, chargeProgress, elapsedSeconds);
            }
            drawJumpShipIcon(shipGraphics, shipAnchor.x, shipAnchor.y, 0.0, elapsedSeconds);
        });
        double halfExtent = (CURRENT_LOCATION_ICON_SIZE / 2.0) + 3.0;
        Rectangle2D.Double ambientBounds = new Rectangle2D.Double(shipAnchor.x - halfExtent,
              shipAnchor.y - halfExtent, halfExtent * 2.0, halfExtent * 2.0);
        double iconHalfSize = CURRENT_LOCATION_ICON_SIZE / 2.0;
        currentLocationShipBounds = new Rectangle2D.Double(shipAnchor.x - iconHalfSize,
              shipAnchor.y - iconHalfSize, CURRENT_LOCATION_ICON_SIZE, CURRENT_LOCATION_ICON_SIZE);
        if (chargeProgress >= 0.0) {
            double ringExtent = jumpChargeRingRadius(layout) + 3.0;
            ambientBounds.add(new Rectangle2D.Double(layout.centerX() - ringExtent, layout.centerY() - ringExtent,
                  ringExtent * 2.0, ringExtent * 2.0));
            currentLocationRingCenter = new Point2D.Double(layout.centerX(), layout.centerY());
            currentLocationRingRadius = jumpChargeRingRadius(layout);
        }
        currentLocationAmbientBounds = ambientBounds.getBounds();
        currentLocationCharging = chargeProgress >= 0.0;
    }

    @Override
    public String getToolTipText(MouseEvent event) {
        NextJumpStatus status = nextJumpStatus;
        if ((status == null) || (currentLocationRingCenter == null) || (currentLocationShipBounds == null)) {
            return null;
        }
        Point point = SwingUtilities.convertPoint(this, event.getPoint(), mapPanel);
        double ringDistance = Math.abs(point.distance(currentLocationRingCenter) - currentLocationRingRadius);
        if (!currentLocationShipBounds.contains(point) && (ringDistance > 4.0)) {
            return null;
        }
        NumberFormat days = NumberFormat.getNumberInstance(SuiteOptions.getNumberFormatLocale());
        days.setMaximumFractionDigits(2);
        StringBuilder text = new StringBuilder("<html>").append(MHQInternationalization.getFormattedTextAt(
              RESOURCE_BUNDLE, status.finalLeg() ? "map.nextJump.tooltip.arrival" : "map.nextJump.tooltip.jump",
              days.format(status.remainingDays())));
        if (status.driveCharge() >= 0.0) {
            text.append("<br>").append(MHQInternationalization.getFormattedTextAt(RESOURCE_BUNDLE,
                  "map.nextJump.tooltip.charge", Math.round(status.driveCharge() * 100.0)));
        }
        return text.append("</html>").toString();
    }

    /** Travel state towards the next jump, or towards arrival on the final leg; null without an active route. */
    private NextJumpStatus getNextJumpStatus() {
        if (campaign == null) {
            return null;
        }
        mekhq.campaign.AbstractLocation location = campaign.getPlayerForce().getForceDetachment()
              .getCurrentLocation();
        PlanetarySystem system = location == null ? null : location.getCurrentSystem();
        JumpPath path = location == null ? null : location.getJumpPath();
        if ((system == null) || (path == null) || path.isEmpty()) {
            nextJumpProgressKey = null;
            nextJumpStatus = null;
            return null;
        }
        NextJumpProgressKey key = new NextJumpProgressKey(campaign.getLocalDate(), system.getId(),
              location.getTransitTime(), location.getRechargeTime(), path.size(), campaign.isUseCommandCircuit());
        if (key.equals(nextJumpProgressKey)) {
            return nextJumpStatus;
        }
        if (path.size() == 1) {
            double arrival = location.getPercentageTransit();
            nextJumpStatus = Double.isFinite(arrival)
                  ? new NextJumpStatus(Math.clamp(arrival, 0.0, 1.0), Math.max(0.0, location.getTransitTime()),
                        -1.0, true)
                  : null;
        } else {
            // The jump drive profile can scan the whole hangar, so it is only resolved when travel state changes
            mekhq.campaign.JumpDriveProfile profile = campaign.getJumpDriveProfile(location);
            double neededHours = profile.adjustRechargeTime(
                  system.getRechargeTime(campaign.getLocalDate(), campaign.isUseCommandCircuit()));
            boolean storedCharge = profile.storedJumpCharges() > 0;
            double transitDays = location.getTransitTime();
            double jumpPointDays = system.getTimeToJumpPoint(1.0);
            boolean atJumpPoint = location.isAtJumpPoint();
            double rechargedHours = location.getRechargeTime();
            double driveCharge = (Double.isFinite(neededHours) && (neededHours > 0.0))
                  ? Math.clamp(rechargedHours / neededHours, 0.0, 1.0)
                  : 1.0;
            nextJumpStatus = new NextJumpStatus(
                  nextJumpProgress(transitDays, jumpPointDays, atJumpPoint, rechargedHours, neededHours, storedCharge),
                  nextJumpRemainingDays(transitDays, jumpPointDays, atJumpPoint, rechargedHours, neededHours,
                        storedCharge),
                  driveCharge, false);
        }
        nextJumpProgressKey = key;
        return nextJumpStatus;
    }

    private record NextJumpStatus(double progress, double remainingDays, double driveCharge, boolean finalLeg) {
    }

    private record NextJumpProgressKey(LocalDate date, String systemId, double transitDays, double rechargedHours,
          int pathSize, boolean useCommandCircuit) {
    }

    /** The leg lasts as long as the slower of reaching the jump point and recharging the drive. */
    static double nextJumpProgress(double transitDays, double jumpPointTransitDays, boolean atJumpPoint,
          double rechargedHours, double neededRechargeHours, boolean storedCharge) {
        double transitTotal = atJumpPoint ? 0.0 : Math.max(0.0, jumpPointTransitDays);
        double rechargeTotal = (storedCharge || !Double.isFinite(neededRechargeHours))
              ? 0.0
              : Math.max(0.0, neededRechargeHours) / 24.0;
        double rechargeRemaining = storedCharge ? 0.0 : Math.max(0.0, rechargeTotal - (rechargedHours / 24.0));
        double total = Math.max(transitTotal, rechargeRemaining > 0.0 ? rechargeTotal : 0.0);
        if (total <= 0.0) {
            return 1.0;
        }
        double remaining = nextJumpRemainingDays(transitDays, jumpPointTransitDays, atJumpPoint, rechargedHours,
              neededRechargeHours, storedCharge);
        return Math.clamp(1.0 - (remaining / total), 0.0, 1.0);
    }

    static double nextJumpRemainingDays(double transitDays, double jumpPointTransitDays, boolean atJumpPoint,
          double rechargedHours, double neededRechargeHours, boolean storedCharge) {
        double transitRemaining = atJumpPoint ? 0.0 : Math.max(0.0, jumpPointTransitDays - transitDays);
        double rechargeRemaining = (storedCharge || !Double.isFinite(neededRechargeHours))
              ? 0.0
              : Math.max(0.0, neededRechargeHours - rechargedHours) / 24.0;
        return Math.max(transitRemaining, rechargeRemaining);
    }

    static double jumpChargeRingRadius(SystemMarkerLayout layout) {
        return layout.selectedRadius() + 1.5;
    }

    private static void drawJumpChargeRing(Graphics2D graphics, SystemMarkerLayout layout, double progress,
          double elapsedSeconds) {
        double radius = jumpChargeRingRadius(layout);
        double left = layout.centerX() - radius;
        double top = layout.centerY() - radius;
        double diameter = radius * 2.0;
        double chargedExtent = -360.0 * Math.clamp(progress, 0.0, 1.0);
        Paint oldPaint = graphics.getPaint();
        Stroke oldStroke = graphics.getStroke();
        try {
            graphics.setStroke(new BasicStroke(3.2f));
            graphics.setPaint(withAlpha(Color.BLACK, 150));
            graphics.draw(new Ellipse2D.Double(left, top, diameter, diameter));
            graphics.setStroke(new BasicStroke(1.6f));
            graphics.setPaint(withAlpha(CURRENT_LOCATION_COLOR, 60));
            graphics.draw(new Ellipse2D.Double(left, top, diameter, diameter));
            graphics.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (chargedExtent < 0.0) {
                graphics.setPaint(CURRENT_LOCATION_COLOR);
                graphics.draw(new Arc2D.Double(left, top, diameter, diameter, 90.0, chargedExtent, Arc2D.OPEN));
                double glintExtent = Math.max(chargedExtent, -24.0);
                double glintStart = 90.0 + ((chargedExtent - glintExtent)
                      * fractionalPart(elapsedSeconds / JUMP_CHARGE_SHIMMER_PERIOD_SECONDS));
                graphics.setPaint(withAlpha(ACTIVE_ROUTE_FLOW_COLOR, 220));
                graphics.draw(new Arc2D.Double(left, top, diameter, diameter, glintStart, glintExtent,
                      Arc2D.OPEN));
            }
            double headAngle = Math.toRadians(90.0 + chargedExtent);
            double headX = layout.centerX() + (radius * Math.cos(headAngle));
            double headY = layout.centerY() - (radius * Math.sin(headAngle));
            double headPulse = 0.5 + (0.5 * Math.sin(elapsedSeconds * Math.PI * 2.0 / 1.6));
            double headRadius = 1.6 + (0.6 * headPulse);
            graphics.setPaint(withAlpha(ACTIVE_ROUTE_FLOW_COLOR, (int) Math.round(150 + (100 * headPulse))));
            graphics.fill(new Ellipse2D.Double(headX - headRadius, headY - headRadius, headRadius * 2.0,
                  headRadius * 2.0));
        } finally {
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    private double getAmbientElapsedSeconds() {
        return (System.nanoTime() - ambientAnimationEpoch) / 1_000_000_000.0;
    }

    private void updateAmbientAnimationTimer() {
        boolean animated = isShowing() && !isPaintingForPrint()
              && ((routePulse != null) || (currentLocationAmbientBounds != null));
        if (animated && !ambientAnimationTimer.isRunning()) {
            ambientAnimationTimer.start();
        } else if (!animated) {
            ambientAnimationTimer.stop();
            routePulseRepaintBounds = null;
        }
    }

    /** Repaints only the small regions whose ambient visuals changed since the last tick. */
    private void updateAmbientAnimation() {
        if (!isShowing() || ((routePulse == null) && (currentLocationAmbientBounds == null))) {
            ambientAnimationTimer.stop();
            return;
        }
        double elapsedSeconds = getAmbientElapsedSeconds();
        Rectangle shipBounds = currentLocationAmbientBounds;
        if (shipBounds != null) {
            int lightState = getNavigationLightState(elapsedSeconds);
            if (currentLocationCharging || (lightState != lastNavigationLightState)) {
                lastNavigationLightState = lightState;
                repaintAmbientRegion(shipBounds);
            }
        }
        RoutePulse pulse = routePulse;
        if (pulse != null) {
            Rectangle next = pulse.bounds(elapsedSeconds);
            repaintAmbientRegion(routePulseRepaintBounds == null ? next : next.union(routePulseRepaintBounds));
            routePulseRepaintBounds = next;
        }
    }

    private void repaintAmbientRegion(Rectangle region) {
        // Painting each region now keeps distant regions from being merged into one large repaint.
        if (RepaintManager.currentManager(mapPanel).getDirtyRegion(mapPanel).isEmpty()) {
            mapPanel.paintImmediately(region);
        } else {
            mapPanel.repaint(region);
        }
    }

    private void drawActiveRouteFlow(Graphics2D graphics, List<PlanetarySystem> routeSystems) {
        List<Point2D.Double> routePoints = new ArrayList<>(routeSystems.size());
        int routeHash = 1;
        for (PlanetarySystem system : routeSystems) {
            routePoints.add(new Point2D.Double(map2scrX(system.getX()), map2scrY(system.getY())));
            routeHash = (31 * routeHash) + getStableHash(system.getId());
        }
        double routeLength = routeScreenLength(routePoints);
        if (routeLength <= 0.0) {
            return;
        }
        RoutePulse pulse = new RoutePulse(List.copyOf(routePoints), routeLength,
              routeFlowPeriodSeconds(routeLength, conf.scale), getStableUnit(routeHash, 0x7f4a7c15));
        routePulse = pulse;
        pulse.draw(graphics, getAmbientElapsedSeconds());
    }

    /** A packet of light travelling along the active route at a constant speed in map units. */
    record RoutePulse(List<Point2D.Double> points, double length, double periodSeconds, double phaseOffset) {
        double headDistance(double elapsedSeconds) {
            return fractionalPart((elapsedSeconds / periodSeconds) + phaseOffset) * length;
        }

        void draw(Graphics2D graphics, double elapsedSeconds) {
            double head = headDistance(elapsedSeconds);
            Paint oldPaint = graphics.getPaint();
            for (int index = ACTIVE_ROUTE_FLOW_TAIL_LENGTH; index >= 1; index--) {
                double distance = head - (index * ACTIVE_ROUTE_FLOW_TAIL_SPACING);
                if (distance < 0.0) {
                    continue;
                }
                Point2D.Double tail = routeFlowPoint(points, distance);
                double fade = 1.0 - (index / (ACTIVE_ROUTE_FLOW_TAIL_LENGTH + 1.0));
                double radius = 1.0 + (0.9 * fade);
                graphics.setPaint(withAlpha(ACTIVE_ROUTE_FLOW_COLOR, (int) Math.round(150 * fade)));
                graphics.fill(new Ellipse2D.Double(tail.x - radius, tail.y - radius, radius * 2.0, radius * 2.0));
            }
            Point2D.Double packet = routeFlowPoint(points, head);
            graphics.setPaint(withAlpha(ACTIVE_ROUTE_COLOR, 105));
            graphics.fill(new Ellipse2D.Double(packet.x - 4.2, packet.y - 4.2, 8.4, 8.4));
            graphics.setPaint(ACTIVE_ROUTE_FLOW_COLOR);
            graphics.fill(new Ellipse2D.Double(packet.x - 1.9, packet.y - 1.9, 3.8, 3.8));
            graphics.setPaint(oldPaint);
        }

        Rectangle bounds(double elapsedSeconds) {
            double head = headDistance(elapsedSeconds);
            Point2D.Double packet = routeFlowPoint(points, head);
            Rectangle2D.Double bounds = new Rectangle2D.Double(packet.x, packet.y, 0.0, 0.0);
            for (int index = 1; index <= ACTIVE_ROUTE_FLOW_TAIL_LENGTH; index++) {
                bounds.add(routeFlowPoint(points, Math.max(0.0, head - (index * ACTIVE_ROUTE_FLOW_TAIL_SPACING))));
            }
            double padding = 6.0;
            return new Rectangle((int) Math.floor(bounds.x - padding), (int) Math.floor(bounds.y - padding),
                  (int) Math.ceil(bounds.width + (padding * 2.0)) + 1,
                  (int) Math.ceil(bounds.height + (padding * 2.0)) + 1);
        }
    }

    static double routeScreenLength(List<Point2D.Double> routePoints) {
        double routeLength = 0.0;
        for (int pointIndex = 1; pointIndex < routePoints.size(); pointIndex++) {
            routeLength += routePoints.get(pointIndex - 1).distance(routePoints.get(pointIndex));
        }
        return routeLength;
    }

    static double routeFlowPeriodSeconds(double routeScreenLength, double mapScale) {
        return routeScreenLength / (mapScale * ACTIVE_ROUTE_FLOW_MAP_UNITS_PER_SECOND);
    }

    static Point2D.Double routeFlowPoint(List<Point2D.Double> routePoints, double routeDistance) {
        if (routePoints.isEmpty()) {
            return new Point2D.Double();
        }
        double remainingDistance = Math.max(0.0, routeDistance);
        for (int pointIndex = 1; pointIndex < routePoints.size(); pointIndex++) {
            Point2D.Double start = routePoints.get(pointIndex - 1);
            Point2D.Double end = routePoints.get(pointIndex);
            double legLength = start.distance(end);
            if ((remainingDistance <= legLength) && (legLength > 0.0)) {
                double legProgress = remainingDistance / legLength;
                return new Point2D.Double(interpolate(start.x, end.x, legProgress),
                      interpolate(start.y, end.y, legProgress));
            }
            remainingDistance -= legLength;
        }
        Point2D.Double destination = routePoints.getLast();
        return new Point2D.Double(destination.x, destination.y);
    }

    /** Restricts the marker query to the repainted area, so small ambient repaints skip off-region systems. */
    private MapQueryBounds clipSystemQueryBounds(@Nullable Rectangle clip, double markerExtent,
          double rightVisualExtent) {
        if (clip == null) {
            return new MapQueryBounds(minX, minY, maxX, maxY);
        }
        double rightExtent = Math.max(markerExtent, rightVisualExtent);
        return new MapQueryBounds(Math.max(minX, scr2mapX(clip.getMinX() - rightExtent)),
              Math.max(minY, scr2mapY(clip.getMaxY() + markerExtent)),
              Math.min(maxX, scr2mapX(clip.getMaxX() + markerExtent)),
              Math.min(maxY, scr2mapY(clip.getMinY() - markerExtent)));
    }

    private static void drawStrategicCurrentLocationMarker(Graphics2D graphics, SystemMarkerLayout layout) {
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        try {
            double radius = Math.max(3.8, layout.ownershipRadius() + 1.0);
            Ellipse2D.Double beacon = new Ellipse2D.Double(layout.centerX() - radius, layout.centerY() - radius,
                  radius * 2.0, radius * 2.0);
            graphics.setPaint(withAlpha(CURRENT_LOCATION_COLOR, 70));
            graphics.setStroke(new BasicStroke(4.0f));
            graphics.draw(beacon);
            graphics.setPaint(CURRENT_LOCATION_COLOR);
            graphics.setStroke(new BasicStroke(1.4f));
            graphics.draw(beacon);
        } finally {
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

    private static void drawStrategicFocusMarker(Graphics2D graphics, SystemMarkerLayout layout, Color color) {
        double radius = Math.max(4.0, layout.ownershipRadius() + 0.8);
        Ellipse2D.Double ring = new Ellipse2D.Double(layout.centerX() - radius, layout.centerY() - radius,
              radius * 2.0, radius * 2.0);
        Stroke oldStroke = graphics.getStroke();
        Paint oldPaint = graphics.getPaint();
        try {
            graphics.setPaint(withAlpha(Color.BLACK, 220));
            graphics.setStroke(new BasicStroke(4.0f));
            graphics.draw(ring);
            graphics.setPaint(color);
            graphics.setStroke(new BasicStroke(1.8f));
            graphics.draw(ring);
        } finally {
            graphics.setStroke(oldStroke);
            graphics.setPaint(oldPaint);
        }
    }

        private void drawSystemHopMarker(Graphics2D graphics, double size, @Nullable PlanetarySystem hoveredSystem) {
        if ((systemHopOriginId == null) || (systemHopDestinationId == null)) {
            return;
        }
        PlanetarySystem origin = campaign.getSystemById(systemHopOriginId);
        PlanetarySystem destination = campaign.getSystemById(systemHopDestinationId);
        if ((origin == null) || (destination == null)) {
            return;
        }

          double progress = Math.clamp(systemHopProgress, 0.0, 1.0);
          if (progress < SYSTEM_HOP_DEPARTURE_END_PROGRESS) {
            double phaseProgress = progress / SYSTEM_HOP_DEPARTURE_END_PROGRESS;
                        SystemMarkerLayout originLayout = createSystemMarkerLayout(origin, size, RouteMarkerState.ACTIVE,
                                    hoveredSystem);
            drawSystemHopEndpoint(graphics, originLayout, phaseProgress, true);
          } else if (progress >= SYSTEM_HOP_ARRIVAL_START_PROGRESS) {
            double phaseProgress = (progress - SYSTEM_HOP_ARRIVAL_START_PROGRESS)
                / (1.0 - SYSTEM_HOP_ARRIVAL_START_PROGRESS);
            SystemMarkerLayout destinationLayout = createSystemMarkerLayout(destination, size,
                  RouteMarkerState.ACTIVE, hoveredSystem);
            drawSystemHopEndpoint(graphics, destinationLayout, phaseProgress, false);
          }
    }

        private static void drawSystemHopEndpoint(Graphics2D graphics, SystemMarkerLayout layout,
            double phaseProgress, boolean departing) {
          double easedProgress = easeInOutCubic(phaseProgress);
          double shipAlpha = departing ? 1.0 - easedProgress : easedProgress;
          Point2D.Double shipAnchor = layout.shipAnchor();
          double shimmerAlpha = Math.sin(Math.PI * phaseProgress);

          drawSystemHopShimmer(graphics, shipAnchor.x, shipAnchor.y, shimmerAlpha);
          paintLayerWithAlpha(graphics, shipAlpha,
              shipGraphics -> drawJumpShipIcon(shipGraphics, shipAnchor.x, shipAnchor.y, 0.0));
        }

        private static void drawSystemHopShimmer(Graphics2D graphics, double centerX, double centerY, double alpha) {
          if (alpha <= 0.0) {
            return;
          }
        Paint oldPaint = graphics.getPaint();
          Stroke oldStroke = graphics.getStroke();
          double halfWidth = CURRENT_LOCATION_ICON_SIZE * 0.48;
          double spread = interpolate(2.0, 7.0, alpha);
          graphics.setStroke(new BasicStroke(1.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
          graphics.setPaint(withAlpha(PLANNED_ROUTE_COLOR, scaleAlpha(150, alpha)));
          graphics.draw(new Line2D.Double(centerX - halfWidth - spread, centerY - 5.0,
              centerX + halfWidth - spread, centerY - 5.0));
          graphics.setPaint(withAlpha(ACTIVE_ROUTE_FLOW_COLOR, scaleAlpha(175, alpha)));
          graphics.draw(new Line2D.Double(centerX - halfWidth + spread, centerY,
              centerX + halfWidth + spread, centerY));
          graphics.setPaint(withAlpha(PLANNED_ROUTE_COLOR, scaleAlpha(120, alpha)));
          graphics.draw(new Line2D.Double(centerX - halfWidth - spread, centerY + 5.0,
              centerX + halfWidth - spread, centerY + 5.0));
          graphics.setStroke(oldStroke);
        graphics.setPaint(oldPaint);
    }

    private static void drawJumpShipIcon(Graphics2D graphics, double centerX, double centerY, double rotation) {
        drawJumpShipIcon(graphics, centerX, centerY, rotation, STATIC_AMBIENT_PHASE_SECONDS);
    }

    private static void drawJumpShipIcon(Graphics2D graphics, double centerX, double centerY, double rotation,
          double ambientElapsedSeconds) {
        Graphics2D shipGraphics = (Graphics2D) graphics.create();
        try {
            shipGraphics.translate(centerX, centerY);
            shipGraphics.rotate(rotation);

            if (CURRENT_LOCATION_ICON != null) {
                int iconOffset = -CURRENT_LOCATION_ICON_SIZE / 2;
                shipGraphics.drawImage(CURRENT_LOCATION_ICON, iconOffset, iconOffset, null);
            } else {
                drawJumpShipFallback(shipGraphics);
            }
            drawJumpShipNavigationLights(shipGraphics, ambientElapsedSeconds);
        } finally {
            shipGraphics.dispose();
        }
    }

    private static final double NAVIGATION_LIGHT_CYAN_PERIOD_SECONDS = 2.8;
    private static final double NAVIGATION_LIGHT_AMBER_PERIOD_SECONDS = 3.7;

    private static void drawJumpShipNavigationLights(Graphics2D graphics, double ambientElapsedSeconds) {
        drawJumpShipNavigationLight(graphics, -3.5, -4.0, PLANNED_ROUTE_COLOR,
              getNavigationLightAlpha(ambientElapsedSeconds, NAVIGATION_LIGHT_CYAN_PERIOD_SECONDS, 0.08));
        drawJumpShipNavigationLight(graphics, 7.0, 3.5, ACTIVE_ROUTE_FLOW_COLOR,
              getNavigationLightAlpha(ambientElapsedSeconds, NAVIGATION_LIGHT_AMBER_PERIOD_SECONDS, 0.61));
    }

    /** Quantized light brightness, so ticks where neither light visibly changes skip repainting. */
    static int getNavigationLightState(double ambientElapsedSeconds) {
        int cyan = getNavigationLightAlpha(ambientElapsedSeconds, NAVIGATION_LIGHT_CYAN_PERIOD_SECONDS, 0.08) / 8;
        int amber = getNavigationLightAlpha(ambientElapsedSeconds, NAVIGATION_LIGHT_AMBER_PERIOD_SECONDS, 0.61) / 8;
        return (cyan * 64) + amber;
    }

    static int getNavigationLightAlpha(double ambientElapsedSeconds, double periodSeconds, double phaseOffset) {
        double phase = fractionalPart((ambientElapsedSeconds / periodSeconds) + phaseOffset);
        double pulse = phase < 0.08
              ? phase / 0.08
              : (phase < 0.20 ? 1.0 - ((phase - 0.08) / 0.12) : 0.0);
        return (int) Math.round(interpolate(35.0, 235.0, pulse));
    }

    private static void drawJumpShipNavigationLight(Graphics2D graphics, double x, double y, Color color,
          int alpha) {
        graphics.setPaint(withAlpha(color, Math.max(18, alpha / 4)));
        graphics.fill(new Ellipse2D.Double(x - 1.8, y - 1.8, 3.6, 3.6));
        graphics.setPaint(withAlpha(color, alpha));
        graphics.fill(new Ellipse2D.Double(x - 0.8, y - 0.8, 1.6, 1.6));
    }

    private static void drawJumpShipFallback(Graphics2D graphics) {
        GeneralPath locationChevron = new GeneralPath();
        locationChevron.moveTo(-5.0, -2.0);
        locationChevron.lineTo(0.0, 3.0);
        locationChevron.lineTo(5.0, -2.0);
        graphics.setPaint(withAlpha(MAP_BACKGROUND_BOTTOM, 230));
        graphics.setStroke(new BasicStroke(4.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(locationChevron);
        graphics.setPaint(CURRENT_LOCATION_COLOR);
        graphics.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(locationChevron);
    }

        private static void drawSelectedSystemMarker(Graphics2D graphics, SystemMarkerLayout layout,
                    String systemId, double ambientElapsedSeconds) {
        Stroke oldStroke = graphics.getStroke();
                double radius = layout.selectedRadius();
        double bracketLength = Math.min(5.0, radius * 0.47);
                GeneralPath brackets = createCornerBrackets(layout.centerX(), layout.centerY(), radius, bracketLength);

        double breath = getAmbientWave(ambientElapsedSeconds, getStableHash(systemId), 0x3c6ef372, 3.4, 4.0);
        graphics.setPaint(withAlpha(SELECTED_SYSTEM_COLOR, scaleAlpha(70, 1.0 + (breath * 0.09))));
        graphics.setStroke(new BasicStroke(4.0f, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
        graphics.draw(brackets);
        graphics.setPaint(SELECTED_SYSTEM_COLOR);
        graphics.setStroke(new BasicStroke(2.3f, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
        graphics.draw(brackets);
        graphics.setStroke(oldStroke);
    }

        private static void drawSelectionAnimationMarker(Graphics2D graphics, SystemMarkerLayout layout,
                    double progress) {
        double easedProgress = easeOutCubic(progress);
                double hoveredRadius = layout.hoveredRadius();
                double selectedRadius = layout.selectedRadius();
        double radius = interpolate(hoveredRadius, selectedRadius, easedProgress);
        double hoveredBracketLength = Math.min(5.0, hoveredRadius * 0.45);
        double selectedBracketLength = Math.min(5.0, selectedRadius * 0.47);
        double bracketLength = interpolate(hoveredBracketLength, selectedBracketLength, easedProgress);
        GeneralPath brackets = createCornerBrackets(layout.centerX(), layout.centerY(), radius, bracketLength);

        Stroke oldStroke = graphics.getStroke();
        int glowAlpha = (int) Math.round(interpolate(0.0, 70.0, easedProgress));
        float glowWidth = (float) interpolate(1.1, 4.0, easedProgress);
        graphics.setPaint(withAlpha(SELECTED_SYSTEM_COLOR, glowAlpha));
        graphics.setStroke(new BasicStroke(glowWidth, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
        graphics.draw(brackets);

        Color hoveredColor = withAlpha(HOVERED_SYSTEM_COLOR, 190);
        graphics.setPaint(interpolateColor(hoveredColor, SELECTED_SYSTEM_COLOR, easedProgress));
        float foregroundWidth = (float) interpolate(1.1, 2.3, easedProgress);
        graphics.setStroke(new BasicStroke(foregroundWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        graphics.draw(brackets);
        graphics.setStroke(oldStroke);
    }

    private static void drawHoveredSystemMarker(Graphics2D graphics, SystemMarkerLayout layout) {
        Stroke oldStroke = graphics.getStroke();
        graphics.setPaint(withAlpha(HOVERED_SYSTEM_COLOR, 190));
        graphics.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        double radius = layout.hoveredRadius();
        double bracketLength = Math.min(5.0, radius * 0.45);
        graphics.draw(createCornerBrackets(layout.centerX(), layout.centerY(), radius, bracketLength));
        graphics.setStroke(oldStroke);
    }

    static double easeOutCubic(double progress) {
        double clampedProgress = Math.clamp(progress, 0.0, 1.0);
        return 1.0 - Math.pow(1.0 - clampedProgress, 3.0);
    }

    static double easeInOutCubic(double progress) {
        double clampedProgress = Math.clamp(progress, 0.0, 1.0);
        if (clampedProgress < 0.5) {
            return 4.0 * clampedProgress * clampedProgress * clampedProgress;
        }
        return 1.0 - Math.pow(-2.0 * clampedProgress + 2.0, 3.0) / 2.0;
    }

    private static double interpolate(double start, double end, double progress) {
        return start + (end - start) * progress;
    }

    private static double getSemanticZoomReference(double configuredNameThreshold) {
        return configuredNameThreshold > 0.0 ? configuredNameThreshold : 3.0;
    }

    private static double fadeBetween(double scale, double start, double end) {
        if (end <= start) {
            return scale >= end ? 1.0 : 0.0;
        }
        double progress = Math.clamp((scale - start) / (end - start), 0.0, 1.0);
        return progress * progress * (3.0 - (2.0 * progress));
    }

    private static Color interpolateColor(Color start, Color end, double progress) {
        double clampedProgress = Math.clamp(progress, 0.0, 1.0);
        int red = (int) Math.round(interpolate(start.getRed(), end.getRed(), clampedProgress));
        int green = (int) Math.round(interpolate(start.getGreen(), end.getGreen(), clampedProgress));
        int blue = (int) Math.round(interpolate(start.getBlue(), end.getBlue(), clampedProgress));
        int alpha = (int) Math.round(interpolate(start.getAlpha(), end.getAlpha(), clampedProgress));
        return new Color(red, green, blue, alpha);
    }

    static GeneralPath createCornerBrackets(double x, double y, double radius, double bracketLength) {
        GeneralPath brackets = new GeneralPath();
        brackets.moveTo(x - radius + bracketLength, y - radius);
        brackets.lineTo(x - radius, y - radius);
        brackets.lineTo(x - radius, y - radius + bracketLength);
        brackets.moveTo(x + radius - bracketLength, y - radius);
        brackets.lineTo(x + radius, y - radius);
        brackets.lineTo(x + radius, y - radius + bracketLength);
        brackets.moveTo(x + radius, y + radius - bracketLength);
        brackets.lineTo(x + radius, y + radius);
        brackets.lineTo(x + radius - bracketLength, y + radius);
        brackets.moveTo(x - radius + bracketLength, y + radius);
        brackets.lineTo(x - radius, y + radius);
        brackets.lineTo(x - radius, y + radius - bracketLength);
        return brackets;
    }

    @SuppressWarnings("removal")
    private static Color getSpectralColor(@Nullable StarType star) {
        if (star == null) {
            return new Color(210, 220, 225);
        }
        return switch (star.getSpectralClass()) {
            case StarType.SPECTRAL_O -> new Color(145, 170, 255);
            case StarType.SPECTRAL_B -> new Color(170, 195, 255);
            case StarType.SPECTRAL_A -> new Color(210, 222, 255);
            case StarType.SPECTRAL_F -> new Color(242, 245, 255);
            case StarType.SPECTRAL_G -> new Color(255, 235, 175);
            case StarType.SPECTRAL_K -> new Color(255, 190, 120);
            case StarType.SPECTRAL_M -> new Color(255, 132, 92);
            case StarType.SPECTRAL_L -> new Color(205, 105, 72);
            case StarType.SPECTRAL_T -> new Color(135, 165, 190);
            case StarType.SPECTRAL_Y -> new Color(150, 145, 125);
            case StarType.SPECTRAL_D -> new Color(225, 235, 255);
            default -> new Color(205, 215, 220);
        };
    }

    @SuppressWarnings("removal")
    private static double getLuminosityClassVisualScale(@Nullable StarType star) {
        if ((star == null) || (star.getLuminosity() == null)) {
            return 1.0;
        }
        return switch (star.getLuminosity()) {
            case StarType.LUM_0 -> 1.42;
            case StarType.LUM_IA -> 1.4;
            case StarType.LUM_IAB, StarType.LUM_I -> 1.37;
            case StarType.LUM_IB -> 1.35;
            case StarType.LUM_II_EVOLVED, StarType.LUM_II -> 1.25;
            case StarType.LUM_III_EVOLVED, StarType.LUM_III -> 1.16;
            case StarType.LUM_IV_EVOLVED, StarType.LUM_IV -> 1.08;
            case StarType.LUM_V_EVOLVED, StarType.LUM_V -> 1.0;
            case StarType.LUM_VI -> 0.86;
            case StarType.LUM_VI_PLUS, StarType.LUM_VII -> 0.75;
            default -> 1.0;
        };
    }


    private static double getAmbientWave(double elapsedSeconds, int stableHash, int salt,
          double minimumPeriodSeconds, double maximumPeriodSeconds) {
        double periodSeconds = interpolate(minimumPeriodSeconds, maximumPeriodSeconds,
              getStableUnit(stableHash, salt));
        double phaseOffset = getStableUnit(stableHash, salt ^ 0x9e3779b9) * FULL_CIRCLE_RADIANS;
        return Math.sin((elapsedSeconds / periodSeconds * FULL_CIRCLE_RADIANS) + phaseOffset);
    }

    private static double getStableUnit(int stableHash, int salt) {
        int mixedHash = stableHash ^ salt;
        mixedHash ^= mixedHash >>> 16;
        mixedHash *= 0x7feb352d;
        mixedHash ^= mixedHash >>> 15;
        mixedHash *= 0x846ca68b;
        mixedHash ^= mixedHash >>> 16;
        return Integer.toUnsignedLong(mixedHash) / 4_294_967_296.0;
    }

    private static int getStableHash(@Nullable String stableId) {
        return stableId == null ? 0 : stableId.hashCode();
    }

    private static double fractionalPart(double value) {
        return value - Math.floor(value);
    }

    private static int scaleAlpha(int baseAlpha, double scale) {
        return Math.clamp((int) Math.round(baseAlpha * scale), 0, 255);
    }

    private static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
    }

    private static Color brighten(Color color) {
        return new Color((color.getRed() + 255) / 2, (color.getGreen() + 255) / 2,
              (color.getBlue() + 255) / 2);
    }

    private void drawMapBackground(Graphics2D graphics, int width, int height) {
        graphics.setPaint(MAP_BACKGROUND_TOP);
        graphics.fillRect(0, 0, width, height);

        double spacing = getGridSpacing(conf.scale);
        double left = scr2mapX(0);
        double right = scr2mapX(width);
        double bottom = scr2mapY(height);
        double top = scr2mapY(0);
        long firstColumn = (long) Math.ceil(left / spacing);
        long lastColumn = (long) Math.floor(right / spacing);
        long firstRow = (long) Math.ceil(bottom / spacing);
        long lastRow = (long) Math.floor(top / spacing);

        Stroke oldStroke = graphics.getStroke();
        graphics.setStroke(new BasicStroke(1.0f));
        for (long column = firstColumn; column <= lastColumn; column++) {
            graphics.setPaint((Math.floorMod(column, 5) == 0) ? MAP_GRID_MAJOR : MAP_GRID_MINOR);
            double x = map2scrX(column * spacing);
            graphics.draw(new Line2D.Double(x, 0, x, height));
        }
        for (long row = firstRow; row <= lastRow; row++) {
            graphics.setPaint((Math.floorMod(row, 5) == 0) ? MAP_GRID_MAJOR : MAP_GRID_MINOR);
            double y = map2scrY(row * spacing);
            graphics.draw(new Line2D.Double(0, y, width, y));
        }
        graphics.setStroke(oldStroke);
    }

    private static double getGridSpacing(double scale) {
        double targetSpacing = GRID_TARGET_SPACING / Math.max(scale, 0.0001);
        double magnitude = Math.pow(10, Math.floor(Math.log10(targetSpacing)));
        double normalizedSpacing = targetSpacing / magnitude;
        if (normalizedSpacing <= 2) {
            return 2 * magnitude;
        } else if (normalizedSpacing <= 5) {
            return 5 * magnitude;
        }
        return 10 * magnitude;
    }

    static NavigationInstrumentLayout createNavigationInstrumentLayout(
          int viewportWidth, int viewportHeight, double mapScale) {
        int margin = Math.max(1, UIUtil.scaleForGUI(NAVIGATION_INSTRUMENT_MARGIN));
        int instrumentWidth = Math.max(1, UIUtil.scaleForGUI(NAVIGATION_INSTRUMENT_WIDTH));
        int instrumentHeight = Math.max(1, UIUtil.scaleForGUI(NAVIGATION_INSTRUMENT_HEIGHT));
        if (!Double.isFinite(mapScale) || (mapScale <= 0.0)
              || (viewportWidth < instrumentWidth + (2 * margin))
              || (viewportHeight < instrumentHeight + (2 * margin))) {
            return NavigationInstrumentLayout.hidden();
        }

        double x = margin;
        double y = viewportHeight - margin - instrumentHeight;
        double barStartX = x + UIUtil.scaleForGUI(NAVIGATION_SCALE_BAR_INSET);
        double barPixelWidth = Math.max(1, UIUtil.scaleForGUI(NAVIGATION_SCALE_BAR_WIDTH));
        double distanceLy = barPixelWidth / mapScale;

        return new NavigationInstrumentLayout(true, x, y, instrumentWidth, instrumentHeight,
              x + UIUtil.scaleForGUI(NAVIGATION_COMPASS_CENTER_X),
              y + UIUtil.scaleForGUI(NAVIGATION_COMPASS_CENTER_Y),
              Math.max(1, UIUtil.scaleForGUI(NAVIGATION_COMPASS_RADIUS)),
              barStartX, barStartX + barPixelWidth,
              y + UIUtil.scaleForGUI(NAVIGATION_SCALE_BAR_Y), distanceLy);
    }

    static void drawNavigationInstrument(Graphics2D graphics, NavigationInstrumentLayout layout) {
        if (!layout.visible()) {
            return;
        }

        Graphics2D instrumentGraphics = (Graphics2D) graphics.create();
        try {
            instrumentGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                  RenderingHints.VALUE_ANTIALIAS_ON);
            instrumentGraphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                  RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            drawNavigationCompass(instrumentGraphics, layout);
            drawNavigationScale(instrumentGraphics, layout);
        } finally {
            instrumentGraphics.dispose();
        }
    }

    private static void drawNavigationCompass(Graphics2D graphics, NavigationInstrumentLayout layout) {
        double centerX = layout.compassCenterX();
        double centerY = layout.compassCenterY();
        double radius = layout.compassRadius();
        float lineWidth = Math.max(1.0f, UIUtil.scaleForGUI(1));
        double shadowOffset = Math.max(1, UIUtil.scaleForGUI(1));

        graphics.setStroke(new BasicStroke(lineWidth, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
        graphics.setPaint(NAVIGATION_INSTRUMENT_SHADOW);
        graphics.draw(new Line2D.Double(centerX - radius + shadowOffset, centerY + shadowOffset,
              centerX + radius + shadowOffset, centerY + shadowOffset));
        graphics.draw(new Line2D.Double(centerX + shadowOffset, centerY - radius + shadowOffset,
              centerX + shadowOffset, centerY + radius + shadowOffset));
        graphics.setPaint(LAYER_CONTROL_BUTTON_ICON);
        graphics.draw(new Line2D.Double(centerX - radius, centerY, centerX + radius, centerY));
        graphics.draw(new Line2D.Double(centerX, centerY - radius, centerX, centerY + radius));

        double pointerSize = Math.max(3, UIUtil.scaleForGUI(4));
        GeneralPath pointers = new GeneralPath();
        pointers.moveTo(centerX, centerY - radius);
        pointers.lineTo(centerX - pointerSize, centerY - radius + (pointerSize * 1.6));
        pointers.lineTo(centerX + pointerSize, centerY - radius + (pointerSize * 1.6));
        pointers.closePath();
        pointers.moveTo(centerX, centerY + radius);
        pointers.lineTo(centerX - pointerSize, centerY + radius - (pointerSize * 1.6));
        pointers.lineTo(centerX + pointerSize, centerY + radius - (pointerSize * 1.6));
        pointers.closePath();
        pointers.moveTo(centerX - radius, centerY);
        pointers.lineTo(centerX - radius + (pointerSize * 1.6), centerY - pointerSize);
        pointers.lineTo(centerX - radius + (pointerSize * 1.6), centerY + pointerSize);
        pointers.closePath();
        pointers.moveTo(centerX + radius, centerY);
        pointers.lineTo(centerX + radius - (pointerSize * 1.6), centerY - pointerSize);
        pointers.lineTo(centerX + radius - (pointerSize * 1.6), centerY + pointerSize);
        pointers.closePath();
        graphics.fill(pointers);

        double centerMarkerRadius = Math.max(1.5, UIUtil.scaleForGUI(2));
        graphics.setPaint(LAYER_CONTROL_TEXT);
        graphics.fill(new Ellipse2D.Double(centerX - centerMarkerRadius, centerY - centerMarkerRadius,
              centerMarkerRadius * 2.0, centerMarkerRadius * 2.0));

        Font baseFont = ObjectUtility.nonNull(UIManager.getFont("Label.font"), graphics.getFont());
        float fontSize = Math.max(UIUtil.scaleForGUI(9), baseFont.getSize2D() * 0.78f);
        graphics.setFont(baseFont.deriveFont(Font.BOLD, fontSize));
        FontMetrics metrics = graphics.getFontMetrics();
        double labelGap = Math.max(4, UIUtil.scaleForGUI(7));
        double horizontalBaseline = centerY + ((metrics.getAscent() - metrics.getDescent()) / 2.0);
        drawCenteredNavigationText(graphics, layout.corewardLabel(), centerX,
              centerY - radius - labelGap, LAYER_CONTROL_BUTTON_ICON);
        drawCenteredNavigationText(graphics, layout.rimwardLabel(), centerX,
              centerY + radius + labelGap + metrics.getAscent(), LAYER_CONTROL_TEXT);
        drawRightAlignedNavigationText(graphics, layout.antiSpinwardLabel(),
              centerX - radius - labelGap, horizontalBaseline, LAYER_CONTROL_TEXT);
        drawNavigationText(graphics, layout.spinwardLabel(), centerX + radius + labelGap,
              horizontalBaseline, LAYER_CONTROL_TEXT);
    }

    private static void drawNavigationScale(Graphics2D graphics, NavigationInstrumentLayout layout) {
        Font baseFont = ObjectUtility.nonNull(UIManager.getFont("Label.font"), graphics.getFont());
        float headingFontSize = Math.max(UIUtil.scaleForGUI(9), baseFont.getSize2D() * 0.78f);
        graphics.setFont(baseFont.deriveFont(Font.BOLD, headingFontSize));
        double headingBaseline = layout.scaleBarY() - Math.max(7, UIUtil.scaleForGUI(9));
        drawNavigationText(graphics, MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.navigation.distance.text"), layout.scaleBarStartX(), headingBaseline,
              MAP_LEGEND_MUTED_TEXT);

        float lineWidth = Math.max(1.0f, UIUtil.scaleForGUI(1));
        double tickRadius = Math.max(3, UIUtil.scaleForGUI(4));
        graphics.setStroke(new BasicStroke(lineWidth + Math.max(1.0f, UIUtil.scaleForGUI(2)),
              BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        graphics.setPaint(NAVIGATION_INSTRUMENT_SHADOW);
        graphics.draw(new Line2D.Double(layout.scaleBarStartX(), layout.scaleBarY(),
              layout.scaleBarEndX(), layout.scaleBarY()));
        graphics.setStroke(new BasicStroke(lineWidth, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        graphics.setPaint(LAYER_CONTROL_BUTTON_ICON);
        graphics.draw(new Line2D.Double(layout.scaleBarStartX(), layout.scaleBarY(),
              layout.scaleBarEndX(), layout.scaleBarY()));
        graphics.draw(new Line2D.Double(layout.scaleBarStartX(), layout.scaleBarY() - tickRadius,
              layout.scaleBarStartX(), layout.scaleBarY() + tickRadius));
        graphics.draw(new Line2D.Double(layout.scaleBarEndX(), layout.scaleBarY() - tickRadius,
              layout.scaleBarEndX(), layout.scaleBarY() + tickRadius));

        graphics.setFont(baseFont.deriveFont(Font.PLAIN, headingFontSize));
        FontMetrics metrics = graphics.getFontMetrics();
        double valueBaseline = layout.scaleBarY() + metrics.getAscent() + Math.max(2, UIUtil.scaleForGUI(3));
        drawCenteredNavigationText(graphics, "0", layout.scaleBarStartX(), valueBaseline,
              MAP_LEGEND_MUTED_TEXT);
        drawCenteredNavigationText(graphics, layout.distanceLabel(), layout.scaleBarEndX(), valueBaseline,
              LAYER_CONTROL_TEXT);
    }

    private static void drawCenteredNavigationText(
          Graphics2D graphics, String text, double centerX, double baseline, Color color) {
        double x = centerX - (graphics.getFontMetrics().stringWidth(text) / 2.0);
        drawNavigationText(graphics, text, x, baseline, color);
    }

    private static void drawRightAlignedNavigationText(
          Graphics2D graphics, String text, double rightX, double baseline, Color color) {
        double x = rightX - graphics.getFontMetrics().stringWidth(text);
        drawNavigationText(graphics, text, x, baseline, color);
    }

    private static void drawNavigationText(
          Graphics2D graphics, String text, double x, double baseline, Color color) {
        double shadowOffset = Math.max(1, UIUtil.scaleForGUI(1));
        graphics.setPaint(NAVIGATION_INSTRUMENT_SHADOW);
        graphics.drawString(text, (float) (x + shadowOffset), (float) (baseline + shadowOffset));
        graphics.setPaint(color);
        graphics.drawString(text, (float) x, (float) baseline);
    }

    record NavigationInstrumentLayout(
          boolean visible,
          double x,
          double y,
          double width,
          double height,
          double compassCenterX,
          double compassCenterY,
          double compassRadius,
          double scaleBarStartX,
          double scaleBarEndX,
          double scaleBarY,
                    double distanceLy) {

                static NavigationInstrumentLayout hidden() {
            return new NavigationInstrumentLayout(false, 0.0, 0.0, 0.0, 0.0,
                                    0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        }

        Rectangle2D.Double bounds() {
            return new Rectangle2D.Double(x, y, width, height);
        }

        double scaleBarPixelWidth() {
            return scaleBarEndX - scaleBarStartX;
        }

        String corewardLabel() {
            return MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.navigation.coreward.text");
        }

        String rimwardLabel() {
            return MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.navigation.rimward.text");
        }

        String antiSpinwardLabel() {
            return MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.navigation.antiSpinward.text");
        }

        String spinwardLabel() {
            return MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.navigation.spinward.text");
        }

        String distanceLabel() {
            BigDecimal exactDistance = BigDecimal.valueOf(distanceLy);
            BigDecimal displayedDistance = exactDistance.round(NAVIGATION_DISTANCE_FORMAT).stripTrailingZeros();
            String approximationMarker = displayedDistance.compareTo(exactDistance) == 0 ? "" : "~";
            return MHQInternationalization.getFormattedTextAt(RESOURCE_BUNDLE, "map.navigation.distance.format", approximationMarker,
                displayedDistance.toPlainString());
        }

    }

    /**
     * Computes the map-coordinate from the screen coordinate system
     */
    double scr2mapX(double x) {
        return (x - getMapViewportWidth() / 2.0) / conf.scale - conf.centerX;
    }

    double map2scrX(double x) {
        return getMapViewportWidth() / 2.0 + (x + conf.centerX) * conf.scale;
    }

    double scr2mapY(double y) {
        return (getMapViewportHeight() / 2.0 - y) / conf.scale + conf.centerY;
    }

    double map2scrY(double y) {
        return getMapViewportHeight() / 2.0 - (y - conf.centerY) * conf.scale;
    }

    /**
     * The map canvas normally fills this panel, but the image export resizes only the canvas, so every projection
     * must use the canvas size to stay aligned with the layers it paints.
     */
    private int getMapViewportWidth() {
        return (mapPanel == null) ? getWidth() : mapPanel.getWidth();
    }

    private int getMapViewportHeight() {
        return (mapPanel == null) ? getHeight() : mapPanel.getHeight();
    }

    /** The view the map canvas paints its territory, background and culling bounds from. */
    RenderViewKey getMapCanvasViewKey(double pixelScale) {
        return RenderViewKey.create(getMapViewportWidth(), getMapViewportHeight(), conf.centerX, conf.centerY,
              conf.scale, pixelScale);
    }

    /** Renders the map into a square image centered on the current view, at the current zoom. */
    private BufferedImage renderStarMapImage(int imageSize) {
        BufferedImage image = new BufferedImage(imageSize, imageSize, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            withExportCanvas(imageSize, () -> mapPanel.print(graphics));
        } finally {
            graphics.dispose();
        }
        return image;
    }

    /**
     * Enlarges only the map canvas to a square of the given size, keeping the camera where it is, runs the export
     * painting, then restores the canvas.
     */
    void withExportCanvas(int imageSize, Runnable exportPainter) {
        Dimension originalSize = mapPanel.getSize();
        try {
            prepareStaticCartography();
            clearRenderLayerCaches();
            mapPanel.setSize(imageSize, imageSize);
            exportPainter.run();
        } finally {
            mapPanel.setSize(originalSize);
            clearRenderLayerCaches();
            mapPanel.repaint();
        }
    }

    private AffineTransform getMap2ScrTransform() {
        AffineTransform transform = new AffineTransform();
        transform.translate(getMapViewportWidth() / 2.0, getMapViewportHeight() / 2.0);
        transform.scale(conf.scale, -conf.scale);
        transform.translate(conf.centerX, -conf.centerY);
        return transform;
    }

    MapCenter getMapCenter() {
        return new MapCenter(-conf.centerX, conf.centerY);
    }

        JPopupMenu createNavigationActionsMenu(PlanetarySystem target) {
          JPopupMenu menu = new JPopupMenu();
          menu.add(createRoutePlanningMenuItem("map.route.plotHere", target != null,
              () -> routePlanningHandler.plotRoute(target)));
          menu.add(createRoutePlanningMenuItem("map.route.appendWaypoint", target != null,
              () -> routePlanningHandler.appendWaypoint(target)));
          menu.add(createRoutePlanningMenuItem("map.route.trimHere", target != null && routePlanningHandler.canTrimRouteAt(target),
              () -> routePlanningHandler.trimRouteAt(target)));
          menu.add(createRoutePlanningMenuItem("map.route.removeWaypoint", target != null && routePlanningHandler.isRequestedWaypoint(target),
              () -> routePlanningHandler.removeWaypoint(target)));
          menu.add(createRoutePlanningMenuItem("map.route.clear", routePlanningHandler.hasPlannedRoute(),
              routePlanningHandler::clearPlannedRoute));
          menu.addSeparator();
          JMenuItem cancel = new JMenuItem(MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.context.cancelTrip.text"));
          cancel.setEnabled(routePlanningHandler.hasActiveTrip());
          cancel.addActionListener(event -> routePlanningHandler.cancelCurrentTrip());
          menu.add(cancel);
          menu.addSeparator();
          javax.swing.JCheckBoxMenuItem measure = new javax.swing.JCheckBoxMenuItem(
              MHQInternationalization.getTextAt(RESOURCE_BUNDLE, "map.overlay.measure.text"), measurementState.enabled());
          measure.addActionListener(event -> {
            stopMeasuring();
            if (measure.isSelected()) {
                measurementState = MeasurementState.active();
                optMeasureDistance.setSelected(true);
            }
            repaint();
          });
          menu.add(measure);
          return menu;
        }

        boolean handleNavigationClick(PlanetarySystem target, int modifiers, int clickCount) {
        MeasurementClick click = measurementState.click(target);
        if (click.consumed()) {
            measurementState = click.state();
            measurementHoverSystem = null;
            refreshMeasurementAssessment();
            repaint();
            return true;
        }
        if (target != null && clickCount < 2) {
            if ((modifiers & java.awt.event.InputEvent.ALT_DOWN_MASK) != 0) {
                routePlanningHandler.plotRoute(target);
                return true;
            }
            if ((modifiers & java.awt.event.InputEvent.SHIFT_DOWN_MASK) != 0) {
                routePlanningHandler.appendWaypoint(target);
                return true;
            }
        }
        return false;
    }

    private static void drawRechargeStationMarker(Graphics2D graphics, SystemMarkerLayout layout, int stations) {
        double unit = UIUtil.scaleForGUI(1);
        double left = layout.centerX() - 5 * unit;
        double top = layout.centerY() + layout.externalOrbitRadius() + 5 * unit;
        graphics.setColor(new Color(0x07101B));
        graphics.fill(new Rectangle2D.Double(left, top, 10 * unit, 6 * unit));
        graphics.setColor(new Color(0x80DED0));
        graphics.setStroke(new BasicStroke((float) unit));
        graphics.draw(new Rectangle2D.Double(left, top, 10 * unit, 6 * unit));
        graphics.draw(new Line2D.Double(left + 10 * unit, top + 2 * unit,
              left + 10 * unit, top + 4 * unit));
        for (int station = 0; station < stations; station++) {
            graphics.fill(new Rectangle2D.Double(left + (2 + station * 4) * unit,
                  top + 2 * unit, 2 * unit, 2 * unit));
        }
    }

    void restoreMapCenter(MapCenter center) {
        cancelZoomAnimation();
        conf.centerX = -center.x();
        conf.centerY = center.y();
        repaint();
    }

    public void setSelectedSystem(PlanetarySystem p) {
        selectSystem(p, true);
        if (conf.scale < 4.0) {
            conf.scale = 4.0;
        }
        center(selectedSystem);
        repaint();
    }

    /**
     * Selects and centers the campaign's current system without changing the proposed route.
     */
    public void centerOnCurrentSystem() {
        PlanetarySystem currentSystem = campaign == null ? null : campaign.getCurrentSystem();
        if (currentSystem == null) {
            return;
        }

        selectSystem(currentSystem, true);
        center(currentSystem);
        notifyListeners();
    }

    static final class MapPointerGesture {
        private Point pressPoint;
        private Point lastDragPoint;
        private boolean dragging;

        void press(Point point) {
            pressPoint = new Point(point);
            lastDragPoint = new Point(point);
            dragging = false;
        }

        Point drag(Point point) {
            if (pressPoint == null) {
                return null;
            }
            dragging |= exceedsDragThreshold(point);
            if (!dragging) {
                return null;
            }
            Point delta = new Point(point.x - lastDragPoint.x, point.y - lastDragPoint.y);
            lastDragPoint = new Point(point);
            return delta;
        }

        boolean release(Point point) {
            boolean click = (pressPoint != null) && !dragging && !exceedsDragThreshold(point);
            pressPoint = null;
            lastDragPoint = null;
            dragging = false;
            return click;
        }

        private boolean exceedsDragThreshold(Point point) {
            int threshold = UIUtil.scaleForGUI(5);
            return pressPoint.distanceSq(point) > (double) threshold * threshold;
        }
    }

    private static boolean isSystemEmpty(PlanetarySystem system, LocalDate date) {
        Set<Faction> factions = system.getFactionSet(date);
        if ((null == factions) || factions.isEmpty()) {
            return true;
        }

        return factions.stream()
                     .allMatch(faction -> faction.is(FactionTag.ABANDONED));
    }

    private boolean isSystemVisible(PlanetarySystem system, boolean hideEmpty) {
          SystemRenderData renderData = hideEmpty
              ? getPreparedSystemRenderData(campaign.getLocalDate()).get(system.getId())
              : null;
          return isSystemVisible(system, hideEmpty, renderData);
        }

        private boolean isSystemVisible(PlanetarySystem system, boolean hideEmpty,
            @Nullable SystemRenderData renderData) {
        if (null == system) {
            return false;
        }
        // The current planet and the selected one are always visible
        if (system.equals(campaign.getCurrentSystem()) || system.equals(selectedSystem)) {
            return true;
        }
        // viewport check
        double x = system.getX();
        double y = system.getY();
        if ((x < minX) || (x > maxX) || (y < minY) || (y > maxY)) {
            return false;
        }
        if (hideEmpty) {
            // Empty systems stay selectable while on a route, since the map still draws them as waypoints
            boolean systemEmpty = (renderData == null) || renderData.empty();
            return shouldRenderSystem(true, systemEmpty, false,
                  isOnRoute(system, jumpPath, getActiveJumpPath()));
        }
        return true;
    }

    static boolean isOnRoute(PlanetarySystem system, @Nullable JumpPath proposedPath,
          @Nullable JumpPath activePath) {
        return ((proposedPath != null) && proposedPath.contains(system))
              || ((activePath != null) && activePath.contains(system));
    }

    /**
     * Activate and Center
     */
    private void center(PlanetarySystem p) {
        if (p == null) {
            return;
        }
        cancelZoomAnimation();
        conf.centerX = -p.getX();
        conf.centerY = p.getY();
        repaint();
    }

    private void zoom(double percent, Point pos) {
        boolean animating = zoomAnimationTimer.isRunning();
        double baseScale = animating ? zoomAnimationTargetScale : conf.scale;
        double requestedScale = baseScale * percent;
        if (!Double.isFinite(percent) || (percent <= 0) || !Double.isFinite(requestedScale)
              || (requestedScale <= 0)) {
            return;
        }
        double newScale = boundedMapScale(requestedScale);
        if (Double.doubleToLongBits(newScale) == Double.doubleToLongBits(baseScale)) {
            return;
        }
        zoomInteractionActive = true;
        zoomSettlingTimer.restart();

        int width = getWidth();
        int height = getHeight();
        int anchorX = width / 2;
        int anchorY = height / 2;
        if ((pos != null) && (pos.x >= 0) && (pos.x < width) && (pos.y >= 0) && (pos.y < height)) {
            anchorX = pos.x;
            anchorY = pos.y;
        }

        zoomAnchorScreenX = anchorX;
        zoomAnchorScreenY = anchorY;
        zoomAnchorMapX = scr2mapX(anchorX);
        zoomAnchorMapY = scr2mapY(anchorY);
        zoomAnimationStartScale = conf.scale;
        zoomAnimationTargetScale = newScale;
        zoomAnimationStartTime = System.nanoTime();
        if (!isShowing() || systemDiveAnimationTimer.isRunning()) {
            zoomAnimationTimer.stop();
            applyZoomScale(newScale);
            repaint();
            return;
        }
        zoomAnimationTimer.restart();
        repaint();
    }

    private void updateZoomAnimation() {
        double progress = getAnimationProgress(System.nanoTime(), zoomAnimationStartTime,
              ZOOM_ANIMATION_DURATION_NS);
        applyZoomScale(zoomAnimationFrameScale(zoomAnimationStartScale, zoomAnimationTargetScale, progress));
        if (progress >= 1.0) {
            zoomAnimationTimer.stop();
        }
        zoomSettlingTimer.restart();
        repaint();
    }

    /** Interpolates zoom geometrically with an ease-out, so each wheel step feels equally fast at any scale. */
    static double zoomAnimationFrameScale(double startScale, double targetScale, double progress) {
        if (progress >= 1.0) {
            return targetScale;
        }
        double eased = 1.0 - Math.pow(1.0 - Math.clamp(progress, 0.0, 1.0), 3.0);
        return Math.exp(interpolate(Math.log(startScale), Math.log(targetScale), eased));
    }

    private void applyZoomScale(double scale) {
        conf.scale = scale;
        conf.centerX = zoomCenterX(scale);
        conf.centerY = zoomCenterY(scale);
    }

    private double zoomCenterX(double scale) {
        return (zoomAnchorScreenX - getMapViewportWidth() / 2.0) / scale - zoomAnchorMapX;
    }

    private double zoomCenterY(double scale) {
        return zoomAnchorMapY - (getMapViewportHeight() / 2.0 - zoomAnchorScreenY) / scale;
    }

    private void cancelZoomAnimation() {
        zoomAnimationTimer.stop();
    }

    /** Returns where the camera is heading, so tiles for the destination are prepared during the animation. */
    private MapTileLayer.Camera getCameraDestination(double pixelScale, MapTileLayer.Camera current) {
        double scale;
        double centerX;
        double centerY;
        if (systemDiveAnimationTimer.isRunning()) {
            scale = systemDiveTargetScale;
            centerX = systemDiveTargetCenterX;
            centerY = systemDiveTargetCenterY;
        } else if (zoomAnimationTimer.isRunning()) {
            scale = zoomAnimationTargetScale;
            centerX = zoomCenterX(scale);
            centerY = zoomCenterY(scale);
        } else {
            return current;
        }
        double unit = scale * pixelScale;
        return MapTileLayer.Camera.of(mapPanel.getWidth(), mapPanel.getHeight(),
              snapToDevicePixel(centerX, unit, pixelScale * mapPanel.getWidth() / 2.0),
              snapToDevicePixel(centerY, unit, pixelScale * mapPanel.getHeight() / 2.0), scale, pixelScale);
    }

    void startSystemDive(PlanetarySystem target, Runnable completion) {
        if ((target == null) || systemDiveAnimationTimer.isRunning()) {
            return;
        }

        changeSelectedSystem(target);
        if (!isShowing() || (getWidth() <= 0) || (getHeight() <= 0)) {
            systemDiveReturnFrame = null;
            conf.scale = Math.max(conf.scale, 4.0);
            center(target);
            completion.run();
            return;
        }

        systemDiveTarget = target;
        systemDiveReturnFrame = new SystemDiveFrame(conf.centerX, conf.centerY, conf.scale);
        systemDiveReturning = false;
        systemDiveCompletion = Objects.requireNonNull(completion);
        systemDiveStartCenterX = conf.centerX;
        systemDiveStartCenterY = conf.centerY;
        systemDiveStartScale = conf.scale;
        systemDiveTargetCenterX = -target.getX();
        systemDiveTargetCenterY = target.getY();
        systemDiveTargetScale = Math.max(systemDiveStartScale,
              Math.min(SYSTEM_DIVE_MAXIMUM_TARGET_SCALE,
                    Math.max(SYSTEM_DIVE_MINIMUM_TARGET_SCALE, systemDiveStartScale * 3.0)));
        systemDiveAnimationProgress = 0.0;
        systemDiveAnimationStartTime = System.nanoTime();
        systemDiveAnimationTimer.restart();
    }

    void startSystemReturn() {
        if ((systemDiveReturnFrame == null) || systemDiveAnimationTimer.isRunning()) {
            return;
        }
        if (!isShowing() || (getWidth() <= 0) || (getHeight() <= 0)) {
            applySystemDiveFrame(systemDiveReturnFrame);
            clearSystemDiveReturn();
            repaint();
            return;
        }

        systemDiveStartCenterX = conf.centerX;
        systemDiveStartCenterY = conf.centerY;
        systemDiveStartScale = conf.scale;
        systemDiveTargetCenterX = systemDiveReturnFrame.centerX();
        systemDiveTargetCenterY = systemDiveReturnFrame.centerY();
        systemDiveTargetScale = systemDiveReturnFrame.scale();
        systemDiveReturning = true;
        systemDiveCompletion = null;
        systemDiveAnimationProgress = 0.0;
        systemDiveAnimationStartTime = System.nanoTime();
        systemDiveAnimationTimer.restart();
    }

    private void updateSystemDiveAnimation() {
        systemDiveAnimationProgress = getAnimationProgress(System.nanoTime(), systemDiveAnimationStartTime,
              SYSTEM_DIVE_ANIMATION_DURATION_NS);
          SystemDiveFrame frame = calculateSystemDiveFrame(systemDiveStartCenterX, systemDiveStartCenterY,
              systemDiveStartScale, systemDiveTargetCenterX, systemDiveTargetCenterY, systemDiveTargetScale,
              systemDiveAnimationProgress);
                applySystemDiveFrame(frame);
        repaint();

        if (systemDiveAnimationProgress >= 1.0) {
            systemDiveAnimationTimer.stop();
            Runnable completion = systemDiveCompletion;
            systemDiveCompletion = null;
            if (systemDiveReturning) {
                clearSystemDiveReturn();
            } else if (completion != null) {
                completion.run();
            }
        }
    }

    private void applySystemDiveFrame(SystemDiveFrame frame) {
        cancelZoomAnimation();
        conf.centerX = frame.centerX();
        conf.centerY = frame.centerY();
        conf.scale = frame.scale();
    }

    private void clearSystemDiveReturn() {
        systemDiveReturnFrame = null;
        systemDiveTarget = null;
        systemDiveReturning = false;
    }

    static SystemDiveFrame calculateSystemDiveFrame(double startCenterX, double startCenterY, double startScale,
          double targetCenterX, double targetCenterY, double targetScale, double progress) {
        double easedProgress = easeInOutCubic(progress);
        return new SystemDiveFrame(
              interpolate(startCenterX, targetCenterX, easedProgress),
              interpolate(startCenterY, targetCenterY, easedProgress),
              Math.exp(interpolate(Math.log(startScale), Math.log(targetScale), easedProgress)));
    }

    private void suspendSystemDiveAnimation() {
        systemDiveAnimationTimer.stop();
        systemDiveCompletion = null;
        systemDiveReturning = false;
        systemDiveAnimationProgress = 1.0;
    }

    private void drawSystemDiveOverlay(Graphics2D graphics, int width, int height) {
        if (!systemDiveAnimationTimer.isRunning() || (systemDiveTarget == null)) {
            return;
        }

          double overlayAnimationProgress = systemDiveReturning
              ? 1.0 - systemDiveAnimationProgress
              : systemDiveAnimationProgress;
          double apertureProgress = Math.clamp((overlayAnimationProgress - 0.42) / 0.58, 0.0, 1.0);
        if (apertureProgress <= 0.0) {
            return;
        }

        double easedProgress = easeOutCubic(apertureProgress);
        Color spectralColor = getSpectralColor(systemDiveTarget.getStar());
        Point2D.Double center = new Point2D.Double(width / 2.0, height / 2.0);
        float radius = (float) interpolate(8.0, Math.hypot(width, height) * 0.72, easedProgress);
        Graphics2D overlayGraphics = (Graphics2D) graphics.create();
        try {
            int veilAlpha = (int) Math.round(215.0 * apertureProgress * apertureProgress);
            overlayGraphics.setColor(new Color(spectralColor.getRed() / 5, spectralColor.getGreen() / 5,
                  spectralColor.getBlue() / 5, veilAlpha));
            overlayGraphics.fillRect(0, 0, width, height);
            overlayGraphics.setPaint(new RadialGradientPaint(center, radius,
                  new float[] { 0.0f, 0.14f, 0.48f, 1.0f },
                  new Color[] {
                      withAlpha(Color.WHITE, scaleAlpha(250, apertureProgress)),
                      withAlpha(brighten(spectralColor), scaleAlpha(245, apertureProgress)),
                      withAlpha(spectralColor, scaleAlpha(185, apertureProgress)),
                      withAlpha(spectralColor, 0)
                  }));
            overlayGraphics.fillRect(0, 0, width, height);
        } finally {
            overlayGraphics.dispose();
        }
    }

    public PlanetarySystem getSelectedSystem() {
        return selectedSystem;
    }

    public JumpPath getJumpPath() {
        return jumpPath;
    }

    void setRoutePlanningHandler(RoutePlanningHandler routePlanningHandler) {
        this.routePlanningHandler = Objects.requireNonNull(routePlanningHandler);
    }

    void selectRouteTarget(PlanetarySystem target) {
        selectSystem(target, true);
        repaint();
    }

    public void changeSelectedSystem(PlanetarySystem p) {
        selectSystem(p, true);
        notifyListeners();
    }

    private void startProposedRouteAnimation() {
        proposedRouteAnimationDuration = proposedRouteDuration(jumpPath.size());
        proposedRouteAnimationStartTime = System.nanoTime();
        proposedRouteAnimationProgress = 0.0;
        proposedRouteAnimationTimer.restart();
    }

    static long proposedRouteDuration(int systemCount) {
        int legCount = Math.max(1, systemCount - 1);
        long legDuration = Math.max(PROPOSED_ROUTE_MIN_LEG_DURATION_NS,
              Math.round(PROPOSED_ROUTE_BASE_LEG_DURATION_NS / Math.sqrt(legCount)));
        return legCount * legDuration;
    }

    private void updateProposedRouteAnimation() {
        if (jumpPath.size() < 2) {
            stopProposedRouteAnimation();
            return;
        }

        long elapsedTime = System.nanoTime() - proposedRouteAnimationStartTime;
        proposedRouteAnimationProgress = Math.min(1.0,
              (double) elapsedTime / proposedRouteAnimationDuration);
        if (proposedRouteAnimationProgress >= 1.0) {
            stopProposedRouteAnimation();
        }
        repaint();
    }

    private void stopProposedRouteAnimation() {
        proposedRouteAnimationTimer.stop();
        proposedRouteAnimationProgress = 1.0;
    }

    private int getRevealedProposedRouteSystemCount() {
        if (jumpPath.isEmpty()) {
            return 0;
        }
        if (!proposedRouteAnimationTimer.isRunning()) {
            return jumpPath.size();
        }
        int legCount = jumpPath.size() - 1;
        int completedLegCount = Math.min(legCount,
              (int) Math.floor(proposedRouteAnimationProgress * legCount));
        return completedLegCount + 1;
    }

    private double getCurrentProposedRouteLegProgress() {
        int legCount = jumpPath.size() - 1;
        double routePosition = proposedRouteAnimationProgress * legCount;
        return easeOutCubic(routePosition - Math.floor(routePosition));
    }

    private void selectSystem(PlanetarySystem system, boolean animate) {
        boolean selectionChanged = !isSameSystem(selectedSystem, system);
        selectedSystem = system;
        if (!selectionChanged) {
            return;
        }

        if (optReachability.isSelected()) {
            refreshReachability();
        }

        if (animate && (system != null) && isDisplayable()) {
            selectionAnimationSystemId = system.getId();
            selectionAnimationStartTime = System.nanoTime();
            selectionAnimationProgress = 0.0;
            selectionAnimationTimer.restart();
            repaint();
        } else {
            stopSelectionAnimation();
        }
    }

    private void updateSelectionAnimation() {
        if (!isSelectionAnimationTarget(selectedSystem)) {
            stopSelectionAnimation();
            return;
        }

        long elapsedTime = System.nanoTime() - selectionAnimationStartTime;
        selectionAnimationProgress = Math.min(1.0, (double) elapsedTime / SELECTION_ANIMATION_DURATION_NS);
        if (selectionAnimationProgress >= 1.0) {
            stopSelectionAnimation();
        }
        repaint();
    }

    private void stopSelectionAnimation() {
        selectionAnimationTimer.stop();
        selectionAnimationSystemId = null;
        selectionAnimationProgress = 1.0;
    }

    private boolean isSelectionAnimationTarget(PlanetarySystem system) {
        return selectionAnimationTimer.isRunning() && (selectionAnimationSystemId != null) && (system != null)
              && selectionAnimationSystemId.equals(system.getId());
    }

    private static boolean isSameSystem(PlanetarySystem first, PlanetarySystem second) {
        if (first == second) {
            return true;
        }
        return (first != null) && (second != null) && first.getId().equals(second.getId());
    }

    /**
     * Return a planet color based on what the user has selected from the radio button options
     *
     * @param system PlanetarySystem object
     *
     * @return a Color
     */
    public Color getSystemColor(PlanetarySystem system) {
        return getSystemColor(system, getSelectedMapMode());
    }

    private Color getSystemColor(PlanetarySystem system, MapMode mapMode) {
        // color shading is from the Viridis color palettes
        long pop = system.getPopulation(campaign.getLocalDate());

        // if no population, then just return black no matter what we asked for
        if (pop == 0L) {
            return Color.BLACK;
        }

        SocioIndustrialData socio = system.getSocioIndustrial(campaign.getLocalDate());

        if (null != socio && (mapMode == MapMode.TECHNOLOGY)) {
            return switch (socio.tech) {
                case REGRESSED -> new Color(51, 51, 51);
                case F -> new Color(68, 1, 84);
                case D -> new Color(59, 82, 139);
                case C -> new Color(33, 144, 140);
                case B -> new Color(93, 200, 99);
                case A, ADVANCED -> new Color(253, 231, 37);
            };
        }
        if (null != socio && (mapMode == MapMode.INDUSTRY)) {
            return switch (socio.industry) {
                case F -> new Color(0, 0, 4);
                case D -> new Color(81, 18, 124);
                case C -> new Color(182, 54, 121);
                case B -> new Color(251, 136, 97);
                case A -> new Color(252, 253, 191);
            };
        }
        if (null != socio && (mapMode == MapMode.RAW_MATERIALS)) {
            return switch (socio.rawMaterials) {
                case F -> new Color(13, 8, 135);
                case D -> new Color(126, 3, 168);
                case C -> new Color(204, 70, 120);
                case B -> new Color(248, 148, 65);
                case A -> new Color(240, 249, 33);
            };
        }
        if (null != socio && (mapMode == MapMode.OUTPUT)) {
            return switch (socio.output) {
                case F -> new Color(0, 0, 4);
                case D -> new Color(86, 15, 110);
                case C -> new Color(187, 55, 84);
                case B -> new Color(249, 140, 10);
                case A -> new Color(252, 255, 164);
            };
        }
        if (null != socio && (mapMode == MapMode.AGRICULTURE)) {
            return switch (socio.agriculture) {
                case F -> new Color(0, 32, 77);
                case D -> new Color(66, 77, 107);
                case C -> new Color(124, 123, 120);
                case B -> new Color(188, 175, 111);
                case A -> new Color(255, 234, 70);
            };
        }

        if (mapMode == MapMode.POPULATION) {
            // numbers based roughly on deciles of population distribution in 2750
            if (pop >= 3000000000L) {
                return new Color(253, 231, 37);
            } else if (pop >= 1500000000L) {
                return new Color(180, 222, 44);
            } else if (pop >= 1000000000L) {
                return new Color(109, 205, 89);
            } else if (pop >= 500000000L) {
                return new Color(53, 183, 121);
            } else if (pop >= 300000000L) {
                return new Color(31, 158, 137);
            } else if (pop >= 200000000L) {
                return new Color(38, 130, 142);
            } else if (pop >= 100000000L) {
                return new Color(49, 104, 142);
            } else if (pop >= 25000000L) {
                return new Color(62, 74, 137);
            } else if (pop >= 1000000L) {
                return new Color(72, 40, 120);
            } else if (pop > 0L) {
                return new Color(68, 1, 84);
            } else {
                return Color.GRAY;
            }
        }

        if (mapMode == MapMode.HPG) {
            HPGRating hpg = system.getHPG(campaign.getLocalDate());
            if (null == hpg) {
                return Color.BLACK;
            }
            // use two shades of gray for C and D as this is pony express
            return switch (hpg) {
                case D -> new Color(84, 84, 84);
                case C -> new Color(168, 168, 168);
                case B -> new Color(222, 73, 104);
                case A -> new Color(252, 253, 191);
                default -> Color.BLACK;
            };
        }

        if (mapMode == MapMode.RECHARGE_STATIONS) {
            // use two shades of gray for C and D as this is pony express
            return switch (system.getNumberRechargeStations(campaign.getLocalDate())) {
                case 2 -> new Color(240, 249, 33);
                case 1 -> new Color(225, 100, 98);
                case 0 -> new Color(128, 128, 128);
                default -> Color.BLACK;
            };
        }

        if (mapMode == MapMode.ACADEMIES) {
            int academyCount = Math.clamp(system.getFilteredAcademies(campaign).size(), 0, 6);

            return switch (academyCount) {
                case 6 -> new Color(253, 231, 37);
                case 5 -> new Color(180, 222, 44);
                case 4 -> new Color(109, 205, 89);
                case 3 -> new Color(53, 183, 121);
                case 2 -> new Color(31, 158, 137);
                case 1 -> new Color(38, 130, 142);
                default -> Color.BLACK;
            };
        }

        if (mapMode == MapMode.HIRING_HALLS) {
            return switch (system.getHiringHallLevel(campaign.getLocalDate())) {
                case QUESTIONABLE -> new Color(187, 55, 84);
                case MINOR -> new Color(249, 140, 10);
                case STANDARD -> new Color(253, 231, 37);
                case GREAT -> new Color(93, 200, 99);
                default -> Color.BLACK;
            };
        }

        if (mapMode == MapMode.DISEASE_OUTBREAKS) {
            Set<InjuryType> diseases = getAllActiveDiseases(system.getId(), campaign.getLocalDate(), true);
            diseases.addAll(getAllActiveBioweapons(system.getId(), campaign.getLocalDate(), true));

            int diseaseCount = min(4, diseases.size());
            return switch (diseaseCount) {
                case 1 -> new Color(253, 231, 37);
                case 2 -> new Color(249, 140, 10);
                case 3 -> new Color(187, 55, 84);
                case 4 -> new Color(126, 3, 168);
                default -> Color.BLACK;
            };
        }

        return Color.GRAY;
    }

    public void setMapMode(MapMode mode) {
        selectMapMode(Objects.requireNonNull(mode));
        startMapModeAnimation(mode);
    }

    public MapMode getSelectedMapMode() {
        if (optTech.isSelected()) {
            return MapMode.TECHNOLOGY;
        }
        if (optIndustry.isSelected()) {
            return MapMode.INDUSTRY;
        }
        if (optRawMaterials.isSelected()) {
            return MapMode.RAW_MATERIALS;
        }
        if (optOutput.isSelected()) {
            return MapMode.OUTPUT;
        }
        if (optAgriculture.isSelected()) {
            return MapMode.AGRICULTURE;
        }
        if (optPopulation.isSelected()) {
            return MapMode.POPULATION;
        }
        if (optHPG.isSelected()) {
            return MapMode.HPG;
        }
        if (optRecharge.isSelected()) {
            return MapMode.RECHARGE_STATIONS;
        }
        if (optAcademies.isSelected()) {
            return MapMode.ACADEMIES;
        }
        if (optHiringHalls.isSelected()) {
            return MapMode.HIRING_HALLS;
        }
        if (optDiseases.isSelected()) {
            return MapMode.DISEASE_OUTBREAKS;
        }
        return MapMode.FACTION;
    }

    /**
     * Opens the GM-only planetary system editor pre-selected on the given system. Refreshes and repaints the map after
     * the dialog closes so saved planetary overrides are drawn from the campaign overlay.
     */
    private void openPlanetarySystemEditor(PlanetarySystem system) {
        if ((system == null) || !campaign.isGM()) {
            return;
        }
        PlanetarySystemEditorDialog dialog = new PlanetarySystemEditorDialog(hqView.getFrame(), campaign);
        dialog.selectSystemById(system.getId());
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                refreshSystemsFromCampaign();
                repaint();
            }
        });
        dialog.setVisible(true);
    }

    private final transient List<ActionListener> listeners = new ArrayList<>();

    public void addActionListener(ActionListener l) {
        if (!listeners.contains(l)) {
            listeners.add(l);
        }
    }

    @Deprecated(since = "0.51.0", forRemoval = true)
    public void removeActionListener(ActionListener l) {
        listeners.remove(l);
    }

    private void notifyListeners() {
        ActionEvent ev = new ActionEvent(this, ActionEvent.ACTION_FIRST, "refresh");
        listeners.forEach(l -> l.actionPerformed(ev));
    }

    public boolean isFactionsSelected() {
        return optFactions.isSelected();
    }
}
