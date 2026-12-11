# How vanilla stores, syncs and defines composite items

Research for issue #17. Feeds the decision on how a Bicycle holds its seven Parts and where each Part's numbers live (ADR 0001).

- **Checked on:** 2026-12-10.
- **Minecraft:** 26.4. Read from the game's own source, made with `./gradlew genSources` (Loom 1.19.7, Vineflower) in a scratch copy of `FabricMC/fabric-example-mod` (branch `26.3`, with `minecraft_version` set to 26.4).
- **Fabric API:** 0.169.3+26.4, branch `26.4` of `FabricMC/fabric` at commit `f3bf805`. Modules read: `fabric-item-api-v1` 15.0.6, `fabric-registry-sync-v0` 8.1.13, `fabric-data-attachment-api-v1` 2.2.52, `fabric-object-builder-api-v1` 25.0.17. Fabric Loader 0.20.1.

**How to read the evidence marks.** *(read)* means the claim comes from reading the 26.4 or Fabric API source. *(ran)* means it was also watched happening: two JUnit probes (`fabric-loader-junit`, after `SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();`) registered throwaway component types and pushed `ItemStack`s through the real codecs. Nothing was run in a live server or client; see [Not verified](#not-verified). The probe output is quoted in [Probe results](#probe-results).

Every identifier below is spelled as in the 26.4 source. Paths are in [Where the classes are](#where-the-classes-are).

## Summary

- **A custom data component on the Bicycle `ItemStack` can hold seven Part references with no Fabric API help.** It is one `Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id, DataComponentType.<T>builder().persistent(codec).networkSynchronized(streamCodec).build())`. Saving, syncing to clients, equality and stacking all follow from the value being an immutable record with value equality *(ran)*.
- **One missing Part id destroys the whole component unless the codec is written to tolerate it.** With a record of seven required references, a single id that no longer resolves makes the component fail to decode, and the stack loads *without the component*: the Bicycle item survives with zero Parts and a logged problem *(ran)*. Vanilla's armor trim behaves the same way *(ran)*. A per-field `lenientOptionalFieldOf` loses only the missing Part *(ran)*.
- **Vanilla's own composites now hold `ItemStackTemplate`, not `ItemStack`.** `ItemStackTemplate` is an immutable record (`Holder<Item>`, count, `DataComponentPatch`) with codecs and value equality. `BundleContents`, `ItemContainerContents`, `ChargedProjectiles` and `PotDecorations` are all built from it *(read)*.
- **An entity needs two separate things: saved data and synced data.** `addAdditionalSaveData`/`readAdditionalSaveData` save; `SynchedEntityData` syncs to trackers and to players who start tracking. Neither does the other's job. The cheapest carrier is the vanilla `EntityDataSerializers.ITEM_STACK` holding the whole Bicycle stack, which needs no custom serializer *(read)*.
- **Vanilla has a ready pattern for item-to-entity-to-item:** `Entity` implements `DataComponentGetter`, `applyComponentsFromItemStack` copies components into a freshly spawned entity, and the entity rebuilds the stack when it drops. The new `Cushion` entity is the smallest full example *(read)*.
- **Per-Part numbers have three workable homes.** In code (a Java table), in a default data component on each Part item (set in code, not sent over the wire, overridable per stack), or in a data-pack registry synced to clients (`DynamicRegistries.registerSynced`, Fabric API supports it directly). They differ in who can change the numbers and when; see [section 3](#3-where-per-part-numbers-live).
- **What vanilla teaches:** store *identity* on the stack and look *properties* up; map an ingredient item to its definition with a `provides_*` component on that item; keep the composite value immutable; and decide up front whether the pieces must come back out, because trims and banner patterns cannot be recovered while bundle and pot contents can.

## 1. Seven Part references on an `ItemStack`

### Declaring the component

`DataComponentType.Builder` has four switches *(read)*:

| Builder call | Effect |
| --- | --- |
| `persistent(Codec<T>)` | The component is saved. Without it the type is "transient" and `DataComponentPatch.CODEC` skips it when saving. |
| `networkSynchronized(StreamCodec<? super RegistryFriendlyByteBuf, T>)` | Sets the wire format. |
| `cacheEncoding()` | Wraps the persistent codec in an encoder cache (`DataComponents.ENCODER_CACHE`, 512 entries). Vanilla uses it on larger immutable values such as `TRIM`, `BUNDLE_CONTENTS`, `CONTAINER`. |
| `ignoreSwapAnimation()` | A change to this component does not replay the hand-swap animation. Vanilla sets it only on `DAMAGE`. |

Two things in `build()` are easy to miss *(read)*:

- **There is no server-only component.** If `networkSynchronized` is not called, the stream codec falls back to `ByteBufCodecs.fromCodecWithRegistries(codec)`. A persistent component always travels to clients; leaving the call out only picks a bulkier encoding.
- A type with neither codec throws `"Missing Codec for component"`.

Vanilla registers its own types with `Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id, …)` (`DataComponents#register`). Fabric API adds no wrapper; its own test mods do the same ([`CustomDamageTest.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-item-api-v1/src/testmod/java/net/fabricmc/fabric/test/item/CustomDamageTest.java)) *(read)*. Registering after `Bootstrap.bootStrap()` worked under Fabric Loader *(ran)*.

The id is a registry entry. Fabric marks `DATA_COMPONENT_TYPE` and `ITEM` as `RegistryAttribute.SYNCED` and `SAVE_DATA_VALIDATED` ([`FabricRegistryInit.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-registry-sync-v0/src/main/java/net/fabricmc/fabric/impl/registry/sync/FabricRegistryInit.java)) *(read)*, so:

- Component types go over the wire by raw id (`DataComponentType.STREAM_CODEC` is `ByteBufCodecs.registry(Registries.DATA_COMPONENT_TYPE)`), and Fabric's registry sync remaps those ids at join. An entry missing on the client side "cause[s] an exception" ([`RemappableRegistry.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-registry-sync-v0/src/main/java/net/fabricmc/fabric/impl/registry/sync/RemappableRegistry.java)).
- Fabric writes the non-vanilla ids of validated registries to `data/fabric/registry_entries.dat` in the world, and the client shows a "Missing content detected!" screen when a singleplayer world is opened without some of them ([`RegistryCustomContentState.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-registry-sync-v0/src/main/java/net/fabricmc/fabric/impl/registry/sync/validate/RegistryCustomContentState.java), `WorldOpenFlowsMixin` in the client source set). I found no matching check in the dedicated-server path *(read)*.

### What the value can be

Four shapes were tried or read. `Holder<Item>` and `ItemStackTemplate` are what vanilla uses.

| Reference type | Persistent codec | Stream codec | Saved as | If the id is gone |
| --- | --- | --- | --- | --- |
| `Holder<Item>` | `Item.CODEC` | `Item.STREAM_CODEC` | `"minecraft:iron_ingot"` | Field fails to decode *(ran)* |
| `ItemStackTemplate` | `ItemStackTemplate.CODEC` | `ItemStackTemplate.STREAM_CODEC` | `{id:"minecraft:iron_ingot"}`; also accepts the bare id string | Field fails to decode *(ran)* |
| `ResourceKey<Item>` | `ResourceKey.codec(Registries.ITEM)` | `ResourceKey.streamCodec(Registries.ITEM)` *(read)* | `"minecraft:iron_ingot"` | Decodes fine; `BuiltInRegistries.ITEM.get(key)` returns empty later *(ran)* |
| `Holder<X>` into our own data-pack registry | `RegistryFixedCodec.create(key)` or `RegistryCodecs.holder(key, directCodec)` | `ByteBufCodecs.holderRegistry(key)` or `ByteBufCodecs.holder(key, directStreamCodec)` | The entry's id | Field fails to decode (same error path as trims) *(ran for trims)* |

Notes:

- `ItemStackTemplate` carries a count and a component patch as well as the item, so a Part held this way can keep its own per-stack data (a custom name, wear, a dye). A bare `Holder<Item>` cannot.
- `RegistryCodecs.holder(key, directCodec)` (what `TrimMaterial.CODEC` uses) also accepts an *inline* definition in place of an id. `RegistryFixedCodec` accepts ids only *(read)*.
- A two-`Holder<Item>` component measured 10 bytes on the wire for the whole stack; the two-`ItemStackTemplate` version 16 bytes *(ran)*. Seven Parts are small either way.

### Equality and stacking

- `ItemStack` does not override `equals` *(ran: two equal stacks are not `equals`)*. Comparison goes through `ItemStack.isSameItemSameComponents(a, b)`, which is `Objects.equals` on the two `PatchedDataComponentMap`s, so it comes down to `equals` on each component value *(read)*.
- With record values, two Bicycles with the same Parts compare equal and hash equal; two with different Parts do not; a Bicycle with the component is not equal to a bare one *(ran)*.
- **So the value must be immutable and have value `equals`/`hashCode`.** A record whose fields are `Holder`, `ItemStackTemplate`, `ResourceKey` or `Optional` of those qualifies. A field holding a mutable `ItemStack` would not: `ItemStack` has identity equality, which is presumably why 26.4's container components hold `ItemStackTemplate` *(inference from the read code)*.
- Equal components stack if the item's `max_stack_size` allows. `ItemStack#isStackable` is `getMaxStackSize() > 1 && (!isDamageableItem() || !isDamaged())`. `DataComponents.COMMON_ITEM_COMPONENTS` gives every item `MAX_STACK_SIZE` 64 unless the item's properties say otherwise, so a Bicycle item wants `stacksTo(1)` if two identical Bicycles should not merge *(read)*.
- `ItemStack.validateStrict` has special rules only for `CONTAINER`, `BUNDLE_CONTENTS` and `CHARGED_PROJECTILES` (contained counts, bundle weight) and for damage versus stack size. A custom component gets no validation beyond its own codec *(read)*.

### When a referenced id no longer exists

This is the part with a one-way door in it. `TagValueInput#read(String, Codec)`, which every entity, block entity and container uses to load a stack, reports a decode error to its `ProblemReporter` and then returns `error.partialValue()` *(read)*. What the partial value is depends on the codec *(ran, all four)*:

| Saved data | What loads |
| --- | --- |
| Strict record `{a: <missing id>, b: <valid id>}` as a component | The stack, **without the component**. Other components on the stack (a custom name) survive. A problem is reported. |
| Same data, fields declared with `lenientOptionalFieldOf` | The stack with the component; `a` is `Optional.empty()`, `b` is intact. No problem reported. |
| `ResourceKey<Item>` fields | The stack with the component unchanged. The missing key resolves to empty when looked up. |
| A component whose *type* id is no longer registered | The stack without that component. Problem reported: `No component with type: '…'`. |
| A stack whose *own* item id is missing | Nothing. No partial value; the caller's `orElse` decides (an `ItemFrame` becomes empty, a `ThrowableItemProjectile` falls back to its default item). |
| Vanilla `minecraft:trim` with a missing material id | The chestplate, with no trim at all. |
| Vanilla `minecraft:bundle_contents` list with one valid and one missing item | The bundle with the valid item kept. List codecs keep the entries that decode. |

The next save writes what was loaded, so the loss is permanent once the chunk or player is saved.

Consequences for a seven-Part component:

- A strict seven-field record means removing or renaming any one Part item later strips every Bicycle that used it down to nothing. "Registered ids are forever" then applies to every Part item, enforced by data loss.
- A lenient record or a key-based record keeps the other six, but then "a Bicycle is exactly seven Parts" needs a rule for the gap (refuse to ride, substitute a default, drop the Part's item as unknown).
- The saved shape of the component (`{frame: "bikemod:…", …}`) is as permanent as the id. Changing it later needs a tolerant codec or a data fixer.

## 2. The same data on an entity

### Saving

`Entity#addAdditionalSaveData(ValueOutput)` and `readAdditionalSaveData(ValueInput)` *(read)*. With a codec in hand it is one line each way, as in `Cushion`:

```java
output.store("color", DyeColor.CODEC, this.getColor());
this.setColor(input.read("color", DyeColor.CODEC).orElse(DEFAULT_COLOR));
```

`ValueInput#read` behaves as in the table above: an error is reported and the partial value, if any, is returned. Entities that hold a whole stack save it with `ItemStack.CODEC` under a key (`ItemFrame` and `ItemEntity` use `"Item"`, `Display.ItemDisplay` uses `"item"`) *(read)*.

### Syncing to trackers and to new trackers

`SynchedEntityData` is the vanilla channel *(read; the mechanics were also covered in [vehicle-movement-sync.md](vehicle-movement-sync.md) section 5)*:

- `ServerEntity#sendChanges` sends dirty values to all trackers; `ServerEntity#sendPairingData` sends every non-default value (`getNonDefaultValues()`) in the spawn bundle when a player starts tracking. Re-sending on start-tracking is automatic.
- `SynchedEntityData#set` marks a value dirty only when `ObjectUtils.notEqual(value, old)`. For a record that is value equality. For an `ItemStack` it is identity, so setting a *new* stack always syncs and mutating the held stack in place never does. `set(accessor, value, true)` forces it.
- It is not saved.

Three carriers for the Parts:

| Carrier | Extra registration | Saves | Syncs | Notes |
| --- | --- | --- | --- | --- |
| `EntityDataSerializers.ITEM_STACK` holding the whole Bicycle stack | None | No, save the stack with `ItemStack.CODEC` | Yes, through `ItemStack.OPTIONAL_STREAM_CODEC`, which uses the component's own stream codec | The pattern of `ItemFrame`, `ItemEntity`, `ThrowableItemProjectile`, `Display.ItemDisplay`. Breaking the entity drops the held stack, custom name and all. |
| A custom `EntityDataSerializer<Parts>` | `FabricEntityDataRegistry.register(Identifier, EntityDataSerializer)`; build it with `EntityDataSerializer.forValueType(streamCodec)` | No | Yes | Must not use vanilla's `EntityDataSerializers.registerSerializer`: it "exclusively uses integer IDs, which can result in desyncs" ([`FabricEntityDataRegistry.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-object-builder-api-v1/src/main/java/net/fabricmc/fabric/api/object/builder/v1/entity/FabricEntityDataRegistry.java)). |
| A Fabric data attachment | `AttachmentRegistry.create(id, b -> b.persistent(codec).syncWith(streamCodec, AttachmentSyncPredicate.all()))` | Yes | Yes; `AttachmentSync` listens to `EntityTrackingEvents.START_TRACKING` for new trackers | One declaration does both. The API is not marked experimental. Data lives beside the entity, not in its class, and syncs through Fabric's own payload rather than the entity data packet ([`AttachmentRegistry.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-data-attachment-api-v1/src/main/java/net/fabricmc/fabric/api/attachment/v1/AttachmentRegistry.java), [`AttachmentSync.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-data-attachment-api-v1/src/main/java/net/fabricmc/fabric/impl/attachment/sync/AttachmentSync.java)). |

All three were read, none run.

### Item to entity and back

`Entity` implements `DataComponentGetter` *(read)*:

- `EntityType.createDefaultStackConfig(level, stack, user)` returns a `PostSpawnProcessor` that calls `entity.applyComponentsFromItemStack(stack)` (and applies `ENTITY_DATA` if present). `BoatItem` uses it when it places a boat.
- `applyComponentsFromItemStack` is `final` and calls `applyImplicitComponents(stack.getComponents())`. A subclass overrides `applyImplicitComponents` to list the components it takes and `applyImplicitComponent(type, value)` to store one. The base class handles `CUSTOM_NAME` and `CUSTOM_DATA`.
- `get(DataComponentType)` is overridden to answer for the same components from the entity's fields.
- The way back is written by hand. `VehicleEntity#destroy(ServerLevel, Item)` builds `new ItemStack(dropItem)` and copies only `CUSTOM_NAME`; `getDropItem()` returns a bare `Item`. A Bicycle that must drop with its Parts has to override `destroy` (or hold the whole stack) and set the component itself. `Cushion#getCushionItemStackWithData` is the model.

`Cushion` (a 26.4 entity placed from an item, with a color) shows the full loop in about 40 lines: a `DATA_COLOR` synced accessor, `store`/`read` in the save methods, the three component overrides, and a rebuilt stack on drop and on `getPickResult()`.

## 3. Where per-Part numbers live

"Numbers" means what ADR 0001 lists: weight, grip per surface, top speed, braking, gear count.

### In code

A Java table keyed by Part item (or fields on a `PartItem` subclass). Client and server compute the same values because they run the same jar.

- **Cost:** none at run time; nothing to sync or load. Changing a number is a mod release, and the two sides must run the same version, which the mod protocol version already enforces.
- **Fabric support:** none needed.
- A new Part is "a new item and its numbers" in one place, which is what ADR 0001 asks for.

### In a default data component on the Part item

`Item.Properties#component(type, value)` sets a default component; `delayedComponent` and `delayedHolderComponent` do the same for values that need registries *(read)*.

- **How it works in 26.4.** Defaults are no longer fixed at item construction. `Item`'s constructor adds an initializer to `BuiltInRegistries.DATA_COMPONENT_INITIALIZERS`; the server binds the results to each `Holder.Reference<Item>` in `ReloadableServerResources` once registries and tags are loaded, and the client does the same in `RegistryDataCollector#updateComponents` from the registries the server sent. Until then `Item.CODEC_WITH_BOUND_COMPONENTS` refuses the item ("does not have components yet") *(read; the unbound-then-bound state was seen in the probe)*.
- **Defaults are not sent over the network.** A stack's wire form is its item id plus `DataComponentPatch` (the difference from the item's defaults). Each side fills in defaults from its own code. So default numbers are still "values in code", just exposed as a component *(read)*.
- **What it buys:** the numbers are readable through the standard `stack.get(type)`, show in `/data` and component predicates, can drive tooltips (`TooltipProvider`, registered with Fabric's `ItemComponentTooltipProviderRegistry.addFirst/addLast`), and can be overridden on a single stack by commands or loot. An overridden value is a patch, so it is saved and synced like any component.
- **Other mods can change them:** `DefaultItemComponentEvents.MODIFY` hands every item's `DataComponentMap.Builder` to listeners, with a `HolderLookup.Provider` ([`DefaultItemComponentEvents.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-item-api-v1/src/main/java/net/fabricmc/fabric/api/item/v1/DefaultItemComponentEvents.java)) *(read)*.
- **Cost:** one more registered component id (forever), a codec, and the question of whether a per-stack override is a feature or a cheat vector. If the Bicycle stores Parts as `ItemStackTemplate`, overrides travel with the Part; if it stores `Holder<Item>`, they are dropped at assembly.
- A data pack cannot change an item's default components *(read: no loader for them exists; only code initializers feed `DATA_COMPONENT_INITIALIZERS`)*.

### In a data-pack registry synced to clients

Fabric API supports this directly ([`DynamicRegistries.java`](https://github.com/FabricMC/fabric/blob/f3bf805/fabric-registry-sync-v0/src/main/java/net/fabricmc/fabric/api/event/registry/DynamicRegistries.java)) *(read)*:

```java
public static final ResourceKey<Registry<PartDefinition>> KEY =
		ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("bikemod", "part"));

DynamicRegistries.registerSynced(KEY, PartDefinition.CODEC);
```

- Entries load from `data/<entry namespace>/bikemod/part/<entry path>.json`; tags from `tags/bikemod/part/`.
- `registerSynced(key, codec, SyncOption...)` adds the registry to `RegistryDataLoader.WORLD_REGISTRIES` and to `SYNCHRONIZED_REGISTRIES`, the same lists that hold `TRIM_MATERIAL`, `TRIM_PATTERN` and `BANNER_PATTERN`. A second overload takes a separate network codec. `SyncOption.SKIP_WHEN_EMPTY` skips syncing an empty registry.
- `register` (not synced) and `registerReloadable` (reloaded with data packs, "**NOT** synced to the client") also exist. Neither suits numbers the client needs for prediction.
- The registry is a *world* registry: loaded when the world loads and sent to each client in the configuration phase. Fabric's Javadoc contrasts it with reloadable registries, which "can be reloaded". Changing a Part's numbers therefore means a server restart, not `/reload` *(read from the Javadoc and the registry lists; not run)*.
- An item points at its entry with `Item.Properties#delayedHolderComponent(type, resourceKey)`, exactly how a trim material item carries `PROVIDES_TRIM_MATERIAL`. If the data pack lacks the entry, `context.getOrThrow(key)` throws while components are being bound *(read)*.

- **Cost:** a registry key (forever), a codec that is now a public data format, an entry file per Part, a `provides`-style component or a naming rule to join item to entry, and failure modes that code does not have: a data pack can remove or break an entry, and then every saved reference to it hits the missing-id behavior in section 1.
- **What it buys:** server owners and pack makers can retune Parts without a mod release, and clients always have the server's numbers. It does **not** let a data pack add a Part, because an item is still a code-registered object; a pack could only add definitions that no item provides.

### Side by side

| | In code | Default component on the Part item | Synced data-pack registry |
| --- | --- | --- | --- |
| Who can change a number | Mod release | Mod release; other mods via `DefaultItemComponentEvents`; per stack via commands | Data pack on the server |
| When a change takes effect | New jar | New jar | World load (server restart) |
| Client gets the server's values | Only if jars match | Only if jars match (patches excepted) | Always, sent at join |
| New registered ids | None | One component type | One registry, plus a link component if used |
| New failure modes | None | Per-stack overrides | Missing or malformed entries |
| Fabric API needed | No | No (events and tooltip registry optional) | Yes, `fabric-registry-sync-v0` |

## 4. What vanilla's composites teach

| Composite | Component and value | Pieces are | Where the piece's properties live | Can the pieces come back out |
| --- | --- | --- | --- | --- |
| Armor trim | `TRIM`: `ArmorTrim(Holder<TrimMaterial>, Holder<TrimPattern>)` | Two references into synced data-pack registries | `TrimMaterial(paletteId, description)`, `TrimPattern(assetId, description, decal)` in the registries | No. The material item and template are consumed |
| Banner | `BANNER_PATTERNS`: `BannerPatternLayers(List<Layer(Holder<BannerPattern>, DyeColor)>)` | An ordered list of references | `BannerPattern(assetId, translationKey)` in a synced registry | No |
| Bundle | `BUNDLE_CONTENTS`: `BundleContents(List<ItemStackTemplate>)` | Whole stacks | On the contained items themselves | Yes, exactly |
| Container item (shulker box) | `CONTAINER`: `ItemContainerContents(List<Optional<ItemStackTemplate>>)`, saved as `{slot, item}` pairs, 256 at most | Whole stacks in numbered slots | On the contained items | Yes |
| Crossbow | `CHARGED_PROJECTILES`: `ChargedProjectiles(List<ItemStackTemplate>)` | Whole stacks | On the contained items | Yes (fired) |
| Decorated pot | `POT_DECORATIONS`: `PotDecorations(Optional<ItemStackTemplate> back, left, right, front)` | **A fixed set of named optional slots** | On the sherd items (`PROVIDES_POTTERY_PATTERN`) | The pot item is rebuilt from the block entity's decorations |

All *(read)*. Patterns worth copying, and one to notice:

1. **A fixed set of named slots already exists in vanilla.** `PotDecorations` is a record of four named `Optional<ItemStackTemplate>` fields with a `RecordCodecBuilder` codec using `optionalFieldOf` per side and a `StreamCodec.composite` with `ByteBufCodecs::optional`. Seven named Part slots is the same shape with three more fields. `DecoratedPotRecipe#assemble` builds it from the crafting grid and `DecoratedPotBlockEntity` round-trips it between the item and the placed block (`store("sherds", PotDecorations.CODEC, …)`, `applyImplicitComponents`, `collectImplicitComponents`).
2. **Identity on the stack, properties looked up.** No vanilla composite copies a piece's numbers into the composite. A trim stores which material, never its color. Retuning a definition changes every existing item that references it, with no migration.
3. **The item-to-definition link is a component on the ingredient item.** `PROVIDES_TRIM_MATERIAL` (`Holder<TrimMaterial>`), `PROVIDES_BANNER_PATTERNS` (`HolderSet<BannerPattern>`), `PROVIDES_POTTERY_PATTERN`. `SmithingTrimRecipe.applyTrim` reads `materialItem.get(DataComponents.PROVIDES_TRIM_MATERIAL)`; no table maps items to materials. Any item given that component becomes a trim material.
4. **Reference versus containment decides recoverability.** Trims and banners keep a registry reference and destroy the ingredient; nothing can give the diamond back, and the armor does not remember which *item* supplied the material. Bundles, containers and pots keep `ItemStackTemplate`s, so the originals return with their own components. The Workstand must hand back the old Part when one is swapped, so a Bicycle either keeps templates (or item references) or needs a registry entry that names its item.
5. **Values are immutable; change is replace.** `SmithingTrimRecipe.applyTrim` copies the base stack and `set`s a new `ArmorTrim`; `LoomMenu` uses `update(…)` to build a new `BannerPatternLayers`; `BundleContents` hands out a `Mutable` builder that produces a new immutable value. Swapping one Part means a new seven-Part record.
6. **The smithing table is a server-side result computed from inputs.** `SmithingMenu extends ItemCombinerMenu`; `createResult()` looks up a `RecipeType.SMITHING` recipe on the `ServerLevel` and calls `assemble`; `onTake` shrinks the three input slots. The rule for what combines is data (`SmithingTrimRecipe`, `SmithingTransformRecipe` with `Ingredient`s), and `SmithingTransformRecipe#assemble` keeps the base's components via `TransmuteRecipe.createWithOriginalComponents`. A Workstand menu can follow the same shape without using recipes at all.
7. **Rendering can key off the component.** The client's item model `select` has a `ComponentContents` property that switches on any persistent component's value, and a `TrimMaterialProperty` for trims. *(Read only as far as the property classes; item model design is outside this ticket.)*
8. **Entity variants show the entity-side form of "a reference to a definition".** `EntityDataSerializers` has one serializer per variant registry (`WOLF_VARIANT : Holder<WolfVariant>` and so on), and the matching item components (`wolf/variant`) move the value between item and mob through `applyImplicitComponent`.

## What this forces, and what it leaves open

Forced by the platform:

- The component type id, any registry key, and every Part item id are permanent once worlds exist. So is the saved shape of the component.
- The component value must be an immutable type with value equality.
- Every persistent component is sent to clients; client and server must both register the type.
- On an entity, saving and syncing are two mechanisms and both must be written (or one Fabric attachment declared).
- Dropping a Bicycle with its Parts is not inherited from `VehicleEntity`; `destroy` must be overridden.
- Default components and code tables are only as consistent as the two jars. A synced world registry is consistent by construction but frozen for the session.
- A strict all-required codec turns one missing Part into a Bicycle with no Parts.

Free choices:

- What a Part reference is: `Holder<Item>`, `ItemStackTemplate`, `ResourceKey<Item>`, or a `Holder` into a bikemod registry.
- Strict or lenient decoding, and what a Bicycle with a gap means.
- Whether Parts keep per-stack data (name, wear) while mounted. Only `ItemStackTemplate` allows it.
- The entity carrier: the whole stack in `ITEM_STACK` synced data, a custom serializer, or an attachment.
- Where the numbers live, per section 3. The three can be mixed: code today behind an interface that a registry could fill later, since the movement model takes plain values either way (see `docs/agents/minecraft.md`, Seams).

## Probe results

Two JUnit classes in the scratch project, run with `./gradlew test` on 26.4 with Fabric API 0.169.3+26.4. They registered `probe:refs` (two `Holder<Item>`), `probe:templates` (two `ItemStackTemplate`), `probe2:strict`, `probe2:lenient` (two `lenientOptionalFieldOf`) and `probe2:keys` (two `ResourceKey<Item>`), put them on a `minecraft:minecart` stack, and bound default components by hand with `BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup())`. Output, trimmed:

```text
stick components bound before binding? false
stick components bound after binding? true
refs nbt: {components:{"probe:refs":{a:"minecraft:iron_ingot",b:"minecraft:leather"}},count:1,id:"minecraft:minecart"}
templates nbt: {components:{"probe:templates":{a:{id:"minecraft:iron_ingot"},b:{id:"minecraft:leather"}}},count:1,id:"minecraft:minecart"}
refs round trip same item+components: true
templates round trip same item+components: true
equal refs -> isSameItemSameComponents: true
different refs -> isSameItemSameComponents: false
equal templates -> hash equal: true
ItemStack.equals of two equal stacks: false
plain minecart vs minecart with refs: false
refs stream round trip equal: true, bytes: 10
templates stream round trip equal: true, bytes: 16
refs with missing item id: error=true | message=Unknown registry key in ResourceKey[minecraft:root / minecraft:item]: probe:gone missed input: {"probe:refs":{…}} | partial=1 minecraft:minecart components={}
stack with unknown component type: error=true | message=No component with type: 'probe:removed_type' … | partial=1 minecraft:minecart components={}
stack whose own id is missing: error=true | … | partial=<none>

strict, one id missing via ValueInput.read: 1 minecraft:minecart patch={minecraft:custom_name=>literal{Named}} | problems reported: true
lenient, one id missing via ValueInput.read: 1 minecraft:minecart patch={probe2:lenient=>Lenient[a=Optional.empty, b=Optional[…minecraft:leather]]} | problems reported: false
keys with an id that is not registered: error=false value=Keys[a=ResourceKey[minecraft:item / probe2:gone], b=ResourceKey[minecraft:item / minecraft:leather]]
vanilla trim, valid via ValueInput.read: 1 minecraft:iron_chestplate patch={minecraft:trim=>ArmorTrim[…gold…coast…]} | problems reported: false
vanilla trim, material id missing via ValueInput.read: 1 minecraft:iron_chestplate patch={} | problems reported: true
vanilla bundle, one of two contained ids missing via ValueInput.read: 1 minecraft:bundle patch={minecraft:bundle_contents=>BundleContents[ItemStackTemplate[…minecraft:leather…]]} | problems reported: true
```

"Missing" ids were made by editing the encoded NBT, not by unregistering anything.

## Not verified

- **Nothing was run in a live game.** No server, client, world save, chunk reload, relog or second player. The probes exercise the codecs and `TagValueInput` in a JUnit JVM. In particular the missing-id results were not watched across a real save and load of a world, and how loudly the reported problem is logged there was not checked.
- **Everything in section 2 is read, not run:** synced data reaching trackers, the attachment API's save and sync, `applyComponentsFromItemStack` on a custom entity.
- **`DynamicRegistries.registerSynced` was not run.** That a world registry needs a restart to change, and that a missing entry throws while components bind, are read from the source and Javadoc.
- **A `Holder` into a custom registry as a component field was not probed.** The missing-id behavior is taken from the trim probe, which uses the same codec family.
- **Fabric's missing-content screen** was read in the registry-sync source; I did not see it appear, and I did not find a dedicated-server equivalent, which is not proof there is none.
- **The key-based option's stream codec** (`ResourceKey.streamCodec`) exists in the source but was not in the probe; only its persistent codec was run.
- **Network behavior with a mismatched client** (a client lacking the component type or a Part item) was read from registry sync's comments, not tested.
- **Fabric docs** (docs.fabricmc.net) and minecraft.wiki were not consulted; every claim here rests on the game and Fabric API source.

## Where the classes are

Paths are inside the 26.4 sources jars (`minecraft-common-…-26.4-sources.jar`, `minecraft-clientOnly-…-26.4-sources.jar`), under `net/minecraft/`.

| Class | Path |
| --- | --- |
| `DataComponentType`, `DataComponents`, `DataComponentPatch`, `PatchedDataComponentMap`, `DataComponentInitializers`, `DataComponentGetter` | `core/component/` |
| `Holder`, `RegistrySynchronization` | `core/` |
| `BuiltInRegistries` | `core/registries/` |
| `RegistryCodecs`, `RegistryFixedCodec`, `RegistryFileCodec` | `core/registries/codec/` |
| `RegistryDataLoader`, `RegistryOps`, `ResourceKey` | `resources/` |
| `ByteBufCodecs`, `StreamCodec` | `network/codec/` |
| `SynchedEntityData`, `EntityDataSerializers`, `EntityDataSerializer` | `network/syncher/` |
| `ServerEntity` | `server/level/` |
| `ReloadableServerResources` | `server/` |
| `RegistryDataCollector` (client) | `client/multiplayer/` |
| `ComponentContents`, `TrimMaterialProperty` (client) | `client/renderer/item/properties/select/` |
| `ItemStack`, `ItemStackTemplate`, `ItemInstance`, `Item` (and `Item.Properties`), `BoatItem`, `CushionItem` | `world/item/` |
| `BundleContents`, `ItemContainerContents`, `ChargedProjectiles`, `ProvidesTrimMaterial`, `TooltipProvider` | `world/item/component/` |
| `ArmorTrim`, `TrimMaterial`, `TrimPattern` | `world/item/equipment/trim/` |
| `SmithingTrimRecipe`, `SmithingTransformRecipe`, `DecoratedPotRecipe`, `TransmuteRecipe` | `world/item/crafting/` |
| `SmithingMenu`, `ItemCombinerMenu`, `LoomMenu` | `world/inventory/` |
| `PotDecorations`, `DecoratedPotBlockEntity`, `BannerPatternLayers`, `BannerPattern` | `world/level/block/entity/` |
| `ValueInput`, `ValueOutput`, `TagValueInput` | `world/level/storage/` |
| `Entity`, `EntityType` | `world/entity/` |
| `VehicleEntity` | `world/entity/vehicle/` |
| `Cushion`, `ItemFrame` | `world/entity/decoration/` |
| `ThrowableItemProjectile` | `world/entity/projectile/throwableitemprojectile/` |
| `VanillaRegistries` | `data/registries/` |
