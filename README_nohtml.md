![logo](https://raw.githubusercontent.com/duzos/fakeplayer/master/docs/img/logo.png)

# Fake Players

### Player look-alikes that mine, chop, guard, and haul - for you.

![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1%20%E2%80%93%2026.3-62B47A?style=for-the-badge)

[![curseforge](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/available/curseforge_vector.svg)](https://www.curseforge.com/minecraft/mc-mods/fake-player)
[![modrinth](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/available/modrinth_vector.svg)](https://modrinth.com/mod/fake-players)
[![fabric](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/supported/fabric_vector.svg)](https://fabricmc.net/)
[![neoforge](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/supported/neoforge_vector.svg)](https://neoforged.net/)
[![forge](https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/supported/forge_vector.svg)](https://files.minecraftforge.net)

## What is it?

Entities that look **exactly** like real players - auto-grabbed skins, armour, full inventories, the lot. Bond one to yourself, give it a job, and it gets to work.

Install it on the server and on every client that joins.

## New in 3.1.0

- **Guard Squads:** open **Squads** from a guard's AI menu to share a patrol, defend you, or escort a worker.
- **Dig to bedrock:** sneak-right-click the second corner with the Miner's Region Marker to quarry to the dimension floor. Normal right-click still uses the marked heights.
- **Fixes:** regular spawners now count nearby living fakes, lumberjacks skip unreachable logs, and possession restores the right skin when Quick Skin is installed.

## Showcase

<iframe allowfullscreen="allowfullscreen" src="https://www.youtube.com/embed/ZVp2m_3AAxg" height="358" width="638"></iframe>

## Looks and acts like a player

- Wears any player's skin by name, from a URL, from your own file or off the trending list, slim or classic.
- Wanders, sits, sleeps, chats, wears armour and carries a full inventory you manage from its menu.
- Fights back with swords, bows, crossbows and tridents, and never hits you, your other fakes or your pets.
- When idle it watches you and goes to bed at night. Its chat shows in speech bubbles, and a mark over its head means it's stuck.

![A skin grabbed from a username and applied to a fake player](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/skin-example.png)

![A fake asleep in a bed](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/sleeping.png)
Asleep in a bed at night

![A speech bubble over a fake](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/speech-bubble.png)
What it says shows over its head

## Jobs

- Bond a fake, pick a job from its menu and place the markers it hands you. It follows you while you do.
- **Miner** strip-mines ore (or whatever you filter for), **Lumberjack** fells and replants trees, and **Farmer** plants and harvests any seed.
- **Fisherman** casts a real bobber with your enchanted rod and swaps in a fresh one when it breaks.
- **Guard** patrols your waypoints, **Follow** sticks with you and **Idle** waits at its spot.
- **Courier** hauls between chests and **Crafter** makes a recipe you teach it by hand.
- **Builder** puts up Create schematics and other structure files. Pick one from its list, which spins a preview of each, then hold the marker to see a ghost of the finished build before you place it. Several Builders can share a build, and a Quartermaster sends over any blocks they're short of.

![AI sub-menu](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/ai-submenu.png)
**AI sub-menu**

![Management GUI](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/management-gui.png)
**Management GUI**

![Miner quarry](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/miner-quarry.png)
**Miner** clearing a quarry

![Lumberjack](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/lumberjack.png)
**Lumberjack** after felling a tree

![Farmer](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/farmer.png)
**Farmer** tending a watered plot

![Fisherman](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/fisherman.png)
**Fisherman** casting at the water's edge

![Crafter](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/crafter.png)
**Crafter** crafting by hand at its table

![Builder](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/builder-house.png)
**Builder** after putting up a house

![Schematic picker](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/builder-picker.png)
Picking a build, with a spinning preview

![Build hologram](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/builder-hologram.png)
A ghost of the build before you place it

## Storage and requests

- A **Quartermaster** runs your storeroom, and **Runners** bring fakes whatever they run out of, like a new pickaxe.
- Browse the storeroom and order items yourself. A **Crafter** makes anything that's missing.
- Fill in a fake's Stock box and it keeps those supplies topped up.

## Items and riding

- **Chunk Anchor** keeps a fake working while you're away.
- **Possession Link** swaps you into a fake's body. You get its inventory and stand where it stands, and R swaps you back.
- Fakes ride boats, minecarts and seats, and can drive Create trains.

![A fake riding a minecart](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/riding-minecart.png)

## Controls

- Shift + right-click a fake for its menu, or bind a key if another mod already uses that click.
- Right-click it with an item for quick actions: a chest opens its inventory, paper makes it talk, stairs sit it down, a bed lays it down, a slab swaps the slim model, an observer turns its AI off and an eye of ender hides its name.
- Addons can add their own jobs through the API.

## Works with

- Create seats and trains
- Storage Drawers, Sophisticated Storage and other modded storage
- Fishing rods from other mods, and Aquaculture tackle on Forge/NeoForge
- River Fishing (1.21.1 only)
- Tide and TACZ guns (1.20.1 and 1.21.1 only)

## Get one

Craft a `Robot Shell` and a `Robot AI`, then combine them in a crafting table for a `Player Egg`. Place it and the fake is already yours.

![Robot Shell recipe](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/recipe-robot-shell.png)

![Robot AI recipe](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/recipe-robot-ai.png)

![Player Egg recipe](https://raw.githubusercontent.com/Duzos/fakeplayer/master/docs/img/recipe-spawn-egg.png)

## Links

- [CurseForge](https://www.curseforge.com/minecraft/mc-mods/fake-player)
- [Modrinth](https://modrinth.com/mod/fake-players)
- [Discord](https://discord.gg/ZgssqpUMHS)
- [Showcase video](https://www.youtube.com/watch?v=ZVp2m_3AAxg)

## Credits

- [Jeryn](https://modrinth.com/user/Jeryn/) - skin API and downloading code.
