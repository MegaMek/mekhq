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
package mekhq.campaign.parts;

import static mekhq.campaign.personnel.skills.SkillType.S_TECH_AERO;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_BA;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_MEK;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_VEHICLE;
import static mekhq.campaign.personnel.skills.SkillType.S_TECH_VESSEL;

import java.util.List;

import megamek.common.equipment.Engine;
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
import mekhq.campaign.parts.protomeks.ProtoMekArmActuator;
import mekhq.campaign.parts.protomeks.ProtoMekJumpJet;
import mekhq.campaign.parts.protomeks.ProtoMekLegActuator;
import mekhq.campaign.parts.protomeks.ProtoMekLocation;
import mekhq.campaign.parts.protomeks.ProtoMekSensor;

/**
 * Which whole-unit global technician skills (Tech/Mek, Tech/Vehicle, Tech/Aero, Tech/BA and Tech/Vessel) may repair a
 * spare part when the campaign uses only the global tech skills.
 *
 * <p>A part on a unit is repaired with the global skill for that unit's type. A spare part has no unit, so the part's
 * own type decides: parts that only fit one kind of unit, such as Mek actuators or K-F drive components, need that
 * kind of technician, and generic equipment such as weapons, armor and heat sinks can be repaired by any of them.</p>
 */
public final class SparePartTechSkills {
    private static final List<String> ANY = List.of(S_TECH_MEK, S_TECH_VEHICLE, S_TECH_AERO, S_TECH_BA,
          S_TECH_VESSEL);
    private static final List<String> MEK = List.of(S_TECH_MEK);
    private static final List<String> VEHICLE = List.of(S_TECH_VEHICLE);
    private static final List<String> AERO_OR_VESSEL = List.of(S_TECH_AERO, S_TECH_VESSEL);
    private static final List<String> AERO_VESSEL_OR_MEK = List.of(S_TECH_AERO, S_TECH_VESSEL, S_TECH_MEK);
    private static final List<String> VESSEL = List.of(S_TECH_VESSEL);
    private static final List<String> BATTLE_ARMOR = List.of(S_TECH_BA);
    private static final List<String> MEK_OR_AERO = List.of(S_TECH_MEK, S_TECH_AERO);
    private static final List<String> AERO_OR_VEHICLE = List.of(S_TECH_AERO, S_TECH_VEHICLE);

    private SparePartTechSkills() {}

    /**
     * @param part a spare part, not installed on any unit
     *
     * @return the global technician skills that may repair the part
     */
    public static List<String> getGlobalTechSkills(Part part) {
        if (isMekPart(part)) {
            return MEK;
        }
        if (isVesselPart(part)) {
            return VESSEL;
        }
        if (part instanceof Avionics || part instanceof LandingGear) {
            // Land-Air Meks have these too
            return AERO_VESSEL_OR_MEK;
        }
        if (part instanceof AeroLifeSupport || part instanceof AeroSensor || part instanceof AeroHeatSink
                  || part instanceof FireControlSystem || part instanceof SpacecraftCoolingSystem
                  || part instanceof SpacecraftEngine || part instanceof Thrusters) {
            return AERO_OR_VESSEL;
        }
        if (part instanceof TankLocation || part instanceof VeeSensor || part instanceof VeeStabilizer
                  || part instanceof BuildingLocation) {
            return VEHICLE;
        }
        if (part instanceof BattleArmorSuit) {
            return BATTLE_ARMOR;
        }
        if (part instanceof EnginePart enginePart) {
            return enginePart.getEngine().hasFlag(Engine.TANK_ENGINE) ? VEHICLE : MEK_OR_AERO;
        }
        if (part instanceof SVEnginePart) {
            // A spare doesn't record whether it came from a ground vehicle or an aircraft
            return AERO_OR_VEHICLE;
        }
        return ANY;
    }

    private static boolean isMekPart(Part part) {
        return part instanceof MekActuator || part instanceof MekCockpit || part instanceof MekGyro
                     || part instanceof MekLifeSupport || part instanceof MekLocation || part instanceof MekSensor
                     || part instanceof ProtoMekArmActuator || part instanceof ProtoMekJumpJet
                     || part instanceof ProtoMekLegActuator || part instanceof ProtoMekLocation
                     || part instanceof ProtoMekSensor || part instanceof QuadVeeGear;
    }

    private static boolean isVesselPart(Part part) {
        return part instanceof CombatInformationCenter || part instanceof DropshipDockingCollar
                     || part instanceof JumpshipDockingCollar || part instanceof GravDeck
                     || part instanceof LFBattery || part instanceof KFBoom || part instanceof KFChargingSystem
                     || part instanceof KFDriveCoil || part instanceof KFDriveController
                     || part instanceof KFFieldInitiator || part instanceof KFHeliumTank;
    }
}
