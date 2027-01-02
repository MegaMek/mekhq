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
- **Name**: the face, skin, hair and eye colour follow the peoples the name is common with. Known parents come first; see
  *Family* below.
- **Primary role**: the uniform and background.

A few people wear glasses, more often as they get older, with frames that suit the shape of the face.

A few people also have a scar or burn (about 4 in 100) or a face tattoo (about 3 in 100), and some have freckles, mostly
people with light skin or red hair. These are only part of the picture: they do not come from injuries, and they have no
effect on the character. You can add, change or remove them in the portrait window. Portraits made before this keep the
face they had.

**Hats.** Nobody is given a hat at random. On the **Hat** page of the portrait window you can choose from four berets,
three officer caps, a kepi and a side cap. They are worn level and just above the eyebrows, and hair is tucked away
under them. A hat is only part of the picture. It stays on when the character changes role or grows older, and
**Randomize** takes it off unless *Keep when randomizing* is ticked on that page.

**Neurohelmets** are on the same page, for the people who pilot with one. MekWarriors can choose a Primitive, Regular,
Star League or Clan helmet, Aerospace Pilots have their own, and LAM Pilots can choose any of the five. Each helmet is
made to fit the head it is on. If a character changes to a role without a neurohelmet, the helmet comes off when their
uniform changes.

**Implants** show only on people who really have them. Nobody gets one at random. When surgery fits an implant that shows
on the face, the built face changes with it, and it changes back if the implant is taken out. The same happens when you
edit someone's implants or medical record. Implants that were given to someone without surgery show only while *Use
Implants* is on.

| Implant                                             | In the portrait            |
|-----------------------------------------------------|----------------------------|
| Cybernetic eye (infrared, laser or telescopic)      | A lens in place of an eye  |
| Multi-modal implant, normal or enhanced             | A metal half mask          |
| VDNI, buffered VDNI or prototype DNI                | Small sockets at the temple |
| Enhanced Imaging                                    | Glowing lines on both sides of the face |
| Dermal armor or dermal camouflage                   | Patches of metal in the skin |

Other implants are out of sight. On the **Implants** page of the portrait window you can move an implant to the other
side of the face or hide it. You cannot add one the character does not have. Enhanced Imaging lines
are bright green; you can choose blue or red ones instead.

**Family.** Someone whose parents are in the campaign takes after them. This shows when a child gets their portrait on
their 16th birthday, and whenever a new face is rolled for someone with known parents.

- The eyes, nose, mouth and face shape each come from one parent, so brothers and sisters look alike without being the
  same. The skin is close to that of the parents.
- Hair and eye color usually come from a parent. The darker of the two shows more often. Freckles run in the family.
- Scars, tattoos, glasses, hats and implants are not passed on.
- Only parents with a built face count. One is enough. A parent with an installed picture passes nothing on.
- An adopted child does not take after the parents who adopted them.

Relatives and in-laws almost never get the same face, so nobody should look like the twin of their sister-in-law. That covers a
husband or wife a character finds through random marriage as well.

Faces people already have do not change. To give a grown child a family face, use **Randomize Portrait**.

**Changing it yourself.** Click the character's picture on the Personnel tab or in the recruit window, or right-click the
character and choose **Change Profile → Change Portrait**. The portrait window opens with a face already there: the
character's own built face, or a new one that suits them. You can swap the face, hair, glasses, hat, uniform and so on one at
a time. To use a finished picture instead, pick a folder on the left; **Build a Portrait** takes you back to the face you
were working on. Nothing changes until you click **Use This Portrait**.

**Body Type** in that window chooses between female and male faces and hairstyles. It is only about how the portrait
looks. It does not change the character's gender.

**Changing uniform.** Select one or more people, right-click and choose **Change Profile → Change Uniform to Match
Role**. Everyone with a built face gets the uniform and background of their primary role, and keeps their face. This
works whether or not *Reassign Portrait on Role Change* is on. Installed pictures are not changed.

**Growing older.** While *Built Portraits Age With the Character* is on, a built face always shows the character's real
age, and changes a little on every birthday:

- At 16 the face is a teenager's: a smaller jaw, a rounder nose and softer cheeks. It grows into the adult face by 22.
- The face starts to change at about 35 and reaches its oldest look at 70. A few faces were made for old people only;
  those do not change.
- The hair, eyebrows and beard turn grey strand by strand, so they are salt and pepper for a long time. The sides of the
  head turn grey first. As in real life, most people find their first grey hair between 25 and 45, a few much sooner or
  later, and it takes some people longer than others to turn all grey.
- The person stays the same: same face, hairstyle, beard, glasses, hat, scars, tattoos and uniform.

The age in the portrait window is fixed then, because it follows the character. If you change a character's date of
birth, the portrait follows. In MegaMek, a pilot without a MekHQ campaign has no age, so MegaMek picks one from
20 to 50 for the portrait, and you can change it there. Installed pictures never age.

**Children** have no built faces. If a child is due a portrait, MekHQ looks for an installed picture instead. The
portrait window only offers installed pictures for them too. The same goes if you change the portrait of several people
at once and one of them is a child.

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

All paths below are relative to the portraits folder.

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
