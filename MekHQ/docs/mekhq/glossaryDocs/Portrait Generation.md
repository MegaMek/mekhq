# Random Portraits in MekHQ

## When Does MekHQ Assign a Random Portrait?

By default, MekHQ puts a face together from parts (a **built face**), so this works without any portraits installed. You
can switch to your own installed pictures instead; see *Random Portrait Source* below. Either way, MekHQ can assign a
random portrait in these situations:

| Situation                                      | Extra conditions                                                                                       |
|------------------------------------------------|--------------------------------------------------------------------------------------------------------|
| A new character is created                     | Hiring, recruiting, and so on                                                                           |
| The Force Generator crews a unit               | Ignores the role checkboxes and the child option; *Random Portraits for Officers Only* still applies   |
| A character's primary role is changed          | Only with *Reassign Portrait on Role Change* on. Someone with the default portrait gets a new one; a built face only changes uniform |
| A character is promoted to an officer rank     | Only with *Random Portraits for Officers Only* on, and only if they still have the default portrait     |
| A child comes of age (their 16th birthday)     | Only with *Generate Random Portraits for Children Coming of Age* on, and only if they still have the default portrait |
| You ask for one by hand                        | Always (see below)                                                                                     |

The automatic cases check the campaign options below first. Asking by hand (**Randomize Portrait** on the personnel
right-click menu, or the random portrait button in the new recruit dialog) skips the role, child and officer checks:
only *Random Portrait Source* matters, and for installed pictures *Allow Duplicate Portraits* and *Portraits Ignore Roles*.

If no face can be built and no eligible picture is found anywhere, the character keeps the portrait they had.

### Campaign Options

The options live under *Campaign Options → Name and Portrait Generation Options*.

| Option                                              | Default | Effect                                                                                                                                                  |
|-----------------------------------------------------|---------|---------------------------------------------------------------------------------------------------------------------------------------------------------|
| Portrait Assignment (one checkbox per primary role) | MekWarrior only | A character whose **primary** role is unticked is never given a random portrait automatically. This is usually the first thing to change. |
| Random Portrait Source                              | Built Faces | Where new random portraits come from: *Built Faces* or *Installed Pictures*. Changing it does not change anyone's current portrait.                 |
| Built Portraits Age With the Character              | On      | A built face gets a little older on every birthday. With this off, portraits stay as they are, and you choose the age yourself when you build one. |
| Reassign Portrait on Role Change                    | Off     | When a character's primary role changes: gives a portrait to someone without one, and puts someone with a built face in a uniform for the new role.    |
| Allow Duplicate Portraits                           | On      | With this off, any portrait already used by someone in the campaign is removed from the pool before picking. Installed pictures only.                                            |
| Portraits Ignore Roles                              | Off     | Skips the role and role group folders and goes straight to Combat/Support, then the gender folder. Installed pictures only.                                                     |
| No Random Portraits for Children                    | On      | Children are not given a portrait when they are created.                                                                                                |
| Random Portraits for Officers Only                  | Off     | Only characters holding an officer rank are given a portrait automatically. Characters without one get it when promoted to an officer rank.             |
| Generate Random Portraits for Children Coming of Age| On      | Gives a portrait to a character on their 16th birthday, if they still have the default one. This works whether or not *No Random Portraits for Children* is on. |

The portrait assignment list has a single **Civilian** checkbox that covers every civilian role, and
**Enable All** / **Disable All** buttons.

## Built Faces

A built face is put together to suit the character:

- **Gender and age**: the face and hair suit the character's real age.
- **Name**: the face, skin, hair and eye colour follow the peoples the name is common with.
- **Primary role**: the uniform and background.

A few people wear glasses, more often as they get older, with frames that suit the shape of the face.

To change one, right-click the character, choose **Change Profile → Change Portrait**, and then **Build a Portrait...**. There you
can swap the face, hair, glasses, uniform and so on one at a time.

**Changing uniform.** Select one or more people, right-click and choose **Change Profile → Change Uniform to Match
Role**. Everyone with a built face gets the uniform and background of their primary role, and keeps their face. This
works whether or not *Reassign Portrait on Role Change* is on. Installed pictures are not changed.

**Growing older.** While *Built Portraits Age With the Character* is on, a built face always shows the character's real
age, and changes a little on every birthday:

- The face starts to change at about 35 and reaches its oldest look at 70. A few faces were made for old people only;
  those do not change.
- The hair, eyebrows and beard turn grey over about 20 years. When that starts differs from person to person, between
  35 and 62.
- The person stays the same: same face, hairstyle, beard, glasses and uniform.

The age in **Build a Portrait...** is fixed then, because it follows the character. If you change a character's date of
birth, the portrait follows. In MegaMek, a pilot without a MekHQ campaign has no age, so MegaMek picks one from
20 to 50 for the portrait, and you can change it there. Installed pictures never age.

