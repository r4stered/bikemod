# How vanilla vehicles move and stay in sync

Research for issue #9. Feeds the decision on the netcode model for riding the Bicycle.

- **Checked on:** 2026-12-10.
- **Minecraft:** 26.4 (released 2026-12-08, per Mojang's version manifest). Read from the game's own source, made with `./gradlew genSources` (Loom 1.19.7, Vineflower) in a scratch clone of `FabricMC/fabric-example-mod`.
- **Fabric API:** 0.169.3+26.4, branch `26.4` of `FabricMC/fabric` at commit `f3bf805`. Fabric Loader 0.20.1.
- **Fabric docs:** `FabricMC/fabric-docs` at `961763e`. Its "latest" reference code builds against 26.3, one drop behind.
- **Version note.** `fabric-example-mod`'s default branch still says 26.3 (last commit 2026-12-05). 26.4 came out three days later and Fabric API already ships for it, so 26.4 is the latest release and is what this file cites. I also decompiled 26.3 and compared the classes below: the model is the same in both. The differences found are small and are called out where they matter.

Every class and method name below is spelled as in the 26.4 source. File paths are in [Where the classes are](#where-the-classes-are). Claims marked *(read, not run)* come from reading the code path; nobody has watched them happen in a running game yet.

## Summary

- **One switch decides who moves a ridden vehicle: `Entity#getControllingPassenger()`.** If it returns a player, that player's client runs the vehicle's physics and the server only checks the result. If it returns `null`, the server runs the physics and every client, the rider's too, just plays back what the server sends.
- **Every vanilla vehicle a player steers is client-simulated:** boats, the horse family, pigs, striders, happy ghasts, nautiluses. Only the minecart is server-simulated, and it has no steering. Vanilla has no vehicle that is server-simulated *and* predicted on the rider's client.
- **The server's check of a client-simulated vehicle is thin.** It rejects moves of more than 10 blocks in one tick, moves into blocks, and long hovering. It does not check speed, acceleration or steering against the vehicle's own rules.
- **The server already knows the rider's keys.** The client sends `ServerboundPlayerInputPacket` (forward, backward, left, right, jump, shift, sprint) whenever the keys change, riding or not. The server keeps it in `ServerPlayer#getLastClientInput()`. No custom payload is needed to read WASD on the server.
- **Watchers see a ridden vehicle through the normal entity tracker:** a position update every 3 ticks by default, smoothed on the client by an interpolation handler that the entity class must opt in to.
- **A custom vehicle should extend `VehicleEntity`** (the base of boats and minecarts). It brings punch-to-break and the drop item. All movement, gravity, step-up, friction and interpolation are ours to write whichever netcode is chosen.
- **While a player drives, the server holds no velocity for the vehicle.** Vanilla zeroes it every tick. Momentum is lost at dismount, and server-side pushes (explosions, knockback) reach the rider badly or not at all. This is the main cost of the client-simulated model for a Bicycle built around momentum.
- **Fabric API has no vehicle or riding hooks.** None are needed: everything is an overridable method on our own entity class. Payloads, synced data and the mod protocol version are declared as shown in [section 5](#5-synced-data-payloads-and-the-protocol-version).

## 1. Who moves a ridden vehicle

### The switch

`Entity` has three small methods that every movement path asks:

- `getControllingPassenger()` returns `null` by default. A vehicle overrides it to name the rider who steers.
- `isClientAuthoritative()` is true when the controlling passenger is client-authoritative. `Player#isClientAuthoritative()` returns `true`, so any vehicle steered by a player is client-authoritative.
- `isLocalInstanceAuthoritative()` asks "may *this* copy of the entity decide where it is?". On the server it is `!isClientAuthoritative()`. On a client it is true only when the controlling passenger is that client's own player (`Player#isLocalClientAuthoritative()` returns `isLocalPlayer()`).

`Entity#canSimulateMovement()` builds on these through `getMoveSimulationType()`, which is `MoveSimulationType.AUTHORITATIVE_SIDE` by default: only the authoritative copy simulates. Items, arrows, TNT and falling blocks return `SERVER_AND_CLIENT` (both sides simulate, the server corrects). Players return `AUTHORITATIVE_SIDE_AND_SERVER`.

So for a boat with a player in it: the rider's client is authoritative, the server is not, and other clients are not.

### Per vehicle

| Vehicle | `getControllingPassenger()` returns the player when | Where input is read | Who simulates while ridden | What the rider's client sends | What the server checks |
| --- | --- | --- | --- | --- | --- |
| Boat, raft (`AbstractBoat`) | first passenger is a `Player` | Client. `LocalPlayer#rideTick` copies the four move keys into `AbstractBoat#setInput`; `AbstractBoat#controlBoat` turns them into turn and thrust | Rider's client, in `AbstractBoat#tick` under `isLocalInstanceAuthoritative()`. The server runs the same branch only when no player steers | `ServerboundMoveVehiclePacket` every tick; `ServerboundPaddleBoatPacket` every tick; player rotation; key state on change | `handleMoveVehicle` (below). Paddles: only that the player controls an `AbstractBoat` |
| Horse, donkey, mule, camel, skeleton and zombie horse (`AbstractHorse`) | saddled and first passenger is a `Player` | Client. `AbstractHorse#getRiddenInput` reads the player's `xxa` and `zza`, which `LocalPlayer#applyInput` sets from the keys. Facing follows the player's look (`getRiddenRotation`). Jump charge is built in `LocalPlayer` and given to `onPlayerJump` | Rider's client: `LivingEntity#aiStep` → `travelRidden` → `travel`. On the server `travelRidden` sets velocity to zero instead | Move-vehicle packet every tick; `ServerboundPlayerCommandPacket` `START_RIDING_JUMP` / `STOP_RIDING_JUMP` | `handleMoveVehicle`. Jump: `canJump()` and a positive value; it only plays the sound and rearing |
| Pig, strider (`ItemSteerable`) | saddled and the player holds the steering item | Client. Forward is always on (`getRiddenInput` returns `(0, 0, 1)`); facing follows the look | Rider's client | Move-vehicle packet | `handleMoveVehicle` |
| Happy ghast (`HappyGhast`) | `isWearingBodyArmor()` (its harness), not on its "still" timeout, first passenger is a `Player` | Client: `xxa`, `zza`, look pitch, jump key | Rider's client | Move-vehicle packet | `handleMoveVehicle`; `isFlyingVehicle()` is true, so the hover check is skipped |
| Nautilus (`AbstractNautilus`) | saddled and first passenger is a `Player` | Client, as the horse | Rider's client | Move-vehicle packet, riding-jump command for the dash | `handleMoveVehicle` |
| Minecart (`AbstractMinecart`) | never (not overridden) | **Server.** `OldMinecartBehavior#moveAlongTrack` and `NewMinecartBehavior#calculatePlayerInputSpeed` read `ServerPlayer#getLastClientMoveIntent()` | **Server only.** `OldMinecartBehavior#tick` runs its physics only `if (this.level() instanceof ServerLevel)` | Nothing vehicle-specific: key state on change, rotation every tick | Nothing vehicle-specific. The input is seven booleans |
| Cushion (`Cushion`, a seat) | never | none | does not move | nothing | nothing |

Newer rideables add nothing new to the model. The happy ghast and nautilus use the horse path. The cushion is a seat fixed to a block.

### What the rider's client sends

`LocalPlayer#sendChanges`, once per client tick:

1. If the key state changed, `ServerboundPlayerInputPacket` with the `Input` record (seven booleans). This is sent whether or not the player is riding.
2. If riding: a rotation-only `ServerboundMovePlayerPacket.Rot`, every tick.
3. If the root vehicle `isLocalInstanceAuthoritative()`: `ServerboundMoveVehiclePacket`, every tick, with no dead band. It holds position, yaw, pitch and an on-ground flag. **It holds no velocity.**

On the server, `ServerGamePacketListenerImpl#handlePlayerInput` stores the keys with `ServerPlayer#setLastClientInput` and sets the shift flag. `ServerPlayer#getLastClientMoveIntent()` turns keys plus the player's yaw into a direction.

Dismounting is decided by the server. The shift key arrives in the input packet; `Player#rideTick` calls `stopRiding()` on the server when `wantsToStopRiding()` (shift) is true. The client does not dismount by itself (that was a bug, see [section 6](#6-known-failure-modes)).

Tick order on the rider's client: the level ticks the vehicle first, then its passengers (`ClientLevel#tickNonPassenger`). The player's keys are sampled in the player's own tick, so the vehicle acts on the keys of the tick before. Vanilla boats and horses have the same one-tick delay *(read, not run)*.

### What the server checks: `ServerGamePacketListenerImpl#handleMoveVehicle`

In order:

1. NaN or infinite values: the player is kicked (`multiplayer.disconnect.invalid_vehicle_movement`).
2. Ignored while a teleport is unconfirmed or the client has not finished loading. `ServerPlayer#startRiding` itself sends the player a teleport, so the first moves after mounting are dropped until the client confirms.
3. The packet is used only if the player is the vehicle's controlling passenger and the vehicle is the one seen at the last server tick (`lastVehicle`).
4. **"Moved too quickly."** The squared distance from where the vehicle stood at the start of this server tick, minus the squared length of the server's own velocity for it, must not exceed 100. The server's velocity for a client-driven vehicle is zero, so the limit is 10 blocks per server tick. The host of a singleplayer world is exempt. On failure the server sends its own position back (`ClientboundMoveVehiclePacket`) and stops.
5. **"Moved wrongly."** The server moves its copy by the claimed step with `vehicle.move(MoverType.PLAYER, …)`, which collides with blocks. If the result is more than 0.25 blocks away horizontally from the claim, the move fails. The vertical error is never counted: the guard reads `if (yDist > -0.5 || yDist < 0.5) yDist = 0.0;`, which is always true.
6. The move is rolled back (old position restored, `ClientboundMoveVehiclePacket` sent) if it failed and the old spot was free of collisions, or if the new spot collides with something the old one did not (`isEntityCollidingWithAnythingNew`). Otherwise the server snaps the vehicle to the claimed position with `absSnapTo`.
7. Fall distance and fall damage are worked out from the client's own step and its own on-ground flag (`updateFallDistanceAndCheckFallDamageForClientControlledEntity`; named `doCheckFallDamage` in 26.3).
8. **Hover check.** If the vehicle did not go down, rests on nothing and has only air around it, a counter runs. Past `getMaximumFlyingTicks` (80 ticks, stretched for low gravity) the player is kicked for flying. Skipped when the server allows flight, for `isFlyingVehicle()`, and for `isNoGravity()`. A vehicle whose `getGravity()` is below 0.00001 gets an unlimited count, and `Entity#getDefaultGravity()` is `0.0` unless overridden.

What is **not** checked: top speed below 10 blocks per tick, acceleration, turn rate, whether the surface allows that speed, or anything else about the vehicle's own rules. The on-ground flag is taken on trust.

If a client sends vehicle moves for a vehicle it does not control, the server logs "was expected to be controlling vehicle … but was not" and sends the vehicle's real position, at most once per 20 ticks unless the claim is more than a block off.

When the rider's client gets `ClientboundMoveVehiclePacket`, `ClientPacketListener#handleMoveVehicle` snaps the vehicle to it, with no smoothing, and answers with a move-vehicle packet. This snap is the rubber-band a rider sees.

## 2. What watchers see

A ridden vehicle is tracked like any other entity. Nothing special is sent because it has a rider.

- **Who tracks it.** `ChunkMap.TrackedEntity` keeps a `seenBy` set per entity. A player is in it when within the type's `clientTrackingRange` (in chunks, times 16 blocks; capped by view distance; widened to the largest range among the passengers) and the chunk is sent to that player. The rider is in the vehicle's `seenBy` set too.
- **Update rate.** `ServerEntity#sendChanges` runs every tick but sends movement only when `UpdateInterval#test` passes, the entity's `needsSync` flag is set, or its synced data is dirty. The default interval from `EntityType.Builder` is **3 ticks** (`updateInterval = 3`). No vanilla vehicle changes it: boats, minecarts and horses all use 3, with tracking range 8 or 10 chunks. `EntityType.Builder#updateInterval(int)` can lower it; display entities use 1.
- **What is sent.** A small delta packet (`ClientboundMoveEntityPacket.Pos` / `PosRot` / `Rot`) when the position changed, or a full `ClientboundEntityPositionSyncPacket` when the delta does not fit, every 400 ticks, when the on-ground state flips, or just after the entity stopped being a passenger. A position is forced every 60 ticks. Velocity goes out as `ClientboundSetEntityMotionPacket` when it changed and the type tracks deltas (the default) or `needsSync` is set.
- **Passengers.** For an entity that is a passenger, only rotation is sent. Each client places the rider on the vehicle itself every tick (`Entity#rideTick` → `positionRider`). A change of riders is sent as `ClientboundSetPassengersPacket`.
- **Smoothing on the client.** `ClientPacketListener#handleMoveEntity` calls `Entity#moveOrInterpolateTo`, which asks the entity's `InterpolationHandler`. **The default is `InterpolationHandler.NO_OP`: the entity jumps to each new position.** A class opts in by overriding `Entity#createInterpolationHandler()`:
  - `AbstractBoat` returns `LinearInterpolationHandler.create(this, 3)`: glide to the newest target over 3 ticks, starting again on each update.
  - `LivingEntity` returns `SteppedInterpolationHandler.create(this)`, with the type's update interval as the length. On the server this handler is a `SteppedInterpolationTracker`, which can record in-between positions (it does so when `Entity#syncPosition` is set, for example on a bounce) so that clients replay the path instead of cutting the corner.
  - Old-rules minecarts use the linear handler. With the `minecart_improvements` feature flag they use their own `ClientboundMoveMinecartPacket` with a list of steps.
- **The rider's client ignores these packets for its own vehicle.** `handleMoveEntity` and `handleEntityPositionSync` only update the delta base when `isLocalInstanceAuthoritative()`.

So a watcher sees a client-driven boat late by: the rider's upload, up to 3 ticks until the next update, the watcher's download, and a 3-tick glide. The server's copy of a client-driven vehicle moves only when a packet from the rider arrives, so a rider with a bad connection looks jerky to everyone *(read, not run)*.

Visual state that the position does not carry has one vanilla example: paddles. The rider's client sends `ServerboundPaddleBoatPacket` every tick, the server writes it into two synced booleans (`AbstractBoat#setPaddleState`), and the tracker sends them to all trackers, the rider included.

## 3. Base class, methods to override, Fabric hooks

### Candidate base classes

| Base | What it brings | What it costs |
| --- | --- | --- |
| `VehicleEntity` (extends `Entity`) | Punch handling: `hurtServer` adds up damage and calls `destroy` past 40, a creative player removes it at once; `destroy(ServerLevel, Item)` drops `getDropItem()` and keeps the custom name; synced hurt time, hurt direction and damage for the wobble; `ignoreExplosion` for mob explosions when mob griefing is off; portal cooldown of 10 ticks | No movement at all. Gravity is 0, step-up is 0, no friction, no interpolation. All of it is ours |
| `AbstractBoat` | The above plus buoyancy, paddles, land friction, two seats, leashing, mobs boarding by themselves | Its physics is water-first and lives in private methods (`floatBoat`, `controlBoat`, `getStatus`). `LocalPlayer` and `ClientPacketListener` treat `instanceof AbstractBoat` specially (hands busy, facing snap on mount). The map already rules out reskinned boat movement |
| `LivingEntity` or `Mob` (the horse way) | `travel` with ground friction, gravity, step height from an attribute, fluids, stepped interpolation, `travelRidden` / `tickRidden` / `getRiddenInput` / `getRiddenSpeed` hooks | Health, attributes, AI, effects, drowning, death animation, spawn rules, a living-entity renderer. It would be damaged and killed like a mob, not punched back into an item. The map already rules out reskinned horse movement |
| `Entity` | Nothing extra | Everything `VehicleEntity` gives must be rewritten. `Entity#hurtServer` is abstract |

`VehicleEntity` is the base Mojang uses for exactly the settled pattern (an item places it, a punch breaks it back into the item).

### Methods a `VehicleEntity` subclass has to deal with

Must implement (abstract):

- `getDropItem()` (from `VehicleEntity`).
- `readAdditionalSaveData(ValueInput)` and `addAdditionalSaveData(ValueOutput)`.
- `defineSynchedData(SynchedEntityData.Builder)`: call `super` first, it defines the three hurt fields.

Decides the netcode:

- `getControllingPassenger()`: return the riding `Player` for the client-simulated model, leave `null` for the server-simulated one.
- `tick()`: where the physics runs. The boat's shape is: `super.tick()`, then `if (isLocalInstanceAuthoritative()) { …physics…; move(MoverType.SELF, getDeltaMovement()); } else { setDeltaMovement(Vec3.ZERO); }`. In a development run, `Entity#move` with `MoverType.SELF` throws if the copy is not allowed to simulate.
- `createInterpolationHandler()`: without it, watchers see the vehicle jump every update.
- `getMoveSimulationType()`: only if both sides should simulate.
- The update interval and tracking range are set on the `EntityType.Builder`, not on the class.

Movement feel, all defaulting to "nothing":

- `getDefaultGravity()` (default `0.0`) and `applyGravity()`.
- `maxUpStep()` (default `0.0`: a plain entity cannot climb a slab).
- `getAirDrag()`, block friction (the boat reads `Block#getFriction` itself in `getGroundFriction`).
- `checkFallDamage(boolean, BlockState, BlockPos)`: the default passes a fall on to the passengers (see section 4).
- `isPushedByFluid()` (default true), `getMovementEmission()` for step sounds and vibrations.

Riding:

- `interact(Player, InteractionHand, Vec3)`: the boat calls `player.startRiding(this)` on the server only and returns `SUCCESS` or `PASS`.
- `canAddPassenger(Entity)`: the default allows one passenger, which is the single-rider rule.
- `getPassengerAttachmentPoint(…)` or `EntityType.Builder#passengerAttachments(…)` for the seat; `positionRider(Entity, MoveFunction)` to turn the rider with the vehicle; `onPassengerTurned(Entity)` to clamp the rider's head.
- `getDismountLocationForPassenger(LivingEntity)`: the default puts the rider on top of the vehicle's box.
- `addPassenger` / `removePassenger`: the place to hand state over when the rider changes.

Being hit and touched:

- `isPickable()` must return true or the entity cannot be punched or clicked (default false).
- `canBeCollidedWith(Entity)` (solid like a boat, default false), `isPushable()`, `canCollideWith(Entity)`, `push(Entity)`.
- `getPickResult()` for pick-block; `blocksBuilding` field to stop block placement inside it.

### Reading input from our own class

- Vanilla feeds the boat through a hard-coded `instanceof AbstractBoat` in `LocalPlayer#rideTick`. A custom class does not get that call.
- Common code (`src/main`) can read what the horse reads: the controlling player's public `xxa`, `zza` and `isJumping()`, which `LocalPlayer#applyInput` fills on the rider's client. `applyInput` passes the move vector through `modifyInput` first, so sneaking and item use scale it. These fields are **not** filled on the server.
- Client code (`src/client`) can read the raw keys from `LocalPlayer.input.keyPresses` (an `Input` record) and hand them to the entity, for example from a client tick event.
- Server code can read `ServerPlayer#getLastClientInput()` and `getLastClientMoveIntent()`.
- A key that is not one of the seven (a brake, a bell) needs its own `KeyMapping` and its own payload.

### Fabric API hooks

There is no vehicle, mount, passenger or movement-input API in Fabric API 0.169.3+26.4. A search of the whole repo for these words finds only `AbstractBoatMixin` (lets custom fluids float boats) and the minecart comparator registry. None is needed: every switch above is a method on our own class, so the vehicle path needs no mixin.

What does exist and may be used around it:

| API | Use |
| --- | --- |
| `PlayerLookup.tracking(Entity)` | The players tracking an entity, for sending a clientbound payload to watchers |
| `EntityTrackingEvents.START_TRACKING` / `STOP_TRACKING` | Fires after the spawn packet went to a player; the place to send state that is not in synced data |
| `ServerPlayNetworking`, `ClientPlayNetworking`, `PayloadTypeRegistry` | Custom payloads (section 5) |
| `ClientTickEvents.START_CLIENT_TICK` / `END_CLIENT_TICK` | Client-side sampling of keys |
| `KeyMappingHelper.registerKeyMapping(KeyMapping, KeyMappingContext)` | Extra keys; `KeyMappingContext.IN_GAME` avoids clashes with screen keys |
| `UseEntityCallback`, `AttackEntityCallback` | Not needed for our own entity (override `interact` / `hurtServer`) |
| `ServerEntityEvents.ENTITY_LOAD` / `ENTITY_UNLOAD`, `ServerEntityLevelChangeEvents.AFTER_ENTITY_CHANGE_LEVEL` | Lifecycle, if needed |
| `FabricEntityType.Builder#alwaysUpdateVelocity(boolean)` | Fabric's extra on `EntityType.Builder` |
| `FabricEntityDataRegistry.register(Identifier, EntityDataSerializer)` | Only for a synced-data type vanilla lacks |
| `AttachmentRegistry` with `Builder#syncWith(StreamCodec, AttachmentSyncPredicate)` and `persistent(Codec)` | Synced, saved data on entities we do not own. Our own entity can use plain fields and synced data instead |
| `GameTestHelper#makeMockPlayer` / `makeMockServerPlayer` (vanilla) | Mock players override `isClientAuthoritative()` to `false`, so a vehicle they "control" is simulated by the server in a game test |
| `TestInput#holdKey` / `pressKey` (Fabric client game test API) | Driving real keys in a client game test |

## 4. What comes without extra code, and what does not

For a `VehicleEntity` subclass. "Free" means the base classes do it; it does not mean it has been seen working for a fast ground vehicle.

| Case | Free? | What the code does |
| --- | --- | --- |
| **Saving** | Free | `Entity#saveWithoutId` writes position, `Motion`, rotation, fall distance, fire, custom name and non-player passengers, then calls `addAdditionalSaveData`. Our own fields are ours to write |
| **Rider logout** | Free | `PlayerList#remove`: if the root vehicle has exactly one player passenger, it is taken out of the world with the player (`RemovalReason.UNLOADED_WITH_PLAYER`) and stored in the player's data under `RootVehicle` (`ServerPlayer#saveParentVehicle`). `loadAndSpawnParentVehicle` puts it back and remounts at login. Watchers see the Bicycle vanish with its rider |
| **Chunk unload with a rider** | Free | A vehicle with exactly one player passenger is not saved with the chunk (`Entity#shouldBeSaved` is false); it travels with the player. A rider keeps the chunk around them loaded, so in practice this case is the logout case (chunk loading by players was not traced in the source) |
| **Portals** | Free | A vehicle with passengers may use a portal (`canUsePortal`, `handlePortal`). `teleportCrossDimension` ejects the passengers, sends each through, makes a new vehicle with `restoreFrom` (a save and load, so unsaved fields are lost), and remounts them. `VehicleEntity#getDimensionChangingDelay` is 10 ticks |
| **Pistons** | Free | `PistonMovingBlockEntity#moveEntityByPiston` calls `entity.move(MoverType.PISTON, …)`. Piston moves are allowed on both sides whatever the authority (`MoverType#isServerAndClientSimulated`) |
| **Fire, lava, void** | Free | `Entity#baseTick` burns and damages it; `lavaHurt` deals 4 per call, which `VehicleEntity#hurtServer` turns into break-and-drop; `onBelowWorld` discards it |
| **Explosion damage** | Free | Goes through `hurtServer`, so enough damage breaks it into the item. `shouldSourceDestroy` can force that |
| **Punch to break** | Free | `VehicleEntity#hurtServer` and `destroy`, if `isPickable()` returns true |
| **Water** | Half | `baseTick` → `updateFluidInteraction` tracks fluids and applies currents to the velocity (`isPushedByFluid`). Sinking, floating, slowing down or throwing the rider off under water (the boat's `outOfControlTicks`) are not there |
| **Falls** | Not as wanted | Fall distance is tracked. On landing, `Block#fallOn` → `Entity#causeFallDamage` → `propagateFallToPassengers` hurts the **rider** by the vehicle's fall distance. The boat overrides `checkFallDamage` to only reset the distance. For a client-driven vehicle the distance comes from the client's own claims |
| **Gravity, friction, step-up, slopes** | No | Defaults are zero. `Entity#move` gives block collision and nothing else |
| **Collisions with mobs** | Half | `canBeCollidedWith`, `isPushable` and `push(Entity)` exist but default to "not solid". The boat pushes neighbours from its own loop in `tick`; a plain entity does not look for neighbours at all. `Entity#push(Entity)` never pushes an entity that has a passenger |
| **Being pushed** (explosions, knockback, wind) | No, in the client-simulated model | `Entity#push` changes the **server's** velocity and sets `needsSync`. The tracker then sends `ClientboundSetEntityMotionPacket`, and `Entity#lerpMotion` on the rider's client **overwrites** the client's velocity with it. A boat-style `tick` zeroes the server's velocity on the next tick, and that zero is sent as well *(read, not run)*. Mojang calls ridden vehicles not being pushed by wind charges "works as intended" (MC-266721) |
| **Momentum when the rider gets off** | No, in the client-simulated model | The server's velocity is zero while a player drives, and the move packet carries none. The server does know the last step (`Entity#getKnownMovement()` returns the controlling player's known movement), but nothing copies it into the vehicle *(read, not run)* |
| **Smooth view for watchers** | No | `createInterpolationHandler()` must be overridden |
| **Mount, dismount, seat** | Half | `startRiding`, the passenger packets and the shift-to-leave rule are free. The seat point, rider facing and dismount spot are ours |
| **Mobs riding it** | Off by default | Nothing boards by itself unless we write the boat's boarding loop. Matches "single rider only" |

## 5. Synced data, payloads and the protocol version

### Synced entity data

Checked against `SynchedEntityData` in 26.4 and the Fabric docs page `develop/entities/first-entity.md` (its example builds on 26.3).

- Declare one accessor per field as a static constant in the entity class: `SynchedEntityData.defineId(BicycleEntity.class, EntityDataSerializers.FLOAT)`. The class passed must be the declaring class. Ids are handed out per class in order, 254 at most.
- Give each a default in `defineSynchedData(SynchedEntityData.Builder)` with `builder.define(ACCESSOR, value)`, after `super.defineSynchedData(builder)`.
- Read with `this.entityData.get(…)`, write with `this.entityData.set(…)`. Only server-side writes travel. React on any side in `onSyncedDataUpdated(EntityDataAccessor<?>)`.
- Dirty values go to all trackers when the tracker next sends (`ServerEntity#sendDirtyEntityData`), and a new tracker gets all non-default values with the spawn bundle (`ServerEntity#sendPairingData`). Dirty data makes the tracker send that tick, without waiting for the update interval.
- Built-in serializers include `BYTE`, `INT`, `LONG`, `FLOAT`, `BOOLEAN`, `STRING`, `ITEM_STACK`, `BLOCK_POS`, `DIRECTION`, `VECTOR3`, `QUATERNION` and `OPTIONAL_UNSIGNED_INT`. A custom one must go through `FabricEntityDataRegistry.register`, not vanilla's `EntityDataSerializers.registerSerializer`, whose integer ids can differ between client and server.
- Synced data is not saved. Saving is `addAdditionalSaveData` / `readAdditionalSaveData`, now with `ValueOutput` / `ValueInput` instead of raw NBT.

### Custom payloads

Checked against `fabric-networking-api-v1` 6.4.9 and the docs page `develop/networking.md`.

- A payload is a record that implements `CustomPacketPayload`, with a `CustomPacketPayload.Type<T>` built from an `Identifier`, a `StreamCodec<RegistryFriendlyByteBuf, T>` (for example `StreamCodec.composite(ByteBufCodecs.INT, …)`), and `type()` returning the type.
- Register the type on **both** sides in common init, before any receiver: `PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC)` for client to server, `PayloadTypeRegistry.clientboundPlay().register(TYPE, CODEC)` for server to client. Older names for these methods (`playC2S`, `playS2C`) are gone.
- Receive on the server: `ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> …)`. The handler runs on the server thread; `context.player()` is the sender.
- Receive on the client (in `src/client`): `ClientPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) -> …)`.
- Send: `ClientPlayNetworking.send(payload)`; `ServerPlayNetworking.send(player, payload)`, usually looped over `PlayerLookup.tracking(entity)`.
- `register` has an overload with a decode predicate, and `registerLarge` for payloads past the vanilla size limit. Neither is needed for a few floats.

### Mod protocol version

Checked against `fabric-mod-protocol-api-v1` 1.0.5 (its README, `package-info.java`, `ModProtocolLocator`, `ModProtocolManager`). New in Fabric API 0.167.0, announced in Fabric's 26.4 post. The package is marked `@ApiStatus.Experimental`. The Fabric docs do not cover it yet.

- It is declared in `fabric.mod.json` under `custom`, key `fabric:mod_protocol_v1`.
- **The value is not a bare number.** It is a version predicate in the same form as dependency ranges, matched against the other side's protocol version, which defaults to the mod's own version:

  ```json
  "custom": { "fabric:mod_protocol_v1": "1.2.x" }
  ```

  The short form uses the id `mod:<modid>` and requires a match on both client and server.
- The long form is an object with optional `id`, `name`, `version`, `require`, `require_client`, `require_server`. Setting `version` gives the protocol its own version, apart from the mod's. An array of such objects declares several protocols.
- The check runs in the configuration phase, before registry sync (`ModProtocolInit`). A client that lacks the protocol channel is disconnected when any protocol is required of clients (`ModProtocolManager#setupClient`); a client with a mismatch disconnects itself with a "mismatched protocols" screen. The server list shows "Incompatible mods".
- `RemoteModVersionLookup.getRemoteVersion(player, protocolId)` reads the other side's version at run time. `ModProtocolRegistry` registers protocols in code.

## 6. Known failure modes

Bug reports are from Mojang's tracker. The tracker's own pages need JavaScript, so they were read through the mirror at `mojira.dev/<key>`.

**Rubber-banding**

- *The server and the rider's client disagree about a collision.* The server replays each step with its own collision and resets the vehicle when the results differ by more than 0.25 blocks. [MC-100830](https://bugs.mojang.com/browse/MC-100830): horses stuttered and logged "moved wrongly!" when climbing stairs and blocks, from 1.9.2 until fixed in 24w45a, more than eight years. [MC-261932](https://bugs.mojang.com/browse/MC-261932) is the same seen as log spam, about 155 warnings in 8 seconds. Any place where our step-up, slope or edge handling gives a slightly different answer on the server will do this.
- *The reset is a hard snap.* `ClientPacketListener#handleMoveVehicle` cancels interpolation and snaps.
- *Server-simulated vehicles follow the server's tick rate.* [MC-27068](https://bugs.mojang.com/browse/MC-27068) (1.6, closed as a duplicate of MC-14946): when horses were moved by the server, a slow server made them slow down and teleport. The reporter asked for client-side movement checked by the server, which is what the game does today.

**Cheating**

- The check in section 1 lets a modified client move a vehicle at up to 10 blocks per tick, through any path that does not hit a block, and claim it is on the ground to skip fall damage. Speed, acceleration and turn limits are checked nowhere *(from the source; no bug report)*.
- The hover check has cut the other way: honest players were kicked for flying on vehicles. [MC-83938](https://bugs.mojang.com/browse/MC-83938) (standing on boats and shulkers, fixed in 15w49a and again in 22w03a). A Bicycle that jumps or rides off a ledge meets this check; falling does not count, level or rising flight with only air around does.

**Desync on dismount and mount**

- [MC-241807](https://bugs.mojang.com/browse/MC-241807), **open**: leaving a boat that is moving or falling leaves the boat in different places on client and server; the boat passes through blocks on the client and snaps back, and only a relog fixes some cases. Listed up to 22w15a; not re-tested on 26.4. This is the hand-over of authority from client to server with no velocity handed over.
- [MC-202202](https://bugs.mojang.com/browse/MC-202202) and [MC-212291](https://bugs.mojang.com/browse/MC-212291), fixed in 21w03a and 21w05a: for a while the client could dismount by itself, so the server still had the player seated while the player walked away. The fix was to let only the server decide. A mod must not dismount on the client alone.
- After mounting, vehicle moves are dropped until the client confirms the teleport the server sends on `startRiding` (section 1, step 2) *(read, not run)*.

**Pushes that do not arrive**

- [MC-266721](https://bugs.mojang.com/browse/MC-266721), closed as *works as intended*: wind charges do not push rideable mobs, boats or minecarts with a rider.
- [MC-164558](https://bugs.mojang.com/browse/MC-164558): mobs ridden by players very rarely got vertical knockback. Open from 1.14.4 and fixed only in 26.4 Snapshot 8.
- Both follow from the server's velocity for a client-driven vehicle being a value the driver's client does not use (section 4).

**What watchers see**

- With the default handler the vehicle jumps every 3 ticks. With a handler it glides, late by the update interval plus the glide.
- Anything that lives only on the rider's client (lean, pedalling, wheel spin) is unseen by others unless it is sent, or worked out by each client from the motion it sees.

## 7. Netcode options this leaves for the Bicycle

The choice is for the decision session. The facts for each:

### A. Client-simulated (the boat and horse way)

`getControllingPassenger()` returns the rider. The physics runs in `tick()` on the rider's client. Vanilla's move-vehicle packet carries the result.

For:

- The rider feels no delay at any ping. Input acts on the next client tick.
- It is the model of every vanilla vehicle a player steers, so the packets, the server check, the tracker and the passenger handling are all vanilla paths.
- No custom payload is needed to move. The physics can sit in one plain-value module, as `docs/agents/minecraft.md` asks.
- Server game tests still reach the physics: mock players are not client-authoritative, so the server simulates a vehicle they ride.
- The rider is not tied to the server's tick rate (MC-27068).

Against:

- The server trusts the client on speed and steering. `docs/agents/minecraft.md` says gameplay state changes on the server and every client claim is checked; a rule check for the Bicycle (top speed, acceleration) would be ours to add on top of `handleMoveVehicle`, likely in the entity's server tick, using `getKnownMovement()`.
- The server has no velocity for the Bicycle while it is ridden. Momentum at dismount, and pushes from explosions and knockback, each need their own hand-over code, and the vanilla record here is poor (MC-241807 open, MC-266721 works as intended, MC-164558 took years).
- Any collision or step-up difference between client and server shows as a snap back (MC-100830).
- State that others should see and that position does not carry needs either a small serverbound payload into synced data (the paddle pattern) or to be derived on each client.

### B. Server-simulated, no prediction (the minecart way)

`getControllingPassenger()` stays `null`. The server runs the physics from `ServerPlayer#getLastClientInput()` and the player's rotation. Every client, the rider's too, plays back tracker updates.

For:

- Full server authority with no extra checks. Nothing to cheat with but seven key flags.
- One copy of velocity, on the server: momentum at dismount, pushes, pistons, portals and saving all work on the same state.
- No custom payload is needed for the seven vanilla keys. Server game tests cover the real code path.
- Everyone sees the same thing.

Against:

- The rider sees the result of a key press only after: upload, the server tick, up to 3 ticks until the next update (1 if we set `updateInterval(1)`), download, and the glide. The camera rides an interpolated entity. For a vehicle whose point is steering feel, this is the model Mojang left for horses.
- Riding follows the server's tick rate.
- Key state is sent only when it changes and has no tick number, so short taps can land on a different server tick than on the client.
- The only vanilla example has no steering.

### C. Server-simulated with prediction on the rider's client

Both sides run the same physics. The rider's client acts on input at once and corrects itself against the server's state. Not in vanilla for any vehicle.

For:

- Server authority and an instant feel together.
- Velocity lives on the server, as in B.

Against:

- Vanilla gives only the switches (`getMoveSimulationType()`, `isClientAuthoritative()`, `isLocalClientAuthoritative()` are overridable). It gives no input numbering, no replay of inputs after a correction, and no smoothing of corrections. All of that is ours: a serverbound input payload with a sequence number, a clientbound state payload that names the last input used, and a replay buffer on the client.
- Vanilla's own packets work against it and must be handled case by case: the tracker's position packets are applied to any copy that is not locally authoritative; a locally authoritative copy makes `LocalPlayer` send move-vehicle packets, which the server answers with "was expected to be controlling vehicle … but was not" and a position reset when the player is not the controlling passenger *(read, not run)*.
- Both sides must compute the same result from the same input. Other entities, block changes and anything the client has not heard of yet break that, and each miss is a visible correction.
- By far the most code and the most ways to desync, for one developer and one vehicle.

### A with a server rule check

A narrower form of A: keep the client-simulated path and add a server-side check of each tick's step against the physics module's limits, plus explicit hand-over of velocity at dismount. It closes the cheating gap without prediction. It does not remove the snap-back risk; a stricter server check raises it.

## 8. Open questions

1. **How much delay does option B have in practice?** The parts are known but the sum has not been felt. A throwaway vehicle with `updateInterval(1)` and a linear handler, ridden at 50, 100 and 200 ms of added ping, would answer it.
2. **How strict a server speed check can option A carry before honest riders snap back?** Depends on the Bicycle's top speed, lag spikes and the 0.25-block tolerance.
3. **What happens to a moving Bicycle at dismount?** Coast on from the last known step, or stop. Under A this needs code either way.
4. **Should explosions and knockback move a ridden Bicycle?** Vanilla's answer for ridden vehicles is mostly "no".
5. **Does the rider take fall damage through the Bicycle, and does the Bicycle?** The default passes it to the rider; the boat cancels it.
6. **Which visual state is synced and which is derived** (wheel speed, pedalling, lean)? Already on the map; the paddle pattern is the vanilla precedent for "synced".
7. **Update interval and tracking range for the entity type.** 3 ticks and 10 chunks are the boat's values; 1 tick costs more packets per watcher per Bicycle.
8. **Is the mod protocol version the mod's version or its own number?** The short form ties it to the mod version, so every release needs the predicate checked. The long form with its own `version` moves only when the wire format moves.
9. **Is the experimental status of the mod protocol API acceptable** for the "mismatches refused at join" rule, and what does a client with the mod see on a server without it? Not checked here.
10. **Hover kicks.** Does a Bicycle in the air (a jump, a ramp) trip "floating a vehicle too long" on a server with flight off? Depends on the gravity value and time in the air.

## Not verified

- Nothing here was run in a game. All behaviour is from reading 26.4's decompiled source, the Fabric API source, and bug reports.
- Bug reports were read through the `mojira.dev` mirror, not on `bugs.mojang.com` itself.
- MC-241807 is open but its newest listed version is 22w15a. Whether it still happens on 26.4 is unknown.
- The delay figures for watchers and for option B are sums of the parts found in the code, not measurements.
- The mod protocol API's behaviour was read from its source and README, not tested with mismatched pairs.
- The NeoForge porting primer for 26.4, which Fabric's post links for the full list of vanilla changes, was not read.

## Where the classes are

Paths are inside the sources jars that `genSources` makes for 26.4 (`minecraft-common-…-26.4-sources.jar` and `minecraft-clientOnly-…-26.4-sources.jar`).

| Class | Path |
| --- | --- |
| `Entity`, `LivingEntity`, `Mob` | `net/minecraft/world/entity/` |
| `MoveSimulationType`, `MoverType`, `UpdateInterval` | `net/minecraft/world/entity/` |
| `InterpolationHandler`, `AbstractInterpolationHandler`, `LinearInterpolationHandler`, `SteppedInterpolationHandler`, `SteppedInterpolationTracker`, `InterpolationTracker`, `PositionPath`, `PositionStep` | `net/minecraft/world/entity/` |
| `EntityType` (and its `Builder`), `EntityTypes` | `net/minecraft/world/entity/` |
| `PlayerRideable`, `PlayerRideableJumping`, `ItemSteerable`, `ItemBasedSteering` | `net/minecraft/world/entity/` |
| `VehicleEntity`, `DismountHelper` | `net/minecraft/world/entity/vehicle/` |
| `AbstractBoat` | `net/minecraft/world/entity/vehicle/boat/AbstractBoat.java` |
| `AbstractMinecart`, `Minecart`, `OldMinecartBehavior`, `NewMinecartBehavior` | `net/minecraft/world/entity/vehicle/minecart/` |
| `AbstractHorse` | `net/minecraft/world/entity/animal/equine/AbstractHorse.java` |
| `Camel` | `net/minecraft/world/entity/animal/camel/Camel.java` |
| `Pig` | `net/minecraft/world/entity/animal/pig/Pig.java` |
| `Strider` | `net/minecraft/world/entity/monster/Strider.java` |
| `HappyGhast` | `net/minecraft/world/entity/animal/happyghast/HappyGhast.java` |
| `AbstractNautilus` | `net/minecraft/world/entity/animal/nautilus/AbstractNautilus.java` |
| `Cushion` | `net/minecraft/world/entity/decoration/Cushion.java` |
| `Player`, `Input` | `net/minecraft/world/entity/player/` |
| `ServerPlayer`, `ServerEntity`, `ChunkMap` (with `TrackedEntity`), `ServerLevel` | `net/minecraft/server/level/` |
| `ServerGamePacketListenerImpl` | `net/minecraft/server/network/ServerGamePacketListenerImpl.java` |
| `PlayerList` | `net/minecraft/server/players/PlayerList.java` |
| `ServerboundMoveVehiclePacket`, `ServerboundPlayerInputPacket`, `ServerboundPaddleBoatPacket`, `ServerboundPlayerCommandPacket`, `ClientboundMoveVehiclePacket`, `ClientboundMoveEntityPacket`, `ClientboundEntityPositionSyncPacket`, `ClientboundSetEntityMotionPacket`, `ClientboundSetPassengersPacket`, `ClientboundMoveMinecartPacket`, `VecDeltaCodec` | `net/minecraft/network/protocol/game/` |
| `SynchedEntityData`, `EntityDataSerializers`, `EntityDataAccessor` | `net/minecraft/network/syncher/` |
| `PistonMovingBlockEntity` | `net/minecraft/world/level/block/piston/PistonMovingBlockEntity.java` |
| `GameTestHelper` | `net/minecraft/gametest/framework/GameTestHelper.java` |
| `LocalPlayer`, `ClientInput`, `KeyboardInput` (client) | `net/minecraft/client/player/` |
| `ClientPacketListener`, `ClientLevel` (client) | `net/minecraft/client/multiplayer/` |

Fabric API, branch `26.4`:

| Class or file | Path |
| --- | --- |
| `PayloadTypeRegistry`, `ServerPlayNetworking`, `PlayerLookup`, `EntityTrackingEvents` | `fabric-networking-api-v1/src/main/java/net/fabricmc/fabric/api/networking/v1/` |
| `ClientPlayNetworking` | `fabric-networking-api-v1/src/client/java/net/fabricmc/fabric/api/client/networking/v1/` |
| Mod protocol README, `package-info.java`, `RemoteModVersionLookup`, `ModProtocolRegistry` | `fabric-mod-protocol-api-v1/` (`README.md`, `src/main/java/net/fabricmc/fabric/api/modprotocol/v1/`) |
| `ModProtocolLocator`, `ModProtocolManager`, `ModProtocolInit` | `fabric-mod-protocol-api-v1/src/main/java/net/fabricmc/fabric/impl/modprotocol/` |
| `FabricEntityType`, `FabricEntityDataRegistry` | `fabric-object-builder-api-v1/src/main/java/net/fabricmc/fabric/api/object/builder/v1/entity/` |
| `AttachmentRegistry`, `AttachmentSyncPredicate` | `fabric-data-attachment-api-v1/src/main/java/net/fabricmc/fabric/api/attachment/v1/` |
| `KeyMappingHelper`, `KeyMappingContext` | `fabric-key-mapping-api-v1/src/client/java/net/fabricmc/fabric/api/client/keymapping/v1/` |
| `ServerEntityEvents`, `ClientTickEvents` | `fabric-lifecycle-events-v1/src/` (`main/…/event/lifecycle/v1/`, `client/…/client/event/lifecycle/v1/`) |
| `TestInput` | `fabric-client-gametest-api-v1/src/client/java/net/fabricmc/fabric/api/client/gametest/v1/TestInput.java` |
| `AbstractBoatMixin` | `fabric-block-api-v1/src/main/java/net/fabricmc/fabric/mixin/block/fluid/AbstractBoatMixin.java` |

Other sources:

- Mojang version manifest: <https://piston-meta.mojang.com/mc/game/version_manifest_v2.json>
- Fabric's 26.4 post: `FabricMC/fabricmc.net`, `_posts/2026-12-08-264.md`
- Fabric docs: `FabricMC/fabric-docs`, `develop/networking.md`, `develop/entities/first-entity.md`, and `reference/latest/src/…/networking/basic/`
- Mojang bug tracker: MC-27068, MC-83938, MC-100830, MC-164558, MC-202202, MC-212291, MC-241807, MC-261932, MC-266721 at `https://bugs.mojang.com/browse/<key>`
