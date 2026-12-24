# Changelog

All notable AE2UD changes are grouped by the version in which they first appeared.

## Important compatibility notice

- A world last saved by AE2 Unofficial Extended Life opens on AE2UD from 1.6.0, and its AE2 content is carried
  over as each part of the world loads. The migration is one-way: back the world up first. What NAE2,
  AE2FluidCraft-Rework, Wireless Universal Terminal, AE Network Visualization Tool and AE Wireless Channel left
  in it needs [AE2UD Migrator](https://github.com/romanfedyniak/AE2UD-Migrator); the addons forked for AE2UD
  carry over their own. A server whose worlds were never on UEL can turn it off with `migrateUelWorlds`.
- Addons made for standard AE2 or AE2 UEL are not compatible unless they explicitly support AE2UD.
- AE2UD is a heavily reworked, API-breaking fork and is not a drop-in replacement for another AE2 build.
- Back up the world before installing or updating the mod.
- **What a storage cell holds is kept in the world's `AE2/cells` folder, not in the cell item.** Every cell a world touches moves there. Going back to an older version shows those cells empty, a backup or copy of the world without that folder loses them, and a cell item taken to another world or server arrives empty.

## 1.6.25 - 2026-12-24

**Items lost or doubled**

- **ME Interfaces, interface P2P tunnels, export buses and formation planes save their stock, waiting ingredients
  and crafting links.** A restart could bring back or lose what had gone through them since the last save. The
  condenser saves its stored power too.
- **A window takes no more clicks once its machine, part or item is gone.** This also covers the windows of addons.
- A cell or storage bus with an Overflow Destruction Card no longer goes on destroying items while another cell of
  the same priority has room.
- Taking an uploaded pattern back gives one pattern, not a whole stack.
- Crafting from the pattern terminal's preview returns the ingredients to the player when the network cannot take
  them back, instead of deleting them.
- A crafting CPU that lost part of its blocks to a chunk unload can no longer be cancelled from an open screen.

**Crafting**

- A job whose pattern feeds itself no longer hangs when several machines use its result.
- A crafting plan waiting for a free CPU no longer keeps an interface slot from being filled from the network, and
  is dropped when the slot is set to something else.
- "Lock until the result returns" unlocks for gas, essentia and every other key type. "Lock until pulse" is not
  unlocked by a constant signal.
- A blocking interface pushes patterns of fluids alone through an interface P2P tunnel into tanks and mana pools.
- A molecular assembler remembers over a restart where a finished craft goes.
- A machine's order survives up to three seconds without its crafting CPU, not two ticks.
- Replacing an ingredient in a crafting pattern updates its result.
- A pattern swapped for another in a Molecular Assembler's slot takes effect at once.

**Networks and machines**

- A storage bus on a Matter Condenser no longer counts destroyed items as stored, and lists the singularities and
  matter balls made.
- Several toggle buses on one lever all follow the signal.
- A level emitter set to energy no longer compares the number of items after a channel or power change.
- Other mods' cables find energy cells and addon machines again after a chunk reload.
- Terminals, monitors, panels and redstone locked interfaces no longer load the chunk beside them.
- Networks on servers that tick regions in parallel no longer share storage records, and planes of one owner no
  longer take each other's tool.
- A Matter Cannon or an Entropy Manipulator in a dispenser no longer changes blocks in a claim it stands outside
  of. A Matter Cannon in a dispenser facing up or down shoots out of the front instead of through the dispenser.
- Packets meant for players are refused when a client sends them to the server.
- An old world with spilled items at a chunk border no longer crashes the server while it is carried over.

**Interface**

- The crafting status screen follows its terminal when the network splits, and lists only the CPUs of the
  terminal's own network.
- Enter in the CPU search of the crafting plan no longer starts the job.
- Crafting and terminal windows keep getting updates while HEI's recipes are open over them.
- The Interface Configuration Terminal's search follows changed slots, and its messages are translated.
- Amount fields understand expressions that start with two brackets.
- The Quartz Cutting Knife and the rename window keep the typed name when the game window is resized.
- Potions and other fluids coloured by their data show their own colour.
- Players see the right number of items left when a magnet or a portable cell takes part of a stack.

## 1.6.24 - 2026-12-16

**Performance**

- **P2P tunnels hear that their frequency gained or lost a member once a tick, not at every node a network moves.**
  When a cable unloads with its chunk, the network re-forms node by node, and each tunnel that moved used to tell
  every tunnel on its frequency again. With a few hundred interface tunnels on one frequency that held the server
  for two seconds at each unload.

**Interface**

- **An active formation plane shows how much of each item in its filter the network holds**, on the slot's tooltip,
  as the export bus does.

## 1.6.23 - 2026-12-02

**Performance**

- **What goes into the network is offered first to the cell that took the same thing last**, as long as that cell
  still holds it, instead of every cell being asked in turn whether it holds it. Priorities work as before. An
  import bus on a network of 80 cells checks a move 5-15 times faster.
- **A crafting CPU finds the machines for its pattern without comparing the whole pattern item again every tick.**
  A long job outlives every change to the network's patterns, and for a big Extended Crafting table that comparison
  walked the pattern's whole tag.
- **A busy cell is written to disk at most once a second while chunks are saved, not every tick.** An autosave
  spread over many ticks saved chunks with AE machines at each of them, and each such save wrote every changed
  cell again. A world save and a player's save still take the cells at once.

## 1.6.22 - 2026-11-26

**Performance**

- **A crafting CPU asks a P2P interface tunnel whose machines are all busy once per tick, not on every pass it makes
  over its tasks.** Each output of the tunnel also remembers for the rest of the tick which patterns it turned away,
  so a tunnel to many full machines no longer simulates the insert into each of them again for every push, and
  whether a machine stands behind it is asked only after a refusal. Busy machines are still asked again the next
  tick.
- **A wireless terminal open on a busy network looks only at what changed since its last update** instead of copying
  and comparing the whole network listing every tick: 0.2 ms instead of 19 ms a tick on a network of 5000 kinds.

**Fixes**

- **A crafting CPU's name in the CPU list is shortened to the space it has**, so the icon of what it crafts no longer
  covers the end of it.

## 1.6.21 - 2026-11-19

A full code audit of 1.6.20: about 330 confirmed problems fixed, each reproduced in game or in a unit test first and
checked again after the fix. Server and client must be updated together (two packets changed).

**Item duplication**

- **Clicking an interface storage slot that holds more than 64 of an item with a few of it in hand no longer adds
  items to the cursor.** Every click made up to 448 items out of nothing.
- **Screens no longer hand out real items from places that must not give them:** filter and ghost slots, locked
  slots, the pattern terminal's crafting preview, the renamer's icon, the Molecular Assembler grid (filled buckets)
  and slots the player may not take from. Space+click and every region move now ask the slot first, and a move
  takes items out of the slot instead of copying them.
- **Shift-clicking encoded patterns into the network keeps only what the network refused.**
- **The Network Tool and Quartz Knife screens close when the held item changes**, so two slots can no longer share
  one item.
- **A storage bus pointed at an interface of its own network, or two networks linked both ways, no longer loops.**
  It crashed the server, or from a click kept the stack and stored it too.
- **A crafting CPU built across a chunk border keeps its job when part of it unloads.** Reloading the core's chunk
  duplicated everything the CPU held; reloading the other half cancelled the job.
- **An item P2P input no longer takes items out of a chest whose chunk has already unloaded.**
- **The IC2 and GregTech energy adapters no longer make energy from nothing.**

**Server crashes and hangs**

- No longer crash or hang the server: an ore dictionary bus expression such as `* *a`, item / FE / GregTech EU P2P
  tunnels feeding each other, a level emitter with a crafting card and no filter, an interface waiting for another
  network's interface, a blocking interface next to a block without an inventory, a Matter Cannon hitting a ghast
  fireball or a dragon part, a Matter Cannon in a dispenser, and a huge terminal update.
- **Turning off a card or material feature in the config no longer stops the game from starting** or crashes the
  wireless terminal.
- **What a client sends is checked.** The Network Tool works only on blocks in reach and where the player may
  build; crafting recipes from HEI, compass requests, ore dictionary expressions and names have size limits; a
  screen can switch only to its own sub-screens; screens opened from an item check the player's rights; AE screens
  close past 8 blocks like a chest.

**Items lost**

- **Shift-clicking out of a terminal into a nearly full inventory** puts what does not fit back into the network.
- **Breaking a pattern terminal drops its view cells**, and disassembling a storage cell with upgrade cards in a
  crafting grid is refused instead of destroying the cards.
- **The Molecular Assembler, P2P tunnels and planes forget a neighbour whose chunk unloaded** instead of pushing into
  it, and items that nothing takes are dropped instead of vanishing.
- **Storage cell contents are saved with every world save**, with the chunk and with the player, not only when the
  overworld saves.

**Crafting**

- **The calculator falls back to another pattern higher up** when one deep in the tree cannot be made, shares an
  ingredient's stock between the slots that use it, and prefers a slot's own item to substitutes.
- **A processing pattern uses up the bucket or tool it takes**, as the machine does: a job no longer waits for ever
  for a bucket that never comes back.
- **A cycle is planned only if its first turn can run** from what is in hand; such jobs used to sit busy for ever.
- **Replan and Force start wait for the running calculation**, and interfaces and buses with a crafting card wait a
  little longer after each failed order instead of asking every tick.
- **HEI "craft missing" jobs and the tools a job holds survive a reload.**
- **Fluids can be ordered by export buses and interfaces with a crafting card.**

**Machines and parts**

- **Interfaces:** every redstone mode works on the part interface, "lock until pulse" unlocks on the rising edge,
  the comparator reads the whole interface (one full slot is 2, all full is 15), and an interface without a channel
  no longer feeds the network.
- **Planes, buses, P2P tunnels, interfaces, the assembler and the pattern access terminal no longer load or generate
  chunks** around them.
- **The Matter Cannon, Tiny TNT and the Entropy Manipulator respect claims**; the manipulator lights TNT instead of
  deleting it and changes blocks to the right variant.
- **The IO Port slows down while nothing moves**, an ME P2P channel cost of 0 or above 8 works, an ME Chest honours
  its cell's Sticky Card and preference, and the toggle bus switches at most once a second.
- **Placing a part into an existing cable bus and pasting a memory card check the player's rights.**
- **A spatial region with its own IO port inside it is invalid** instead of moving the port into the storage
  dimension.

**Screens**

- **A bare search word no longer matches F3+H tooltip lines** (registry names, ids); use `&` or `*` for that.
- **The terminal no longer rewrites HEI's search box**, the Inventory Tweaks sort follows the direction button, and
  number keys no longer swap the hotbar while a text field is focused.
- **The Pattern Access Terminal, the job priority screen and the assembler screen no longer crash the client.**
- **The One Probe shows AE's lines in the player's own language.**

**Performance**

- Many per-tick and per-frame costs are gone: the CPU screen sends only what changed, wireless terminals no longer
  copy the network every tick, the pattern access terminal no longer re-decodes every pattern per keystroke, a
  fluid icon is drawn once instead of seven times, and terminal slots, monitors and cable models allocate far less.

## 1.6.20 - 2026-11-18

- **A storage bus no longer reads its whole inventory again after every item the network puts in or takes out.**
  It recounts only the item that moved. On a filled Iron Storage infinity chest (243 slots) an insert through the
  network went from about 850 to under 100 microseconds.

## 1.6.19 - 2026-11-18

- **A thing whose recipe takes something it is also made from is crafted from what storage holds of that.**
  Pyrotheum dust takes redstone, and redstone was also made from ore washed in pyrotheum: the crafting
  calculator saw a cycle that could not turn and reported the dust missing, with millions of redstone stored.

## 1.6.18 - 2026-11-17

- **The pattern access terminal shows the button that finds a machine beside the first row a search leaves of it.**
  A search matching only a later row of a machine left that row without the button.
- **The pattern access terminal's crafting filter keeps whatever works crafting table patterns.** It kept only
  interfaces on molecular assemblers, so an assembler matrix of an addon such as Lazy AE2 was hidden by it.

## 1.6.17 - 2026-11-15

- **A fluid on a storage or crafting monitor no longer shows the panel through it in stripes from afar.** It was
  drawn a ten-thousandth of a block in front of the panel, less than the depth buffer tells apart a dozen blocks
  away; it now stands as far out as an item's icon.

## 1.6.16 - 2026-11-14

- **An active formation plane facing an annihilation plane of the same network no longer hangs the server.** The
  annihilation plane took each placed block back into the network, and each of the two woke the other at once, in
  the same network tick: the block went round in one tick that never ended, until the watchdog stopped the server.
  A machine now works at most once per network tick; one woken after its turn waits for the next tick.

## 1.6.15 - 2026-11-08

- **A crafting CPU waiting on busy machines costs far less.** Every tick the machines refused a pattern, the CPU
  took its ingredients out, made a fresh item stack of each, offered the table and put it all back; a network
  with many busy machines behind P2P interface tunnels spent a tenth of its time on that. The table is now laid
  out once, offered again while the CPU still holds what it shows, and paid for (items and power) only when a
  machine takes it.
- **A network with many P2P interface tunnels no longer lags the server for minutes when part of it unloads.**
  Every tunnel of a frequency that moved to another grid told the whole frequency again, and each of those queued
  a neighbour update for its block: thousands of the same few updates, worked off at 50 ms a tick. A block now has
  at most one waiting.

## 1.6.14 - 2026-11-05

- **Machines behind a P2P interface tunnel work as fast as machines beside an interface.** While they were busy
  the crafting CPU took each refusal for a dead end and put the tunnel off for up to a second; fast runic
  matrices behind one stood idle half the time.

## 1.6.13 - 2026-11-04

- **Formation and annihilation planes work while their owner is offline.** A plane asks claims as the player who
  placed it, but it looked that player up among those online; built while they were away, it acted as nobody, the
  claim refused, and it placed or broke nothing until the network was rebuilt.
- **A job no longer spends the seed of its own self-feeding pattern on another craft.** With one salis mundus in
  the network, a crucible pattern that turns it into two and an infusion that eats it, the infusion could take
  that one first; the crucible then had nothing to start from and the job never finished. The CPU now keeps one
  craft's worth for a loop that still has crafts to run.

## 1.6.12 - 2026-11-04

- **Crafting CPUs check an addon's pattern ingredients without building a stack every time.** An arcane, table,
  crucible or infusion pattern now remembers which items fit its slots, as AE2's own crafting patterns already
  did; a new stack gathered its capabilities on every check, a few percent of a busy server's crafting time.

## 1.6.11 - 2026-11-04

- A crafting job whose patterns eat back what the job is making - a crucible recipe that turns one of its outputs
  into two - no longer stops after the first craft waiting for an input it had handed to the requester.
- A job through a ring of two patterns (one makes what the other gives back) takes the thing that starts the ring
  from the network and runs; it used to be accepted and never push its first craft. Something made beside such a
  ring can be ordered too, and comes out of what the ring gives back rather than extra turns of it.
- Effects shown to everyone nearby - the charged staff's lightning, the matter cannon, tiny TNT, a plane picking
  up fluid - no longer fail when two or more players are close; a charged staff's hit was lost to the error.
- A redstone P2P tunnel linked next to a signal that is already there passes it on at once, not only after the
  signal changes.
- A security station placed by something other than a player (a schematic, a deployer) no longer leaves its
  network open to everyone.
- Operators' parts and machines join secured networks, and a part the network refuses no longer crashes the click.
- Item buses without a redstone card no longer read the redstone level on every neighbour change.
- A quantum bridge given its singularity in the tick it was placed connects once it is ready instead of failing.

## 1.6.10 - 2026-11-03

- A crafting job through a pattern with substitutions over a shaped recipe that lists no ingredients (some IC2
  recipes) no longer fails with an IndexOutOfBounds error.
- The ME chest tells its network what goes in through its input slot and its own screen: a terminal of that network
  and a storage bus on the chest showed less than the cell held.
- An ME interface set to lock crafting until the result returns unlocks again when the result comes back.
- Crafting CPUs and P2P interfaces take less of the server: an input is checked under its own key before its
  variants, slot checks remember items that work out their own damage, and a P2P interface looks up the tile it faces
  once a tick.

## 1.6.9 - 2026-11-02

- Crafting CPUs with many patterns take less of the server: equal patterns share one key, and checking whether an
  item fits a pattern slot no longer makes a stack of it.
- Grids and machines hold up on a server that ticks parts of the world on several threads at once: work queued from
  any thread, a breaking machine's drops, grid events, what cells hold, the blocks an interface cannot pick from and
  the parts' fake players.

## 1.6.8 - 2026-11-01

- A crafting or storage monitor draws the amount in front of a flat item again, not hidden inside it.
- Tab switches the search fields of the Pattern Access Terminal again on Cleanroom 0.7, which sends Tab without
  a character.

## 1.6.7 - 2026-10-31

- Crafting with many ingredients takes less of the server: an item's stack size is worked out once instead of on
  every ingredient of every craft.

## 1.6.6 - 2026-10-30

- A key drawn on a storage monitor, like Thaumic Energistics essentia, no longer flickers into the panel.

## 1.6.5 - 2026-10-29

- **Buses and other machines no longer stall for seconds at a time.** A machine that woke itself up during its
  own tick, like a level maintainer or an interface whose slot changed, was queued twice, and the broken queue
  kept every other machine of the network waiting behind it until a restart.
- **A finished crafting job lets go of its machines.** A crafting CPU kept every machine a job had used, and each
  later job compared its patterns against all of them, which slowed the server down more the longer it ran.
- **An item keeps what its capabilities hold in a network.** A network knew an item by its tag alone, so what a mod
  keeps in the item's capabilities was lost on the way in: the augments of a Thaumic Augmentation gauntlet, the
  biome of a biome selector, the items of an Item Filters filter. What a new item of the kind holds anyway still
  counts as nothing, so such items stack as before. Whatever a network already took in has lost it.

## 1.6.4 - 2026-10-28

- **A crafting job that does not start leaves nothing behind in the CPU.** A job whose ingredient had gone from
  the network by the time it was started kept what it had already counted in the CPU without taking it from
  the network, and the CPU later gave it back: each Retry or Replan made another copy.
- **A crafting CPU charges power per operation of a pattern, not per unit of its inputs.** A pattern with mana
  or fluids cost one AE per point of mana or per millibucket, so a terrasteel craft took 500 000 AE.
- The meteorite compass has its Ukrainian name again.

## 1.6.3 - 2026-10-27

- **A server operator passes every security station**, with all rights on every network. Only the operator in
  person: machines they placed and fake players are still judged by the station.
- **An assembler on its own network hands its crafts back through a secured interface again.** Since 1.6.1 a
  machine of another network needed its owner's card to put anything in, so the result of a craft stayed in the
  assembler whenever whoever placed it had no card at the station. Taking out still needs the card.
- **An item that writes to its own tag while drawn can be taken out of a terminal again.** The terminal drew the
  item with the tag of its key itself, so a dyed Thaumic Augmentation gauntlet set its default colour on the key,
  and a click asked the network for a gauntlet with a colour it did not hold.
- **A block or part no player placed joins a secured network again**, as it did before 1.6.1. Since then it
  broke off at once: a machine or a mod that set it down left it without an owner, and the station refused
  one. What anyone does through it is still the station's to judge.
- **An IO Port filling a cell from a large network no longer holds the server for minutes.** It went back to the
  start of the network's whole list after every kind of item it moved, copying the list again each time.

## 1.6.2 - 2026-10-26

- **The pattern access terminal keeps its rows while a machine works.** A working machine's icon changes its
  tag every tick (a Mekanism factory does), the terminal rebuilt its list and gave every row a new id, so clicks
  on the rows were lost until the machine stopped. Icons are compared without their tag and rows keep their id.
- Idle annihilation planes, import and export buses and IO ports slow down a tick at a time instead of dropping to
  their slowest rate at once.
- **A machine that left its network and came back ticks once, not once more for every time.** The tick queue kept
  the old entry of a node that was taken off a grid, so a node that rejoined was ticked twice, three times and
  more as the server ran, and a machine already unloaded with its chunk kept ticking among them.

## 1.6.1 - 2026-10-25

### Storage buses and patterns

- A storage bus on an interface of another network hears what changes behind it, so its network sees the
  other one's stock without waiting for a rescan.
- An addon's pattern is signed with the player who encoded it, as AE2's own are.
- The pattern access terminal searches addon patterns by what they make and take, essentia included, and
  shows only the rows that match.

### Storage cells

- A cell file the disk refused to write is written again on the next world save, even if the cell has not
  changed since. Before, it stayed out of date on disk until something in the cell moved, and a cell nobody
  touched again came back after a restart without what had changed in it.
- A cell file is flushed to disk before it replaces the old one, so a power cut can no longer leave a cell's
  file empty.

### Security

- **The Security Station checks every insert and extract again.** A player without the Inject or Extract
  permission can no longer put things in or take them out through a terminal, and a bus of another network is
  judged by that network's owner, or by whoever placed it when that network has no station of its own.
- **A player without a biometric card of their own gets what the blank card gives, and nothing without one.**
  Before, anyone not listed had every permission.

### Planes

- Annihilation and formation planes act as their owner, from where they stand, so a claim decides what they
  may break and place by the same rules as for a player. Before, it depended on where the last plane in the
  dimension had left the shared fake player. Fluid planes ask too.
- A formation plane places blocks through Forge's placement event, so a claim at its border can refuse it.

### Fixes

- The pattern multi-tool carried beside a pattern terminal, an interface or an interface terminal can no longer
  be moved while its panel is open, which copied the patterns in it.
- A memory card pasted onto an interface copies addon patterns too, and hands back a blank for each addon
  pattern it replaces instead of destroying it. The pattern access terminal takes addon patterns as well.
- A HEI transfer into a crafting grid bigger than the recipe puts what was in the other squares back into the
  network instead of deleting it.
- Two fluids a machine cannot take at once (two for one tank) no longer lose the second: what did not go in
  waits in the interface and goes in when there is room, and is saved with it.
- Retuning a P2P tunnel drops what an interface tunnel still had to send instead of deleting it.
- A crafting job takes back only the worn tools it sent out, and never one a player puts into the network.
- Malformed packets from a client are ignored instead of filling the server log.

### Performance

- The terminal keeps each item's name for sorting, and a change of amounts alone no longer re-sorts the list
  unless it is sorted by amount. A pin snapshot that only moves a craft's progress leaves the list alone.
- Crafting calculations run on a few threads at once, with the rest waiting in line, and no longer copy the
  network's stock for every retry.
- A storage exposer adds and removes keys without walking the list.

### Migration

- A chest for the contents of a migrated block is placed only in that block's own chunk, so a crash between two
  chunk saves can no longer hand the contents out twice.

## 1.6.0 - 2026-10-24

### Pattern Multi-Tool

- **The Pattern Multi-Tool carries four rows of patterns and edits them all at once.** It multiplies or
  divides every amount in them by two or three, adds or takes one, puts one ingredient in place of another
  in the same amount, or wipes them back to blank patterns. A capacity card opens each row past the first,
  up to three. Used on an interface, block or part, it edits that interface's patterns, and switches to its
  own and back. Worn in a bauble slot or carried, it stands beside the pattern terminals, the interface and
  both interface terminals, so patterns move between it and them by hand. A pattern that is scaled becomes a
  processing pattern; a replacement that would leave a crafting pattern with no recipe leaves it alone and
  shows it red. Adapted from [NAE2](https://github.com/AE2-UEL/NAE2), including its textures and recipe;
  one AE2UD Migrator carries over from a world saved with NAE2 keeps what it held.

### UEL worlds

- **A world saved by AE2 UEL keeps its AE2 content.** Cells keep what they hold, interfaces their stock,
  config and patterns, and every bus, plane, emitter, monitor and cell workbench its filter. Processing
  patterns written 81 inputs long are cut to the 32 AE2UD lays out; one that really uses more stays unusable
  and is logged. A crafting job that was running is cancelled, and what its CPU held goes back to the network.
- **UEL's fluid twins become the parts and blocks they were merged into.** The fluid interface, buses,
  planes, emitter and terminals keep their settings, and a part that worked with one key type still does. The
  identity annihilation plane becomes a plain one with Silk Touch, as UEL itself did when it was picked up.
- **A world saved with RoughlyEnoughIDs is carried over too.** Its chunks keep their blocks as a palette
  of block states, and the blocks a migration renames are renamed in that palette.
- **Migration can be switched off.** `migrateUelWorlds` in the config's `general` section, on by default.
  Off, AE2UD registers no data fixer and rewrites no chunk, tile or stack, for a server whose worlds were
  never on UEL; a UEL world opened with it off is logged as an error.

### API

- **An addon can say what its UEL-era blocks, items and tile entities become.** `LegacyRewrites` takes
  renamed and removed ids, a `StackRewriter` per item id and a `TileRewriter` per tile entity id. AE2UD applies
  them only on a world last saved by AE2 UEL, which it decides on the world's first load and keeps in
  `AE2/migration.dat`: blocks and tile entities once per chunk, stacks as they are read. What has no
  equivalent, and every rewriter that throws, with the original NBT, goes to
  `logs/ae2ud-migration.log`.

- **A rewriter can hand what it renamed on to the new id's rewriters.** `LegacyRewrites.forwardStack`,
  `forwardTile` and `forwardPart` run them on a stack, tile or part given the id and the UEL shape of another,
  so that a mod's copy of an AE2 machine is rewritten as that machine is.

- **A tile rewriter can see the block the tile stands in.** `LegacyRewrites.blockAt` reads it from the chunk
  being loaded, a renamed block already under its new name, for a mod that gave several blocks one tile
  entity id.

- **A renamed block can take one metadata of the block it becomes.** `LegacyRewrites.remapBlock` takes the
  metadata as a third argument, for a mod's machine that is now one kind of another mod's machine block.

- **What a rewritten tile or part held and has no place for goes into a chest beside it.**
  `LegacyRewrites.spill` takes a stack from inside a `TileRewriter` or `PartRewriter`; once the chunk has
  loaded, AE2UD puts it into a vanilla chest in the air beside the tile, a second one when the first is
  full, and drops it there when there is no room. Each chest is logged with where it is.

- **An addon can say how to read the stacks UEL saved for it.** `LegacyStacks` takes a `LegacyStackReader` for
  an addon's own entries in cells, filters and crafting CPUs, the items it wrapped a gas or other stack in, and
  the cells that kept their contents UEL's way. A `PartRewriter` rewrites a part's data on a cable bus, seeing
  the part's item as it was saved.

- **A pattern terminal mode can line a wireless terminal's cards up in a row.** They hung on a plate beside
  the window, or beside the mode's widest plate. `PatternModePanel.getWirelessCardRow()` names where a row of
  them stands instead, beside plates of the mode's own; null, the default, keeps the plate.

- **An addon's pattern can drop what it remembers about its recipe when recipes change.**
  `PatternRecipesChangedEvent` is posted on the Forge bus after a GroovyScript reload, before the interfaces
  decode their patterns again.

- **A crafting pattern may take essentia, fluids or other non-item inputs.** The crafting CPU draws them as
  it does for a processing pattern and hands them to the machine beside the table, while the items keep
  substitution. The molecular assembler does not claim such a pattern.

- **A medium can say its refusal was only a busy machine.** `ICraftingMedium.refusedAsBusy()`, false by
  default; an interface answers it for the push it just refused. The crafting CPU does not lengthen its wait
  after such a refusal.

- **A crafting machine is handed a pattern's fluids and other non-item inputs.** The interface passed a
  machine only the crafting table, which holds items, so a pattern with a fluid, gas, mana or essentia input
  was never offered to one. `ICraftingMachine.pushPattern` takes them as `GenericStack[] extraInputs` now, in
  place of the old signature; a machine that crafts from items alone refuses a push carrying any, as the
  molecular assembler does. An interface P2P tunnel passes them on to a crafting machine behind it.

- **A wireless terminal's screen can lay its cards out itself.** The magnet and energy cards always hung on
  AE2's plate down the side of the window. `GuiMEMonitorable.drawsWirelessUpgradePlate` answering false leaves
  the slots where the screen puts them and the plate undrawn, for an addon's screen with its own layout.

- **A key type can draw its keys itself.** A render handler could only hand over a model built from the block
  atlas and a tint, which is all an item or a fluid needs. Thaumcraft's aspect icons are loose textures with
  soft, half-transparent edges that only Thaumcraft's own blending shows right, and baked into the atlas they
  came out with a black fill. `AEKeyRenderHandler.drawsItself` and `draw` let the handler draw such a key
  directly, wherever a key stands in for an item. A handler that overrides neither draws as before.

- **The storage exposer hands out any key type an addon registers.** `ExposerStrategy.register(type,
  capability, factory)` ties a Forge capability to a key type; the factory gets an `ExposedStorage` - the
  network's keys of that type in a steady order, their amounts, and an extraction that pays for itself in
  power - and builds the handler on top of it. Items and fluids register through the same call.

- **The crafting screens go back to any terminal they were opened from.** Confirming a craft, the crafting
  tree and the CPU status knew the way back only to AE2's own three terminals and the wireless one, each
  named in a list, so from an addon's terminal they left the player nowhere to return to. They ask the
  terminal itself now, through the `ISubMenuHost` every terminal already answers, and take its icon for the
  way back from there too.

- **A recipe moves from HEI into any crafting grid.** Only AE2's two crafting terminals took the recipe
  screen's "+" with the red marks for what is missing and Ctrl to craft it, and the recipe went square for
  square into a grid of nine. Any terminal with a crafting grid takes all three now: an addon registers
  AE2's `RecipeTransferHandler` for its own container and recipe screens, and overrides `gridSlotOf` where
  a recipe has to be laid out in a bigger grid than the screen shows it in. The server reads each square by
  its number, so a recipe that names only some of the squares puts nothing in the rest.

- **A crafting terminal's grid can be any size and take any recipes.** The output slot built a three by three
  grid and asked the workbench for its recipe, whatever the terminal around it held. It asks the terminal's
  container now, through `ICraftingGridContainer`, for the grid's size and for the recipe on it, so an
  addon's terminal can have a bigger grid with recipes of its own. AE2's two crafting terminals answer as
  they did.

- **A storage cell can hold more than two billion bytes.** A cell said how many bytes it held as an `int`,
  though everything that counts what is inside one already worked in `long`. A cell may give its capacity
  as a `long` now; one that does not is read as before. A cell may also charge nothing for a type.

- **An addon's block can be part of a crafting CPU.** What a co-processor is worth and what a crafting
  storage holds were read from a fixed list of AE2's own blocks, and the formed CPU was drawn from the same
  list, so a block of an addon's could join the multiblock and count for nothing. The block says both
  itself now, and `CraftingUnitModels` draws it in a formed CPU with AE2's frame around a light texture of
  its own. A storage may hold as much as a `long` does; the CPU adds its storages up without overflowing,
  and one that holds `Long.MAX_VALUE` is shown as ∞.

- **A machine says which patterns it makes.** An interface asked the machine beside it only whether it was
  free, so any free machine was taken to make any pattern: uploading a crafting pattern could file it
  beside an addon's fusion core or bench, where it would never run, and a bench's pattern beside a molecular
  assembler. A crafting machine is asked whether it makes that recipe at all now, and the molecular
  assembler answers for crafting patterns that fit its grid. A machine that says nothing is taken to make
  everything, as before. A pattern may also say that it runs only in a machine, as a crafting pattern
  does, and the upload then files it without asking, beside a machine that makes it.

- **A pattern mode's own squares draw a stack the way a slot does.** What a mode works out and draws
  itself - the result of the recipe on its plate - was drawn as a bare picture: how many there are and
  how worn the item is were both dropped, so a recipe that makes four of something showed one, with
  nothing saying otherwise. It draws what a slot draws now. A mode may also put a number over a square
  of its own, for a square that holds one item and stands for more: a machine whose recipe fixes how
  many of an ingredient it takes has nowhere else to say so.

### JEI

- **Everything that happens outside a machine has a recipe screen now.** Five of them were paragraphs of text sitting on an item: fluix made by dropping three things in a puddle, the entangled singularity made by blowing one up, and a crystal seed grown in water, one line each per crystal. They are categories with slots now, so what goes in and what comes out is looked up the way any other recipe is, and the part a grid cannot say - that a liquid or an explosion is what sets it off, that accelerators make growth faster - is written across the top of the entry, wrapped to the panel and given as much room as it needs rather than measured against the English: the same sentence is longer in most other languages. Three more describe things that were written down nowhere at all: the Charger, which turns certus quartz charged and fills any tool that holds power; the ME P2P Tunnel, whose kind is chosen by whatever you right-click it with; and the Entropy Manipulator, which has a table of blocks it heats and cools that a player could only find by trying. The tunnel category is worked out only when it is opened, because listing what attunes a tunnel means offering the registry every item in the game - it answers by mod and by capability as well as by item, so there is no shorter way and no reason to spend it at load. Half the Entropy Manipulator's table is water and lava, which have no item to put in a slot, so those sides are drawn as fluids; heating water gives nothing back, and that entry simply has no output. The new categories have no machine window to cut a background from, so their slots and arrows are cut from the furnace instead - which is what JEI's own vanilla categories do, and what the three older ones here do with the grindstone, condenser and inscriber. Each entry centres what it has in the panel, so one with nothing to explain sits in the middle rather than under an empty line. Upstream AE2 has the same six; the layouts are this fork's, since the mechanics behind three of them no longer exist upstream.

- **Recipe categories can be switched off one at a time.** A new `JEI` section in the client config carries a line per category - the three that were already there and the six new ones - and a category switched off is never registered rather than registered empty, so it leaves no dead tab behind. The Charger has two lines rather than one, because its two halves are unrelated: a player who wants the quartz recipe and not a list of tools being filled can have exactly that. Nothing here changes a recipe; the grindstone still grinds with its category hidden.

- **What is left as plain text is only what a recipe cannot say.** Charged certus quartz still explains that it turns up in caves and sparkles, and the crafting presses still explain that they lie at the centre of a meteorite and that a compass finds one. Neither is a recipe, and drawing them as one would be a lie. The half of the charged quartz note that described the Charger is gone: the Charger draws itself now.

- **The arrow in the Inscriber opens its recipes.** Clicking the arrow between what goes in and what comes out shows what the Inscriber makes, the way a machine's window does in most mods, and the arrow says so when hovered - in HEI's own words, so it is already translated. The arrow rather than the thin progress bar at the edge of the window, which is where nobody looks. Only with a recipe viewer installed.

### API

- **A window that paints itself can be more than one rectangle.** The painter that draws a window at any
  size drew a rectangle and nothing else, so a screen whose top half is wider than its bottom - a big
  crafting grid over a player's inventory - had to leave the corner beside the inventory as blank panel.
  A panel may now be asked to leave some of its sides unframed, which is all such a shape needs: the band
  that carries on is drawn second without the edge the two share, its fill covers the frame the first one
  drew there, and what is left standing where it stops is the step.

- **Breaking a Molecular Assembler mid-craft no longer makes a bucket out of nothing.** When a pattern
  takes a filled container and hands the empty one back, the network keeps the contents and not the
  container: the crafting cpu draws the fluid out of storage and the container is assembled on the spot,
  into the machine. It never was an item the network held, which is why it is destroyed rather than handed
  back once the craft is done - but a machine broken while the craft was still running dropped it like any
  other ingredient, and so did the window if the player simply took it out of the grid. Both now destroy
  it, and the craft fails the way a broken machine always fails. Nothing changes for a container a player
  put in themselves: that one is real and stays real. Which squares those are is sent to the client, so
  the slot simply does not pick up rather than letting the click through and snapping the item back a
  tick later - for drawing only, though: what the server lets go is asked of the machine itself, since
  that copy is a tick old, and a craft finishing inside that tick left it clear while the grid already
  held the next container.

- **A pattern that substitutes says so, whatever kind of pattern it is.** Both the tooltip and the window
  the view key opens asked whether the pattern was a crafting one before showing anything about
  substitution, because only a crafting pattern could substitute here. An addon's pattern for its own
  machine can, and did - it just had no way to say so, so a pattern encoded with the toggle lit looked
  exactly like one encoded without it. Both now ask the pattern instead of guessing from its shape. A
  stock processing pattern shows neither line, as before, since for it the answer really is no. The view
  window shows an icon per answer for the same reason: a crafting pattern has both toggles on offer and
  shows both, lit or crossed out, while any other pattern shows only what it actually does - an icon
  crossed out promises a switch that is not there.

- **A pattern can say what the view window calls it.** That window named every pattern from one question -
  crafting or processing - so a pattern for a machine of an addon's own was headed "Processing Pattern",
  which describes its shape and not what it is. A pattern may now give the window its own name.

- **A pattern mode is told to name the gaps in what it draws beside the window.** What a mode puts outside
  the window is named to the terminal so that a recipe viewer keeps off it, and a strip left between two of
  those rectangles is screen the viewer will use - a dozen pixels is enough for it to fit a column of its
  list into, over the window's own right edge, which reaches a little further than the window is wide. And
  no more than the gaps: a rectangle covering screen the panel does not draw on is a hole in the viewer's
  list for nothing. Said on the method rather than worked around, since only the mode knows what shape it
  means to occupy.

- **A screen that sizes itself to its contents can say where the network tool's slots go.** Where the
  three by three a network tool opens is drawn was a number written into the container, measured for a
  window of the usual width - so a screen wider than that had the toolbox land inside it, with nothing
  drawn behind it. It is a pair of methods now, and the default is the number that was there.

- **Which squares of a recipe the network can fill in for itself is part of the api.** A square holding
  a full bucket, where the recipe hands the empty one back, is a square the network never has to keep
  full buckets in - it fills an empty one from what it stores. Working out which squares those are was a
  method inside the pattern terminal's own helper, so an addon encoding patterns on a bench of its own
  could only copy it and drift. It is `FabricatedSlots.find` now, and AE2's own pattern uses the same
  call as anyone else.

- **A pattern's tooltip names only the first few of what it takes and makes.** A pattern from a bench
  nine squares across has up to eighty-one ingredients, and printing all of them ran off the top and the
  bottom of the screen - the same thing a storage cell's tooltip used to do before it was cut to five
  rows. Five of each now, then how many more there are, in the same grey the cell uses. The view the key
  opens still draws the whole recipe, and the tooltip's last line still says which key that is.

- **The pattern view lays a recipe out at the size the pattern says it is.** It worked the grid out from
  how many squares a pattern had and took the square root, which is right for every square bench and
  wrong for any other - a recipe two squares across and eight down would have been drawn four by four,
  with its shape lost. Patterns have stated their own width and height since bigger benches were allowed
  at all, so the view asks rather than guesses.

- **An addon's pattern tooltip reads like AE2's own.** What a pattern makes, what it takes, whether it
  substitutes, who encoded it and which key opens its view were written into AE2's pattern item, so an
  addon could only retype all of it and have it drift - in wording, and in every language it had been
  translated into. Those lines come from one place now, beside the storage cell's tooltip, which has
  been shared with addons in the same way for years.

- **The pattern view opens on an addon's pattern too.** The key that shows what a pattern holds - its
  ingredients laid out as they were encoded, and what they make - answered only AE2's own plates. It
  asks the pattern now, whoever wrote it. Nothing else had to change for a bigger bench: the view works
  its grid out from how many squares the pattern has rather than assuming three by three, so a
  nine-by-nine recipe lays itself out correctly the first time it is opened.

- **An addon's pattern is drawn as what it makes, like AE2's own.** Holding the view key over a plate
  swaps it for the thing it crafts, so a shelf of patterns reads as its contents rather than as a row of
  identical plates. That was written against AE2's own pattern item by name, so a pattern from an addon
  stayed a plate; the same was true of the slots in the interface and the pattern terminal, which show a
  pattern as its result without any key held. All three ask the pattern itself now, and a pattern that
  wants to be recognised by something other than its first output - one output standing for a whole
  multiblock craft, say - names it. What every plate on screen is drawn as is remembered between frames
  in one place rather than one cache per kind of pattern.

- **A pattern may say what its craft leaves behind.** What a crafting grid was left holding once the
  craft was done was worked out one way and one way only: the container item, an empty bucket for a
  filled one. A recipe from another mod may leave something else in a square - Extended Crafting's
  tables can substitute whatever the recipe names - and the network had no way to hear it. Worse, the
  rule was read in two places that have to agree: the machine handing leftovers back, and the crafting
  CPU booking beforehand what it expects to get. A pattern that answered one of them and not the other
  would have desynchronised the job, so this could not be fixed on the machine's side alone. A pattern
  may now name the whole grid's leftovers, and both places ask it. A pattern that says nothing behaves
  exactly as before. The grid is asked once per craft rather than once per square, because working the
  answer out can cost a recipe look-up and a nine-by-nine grid has eighty-one of them.

- **A pattern mode's panel can hang a plate of its own beside the window.** A panel names the band the
  terminal sets aside above the player's inventory, and a grid nine squares across needs a band so deep
  that the window stops fitting on a small screen. A panel may draw its plate anywhere instead - beside
  the window rather than above the inventory - and it says where it did. The terminal then centres the
  window and the plate together, rather than centring the window and letting the plate run off the edge
  of the screen, and a recipe viewer keeps its list off the plate the way it does off the terminal's own
  column. A panel whose plate holds everything can ask for no room above the inventory at all: the window
  is then drawn as if the terminal had no mode on, name and all, and the list of what the network holds
  keeps every row the screen has.

- **A pattern mode's panel can take the view cells onto itself.** The column the cells sit in is drawn
  beside the window, which is where a panel with a plate of its own wants to be, so the two together were
  two columns of width for one panel. A panel may say the column is not to be drawn: the window gives up
  that width, and the panel is handed the cells to put where it likes. The cells go back to their column
  when a mode that wants them there comes on screen.

- **The jar carries the one Mouse Tweaks interface every screen of ours implements.** An addon that
  extends a screen of this fork could not be compiled at all without it, and Mouse Tweaks' own jar is no
  use to a compiler: it names Minecraft's classes the way the game ships them rather than the way a mod
  is written against them. Nothing changes where Mouse Tweaks is installed - the interface is the same
  one either way.

- **A slot a pattern mode's panel draws itself lights up under the cursor.** A panel may draw a square
  nothing holds - what an addon's bench would make of what is in the grid - and that square stayed dull
  while every other slot on the screen washed pale under the cursor. The terminal lends the panel that
  wash, so a square the player can point at behaves like one.

- **A pattern mode's panel answers a recipe look-up for what it draws itself.** A panel may draw
  something no slot holds - what an addon's bench would make of what is in the grid, say - and over that
  the recipe keybinds did nothing, because the terminal knew only about slots. The panel is asked what is
  under the cursor wherever a slot is not, so a result the player can see is one key away from its recipe.

- **A pattern grid of items takes one of each, and has no amount to type.** Whether a square of the
  pattern terminal holds a quantity was decided by the mode - anything but crafting did - rather than by
  the square. An addon's bench is a recipe's shape like the crafting grid is, so its squares offered a
  middle-click to set an amount that means nothing on a bench, and a stack dropped into one was encoded
  as that many. The square is asked now, and an items-only one holds exactly one.

- **The pattern terminal's mode tab is the crafting-processing toggle again.** It opened the mode picker
  while an addon's mode was on, which is what the button beside it already does - two buttons, one job,
  and no way back to the pair without the list. The tab swaps crafting and processing as it always has,
  and from an addon's mode it returns to crafting.

- **A button under the open mode picker keeps quiet.** The list of modes draws over whatever is behind
  it, and the slots under it already ignore the cursor, but a button did not: it went on showing its
  tooltip through the list, with the two drawn over each other. A button the picker covers is no longer
  under the cursor.

- **The mode picker opens beside the button that opens it.** Its place was measured from where the mode
  tab sits in the built-in panels, so with a panel that puts the button somewhere else the list appeared
  across the middle of the grid.

- **A pattern mode's panel places the terminal's own slots and tabs.** Where blank patterns are kept,
  where an encoded one lands, the mode tab and the button that lists every mode were all fixed at the
  places the built-in panels use, which sit inside anything wider than a three-by-three grid: an
  addon's bench drew its own grid straight over them. A panel places each of them the way it places
  its buttons, and the terminal puts its slots back where they belong before every layout, so what one
  panel moved is not still moved under the next. A button a panel puts outside the window is reported
  to HEI, which keeps its item list off it.

- **A pattern mode's panel can be any size, and knows where it is.** Three things the panel api promised
  and did not do, all found by writing the first panel outside AE2. A panel that named no window texture
  was given the crafting panel's, three-by-three matrix and all, showing through whatever it drew; it
  gets a plain plate of its own height now. That plate is also the only way a tall panel can be drawn at
  all: the room above the player's inventory used to be cut from the window texture in one piece, and a
  window texture is 256 pixels tall, so anything past about eighty pixels of panel read off the bottom
  of the sheet and came out as garbage - a nine-by-nine bench needs more than twice that. A panel's
  height was also read only when the mode changed, so one that changes size kept the window it started
  with; it is read every frame now. And the two calls a panel draws its own background with ran before
  the window was translated under them, so they wanted screen coordinates while everything else a panel
  draws wanted the window's - they take the window's now, as documented.
  A panel that paints itself is given the two things it would otherwise want a texture for as well: the
  same sunken well at any size, and a flat rectangle.
  A panel that paints itself is given the two things it would otherwise want a texture for as well: the
  same sunken well at any size, and a flat rectangle.

- **A crafting pattern may be bigger than three by three.** The size of the crafting grid a pattern's
  ingredients are laid into was written into the network in two places, so a pattern from an addon's
  larger bench - Extended Crafting's five, seven and nine wide tables, say - had nowhere to say so and
  would have been handed a three-by-three table with its ingredients running off the end. A pattern now
  states its own `getTableWidth()` and `getTableHeight()`, three by three unless it says otherwise, and
  both the crafting cpu and a batched plan lay the table it asks for. The Molecular Assembler refuses a
  pattern whose table is wider than its own nine slots rather than overflowing them, so a bigger bench's
  pattern goes to that bench and not to the first assembler beside the interface.

- **An addon's upgrade card installs with a sneak-click like AE2's own.** Putting a card into a machine without
  opening its screen was written into AE2's own material item, so a card from an addon simply did nothing. It is
  `UpgradeCards.installHeldCard` now, which AE2's cards call as well, and an addon's card calls from
  `onItemUseFirst`.

- **An addon can add a cable of its own.** A `CableStyle` - one set of cable textures, for every shape and every
  colour - registered in `CableStyles` and named by a cable part's `getCableStyle()` is what the cable bus then
  draws that cable in, with AE2's own shapes, channel lights and connection rules unchanged; every style's
  textures are stitched into the block atlas when the cable bus model loads, so a style has to be registered
  during client pre-initialisation. Two smaller things a cable outside AE2 needed: the part asks its item for
  the colour it was placed in (`IColoredPartItem`) instead of assuming AE2's own part item, and which item
  painting replaces it with is a method on the cable rather than a list of AE2's five.

- **An addon can add a mode to the pattern terminal.** Crafting and processing used to be the only two, a
  switch in the terminal and in every packet that touched it. They are now the first two
  `PatternEncodingMode`s registered in `PatternEncodingModes`, and an addon registers its own the same way: the
  grids it edits, which recipe categories it takes, and how it turns what is in its grids into a pattern and
  back. Every pattern terminal, wired or wireless, keeps each mode's grids and saves them. Moving a recipe from
  HEI picks the mode that takes its category and falls back to processing, so a recipe lands in the right mode
  in one step instead of the terminal switching first and the recipe following. The two tabs are one tab now,
  showing the mode the terminal is in; clicking it opens a row of every mode to pick from. A terminal saved in
  crafting or processing mode opens in the same mode.

- **A mode draws its own panel in the pattern terminal.** A `PatternModePanel`, registered per mode from the
  client alone, says how much room the terminal sets aside for it, places its grids' slots, draws whatever it
  likes around them and owns its own buttons; the terminal keeps only encode, clear and upload, and lets the
  panel put them where its layout has room. A panel that will not fit above the player's inventory can show a
  screen of its own over the same container instead. Crafting and processing are drawn by two such panels now,
  so the terminal has no mode of its own left in it, and what a panel can do is what those two needed: the
  three-by-three grid with its substitution toggles and the green hint, and the paged grids with the amount
  buttons in the gap between them.

- **An addon can reach a network through a player's wireless terminals without a word to the player.**
  `WirelessTerminalAccess.reachable` returns every terminal the player carries that is linked, charged and in
  range, where `run` stops at the first and tells the player why the others could not answer. That suits pick
  block, which the player asked for; it does not suit work that happens unasked and often, such as a tool
  drawing on the network every tick, which would fill the chat.

- **An addon can put a switch on every wireless terminal.** A `WirelessTerminalToggle` - an id, whether it
  starts on, two icons from the addon's own texture and a tooltip - registered in `WirelessTerminalToggles`
  appears as a button in the settings drawer of every wireless screen: the terminal, the crafting and pattern
  terminals, and the wireless interface and pattern access terminals. What it is set to lives in the terminal
  item, the way pick block does, so a terminal on the belt can be on while a spare in a chest is off; the mod
  only stores and shows it, and the addon reads it with `isOn(terminal)`. The pick block switch is an enum
  setting of the mod's own and an addon cannot add to that enum, which is why this is a registry.

- **A recipe's mana, energy or anything else drawn beside it goes into a pattern with the recipe.** Moving a
  recipe from HEI into a processing pattern took what the recipe screen lists as ingredients, and a machine
  that draws what it costs as a bar - Botania's runic altar and its mana - lost it on the way. An
  `ExtraInputProvider`, registered in `ExtraInputProviders` under the uid of a recipe category, is handed the
  recipe's inputs and outputs as the screen shows them and says what else it takes; that goes into the free
  slots after the listed ingredients. The recipe is found again by what it shows because a recipe layout does
  not give out the recipe behind it.

- **An addon's storage cell comes apart in a crafting grid.** An empty cell placed alone in the grid gives back
  its component and housing, but the recipe knew only the mod's own item and fluid cells by name, so a cell
  from an addon could be taken apart only with Shift and right-click in hand. It now takes apart any cell built
  on `AbstractStorageCell`, whose component is reachable through `getComponent()`.

- **An addon's P2P tunnel no longer copies the mod's models.** `P2PTunnelModels` in `appeng.api.parts`
  holds what a tunnel looks like in each state, and `registerTunnelType(name, stack, models)` registers the
  type and those models in one call. The class behind the built-in tunnels was not visible outside the mod,
  so the gas tunnel of Mekanism Energistics carried a copy of it.

- **An addon's key type can be handed to the pipes of other mods.** An ME Interface offered its stock as an
  item handler and as a fluid handler, and those two were written into it by name, so a key type registered
  by an addon had no way to reach a pipe, a tank or anything else that asks a block what it holds - the
  addon had to patch the interface to be seen at all. A machine's slots are a `GenericInternalInventory`
  now, and `GenericInventoryAdapters` is where a factory is registered that builds one of the platform's
  handlers over it; items and fluids are registered by the mod itself through exactly that path. Modern AE2
  splits it the same way, one capability for the stock and adapters registered over everything that has it.
- **A machine builds each of those handlers once instead of once per question.** The interface made two new
  objects every time anything asked it for a fluid handler, and pipes ask their six neighbours every tick -
  Mekanism's tubes do it whether or not they are pulling from that side. Each handler is now built the first
  time it is wanted and kept for as long as the machine lives, which is safe because a handler is a window
  on the slots rather than a copy of them.

- **An addon's key type can be taught to the recipe viewer.** Everywhere the mod and HEI met, the mod asked
  whether something was an item or a fluid and had no answer for anything else: a recipe with a third kind
  of ingredient was moved into a pattern without it, the recipe keybinds did nothing over such a row, and it
  could not be dragged into a filter, a pattern slot or a search box. `IngredientConverter` says what one of
  the viewer's ingredients is as a `GenericStack` and what one of ours looks like to the viewer, and
  `IngredientConverters` is where they are registered. Items and fluids are registered by the mod itself, so
  a type of an addon's takes exactly the same path rather than being bolted on beside two built-in cases,
  and a recipe's ingredients of every registered kind now go into a processing pattern in one pass. The
  interface is named after the ingredient's class rather than the viewer's own type object, because nothing
  of a recipe viewer's API belongs in `src/api`. Upstream AE2 has the same pair for REI.
- **Dragging a container out of the viewer offers what it holds, whatever that is.** A bucket dropped on a
  pattern slot or any filter slot was read through the fluid system alone; it goes through the
  container-item strategies now, the same ones a click in the terminal uses, so a container an addon
  registered gives up its contents the same way. The left and right button still mean the contents and the
  container itself.

- **A storage mounted on a network can say it keeps nothing it is given.** `IStorageSink` marks a mount that
  accepts a stack and passes it out of the storage system altogether - a formation plane placing it in the
  world, a crafting job carrying it off to whoever ordered it - or one whose contents stand still whatever
  moves through it, as a creative cell's do. Without it the network counts what it handed such a mount as
  stored there; see the fix below. It is `IStorageChangeSource` saying nothing at all, so an addon needs to
  implement nothing beyond naming it.

- **An addon's window can take the amount screen too.** Typing an amount into a filter slot - the middle
  click that opens the number pad - needed the server to work out which screen the click came from, and it
  did that by looking up the container's class among the mod's own screens. An addon's window is registered
  through `GuiWrapper` and has no class to find, so the click did nothing there. The container says where it
  came from now, through `AEBaseContainer.getOriginGui()`, which answers with that same lookup by default
  and which an addon overrides with its own bridge. Nothing in the mod behaves differently.
- **A machine can push what it makes through chosen faces, of any kind of stack.** `IAutoExportHost` names what a machine exports by key type and may refuse a face; `AutoExport` keeps the faces, saves them, reads the old on/off setting, and pushes through `StackExportStrategy`, so a machine making fluids or an addon's keys needs no code of its own to move them. `GuiAutoExportPanel` is the button and the panel a screen attaches, and `RelativeSide` names a face from the block's point of view. The Inscriber is built on it.

### Network Tool

- **A machine's drain includes what it uses while it works.** The Network Tool listed each machine's idle drain
  and nothing more, so a Molecular Assembler, an Inscriber or a Charger read 0 AE/t however hard it worked,
  while the network's total, which is counted separately, was right - there was no telling what the power went
  on. Those three now report what they drew over the last second, and the tool adds it to the idle figure. An
  addon's machine does the same through `IPowerUsageReporter`.

### Autocrafting

- **Patterns follow a GroovyScript reload.** `/gs reload` changes recipes without the event AE2 clears its
  pattern cache on, so a crafting pattern went on making what the old recipe made, or offered a recipe that
  was gone, until the game restarted. After a reload every interface decodes its patterns again against the
  new recipes, and the network relearns what it can craft; crafts already running finish as they were.

- **An interface hands a pattern of fluids or mana alone to a block with no item slots.** It looked for a
  place to put items before anything else, so a pattern with nothing but fluids in it was never given to a
  plain tank, nor a pattern of mana to a mana pool, although the export strategy would have filled either.
  A pattern that has no items no longer needs anywhere to put them.

- **An interface hands a pattern to a Matter Condenser, so singularities can be autocrafted.** The condenser
  offers itself as ME storage, and the interface took anything that does for a neighbouring network: it
  looked for the network, found none, and passed the condenser over without trying it as a machine. Only a
  network node is treated as a network now; the condenser is handed the pattern like any other block, and a
  pattern of 256,000 items for one singularity goes in whole.

- **A pattern is not decoded from scratch every time the chunk holding it loads.** Reading an encoded
  crafting pattern means offering its grid to every recipe in the game until one matches, and that happened
  anew for each pattern each time the machine holding it came back: a player flying home paid one full scan
  of the recipe registry per pattern in every interface, assembler and pattern provider in the chunks
  loading around them, all in the tick they loaded. What a pattern encodes never changes - re-encoding makes
  a different item - so the recipe found for it is remembered, misses included, since a pattern whose recipe
  has gone is the most expensive to read and the least likely to be thrown away. Measured over vanilla's
  recipes alone, reading a pattern falls from 82 to 14 microseconds; the part removed is the scan, which
  grows with the number of recipes installed, while the part left does not - so a pack with thousands of
  them saves far more than this. What is remembered is dropped whenever recipes are registered again.

- **A machine that runs many crafts at once can be handed them at once.** A crafting CPU sends a machine
  one craft per call, and each call draws the ingredients, charges the power and records what is owed all
  over again - fine for an assembler that holds one craft, and a thousand repetitions a tick for a machine
  holding a thousand. Such a machine can now say how many copies of a pattern it will take, and gets them in
  one call: the ingredients for every copy are drawn together and everything is booked once. Every copy
  shares one table, so each slot is given one ingredient for the whole batch - a substitute that runs short
  makes a smaller batch, and the next one takes the other option - and a batch is worked out before
  anything is drawn, so it never has to be handed back halfway. A batch still uses one of the CPU's
  operations per copy, so crafting co-processors mean exactly what they did; what falls is the work of
  handing the crafts over, measured at 6.6 milliseconds for a thousand copies one by one against 0.008 as
  one batch. Nothing in AE2 itself takes batches - a molecular assembler holds one craft - so this is for
  addons, through `ICraftingMedium.maxCopies`.

- **A crafting CPU reads what it holds without copying it.** Checking whether a craft can go ahead, and
  gathering its ingredients, copied the CPU's whole inventory once for every slot of the pattern, for every
  pattern, every tick - so a large job holding thousands of kinds of items made thousands of full copies a
  tick only to look one of them up. The status window did the same for every line it drew. They read the
  inventory itself now. An ingredient used to the last is dropped from it rather than left behind at zero,
  so a finished CPU still sees that it is empty and hands everything back as it did.

### Multiblocks

- **A block says how large the multiblock it belongs to may be built.** The controller and every block a
  crafting CPU is made of now carry the limit in their tooltip, so it is read before the eighteenth block is
  placed rather than after. The CPU already named its limit, but only in the refusal that came once the CPU
  was too big; the controller named it nowhere at all. Both numbers come from the config, and a crafting CPU
  that must stay inside one chunk says that too, on a line that appears only where the option is on. The
  limits a player is shown are the server's: they are sent as the player joins and put back on disconnect,
  because the tooltip is drawn from the client's own config file and nothing made that file agree with the
  server it is playing on. An addon with a multiblock of its own registers its limits the same way and gets
  both the line and the sync.

### Fixes

- **A machine that moved things the moment its network told it about a change could crash the server.**
  A network hands its watchers - level emitters, monitors, interfaces - what changed once a tick, in one batch.
  A watcher that moved something, or asked what the network held, while that batch was being handed out
  started it over from inside itself and emptied it under the first pass, which ended the server tick with a
  NullPointerException. What a watcher moves now waits for the next batch, and the network is counted in full
  before anyone is told about it.

- **A block whose chunk unloaded before it was ready no longer leaves a ghost of itself on the network.** A
  machine joins its network at the end of the tick in which its chunk loads. A chunk that loaded late in one
  tick and unloaded early in the next let it join anyway, after it had already been unloaded, and nothing
  ever took that ghost off again until the server restarted. Most ghosts sat alone and unseen, but a wireless
  connector's kept linking itself to its hub, so the network visualiser drew a dozen dead beams beside the
  real one, and each ghost drew the link's power.

- **Typing P into a search or name box no longer opens the pattern or cell under the cursor.** The key that
  opens a pattern's view stands aside while a box has the keyboard, but eight places never said that theirs
  had it: the Pattern Access Terminal, the Crafting Plan's tree, the crafting CPU list beside three screens,
  the ore dictionary storage bus, pattern upload, the amount screen, the renamer and the Quartz Cutting Knife.

- **A recipe with missing items no longer crashes the game in HEI 4.35.1 and later, the oldest HEI accepted
  now.** HEI gave the call that asks a recipe's move-items button whether it can transfer its old name back,
  and the mod still used the name from 4.35.0.

- **An addon's pattern mode no longer puts a recipe in the wrong squares on a server.** The terminal numbered
  the modes' squares in the order the modes were registered, and the client and the server need not register
  them in the same order. A recipe moved in from HEI then landed shifted, and a pattern was encoded from squares
  the player never filled. They are numbered by the mode's id now.

- **The game no longer crashes on start with HEI 4.35.0, which is now the oldest HEI it accepts.** HEI
  gave the method every click in a screen passes through a new parameter, and renamed the call that asks
  a recipe's move-items button whether it can transfer, so neither of the two places the mod reaches into
  HEI matched any more.

- **A server that stops before its world has loaded no longer throws a second error on the way out.** When
  another mod crashed it during startup, AE2 went on to tidy up world data that had never been made, and
  that failure buried the real one in the log.

- **An item clicked onto a fluid's or essentia's row in a terminal goes into the network.** A left click there
  always asked to fill the held item, so anything that was no container for it - a stone, say - stayed in
  hand. It is filled only when it is such a container, or the hand is empty; otherwise it is stored, as on an
  item's row.

- **A wireless terminal's card plate stands clear of a pattern mode's side plate.** Beside a mode that hangs a
  plate of its own off the window, the card plate was pushed right up against it, with no gap, and stayed at
  its usual height whatever the plate beside it did. It now keeps the gap every other plate keeps and lines
  its top up with that plate's.

- **A lone crafting machine behind an interface is fed as fast as it works.** After a refused push the CPU
  waited before asking that interface again, twice as long each time up to a second, which spares it
  simulating a push into a full chest every tick. A machine that is merely busy - a molecular assembler, or an
  addon's assembler whose queue is full - refuses the same way, so one such machine on an interface spent most
  of its time idle while the CPU waited, and a second or third machine on the same interface hid it. The wait
  now grows only for the expensive kind of refusal.

- **A machine that takes several copies a tick gets them from an interface block with other neighbours.**
  An interface hands consecutive patterns to the machines around it in turn, and a machine it has just served
  waits for the others. When the rest were a cable or anything else that takes nothing, the second copy of the
  tick went nowhere and the machine got one copy a tick however fast its cards were. An interface whose
  remaining sides all refuse now offers the pattern to the ones it has already served.

- **Ctrl+Move Items orders the missing ingredients in every terminal with a crafting grid**, not only in the
  crafting terminal. It checked the recipe on a three by three grid against the game's own recipe list, so a
  terminal with a bigger grid or recipes of its own - an addon's extended crafting table, an arcane workbench -
  never passed and nothing was ordered. It now asks the terminal, which knows its grid and its recipes.
- **A partitioned storage bus no longer counts what its filter hides.** With inaccessible items not
  reported, the default, a bus shows only what it can hand out, but a storage that tells the network when it
  changes - a tank, a gas tank, a Thaumcraft jar - had every change passed on regardless of the filter, so
  the first time a tube filled it, a fluid or an aspect outside the partition turned up in the terminal all
  the same. Changing the filter, the access or the cards now tells the network what that hid or showed; it
  went unheard before, and so did the filter when the bus was pointed at another block, so a terminal kept
  showing the old contents until something else made the network count again.

- **A Molecular Assembler's cards stop making each craft dearer past one a tick.** Its power tax grows
  with its speed, and it was paid on the whole speed however little of it the craft still needed, so the
  bill rose with the square of the cards while the assembler never made more than one craft a tick. AE2's
  own cards never got that far; an addon's worth several points each did, and five of them asked about
  85,000 AE/t for what seven points already buy for 1,000. The tax stops growing at one craft a tick, and
  the assembler pays only for the progress its craft still needs.

- **A Formation Plane counts its cards by their points.** How much it throws at once was read from how
  many of AE2's own Acceleration Cards it held, so an addon's card, worth several points, went into the
  slot and did nothing. It reads the points now, as a bus does, and takes from the network no more than
  the one stack it can throw: with four cards it took 96 and put back the 32 that did not fit, paying for
  all 96.

- **What a pattern mode draws itself is marked craftable, as a slot is.** The result an addon's mode shows
  beside its plate - what a fusion or a big table would make - was drawn without the "+" a slot puts on
  something the network can already craft, so the same item carried it in the crafting mode and not in
  those. It is drawn the way a slot draws it now, amount and all.

- **A wireless terminal's cards stand clear of a pattern mode's plate.** The three card slots hang beside
  the window at a fixed place, and a mode that draws a plate of its own there covered them, slots and all.
  They move out past the plate's right edge while such a mode is open, and back when it is not.

- **Uploading from a wireless pattern terminal left the pattern in its slot.** The upload emptied the slot
  in the terminal item, but an open wireless terminal keeps its slots in the window until it next saves,
  so the pattern stayed on screen - and was written back over the item on the next change, leaving a copy
  in the terminal as well as the one in the interface. The same went for taking an upload back. Both now
  go through the open window. The button also clicked twice on a successful upload: once for the press,
  as any button does, and once more from the server, which only a row of the target list needs.

- **A well accelerated Molecular Assembler stopped sparking.** How fast the machine is running is sent to
  everyone nearby so that the item it made can be shown spinning inside it for as long as the craft took,
  wrapped in sparks - and that number was sent as a single byte, which held every speed the stock
  acceleration card could reach and nothing beyond it. Enough acceleration behind the assembler and the
  speed wrapped negative, so the item still appeared but no sparks were thrown around it and it vanished
  in three ticks. It is sent whole now. The sparks are also capped at what the fastest stock assembler
  throws, so that a machine running many times faster does not bury itself in them.

- **A pattern that says it substitutes now substitutes.** Planning a job ignored a pattern's substitutes
  unless a config option was switched on, and that option was off by default - so a pattern with the
  toggle lit still demanded the exact item it was encoded from, and a job failed for want of an
  ingredient the network could have swapped. The option is gone rather than turned on: it came from
  Applied Energistics 2 Unofficial Extended Life in 2022, where it guarded the recursive crafting tree
  that this fork has since replaced, and it only ever reached planning - a job already pushed to a
  machine substituted regardless, so as a switch it never did what it said. What the network may put in
  a square is the pattern's own toggle to decide, which is where a player sets it.

- **A pattern mode that draws itself no longer has a crafting grid painted over the player's inventory.**
  The pattern terminal's window texture carries the three-by-three matrix in the strip above the
  inventory, and a mode that paints its own panel somewhere else was still given that texture - so the
  matrix and its arrow were drawn across the inventory rows. Such a mode gets the plain terminal's
  window now, which is the same window without the matrix. The strip below the list is also drawn in
  full: it is eight pixels deep, where the window narrows and the scrollbar's own bottom is finished,
  and only three of them were being drawn, because the missing five used to arrive as part of the
  matrix's own art.

- **Leaving a world crashed on Java 11 and newer.** A grid's saved state was turned into text with a JAXB
  class that no Java since 10 ships, so the very last thing a world does - writing its grids out - died
  with a `NoClassDefFoundError` under Cleanroom. It uses `java.util.Base64` now, which writes byte for
  byte what the old one did, and reads leniently so that nothing already saved is rejected.

- **Painting anything with the Colour Applicator crashed the game.** The applicator takes its paint and its
  power in the same call on both sides, so that the client can show at once whether the block took the
  colour - but a cell's contents are only a summary on the client now, and taking something out of one
  there is refused outright. The client asks the question and the server is the side that spends; the
  cable is still painted the moment it is clicked. Both ways in were affected: clicking a cable with the
  applicator, and placing a cable with it in the off hand.

- **A Mekanism pipe or transporter did not attune a P2P tunnel.** A mechanical pipe should turn a tunnel into
  a fluid tunnel and a logistical transporter into an item tunnel, but both were registered under the item
  name Mekanism used before 1.12, which no longer exists, so nothing was registered at all.
- **A conversion monitor poured and filled only fluid containers.** Showing a gas, it took a Mekanism gas tank
  for an ordinary item: right-clicking did not pour the tank in, and left-clicking did not fill it. It asks
  the registered container kinds now, as a terminal does. Whatever the network or the container turns down
  halfway goes back where it came from, instead of being logged as an error and lost.
- **Clicking a filter slot with an addon's container set nothing.** Holding a tank of an addon's kind of
  content - a Mekanism gas tank - and left-clicking a filter slot should set the filter to what the tank
  holds, as a bucket sets it to water. The window asked every registered kind of container what it held, but
  the server only knew fluids, so the click was sent and then did nothing. Both sides ask the same now.
- **A monitor watching an addon's kind of content showed nothing.** A storage or conversion monitor set to a
  gas drew neither its picture nor its amount, because the face knew how to draw an item and a fluid and
  stopped there. It draws any other kind the way a terminal does now.
- **A storage bus counted everything twice after a world load.** Loading a world joins the network together
  piece by piece, so a bus is let go by one piece and picked up by the next. Letting go never stopped it
  listening to the block it faces, and being picked up started it listening again - so one item put into a
  chest showed as two, until something made the network count from scratch. A bus now stops listening when
  the network lets go of it.
- **An interface's fluid slots gave their size as an eighth of what they hold.** Asked by a pipe or a probe,
  each said four buckets while holding thirty-two, because the answer was the standard size of a fluid slot
  rather than the interface's own. What actually went in was never limited by it; only the number shown was
  wrong.
- **A storage bus mounted nothing until the block in front of it changed.** It asked whether it had anything
  to offer the network before it had ever looked at what it faces, so on placing one - and on every world
  load - it offered nothing; and with nothing mounted it counted as idle, went to sleep, and never got
  another tick in which to look. Only a neighbouring block changing woke it, which is why one placed against
  a full chest showed the chest at once but one loaded with the world showed nothing until something was put
  in or taken out.
- **A storage bus serving two kinds of content at once never told the network they changed.** A block that
  offers both an item handler and a tank - most machines of Mekanism, Thermal and the like - is mounted as
  one storage made of both, and that combined view passed none of its parts' reports on. So anything done to
  such a block from the other side - a pipe filling it, a machine emptying it - left the terminal showing
  what was there when the bus was last mounted.
- **A storage bus that looked again did not say what had changed.** When the block in front changes in a way
  the bus cannot see through - a machine's side turned from input to output, a tank swapped for another - the
  bus resolves what it is mounted on again, and the network was never told the difference between the old
  contents and the new. It went on counting what was there before until something made it count everything
  from scratch.

- **The Pattern Access Terminal crashed the game on a pattern holder larger than an interface.** It laid every
  entry out as 36 slots, as an ME Interface has, so an addon's machine listed through `IPatternContainer` with
  more - a multiblock assembler with two pattern modules has 72 - crashed the client the moment its 37th slot
  was drawn. The terminal is told how many slots each entry has now, and **scrolls a row at a time** rather than
  an entry at a time: one step used to jump a whole entry, which for a machine of hundreds of rows skipped all of
  them. The button that points at a machine stays beside its top row while the rest of it scrolls past.

- **A terminal could show more of something than the network holds.** A network keeps a running total of
  everything mounted on it and is told what moved instead of counting the lot every tick; a mount that says
  nothing for itself has the network report on its behalf, and what the network reports is what it handed
  over. That is right for a cell and wrong for a mount that keeps none of it - and two of them keep none of
  it. The crafting service claims an item a waiting job needs before any cell can swallow it, and then hands
  it to whoever ordered the craft; a formation plane puts what it takes into the world. So an autocrafted
  item was counted once where it really ended up and once more where it never was, and an arrangement that
  crafts round in a circle - an export bus with a crafting card feeding an interface on its own network -
  grew that phantom every cycle without limit. Nothing could be done with the excess, because nothing held
  it: it could not be extracted by a bus or taken in a terminal, and it went away only when a cell was pulled
  out of a drive and put back, which makes the network count itself from scratch. Both mounts say what they
  are now. A creative cell is quiet for the same reason - it holds exactly what it held however much is put
  in or taken out.

- **A short recipe category left HEI's buttons hanging above it.** HEI stacks an entry's three buttons - transfer, favourite and bookmark - upwards from the bottom edge of the category, so a category shorter than the three of them together puts the top two outside its own entry, beside the entry above. The six in-world categories are as tall as whatever they have to say, and one with a short note or none at all was short enough for it. A category is never shorter than that column of buttons now, and what it holds stays centred in it.

- **An internal placeholder item was listed in HEI**, showing its own translation key as its name. The item exists only to carry a fluid or another non-item key where an `ItemStack` is demanded; it is on no creative tab, refuses to appear in creative search and deletes itself out of a player's inventory. But an item on no tab answers Forge's "which tabs are you on" with a list holding one nothing, and HEI reads that as leave to list the bare item without asking the item what it has to offer - which is nothing. It answers with an empty list now. It also has a name and a picture at last - a blank pattern - for wherever else a placeholder could be made to surface: a placeholder carrying nothing used to draw nothing at all, which reads as a missing model rather than as what it is.

- **Two lines in every log claimed this mod was broken.** The item and fluid key types are registered while Forge's new-registry event runs, and that event belongs to no mod in particular - so FML read the names `appliedenergistics2:item` and `appliedenergistics2:fluid` as an attempt to override something of Minecraft's and warned about a "Potentially Dangerous alternative prefix", which "in most cases indicates a broken mod". The names were always kept as given and nothing was ever wrong; the mod simply says who it is while those two names are set now, and the warnings are gone.

- **Spreading a stack across slots by dragging crashed an AE2 screen unless GregTech CE Unofficial was installed.** The screen keeps count of what is left of the stack in a field of the vanilla container screen that AE2's own access transformer never opened. GregTech's transformer opens it, so with GregTech installed it worked. AE2's transformer opens it now, together with the slot under the cursor, which the empty-slot hints read.

- **Waila showed a linked P2P tunnel as a raw key.** The four lines saying which side a tunnel is linked on, and how many tunnels are on the other end, asked for keys spelled one way while the language file spelled them another, so a tunnel with one output read `waila.appliedenergistics2.P2P_INPUT_ONE_OUTPUT`. They are named like the rest of Waila's lines now, which is also the spelling three of the translations were already using. Two more lines were broken the same way: Waila's line for what a charger holds printed the name of a constant rather than its translation, and a wireless terminal that had never been linked showed `AppEng.GuiITooltip.Unlinked`, a key no language file has - it says "Unlinked" in red now, like one whose link was cleared.

- The One Probe printed a P2P tunnel's frequency as bare digits with nothing to say what they were. The "Frequency:" label it was meant to go with had been sitting in the language file unused; the line uses it now.

- **Thirty-seven strings nothing asked for any more are gone**, from every language: the titles of the fluid bus, plane, emitter and terminal windows deleted when those parts were folded into the ordinary ones, tooltips for buttons that no longer exist, and the names of two items that no longer exist either. The constants behind them went too, along with six that had never had a string at all, and the translations that no longer matched any key English still has - mostly left behind by renames, such as the Interface Terminal becoming the Interface Configuration Terminal.

- Five debug blocks - the item generator, chunk loader, phantom node, cube generator and energy generator - had no name, so they showed their translation key and could not be searched for. They are named like the other developer tools now, `Dev.ItemGen` and so on.

- **An upgrade card's tooltip filed the portable cell and the Colour Applicator under "ME Storage Cells".** A card lists where it fits by group, and both tools gave the storage cells' group as their own, so the Energy Card - which no storage cell takes - claimed to fit one, and the applicator vanished into the same line on every card they share. A portable cell is listed under "Portable Cells" now, and the applicator under its own name.

- **A fluid amount on the crafting tree, the crafting plan, the CPU screen or a monitor was printed digit by digit whenever it was not a whole number of buckets.** Twelve million buckets and change read `12315561B` instead of `12MB`. The shared formatter has a branch for an amount that does not divide evenly into its unit, and that branch never looked at which form it had been asked for: it always printed the full count of buckets. The same branch is what a tooltip goes through, so an exact reading lost its digit separators too, printing `12315561.2B` where it means `12,315,561.2B`. It answers in the form it was asked for now - shortened for a screen, grouped for a tooltip - and the fractional digit is kept only while the number is short enough for it to mean anything, so a bucket and a half still reads `1.5B`.

- **A shortened amount stopped at the wrong suffix, and rounded up when it got there.** Six billion items read `6000M` rather than `6G`, seven and a quarter billion buckets read `7241MB` rather than `7.2GB`, nine million nine hundred and ninety-nine thousand nine hundred and ninety-nine items read `10M`, and one short of a million read `1000K`. One loop decided all of it, and it was wrong twice. It stopped as soon as the number fitted the width the form allows - four digits - so a bigger suffix that was sitting right there was never reached; the number stays under a thousand once any suffix is in play now, and the form's own width decides only whether to shorten at all. And it used the default rounding, which rounds up, so a reading could claim a whole magnitude that is not there; it rounds down now, the way the slot form already did and the way this file's own comment already said it should. The four readings above are `6G`, `7.2GB`, `9.9M` and `999K`.

- **A round amount printed a fractional zero it did not need.** A trillion of something read `1.0T` in a slot, where every other reading of the same number said `1T` - and the zero was spending one of the four characters a slot has to give. The pattern behind the slot form demanded a fractional digit whether or not there was one; its only other trick, writing `.5` for a half, could never fire, because that form is only reached once the number is too wide to print whole. It is the same form the rest of the file uses now, and there is one of it rather than two.

- **"Steps" and "To Craft" read the same number two different ways.** They sit one under the other on the crafting plan, and a job of a trillion showed `To Craft: 1T` above `Steps: 1.0T`: the first line used the form meant for a line of text, the second the form meant for a 16x16 slot. Their tooltips disagreed too - one grouped the digits by the mod's own rule and the other by whatever the machine's language settings said, so the two lines could be separated by a comma on one computer and a full stop on the next. Both lines and both tooltips go through one formatter now.

- **Of two patterns making the same thing at the same priority, one was invisible - and which one changed every time the game started.** The index a job searches kept the patterns for a key in a sorted set ordered by priority alone, and a sorted set drops what its comparator calls equal, so the second pattern for an item was never added. Priority defaults to zero, which means this was the ordinary case rather than a corner one: two ways to make the same ingot, and the network only ever knew one of them. Worse, which one survived came out of the iteration order of a hash map keyed by pattern, and a pattern's hash is its encoded item's - which vanilla does not define, so it is an identity hash that differs on every launch. A plan that worked before a reload could come back a simulation after one, with nothing in the world changed. The index is now built in the order patterns are offered and sorted by priority with a stable sort, so equal priorities keep that order instead of being thrown away; the useful half of the old behaviour is kept explicitly, by dropping a pattern only when the same *encoded pattern* has already been offered for that key - so one recipe sitting in ten interfaces is still one way of making it, and so is a pattern naming the same output in two of its slots. The two collections behind the offering order became insertion-ordered for the same reason. Inherited from upstream: GTNewHorizons' fork has the same comparator and the same sorted set.

- `/ae2 meteorites` ignored the range it was given and always listed 2000 blocks. The dispatcher passes a subcommand its own name as the first argument, so the range was read out of the word `meteorites`, which is not a number - and the failure was swallowed into the default.

- **The Interface Configuration Terminal wore a missing texture as an item.** Its model still named the Interface Terminal's face, which was renamed along with the part it belongs to, so the item was drawn with the purple-and-black placeholder - and flickered, because a display part stacks five faces on one plane and they only stay out of each other's way while most of each texture is transparent. A placeholder is opaque everywhere, so it fought all four of its neighbours for the pixel. The part in the world was never affected: it draws only the lit layers, and those were always its own, which is why it already looks unlike the terminal beside it. That front layer is invisible on every part of this family - the model reads a window of it that is transparent in all six of them, and the bezel a player sees comes from another layer - so it now names the same shared texture the others do. An orphaned model file for the debug replicator card, left behind by a rename and loaded by nothing, went with it.

- **Blocking mode never looked at fluids.** It asked the neighbour's item slots and nothing else, so a machine whose slots were empty but whose tank was full counted as free - and a pattern made of fluids was never blocked by anything at all. Blocking now also asks about every key type the pattern actually pushes, through the same registry a storage bus reads a neighbour with. It is named by key type rather than by fluid, so a type an addon registers - a gas, say - is covered with no code of its own, as long as the addon registers how to read a neighbour and not only how to push into one. Only the types a pattern really uses count, so a machine sitting in a coolant no recipe here asks for is still not busy with anything, and an interface carrying no such pattern pays nothing for this. Upstream AE2 has no such hole because its blocking reads the neighbour generically to begin with; GTNewHorizons' fork closes it only for its separate fluid interface, which is not a distinction this fork has - one interface serves every type here.

- **The wheel did nothing over a level emitter's filter.** Shift and the wheel step the amount on every other fake slot in the mod - an interface's stock, a pattern's ingredients - and Ctrl with them halves or doubles it. The emitter's filter took the same gesture and threw it away: the number drawn on that slot is the threshold the emitter watches for, which lives on the emitter rather than in the slot, so stepping the slot's own count changed nothing a type-only slot would keep. The threshold is stepped now, in the unit of whatever is being watched - one item or one bucket a notch, the same units the amount screen types in - and it goes down to zero, which is the emitter's usual setting and one the wheel could not otherwise reach. Nothing is stepped where nothing is drawn: a crafting card leaves the threshold governing nothing, and an emitter watching energy has no filter to read a unit from.

- **An item on a monitor shimmered against itself.** A layered item model keeps its layers thousandths of a texel apart - Forge puts the fluid in a bucket 0.002 in front of the metal and the cover 0.004 - and the monitor flattened the whole model to a ten-thousandth of a block to make it read as a picture, which left those layers fighting for the pixel. A flat model now keeps enough depth for its layers to stay in order, and is centred on the panel rather than placed in front of it, because the face rotation mirrors the depth axis on a wall but not on a floor. Models drawn as blocks are unchanged: they are turned to face the player and are sixteen units deep, so they still have to be squashed to nearly nothing, and their faces are real geometry that never fought. The enchantment glint survives, which it would not have had the depth simply gone unwritten - it is drawn only where the depth equals what the item put there.

- **A monitor can be set to a bucket rather than to what is in it.** Clicking one with a filled container always set the fluid, checking Forge's fluid capability before it looked at the item at all, so there was no way to have a monitor watch the bucket itself. A click now sets whatever is in hand; clicking again with the same item swaps the monitor to what that item contains, and clicking once more swaps back. Which items count as containers comes from the registered container strategies rather than from a hardcoded fluid check, so a key type an addon registers gets this with no monitor code of its own, and an item nothing claims - a Thaumcraft jar, say - simply stays on the monitor as itself. This is how upstream AE2 does it; GTNewHorizons' fork puts the same choice behind a held keybind instead. A conversion monitor set to a container item now trades that item, which is what it says it is watching.

- **A storage monitor read zero, and a fluid one showed nothing at all.** The part sent the client the key it was watching and whether it was locked, but never the amount, so every monitor in the world read "0" - and since a fluid with an amount of zero is not a stack at all, a fluid monitor had nothing to draw and stayed blank. The amount travels with the rest now, and the icon is drawn from the key alone, so a monitor whose network has run out still says what it is watching. The fluid on a crafting monitor was black: it is drawn in a vertex format that carries no lightmap coordinate and never set one, so it was multiplied by whatever darkness the previous draw had left. It also ignored the size it was asked for, which is why it sat too large on a crafting monitor, and it sampled a mirrored three-pixel strip of the fluid's texture rather than the texture - the code mixed up world units and sprite pixels. Fluids on both monitors now wear their own picture, lit and at the right size.

- **Taking a pattern expansion card out of an interface threw the patterns it paid for on the floor.** The rows a card buys are simply hidden once it is gone, and everything past the line was spilled on the ground the next time anyone opened that interface - a loss the player found out about by looking down, if at all. The card does not come out at all now while anything is standing in those rows, and a click that will not take it marks the patterns in the way in red, so it is clear which ones have to be cleared first. The spill is gone from the client side too, where it had been spawning items that never existed on the server.

- An interface the player had renamed lost its picture. The name a machine is listed under and the item drawn beside it come from one place, and a hand-written name replaced both - so the Pattern Access Terminal showed such an interface with nothing beside its name, and the screen that asks where to send a pattern left a hole where the picture belonged. The name is the player's and the picture is still the machine's now: renaming an interface says what it is for without hiding what it feeds.

- The column of buttons beside a terminal had grown to ten - sorting, direction, view mode, search box mode, keeping the search, pick block, terminal style, key types, pins and the wireless mode switch - which is taller than the window they stand beside and, on a small screen, taller than the screen. They are not all the same kind of thing, and now they do not live in the same place: what belongs to the whole client (the search box mode, whether a query is kept, the terminal style) and the rare things that belong to an item or a host (pick block, key types) sit in a drawer behind one button at the top of the column, while everything that works this particular screen - sorting, view mode, pins, "hide stored", "show missing only", "assemblers only", the power unit, saving the plan as an image - stays out where it can be reached in one click. The drawer opens as a column beside its own button, away from the window, the way the search mode panel and the wireless mode switch already open, and it is on all seven screens that carry those settings, so the terminal style is in one place rather than in seven.

- The Pattern Access Terminal was two rows shorter whenever JEI was installed. It reserved forty pixels of height for the item list, which is the one screen in the mod that did - the ME terminal beside it has never counted JEI when working out how many rows fit. That allowance was written before the mod told JEI where its widgets are; JEI moves its own list aside now, so the terminal is the same height either way.

- Everything a terminal draws beside its window - the button column on the left, the view cell panel on the right, the security station's two slots - was pushed 24 pixels down the moment JEI was installed, so the same screen looked different depending on which mods were in the pack, and ran out of room at the bottom 24 pixels sooner. That was written when nothing told JEI where those buttons were and they had to be moved out from under it; the mod reports every one of them as an exclusion area now, and JEI moves aside on its own. The shove is gone. The wireless upgrade plate hung under a hole left by the same 24 pixels - it had been placed against the view cell panel as that panel sat *with* JEI installed, so without JEI there was always a gap - and now sits two pixels under it either way, from a pair of constants the screen that draws the plate and the container that places its slots both read.

- The buttons standing to the right of the Crafting Plan, its tree and the Crafting Status were flush against the window, while every column of buttons elsewhere in the mod leaves two pixels between itself and the edge it stands beside. They leave the same two now, from one named constant rather than from each screen's arithmetic. The tabs along the top are unchanged: those overlap the window on purpose.

- Pressing the terminal style button could press the button under it. The window changes height, so the whole strip of buttons beside it moves - and vanilla walks a screen's button list to the end without stopping once a button's action has run, so the list rebuilt by the press was walked on into and whichever button the new layout had just slid under the cursor was pressed by the same click. In the ME terminal that was the key type selection sitting one place below, which opened a screen nobody had asked for. It only ever happened when the window grew, since a shrinking one moves its buttons back into the part of the list the walk has already passed, and it was waiting on all seven screens that rebuild themselves from a button - the crafting plan and its tree, the CPU, the network status, the ME terminal and both interface terminals. A click is now dispatched over the layout that was on screen when the button went down, whatever the button does, and the screen is laid out again once the mouse event is over.

- A search box was emptied by pressing a button beside it. Laying a screen out again builds its fields from scratch, and a rebuilt field started from what had been kept for the *next* opening of that terminal - so changing the terminal style or the search mode either cleared the box or, with "keep the search" on, filled it with the query from the last time the terminal was closed. The caret, the selection and the keyboard focus went the same way, so typing afterwards went nowhere until the box was clicked again. What is in a field now survives the screen being laid out again, a window resize included, and only a field's first build starts from what was kept - which is what the setting is about: reopening a terminal, not pressing a button inside one.

- The Pattern Access Terminal opened with its **Interface Names** box focused, so the first thing typed filtered by the name of an interface rather than by what is in one - the least useful of its three boxes, and picked by nothing but the order they were written in. The Interface Configuration Terminal beside it focused nothing at all, leaving no way to start typing without clicking first. Both now do what the ME terminal has always done: a box is focused on opening only while the search mode is one of the automatic ones, and it is the first box - recipe inputs, or configured items - not the one about names.

- The Crafting Plan's window was cut off at the bottom right, below the scrollbar: the corner where its right edge steps inward was missing, so the frame ended in mid-air. The footer was sampled from below that step, which is how the rows of an older layout - the "Crafting CPU:" button and the line repeating the selected CPU's storage - had been dropped when the CPU table took over their job. Those rows are gone the right way now: the foot is drawn as its top, one plain row repeated, and its bottom border, so nothing at either end is skipped and the foot can be any height. The Crafting Status, which never skipped anything, is unchanged in shape.

- A sunken well or a text field left its last `drawRect` colour set, so anything textured the screen drew afterwards came out tinted by it - a list drawn beside a window, say, turning grey because the unfocused search box above it had painted its frame in grey. Three call sites reset the colour by hand and a fourth had already forgotten; the well helpers and both text field classes clean up after themselves now, so the next one cannot forget.

- Right-clicking the Crafting Plan tree's search box did not clear it. Every other search box in the mod clears on a right click; that one was written without it.

- Renaming a machine with the quartz cutting knife was not written down. Neither the tile nor the part told anything to save after taking the new name, so it survived only if something else happened to mark the chunk dirty before the world was unloaded. Both save now. Clearing the box and pressing Enter also left a part named with an empty string rather than unnamed, which counts as a custom name everywhere that asks.

- The Quartz Cutting Knife's own screen ignored the mouse. Its name box had no click handling at all, so the caret could not be placed, nothing could be selected, and a right click did not empty it the way every other box in the mod does - the field was simply focused from the moment the screen opened and took whatever was typed. It takes clicks like the rest now, and a right click clears it and tells the server, which that screen needs because it sends the name on every keystroke rather than on Enter.

- A pattern in the Pattern Access Terminal offered `Middle-Click: Modify Amount`, and middle-clicking it sent the server a request it has no answer for. A pattern has no amount to set; the slots on that screen only look like the ones on the Interface Configuration Terminal, which reach an interface's config inventory and where the click means what it says. Both the hint and the click are now asked of the screen rather than of the slot type the two share.

- The Interface Configuration Terminal's buttons jumped for a frame whenever the search changed. Its row buttons were rebuilt while the foreground layer was drawn, which happens after the buttons have already been painted, so what was on screen always belonged to the list from before the last keystroke. They are settled before any layer is painted now, which is where the Pattern Access Terminal beside it has always done it - and the row slots, rebuilt in the same place, no longer lag either.

- The Interface Configuration Terminal's one search box did two jobs at once: it showed an interface whose configured items matched **or** whose name did, and the author had labelled it `Inputs OR names` - a hardcoded English string, the only tooltip in the mod that never reached a language file. Searching for an item therefore also dragged in every interface that happened to be named after it. It is two boxes now, the way its sibling the Pattern Access Terminal has always had three: configured items on the left, interface names on the right, narrowing together instead of widening. Tab moves between them, right-click clears the one under the cursor, and both remember what was in them the same way the single box did. The new box gets the sunken well every other field in the mod wears, cut from the same shape rather than left flat against the window, and the magnifier the texture draws beside a search box.

- A search field that found nothing looked exactly like one that found everything, on every screen but the ME terminal. The terminal had turned its own field red for a query nothing answers since the search rewrite; the cell view, the crafting plan's tree, both interface terminals and the CPU list had not, so the same query told you two different things depending on which window you typed it into. All eight fields do it now, from one pair of colours rather than the two copies of `0xFF5555` that had drifted apart. On the two screens that carry several fields at once the whole set reddens together - one list answers all of them, and pointing at one field as the culprit would be a guess. An empty query is never red: an empty network, or a network with no interfaces, is not a search that failed, which the terminal itself used to get wrong.

- The two windows the mod paints for itself rather than wearing a texture - the pattern preview, and the cell view beside it - had square corners and a flat border, against the rounded corner and the two highlight lines every other window in the game has. They were drawn out of rectangles, which cannot make that shape. The corners, the edges and the fill are now cut from a real one - the Renamer's - into `guis/panel.png`, and any window of any size is assembled out of those nine pieces. The sunken well behind a text field was wrong in the same way, a shade too dark and a pixel out of place; it is measured off the same window now.

- Holding a key in a text field typed one character and stopped, on the screens that had not asked for key repeats: the three search fields of the Pattern Access Terminal, the CPU list's search on the Crafting Status and the Crafting Plan. Backspacing a query meant tapping once per letter. Repeats are asked for once now, by the base every screen in the mod is built on, rather than by each screen that remembers to - which is what the eight that did had been doing, and what four had not.

- A filter slot told a bucket apart from the water in it, but only a bucket. Left-clicking a filter with a filled container sets the filter to the contents and right-clicking sets it to the container itself - and which items count as filled was read straight out of Forge's fluid capability, while every other slot in the mod asks the registered container strategies. So a terminal row and an interface slot understood any key type an addon had registered a container for, and a filter slot understood fluids and nothing else. It asks the same question as the rest now. For fluids nothing changes at all - fluids are one of those strategies - and it is what lets the new click hints say the same thing on every slot.

- The amount drawn on a slot could run out over the slot beside it under a resource pack or a mod that replaces the vanilla font. The figure was cut to four characters and drawn at a fixed size, which fits a 16-pixel slot only because a vanilla digit happens to be six pixels wide - nothing ever asked the font how wide its own characters were. It is asked now: the widest character an amount can use, times how many of them the reading has, and the text is drawn at whatever size keeps it inside the slot. It can therefore only ever get smaller, never wider than before, and with the vanilla font nothing changes at all - four digits fill the slot exactly, as they always did. The cells of the crafting tree are measured the same way. A key type may also format its amounts however it likes now (`AEKeyType.formatAmount` is no longer final) and name the widest reading it can produce (`getWidestSlotAmount`), so an addon shipping its own unit gets one size for all of its slots instead of a size that moves with the number.
- A slot showing a fluid counted it in millibuckets: sixteen buckets read "16K", which is a count of millibuckets rather than an amount of anything the player asked for. Slots read in the type's own unit now - "16B", "150B", "12KB", and "250mB" below a bucket - which is how the crafting tree has always read them. The short form behind this had never been called by anything, and was broken: it abbreviated by magnitude rather than by width, cutting over at 99, so 250 mB came out as "0.3KmB" and a hundred items as "0.1K". It is a width now, four characters with the unit inside them, which is what upstream AE2 means by it.
- Switching a pattern terminal from crafting to processing mode left the processing grid as it was, so a recipe typed into the matrix had to be typed in again by hand. It is carried over now, both ways, under one rule: a copy never overwrites what the side it came from could not hold. A fluid in the processing grid stays where it is whatever the matrix square opposite it holds - entering crafting mode used to destroy it in both grids - and a square holding the same item on both sides keeps its count, so a count typed in processing mode survives the trip. The round trip also used to wipe the matrix, because coming back to crafting mode copied the by then empty processing grid over it. Outputs are not carried across, so a pattern switched over to processing mode has its ingredients and no output, and Encode does nothing until one is typed in. Carrying the grid across the switch at all is how [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial) behaves, where one store serves both modes.
- The recipes that add a mode to a wireless terminal show up in HEI. They were registered as recipes and worked at a crafting table, but HEI carries drawing code for only the four vanilla and Forge recipe classes and quietly drops anything else, so there was no way to find out the terminal and the panels go together. They are drawn now, one entry per mode.
- Setting an amount from the interface configuration terminal left the amount window open with no way back to the terminal. The value was applied, but the way back was named as the panel on a cable rather than read from where the screen had been opened - so from the wireless form of that terminal it pointed at a block that was not there. It now goes back wherever it came from, which is what the same code already did for every other screen that sets an amount.
- Every ME terminal greyed out all of its slots for an instant on opening, most visibly on the wireless one, where the grid is the whole window. Whether the network has power is a value the server sends, and it starts at "no" until the first one arrives - a tick after the screen it belongs to. The screen now waits to be told before greying anything out, so a terminal opened on a network that really is dark still greys; it just no longer says so about one that is not.
- The upgrade slot on the wireless interface terminal sat away from the plate it belongs in, anywhere but the shortest window the terminal style allows. That window stretches with the number of interfaces it lists and moves every one of its slots to match, but the plate behind the upgrade slot was drawn at a fixed height and so only lined up at six rows. It follows the slot now, and stands three pixels clear of the window on both sides that meet it rather than touching. The lower part of that window is narrower than the top of it, and the corner between the two takes two rows to come in; the plate used to start on the second of them, so its top row overlapped the corner and its left edge sat on the window's last column. The plate on all four wireless terminals is also reported to HEI, which never knew about it: it is drawn wholly outside the window, so the item list could cover the upgrade slot and swallow clicks meant for it.
- Icons drawn from the mod's own sheet came up as solid black squares in two places: the marker showing that a crafting CPU is kept for players or for automation, on a CPU far enough into a job to have a progress bar, and every source icon in the crafting plan tree - taken from storage, promised by a level emitter, or missing. Those icons are a small glyph in a mostly empty field, and two separate things switch off what keeps that field invisible: drawing a filled rectangle turns blending off, and drawing an item turns the alpha test off. Either on its own is harmless, and both happened one after the other in exactly those two places. The same left a row plate in the CPU list drawing its bottom row - the gap between rows - as a dark line under any row following one with a progress bar. Every button, label and icon of the mod's own now sets blending up for itself rather than inheriting whatever the last thing drawn left behind: none of the others was visibly broken, but the pattern terminal was one filled rectangle away from it, since its two tab buttons draw an item before its whole remaining column of buttons.
- HEI drew its item list over the setting buttons beside a level emitter, an interface, a bus and every other screen of that kind whenever one of those buttons was greyed out rather than hidden - a level emitter carrying a crafting card greys its level and redstone buttons, and the column reported to HEI came up that much short. The area is measured from where the buttons actually are now, so a greyed one, a gap in the column or an odd spacing all report correctly.
- A level emitter carrying both a fuzzy card and a crafting card drew both of their buttons in the same slot, one on top of the other, leaving the lower one unclickable. Only the crafting one is shown now: while a crafting card is in, the emitter reports whether the network is asking for its item and never reaches the level comparison that fuzzy matching applies to, so the fuzzy button governs nothing.
- The progress bar under a crafting CPU in the CPU list stopped one pixel short of each end of its row plate, leaving a dark speck at either side of it. It runs the full width of the plate now.
- HEI drew its item list over the buttons of four more screens, which never told it they were there: the two beside the Network Status window the network tool opens, the facade toggle in the network tool's own window, and the power-unit button on the Spatial IO Port and on the Wireless Access Point. Two tab buttons went unreported as well - the one back to the terminal on the Crafting Status screen, and the one to the crafting status on every terminal. Every screen that draws something outside its own window has been walked through, and each now names what it draws there. The ME terminal's column was reported by counting its buttons and assuming their spacing, the way the level emitter's was before it broke; it is measured now, like the rest.

- Pinning an item in a wireless terminal wiped the upgrade cards in it. The terminal keeps a second copy of its own cards, saved back whenever a pin changes, and that copy was loaded from the root of the item's tag rather than from the branch the cards are written to - so it was always empty, and always wrote empty over them. It is loaded from the right place now and is no longer written back at all: the screen owns the cards, and this copy is only there to answer for them.

- The search field in the crafting CPU panel was a bare filled rectangle, with none of the sunken frame every other search field in the mod sits in. The frame is painted into the panel texture now, the way the ME terminal's own is, and the field lines up with the block of CPU rows and the scrollbar beside them.

- A memory card copied a bus without its key types. Everything else travels - the filter, the cards, the settings, the priority - so a bus cloned from one that had fluids turned off quietly went on taking them, with nothing on either screen to explain the difference. The selection is on the card now, for a storage bus, an import bus and a terminal alike.

- A pattern terminal took several times longer to open than any other terminal, long enough to be felt as a stutter. A container hands its contents to a screen twice over: once as a single packet holding every slot, and then, on the same call, as one packet per slot that is not empty - the player's own inventory included. The pattern terminal worked its crafting result out again on each of those, and each of those walked the whole recipe registry, which on a pack of any size is mostly recipes matched through the ore dictionary. An empty crafting matrix was the worst case rather than the cheapest, since nothing was ever found to remember and so nothing could be skipped the next time round. A slot arriving now only marks the result as stale, and only if it is one of the nine squares of the matrix and the terminal is in crafting mode; the screen works the result out once, in the frame that is about to draw it. Measured on a world with GregTech, IC2 and Forestry, opening the terminal spent about 185 ms walking recipes before and about 9 ms after. The throwaway grid used for the lookup also named the container as the thing to notify, so each of its nine writes ran a full sweep of that container - on the server, a full comparison of everything the network holds; it uses an empty container now, as the rest of that file already did. Loading a pattern onto the grid sends some seventy slots one after another and paid the same price, so it is cheaper too.

- A pattern terminal flashed the wrong mode for an instant every time it was opened: one left in processing mode came up as crafting before switching over, and one left in crafting mode showed the processing buttons first. Two separate faults that happened to look alike. The container used to hand its fields to the screen before catching up with the terminal they belong to, and the first handover goes out as the window opens - so the screen was told the value the field starts life with rather than the mode the terminal was saved in, and heard the truth a tick later. The catch-up runs first now, so the opening sync already carries the real mode. Separately, which buttons belong to which mode was decided while drawing the foreground, which happens after the buttons themselves have been drawn; a button starts out visible and nothing had hidden it yet, so the first frame showed both mode tabs and the whole processing row at once. It is decided while drawing the background now, beside the code that already places those same buttons there for the same reason.

- A fluid drawn in a slot was baked from scratch on every frame. Turning a texture into a model walks every pixel of every frame of its animation to find the outline, and a still fluid texture is animated and usually greyscale - so a terminal full of fluids did that work for every one of them, sixty times a second. Sampled on a world with GregTech, IC2 and Forestry, it was the single most expensive thing this mod did while a terminal was open, around a tenth of the client thread; it no longer appears in the profile at all. Each texture is baked once and kept for as long as the atlas it came from lives. The list of overrides the model hands the renderer was also being built afresh on every item drawn, and is now built once. Caching the baked model on the override list is the shape [AE2FluidCraft-Rework-Unofficial](https://github.com/Circulate233/AE2FluidCraft-Rework-Unofficial) uses for its fluid and gas packets; it keys on the fluid and so needs a size cap and an expiry, while keying on the texture bounds the cache by the atlas and needs neither.

- A level emitter carrying a crafting card still wore its threshold on the filter slot. The card makes the emitter answer whether the network is asking for that item, and the threshold governs nothing while the card is in - which is why the level and redstone buttons beside it are already greyed out, and why a middle click on the filter no longer opens the amount screen. The number is left undrawn now, and comes back with the card out: it is kept all along, never wiped.

- A formation plane in active mode tried to place what its filter named whether or not the network held any, over and over for as long as it stood there - and a placement is tried by handing the item to the world's fake player and asking the item itself whether it would go down, which is audible for anything that makes a noise being placed. It asks the network first now. The fuzzy path never had the fault, since it only ever offers the plane what the network actually holds.

- A formation plane in active mode carrying a crafting card went back to trying the placement on every tick, and to making the noise of it. The plane asks whether the world can take what it is about to order before it orders anything, and that question was asked by simulating the placement - handing the item to the world's fake player and letting the item itself answer - which is the very thing that was audible before, now on the path that runs precisely when the network holds none of what the plane is meant to place. It reads the flag the plane already keeps for the block in front of it instead, which says the same thing, costs nothing and is refreshed by whatever changes that block. The same went for a delivery: a crafting cpu that cannot hand its result over retries every tick, so a plane with nowhere to put the result ran the item's placement logic that often for as long as the block in front stood there. It now says no straight away and touches the world again only once that block is gone.

- **Everything a player sets for themselves moved to a config file of its own**, `config/AppliedEnergistics2/Client.cfg`: terminal style, search mode, the amount-button steps, the unit power is read in, the CPU list filters, and the switches for tooltips, placement previews and the mod's visual effects. Those are the settings the game writes back to disk itself, as buttons are pressed, and they used to sit in the same file as everything a pack decides - so a launcher that keeps `AppliedEnergistics2.cfg` in step with the pack could only do it by taking the player's own settings with it, and the only way out was to exclude the whole file. The two are separable now: the pack file holds nothing the game rewrites except the Spatial IO dimension ids, which it picks once and must keep. Nothing is carried over from the old `Client` section, so settings start at their defaults once after updating; the old section is left where it is and read by nothing.

- A processing pattern and a crafting one were the same item with the same icon and the same name, so a wall of interface slots could only be read by hovering over every one of them in turn. They are told apart now: a processing pattern wears the same weave in violet where a crafting one keeps its cyan, and the two are named "Processing Pattern" and "Crafting Pattern" rather than both "Encoded Pattern" - which also makes them searchable as such in a terminal. It is still one item and one encoding; nothing about an existing pattern changes but how it is drawn and what it is called. Violet is the one colour the mod was not already using: amber marks a fake craft and green a job in progress.

- Copying an interface with a memory card lost the last pattern of every row it held. The slots a copy may write to were counted as eight per expansion card plus eight, where an interface has nine to a row - so a full interface with no expansion cards came back one pattern short, and one with three cards came back four short, silently and with the blank patterns for them still in the player's inventory. The count is asked of the interface now, in the one place that already knew it. Three smaller faults in the same copy went with it: a pattern whose recipe no longer decodes - a mod removed, a recipe changed - used up a blank pattern to be re-encoded as the same dead pattern, and is now skipped without spending one; the copy demanded blank patterns in creative mode, where nothing else the card copies costs anything; and the step that hands back a blank for every pattern it clears ran when a wrenched interface was placed back down, which has no patterns to copy and never had. The whole copy also ran on the client as well as on the server, so the blanks handed back and the blanks spent were briefly applied twice to the same inventory, once against a copy the server was about to overwrite; it runs where it counts now. The code doing all of this was duplicated word for word between the interface part and the interface block, so each of these was two faults rather than one; it lives in one place now (`appeng.util.MemoryCardSettings`).

- **A crafting pattern's grid took fluids, which no crafting recipe can use.** Left-clicking one of the nine
  squares with a bucket in hand set it to the water rather than to the bucket, and the tooltip offered that as
  one of two things the click could do - while a vanilla recipe is matched against item stacks, so a square
  holding a fluid matched no recipe at all and the pattern could not be encoded. Each grid now says what it
  will stand for and the slot turns away anything else, which covers the click and a dragged HEI ingredient
  with one rule rather than two; "Move Items" from a recipe screen, which writes past the slots, offers a
  fluid only to the grid that can take it. It is said in key types rather than
  in fluids, so a type an addon registers is covered with no code of its own - though the real reason there is
  that no key type can ever reach a crafting table, not that the list might grow. A bucket remains a perfectly
  good ingredient: the left click places the bucket now, which is what fluid substitution on an encoded
  pattern was always about. The processing grid is untouched and still takes anything the network can hold.

- **An ingredient dragged out of HEI onto a slot that would not take it wiped what was already there.**
  HEI hands the click back to the screen when a drag ends on nothing that accepts it, and an empty hand over
  a filter slot means "clear it" - so a fluid dropped on a crafting pattern's grid, which cannot hold one,
  emptied the square instead of doing nothing. The drop is now told apart from a click of the player's and
  the square is left alone. This is every screen with filter slots rather than that one grid, and every
  ingredient a slot turns down rather than fluids.

- **A terminal row said it was craftable without ever saying how to craft it.** The tooltip carried a bare
  "Craftable", and the row itself marks the same thing with the word "Craft" in place of an amount or a
  small plus beside one - three ways of saying that it can be done and none of saying by which click. A row
  with nothing in stock is crafted by clicking it, which is discoverable enough; a row that *is* in stock is
  extracted by that click, and the only way to order one is the middle button, which nothing anywhere
  mentioned. The line now names it: "Middle-Click: Craft", written among the other things a click on that
  row does rather than up among the amounts. The switch that used to hide the old line hides this one,
  since it is longer than what it replaces and whoever turned that off wanted a shorter tooltip.

- **A bucket attuned a P2P tunnel to carry power instead of fluids.** Everything registered as a fluid
  attunement - the buckets, any item that holds a fluid, the fluid pipes of Mekanism, Ender IO and Thermal
  Dynamics, and whatever a CraftTweaker script adds through `attuneFluid` - turned the tunnel into an FE one,
  because the fluid tunnel type named the wrong part. HEI's attunement page listed them all under the FE
  tunnel for the same reason. Fixed first in
  [AE2 Unofficial Extended Life #554](https://github.com/AE2-UEL/Applied-Energistics-2/pull/554).

- **The card slot of an ME Quantum Link Chamber took any AE2 material.** It compared the item and not its
  damage, and quartz, processors, presses and every card are one item told apart by damage - so all of them
  went in where only a Quantum Link Card belongs. Fixed first in
  [AE2 Unofficial Extended Life #569](https://github.com/AE2-UEL/Applied-Energistics-2/pull/569).

- **A GregTech EU P2P tunnel asked each of its outputs twice how much it could take.** An output that is itself
  the input of another tunnel answers by asking all of its own outputs, so every tunnel chained behind the
  first doubled the work. Each output is asked once now.
  [AE2 Unofficial Extended Life #593](https://github.com/AE2-UEL/Applied-Energistics-2/pull/593) fixed the same
  thing, but asks before checking there is anything to ask, which throws for every output with no machine
  beside it; this checks first.

- **A power or light P2P tunnel in a chunk nobody was near delivered nothing.** A part works out whether it
  has power and a channel while writing the packet that tells nearby players, and nowhere else - but the FE
  and GregTech EU tunnels read that same answer on the server to decide whether an output is connected, and
  the light tunnel reads it to decide how bright to be. With no player in range no packet is written, so a
  tunnel behind a chunk loader stayed switched off. The answer is also worked out now whenever the network's
  power, channels or boot state change. Fixed first in
  [AE2 Unofficial Extended Life #570](https://github.com/AE2-UEL/Applied-Energistics-2/pull/570), which moved
  the work out of the packet altogether; here it stays in the packet as well, because a toggle bus and a level
  emitter add flags of their own that no network event announces, and they would have kept showing a stale
  state.

- **An interface with a crafting lock set wrote "Crafting is locked" across its own window.** The line sat
  under the title whether or not anything was locked, reading "Crafting is unlocked" in green the rest of the
  time. It is a padlock beside the title now - shut while crafting is locked, open while it is not, the same
  pair the monitor's lock wears - and what keeps it shut is in its tooltip. The idea is from
  [AE2 Unofficial Extended Life #550](https://github.com/AE2-UEL/Applied-Energistics-2/pull/550), which shows
  only the shut one.

- **The lines under a slot's name came in three colours.** "Items Stored" was grey, "Items Requestable" white,
  and a click hint was a dark grey button, a white action and an item in the colour of its rarity - the button
  dark enough against the tooltip's background that it could hardly be read. Every line describing the slot
  is the tooltip's ordinary grey now, and so are the two network shortcuts written under an ingredient in
  HEI's list; only the lines reporting a state keep a colour, "Fake Craft" and a crafting pin's progress. A
  powered item's "Stored Energy" line had the same seam, the label grey and the colon after it white, and its
  brackets with it. The colon was fixed first in
  [AE2 Unofficial Extended Life #547](https://github.com/AE2-UEL/Applied-Energistics-2/pull/547).

- **A server crashed when an explosion took an ME Controller.** The tile outlives its block for a moment: the
  explosion turns the block to air before the network tells the tile it lost power, and the tile then asked
  the air which light it had on. A crafting unit, co-processor or crafting storage asked the same of whatever
  block stood in its place, which crashed a server whose world generator swapped such a block out. Each of
  them checks the block is still its own first. Reported in
  [AE2 Unofficial Extended Life #606](https://github.com/AE2-UEL/Applied-Energistics-2/issues/606) and
  [AE2 Unofficial Extended Life #567](https://github.com/AE2-UEL/Applied-Energistics-2/issues/567).

- **The One Probe never showed how much power a controller or an energy cell held.** The line's format asked
  for whole numbers and was handed text, so formatting it threw, and The One Probe swallows the error and
  drops the line. Reported in
  [AE2 Unofficial Extended Life #575](https://github.com/AE2-UEL/Applied-Energistics-2/pull/575), whose fix
  writes the line in code instead of reading it from the language file; here the format itself is corrected,
  so a translation can still word it.

- **A powered item's "Stored Energy" line was always in AE.** The power unit picked in the Network Status,
  Wireless and Spatial IO Port windows applied to those windows, but not to the tooltips of energy cells and
  powered tools. They read in that unit now. Reported in
  [AE2 Unofficial Extended Life #568](https://github.com/AE2-UEL/Applied-Energistics-2/issues/568).

- **Clicking a P2P tunnel with an empty hand could retune it by whatever was in the off hand.** With nothing
  in the main hand the tunnel read the off hand instead, for a memory card and for every attunement item
  alike, so a jetpack or a travel staff carried there turned the tunnel into an FE one. Only a memory card
  is read from the off hand now, where it still pastes the tunnel as an input. Reported in
  [AE2 Unofficial Extended Life #599](https://github.com/AE2-UEL/Applied-Energistics-2/issues/599); the fix in
  [AE2 Unofficial Extended Life #604](https://github.com/AE2-UEL/Applied-Energistics-2/pull/604) stops reading
  the off hand at all, and a memory card's paste as an input with it.

- **An ore dictionary storage bus threw away an expression if its window was closed with Escape.** It saved
  on Enter and when a click took the focus from the field, but Escape while typing closed the window with the
  field still focused. Escape and the inventory key save it now, just before the window closes - a save sent
  once it has closed arrives after the server has shut the container and is ignored - and only when it
  changed. Reported in
  [AE2 Unofficial Extended Life #549](https://github.com/AE2-UEL/Applied-Energistics-2/pull/549), which saves on
  Escape alone.

- **An import or export bus ignored a change of its redstone mode.** The mode was saved, but nothing woke the
  bus or put it to sleep, so it went on as the old mode had it until something next to it changed. In pulse
  mode it did its work in the middle of the block update that carried the pulse, and a bus that had slowed
  down while idle often noticed a short signal only after it was over. A new mode takes effect at once now, a
  pulse is acted on at the next tick and survives a save, and a signal that lets a bus work sets it to its
  fastest rate straight away. The mode and pulse handling come from
  [AE2 Unofficial Extended Life #595](https://github.com/AE2-UEL/Applied-Energistics-2/pull/595), which brings
  them over from Applied Energistics 2; the missed short signal was reported in
  [AE2 Unofficial Extended Life #290](https://github.com/AE2-UEL/Applied-Energistics-2/issues/290).

- **Clicking a slot holding more than a stack could disconnect a player from a server.** A count above 64 is
  written as a marker followed by the full number, but the packet a click sends writes its stack through a
  Forge helper that still wrote the count as one byte, and the server read it the other way. A count whose
  low byte happened to be the marker made the server read past the end of the packet and drop the
  connection. The helper writes the marker as well now. Reported in
  [AE2 Unofficial Extended Life #529](https://github.com/AE2-UEL/Applied-Energistics-2/issues/529);
  [AE2 Unofficial Extended Life #572](https://github.com/AE2-UEL/Applied-Energistics-2/pull/572) fixes it by
  writing every count in a different format, which ModularUI does not expect.

- **Every AE2 packet leaked the buffer it arrived in.** Forge gives a channel like AE2's the raw payload and
  never frees it, and nor did AE2, so a busy server's network buffers were never handed back, and with
  Netty's leak detector on it logged leaks from terminal clicks and crafting requests. The payload is freed as
  soon as the packet has been read. Reported in
  [AE2 Unofficial Extended Life #598](https://github.com/AE2-UEL/Applied-Energistics-2/issues/598);
  [AE2 Unofficial Extended Life #583](https://github.com/AE2-UEL/Applied-Energistics-2/pull/583) frees it in one
  packet only.

- **An annihilation plane dropped what it broke into the world and picked it back up.** It worked out a
  block's drops, spawned them, swept up the items around the block and only then broke it, so anything the
  block let go of as it broke - a chest's contents, a machine's inventory - was left lying there. Silk touch
  built the item from how the block is stored rather than what it drops, which gave leaves, logs and
  sideways quartz pillars items that do not exist, and destroyed a lit redstone lamp or lit redstone ore
  outright. The block is broken now as a player holding a diamond pickaxe with the plane's enchantments would
  break it, and everything it drops is caught before it reaches the world; only what the network has no room
  for is dropped. It asks first as that player would, so a claim or protection mod now decides whether a
  plane may break a block where it stands. Reported in
  [AE2 Unofficial Extended Life #587](https://github.com/AE2-UEL/Applied-Energistics-2/issues/587);
  [AE2 Unofficial Extended Life #596](https://github.com/AE2-UEL/Applied-Energistics-2/pull/596) takes the item's
  damage from the block's usual drop instead, which fixes leaves and logs but not the lamp.

- **A storage bus went on showing a chest whose chunk had unloaded, and anything taken out of it was
  duplicated.** A chunk unloading tells nothing next to it, so a bus in a loaded chunk kept talking to the
  inventory it had found, which the world had already saved and let go: its items stayed in the terminal, and
  taking them left them in the chest as well. After the chunk loaded again the bus kept that old inventory
  and never saw the real one. The bus now checks that the block it mounted is still loaded and still the
  same before anything is stored in or taken from it, mounts nothing while the chunk is away, and finds the
  inventory again when it comes back. It never loads the chunk to look. Items and fluids alike. Reported in
  [AE2 Unofficial Extended Life #389](https://github.com/AE2-UEL/Applied-Energistics-2/issues/389).

### Amount entry

- **A number typed into an amount field is read as the number it is.** Everything typed there went through
  the same parser, which answers in the kind of number that cannot tell nine quadrillion and one from nine
  quadrillion - so past that point the end of what was typed was quietly rounded off, while an amount is a
  whole 64-bit number everywhere else in the mod. A field holding nothing but a number is now read as that
  number exactly; only a field with something to work out in it - a sum, a product - is worked out, where
  the question does not arise. The field also holds enough characters to express the largest amount there
  is: it stopped at sixteen, three short of what the top of the range needs, so the biggest orders could not
  be typed at all.

- The amount window's way back is always there now. The tab in its top right is drawn from whatever the screen was opened on top of - a terminal, a machine, a terminal in your hand - and when that host will not say what it is, the corner was simply left empty and the screen looked like a dead end. Those cases get a plain arrow labelled `Back` instead, which closes the window: the honest answer when nothing will say where you came from, and never the wrong screen to open.

- **The plus and minus buttons take the step you tell them to.** Every screen that types an amount - ordering a craft, setting a fake slot, a level emitter threshold, a machine priority - draws the same four buttons above the field and four below, and each of those screens had its own set of steps in the config, capped so that the first button could never exceed 9. There is one set now, and a modifier key chooses between four of them: unmodified adds 1/10/100/1000 as before, Shift adds 1/16/32/64 (the set modern AE2 offers), Ctrl multiplies and divides by 2/3/5/10, and Alt by 10/100/1000/10000. Each group carries its own operation, so a group that multiplies is a group whose lower row divides. The labels change while a modifier is held, so what a press will do is written on the button before it is pressed; the arithmetic saturates instead of wrapping, a division truncates towards zero, and the result is held inside whatever the screen allows. There is no cap on a step any more - a button that cannot draw its step in full shortens it the way a slot amount is shortened, puts the whole reading in its tooltip, and past that draws it smaller. The three old config keys are dropped from the file when it is loaded.
- **The steps are set in game, not in a text file.** The tab in the top right of the amount window opens a table of them: a row per modifier, a button that swaps that row between adding and multiplying, four steps to the row, and a button that puts the whole table back to its defaults. It writes when it is left - by the tab, by Escape, by the inventory key, all the same - so there is nothing to save and nothing to lose by leaving; a step that does not read as a whole number of one or more is shown in red, and that button keeps what it had. Nothing about it reaches a server, so two players on one world can hold entirely different opinions about what Ctrl does.
- The amount window has a way back to the screen it was opened from, whichever that was. It had one only from the four terminals it knew by name; from a storage bus, a formation plane, an interface or the interface configuration terminal there was no tab in the corner at all, and the only ways out were confirming the amount or Escape. The screen asks the machine it was opened on top of instead of recognising it, so every machine with a screen of its own now labels the way back with its own item.
- **A level emitter no longer carries its own copy of the amount buttons.** It kept a text field, eight buttons, a unit toggle and its own arithmetic to do what the amount screen already does, and sent the threshold to the server on every keystroke. Its filter slot now wears the threshold the way any slot wears an amount, and a middle click on that filter opens the amount screen - the same one, with the same steps, the same modifiers and the same unit toggle, so a threshold on a fluid is typed in buckets exactly the way an amount in a slot is. The value is sent once, when it is confirmed. The window is 44 pixels shorter for it: the field, the sunken well painted behind it and the two rows of buttons were most of what stood between the title and the player inventory, so the filter moved up under the title and everything below it came with it.
- **The priority screen is gone, and the priority tab opens the amount screen instead.** That screen existed to type one number, with its own eight buttons and its own arithmetic beside the two other copies of both; the tab on a drive, a chest, an interface, a storage bus or a formation plane now goes straight to the amount screen, which shows the machine the priority belongs to and takes negative priorities as it always did. As with the emitter the value is sent once, on confirmation, rather than on every keystroke - so the intermediate 1, 12 and 123 on the way to 1234 no longer land in the network and rebuild its priorities three times over.

### API

- **A cell holds as many types as its item says.** `IBasicCellItem.getTotalTypes` was cut off at 63 whatever it returned, so an addon cell that declared more was held to sixty-three with nothing saying so. The number is taken as given now, and less than one still counts as one; every type still spends the cell's bytes per type, which is what bounds a big cell. A cell's partition keeps its 63 slots. Registered as amendment 55.

- **A pattern's input slots answer as one thing instead of three.** `getSubstituteInputs(slot)`,
  `isContainerFabricated(slot)` and `getCondensedInputs()` are gone, replaced by `getPatternInputs()`:
  `get(slot)` hands back everything about that slot - what may stand in for the encoded ingredient, most
  preferred first, and whether the network assembles that slot's container out of a key rather than pulling
  it from storage - and `getCondensed()` gives the totals one craft consumes. The three were always read
  together and meant nothing apart, and scattering them meant a caller could consult one and forget the
  next; the crafting cpu had to ask the pattern four separate questions about a single slot before it could
  fill one square of a table. Nothing about what a pattern does has changed, and both halves are still
  worked out once and kept, which the cpu depends on - it reads the condensed totals on every tick a job is
  running. Registered as amendment 45. This is the shape a pattern will be normalised through when the
  crafting calculation is rewritten, and where a slot's durability and returned container will live.

- **A network machine can say it holds patterns**, through the new `IPatternContainer`, and the Pattern Access Terminal lists whatever says so. It used to name two classes - the interface block and the interface part - so a machine from an addon that kept its own patterns could not appear in it at all, however much it behaved like one. A container answers with its pattern inventory, how many of those slots it has actually paid for, what to call it and draw for it, where it stands, and whether it would work a given pattern at all; everything else has a default, so implementing it is two methods. That last question is the interesting one: an interface says yes to a processing pattern anywhere, but to a crafting pattern only when something beside it will take plans, which is the only route there is from a network to a molecular assembler. Nothing in the mod behaves differently yet - the interface is still the only thing that implements it - and it is deliberately the smaller half of what upstream calls `PatternContainer`, with the same method names where the job is the same, so the rest can arrive later as defaults rather than as a rename.

- An upgrade card is described by what it confers rather than by which item it is. A card names one or more `CardTrait`s and how many points of each it carries (`IUpgradeRegistry.registerCard`), a host declares the traits it takes from anyone's card (`addTraitSupport`) and may cap one (`setTraitLimit`), and everything else asks the same three questions: `getInstalledPoints(trait)`, `isInstalled(trait)`, and `canInstall(card)` for whether one more would do the host any good. Speed and capacity are two ordinary traits now - `CardTraits.SPEED` and `CardTraits.CAPACITY` - and the twelve methods that named them are gone, along with `getInstalledSpeedPoints()` and `getInstalledCapacityPoints()` on the two upgradable-host interfaces. An addon can name a trait of its own, and, which is the point of the change, hang its card on one of AE2's: a single card can stand in for two, which no amount of comparing items allows. A trait only counts where the host declared it, so a card does not smuggle an effect in by fitting through some other trait, and the rule for whether a card may be installed lives in exactly one place. Nothing a player can see changes - the cards AE2UD ships work as they did.

- Every card AE2UD ships is described that way, not only speed and capacity: fuzzy, inverter, sticky, equal distribution, overflow destruction, crafting, fake crafting, redstone and pattern expansion are traits now, and the sixty-odd places that recognised them by comparing one item against another ask the host or the inventory instead. Two cards stay as they were, because neither is a property of the host it sits in: the magnet card, which is taken out as a stack to read its own filter and its own cards, and the quantum link card, which lives in a machine's own slot rather than in an upgrade inventory. A consequence worth naming for anyone writing an addon: a cell reading a card that carries several of these at once now takes all of them, where the old chain of alternatives stopped at the first one it matched. Shift-clicking a stack of pattern expansion cards into an interface goes through the same rule as every other card now - the special case that named that one card by hand, in the container every screen shares, is gone. A cell from another mod that never registered its own upgrade support is the one thing this can catch out: it used to get fuzzy matching because the card was AE2's card, and now has to say it takes the trait.

### Autocrafting

- **A cycle that is not a ring is planned too.** Two patterns feeding each other go round in a circle and
  the ratios multiply out, which is what the last of these did. But a cycle need not be a circle: one craft
  can want *two* things that the cycle itself makes, and then there is no ring to walk and no chain of ratios
  to multiply - and every such recipe came back with its output reported missing. What there always is,
  whatever the shape, is a question of how many times to run each pattern so that the whole thing nets what
  was asked for and comes back to where it started on everything else. That is a set of equations, one per
  thing on the cycle, and it is solved as one. A turn of the cycle is still sized so no pattern's count has to
  be rounded, and the whole of it is exact arithmetic on whole-number fractions - a ratio worked out
  approximately would leave a plan a craft short of what it promised. Ordering ten billion round a cycle
  costs what ordering one costs, as before. A cycle giving back no more than it took, or one whose answer
  would need a pattern run backwards, is still reported rather than half-solved: both fall out of the
  equations without having to be looked for. The old ring arithmetic is gone rather than kept beside this,
  since a ring is one of these with one thing in the middle of it. A thing on a cycle is also settled after
  the turn that asks for it rather than before: settled first, while nothing wants it yet, it was passed over
  and never returned to, and the job was charged for less than really flowed through it - by which order the
  graph happened to be built in, which is not something a byte total should depend on.

- **A thing caught in a cycle is still made the ordinary way.** An ingot and its block feed each other, which
  is a cycle that gives back exactly what it took and is therefore no way of getting any - and the ingot is
  also made from dust, which has nothing to do with either. Patterns like that were never reached once their
  output had been found on a cycle, so a network that could plainly have made the thing was told it could not,
  and the plan came back with the ingots missing. Whatever the cycle cannot answer is now put to the patterns
  that have nothing to do with it. Gold is the case that shows why this needs care: nuggets come from an
  ingot, and the ingot from nine nuggets *and* from a block - so the way off the cycle is one the nugget can
  only reach *through* the ingot. Everything on a cycle is now ranked by how far it is from a way off, and the
  cycle is settled nearest that way out first, so what one thing asks of another always arrives while the
  other can still answer. Ordering nuggets follows the ingot to the block; ordering ingots goes straight
  there. A cycle with no way off it at all is still reported as one, which is the honest answer. The cycle
  itself is tried before any of this, and is nearly always the cheaper of the two: a loop that can turn is
  largely giving back what it borrowed, while the pattern beside it spends something new every craft.

- **An ingredient carrying nbt no longer costs a full recipe match every tick.** A pattern remembers what it
  has already judged for each of its slots, so a thing tested once is a lookup ever after - except that
  anything with nbt on it was left out of that entirely and re-tested against the vanilla recipe every single
  time. It was left out because what a pattern remembered was only the item and its damage, and two stacks of
  one item with different nbt would have been mistaken for each other. In a pack where ingredients carry nbt
  as a matter of course, that meant a full recipe match for every slot of every molecular assembler, on every
  tick - an assembler checks whether it still has its materials each tick, not each craft, so this was paid
  even while nothing was being made. The nbt is now part of what is remembered, so those slots are answered
  from memory like any other. What one pattern remembers is capped, and starts over rather than freezing when
  it fills: a wearing tool is never twice the same thing and would otherwise fill the memory with durability
  values that will not come round again, crowding out the slots that do repeat.

- **A loop that runs through several things is planned now, not only one that feeds itself.** A pattern that
  eats its own output has been solved since the planner was rewritten: each craft nets the difference, so the
  shortfall is one division. A cycle spread over two or three patterns - one that makes a from b while another
  makes b from a - was recognised and then left alone, and everything on it came back missing however much of
  it the network could really have made. It is the same division taken round the ring: multiply the ratios
  together and the ring either gives back more than it took or it does not, and if it does, one turn of it
  nets a fixed amount however far round it goes. A turn is sized so that no step has to round a craft up,
  because rounding each pattern on its own can quietly leave the ring short of what the arithmetic promised.
  The rest is unchanged in spirit: a loop grows what you already have and never conjures the first of it, so
  one thing on the ring has to be in storage to start it, and it is handed back at the end rather than spent.
  Ordering ten billion round a ring costs what ordering one costs.

- **A recipe sent from JEI puts the thing you were looking up first.** A recipe screen lists what a machine
  makes in whatever order it happens to draw them, and the first output of a pattern is not decoration: it is
  what an interface waits for to unlock, and the one a plan settles the others after. Someone who searched for
  the byproduct of a two-output recipe meant that one, and JEI knows which it was - it is the thing the search
  was focused on. The pattern is now encoded with it at the front. Nothing moves when the player was browsing
  rather than searching, or was looking up what an ingredient is used *for* rather than how to make it, and
  the outputs themselves are unchanged either way.

- **A request too large to plan says so instead of coming back empty.** A plan has ceilings - on how much of
  the network one request may reach, and on numbers fitting in a `long` - and reaching one used to be written
  to the log and nowhere else, leaving an empty confirmation screen and no hint that anything had happened.
  The confirmation screen now says it in the same place it says every other reason a job did not start.
  Nothing about the network is wrong when this appears; the order is simply beyond what can be written down,
  and the answer is to ask for less. The ceilings are on the *shape* of a request and never on how much was
  ordered - ten billion of a thing plans as fast as one of it and is not refused.

- **A pattern with a mould in its first output slot is planned properly.** A pattern is written with several
  outputs in whatever order the player put them, and the one at the front was taken as the thing the pattern
  is for. Usually it is - but a mould that goes in and comes out again, listed above the thing being cast,
  made the two appear to wait on each other, and a pattern that works perfectly well was left unplanned with
  its output reported missing. What a pattern hands straight back is never the thing it is for, so the front
  slot is no longer read as gospel: the first output the pattern does not also take in is the one the others
  are settled after. Which outputs a pattern can be asked for is unchanged - any of them, as always.

- **The crafting plan tree says when a step is one it has already set out.** A plan is a graph rather than a
  tree: one step can feed twenty others, and drawn out in full that is twenty copies of everything underneath
  it - a shape that used to be held back only by the old calculator being too slow to reach it, and that the
  new one reaches in milliseconds. So a thing is set out once and the later mentions say how much of it that
  branch wants and leave the working to the first, which keeps the drawing the size of the plan instead of the
  size of every path through it. Such a mention is outlined in blue and says so when hovered. The one that
  *is* set out in full now also says what the whole plan makes of it, because a branch asking for a hundred
  used to sit above working that explained five hundred and simply looked wrong.

- **Autocrafting is planned by the new solver, and the old crafting tree is gone.** This is the change the four
  before it were building towards, and it is the one a player will feel. A plan no longer costs anything for
  how much was ordered: the same request for one and for ten billion is the same work, where the tree walked
  it once per item and copied the whole network ledger to do it. A chain of patterns can be any length -
  ten thousand deep is a plan, where before it was a stack overflow. A thing several branches need is worked
  out once instead of once per branch, so the shapes that used to take minutes are milliseconds. Along the way
  the answers themselves get better in three places we can name. **A request that cannot be met costs half
  what it did**: a shortfall is a number the solver reports rather than an error it throws, so there is one
  attempt where there used to be two - the real one, and then the whole calculation again from scratch to find
  out what was missing. **What the confirmation screen shows is what will actually happen**: when a preferred
  pattern runs out of its ingredient the plan moves the rest onto the next pattern in *every* mode, so a
  screen saying "missing 150 dust" where the network would in fact have used the furnace is gone, and a forced
  start now does what the preview said. **Storage is handed out on the whole picture**: by the time a thing is
  decided every branch wanting it has been counted, so scarce stock goes first to a step that has no
  alternative rather than to whichever branch happened to be walked first - which also means the same network
  and the same request now give the same plan every time. One ingredient can be covered by several things at
  once, the way the tree did it: four of one substitute and six of another make ten crafts, and so do one
  part-worn tool and the rest fresh. And what was asked for is never spent to fill its own order - ordering a
  hundred when forty are on the shelf still makes a hundred more - with one exception, which is the only way
  a self-feeding pattern could ever start: the first of a thing a loop grows can come from the forty. Bytes are counted by the same rule as before, with
  one difference: a pattern that hands a container back no longer pays for that container on every craft, so
  such plans are cheaper and fit in a smaller cpu. Written up in `docs/CRAFTING_CALCULATION.md` - what the
  four layers are, which rules the arithmetic follows, what is deliberately not solved, and how to run the
  tests and the in-game rig against it.

- **A crafting cpu keeps hold of a tool instead of losing it after every craft.** A hammer leaves the cpu whole
  and comes back a little worn, which is a different thing entirely as far as the network is concerned - so
  nothing was waiting for it, it drifted off into storage, and the job that owned it went on asking for another.
  A job now recognises a worn version of a tool it is holding and claims it back, so the same hammer serves the
  whole run and what is left of it is returned at the end. Which ingredients are tools is worked out from the
  patterns the job was given, and what a craft costs in wear is not guessed at either: it is read from the very
  item the craft hands back, the same call the molecular assembler makes when it puts the slot down, so the two
  cannot come to different conclusions. A tool with no damage bar to measure - one keeping its wear somewhere of
  its own - still counts as one per craft, as it always did. **A plan asks for the tools a run will really wear
  out, not one per craft**: a hundred crafts with a sixty-craft hammer are two hammers, where before they were
  a hundred and a network holding one simply could not do it. What is left in a *particular* tool is counted
  too, since after a job the network holds part-used ones - a hammer with two crafts in it covers two, and the
  rest come from the next one, in the same breath. Both halves are needed for either to help: reserving two
  hammers is only safe because the job now keeps hold of the one it is using.

- **The solver understands a pattern that feeds itself.** Still wired to nothing; still only tests. A cycle
  used to be recognised and stepped around, which had a defect worth naming: the ordering stops at the first
  cycle and leaves *everything behind it* unplaced, not only the loop - so a step below one lost its pattern
  too and was reported missing while its ingredients sat in storage. The graph is now condensed into
  components when, and only when, a cycle is actually found, so what is below a loop is settled the ordinary
  way. A pattern that consumes some of what it makes is then run by dividing rather than by going round:
  each craft nets the difference, so the shortfall divides out once and a request for ten billion through a
  loop is answered as fast as a request for one - the shape that used to hang, at the size at which it hung
  worst. Nothing starts from nothing: a loop needs one craft's worth of its own output in hand, that seed is
  held back from being spent on the order itself, and a loop with no seed and nothing to make one is reported
  rather than attempted. A loop that gives back no more than it took is not treated as a source at all,
  because running it is a way of losing the thing. The same rule settles catalysts, which are the commoner
  half of this: what a pattern hands back is not something it consumed, so a mould that goes in and comes out
  is asked for once rather than once per craft, and is not counted as made either. A loop running through
  several different things is recognised and left alone for now; solving one wants more than the single
  division a self-feeding pattern needs, and it will get its own change.

- **A crafting plan solved on a graph rather than a tree.** Nothing uses it yet - the calculator a job runs
  through is unchanged - but the thing that will replace it is here and is tested. A node is a *thing* rather
  than a *request for a thing*, so the cost is the number of patterns the request can reach and the amount
  ordered does not enter into it: one of something and ten billion of it are solved in the same work, which
  the tests assert rather than claim. Keys are put in an order where every consumer of a thing is settled
  before the thing itself, so the whole demand for it is known at once - that is what lets storage be handed
  out on the full picture instead of to whichever branch was walked first, and it is why the answer no longer
  depends on the order slots happen to be written in. A pattern that runs out of an ingredient is held to what
  it managed and the next pattern for that key takes the rest, which is the spill the old tree did one craft
  at a time. A byproduct is credited to a ledger and settled after the output its pattern was chosen for, so
  the step that wants it finds it already made instead of crafting it again. Scarce storage goes first to a
  slot that has no alternative, since a slot with a choice can be sent elsewhere. Arithmetic is checked rather
  than saturated: an order that will not fit in a plan is refused outright, because a saturated plan looks
  finished and is nonsense. The ceilings are on the *shape* - how many things are reachable, how many
  connections between them - and never on the number of crafts, which would take away the ten-billion order
  for nothing. A cycle is recognised and left alone for now rather than looped over; making it productive is
  the next step. The tests run without Minecraft at all - no world, no registries, no items - which is the
  point of where the line was drawn: below the phase that resolves a pattern there is nothing but keys and
  longs. A container a craft hands back is counted as something that craft made, alongside the result: kept
  off to the side it would be spent by a step running before the one that gives it back, which adds up and
  cannot happen. An ingredient may also be measured in uses rather than in whole items, so a tool lasting
  sixty crafts is two tools for a hundred rather than a hundred stages of wear - nothing asks for that yet.
  Ten thousand patterns deep solves in 77 ms where the old tree would have run out of stack, and
  twenty-four levels of branches that share their inputs - sixteen million nodes to a tree - in under a
  millisecond.

- **A crafting test rig, so a change to the planner can be checked instead of remembered.** A developer block that is a whole ME network on its own - the storage, the power and the only machine on it, a machine that accepts every pattern and really performs it - so a test starts by placing one block and a crafting cpu rather than by building a network. `/ae2 craftingtest` runs fifteen scenarios through it: a plain chain, two branches meeting on one leaf, a preferred pattern running out of its ingredient and spilling onto the next, the same pair left at equal priority, a request nothing can satisfy, a forced start, a level emitter, a pattern making both ingredients of the next one, a pattern that eats its own output, a forty-step chain, two hundred branches feeding one output, the same question asked for one and for twenty thousand, and a plan actually handed to a cpu and watched until it is done. Each one records what the planner answered - whether it came back a simulation, the byte total, and the three plan counters - and the run reports how that differs from the answers recorded as right, line by line. Each is planned up to five times and the middle time reported, because the first answer of a session pays for the just-in-time compiler and can be two orders out; the time is reported and never compared, since a slower machine has not changed an answer. `/ae2 craftingtest baseline` records the current answers as those; naming scenarios runs only those. Recording is a separate word on purpose, because a baseline is an agreement that today's answers are correct and nothing should be able to make that agreement by accident. Nothing here is read by the mod: the block is behind `UnsupportedDeveloperTools` and the baseline lives in the config folder.

- **Co-processing units come in four sizes above the first.** A Quad Core, a 16 Core, a 64 Core and a 256 Core unit, each built out of four of the one below it, and each worth that many parallel operations on its own - so a CPU that used to need two hundred and fifty-six blocks to run 256 crafts at once now needs one. The block is still a co-processor in every other way: it forms part of the same multiblock, and a CPU counts what its blocks are worth rather than how many there are. The tier shows in the pattern inside the block and in the one lit across the face of a formed CPU: a point in a ring, then a cross through the ring, a square frame with lights at its corners, and an eight-rayed star. The family keeps its purple, since colour on a crafting cube already means storage size. `Features.CraftingFeatures.HighCapacityCoProcessors` turns the four off and leaves the original. Taken from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial); the patterns are this fork's own.

- **The Crafting Status, the Crafting Plan and a crafting CPU's own screen have a search box.** A large job fills several screens of rows, and the only way to find one thing in it was to scroll. It reads the same grammar every other box in the mod does - `"iron ingot"`, `iron | gold`, `-stone`, `@mod`, `#tooltip`, `$oredict`, `&id`, `/regex/` - and takes a name from an item on the cursor or dragged out of HEI, like the rest. It narrows what is shown alongside the Hide Stored button rather than instead of it, and a row it hides keeps counting: turn the query off and it comes back with its amounts intact. To make room for it the header keeps only the screen's name: the elapsed time and the byte count moved down to a line of their own, centred above the buttons they belong with. Both windows grew at the foot to hold that line, which their textures had no room for - the Crafting Status by nineteen pixels and the Crafting Plan by fourteen, which is what it took to leave them the same shape. The boxes are 118 wide, wider than the terminal's.

- The Crafting Plan's tree read its search as one lowercase substring of a name and nothing else. It reads the same grammar the ME terminal does now, out of the same code: `"iron ingot"` as one term, `iron | gold` for either, `-stone` to leave something out, and the `@` mod, `#` tooltip, `$` Ore Dictionary and `&` registry-name channels, plus a `/regex/` term. Hovering the field lists all of it - the tree's box had no tooltip at all before - and it holds a hundred characters instead of the thirty-two a query of this shape runs out of.

- The Crafting Plan window has stopped repeating the selected CPU's storage and co-processors along its bottom edge. The CPU table beside the window already draws both on the row they belong to, and spells them out again in that row's tooltip, so the line carried nothing the screen was not saying twice elsewhere. The window is sixteen pixels shorter without it, which also means one more row of the plan fits on a screen of the same height. The word "Simulation", which shared that line, moved up into the title, which it now replaces: an incomplete plan reads "Simulation - 1,234 bytes used" where a complete one reads "Crafting Plan - 1,234 bytes used". It stands in for the title rather than beside it because the two together run past the edge of the window, and because that is the first thing to say about such a plan. It is shown only once there is a plan to call incomplete - the old line put it there for the first frames of every plan, while the header beside it still read "Calculating...", because the field behind it reads as a simulation until the server says otherwise.
- **The Fake Crafting Card.** An interface carrying it finishes a pattern the moment it is handed over: nothing is expected back, and the job closes as if the results had arrived - for a machine chain that carries its own outputs, or one that consumes them. Nothing is created, so the card is a way to run a chain, not a way to make items. The idea and the card's name come from two LGPL forks that each ship their own version of it: [NAE2](https://github.com/AE2-UEL/NAE2), where it is the Job Auto-Complete Card, and [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial), where it is the Fake Crafting Card. Both reach it by mixin; here the medium answers for itself, so an addon's own pattern provider can do the same through `ICraftingMedium.isFakeCrafting()`. Turn the card off entirely with `FakeCraftingCard` in the config's `NetworkFeatures` section.
- **A fake pattern is a last step, and only a player can order it.** It is never used as an ingredient of another pattern - the step after it would wait forever for something that is never made - and a craft ordered by a machine, an interface with a crafting card or an export bus, will not use one either: that machine waits for a delivery that is not coming, and would order the same job again, forever. Such a craft simply does not start, the way any craft with no pattern behind it does not start. A pattern that also sits in an interface without the card keeps working normally everywhere, and the crafting CPU will not hand that copy to the carded interface unless it is the step that ends the job.
- Everywhere a key is shown, it is marked. In the Pattern Access Terminal an interface with the card has its whole row of pattern slots tinted amber - the card is in the interface rather than in any one pattern, so marking each of its up to thirty-six slots would say the same thing thirty-six times. Everywhere else it is the craftable "+" that turns amber instead of white, and it turns wherever that mark is already drawn: on an ME Terminal row, on a pattern terminal's ingredient and output slots, and on a recipe's ingredients in HEI. An ME Terminal row also says "Fake Craft" in its tooltip.
- A crafting plan that came up short can now be started anyway: the Start button reads **Force Start** when the network cannot supply everything, on the Crafting Plan screen and on the Crafting Tree alike, and pressing it plans the job again treating what is lacking as promised. The CPU takes the job and waits for those ingredients to be put into the network, the same way it waits for a level emitter's share, then carries on. The plan still lists what is missing, so it says what has to be brought. The mode is named `CraftingMode` after [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial); the approach is adapted from [RandomComplement](https://github.com/Circulate233/RandomComplement).
- **A formation plane takes a crafting card.** An active plane whose filter names something the network does not have orders it to be crafted, and puts down what comes back - so a plane can build from a pattern rather than from what happens to be in storage. A second button beside it, the same "craft only" the export bus has, tells the plane never to take the ready-made and always to order. Both buttons wait on the active mode as well as on the card: a passive plane is storage that is pushed into and has nothing to order. It orders exactly one placement's worth at a time - one block, one bucket, or a whole thrown stack where acceleration cards apply - because a plane that has just put a block down is blocked until somebody takes it away, and anything ordered beyond that would sit in the cpu with a job that never closes. If the space is taken by the time the craft arrives, the plane refuses the delivery and the cpu offers it again, so it places itself as soon as the way is clear. The card also brings the craft priority button, as it does everywhere else it can be inserted. Taken from [ExtendedAE](https://github.com/GlodBlock/ExtendedAE), whose Active Formation Plane carries the same card.
- The Crafting Status screen tells the two apart: a row a machine is working on still reads **Crafting**, while one the CPU can only wait for - a level emitter's promise, or what a forced job was short of - reads **Waiting**. Both used to read Crafting, which was wrong for a level emitter long before Force Start existed and made it common. A waiting row is tinted orange rather than the green that marks work in progress, and orange wins over both green and yellow on a row that is partly each: those two say the network is getting on with it, and orange says it cannot until someone brings the rest.
- The list of crafting CPUs beside the Crafting Status, Crafting Plan and Crafting Tree screens can be searched and filtered. A search field in the panel's header matches a CPU by its name - or by the name of what it is crafting, so "who is making iron" is a question the list can answer - and four buttons above the panel narrow it further: show every CPU or only the busy or only the idle ones, show only those set to take player or automation requests, and order the list by name, by crafting storage or by co-processors, ascending or descending. All four are remembered between sessions; the search text is not. The CPU currently selected is always shown, whatever the filters say, so a job is never sent to a processor that has been filtered out of sight.
- A crafting CPU can be renamed with the Certus Quartz Cutting Knife, which every other AE block already allows. A formed and powered CPU used to swallow the click and open its own screen instead, whatever was held, so the only way to name one was to name a crafting unit in an anvil before placing it. A CPU's name is still the names of all its named blocks joined together, so name one block to name the whole thing.
- The Crafting Tree puts Start where the Crafting Plan screen puts it, against the right edge of the window rather than the left, and gained the **Cancel** button it never had, against the left edge. Cancel steps back to the amount screen the job was ordered on, or out to the terminal when no amount screen preceded it, exactly as it does on the plan screen.
- A crafting CPU that refuses to form now says why, over the hotbar, to whoever placed the block that broke it. Four reasons are covered: the CPU is larger than the size limit, it reaches into a second chunk while that is forbidden, it is not a solid box of blocks, and it holds no crafting storage. All four used to fail in silence, leaving nothing but blocks that would not join up - and the hollow-box case did it by throwing an exception that was caught and discarded.
- The size a crafting CPU may reach is configurable per axis, through `maxSizeX`, `maxSizeY` and `maxSizeZ` in the config's `craftingCPU` section, from 1 to 64 blocks. The default is 17, which is what AE has always allowed - the old limit read as 16 in the code but let a seventeenth block through. Raising it is not free: every recalculation walks the whole box, so a much larger CPU costs more each time one of its blocks changes.
- A crafting CPU can be required to fit inside a single chunk, through `requireSingleChunk` in the config's `craftingCPU` section. It is off by default and nothing changes while it is off. Turned on, a multiblock reaching into a neighbouring chunk does not form at all - the same refusal a CPU larger than the size limit already gets - and one already built across a chunk border falls apart the next time it is recalculated, on the next block update or chunk load there.
- `ICraftingGrid.beginCraftingJob` takes a `CraftingMode`, and `ICraftingJob` reports the one it was planned in.
- **A crafting job carries a priority.** When several jobs are running and more than one of them wants the same machine - one compressor, one furnace behind an interface - whichever CPU the network happened to reach first took it, and that order was whatever a hash set handed over: not chosen, not the same in two worlds, and impossible to influence. A job now carries a priority, a whole number that may be negative and defaults to 0, and a machine that comes free is offered to the highest priority job waiting for it. Jobs of equal priority take turns, one step a tick, so two background jobs on one machine no longer leave one of them permanently behind the other. The same order decides who gets first refusal on an item arriving in the network, so a job served first at a machine is also served first with what comes back from it. Priority orders and does nothing else: it does not choose which CPU takes a new job, and a job with nothing to compete against runs exactly as fast at -5 as at 0. It stays with the job for as long as the job runs, is saved with it, and returns to 0 when the job ends or is cancelled; raising it does not take back a pattern a machine has already begun, it decides who gets the next free one. The number is typed on the same amount screen every other number in the mod is typed on, and it is set in four places: beside Start on the Crafting Plan and on the Crafting Tree, which share it, so an order can be given one before it is started; beside Suspend on a crafting CPU's own screen and on the Crafting Status, which change a job already running - the same right Cancel beside them already has; and in the left-hand column of an ME Interface and an Export Bus, under the button the crafting card adds, so what those two order for themselves is worth what you say it is. That screen is drawn over the one that asked for it rather than in its place, so a crafting plan that cost a whole calculation to work out is not thrown away to type one number. A CPU's tooltip in the crafting status list says what it is running at, unless that is 0. The idea is [AE2CraftPriority](https://github.com/yuhhamu/AE2CraftPriority)'s.
- `ICraftingGrid.submitJob` takes a priority, and `ICraftingCPU` reports the one it is running at.

### Config

- Every number behind an upgrade card is in the config now. `upgrades.cards` says how many of a card fit in a machine, part, cell or tool wherever more than one does - `energy.portable_cell`, `capacity.part.bus.import`, `speed.molecular_assembler` and so on - and zero there refuses the card outright. Only the cards a second of which adds to the first are listed: acceleration, capacity, energy and pattern expansion. The rest - fuzzy, inverter, sticky, equal distribution, overflow destruction, crafting, fake crafting, redstone, magnet and quantum link - mean the same whether one or three are in, so there is nothing about them to tune. `upgrades.points` caps how many points of an upgrade a host will take however many its cards carry. Every one of those is zero - no cap - to begin with, because AE2's own cards are worth a point each and are already limited by how many fit; a cap only starts to mean something once an addon ships a card worth several, and whether that is too much is the pack's call rather than the mod's. `upgrades.cardPoints` says what one card is worth wherever it is installed, including the cards that only ever go in singly, because what a point means there is an addon's to decide. And `energyCard` says how much of each machine's own capacity one energy card adds: eight for a portable cell, a matter cannon and a colour applicator, one for a wireless terminal, a half for the vibration chamber. The file writes itself on the first run with every entry at the value the mod shipped, so nothing changes until something is edited. All of it needs a restart, which the entries say.

### Energy

- The **Crystal Resonance Generator** is here, from [modern Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2): a block that makes power out of nothing, at 20 AE/t by default. Only one of them runs on a network, however many are built - the rest are held quiet, and quartz fibre does not get around it, since the grids a fibre ties together count as one for this. A suppressed generator says so in Waila and The One Probe. It asks for no channel and keeps generating while the network is dark, so it can bring a network that ran out of power back on its own. It joins the grid through the face it stands on, so it goes onto a cable or a machine, and the rate is configurable through `rate` in the config's `crystalResonanceGenerator` section, where zero turns it off. Crafted from gold rather than the copper modern AE2 asks for, since 1.12 has none: four gold ingots, a block of fluix, a charged certus quartz crystal and three iron ingots.

- The **Energy Card** is here, from [modern Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2): it enlarges the battery of the tool it is installed in. Two fit in a portable cell, a matter cannon and a colour applicator, and each is worth eight times the tool's own battery, because the card is crafted from an advanced card and a dense energy cell and a dense cell holds eight times a plain one - so a portable cell with two of them carries seventeen times what it carried empty. They go in through the Cell Workbench, in the slots those three tools already had, and they compete for those slots with the cards already there rather than adding new ones. Pulling a card back out leaves the tool no fuller than its smaller battery allows, so charge above the new maximum is lost.

- The **Vibration Chamber** takes three of them, its first upgrade of any kind, and each is worth half of what the chamber makes on its own: three of them get two and a half times the power out of the same coal. Whether that shows up as more power or as fuel lasting longer is up to the network, since the chamber already slows itself down when the grid cannot take what it makes. The screen wears the same upgrade strip every other machine does, and the cards drop with the block and travel on a memory card.

### Inscriber

- The Inscriber gained the three buttons [modern Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2) gives it, down the left of its window. **Automation Access Mode** decides whether each face of the machine reaches one part of it - top and bottom for the plates, the other four for the input and the result - or whether every face reaches all of it. **Auto-Export** hands the finished item to whatever inventory is against the machine, a face at a time, skipping the plates' own two faces while the faces are kept separate. **Input Slot Stack Size** lets the three input slots hold 1, 4 or 64 rather than the single item they always held, so a hopper can keep the machine fed instead of feeding it one at a time.
- **The default access mode changed: every face now reaches every slot.** That is modern AE2's default and the friendlier one, since a hopper sitting on top of an inscriber could never reach the input slot before. Automation that pulls the presses back out of a machine will stop working, because a combined machine only hands out its result - put the mode back to separate faces with the first button and it behaves exactly as it always did. Inscribers already placed in a world pick up the new defaults, along with a 64-item input buffer.
- Its empty slots now say which faces of the machine reach them, and the answer follows the access mode. A slot with something in it says nothing, because the item's own tooltip is there instead.
- Two things follow from a buffered input slot, and both are fixed here rather than left to bite: a recipe is matched by what is in the slots and no longer by how many, and a press consumes one item from each slot rather than emptying them, so a stack is worked through one at a time. Renaming with a Name Press does the same - it used to build its recipe from the whole stack, which with a buffer would have handed back sixty-four renamed items for the one it consumed.
- The machine only runs while the result would fit. A full output slot used to leave it grinding on with nowhere to put what it made, which cost nothing when the input held one item and would cost a great deal with sixty-four.
- Progress is no longer thrown away when the input slot is topped up. It resets only when the item in a slot actually changes, so feeding a working machine does not send it back to the start.
- **Auto-Export picks its faces.** The button no longer switches the export on and off: it opens a panel beside itself with the six faces of the machine laid out as a cross - top, then left, front and right, then bottom and back - named as a player standing in front of the machine sees them, so the choice turns with the machine when it is rotated. A face shows the block against it and is green when the result is pushed through it, red when it is not; a face with nothing there that could take the result is a plain grey button, and so are the top and bottom while the sides are kept separate, since those faces belong to the plates. Nothing chosen means nothing is exported. With several faces chosen the result goes to them in turn rather than filling the first one before the next is tried. A machine that exported before exports through all six faces, and one that did not, through none; a memory card carries the faces, and an older card's on or off is read the same way.

### Interfaces

- **An upgrade card shift-clicked into an interface goes into the upgrade slots or nowhere.** It used to end up in the two rows in the middle of the screen whenever the four slots on the right would not take it - a card the interface has no use for, one over its limit, or simply the rest of the stack after the first went in. Those rows are what the interface stocks and hands to the machine beside it, so a card put there quietly walked into a furnace. Shift-clicking a card now fills the upgrade slots and leaves whatever will not fit in your own hands, which is also how it behaves out of a network tool. Putting a card in those rows on purpose still works - drag it in, as before.

- **Blocking mode has a third setting: smart.** Blocking exists so a machine part way through one recipe is not handed a second, but it also refuses to hand that machine another helping of the recipe it is already running - and a machine with an input buffer big enough to take one just stands there instead. The button now cycles off, blocking, smart, where smart blocks everything except a repeat of the last thing that face was given. Taken from GTNewHorizons' Applied Energistics 2 Unofficial, which spends a separate switch on it; the memory is kept **per face** here rather than per interface, because ours looks at up to six machines at once and one memory for all of them would let a repeat of the recipe machine one is running be shoved into machine two on top of what it is running. The same holds a level down: through a ME P2P tunnel the interface has one face and many machines, so each tunnel output keeps its own memory and the tunnel - which already judges blocking per output - makes the exception for the machine actually running the recipe. A face pointed at another network is unaffected: a network is not busy, only full, and a second helping does not empty it. Existing interfaces read back as they were saved - the two old settings kept their names.

- **An interface can be given a picture of its own.** The Pattern Access Terminal, the Interface Configuration Terminal, the screen that asks where to send a pattern and the crafting tree all draw an interface as the machine standing beside it, which says everything until there are six of them along one row of assemblers - or one that feeds nothing yet and is drawn as a blank. The quartz cutting knife's screen carries an icon slot beside the name box now: put any item in it, by hand or by dragging one out of JEI, and the interface is drawn as that everywhere. While the slot is empty it shows the machine's own answer, greyed, so it is plain what clearing it goes back to, and a button beside the name clears the name and the icon together - a right click on either still clears just that one. The picture is kept in the interface and travels with it when it is taken down with a wrench, the way its name always has. The Pattern Access Terminal also stopped putting two differently pictured interfaces under one heading: a row is a name and a picture now, since a player who gave them different ones did it to tell them apart.

### Memory card

- A memory card stored a name it never applied. Every machine copied wrote its custom name into the card's data, and pasting the card read the settings, the filter, the priority and the cards back out and ignored the name entirely - so the field rode along on every copy doing nothing. It is written only onto the item a wrench leaves behind, which is the one place it was ever read.
- **A memory card copies the cards installed in a machine, not only its settings.** Everything else about a bus travelled - the filter, the settings, the priority, the key types - so a copy of a bus with four acceleration cards and a capacity card came out looking identical and working nothing like it, and the cards had to be put in by hand afterwards. They are on the card now, for everything with an upgrade slot: buses, planes, level emitters, both interfaces, the molecular assembler, the IO port. Pasting leaves the machine holding exactly what the copy names - a card it does not name is taken back out - and the cards themselves are real items rather than a number to be conjured: what is missing is drawn from the player's inventory and from a network tool they are carrying, what is taken out is handed back the same way, and anything neither will hold falls at the player's feet. In creative mode the set is simply applied, free. If the player is short of a card, the rest are installed and one line says so, the way copying patterns has always said it. The cards are restored before the filter and before any patterns, because how many slots a machine offers for either is decided by the cards standing in it. Copying upgrades with a memory card is behaviour taken from [modern Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2), which also reaches into the network tool for them.
- The priority a machine orders its crafts at travels with the rest. An export bus, an interface or a formation plane carrying a crafting card has two priorities - the one that ranks it against other machines for storage, and the one its jobs are queued at - and only the first was on the card, so a copied machine went on ordering at whatever it had. A card written before this says nothing about the craft priority rather than zero, so pasting an old one leaves it alone.
- The card itself says what it carries: a copy holding cards or patterns names how many of each under the name of the machine it was taken from, since pasting it now costs the player those items.

### Monitors

- **Every monitor has a window now.** Sneak-right-click a Storage or Conversion Monitor with an empty hand and it opens: a slot for what it watches, which takes an item from the inventory below or one dragged out of HEI, and holds a fluid or any other kind of key just as well; and the lock, which used to be that same gesture. Nothing else changed - clicking a monitor with something in hand still points it at that, an empty hand still clears it, a wrench still turns the display, and a locked monitor still keeps its key against all of them, and against a drop from HEI. The lock moved because there was one gesture per setting and none left over for a third.

- **A monitor can show how fast what it watches is moving.** Two buttons in that window: the span - `Off`, `/t`, `/s`, `/m`, `/h` - and which figure to show - `Net`, `In`, `Out`. Switched on, a coloured line appears under the amount on the monitor's face: green when the network is gaining, red when it is losing, grey when nothing is moving. On a locked monitor the lock's two lower corner marks make way for that line, and the upper two still show the lock. **Net** is what the network gained or lost, which nothing can inflate; **In** and **Out** are what actually passed through, which is the only way to see a line that produces and consumes at the same rate - net calls that zero. Waila shows all three at once. The span also decides how much history the figure is averaged over, five seconds for the short units and a minute for the long ones, so a per-tick reading is allowed to jump while an hourly one holds steady; `/h` measures a minute and multiplies rather than waiting an hour to say anything. The idea is GregTech: New Horizons' Throughput Monitor, which Advanced AE also has; both are separate parts to craft and both measure only the net change. This is a mode on the monitors already on the wall, off until switched on.

- **It costs the server nothing until someone switches it on.** The network already sees every change to its contents one at a time; metering keeps the two directions apart instead of adding them up, and only for the handful of keys a monitor actually asked about - one lookup per change, behind a test that is free while nobody is metering. It is deliberately not something a watcher gets for free: a terminal watches every key in the network, and a meter inherited from that would meter the lot. A metering monitor sends its rate to nearby players only when the number a player would read changes, rather than every tick it moves. `monitorThroughput` in the config turns the feature off for a server entirely.

### Network visualiser

- **A new tool draws the network in the world.** Right-click a machine or a cable with the Network Visualiser and it draws the whole network around it: a cube at every block with a node, a box along every connection, and, close up, the number of channels each connection carries. A link is coloured by how full it is and drawn as thick as it can carry - the thickness comes from the channel tier, so a tier an addon registers is drawn wider with no code here - a node turns red when something at that position is asking for a channel it did not get, and a P2P link wears the four colours of its frequency, the same four the tunnel face shows, so several tunnels in one block can be told apart. It binds to the *face* that was clicked, which means clicking the face of a P2P tunnel shows the sub-network behind it. Right-clicking the air steps through four modes and sneak-right-clicking unbinds. Binding needs `BUILD` on that network and the check is repeated every time the picture is rebuilt, so it cannot be used to read a stranger's base through its walls. The idea comes from AE2Stuff by bdew and from the port of it in GregTech: New Horizons; the code is this fork's, since AE2Stuff is under a licence that cannot be mixed into an LGPL tree.

- **It is built so that neither side pays for it when it is not in use.** A network nobody is pointing a visualiser at costs nothing at all - no grid cache, no field, no per-tick work. A held one is served at the end of the server tick: the network is walked at most once every twenty ticks by default, **one walk serves everyone watching it**, and the result is not sent at all if it has not changed. The walk follows connections outwards from the bound block and stops at 16 384 of them, so what is drawn is always a connected picture around what you bound rather than scattered fragments; both numbers are in the config. On the client the geometry is world-space boxes in one buffer on the card, rebuilt only when the network or the mode changes, and drawn in a single call - AE2Stuff rebuilds a quarter of a million vertices through the tessellator sixty times a second, which is why it costs frames. Its lines also use `glLineWidth`, which is measured in screen pixels, so a receding network keeps four-pixel lines while everything between them shrinks and turns into a solid mat; a box is measured in blocks and thins away like the cable it follows. The channel numbers are laid out from the font sheet by hand, since the alphabet is ten digits, so every number on screen is two draw calls rather than one call each.

- **The colours are all in the client config**, along with the render distance, the distance at which numbers appear, and the size of a node and a link. The load gradient defaults to green and red, which is the pair the commonest colour blindness cannot separate, so both ends of it can be changed.

- **For addon authors:** anything that makes a real `IGridConnection` is already drawn - the visualiser walks connections, so a wireless connector joining two distant nodes appears as a long link with no code at all. `INetworkVisualiserProvider` is for the rest: giving your links and blocks a look of their own, and adding machinery that belongs in the picture but has no node in the grid. A style crosses the wire as a `ResourceLocation` and becomes a colour on the client through `NetworkVisualiserStyles`, so the colour stays the player's to change and an addon installed only on the server leaves links that are drawn plainly instead of a client that cannot read the packet. This is api amendment 51; the GregTech: New Horizons port of AE2Stuff, which had to import GregTech's own tile entities into the visualiser item to draw its proxy hatches, is why it exists.

### Networking

- **The ME Storage Exposer**, as a block and as a part. It lets pipes and machines take whatever the network holds, as if it were a chest with a slot for every item and a tank for every fluid: the block to all six sides, the part to the one block it faces. Nothing can be put in through it, and it offers only what is stored, never what could be crafted. It takes a channel, and a storage bus refuses to read one, which would count the network a second time with every look. Adapted from [NAE2](https://github.com/AE2-UEL/NAE2), including its textures and recipe.
- **A network is told what moved instead of counting everything to find out.** Any network with something watching it - an open terminal, a storage monitor, a level emitter - used to recount its entire contents twenty times a second, whether or not anything had moved. On a large network that was the single most expensive thing the server did: measured at **25 milliseconds a tick** for a thousand mounted cells, against a tick budget of fifty, and five nanoseconds for the same network with nobody looking. Storage now reports its own changes and the network keeps a running total, so a tick costs what moved rather than what is stored - the same network idles at tens of nanoseconds and takes about ninety microseconds on a tick where a hundred different things changed. Nothing about the behaviour changes: watchers are still told once per tick, in one batch, exactly as before. Modern AE2 recounts the same way and this is a deliberate departure from it, back to how the fork's own ancestor worked.
- **A network with no Sticky Card stops looking for one on every insertion.** Sticky mounts get first refusal on whatever they are interested in, which meant walking every mounted cell before the ordinary search even began - on a network of a thousand cells that walk was almost the whole cost of putting an item away, because the ordinary search stops at the first cell that already holds the item and rarely looks further. The network now knows whether it has any sticky mount at all and skips the pass when it has none, which is nearly every network: measured at 1 578 ns down to 87 ns per insertion on a thousand mounts. Nothing changes where a Sticky Card is actually installed.
- **For addon authors:** storage mounted onto a network should implement `IStorageChangeSource` if its contents can change for any reason other than the network itself inserting or extracting. Everything AE2UD ships already does. A mount that neither implements it nor calls `IStorageService.invalidateCache()` after changing behind the network's back will show a stale count in terminals, and will not correct itself. The new `auditNetworkStorage` option in the config's `general` section, off by default, counts every network the slow way once a second and logs whatever disagrees with the running total, naming the mounts - turn it on while chasing a wrong count, not in production.
- **Particles near cables stop costing the client a tenth of its time.** Anything that moves with collision on - and a Thaumcraft particle does, thousands of them at once around a large base - asks every block it touches for its shape each tick, and a cable bus built that shape from scratch every time. Worse, it looked up the cable render mode once per side while doing it, which walks the player's hotbar looking for a network tool, so one cable cost 63 slot checks per particle per tick - for an answer a collision box never uses, since only the selection outline hides facades. Measured on a client profile of such a base at **2.6 seconds of 23**, five times what the EnderIO conduits in the same query cost. The client now keeps each bus's collision shape until something changes it: a packet for that bus or for one beside it (a dense cable and a plane both take their shape from their neighbour), a part added or removed, the bus turning. The render mode is read only for the outline, on both sides. The server builds its shapes as before - it has no particles, and it never had the hotbar walk.

- How many channels a node carries is no longer one of two fixed sizes. Every cable, controller face, quantum bridge and P2P tunnel now names a **channel tier**, and each tier's number is read from the `ChannelTiers` section of the config, where `0` carries nothing and `-1` means the node imposes no limit of its own. An addon registers its own tier through `IChannelTierRegistry` during pre-initialisation and declares it from `IGridBlock.getChannelTier()`, which is all that is needed to ship a cable of any size; the tier appears in the config file by name, so a pack can retune an addon's cable without the addon knowing. A node that names no tier falls back to the `CANNOT_CARRY` and `DENSE_CAPACITY` flags exactly as before.
- A connection is as wide as the narrower of the two nodes it joins, rather than being capped at the dense cable's size whatever it runs between. That cap used to be the real limit on what one controller face gives, which meant the dense cable's setting silently governed the controller as well; a controller face now has a tier of its own, unlimited by default, so what a face gives is decided by the cable plugged into it. Nothing changes at the sizes AE2UD ships - the largest cable is still the dense one at 32 - and it is what lets a larger cable from an addon actually carry what it says.
- A cable's item tooltip says how many channels it carries, so the number can be read at a crafting bench rather than only from a placed cable, and a pack that changed it says so. Waila and The One Probe used to work the same number out from the cable's class, which was wrong for anything an addon shipped and silently showed nothing at all for one that was not ours; both ask the cable now.
- **A client uses the channel tiers of the server it is on.** A tier's number comes from the config file, and nothing made a client's file agree with the server's, so a pack that changed a tier only on the server had cable tooltips, the channel marks on smart cables and Waila showing the client's numbers while the network ran on the server's. The server sends its numbers as a player joins, and the client goes back to its own once it leaves.
- A smart cable's channel indicator is drawn as a fraction of what that cable carries rather than of what a normal cable carries, so a larger cable no longer looks permanently full. Setting a cable below its stock size also used to divide by zero and take the client down with it - the eight marks are scaled now, not divided into.
- The thickness a bus adds to the cable it sits on was measured against the number of channels a normal cable carries. Both happened to be 8, so it worked; the two are unrelated, and lowering that setting made buses stop drawing their collar.
- The quantum bridge and the ME P2P tunnel stop borrowing the dense cable's number. The bridge has a tier of its own, still 32, covering all nine blocks of a ring - everything crossing it funnels through the centre, and cables reach only the four side blocks, so there is no single cable for it to defer to. The tunnel is the opposite case: exactly one cable at either end, so it now imposes no limit of its own and carries whatever the narrower of those two allows. With the cables AE2UD ships that is the same 32 as before.
- What an ME P2P tunnel **costs** the network it sits in is now `p2pTunnelChannelCost` in the config's `general` section, still 1. It was the one number in this whole subsystem a pack could not touch, and the tunnel becoming as wide as its cables is what made it worth pricing.
- How many channels a network with no controller carries is now `adHocNetworkChannels`, still 8. It used to be the normal cable's capacity, so raising that raised this by accident.
- **The `normalChannelCapacity` and `denseChannelCapacity` settings are gone.** They are now the `appliedenergistics2:normal` and `appliedenergistics2:dense` lines of the `ChannelTiers` section, and the old keys are not read - a pack that changed either of them has to set the new one, or it goes back to 8 and 32.

### Planes and buses

- **A storage bus can be told which key types it stores.** The second button beside its window opens the same type picker the import bus and the terminals already use, and a type turned off there is neither reported to the network nor accepted into whatever the bus is pointed at, as though that block had never held the type at all. A tank sitting inside a chest, a machine that shows both an item and a fluid side, or a bus mounting another ME network whose fluids should stay in it - all of them used to be all or nothing. The choice holds however the storage was resolved: the per-type strategies that read an ordinary block simply leave the disabled ones out, while another ME network and a Storage Drawers repository, which hand back one storage with no seam to leave anything out of, are filtered on the way out. At least one type is always on, and a bus placed before this keeps acting on everything. Filter slots are left alone - a fluid named in the filter of a bus with fluids turned off is simply never matched, and turning the type back on brings it back. Modern AE2 offers this picker on an import bus and an ME chest, but not on a storage bus.
- The picker now names what it is for rather than guessing. It carried two sets of words - a terminal saying "Visible Types", a bus saying "Imported Types" - and chose between them by asking whether changing the selection needed build permission, which is a different question that happened to have the same answer twice. A machine says which of the three it is, and a storage bus says "Stored Types". The three buttons also stop borrowing the wrench that means priority and partitioning, and wear a list instead.
- A filter naming a key type its bus is set to ignore is greyed out, the way every slot greys when the network is dark, and says why when the cursor rests on it. Nothing about the filter changes - it is kept, and means what it always did the moment the type is turned back on - but until then the bus walks past it, and the screen had no way of saying so. This was already true of an import bus, whose type picker has been there since the buses learned about types, and where a filtered fluid simply stopped being imported with nothing on screen to explain it.
- **A formation plane can be told which key types it places.** It builds one placement strategy per registered type and hands each key to whichever answers, so a plane with an empty filter accepted anything the network cared to push at it - there was no way to say "blocks, but never fluids" short of naming every block in the filter. The button is the same picker, and a type turned off is left out when the strategies are built, so the plane simply reports back that it took nothing. Its window says "Placed Types" rather than borrowing the words meant for a bus. Both planes list only the types they could act on at all - a type an addon registers without a placement or pickup strategy never appears, since turning it off would change nothing.
- **A formation plane can fetch what it places instead of waiting to be filled.** The button beside its window switches it between passive - mounted in the network as storage, placing whatever is pushed into it, which is how it has always worked and still is by default - and active, where it is no longer storage at all and instead takes what its filter names out of the network, one placement at a time. An empty filter in active mode places nothing: an active plane is told what to put down rather than deciding for itself. The inverter card has nothing to say there either, so it goes on meaning what it means in passive mode. A fuzzy card lets a named item stand for its damage range, an acceleration card multiplies what goes out per operation (which only a stack thrown into the world can use - a block goes down one at a time), and a redstone card gives the plane the switch it never had. The idea, the card set and the acceleration multipliers are [ExtendedAE](https://github.com/GlodBlock/ExtendedAE)'s, whose Active Formation Plane is a separate part; here it is the same plane in another mode.
- The buttons beside a formation plane pack themselves down the column, so a card that is not installed leaves no hole in the middle of it. That packing was written for the import and export buses and lived in their screen alone; every screen of that family shares it now, which is what lets the plane show a redstone button and a fuzzy button that each come and go on their own.
- **An annihilation plane has a window of its own, and a filter in it.** It had neither: it broke whatever it was pointed at, and the only way to make one selective was to point it at something selective. The window is laid out like the formation plane it mirrors - two rows of filter growing to five with capacity cards, five upgrade slots - and an empty filter still means everything, so a plane placed before this behaves exactly as it did. A fuzzy card matches on damage and an inverter card turns the list around into what the plane must leave standing, which is the way most of them will be set up: break everything except the two blocks worth keeping. The plane also gets the type picker, so one that should collect blocks but leave a lake alone can say so.
- A block the filter rejects is left standing rather than broken into nothing. The plane asks whether the whole drop can be stored before it breaks anything, and the filter answers on that same path, so refusing costs the block nothing. A block dropping several things of which one is filtered out is left alone too, for the same reason - the plane never breaks what it cannot take in full.
- The One Probe lists an annihilation plane's enchantments, under the same "Enchanted with:" heading Waila already showed. They decide what the plane does - silk touch and fortune change what it gets back, efficiency and unbreaking what it costs in power - and a placed plane looks the same with or without them, so with The One Probe the only way to find out was to break the plane and read the item.
- **A storage bus on Storage Drawers keeps up with a steady flow of items.** After every item it put in or took out it read the whole drawer group again, a few hundred drawers behind one controller, and woke itself to read it once more the next tick, so under a constant flow each such bus rescanned every tick and paid several times what the drawers themselves cost. It now counts what it moved under that item alone and leaves its ticking as it was; its own rescans, from every five ticks to every three seconds, still pick up what changed beside it - a hopper filling the drawers, or the other tiers of a compacting drawer.
- **A machine counts its upgrade cards once, not every time it asks.** An import or export bus asked how many cards
  of each kind it held about six times a tick - for its slots, its speed, whether it should sleep, whether it
  pulses - and each answer walked every card slot and built a fresh item to look the host up by. On a server
  profile with many buses that came to 0.7% of the whole tick. The count is kept now and taken again only when
  a card goes in or comes out.

### Storage cells

- **A storage cell keeps what it holds in a file of its own, not in its item.** A cell's contents lived in the item's NBT, which grew with every type it held and every tag those types carried, went into the chunk or the player file with it, and was read back whole whenever anything opened the cell: a drive of full cells could push a chunk past what the game can save, and a portable cell reloaded its entire contents for every block a mining tool broke. The contents live on the server now, one compressed file per cell under the world's `AE2/cells`, named by an id the item carries, and every inventory opened on the same cell shares one copy in memory. The item keeps a summary - the id, its type and byte counts and the five entries there is most of - so a tooltip still reads without asking the server; the view key's window asks for the whole list when it opens, and says so until it arrives. Files are written when the world saves, on a thread of their own, and `/save-off` holds them back like everything else. A cell is given its id by the first thing put into it and loses it, and its file, when it is emptied. A cell that already holds something moves to a file the first time the server opens it, and one found with contents both in its item and in a file has the two added together.
- **Putting an item into a cell no longer builds a copy of it first.** A cell makes sure it is not being handed a storage cell with something still in it, and it found out by building an item stack - capabilities, tag and all - out of every item a network put into it. It asks the item now, and builds a stack only for an item that really is a cell. An addon's cell handler can answer the same way through `ICellHandler.isCell(AEItemKey)`, registered as amendment 56; one that does not is asked as it was before.
- **A storage cell adds up what changed instead of adding up everything.** Every insertion and extraction recounted the cell's whole contents to work out its new total, and threw away its per-type byte counts so that they had to be rebuilt the next time anything asked how full it was. On a full cell that was a pass over sixty-three entries per item moved, twice; it is now one addition. Measured at 1 100 ns down to 106 ns per insertion into a full cell held in a drive.
- **Storage cells go up to 16384k.** Four tiers above 64k - 256k, 1024k, 4096k and 16384k - for item cells and fluid cells alike, each with its own storage component. The numbers continue the ladder the first four already walk: bytes per type quadruple every step (2,048 up to 131,072) and idle drain rises half an AE per tick (2.5 up to 4.0). Type counts do not move - sixty-three on an item cell, five on a fluid one - because a tier says how much fits, not how many kinds. Every component is three of the tier below plus an engineering processor, which until now was needed for no cell at all, and the housing is the same at every tier: what a cell costs sits in its component. The crafting storage blocks follow their components up the same four tiers, so a crafting CPU can be built out of 16384k blocks - the colour ladder carries on past the 64k block's cyan into azure, blue, violet and pink, since a block has no housing to brighten and only its colour can say which tier it is. One switch, `Features.Storage.HighCapacityStorage`, turns all of it off. The creative tab lists materials in the order they are declared now rather than alphabetically, so the storage components read 1k to 16384k and the presses, prints, processors and cards stand with their own kind. JEI is not affected: it orders an item's subtypes by metadata and nothing a mod does can move them. The tiers and their figures are from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial), as is the component artwork; the cells themselves wear this fork's own, redrawn from the dense cells of [NAE2](https://github.com/AE2-UEL/NAE2).

- **Portable cells go up to 16384k as well.** The Portable Cell is the 1k tier now, and seven follow it - 4k, 16k, 64k, 256k, 1024k, 4096k and 16384k - each crafted the way the first always was, from an ME Chest, the storage component of its tier and an Energy Cell. A portable cell holds half of what a storage cell of its tier holds, which is what the 1k one already did: 512 bytes up to 8,388,608, with a type costing 8 bytes up to 131,072. Everything else is the same on every tier - 27 types, the battery, the charge rate and the four card slots - so a bigger tier holds more, not differently. The tiers above 64k are behind the same `HighCapacityStorage` switch as the cells, and any of them earns the Storage Nomad advancement. Each is drawn as the storage cell of its tier with the portable cell's screen over it, which hides the colour square a storage cell shows its tier with, so the tier's colour is a light of its own on the cell's right arm, one pixel up from the green one; the 1k cell gains that light too.

- **Portable fluid cells**, in the same eight tiers, 1k to 16384k. Each is crafted from what the item one of its tier is, with a Fluid Cell Housing added - the same housing that tells a fluid storage cell from an item cell. It holds half of what a fluid storage cell of its tier holds and five types, as a fluid storage cell does, and takes the item portable cell's cards except the fuzzy card, which no fluid cell is offered, so it has three card slots rather than four. The battery, the charge rate and the energy cards are the item portable cell's, and any of them earns the Storage Nomad advancement. Each is drawn as the fluid storage cell of its tier under the same screen and tier light. Upstream AE2 has portable fluid cells up to 256k.

- **An item portable cell can pick things up.** Shift and right-click one to switch auto pickup on, and what the player walks over - and what the blocks they break drop, which then never reach the ground - goes into the cell instead of the inventory. It takes whatever the cell would accept in a drive: a partitioned cell only what it is partitioned to, an inverted one everything else, an unpartitioned one anything, with the fuzzy, equal distribution and overflow destruction cards applying as they would there. That last one means a cell carrying overflow destruction destroys what no longer fits instead of letting it through to the inventory. What does not fit goes to the next such cell and then to the inventory; cells partitioned to the thing are offered it first, and otherwise the hotbar comes before the inventory and the inventory before the offhand. Each item costs the cell 1 AE, as putting it in through the cell's window does, so a flat battery picks nothing up, and a cell whose window is open goes on taking things straight into that window. A tool that breaks a whole area at once finds the player's cells once for the lot rather than once per block. Items someone else dropped, drops a block has only a chance of giving, and anything a fake player breaks are left alone. The state is on the tooltip and is shown above the hotbar when it is switched. The idea comes from the dense portable cells of [NAE2](https://github.com/AE2-UEL/NAE2); unlike those, part of a stack goes in when the whole will not fit, and opening a cell does not switch pickup off.

- **A cell's tooltip is five lines of contents, not sixty-three.** A full cell printed a line per type, which ran off the top and the bottom of the screen and hid the byte and type counts above it. It now names the five there is most of, largest first, and says how many more there are; the window the view key opens is where the whole list lives, and the tooltip says which key that is. The five are no longer behind Shift either - they were only ever hidden because there were sixty-three of them. A partitioned cell shows its contents like any other: it used to print what it was **set to accept** instead, with nothing on screen saying which of the two lists you were reading. What it accepts is a tab in the window now. A creative cell follows the same rule. The `showCellContentsPreview` option is gone with the problem it existed to work around.

- **A storage cell can be looked into.** Press the view key - the same one that opens an encoded pattern, P unless it has been rebound - over any cell to see what is in it: a storage cell, a portable terminal, the matter cannon's ammunition, the colour applicator's paint, a creative cell's list. The window is the ME terminal's own grid, sorting and search field handed a list that came out of a cell rather than off a network, so it scrolls, sorts by amount and searches with the same syntax; a cell with a filter gets a tab that switches between what it holds and what it accepts, saying which list is which and whether the filter includes or excludes and matches precisely or fuzzily. The cards installed in the cell are shown on a plate against the right edge, exactly as many slots as there are cards. It is read-only and reaches no server at all - a cell carries its contents in its own NBT and the client already has the stack - and it opens over whatever screen you were in and puts that one back when it closes, so looking into a cell never costs the terminal you were browsing.

- **The Equal Distribution Card**, ported from modern upstream AE2. Put it in a cell at a Cell Workbench and the cell is cut into equal shares, one per type, so a single item cannot fill it. How many shares there are is the size of the cell's partition when it has one to count - a fuzzy partition stands for more keys than it lists, so it cannot be counted, and the cell's type limit is used instead. Bytes reserved for the types themselves come off the top first, since no type can spend them. It caps what goes in and nothing else: what is already over its share stays, and taking things out is untouched. Cells, portable cells and the Colour Applicator take it, which for the applicator is the first upgrade card it has ever been offered - its two card slots have been unusable since they were added.
- The share is written on the cell's tooltip, in bytes and beside the number it was divided by - "Equal Distribution: 32,256 Bytes per type (2 of 63)" - because every question about that figure is really a question about the divisor. The divisor is the partition, not what is stored: naming one more type in the partition makes every other type's share smaller. The numbers are sharper than they sound. An unpartitioned 1k cell is cut 63 ways, into 67 items each; the same cell partitioned to four types gets 1,984 each. Partition a cell that carries this card, or it will stop accepting long before it is full.
- **The Overflow Destruction Card**, ported from modern upstream AE2 alongside the one above. A cell carrying it never refuses: what does not fit is destroyed instead of staying in the network. Put it with an equal distribution card and the two compose - the overflow of a type whose share is full is destroyed while the other shares go on filling, which is the pairing upstream documents. It takes the same machines as the distribution card: cells, portable cells and the Colour Applicator.
- The card destroys what overflows, never what the cell refuses on principle. A key type the cell does not serve, a key its partition excludes, one its own blacklist names, and a storage cell that still has something in it are all turned away untouched, as they were before. Upstream destroys that last one: a full cell pushed into an unpartitioned carded cell simply vanishes. An unpartitioned cell that can take no further type also refuses anything it was not already storing, which is upstream's own guard against a full cell eating the whole network.
- A cell carrying the card says so on its tooltip, and says it **in red while the cell is not partitioned** - the difference matters more than the marker does. Partitioned, the card destroys the overflow of the types the player named. Unpartitioned, it destroys the overflow of all sixty-three types the cell happened to pick up, which is nobody's intention and is why the upstream guidebook shouts about partitioning.
- **Cells have more card slots**, because two were already too few: an item cell accepts a fuzzy, an inverter and a sticky card and could hold two of the three. There is a slot per card the cell can take now - five on an item cell, four on a fluid cell, which is never offered the fuzzy card, and four on a portable cell. The workbench already drew as many slots as a cell reported, so nothing about the screen changed, and a cell saved before this keeps the cards it had.

### Terminals

- **The crafting terminal has a second arrow, for emptying the grid into your own inventory.** It had one button, which returned what was standing in the grid to network storage; the other half of the gesture - keep these items, I am about to walk off with them - meant taking all nine stacks out by hand. There are two buttons now, side by side to the right of the grid: the left one points up and sends the grid to the network, the right one points down and sends it to your inventory, which is where each of those things is drawn on the screen. Anything your inventory has no room for stays in the grid rather than being dropped or quietly rerouted, so the other button is still there to take the rest. Upstream AE2 has the same pair. Both terminals get it, wired and wireless: they now share one screen class instead of two identical copies, which is why they cannot drift apart again. The two arrows are new drawings - the old button wore a shape it shared with the "clear settings" and "reset name" buttons elsewhere in the mod, and a shared drawing cannot be changed for one of them.

- **A tank takes a tankful, not a bucketful.** Clicking a fluid on a terminal moved exactly one bucket, whatever was in hand, so filling a mod's multi-bucket cell meant clicking it once per bucket and emptying one meant the same again. A click now moves as much as the container itself takes or gives: a bucket still takes a bucketful, because that is all a bucket holds, and a cell that holds sixty-four takes sixty-four. The same limit came out of the other two places the gesture appears - a filled container shift-right-clicked out of your own inventory, and an interface's fluid slot clicked directly - so the three behave alike rather than one of them being the odd one out. The conversion monitor in this fork already worked this way, which is what made the terminal the exception; GTNewHorizons' fork fills by capacity too. Where a whole stack of containers is filled or emptied at once with ctrl, the stack comes out even: rather than fill the last one part-way, the network keeps the remainder, since containers processed in one click are handed back as one stack and a part-filled odd one out cannot be represented in it.

- **The Interface Terminal is now the Pattern Access Terminal**, wired and wireless, which is what upstream calls it. The screen is unchanged; the name is, because what it lists is about to stop being "interfaces" and start being "anything in the network that holds patterns". Nothing placed or held is lost: a part is stored by a number rather than by its name, and that number has not moved. An interface hidden from the terminal stays hidden, and a wireless terminal keeps the mode it paid for, both through a rename the save file is read for. Two things do change under the hood: the recipes name the part as `part.pattern_access_terminal`, so a pack that overrode one has to follow, and the one config switch that used to turn this terminal off is now two - `PatternAccessTerminal` and `InterfaceConfigurationTerminal` - because it had been turning off the Interface Configuration Terminal beside it as well; whichever way the old switch was set, both inherit it. The keyboard shortcut is the one casualty: it is renamed with the terminal, so a key bound to it goes back to its default and has to be set again.

- **Ctrl+middle-click an ingredient in JEI to take it out of your network, Alt+middle-click to order it made** - taken from [RandomComplement](https://github.com/Circulate233/RandomComplement), keys and all. It works over JEI's list and over its bookmarks, from any screen: with an ME terminal open the job goes to that terminal's network, and otherwise to a wireless terminal in your inventory or a bauble slot. Taking gives a full stack, or one with Shift also held, and never more than there is room for - what will not fit is left in the network rather than dropped at your feet. Ordering opens the usual amount screen with the item already filled in, and asks the network whether it can make the thing first, so a click on something no pattern exists for says so in one line instead of walking you through two screens. Fluids can be ordered; they cannot be taken, having nowhere to go. A network with none of the thing says so, and so does an inventory with no room for it - unlike pick block, which stays quiet, this gesture named one thing on purpose and silence would read as a broken key. Both keys are rebindable in the controls screen and both are named in the tooltip of the ingredient they act on - but only when you actually have a network to reach, so the lines are not printed under every item in the list forever. None of it uses JEI's cheat mode, which a server switches off for anyone not in creative. `JeiRetrieve` and `JeiCraftRequest` in the config turn them off. Written up in `docs/NETWORK_SHORTCUTS.md`.

- **The vanilla pick block key takes what your network has**, the way it takes what your inventory has - taken from [RandomComplement](https://github.com/Circulate233/RandomComplement). Middle-click a block you have none of, and a wireless terminal in your inventory or a bauble slot buys it out of the network and puts it in your hand. Nothing changes while the block is somewhere on you: that is still vanilla moving it to hand, and without that rule every click on the stone underfoot would order a stack out of storage. Sneak for one instead of a full stack. It answers for entities as well as blocks, so an item frame or a minecart comes out of storage on the same click. A hand already holding a part of a stack is topped up rather than made to start a second one elsewhere; a hand holding something else takes the first empty slot on the hotbar. The terminal has to be linked, charged and in range, exactly as it does to open, and it says which of those it was not - but never when you carry no terminal at all, and never when the network simply had nothing, since middle-clicking grass is not an error. Each terminal carries its own switch for this, a new button in its left-hand column, so the one on your belt can answer while the spare in a chest does not; `NetworkPickBlock` in the config turns the whole thing off for a pack. Creative is untouched. Written up in `docs/NETWORK_SHORTCUTS.md`.

- **Clicking a search box with something on the cursor searches for it.** Dropping an ingredient from HEI onto the ME terminal's box already did that; a stack held on the cursor had no way in, and the other four boxes had neither. Both ways now go through one list a screen publishes - which box, and what to write in it - so the ME terminal, the cell view, the Crafting Plan's tree, both Recipe boxes of the Pattern Access Terminal and the Interface Configuration Terminal's item box all answer to a drag and to a click alike. The item is only read: it is neither put down nor taken, and the name goes in quoted, as one term, so a space in it stays part of the name. A held bucket searches for the bucket, not for what is in it - the cursor shows a bucket, and that is what HEI hands over for the same drag.

- **T searches for what the cursor is over.** Hover a row in the terminal, a slot in your inventory, an entry in the Crafting Plan or an ingredient in HEI's list or bookmarks, press T, and its name goes into the screen's search box, the same as dragging it there - on every screen that takes a drag. In the Pattern Access Terminal it goes into whichever item box you were last in, Outputs until then. A box the screen focused for you on opening still takes it; once you click into a box or type in it, T is a letter again until the box loses the keyboard. The key is under Applied Energistics 2 in the controls screen.

- **A search box can be told to keep what was typed in it, on every screen that has one.** The ME terminal could already do it, through the Search Box Mode setting - which carried eight values because keeping the text was folded into it, giving every mode a `_KEEP` twin. It is its own button now, and the mode setting is back to the four things it actually describes. The same button appears on the cell view, the Crafting Plan's tree and both of the other terminals, none of which could remember a search at all; the Interface Configuration Terminal, which always did whether you wanted it to or not, now asks. One setting answers for all of them, so it is learnt once. A config file written before this says `AUTOSEARCH_KEEP` and the like; it is rewritten into the mode plus the new setting on load, so nothing is silently turned off. The button wears a search box with a padlock on it - shut and still written in, or open and emptied - drawn into the two cells the four dropped modes freed on the icon sheet; the other two are left blank for whatever comes next.

- The Pattern Access Terminal and the Interface Configuration Terminal read the same search grammar the ME terminal does. Each had grown half of one on its own - a space meant AND, `-` or `!` left something out - and the two halves did not even agree with each other: `iron gold` in the Pattern Access Terminal found a pattern using iron **or** gold, while the same words in the Configuration Terminal had to describe one single item. Both now mean what they mean everywhere else, and everything the terminal understands came with them: `"iron ingot"`, `iron | gold`, `@` the mod, `#` the tooltip, `$` the Ore Dictionary, `&` the registry name, and a `/regex/` term. Exclusion keeps the meaning it had - `-iron` finds patterns with no iron in them, which is a question about a whole pattern and not about one ingredient, so the query is asked of a pattern's ingredients as a set rather than one at a time. A query that only says what to leave out no longer paints every remaining slot green: there is nothing it asked to find. The boxes hold a hundred characters instead of twenty-five, hovering one lists the whole syntax, and the guess-cache both screens kept - which assumed one more letter could only ever narrow the result, and so quietly hid matches from any query containing `-` - is gone. Written up in `docs/SEARCH.md`, which is `docs/TERMINAL_SEARCH.md` renamed now that five fields read it.

- **The search box mode button opens a panel instead of stepping through eight settings.** There are eight of them and they are four modes, each of which can also keep what was typed - so half of them differ from a neighbour only in that, and finding the one wanted meant clicking through the rest. Left click now opens them as a grid to the left of the button, a row to a mode with the plain one on the left and the keeping one beside it, so which column is which is learnt once rather than read off each icon; the mode in use is greyed and dead, since clicking it would change nothing. Right click still steps to the next one, the way every setting button in the mod does. The panel opens the way a wireless terminal's mode switch does, and the two shut each other, since they open over the same strip of screen.

- **The terminal search understands a real query now, and it is HadEnoughItems'.** It used to be one prefix and a list of words: `@` on the front of the whole line searched mod ids instead of names, space-separated words all had to match, `-word` and `!word` left something out, and the line was also compiled as a regular expression which was then run over tooltip lines only - a rule nothing said out loud and which quietly turned a name with a bracket in it into a different search. The grammar is HEI's now, character for character: `iron | gold` matches either side, `"iron ingot"` keeps the space inside one term, a backslash escapes whatever follows it, and `-` and `!` still leave things out. Alongside the name there are four channels - `@` the mod, `#` the tooltip, `$` the Ore Dictionary, and `&` or `*` the registry name - and a term in slashes, `/^dense.*plate$/`, is a regular expression, which is what became of the old accidental one. Matching HEI rather than modern upstream AE2 was deliberate: upstream reads `$` as tooltips and `#` as tags, the exact opposite of the field the player types into every day, and under the search-box setting's HEI modes this terminal hands its string straight to HEI, where one string meaning two things would be worse than any grammar. `@` also answers to the mod's name and not only its id, so `@ae2` finds a mod whose id is `appliedenergistics2`, which is how it behaves in HEI and did not here. Whether a plain word also looks inside tooltips is still the terminal's own setting rather than a symbol; `#` asks for tooltips whatever that setting says. The field holds a hundred characters instead of twenty-five, which a query of this shape needs. Ideas taken from [AE2 Improved Search](https://www.curseforge.com/minecraft/mc-mods/ae2-improved-search); the grammar itself is HEI's own. Written up in `docs/TERMINAL_SEARCH.md`.

- The search is also a great deal cheaper. The filter runs again on every update the network sends, and it used to recompile a regular expression, rebuild a localised name and, with tooltip searching on, build a full item tooltip for **every row of the terminal, every time**. The query is parsed once when it changes; what a key answers - its name, its tooltip, its Ore Dictionary names - is worked out once per key and kept, and so is whether it matched. Names are also read without their formatting codes and folded case-insensitively in a fixed locale, so a coloured name no longer hides from a search and a Turkish client no longer fails to match `I` against `i`.

- **A key type can say which Ore Dictionary names it answers to.** `AEKey.getOreDictNames()` is what the `$` channel asks, and it returns nothing unless a type says otherwise; items answer it out of the Ore Dictionary. Upstream's equivalent channel searches item tags, which do not exist on this version. Asking the key rather than testing for an item at the search site is the point: an addon's own key type joins the channel by answering.

- A view cell can be switched off without taking it out: right click it in the terminal's own row of them, the way a magnet card in a wireless terminal has always worked. A cell that is off filters nothing at all - not the list, and not what a recipe transferred from HEI or pulled through a crafting terminal may take out of storage, since all four of those ask the same one method. It says which it is in its tooltip, along with how to change it, and so does the magnet card: that line was grey among grey ones on both, and is green or red now.

- A small lamp burns in the corner of every slot holding something that can be switched off, so its state is read off the screen rather than out of a tooltip: the five view cell slots in a terminal, and the upgrade slots on all four wireless terminals wherever a magnet card sits in one. Red for off, green for on. It is drawn over the slot and over the item in it, in the top right corner, which is the one corner a stack size never uses, and it is only ever looked at - the item under it is still switched by right clicking it as before.

- Highlighting a block now turns the player to face it. The button beside a row in the Pattern Access Terminal and in the Interface Configuration Terminal, and the machine lookup in the Crafting Tree, all used to draw the red outline and close the screen leaving the player looking wherever they had been - which for an interface behind them meant the answer was on screen and invisible. The view snaps to the block the moment the screen closes; where several were highlighted at once, to the nearest. Turn it off with `turnToHighlightedBlock` in the config's `Client` section.

- **A key type can say how it is drawn.** Anywhere a key stands in for an item - a terminal slot, a filter, a tooltip, the crafting tree, an item frame - it is drawn by wrapping it into an item and letting the ordinary item renderer have it. Which model that renderer got was decided by a hardcoded test for a fluid, in two separate places: one chose the geometry, the other the tint. Everything else fell through to the model of the type's button icon, and an addon key type had no way to draw itself at all. There is now `appeng.api.client.AEKeyRendering`, a registry of one `AEKeyRenderHandler` per `AEKeyType`, which supplies the model and the tint; the handler is given an `AEKeyModelContext` that hands back sprites, item models and ready-baked sprite models, so it never touches the mod's own rendering and inherits its caching for free. The fluid handling is the first entry in that registry rather than a branch in the dispatcher, and both hardcoded tests are gone. A type that registers nothing still draws exactly as before, through its button icon, so nothing has to be registered to work. This is the first client-side API AE2UD declares; modern AE2 has one of the same name, but its shape belongs to a render pipeline that does not exist on 1.12.2, so the contract here is the fork's own.

### Tooltips

- **The search grammar hides behind Shift.** Eleven lines opened under every search box the moment the cursor crossed it, on seven boxes across six screens, and covered whatever was under them - a reference nobody needs after the first read, shown as insistently as a warning. Hovering a box now says two lines: what the box searches, and that Shift shows the syntax; hold Shift and the eleven lines are there. The four boxes on the two interface terminals were also opening with their own name and then the word "Search" under it, because the label and the grammar's title were written by two different places; a box gives its name once now. The explanation moved to sit beside the parser that it describes, so a rule added without its line is harder to miss.

- The view cell and the magnet card explained the same right click in two different ways - one said "right click it in a terminal to switch it off or on", the other "right click with an empty hand while equipped on a terminal to toggle ON or OFF". It is one action and it is one line now, kept beside the state line the two already shared, so they cannot drift apart again.

- **Priority says what it decides.** The number was the whole explanation: a box asking for a figure, on six screens, with nothing anywhere saying what a bigger one does. The tab that opens it now spells out both halves of the rule, and the second half is the one nobody knows - a thing is **stored in the highest priority that will take it** and **taken out of the lowest priority that has it**, so a high-priority drive fills first and empties last. Within one priority level, storage already holding the thing is filled before storage that is not. Craft priority is a different number that reads the same way and was equally silent; its button says what it settles now, in three short lines rather than one long one: that a higher number takes the next free machine, and - as the port notes already say - that it never makes a job faster and never picks where a job lands.

- **The terminal's search field says what it understands, and goes red when nothing answers.** Hovering it lists the whole grammar, one line to a rule, with an example on each: several words that all have to match, `iron | gold` for either side, `"iron ingot"` for a term with a space in it, `-stone` or `!stone` to leave something out, then `@ae2` for the mod, `#fortune` for the tooltip, `$ingotIron` for the Ore Dictionary, `&minecraft:stone` for the registry name and `/^dense.*/` for a regular expression. It is drawn by hand rather than through the usual tooltip interface, because a class that is both a text field and a tooltip source crashes outside the development environment. Separately, the text turns red while the query matches nothing at all - the way HEI marks its own field - which is the difference between having typed it wrong and the network really having none of it. A pinned row counts as an answer, since it stays on screen whatever the search says.

- **Slots say what a click on them would do.** A slot shows what it holds and nothing about what can be done to it, and this mod's slots understand a good deal more than picking a thing up. Hovering one now names the clicks that are not obvious: the button muted, the action plain, and the thing it acts on in its own colour - an item in the colour of its rarity, anything else in the colour its key type asks for. A terminal row with a bucket or a tank on the cursor reads "Left-Click: Extract Water" and "Right-Click: Deposit Lava", and an empty container counts as much as a full one - what is asked is whether the thing on the cursor could take what the row holds, so a full bucket over the fluid it already holds is offered nothing. An empty square of the grid is not blank either: there the left click stores the container itself and the right click still pours out what is in it, which is the same ambiguity read the other way round. Holding more than one adds the control lines, which fill or empty the whole stack at once and were invisible before. A filter slot reads which of the two clicks sets the filter to the container and which sets it to the contents, the one pair nothing else could tell apart, and says when it takes a typed amount, since a middle click is not a thing anyone tries. And a filled container lying in the player's own inventory says that shift-right-click pours it into the network and that holding control pours the whole stack, which was the least discoverable action in the mod. Lines appear only where the cursor's present state actually offers the action, so an ordinary item over an ordinary slot gains nothing. The wording is upstream AE2's, key names and all, so a translation of theirs fits ours.

- **A ghost dragged out of HEI says which button does what.** The lines that tell a filter slot's two clicks apart are built from what the cursor is carrying, and a drag out of a recipe viewer carries nothing at all - so the one drop where the two buttons differ, a bucket over a row that can hold a fluid, explained itself to nobody. While HEI drags an ingredient, a filter slot under it now says that the left button sets it to what the container holds and the right to the container itself. Only for a container whose contents that slot would take: everything else lands the same whichever button ends the drag, and a hint for a difference that is not there is worse than none. The hint appears on the end of the hovered item's tooltip, or on its own over an empty slot, since the hand is empty either way.

- **An empty slot says what belongs in it.** A slot that only takes one kind of thing looks like every other slot while it stands empty, and the faint icon behind it was the only clue - which asks the player to already know what a Quantum Entangled Singularity looks like at sixteen pixels. All twenty-five kinds of restricted slot name themselves now, so the range booster slot in a Wireless Access Point, the biometric card slot in a Security Station, the fuel slot in a Vibration Chamber and the fifty-odd others say what they want. The line is carried by the kind of slot rather than written at each of the places one is built, so a slot added later explains itself without anyone remembering to say so. A slot with something of its own to say says that instead - the Inscriber's four, which name the side automation may reach them from and whose contents HEI already spells out.

- The sort direction button said the same thing whichever way the list was sorted: "Toggle sorting direction", in both states, on every terminal and on the crafting CPU list. It reads "Smallest first" or "Largest first" now, which is what upstream AE2 puts there and what a setting button is for - saying which state it is in, not what pressing it does.

### Upgrade cards

- **Every upgrade card is redrawn**, the two blank ones included. Sixteen cards had grown up over as many
  releases, some inherited and some added here, and they no longer looked like one set.

### Wireless terminals

- A wireless terminal has three upgrade slots instead of one, and takes two **Energy Cards** beside its magnet card. Each is worth another terminal's charge, so two of them carry three times what the terminal carried empty - a card is one dense energy cell either way, and a terminal starts out with far more than a portable cell does, which is why the same card is worth eight of a cell's. The plate holding the slots is drawn as tall as the terminal has slots, out of the one-slot texture it always used, on all four screens the terminal opens. Right-clicking to switch the magnet card on and off now answers by what is in the slot clicked rather than by which slot was built last, so it keeps working with cards beside it and does nothing to the cards that have no such switch.

- **The Interface Configuration Terminal can be wireless now**, which it never could before - it is the fifth mode, built the same way as the rest: Wireless Receiver, the panel, a Dense Energy Cell, or crafted into a terminal you already have. Its shortcut arrives unbound, since it has no key to inherit.
- **The terminal switches mode from inside its own screen.** A button at the foot of the column down the left of every wireless terminal carries the mode it is in. Left-clicking it steps to the next mode and right-clicking to the one before, wrapping round and skipping the modes you have not unlocked, so the common case is one click and the terminal never closes. Shift-clicking opens the rest of them out to the left instead, to be picked by eye; while that is open the button only shuts it again, so changing your mind cannot change the mode. Modes that have not been unlocked are in there too, greyed, with a tooltip naming what to craft in to get them - a terminal with one mode would otherwise show a single button and nothing on the screen would say that modes exist at all, which is also why an ordinary click on such a terminal opens the list rather than doing nothing. The list is reported to HEI while it is open and the one button while it is shut, so the item list never covers a mode you are reaching for.
- **There is one wireless terminal now, and it switches between modes.** The wireless crafting, pattern and interface terminals are gone as separate items; the terminal you carry holds the modes you have unlocked and opens whichever one it is set to. The idea is taken from [AE2UEL Wireless Universal Terminal](https://github.com/Circulate233/AE2UELWirelessUniversalTerminal) - the principle only, none of its code.
- Which mode you get is decided by the terminal part you build it with, and the four recipes are otherwise unchanged: Wireless Receiver, a terminal part, a Dense Energy Cell. Build it with an ME Pattern Terminal and it comes out knowing patterns. **Adding a mode later costs only that mode's terminal part** - put the terminal and the part in a crafting grid together. The Receiver and the Dense Energy Cell paid for the aerial and the battery, and a second mode is not a second device. The terminal that comes out is the one that went in: same charge, same link to the network, same upgrade cards, and everything each of its modes had stored on it.
- **A mode comes back out of the terminal the way it went in.** Put the terminal alone in a crafting grid and the terminal part of the mode it is showing comes out, while the terminal stays in the grid without that mode - same charge, same link, same cards, every other mode untouched. To take out a different mode, switch to it first. The last mode never comes out: a terminal with nothing written on it reads as a plain storage terminal, so taking its only mode would hand over a part and leave that mode behind for nothing. What the mode kept on the terminal - the crafting grid, or the blank and encoded patterns - goes to the player's inventory, and to their feet when that is full. Crafted by a machine, there is nobody to give it to, so it stays on the terminal and is there again when the mode is put back. The terminal's tooltip says which mode a craft would take out, and HEI shows one entry per mode.
- **Wireless terminals already in a world are not lost.** The three old items are still registered, so no save complains and nothing turns to air; they are simply unreachable - no recipe, no creative tab, no HEI entry - and each becomes the one terminal, with its own mode unlocked, the moment a player carries it. Its charge, its link to the network, its upgrade cards and its crafting grid all come across. A plain wireless terminal stays exactly what it was, with the storage mode alone: nobody is given modes they did not build.
- **The keyboard shortcuts are unchanged.** Shift+T, Shift+E, Shift+R and Shift+I still open the storage, crafting, pattern and interface terminals - they find the one terminal now and open it in that mode, and say so if it does not have that mode yet. There is one shortcut per mode, built from the registry, so a mode added by an addon gets one too; those arrive unbound.
- A shortcut looks at every wireless terminal the player is carrying, not just the first one it finds. It used to stop at the first and give up there, so a second terminal that had the mode - or that was the only one still charged - was never reached. When none of them can be opened, the complaint comes from the one that came closest: being out of power is worth saying, and a spare in a backpack that was never linked is not.
- The terminal is named for the mode it is showing - *Wireless Terminal - Patterns* - and its tooltip lists every mode it owns. A mode belonging to an addon that has been taken out is still listed, by name, and comes back working when the addon does: modes are recorded by name, never by number, so nothing shifts underneath them.
- Each mode keeps its own contents. The crafting mode's grid holds real items and the pattern mode's holds ghosts, and on one item they would otherwise be the same nine slots - which would have meant real items becoming a pattern's ingredients and vanishing when it was encoded. Upgrade cards stay shared, since a card is in the device rather than in a mode; the magnet card now works in every mode, where the interface terminal used to refuse it.
- The config switches that used to remove a wireless terminal remove its mode instead. With `WirelessCraftingTerminal` off there is no crafting mode: not in the fan, not in a recipe, and its shortcut reaches nothing - the same absence the missing item used to be. A mode also needs the terminal panel it is the wireless form of, so turning off the panel takes the mode with it.
- **New API: addons can register modes of their own** through `AEApi.instance().registries().wirelessTerminalModes()`, giving a name, an icon, the screen to open and what unlocks it. AE2's own modes go in by exactly the same call. Register during pre-initialisation: the unlocking recipe and the key binding are both built from the registry afterwards, and neither event comes round twice.
- **Breaking:** `IItems.wirelessCraftingTerminal()`, `wirelessPatternTerminal()` and `wirelessInterfaceTerminal()` are gone from the API, along with the internal `Terminal` enum. The items behind them still exist, but nothing outside the mod has business asking for them any more.

### World generation

- **Meteorites are placed from the world seed alone.** Where the next one went used to be decided by measuring the distance to the meteorites already in the ground, which meant the answer depended on the order the world happened to be walked in - two players exploring the same seed from different directions got different worlds, and a pregenerated world differed from one built by walking. The world is cut into square cells of `minMeteoriteDistance` blocks instead, and each cell holds one meteorite at a position drawn from that cell's own seed, so a chunk can answer whether it holds one without knowing anything about its neighbours. Nothing else about a meteorite is left to chance either: its size, the shape of its crater, the scatter around it and what is in its chest all come from one seed of its own rather than from the clock. The idea and the grid are from [GTNewHorizons' AE2 fork](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial/pull/200); the port to this version follows [kurrycat2004's fork](https://github.com/kurrycat2004/Applied-Energistics-2).
- **A meteorite is a structure now, so it is never left cut in half.** It used to be stamped into the chunk it landed in and then replayed into the neighbouring chunks - but only into those that happened to be loaded at that moment, so a meteorite next to unexplored ground was sliced off at the chunk border and stayed that way. It is registered with the game's own structure system now, which remembers what is where and builds each piece as its chunk comes into being, however long that takes. The files AE2 kept its own record in are gone with it: an existing world's are read once, the first time it is loaded, so meteorites left half built years ago finish themselves off if anyone walks there. Two things do not survive that conversion, both for the same reason - a half-built meteorite is finished without waking the blocks around it, and a fluid placed that way will not flow: a crater that was full of lava comes back empty, and one that was going to fill with water does not.
- **How deep a meteorite sits is worked out from the terrain rather than from a fixed height.** It used to start looking at y=180 and walk down fifteen blocks at a time until it found ground it liked, which is why so many of them ended up buried in hillsides. The ground around the landing site is measured and the meteorite is set into the middle of it - by the median rather than the average, so one cliff or one pillar nearby does not drag the whole thing up with it, and leaning the way the ground leans where it is broken. Doing that without loading a chunk needs the terrain to be worked out from the seed, so for the overworld and anything generated like it AE2 now runs the same noise the generator would have run; the log says which dimensions it can do that for. A dimension it cannot falls back to measuring whatever chunks are loaded, and meteorites there are not reproducible - the log says so once, rather than leaving it to be discovered. `meteoriteMaximumSpawnHeight` still holds as a ceiling on the result.
- **Craters vary with the biome.** Half of them are still a plain hole in the ground; the rest may be full of lava, of lava that cooled to obsidian where it lay, of water, of snow or of ice, chosen by how warm and how wet the biome is - no lava crater in a taiga, no snow one in a desert. A crater cut into ground near water fills with it and is walled in so it does not drain down the hillside, and one in an ocean is not dug at all. The scatter thrown out around a crater is chosen by biome too, where it used to be chosen by whichever block the meteorite happened to be sitting on: a meteorite in a plain that landed on a stray patch of sand no longer throws sand about, and a buried one in a desert now does. That is not only tidier - reading the block under it needs the chunk, and needing the chunk is what made the old generator depend on the order the world was walked in.
- **Clusters of meteorites are back.** A meteorite may have one, two or three more beside it, within thirty blocks, which is what `meteoriteClusterChance` has always meant - the odds and the distance are the ones that were there before. What has changed is how: a cluster used to be a candidate that was let through the minimum distance because it happened to land near a meteorite already in the ground, which is exactly the kind of question that made the old generator depend on the order the world was walked in. The companions are decided with the first one, from the same square's seed, and are parts of the same structure, so the game builds them together. Every one of them has its own seed, so a companion is as varied as a meteorite that landed alone, and every one has its own chest. Both forks this was taken from dropped clusters outright when they made placement deterministic; there is no reason they cannot be both.
- **What a meteorite holds is a loot table now**, `appliedenergistics2:meteor_loot`, so a pack can retune it without touching code - the presses, the sky stone and the nuggets were all written into the generator before. Two conditions and two functions came with it, because the vanilla format cannot say what this table needs to say: `check_tally` lets an entry be rolled at most so many times per chest, which is how a pool of four presses rolled four times avoids handing out the same one four times; `feature_enabled` drops a pool whose feature is switched off; `to_random_ore` picks from the ore dictionary, which is the only way to name loot that depends on which mods are installed. They are documented in [docs/LOOT_TABLES.md](docs/LOOT_TABLES.md). Two things changed in passing: a chest can now hold all four presses rather than three at most, and the counter that used to walk the presses in order across a whole world is gone - it was the last thing about a meteorite that depended on how many had been generated before it, which is the opposite of what the rest of this work is for. Taken from [kurrycat2004's fork](https://github.com/kurrycat2004/Applied-Energistics-2).
- **The certus in mineshaft chests is a loot table now, and a good deal less of it.** The two pools were built in code, which meant no resource pack could touch them: a pack that wanted fewer of them had to switch the whole thing off or reach for another mod. They are `appliedenergistics2:inject/mineshaft`, referenced by a single pool added to the vanilla table, so everything that decides what comes out is in the JSON. The numbers changed with the move, because the old ones had never been balanced - the code still carried the note saying so, from 2016. Every abandoned mineshaft chest in the world used to hold one to four certus crystals **and** one to four certus dust, without fail, which is roughly as much as the whole vanilla materials pool gives and made certus a certainty rather than a find. Now half of those chests hold one lot of either: one to four crystals, or one to three dust at a bit under half the weight. Certus grows in stone and never was the bottleneck; this is meant to read as a hint that the mod is installed. Note that a chest rolls its contents the first time it is opened, so this reaches worlds that already exist. Documented in [docs/LOOT_TABLES.md](docs/LOOT_TABLES.md).
- **`/ae2 meteorites` lists where the meteorites around you are**, worked out from the world seed without generating anything or loading a chunk - so it names meteorites that have not been built yet, and can be run the moment a world is made. It takes a range in blocks and defaults to two thousand. This is the only way to actually see that placement depends on the seed and nothing else: run it on two worlds made from the same seed and the lists match, however differently the two were explored. `/ae2 compass` is beside it for the other half of the question.
- **The debug Meteorite Placer chooses its crater.** Sneak and right-click the air to walk through the kinds - none, plain, lava, obsidian, water, snow, ice - and the next one placed is of that kind, which is the only practical way to look at all seven without flying across a world hoping. It also says what it placed and how far the crater reaches. It carves the full height of the world rather than a slice around the click, because a crater is a bowl and everything above its wall has to go, or the meteorite ends up under a ceiling of untouched ground.
- Trees and grass that decoration grew over a crater after it was dug are cleared away, and what a crater breaks no longer drops on the floor. A new `meteoriteGeneratorPriority` decides where AE2 sits among the other world generators in a pack, which matters now that a crater can cut through something another mod has just built. The two debug tools that had no name - the Meteorite Placer and the Eraser - have one, since an item with none reads as its registry id and cannot be searched for.

- **The meteorite compass stopped reading the world to answer.** Every generated chunk was handed to a compass service that walked its whole column - sixteen by sixteen by two hundred and fifty-six block states, in eight jobs on a background thread - looking for a naturally placed Sky Stone Chest, whether or not a meteorite had been anywhere near. On a pregenerating server that was the single most expensive thing this mod did: a profile of one taken while the world was being built spent 8.3% of the entire server thread in that scan alone, which was seven eighths of everything Applied Energistics cost there. Nothing scans a chunk of its own accord now. What the compass can point at is written down when a meteorite is placed and when a natural chest is broken, and the two answers a compass needs - which chunks hold a target, and where the chest is inside one - are read back from that. This is how upstream AE2 has done it for years; the port to this version follows [kurrycat2004's fork](https://github.com/kurrycat2004/Applied-Energistics-2).
- **The record moved into the save itself.** It used to live in memory-mapped files under `AE2/compass` that the mod opened, wrote and closed on its own, which a backup or a world copy had no reason to know about. It is a bitmap per region in the world's own saved data now, written and restored with everything else. A world made before this is converted once, the first time it is loaded, and how far that has got is remembered per save so it is never read twice - without it a world would lose every meteorite it had already found, since nothing rescans a chunk to find them again. Chests placed before the mod marked which ones were natural still count during that conversion.
- **`/ae2 compass` says what the compass believes and what is actually there.** It asks the saved data whether it thinks this chunk holds a target and the chunk whether one is really in it, and prints both: either alone cannot tell a compass that has lost its bearings from a chunk that simply never had a meteorite in it.
- **A compass stops pointing at a chest the moment it is broken.** A client keeps the answer it was given for half a minute rather than asking every frame, so a needle went on pointing at a chest that was no longer there until that lapsed - which reads as a broken compass, not a stale one. The server now throws away every answer it has cached and tells the clients in that world to do the same, whenever a chunk gains or loses a target. Every answer is thrown away rather than only the one from the chunk that changed, because an answer names the nearest target and so may well have named this one from a chunk away. Spatial transfer does the same, since a cell can carry a meteorite's chest off with it.

### Patterns

- **The list of places to send a pattern puts the ones that can take it first.** A full interface used to sit among the ones that could take the pattern, looking like an answer and refusing the click; now the list reads as a slope - takes it now, would take it if you freed a slot, will never take it - with names in order inside each group. A full one sorts above an unsuitable one on purpose: freeing a slot is something you can go and do, and for a crafting pattern the unsuitable ones are most of a large network, so a full bank of assemblers would otherwise be buried under all of them.

- **The pattern terminal's send button takes the last pattern back.** Sending a pattern away is one click, and until now realising it went to the wrong interface meant walking there. With nothing in the encoded slot, the same button turns into a downward arrow and returns the last pattern you sent - out of wherever it went and back into the slot it left. It offers this until you use it, send another pattern, or log out, and it checks at the moment you press it: the pattern comes back only if that machine is still on this terminal's network and still holds it, and says which of those failed otherwise. Taken from the same pair of addons the sending itself came from, AE2 Auto Pattern Upload and Pattern Uploader, which put it on a modifier key; here the button has nothing else to mean while the slot is empty, so it needs none.

- **A button beside the encoded pattern slot sends that pattern into the network**, so a pattern no longer has to be carried to the machine it was written for. Taken from [AE2 Auto Pattern Upload](https://github.com/GaLicn/AE2-Auto-Pattern-Upload) - the idea and the shape of it, none of its code. A crafting pattern goes on its own, because there is only one answer worth asking about: an interface standing next to a molecular assembler, or next to anything else that takes plans. Of those it picks the one with the most room, and of those the nearest, so patterns spread over the groups of assemblers instead of filling the first one found. A processing pattern opens a list instead - any interface will run one, and only the player knows which machine it was written for - showing every pattern holder in the network with what it stands beside, what it is called and how many slots it has left - and where an interface works on every side, it is named after the machine that would run this pattern rather than after whichever neighbour comes first, looking through a P2P interface tunnel the way the interface terminal already does. The ones that would actually run this pattern come first and are drawn plainly; the rest are dimmed and cannot be chosen, with a tooltip saying whether the trouble is that nothing beside it would run this pattern or simply that it is full. Shift-clicking the button opens that list for a crafting pattern too. The same pattern twice in one container is refused, since the second copy only eats a slot; the same pattern in a second container is not, because that is how crafting is run on two sets of machines. A successful send empties the slot and clicks, with no chat line - encoding a dozen patterns would fill the log - while every refusal says why. Turn it off with `PatternUpload` under `Features.CraftingFeatures`.

- **The blank pattern slot draws on the network.** Encoding with nothing in that slot now takes one blank pattern out of storage rather than refusing, so a terminal never has to be topped up by hand. The slot counts what there is to encode with rather than what it is holding: with blanks in it, the figure on it is those and the network's added together, and its tooltip states each. While it stands empty it shows the network's own - the blank pattern, its count, and the craftable "+" where the network has none but can make them - and a click on it then reads exactly as a click on a row of the terminal above: left for a stack, right for half, shift for a stack straight into the inventory, shift-right for a single one, shift and the wheel for one at a time, and middle to order a craft of blank patterns. All of that only while the cursor is empty; with blanks in hand the slot takes them as it always has. HEI reads recipes off the slot as it would off any other. Taken from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).
- Shift-clicking blank patterns out of the player's own inventory still fills that slot before the network, and now does so on the wireless pattern terminal too. The slot used to be reached through the panel on a cable, which a terminal carried in a bag does not have, and the guard that kept that from crashing also kept the wireless terminal from ever filling its slot: its blanks went straight to storage while the wall-mounted terminal held on to them. The slot is asked for directly now, so both behave the same and nothing has a panel to ask for.
- Undoing an encoded pattern by dropping it on the blank slot is no longer capped at what one slot holds. The blanks that do not fit go into the network, which is where the slot draws them from anyway, so a whole stack of patterns can be given back in a single click.

- A recipe transferred from HEI into a processing pattern now fills the grid from the first slot onwards instead of copying the gaps out of the recipe screen. A machine category that draws its inputs spread across a wider layout was leaving the ingredients scattered through the pattern with empty slots between them. A crafting recipe still keeps its shape, because there the position is the recipe.

- Pressing **P** over an encoded pattern anywhere - the player's own inventory, a chest, an ME terminal row, another mod's screen - opens a read-only view of what it makes and what it takes, so a pattern no longer has to be carried to the pattern terminal just to be read. The key is rebindable from Options - Controls, and the pattern's tooltip names it. Adapted from [ExtendedAE](https://github.com/GlodBlock/ExtendedAE).
- Ingredients sit to the left of an arrow and results to its right, the way a recipe reads everywhere else, with the shorter side centred against the taller one. The arrow is the pattern terminal's own.
- The view sizes itself to the pattern rather than paging, so nothing scrolls at any size. A crafting pattern keeps its grid shape, taken from how many slots the pattern actually has rather than assumed to be three by three, so a pattern encoded on a larger bench by an addon lays out correctly. A processing pattern has no shape to keep, so its ingredients are packed into the fewest rows that hold them and then into the width that leaves the fewest gaps - ten ingredients read as five and five rather than as eight and a stub.
- A crafting pattern's view shows whether it substitutes ingredients and whether it takes fluids out of the containers holding them, as the same two icons the pattern terminal toggles those settings with - lit or unlit, so both states are visible rather than only the one that is on. Hovering either gives the setting's own description, and hovering the fluid one tints the ingredients the network fills in for, in the same green the pattern terminal marks them with while a pattern is being written. A processing pattern does neither, so it shows nothing. Adapted from [ExtendedAE](https://github.com/GlodBlock/ExtendedAE).
- Ingredients sit in real slots, so HEI looks recipes up from them with its own keys, and a fluid reads as the fluid rather than as the placeholder holding it. Clicking one asks HEI directly, the way a click in its own item list does - left for what makes it, right for what it is used for - since a click in a read-only view has nothing else to do. Closing HEI comes back to the pattern, and closing the pattern comes back to where it was opened from.
- Nothing is asked of the server: the recipe is decoded from the pattern the cursor is already on. The screen opens over whichever one was already there and puts it back when it closes, so looking into a pattern does not cost the terminal being browsed.

### Build

- The workflows were updated and taught to cache Gradle. Every action they used had fallen behind far enough that GitHub was forcing them onto a newer Node than they were built for: `checkout` and `upload-artifact` are on v7, `setup-java` on v6, and the release step on v3. `gradle/gradle-build-action` has been superseded by `gradle/actions/setup-gradle`, which no longer takes the Gradle command as an input, so each workflow now runs `./gradlew` itself. The ordinary build had no caching at all and downloaded the Gradle distribution on every run - which is how it came to fail with a reset connection before compiling a line - so it caches the wrapper along with the dependencies. The cache-warming workflow was triggering on pushes to `master`, a branch this repository does not have, so it had never once run.
- Gradle itself now runs on Java 21. RetroFuturaGradle deprecated running it on anything older and its next major version drops that support outright, so the three workflows moved off Java 17 - the build workflow to Temurin as well, since the `adopt` distribution it asked for has no build past Java 16. Building locally needs a JDK 21 for the Gradle process too. Nothing about the mod changed: it is still compiled through a Java 17 toolchain with Jabel and still ships Java 8 bytecode.
- The development client carries the Flare profiler and Chunk Pregenerator, with the two libraries they need to start, so a profile of a world being generated can be taken without building a jar and assembling a pack around it. All four are declared as non-publishable, so they stay out of what the released jar says it depends on.
- An addon can build against AE2UD without a release and without building AE2UD first. [JitPack](https://jitpack.io) builds whichever pushed commit or tag is asked for, as `com.github.romanfedyniak:AE2UD:<commit or tag>`, and `jitpack.yml` tells it to run Gradle on Java 21 and to publish under those coordinates.
- What AE2UD publishes no longer says it needs GregTech CE Unofficial, IndustrialCraft 2, Forestry, CodeChicken Lib, Baubles, The One Probe and HEI to run. It works with each of them and needs none; only MixinBooter is listed now, so an addon built against AE2UD does not pull all seven into its own development client. AE2UD's own development client still carries them.

### Translations

- Added a Ukrainian translation.
- Removed the Russian translation.
- The 128³ spatial storage cell's name had two spaces before "Spatial Storage Cell".

## 1.5.0 - 2026-08-23

### Pattern terminal

- The ME Pattern Terminal now encodes processing patterns on a four-by-four grid holding 32 inputs and 8 outputs, with a button that turns the grid round into 8 inputs and 32 outputs and a scrollbar that pages through it. Crafting patterns keep their three-by-three matrix. Adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).
- The ME Extended Processing Pattern Terminal has been removed; the pattern terminal covers everything it did. **Terminals already placed in a world disappear when it is loaded, along with any patterns left in their slots, and copies sitting in inventories become an unnamed item.** Patterns those terminals encoded are unaffected and keep working.
- The wireless pattern terminal gained the same grid, orientation and paging.
- Removed the `IParts.expandedProcessingPatternTerminal()` API definition along with the part.
- The pattern terminal's own grid switches over when the crafting/processing tab is switched, carrying one of each item across; a fluid in the processing grid cannot survive in a crafting recipe and is cleared, as it is in GTNewHorizons' build.
- Recipes transferred from HEI turn the grid round on their own when a recipe has more outputs than the current orientation can show.
- Filling the grid - transferring a recipe from HEI, or putting an encoded pattern into the terminal - sends it back to its first page, so the result is visible instead of looking like nothing happened.

### Fixes

- An internal inventory that grew between versions loaded back at its old size, because the size stored in the save overrode the one it was built with. Any container addressing the new slots then threw on open. The constructed size now wins and surplus saved slots are dropped.
- Dragging a filled container out of HEI onto a processing pattern's grid left the container in the slot instead of the fluid inside it, while clicking the same bucket by hand set the fluid. The drag follows the same rule as the click now - left button takes what the container holds, right button takes the container itself - which is what filter slots and the interface configuration terminal already did. A fluid dragged onto the crafting matrix is refused instead, since a crafting recipe cannot hold one.
- HEI drew its item list straight over the buttons beside the Crafting CPU and Crafting Status screens. Those screens told HEI about the terminal-style button alone, so every button added beneath it since - **Hide stored items**, and now the CPU's selection mode - was left uncovered. Every button in the column is reported now.
- Holding shift over an encoded pattern showed an empty slot instead of what the pattern makes, for anything drawn by a renderer of its own rather than out of quads - a vanilla shield or chest, a GregTech machine, an IndustrialCraft cable. The preview handed the renderer the output's model while leaving the pattern in the stack, so those renderers looked their contents up in a pattern and drew nothing. The stack is swapped now, not the model, so every item previews as itself.
- The preview also works in a plain inventory rather than only in AE's own screens, and labels the slot with the amount the pattern makes, in the same digits and the same corner the ME Interface uses. The pattern's own stack count gives way to it while shift is held. It applies to a pattern in hand, on the ground and in an item frame too, as it always did.
- The confirm button in the renaming screen the Certus Quartz Cutting Knife opens - the one that renames an ME Interface or any other named block or part - was drawn without its bottom border and looked cut off. A vanilla button takes its whole height from the top of a frame drawn at 20 pixels, so anything shorter loses the bottom edge; this one is 12. It is drawn in four pieces now, each border taken from the edge it belongs to, so the frame closes at the size the window has room for.

### Autocrafting

- The Crafting Status screen has a **Hide stored items** toggle in its bottom-right corner: it drops the rows that are only waiting in the CPU, leaving what is still being worked on. Adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).
- Added a **Crafting Tree** view of a crafting plan, reached by the button in the top-right corner of the Crafting Plan screen and back again. It shows what the plan needs and, under each thing, how it is obtained - taken from storage, crafted from a pattern, requested from a level emitter, or missing - and what that in turn costs. Adapted from [NovaEngineering's AE2CraftingTree](https://github.com/NovaEngineering-Source/AE2CT-Legacy) and [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).
- The tree is dragged and zoomed with the mouse, branches fold away by the arrow under a node, and the search field jumps between matches with Enter and Shift+Enter. The same CPU table and Start button as the plan screen are there, so a job can be sent off without switching back.
- **Missing only** hides every branch that the network can supply, leaving what it cannot. It turns itself on when a plan came up short, which is when the tree is usually opened.
- **Save as image** writes the whole tree - not just the part on screen - to a PNG in the `screenshots` folder, and prints a link in chat that opens the file. The Crafting Plan screen has the same button, saving its list the same way, however many rows it runs to. Adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).
- **Shift+click a craft node** in the tree to highlight every machine of that kind in the world and close the screen, the way the interface terminal points at an interface. The positions are asked for on the click rather than carried in the tree, which would cost far more than the rare click that wants them.
- A craft node in the tree shows **the machine the pattern would be pushed to** rather than a generic mark, and names it in the tooltip. The ME Interface Terminal and ME Interface Configuration Terminal draw the same machine beside each interface's name.
- Added `ICraftingMedium.getMachineIdentity()` and `getMachineLocation()`, and `ICraftingGrid.getMediums(pattern)`, so an addon's own crafting machine can say what it looks like and where it is. Both medium methods have defaults, so existing addons keep compiling.
- Amounts in the tree are what the job will really do: a pattern that was considered and dropped is left out, an ingredient that was substituted is shown as the item actually taken, and each branch's amount is its per-craft cost times the number of crafts.
- HEI's recipe keybinds, bookmarks and tooltips work over the tree's nodes, over the Crafting Plan and Crafting Status lists, and over the amount screen's slot, through one shared way of asking a screen what the cursor is over.
- The Crafting Plan screen picks its crafting CPU from the same table the Crafting Status screen uses, replacing the "Crafting CPU:" button that could only be cycled one CPU at a time. Its first row, **Automatic**, is the old default: the network chooses a CPU when the job is submitted. The window is shorter by the height that button occupied. Adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).
- Both screens now share one table, so a CPU is named by a serial rather than by its position in the list. Previously a CPU appearing or disappearing while the list was open shifted every entry below it, and the selection silently moved to a different CPU.
- A crafting CPU can be **kept for players or for automation**, through a button on its own screen - right-click any block of the CPU to open it. A CPU set to *Only for requests by players* is passed over when a level emitter, an interface or an export bus asks for a craft; one set to *Only for requests by automation* is left out of the CPU table on the Crafting Plan screen and refuses a job sent to it by a player anyway. Set it on CPUs you keep for pre-crafting and a player's request will never queue behind them. Adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial), under the name modern Applied Energistics 2 gives it.
- A CPU kept for players or for automation is marked in the corner of its row in the Crafting Status screen's CPU table, and the tooltip says which it is. A CPU open to everything is the usual case and is left unmarked.
- The mode is remembered by every block of the CPU rather than by the CPU as a whole, so adding an accelerator - which takes the multiblock apart and forms it again - does not quietly reset it. Blocks that have never been given a mode do not count, so extending a CPU with fresh blocks keeps its mode; merging two CPUs that disagree leaves the result open to everything, and taking them apart again gives each its own mode back.
- Added `ICraftingCPU.getSelectionMode()` and `appeng.api.config.CpuSelectionMode`, matching modern AE2. **This is a breaking API change:** anything implementing `ICraftingCPU` has to answer it.
- **A job that cannot start now says why.** The Crafting Plan and Crafting Tree screens put a panel over their contents naming the reason - an incomplete plan, no CPUs at all, the chosen CPU being busy, offline or too small, an ingredient that has gone from the network since the plan was worked out, or no CPU being suitable, which is counted out as "2 busy, 1 too small, 1 kept for other requests". Until now a Start that failed silently threw the plan away and worked out a new one, which looked like nothing happening at all. Adapted from modern Applied Energistics 2.
- The panel's **Retry** submits the very same plan again, **Replan** works out a fresh one - the old silent behaviour, now a choice - and **Cancel** puts the plan back on screen.
- Added `appeng.api.networking.crafting.ICraftingSubmitResult`, `CraftingSubmitErrorCode` and `UnsuitableCpus`, and `ICraftingGrid.submitJob` returns the result rather than a link. **This is a breaking API change:** a caller that wants the link now asks the result for it.
- A crafting CPU that is idle now shows **how many accelerators it has** in its row of the CPU table, beside the bytes it holds, so a CPU can be picked by speed as well as by size without waiting for the tooltip. A CPU with none is left unmarked. Adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).

### P2P tunnels

- Added the **ME Interface P2P Tunnel**, which lends an ME Interface's faces to somewhere else: the input stands in front of an interface and every output stands in for it beside a machine of its own, so one interface can drive as many machines as there are outputs. Adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial) and [NAE2](https://github.com/AE2-UEL/NAE2).
- The interface sees the tunnel as an ordinary crafting machine standing on that face, so nothing about how it looks for a machine changes. The tunnel hands each pattern to the next output in turn, and every output keeps its own queue of what its machine has not taken yet - a machine that has backed up does not stop the interface feeding the others. Blocking mode is judged per output for the same reason.
- Each output also offers its neighbour the interface's stocked items and fluids, which is how a machine there both draws what the interface stocks and hands its results back. Network access is deliberately not offered: a storage bus on an output would otherwise see the whole network without paying for a channel, which is what the ME P2P Tunnel is for.
- An output may face another tunnel's input, so tunnels chain, stock and results included; a pair pointed at each other is caught rather than recursing forever.
- A terminal lists the interface under the machine its outputs stand beside, naming that machine when every output has the same kind and the tunnel itself when they differ.
- **An ME Interface now attunes a P2P tunnel to this type rather than to the item tunnel.** A hopper, a chest, a storage/import/export bus and the other item-related triggers still give the item tunnel.
- Added `ICraftingMachine.of(tile, side)`, which finds a crafting machine on a neighbour whether it is the block itself or a part on that side of a cable bus. Patterns were offered to block entities only, so a part could never be a crafting machine.

### Storage cells

- **The Creative ME Storage Cell and the Creative ME Fluid Storage Cell have been merged into one.** The surviving Creative ME Storage Cell holds an endless amount of every kind of content at once, items and fluids together, and is configured the same way as before. Mirrors upstream [Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2), which ships a single type-agnostic creative cell. **A Creative ME Fluid Storage Cell already placed in a world disappears when it is loaded, along with what it was set to hold; the ordinary Creative ME Storage Cell replaces it in full.**
- Removed the `IItems.fluidCellCreative()` API definition along with the item.
- A cell no longer declares what it stores through `ICellWorkbenchItem`; that method is gone, and the kind of content a cell holds is now decided by the cell's own partition inventory (`CellConfig`, which takes the key types it accepts) and reported by its contents through the new `StorageCell.getSupportedKeyTypes()`. A cell is free to hold several kinds of content at once.
- The ME Chest asks the installed cell what it can hold instead of reading a type off the cell item: it offers itself to neighbours as a tank when the cell holds fluids, and its input slot accepts whatever the cell would actually take. A creative cell set to a fluid therefore works as a tank, and one set to items does not pretend to be one.
- The IO Port counts a transfer per key rather than per cell, so a cell holding items and fluids together moves an item at a time and a bucket at a time as appropriate.
- **A View Cell can now be filtered by fluids** (and by any content type an addon registers), not by items alone.
- **An addon can now ship a storage cell that holds several kinds of content in one cell.** `IBasicCellItem.getKeyType()` became `getKeyTypes()`, and a cell's bytes are counted per content type - a byte holds eight items or a quarter of a bucket, so each type pays its own way and a byte is never shared between two of them. Every cell AE2UD itself ships names one type, for which the arithmetic is unchanged, and no cell in an existing world needs migrating: what a cell holds has always been saved as the keys themselves, and the totals beside them are only a cache.

### Terminals and HEI

- Ctrl+Move Items on a HEI recipe now crafts whatever ingredients the crafting terminal is missing instead of refusing the transfer; Ctrl+Shift starts that craft immediately instead of opening the confirmation screen. Adapted from [NAE2](https://github.com/AE2-UEL/NAE2).
- Fixed the craftable "+" mark showing on real items already sitting in the crafting terminal's own crafting grid; it still shows on network item lists and the pattern terminal's placeholder ingredient slots.
- Holding Alt no longer replaces the amounts in the ME Pattern Terminal's encoding slots with the craftable "+". Alt still does so on a network row, where it previews what an Alt click would craft; a slot that only displays a key has no such click, so it keeps showing what the pattern is set to.
- Fixed the ME Interface Configuration Terminal drawing an empty frame around every row: the row background was taken from the list's top border, which repeated it every eighteen pixels. The border now belongs to the header, as it does in the ME Interface Terminal, and the rows below the last interface are plain background.
- Shift+right-click on a filled fluid container (or any other item a `ContainerItemStrategy` supports) in the player's own inventory pours it into the network instead of just shift-transferring the container; Shift+Ctrl+right-click does the whole stack. Shift+left-click is unchanged. The same Ctrl-for-the-whole-stack modifier also works when filling or emptying a held stack of containers by left/right-clicking a network row. Emptying/filling a whole stack keeps the processed result together - on the cursor (or back in the source slot) if every container was processed, otherwise the leftover unprocessed containers stay there and the processed ones move to the inventory as a single stack.

## 1.4.0 - 2026-08-05

### Universal storage components

- Removed the separate fluid storage components; fluid cells now use the same 1k, 4k, 16k, and 64k storage components as item cells, following [modern Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2).
- Added a distinct ME Fluid Cell Housing with a lapis-based recipe and a texture matching the legacy 1.12.2 art style.
- Fluid cells can be assembled directly or from their housing and component, and empty fluid cells disassemble back into the universal component and fluid housing.
- Removed the four fluid-component API definitions and added `IMaterials.fluidCellHousing()`.
- Existing completed fluid cells retain their contents, but obsolete standalone fluid components are intentionally not migrated.

### Terminal pins

- Added automatic crafting-result pins adapted from [modern Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2), with its animated Molecular Assembler lights. Rows are created only after a craft becomes active, while completed pins remain until the terminal is reopened.
- Added persistent per-player manual pins and row controls adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).
- Crafting and player pins occupy separate sections above terminal contents, ignore display filters, and remove their visible keys from the ordinary sorted list.
- Shift-middle-click toggles a manual pin; carried items, filled containers, and HEI ingredients can be placed directly into player pin slots.
- Pin storage and interaction support every registered `AEKey` type and are exposed to addon terminal hosts through the public API.
- Added client settings for independently hiding crafting and player pins.
- Initial pin state is pushed with the opening container, avoiding a delayed row resize after the terminal appears.
- A crafting pin whose job has ended says so instead of leaving the last "Crafting: 3 / 64" standing: **Done** in green, or **Cancelled** in red if the job was cancelled. A pin only speaks once every job behind it has ended, so an item split across several CPUs keeps counting until the last of them stops, and a cancellation is reported even if another CPU finished its share. A job that ends without saying how - a CPU taken over by someone else, a world reloaded mid-craft - shows no status line rather than guessing one.
- Added `ICraftingCPUListener.onCraftingJobFinished()`, which reports how a CPU's job ended. **This is a breaking change for anything implementing that interface.**

### Extensible upgrade cards

- Replaced the fixed upgrade enum with an item-and-metadata registry that lets addons register arbitrary cards and compatible machines.
- Added public upgrade-inventory factories for addon machines and items, plus automatic compatibility tooltips for registered cards.
- Added combinable speed and capacity traits with configurable points, inherited standard-machine support, and overflow-safe arithmetic.
- High-tier speed cards extend the existing machine curves without changing standard-card speeds; custom Matter Cannon support remains explicit opt-in.
- High-tier capacity cards can replace several standard cards but remain capped by each mechanism's existing filter capacity.

### Quantum bridge startup

- Quantum Network Bridges connect their grids without requiring both sides to be powered first.
- Power supplied on either side can start the combined network, while both bridges continue to consume their normal idle power.

### Import bus inverter card

- Import buses accept one Inverter Card, changing a configured whitelist into a blacklist for items, fluids, and addon key types.
- An inverted empty filter still imports everything, matching modern AE2 behaviour.
- Whitelist and blacklist fluid filters can find an allowed fluid behind a rejected tank in a multi-tank handler.

### Terminal type filters

- Added per-terminal visible-type selection for network and wireless terminals, using the same extensible type picker as the import bus.
- Hidden types are excluded from stored, craftable, and live-updating terminal rows; at least one type always remains visible.
- Moved type-selection buttons into the left-side button columns in terminals and import buses.

### Terminal layout

- Added the modern Small, Medium, Tall, and Full-Height terminal styles, using 25%, 50%, 75%, and 100% of the available screen height.
- Applied terminal styles to ME terminals, interface terminals, the interface configuration terminal, crafting status, crafting confirmation, and network status.
- Added forward and reverse style cycling and made Small the default for new client configurations.
- Portable cells remain compact when their type capacity fits in three rows; addon portable cells with larger capacities can opt into expanded layouts through the public API.
- HEI item panels avoid the terminal-style controls in Crafting Plan and Crafting Status.
- HEI item panels avoid the fluid-unit toggle on amount entry screens.
- HEI item panels avoid the side controls in wired and wireless Interface Terminals and the Interface Configuration Terminal.
- Fixed the Interface Configuration Terminal repeating the scrollbar trough texture at expanded heights.

### Craftable marks

- Terminal rows that are stocked and also craftable show a small "+" in their upper-left corner, next to the amount.
- Craftable-only rows show "+" in place of the amount instead of the old "Craft" text, following [modern Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2).
- Pattern terminal grid and output slots carry the same mark for keys the network can craft.
- HEI recipe screens opened from a terminal mark every ingredient that terminal can already craft. The way in came from [RandomComplement](https://github.com/Circulate233/RandomComplement) - which method to hook and which of HEI's own internals to reach for - and the code doing it is AE2UD's.
- Removed the now unused `GuiText.SmallFontCraft` and `GuiText.LargeFontCraft` translation keys.
- Removed the `useTerminalUseLargeFont` client setting; slot amounts and the craftable "+" now render at one fixed, larger size that still fits a four-digit count.

### Dependencies

- AE2UD now requires [MixinBooter](https://github.com/CleanroomMC/MixinBooter) 10.7 or newer.

### Terminals and HEI

- Dropping an HEI ingredient onto a terminal search field searches for that ingredient's name, adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial).
- HEI resolves fluids and other non-item keys in AE2UD slots through its `ISlotIngredientProvider` API, replacing the previous wrapped-ingredient shortcut.
- Pattern terminal amount buttons change fluid amounts as well as item amounts.
- Removed the unreachable Max Count amount button along with its action, tooltip, and translations.
- Fixed the Level Emitter's mB/B unit toggle button not being excluded from the HEI ingredient panel, so it could be covered or miss clicks whenever it was visible.

### Autocrafting

- A finished autocraft job fires the item-crafted event for the player who requested it rather than a fake player, so quest and achievement mods credit autocrafting to the right player.
- The new `AutocraftItemCraftedEvent` feature flag disables the event for packs that do not want it.
- A crafting CPU can be suspended and resumed from the Crafting Status screen, adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial). A suspended CPU holds its current job without sending out new crafting work until resumed.
- The Crafting Status CPU list dims a suspended CPU's tile.
- Removed the disabled "CPUs: #" label button from Crafting Status; the CPU list on the left already highlights the selected CPU, and the label was overlapping the new Suspend button.

## 1.3.0 - 2026-08-02

This was the first AE2UD release published on CurseForge. It does not require installing any earlier AE2UD release.

### Storage cells

- Added a configurable creative fluid storage cell.
- Creative item and fluid cells report `2^52 - 1` stored units instead of `Integer.MAX_VALUE`.
- Storage amount aggregation saturates at the `long` limits instead of wrapping on overflow.

### Autocrafting and patterns

- Crafting patterns can take fluid contents directly from ME storage instead of requiring filled containers in the network.
- Dropping an encoded pattern onto the blank-pattern slot restores it to a blank pattern.
- Encoded pattern tooltips show the player who encoded the pattern.
- Crafting CPUs stop repeatedly asking the same provider after it refuses a push during the current scheduling pass.
- Crafting Confirmation displays the total pattern execution step count.
- Ingredient rows show what percentage of the available ME stock the request will consume, including mixed stored, craftable, and missing rows.
- Active Crafting Status CPUs show a red-yellow-green progress bar.
- Crafting Status tooltips show the craft name, remaining output, completed and total steps, percentage, elapsed time, and requester.
- Status information supports both item and fluid crafting jobs.

### Interaction and presentation

- Wrench-dismantled blocks, parts, facades, and contained items go to the player's inventory first; only overflow drops into the world.
- Controller light transitions are smoothly interpolated between animation states.
- Fixed the locked player inventory slot being drawn on the wrong row.

### Project metadata

- Added complete project lineage, licensing, and third-party attribution documentation.
- Updated the project documentation for the first CurseForge release.

## 1.2.0 - Not released

Version 1.2.0 was skipped. The changes developed after 1.1.0 were released together as 1.3.0.

## 1.1.0 - 2026-08-01

### Import and export buses

- Gave import and export buses dedicated containers and screens based on the modern upstream layout.
- Expanded their configurable filter to 63 slots.
- Added buttons for clearing filters and fixed stale disabled slots after upgrades or settings changed.
- Added extensible key-type selection to import buses.
- Collapsed the side button column to leave more space for the filter.
- Filter tooltips show how much of the configured item or fluid is currently stored in the ME network.
- Scrolling a configurable slot respects that slot's actual limit instead of stopping at eight buckets.

### Amount entry and autocrafting

- Crafting amount screens use the requested key type's own units and sensible default amounts.
- Amount screens show the accepted input range.
- Added `=amount` syntax to craft only enough to reach a requested total stored amount.
- Cancelling crafting confirmation returns to the amount screen without losing the original request.
- Held-key repeat works in amount screens, level emitter screens, and other supported text fields.
- Fixed remote exact-amount configuration.
- Level emitter thresholds use and display the selected key type's own units.

### Slots and controls

- Fixed hotbar keys emptying some filter slots, rejecting valid replacements, or moving a filter into a cell of another type.
- Oversized stacks moved to the hotbar are split safely instead of being handed to a vanilla slot unchanged.
- Fixed the build workflow overwriting `build.gradle`.

## 1.0.0 - 2026-07-31

The initial AE2UD release completed the API-breaking migration from AE2 Unofficial Extended Life to the modern generic storage architecture.

### Generic item and fluid storage

- Replaced the legacy `IAEStack` and storage-channel architecture with the modern type-erased `AEKey`, `AEKeyType`, `GenericStack`, `KeyCounter`, and `MEStorage` model.
- Unified item and fluid handling across storage, terminals, cells, buses, interfaces, monitors, planes, level emitters, crafting, packets, and integrations.
- Added a strategy-based world interaction layer so the same automation parts can support every registered key type.
- Reworked configuration inventories to hold items, fluids, and future key types without fluid placeholder items leaking into normal logic.
- Generic terminals can fill or empty held fluid containers.
- Generic import buses, export buses, storage buses, formation planes, annihilation planes, and level emitters can work with fluids.
- Interfaces can stock, serve, display, and push both items and fluids.
- Interface terminals can configure and display fluids directly.
- Fluid ingredients in processing patterns can be delivered to machines.
- Removed the now-redundant legacy fluid terminals, fluid buses, fluid interfaces, fluid planes, and fluid level emitters after their functionality moved into the generic implementations.
- Removed the Identity Annihilation Plane.

### Storage cells and filters

- Cell partitions accept generic fluid keys and no longer list the same key more than once.
- Cell GUI handlers can be overridden per key type through the public API.
- Filter slots can be configured with fluids by clicking a held container, dragging from HEI, or entering an exact amount.
- Left and right mouse buttons can select the container itself or its contents when configuring a filter.
- Legacy fluid placeholders in existing configuration data are recognised and converted for display and use.
- Filter and card slots no longer display or retain meaningless stack counts.
- Shift tooltips show the exact configured amount using the key type's own unit and formatting.

### Autocrafting and patterns

- Crafting CPUs are released correctly when a job finishes.
- Fixed crafting progress counts and made craftable entries appear as soon as a terminal opens.
- Restored craftable entries in wireless terminals.
- Fixed pattern previews and CPU execution for fluid and other non-item ingredients.
- Fixed patterns reading generic fluid slots as placeholder items.
- Fixed interfaces sleeping while fluid work was still pending.

### Terminals, HEI, and interaction

- Terminal listings read the grid's cached inventory instead of walking every mounted storage device for every open terminal.
- Holding Shift can freeze terminal row order while amounts continue updating live.
- Terminal sorting is a total order, preventing unstable rows when entries compare equally under the selected sort mode.
- HEI recipe and usage keybinds work over fluid rows.
- HEI ingredient dragging and quick-move interaction can configure fluid-aware slots.
- Middle-clicking a configurable slot opens an exact amount entry screen.
- Counts of one are no longer drawn redundantly on configured slots or repeated in their tooltips.
- Wrapped fluid and generic key names no longer recolour the remainder of a tooltip line.
- Partition tooltips show the configured resource name plainly.

### Automation and quality of life

- The magnet card can insert collected items directly into ME storage.
- Magnet card processing is paced per player instead of once per matching item stack.
- A chest terminal can open without requiring a storage-cell GUI handler.

### Performance

- Added cached network snapshots for terminals that do not receive direct watcher updates.
- Cached the network craftables set and made single-key craftability checks use direct lookups instead of scanning every pattern.
- Terminal craftable diffs can be skipped entirely when the cached set has not changed.
- Migrated item and fluid accounting to `KeyCounter`, avoiding legacy stack-copy and channel-conversion paths.
- Preserved earlier AE2 UEL performance work for large and channelless networks, storage drawers, interfaces, import buses, level emitters, and incremental network-content tracking.

### Fixes and stability

- Fixed the basic cell handler incorrectly claiming creative storage cells.
- Added the missing model for generic stack wrapper items.
- Fixed fluid filter callback dispatch, cell partition preference, and incorrect fluid amounts.
- Fixed generic buses initially moving items but not fluids.
- Fixed formation planes crashing when facing blocks without an item representation.
- Fixed formation planes losing generic filters and made them place every supported key type.
- Fixed crafting CPUs destroying non-item ingredients.
- Fixed equality and hash-code inconsistencies for keys with empty tags.
- Fixed sub-bucket amounts being read in the wrong unit.
- Fixed security stations incorrectly listing network craftables in their cell-only terminal.
- Fixed world unload aborting when a grid node was in the middle of propagation.
- Fixed crafting notification identity and text overflowing the toast.
- Fixed fluid interfaces and pattern terminals disagreeing about the generic NBT format.
- Fixed the wireless terminal being misclassified as cell-only storage.
- Preserved correct live updates for terminal counts, crafting flags, and fluid quantities.

### API, integrations, and distribution

- Migrated the complete public storage API to the `AEKey` model; addons must explicitly port to AE2UD.
- Added extensible key-type registration, storage strategies, generic filters, and per-key-type formatting and fuzzy behaviour.
- Exposed the storage-cell GUI handler registry through the API.
- Migrated mod integrations to the generic storage model and Had Enough Items integration.
- Removed the obsolete built-in version checker and legacy `rv6`, stability, and build-number fields.
- Versions are derived from `v`-prefixed Git release tags.
- Added GitHub release automation and reproducible Java 17 builds targeting Java 8-compatible mod bytecode.

## Credits

AE2UD continues [AE2 Unofficial Extended Life](https://www.curseforge.com/minecraft/mc-mods/ae2-extended-life), which is based on [Applied Energistics 2](https://www.curseforge.com/minecraft/mc-mods/applied-energistics-2). Selected fixes, features, implementation ideas, and reference code were also adapted from [GTNewHorizons' Applied Energistics 2 Unofficial](https://github.com/GTNewHorizons/Applied-Energistics-2-Unofficial), the actively maintained [Applied Energistics 2 upstream project](https://github.com/AppliedEnergistics/Applied-Energistics-2), [NAE2](https://github.com/AE2-UEL/NAE2), [NovaEngineering's AE2CT-Legacy](https://github.com/NovaEngineering-Source/AE2CT-Legacy) and [RandomComplement](https://github.com/Circulate233/RandomComplement).

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for complete attribution and licensing information.