**Children** have no built faces. If a child is due a portrait, MekHQ looks for an installed picture instead.

## How an Installed Picture Is Picked

This is used when *Random Portrait Source* is set to *Installed Pictures*, or when no face can be built.

MekHQ works out the character's gender folder, then tries these folders in order:

1. `/<Gender>/<Primary Role>`: for example `/Male/MekWarrior` or `/Female/Vehicle Crew/Ground`
2. `/<Gender>/<Role Group>`: for example `/Male/Admin` or `/Female/Tech` (only some roles have a group; see below)
3. `/<Gender>/Combat` or `/<Gender>/Support`
4. `/<Gender>`: every portrait for that gender

The first folder that has at least one eligible picture wins, and a random picture is chosen from it. The search
then stops. So if you have pictures in both `/Male/MekWarrior` and `/Male/Combat`, male MekWarriors will only get a
Combat picture once every MekWarrior picture is taken (and only if duplicates are off).

**Subfolders count.** Each step looks in that folder *and* everything nested inside it. This means:

- You can organise a folder into subfolders however you like: `/Male/Admin` also covers `/Male/Admin/Veterans`.
- The last step covers every portrait filed anywhere under that gender.

Pictures outside the two gender folders, including `default.gif` and any named unit folders you add, can be chosen
by hand but are never picked at random.

## Where the Portraits Live

Put your portraits in `<your MegaMek user directory>/data/images/portraits` so they survive upgrades.
MekHQ includes only the `default.gif` placeholder in its own `data/images/portraits` folder.

Story arcs can also supply their own `data/images/portraits` folder. All paths below are relative to a portraits folder.

Examples:

| To give a portrait to...                                              | Put it in            |
|-----------------------------------------------------------------------|----------------------|
| Male MekWarriors only                                                 | `/Male/MekWarrior`   |
| Any female administrator                                              | `/Female/Administrator` |
| Any female technician (MekTech, Mechanic, AeroTek or Battle Armor Tech)| `/Female/Tech`       |

## Gender Folders

Every folder below must sit inside one of these, or its portraits will never be picked at random.

| Characters      | Folder    |
|-----------------|-----------|
| Female          | `/Female` |
| Everyone else   | `/Male`   |

## Primary Role Folders

The folder name is the role's label exactly as it appears in the personnel table. Where a label contains a `/`, it
is a real nested folder: Vehicle Crew/Ground reads from `/<Gender>/Vehicle Crew/Ground`.

| Role                       | Folder                        |
|----------------------------|-------------------------------|
| MekWarrior                 | `/MekWarrior`                 |
| LAM Pilot                  | `/LAM Pilot`                  |
| Vehicle Crew/Ground        | `/Vehicle Crew/Ground`        |
| Vehicle Crew/Naval         | `/Vehicle Crew/Naval`         |
| Vehicle Crew/VTOL          | `/Vehicle Crew/VTOL`          |
| Aerospace Pilot            | `/Aerospace Pilot`            |
| Conventional Aircraft Crew | `/Conventional Aircraft Crew` |
| ProtoMek Pilot             | `/ProtoMek Pilot`             |
| Battle Armor Pilot         | `/Battle Armor Pilot`         |
| Battle Armor Pilot (Clan)  | `/Elemental`                  |
| Soldier                    | `/Soldier`                    |
| Vessel Pilot               | `/Vessel Pilot`               |
| Vessel Gunner              | `/Vessel Gunner`              |
| Vessel Crewmember          | `/Vessel Crewmember`          |
| Hyperspace Navigator       | `/Hyperspace Navigator`       |
| MekTech                    | `/MekTech`                    |
| Mechanic                   | `/Mechanic`                   |
| AeroTek                    | `/AeroTek`                    |
| Battle Armor Tech          | `/Battle Armor Tech`          |
| Astech                     | `/Astech`                     |
| Doctor                     | `/Doctor`                     |
| Medic                      | `/Medic`                      |
| Administrator              | `/Administrator`              |
| Every civilian role        | `/Civilian`                   |

Battle Armor Pilot is the only role with a separate Clan name. Characters flagged as Clan personnel read from
`/Elemental`; everyone else reads from `/Battle Armor Pilot`.

All civilian roles share the single `/Civilian` folder. That covers Dependent, None and the whole list of civilian
professions (Chef, Broker, Noble, and the rest). There is no folder for an individual civilian profession, and no
separate `/Dependent` or `/None` folder. If you have no `/Civilian` folder, MekHQ checks `/Support` and then the
gender folder.

## Role Group Folders

These are the fallback when the role's own folder is missing or used up. Only the roles listed here have one.

| Group               | Folder          | Roles                                                                 |
|---------------------|-----------------|-----------------------------------------------------------------------|
| Administrators      | `/Admin`        | Administrator                                                         |
| Vehicle Crews       | `/Vehicle Crew` | Vehicle Crew/Ground, Vehicle Crew/Naval, Vehicle Crew/VTOL            |
| Vessel Crews        | `/Vessel Crew`  | Vessel Pilot, Vessel Gunner, Vessel Crewmember, Hyperspace Navigator  |
| Techs               | `/Tech`         | MekTech, Mechanic, AeroTek, Battle Armor Tech                         |
| Medical Staff       | `/Medical`      | Doctor, Medic                                                         |

Astechs have no group folder. They go from `/Astech` straight to `/Support`.

Because subfolders count, `/<Gender>/Vehicle Crew` also contains the three Vehicle Crew role folders. Once a vehicle
crew member's own folder is used up, they can be given a picture from either of the other two vehicle roles, or from
`/Vehicle Crew/Generic`.

This step keeps collections sorted by role family working. For example, `/<Gender>/Admin` still works for every
administrator.

## General Grouping Folders

| Characters        | Folder     |
|-------------------|------------|
| Combat personnel  | `/Combat`  |
| Everyone else     | `/Support` |

Combat covers every combat role: MekWarrior, LAM Pilot, the three Vehicle Crew roles, Aerospace Pilot, Conventional
Aircraft Crew, ProtoMek Pilot, Battle Armor Pilot, Soldier, Vessel Pilot, Vessel Gunner, Vessel Crewmember and
Hyperspace Navigator. Everything else, support staff and civilians alike, uses Support.

## Upgrade Notes

### 0.51.01: Administrators Merged

The four administrator roles were merged into a single Administrator role. Admin/Command, Admin/Logistical,
Admin/Transport and Admin/HR can no longer be assigned, and all administrators read from `/<Gender>/Administrator`,
falling back to `/<Gender>/Admin`.

Existing campaigns are migrated for you:

- Portrait references in `/<Gender>/Admin/{Command,HR,Logistical,Transport}` are repointed at
  `/<Gender>/Administrator` on load. The new path is saved the next time the campaign is saved.
- Characters with one of the old administrator roles are converted to Administrator when the save is opened.

Your own portraits are not touched. If you built your own `/<Gender>/Admin` folder, it keeps its name and contents
and keeps feeding administrators through the role group step. Only the four folder names that shipped with MekHQ are
repointed, matched by whole folder name (so `Admin/HR Reserves` is left alone).

### 0.50.10: Vehicle Crew Rework

The vehicle crew update replaced the old vehicle roles and their portrait folders.

| Old folder            | New folder                                                                                  |
|-----------------------|---------------------------------------------------------------------------------------------|
| `/Vehicle Driver`     | `/Vehicle Crew/Ground`                                                                      |
| `/Naval Driver`       | `/Vehicle Crew/Naval`                                                                       |
| `/VTOL Pilot`         | `/Vehicle Crew/VTOL`                                                                        |
| `/Vehicle Gunner`     | `/Vehicle Crew/Ground` (the Vehicle Gunner role was removed)                                |
| `/Vehicle Crewmember` | `/Vehicle Crew/Generic` (no role reads this directly; it is reached through the `/Vehicle Crew` group step) |

If you have your own portraits in the old folders, rename the folders to match. Anything left under an old name is
not lost, since it still sits under `/<Gender>` and can be picked by the final step, but it is no longer tied to the
role you filed it under.

## For Developers

| Class                         | Package                                  | Purpose                                                                                       |
|-------------------------------|------------------------------------------|-----------------------------------------------------------------------------------------------|
| `BuiltPortraitGenerator`      | `mekhq.campaign.personnel.generator`     | Builds a face for a person, and changes their uniform and age to match.                       |
| `BuiltPortraits`              | `megamek.common.icons.portrait` (MegaMek) | Turns a list of parts into a portrait and its picture.                                       |
| `RandomPortraitGenerator`     | `mekhq.campaign.personnel.generator`     | The folder search described above.                                                            |
| `ForceHumanResources`         | `mekhq.campaign`                         | `assignRandomPortraitFor()`, the officer check, and the new-person and promotion triggers.    |
| `CampaignNewDayManager`       | `mekhq.campaign`                         | The coming-of-age trigger, and the birthday that ages a built face.                            |
| `PersonnelTableMouseAdapter`  | `mekhq.gui.adapter`                      | The role-change trigger and the manual *Randomize Portrait* command.                          |
| `CampaignOption`              | `mekhq.campaign.campaignOptions`         | The option keys and defaults (`USE_PORTRAIT_FOR_ROLE`, `ALLOW_DUPLICATE_PORTRAITS`, and so on).|
| `NameAndPortraitGenerationPage` | `mekhq.gui.campaignOptions.contents`   | The options page, including the single Civilian checkbox.                                     |
| `MMStaticDirectoryManager`    | `megamek.client.ui.tileset` (MegaMek)    | Loads and merges the portrait folders.                                                        |
| `AbstractIcon`                | `megamek.common.icons` (MegaMek)         | Repoints the old administrator folders on load (`migrateAdministratorCategories`).            |
