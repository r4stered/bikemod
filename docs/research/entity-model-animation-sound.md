# Entity model, animation and sound: the vanilla pipeline

Research for issue #10. Checked on 2026-12-10.

## Summary

- **Vanilla plus Fabric API is enough. No library mod is forced.** The Bicycle's model, its
  animation, its item, its generated resource files and its sounds can all be built with
  classes the game already has, plus a few Fabric API calls.
- The model is written in Java (`MeshDefinition`, `PartDefinition`, `CubeListBuilder`), drawn
  by an `EntityRenderer` that copies what it needs into a render state, and animated by
  setting `ModelPart` angles in `Model.setupAnim`. The boat's paddles are the model case.
- Wheels, cranks, handlebars and lean are plain numbers on the render state. No keyframes
  are needed, though the keyframe classes exist.
- **The seat needs no mixin. A custom rider pose does.** Where the player sits and where the
  body faces are set by the vehicle. The sitting pose itself is hard-coded in
  `HumanoidModel.setupAnim`. Hands on the bars and legs that pedal need one client mixin at
  the tail of that method. Leaning the rider's body with the Bicycle needs a second one.
  GeckoLib does not remove this: its own hook for vanilla models is the same mixin.
- The item icon is a flat sprite like the boat's by default. A 3D item is possible with a
  special model renderer that reuses the entity model.
- Fabric has a datagen provider for every file type the ticket lists, sounds included. No
  provider makes the `.png` or `.ogg` files themselves.
- A looping sound that follows speed is a small subclass of `AbstractTickableSoundInstance`,
  copied from the minecart's. The mod must start it itself: vanilla's start points are
  hard-coded to its own entities.

## Versions and sources

| What | Version | How it was read |
| --- | --- | --- |
| Minecraft | **26.4** (released 2026-12-08, the latest release in Mojang's version manifest on 2026-12-10) | `./gradlew genSources` (Loom 1.19.7, Vineflower) in a scratch copy of `FabricMC/fabric-example-mod` |
| Minecraft | 26.3 | The same, on the example mod's `26.3` branch (commit `2ae3675a`). Read first, then every class cited here was diffed against 26.4 |
| Fabric API | **0.169.3+26.4** (`FabricMC/fabric` branch `26.4`, commit `f3bf805d`, 2026-12-09) | Source |
| Fabric API | 0.169.0+26.3 (branch `26.3`, commit `45a89ffc`) | Source, diffed against 26.4 |
| Fabric Loader | 0.20.1 | Fabric meta |
| Loom | 1.19.7 (`1.19-SNAPSHOT`), source read on branch `dev/1.19` | |
| Gradle | 9.8.2 | Example mod's wrapper |
| Fabric docs | `FabricMC/fabric-docs` commit `961763eb` (2026-12-02). It targets **26.3**; nothing for 26.4 yet | Source |
| GeckoLib | 5.5.7 for 26.3 (`bernie-g/geckolib` branch `26.3`). For 26.4 only `5.6-alpha-1` exists, published on Modrinth 2026-12-10 | Source, Modrinth API |

All names below are the **26.4** names. mcsrc.dev and minecraft.wiki were not used.

How paths are written:

- `[client]` is `net/minecraft/client/` in the decompiled client-only sources.
- `[common]` is `net/minecraft/` in the decompiled common sources.
- `[fabric]` is a path in `FabricMC/fabric`, branch `26.4`.

### What changed from 26.3 to 26.4 in this area

Most tutorials and the Fabric docs still show the 26.3 form. These are the differences that
touch this ticket. Source: diff of the two decompiled trees, and Fabric's post
[Fabric for Minecraft 26.4](https://github.com/FabricMC/fabricmc.net/blob/main/_posts/2026-12-08-264.md).

| 26.3 | 26.4 |
| --- | --- |
| `EntityRenderers.register(type, provider)` | `EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, type, provider)` |
| Fabric's `EntityRendererRegistry` (deprecated) | Removed |
| `SpecialModelRenderers.ID_MAPPER.put(id, codec)` | `Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, id, codec)` |
| `AvatarRenderer.renderRightHand` / `renderLeftHand` | `submitRightHand` / `submitLeftHand` |
| `RidingEntitySoundInstance(Player, Entity, ...)` | `RidingEntitySoundInstance(LocalPlayer, int ridingSoundId, Entity, ...)` |
| `new BoatItem(entityType, properties)` | `new BoatItem(properties)`; the entity type is set with `Item.Properties.spawns(type)` |
| `net.minecraft.client.renderer.RenderPipelines` | `net.minecraft.client.renderer.pipeline.RenderPipelines` |

Nothing else cited in this file changed in a way that matters (the rest of the diff is
`Mth.clamp` becoming `Math.clamp`, Guava lists becoming `ArrayList`, and new mobs).

One build note found on the way: Loom 1.19.7 will not load on a Java 21 Gradle daemon
("Dependency requires at least JVM runtime version 25"). The Gradle daemon itself must run on
Java 25.

## 1. Model and renderer registration

### The pieces

- **The mesh is built in code.** A static method makes a `MeshDefinition`, takes
  `mesh.getRoot()`, adds named parts with
  `addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d), PartPose...)`
  and returns `LayerDefinition.create(mesh, textureWidth, textureHeight)`.
  `addOrReplaceChild` returns the new `PartDefinition`, so parts nest. The vanilla example is
  `BoatModel.createBoatModel()`.
  (`[client] model/object/boat/BoatModel.java`, `[client] model/geom/builders/PartDefinition.java`,
  `MeshDefinition.java`, `CubeListBuilder.java`, `LayerDefinition.java`, `[client] model/geom/PartPose.java`)
- **A layer id names the mesh.** `ModelLayerLocation(Identifier model, String layer)`.
  Vanilla keeps its own in a private map; a mod adds one with Fabric's
  `ModelLayerRegistry.registerModelLayer(ModelLayerLocation, TexturedLayerDefinitionProvider)`.
  (`[client] model/geom/ModelLayerLocation.java`,
  `[fabric] fabric-rendering-v1/src/client/java/net/fabricmc/fabric/api/client/rendering/v1/ModelLayerRegistry.java`)
- **The model class** extends `EntityModel<S extends EntityRenderState>`. Its constructor takes
  the baked root `ModelPart` and looks parts up with `root.getChild("name")`. The one-argument
  `EntityModel` constructor picks `RenderTypes::entityCutout`.
  (`[client] model/EntityModel.java`, `[client] model/Model.java`, `[client] model/geom/ModelPart.java`)
- **The render state** is a plain class with public fields that extends `EntityRenderState`.
  The base class already carries `x`, `y`, `z`, `ageInTicks`, `lightCoords`, `outlineColor`.
  (`[client] renderer/entity/state/EntityRenderState.java`, `BoatRenderState.java`)
- **The renderer** extends `EntityRenderer<T extends Entity, S extends EntityRenderState>` and
  overrides three methods (`[client] renderer/entity/EntityRenderer.java`):
  - `S createRenderState()`. Called once per entity per frame: the final
    `createRenderState(T entity, float partialTicks)` makes a new state, then calls
    `extractRenderState`.
  - `void extractRenderState(T entity, S state, float partialTicks)`. The only place the
    renderer may read the entity.
  - `void submit(S state, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, CameraRenderState camera)`.
    It queues the model with
    `submitNodeCollector.submitModel(model, state, poseStack, texture, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor)`
    (`[client] renderer/OrderedSubmitNodeCollector.java`).
  The model case is `AbstractBoatRenderer` (`[client] renderer/entity/AbstractBoatRenderer.java`).
  It sets `this.shadowRadius` in its constructor.
- **Registration** in the client initializer. `EntityRenderers.register` is a vanilla method;
  Fabric's transitive class tweaker makes it callable
  (`[fabric] fabric-transitive-access-wideners-v1/src/main/resources/fabric-transitive-access-wideners-v1.classtweaker`).
  In 26.4 its first argument is the client registry
  (`[client] renderer/entity/EntityRenderers.java`, `[client] core/registries/BuiltInClientRegistries.java`).
  It stores the provider under the entity type's own id, so the entity type must be
  registered first.

### One thing to know about `setupAnim`

`submitModel` only queues the model. The pose is worked out later: when the queue is drawn,
`ModelFeatureRenderer.prepareModel` calls `model.setupAnim(submit.state())` and then draws
(`[client] renderer/feature/ModelFeatureRenderer.java`). So:

- Everything the pose depends on must be a field of the render state.
- Changing a `ModelPart` inside `submit` does nothing lasting. One model object is shared by
  every Bicycle on screen, and `setupAnim` runs again for each before it is drawn.

### Render type

`entityCutout` does **not** cull back faces; `entityCutoutCull` does
(`EntityRenderPipelineVariant.CUTOUT` has `hasBackFaceCulling` false, `CUTOUT_CULL` true:
`[client] renderer/pipeline/variant/EntityRenderPipelineVariant.java`,
`[client] renderer/rendertype/RenderTypes.java`). The default suits flat parts seen from both
sides, such as a wheel drawn as a thin slab with see-through gaps between spokes.

### Code shape

Not compiled. Names of our own classes are suggestions.

```java
// src/client: BicycleModel.java
public class BicycleModel extends EntityModel<BicycleRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            Identifier.fromNamespaceAndPath("bikemod", "bicycle"), "main");

    private final ModelPart fork;        // turns with the handlebars
    private final ModelPart frontWheel;  // child of fork
    private final ModelPart rearWheel;
    private final ModelPart crank;       // pedals are its children

    public BicycleModel(ModelPart root) {
        super(root);                     // RenderTypes::entityCutout
        this.fork = root.getChild("fork");
        this.frontWheel = this.fork.getChild("front_wheel");
        this.rearWheel = root.getChild("rear_wheel");
        this.crank = root.getChild("crank");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("frame",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1, -8, -10, 2, 2, 20), PartPose.ZERO);
        PartDefinition fork = root.addOrReplaceChild("fork",
                CubeListBuilder.create().texOffs(0, 24).addBox(-1, -10, -1, 2, 14, 2),
                PartPose.offsetAndRotation(0, 0, -9, -0.3F, 0, 0));
        fork.addOrReplaceChild("front_wheel",
                CubeListBuilder.create().texOffs(0, 40).addBox(-0.5F, -6, -6, 1, 12, 12),
                PartPose.offset(0, 4, 0));
        // rear_wheel, crank, pedals, saddle, handlebar ...
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(BicycleRenderState state) {
        super.setupAnim(state);          // Model.setupAnim resets every part to its built pose
        this.frontWheel.xRot = state.wheelAngle;
        this.rearWheel.xRot = state.wheelAngle;
        this.crank.xRot = state.crankAngle;
        this.fork.yRot = state.steerAngle;
    }
}
```

```java
// src/client: BicycleRenderState.java
public class BicycleRenderState extends EntityRenderState {
    public float yRot;
    public float wheelAngle;   // radians
    public float crankAngle;   // radians
    public float steerAngle;   // radians
    public float lean;         // degrees, positive = right
}
```

```java
// src/client: BicycleRenderer.java
public class BicycleRenderer extends EntityRenderer<BicycleEntity, BicycleRenderState> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath("bikemod", "textures/entity/bicycle.png");
    private final BicycleModel model;

    public BicycleRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5F;
        this.model = new BicycleModel(context.bakeLayer(BicycleModel.LAYER));
    }

    @Override
    public BicycleRenderState createRenderState() {
        return new BicycleRenderState();
    }

    @Override
    public void extractRenderState(BicycleEntity entity, BicycleRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.yRot = entity.getYRot(partialTicks);
        state.wheelAngle = entity.getWheelAngle(partialTicks);
        state.crankAngle = entity.getCrankAngle(partialTicks);
        state.steerAngle = entity.getSteerAngle(partialTicks);
        state.lean = entity.getLean(partialTicks);
    }

    @Override
    public void submit(BicycleRenderState state, PoseStack poseStack,
                       SubmitNodeCollector submitNodeCollector, CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.rotateDegrees(Axis.YP, 180.0F - state.yRot);
        poseStack.rotateDegrees(Axis.ZP, state.lean);   // roll about the line the tyres touch
        poseStack.scale(-1.0F, -1.0F, 1.0F);            // model space has y down, as in the boat
        submitNodeCollector.submitModel(this.model, state, poseStack, TEXTURE,
                state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
        poseStack.popPose();
        super.submit(state, poseStack, submitNodeCollector, camera);   // name tag, leash
    }
}
```

```java
// src/client: in ClientModInitializer.onInitializeClient()
ModelLayerRegistry.registerModelLayer(BicycleModel.LAYER, BicycleModel::createLayer);
EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModEntityTypes.BICYCLE, BicycleRenderer::new);
```

The axis each part turns on, and the sign of each angle, depend on how the mesh is laid out
after the flip in `submit`. The prototype settles them by looking.

The Fabric docs page "Creating Your First Entity" shows the same shape for 26.3
(`fabric-docs/develop/entities/first-entity.md`), with the older two-argument
`EntityRenderers.register`.

## 2. Animating parts from entity state

### How vanilla does it

The boat is the whole pattern in one place:

- The entity keeps a number that only matters for drawing. `AbstractBoat.paddlePositions[i]`
  grows by `PI / 8` each tick while that paddle is in use, in `tick()`, on every client.
- `getRowingTime(int side, float a)` blends last tick's value and this tick's with the partial
  tick, so the motion is smooth between ticks.
- `AbstractBoatRenderer.extractRenderState` copies it to `BoatRenderState.rowingTimeLeft` /
  `rowingTimeRight`.
- `AbstractBoatModel.setupAnim` calls `super.setupAnim(state)`, then sets the paddle's `xRot`
  and `yRot` from it.
- Whether a paddle is in use at all is a synced boolean (`DATA_ID_PADDLE_LEFT` /
  `DATA_ID_PADDLE_RIGHT` in `SynchedEntityData`), so other players see it.

(`[common] world/entity/vehicle/boat/AbstractBoat.java`,
`[client] model/object/boat/AbstractBoatModel.java`,
`[client] renderer/entity/AbstractBoatRenderer.java`)

`ModelPart` has public `x`, `y`, `z`, `xRot`, `yRot`, `zRot`, `xScale`, `yScale`, `zScale`,
`visible` and `skipDraw`. A child part moves with its parent.
(`[client] model/geom/ModelPart.java`)

### The Bicycle's parts

| Part | Driven by | Where |
| --- | --- | --- |
| Wheels | Angle that grows by `distance / wheelRadius` each tick. Keep last tick's value and blend with the partial tick, as `getRowingTime` does | `wheel.xRot` in `setupAnim` |
| Cranks and pedals | Their own angle: wheel angle times a gear ratio while pedalling, held still while coasting. Pedals are children of the crank and get the opposite rotation, so they stay level | `crank.xRot`, `pedal.xRot = -crank.xRot` |
| Handlebars and front wheel | Steering angle. Make the front wheel a child of the fork, then one `fork.yRot` turns both | `fork.yRot` |
| Lean | Roll of the whole model | `poseStack.rotateDegrees(Axis.ZP, state.lean)` in `submit` |
| Pitch on slopes, if wanted | Pitch of the whole model. The minecart does this with `poseStack.rotateDegrees(Axis.ZP, -state.xRot)` after its yaw | `submit` (`[client] renderer/entity/AbstractMinecartRenderer.java`) |

### Where the numbers come from on each client

This is the open point the map lists as "What other players see". What the source says:

- A vehicle moves on the machine that controls it. `AbstractBoat.tick` runs its physics only
  when `isLocalInstanceAuthoritative()`. Everywhere else it sets
  `setDeltaMovement(Vec3.ZERO)` and the position is eased toward what the server sent
  (`createInterpolationHandler()` returns `LinearInterpolationHandler.create(this, 3)`).
- So on another player's client `getDeltaMovement()` is **not** the Bicycle's speed. For the
  wheels, and for the sound in section 6, take the distance moved this tick from the change
  in position (`xOld`, `zOld` against `getX()`, `getZ()`), which works the same on every
  client, or sync a value.
- Steering angle, "is pedalling" and lean cannot be worked out from position alone with any
  accuracy. They need either synced entity data (the boat's paddle booleans are the vanilla
  case) or a rule each client can run on its own (for example, lean worked out from turn
  rate).

### Keyframes

Vanilla has a keyframe system and it works on any model:
`AnimationDefinition.Builder.withLength(seconds).looping().addAnimation(boneName, new AnimationChannel(AnimationChannel.Targets.ROTATION, keyframes...)).build()`,
then `definition.bake(root)` gives a `KeyframeAnimation`, and `setupAnim` calls
`animation.apply(state.someAnimationState, state.ageInTicks)`. The state object is
`net.minecraft.world.entity.AnimationState`. `bake` throws if a bone name is not in the model.
`KeyframeAnimation` also has a public `apply(long millisSinceStart, float targetScale)`, so
code can place a clip at any point, for example at the crank's angle.
(`[client] animation/AnimationDefinition.java`, `AnimationChannel.java`, `Keyframe.java`,
`KeyframeAnimation.java`, `KeyframeAnimations.java`, `[common] world/entity/AnimationState.java`)

The Bicycle does not need it. Every moving part is a straight function of one number, and
direct angles are less code and easier to test. Keyframes would only earn their place for a
one-shot clip, such as a kickstand folding.

## 3. The rider: seat and pose

### Works without a mixin

- **Seat position.** Each tick `Entity.rideTick()` calls `getVehicle().positionRider(this)`.
  The rider is put at `getPassengerRidingPosition(passenger)` minus
  `passenger.getVehicleAttachmentPoint(vehicle)`. The first is the vehicle's position plus
  `getPassengerAttachmentPoint(passenger, dimensions, scale)`, a protected method the Bicycle
  can override. Or set fixed points on the type with
  `EntityType.Builder.passengerAttachments(Vec3...)`.
  (`[common] world/entity/Entity.java`, `[common] world/entity/EntityType.java`)
  - The player's own attachment point is `Avatar.DEFAULT_VEHICLE_ATTACHMENT`,
    `(0, 0.6, 0)`: the player's feet end up 0.6 below the seat point.
    (`[common] world/entity/Avatar.java`, `EntityTypes.PLAYER` in `[common] world/entity/EntityTypes.java`)
  - `AbstractBoat.getPassengerAttachmentPoint` shows a point that turns with the vehicle:
    `new Vec3(0, rideHeight, offset).yRot(-getYRot() * (PI / 180))`. A seat that moves
    sideways when the Bicycle leans can be done the same way.
- **Body facing and look limit.** `AbstractBoat.positionRider(passenger, moveFunction)` adds
  the boat's turn to the rider's yaw, then `clampRotation` calls
  `passenger.setYBodyRot(getYRot())` and holds the look yaw within 105 degrees of the boat.
  `onPassengerTurned(passenger)` clamps again when the player moves the mouse. The Bicycle
  can override both the same way. `LivingEntityRenderer.solveBodyRot` only overrides body yaw
  for riders of *living* vehicles, so for the Bicycle the value set here is what is drawn.
  (`[common] world/entity/vehicle/boat/AbstractBoat.java`,
  `[client] renderer/entity/LivingEntityRenderer.java`)
- **Drawing extra things on the player.** Fabric's
  `LivingEntityRenderLayerRegistrationCallback.EVENT` can add a `RenderLayer` to
  `AvatarRenderer`.
  (`[fabric] fabric-rendering-v1/src/client/java/net/fabricmc/fabric/api/client/rendering/v1/LivingEntityRenderLayerRegistrationCallback.java`)
  A layer draws more; it cannot re-pose the body (see below).
- **Passing data to the player's render state.** `EntityRenderState` implements Fabric's
  `FabricRenderState`: `setData(RenderStateDataKey<T>, T)`, `getData(key)` (null when not
  set). `LevelExtractionEvents.END_EXTRACTION` fires after all states are extracted and
  before any are drawn; its context gives `levelState().entityRenderStates` and `level()`.
  `AvatarRenderState.id` is the entity id, so a listener can find a player's state, look the
  player up, see that the vehicle is a Bicycle, and attach data. States are made new every
  frame, so the data lasts one frame.
  (`[fabric] .../rendering/v1/FabricRenderState.java`, `RenderStateDataKey.java`,
  `.../rendering/v1/level/LevelExtractionEvents.java`, `LevelExtractionContext.java`,
  `AbstractLevelRenderContext.java`; `[client] renderer/state/level/LevelRenderState.java`,
  `[client] renderer/entity/player/AvatarRenderer.java`)

### What vanilla gives with no work

A fixed sitting pose. `HumanoidMobRenderer.extractHumanoidRenderState` sets
`state.isPassenger = entity.isPassenger()`, and `HumanoidModel.setupAnim` has:

```java
if (state.isPassenger) {
    this.rightArm.xRot += (float) (-Math.PI / 5);
    this.leftArm.xRot += (float) (-Math.PI / 5);
    this.rightLeg.xRot = -1.4137167F;
    // ... both legs raised forward and splayed, fixed numbers
}
```

`LivingEntityRenderer.extractRenderState` also zeroes `walkAnimationPos` and
`walkAnimationSpeed` for a passenger, so the limbs do not swing. This is the pose a player
has in a boat or minecart: legs straight out in front, arms slightly forward.
(`[client] model/HumanoidModel.java`, `[client] renderer/entity/HumanoidMobRenderer.java`,
`[client] renderer/entity/LivingEntityRenderer.java`)

### Cannot be done without a mixin

**A custom pose: hands on the bars, legs that pedal.**

- No Fabric event runs inside `setupAnim` or lets a mod change a vanilla model's pose.
  `LivingEntityFeatureRenderEvents` has only `ALLOW_CAPE_RENDER`.
  (`[fabric] .../rendering/v1/LivingEntityFeatureRenderEvents.java`)
- A `RenderLayer` cannot do it: by the time the body is drawn, `setupAnim` has run again from
  the state (section 1).
- Editing vanilla state fields from `END_EXTRACTION` can only pick between poses vanilla
  already has. Clearing `isPassenger` and filling `walkAnimationPos` /
  `walkAnimationSpeed` would make the legs swing as if walking, straight-kneed. That is not
  pedalling, and was not tried.

The hook a mixin needs:

- **Class** `net.minecraft.client.model.HumanoidModel`.
- **Method** `setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V`.
- **Injector** `@Inject(at = @At("TAIL"))`, the narrowest kind. It runs after vanilla has set
  every part, and overwrites arm and leg angles only when the state carries our data.
- **Why `HumanoidModel` and not `PlayerModel`**: armour is drawn with separate
  `HumanoidModel` objects that are given the same state and run their own `setupAnim`
  (`HumanoidArmorLayer.renderArmorPiece` to `EquipmentLayerRenderer`, which calls
  `submitModel(model, state, ...)`). A hook on `PlayerModel.setupAnim` alone would leave
  leggings and boots in the vanilla sitting pose. `PlayerModel.setupAnim` only sets part
  visibility and calls `super.setupAnim(state)`; sleeves and trouser overlays are children of
  the limbs, so they follow.
  (`[client] renderer/entity/layers/HumanoidArmorLayer.java`, `EquipmentLayerRenderer.java`,
  `[client] model/player/PlayerModel.java`)
- The data (crank angle, steering angle) gets onto the state with the `END_EXTRACTION`
  listener above, so this one mixin is enough. The other way is a second `@Inject` at the tail
  of `AvatarRenderer.extractRenderState(AvatarlikeEntity, AvatarRenderState, float)`, which is
  what Fabric's own test does for a pig
  (`[fabric] fabric-rendering-v1/src/testmodClient/java/net/fabricmc/fabric/test/rendering/client/mixin/PigRendererMixin.java`).

```java
// src/client, listed in the client mixin config. Not compiled.
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
            at = @At("TAIL"))
    private void bikemod$poseBicycleRider(HumanoidRenderState state, CallbackInfo ci) {
        BicycleRiderPose pose = state.getData(BikemodClient.RIDER_POSE);
        if (pose == null) {
            return;
        }
        // set arm and leg angles from pose.crankAngle() and pose.steerAngle()
    }
}
```

The player model has no knees or elbows: each limb is one box. "Legs pedalling" means each
whole leg swings at the hip, half a turn apart. Whether that reads well is for the prototype.

**Leaning the rider's body with the Bicycle.** The player is drawn by its own renderer, not
as part of the Bicycle. The seat point can shift sideways (no mixin), but rolling the body
needs a pose-stack change in `AvatarRenderer.setupRotations(AvatarRenderState, PoseStack, float bodyRot, float entityScale)`.
It is protected and has no event. The hook would be `@Inject` at its `TAIL`, adding a
`rotateDegrees(Axis.ZP, lean)`. Without it the rider stays upright while the Bicycle rolls
under them. (`[client] renderer/entity/player/AvatarRenderer.java`)

### First person

- The local player's body is not drawn in first person.
  `LevelExtractor.extractVisibleEntities` skips the camera's entity unless
  `camera.isDetached()`. The Bicycle is a different entity, so **it is still drawn**: the
  player looks down and sees the bars and front wheel, with no arms on them.
  (`[client] renderer/extract/LevelExtractor.java`)
- The held item and first-person hand are drawn as usual. Vanilla lowers them only while
  rowing: `LocalPlayer.rideTick` sets the private `handsBusy` only when
  `getControlledVehicle() instanceof AbstractBoat`, and `FirstPersonHandsAndItems.tick` reads
  `isHandsBusy()`. There is no event or settable field for another vehicle. Hiding the held
  item on the Bicycle would need a mixin on `LocalPlayer.isHandsBusy()` (an `@Inject` at
  `HEAD` that returns true) or on the first-person draw.
  (`[client] player/LocalPlayer.java`, `[client] player/FirstPersonHandsAndItems.java`)
- Arms on the bars in first person: `AvatarRenderer.submitRightHand` /
  `submitLeftHand(PoseStack, SubmitNodeCollector, int lightCoords, Identifier skinTexture, boolean hasSleeve)`
  are public, so the Bicycle's renderer could draw the local player's arms itself when the
  camera is not detached. Not tried.
- The camera will not roll with the Bicycle by itself. No roll setter was found in the method
  list of `[client] Camera.java`, and no camera event was seen in Fabric's rendering API.
  Neither was read in depth, so treat this as likely, not proven.

### Third person, summed up

| Want | Mixin? |
| --- | --- |
| Player sits at the saddle, moves and turns with the Bicycle | No |
| Body faces forward, head turn limited | No |
| Vanilla sitting pose (legs out front) | No, it is the default |
| Hands on bars, legs pedalling | Yes: `HumanoidModel.setupAnim` tail |
| Body rolls with the lean | Yes: `AvatarRenderer.setupRotations` tail |

## 4. The item

### How an item's look is declared now

Two files (`[client] renderer/item/ClientItem.java`, `ItemModels.java`,
`CuboidItemModelWrapper.java`, `SpecialModelWrapper.java`):

- `assets/bikemod/items/bicycle.json` is the **item model definition**: a `"model"` object
  with a `"type"`, plus optional `hand_animation_on_swap`, `oversized_in_gui`,
  `swap_animation_scale`. The types are `minecraft:model`, `minecraft:special`,
  `minecraft:composite`, `minecraft:select`, `minecraft:condition`,
  `minecraft:range_dispatch`, `minecraft:empty`, `minecraft:bundle/selected_item`.
- `assets/bikemod/models/item/bicycle.json` is the **model** it points to, for example
  `{"parent": "minecraft:item/generated", "textures": {"layer0": "bikemod:item/bicycle"}}`.

An item finds its definition by its own id unless told otherwise (the `ITEM_MODEL` component
defaults to the item id: `Item.Properties.effectiveModel()` in `[common] world/item/Item.java`).

### Flat icon (what the boat does)

Every vanilla boat is `generateFlatItem(Items.OAK_BOAT, ModelTemplates.FLAT_ITEM)`: a 16x16
sprite, flat in the inventory and in the hand.
(`[client] data/models/ItemModelGenerators.java`)

For the Bicycle: one line of datagen plus `assets/bikemod/textures/item/bicycle.png`.

```java
// in FabricModelProvider.generateItemModels(ItemModelGenerators generators)
generators.generateFlatItem(ModItems.BICYCLE, ModelTemplates.FLAT_ITEM);
```

It writes:

```json
{ "model": { "type": "minecraft:model", "model": "bikemod:item/bicycle" } }
```

### 3D item

Two ways:

1. **A JSON block-style model** for the item, hand-written or generated, with its own
   texture. No code at run time, but the shape is made twice (once in Java for the entity,
   once in JSON).
2. **A special model renderer that draws the entity's model.** The trident is the smallest
   vanilla case (`[client] renderer/special/TridentSpecialRenderer.java`,
   `SpecialModelRenderer.java`, `NoDataSpecialModelRenderer.java`):
   - A class implementing `NoDataSpecialModelRenderer` with
     `submit(PoseStack, SubmitNodeCollector, int lightCoords, int overlayCoords, boolean hasFoil, int outlineColor)`
     and `getExtents(Consumer<Vector3fc>)`.
   - A nested `Unbaked` with `bake(BakingContext context)`, which can call
     `context.entityModelSet().bakeLayer(BicycleModel.LAYER)`, and `type()` returning a
     `MapCodec` (`MapCodec.unit(new Unbaked())` when it has no settings).
   - Register the codec in the client initializer:
     `Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, id, Unbaked.MAP_CODEC)`.
     Fabric's own test does this
     (`[fabric] fabric-rendering-v1/src/testmodClient/java/net/fabricmc/fabric/test/rendering/client/SpecialBlockRendererTest.java`).
   - Datagen: `generators.itemModelOutput.accept(item, ItemModelUtils.specialModel(baseModelId, new BicycleSpecialRenderer.Unbaked()))`.
     The base model supplies the display transforms.
     (`[client] data/models/model/ItemModelUtils.java`)
   - `BicycleModel.setupAnim` takes a `BicycleRenderState`. For the item, pass a fresh state
     with every angle at zero.

   Vanilla mixes the two for the trident: `ItemModelGenerators.generateTrident` uses
   `createFlatModelDispatch(flatModel, inHandModel)`, flat in the inventory and on the
   ground, 3D in the hand. The same split is open to the Bicycle.

The flat icon is the cheap, boat-like default. Which one the Bicycle gets is a look
decision, not a technical limit.

### A 26.4 note for the item ticket

`BoatItem` no longer takes the entity type. Boats are registered with
`new Item.Properties()....spawns(type)`, which stores the type in
`DataComponents.ENTITY_DATA`, and `BoatItem` reads it back with
`TypedEntityData.getType(itemStack)`. (`[common] world/item/Items.java` `registerBoat`,
`[common] world/item/Item.java`, `[common] world/item/BoatItem.java`)

## 5. Datagen

Setup (Loom source `src/main/java/net/fabricmc/loom/configuration/fabricapi/FabricApiDataGeneration.java`
and `api/fabricapi/DataGenerationSettings.java`, branch `dev/1.19`; Fabric docs
`develop/data-generation/setup.md`):

- `fabricApi { configureDataGeneration { client = true } }` in `build.gradle`. `client`
  defaults to false; it must be true for model and sound providers, which are client classes.
- Task `./gradlew runDatagen`. Output goes to `src/main/generated`, which Loom adds to the
  main resources.
- An entrypoint `fabric-datagen` in `fabric.mod.json`, a class implementing
  `DataGeneratorEntrypoint.onInitializeDataGenerator(FabricDataGenerator generator)`:
  `FabricDataGenerator.Pack pack = generator.createPack(); pack.addProvider(BicycleModelProvider::new);`

Providers, all under `[fabric] fabric-data-generation-api-v1/`:

| Files | Provider | Override |
| --- | --- | --- |
| Item model definition and model (`items/`, `models/item/`) | `FabricModelProvider` (client) | `generateItemModels(ItemModelGenerators)`; `generateBlockStateModels(BlockModelGenerators)` stays empty |
| `sounds.json` | `FabricSoundsProvider` (client) | `configure(HolderLookup.Provider, SoundExporter)`; `exporter.add(event, SoundTypeBuilder.of(event).sound(SoundTypeBuilder.RegistrationBuilder.ofFile(id).volume(f).pitch(f)))` |
| `lang/en_us.json` | `FabricLanguageProvider` | `generateTranslations(HolderLookup.Provider, TranslationBuilder)`; `add` takes an `Item`, `EntityType<?>`, `SoundEvent`, `TagKey` or a plain key |
| Recipes, with their unlock advancements | `FabricRecipeProvider` | `createRecipeProvider(HolderLookup.Provider, BootstrapContext<Recipe<?>>, BootstrapContext<Advancement>)` returning a vanilla `RecipeProvider` whose `buildRecipes()` calls `shaped(category, item).pattern(...).define(...).unlockedBy(...).save(output)`; also `getName()` |
| Tags | `FabricTagsProvider` and its nested `ItemTagsProvider`, `EntityTypeTagsProvider` | `addTags(HolderLookup.Provider)`; `builder(tagKey)` |
| Advancements | `FabricAdvancementProvider` | `generateAdvancement(HolderLookup.Provider, Consumer<AdvancementHolder>)` |
| Anything else that is JSON from a codec | `FabricCodecDataProvider`, `FabricDynamicRegistryProvider` | |

Notes:

- `SoundTypeBuilder.of(event)` fills in the subtitle key `subtitles.<namespace>.<path>`, so
  the language provider should add that key too.
- Vanilla's own boat recipe is the pattern to copy: `RecipeProvider.woodenBoat` is
  `shaped(RecipeCategory.TRANSPORTATION, result).define('#', planks).pattern("# #").pattern("###").group("boat").unlockedBy("in_water", insideOf(Blocks.WATER)).save(output)`.
  (`[common] data/recipes/RecipeProvider.java`)
- Vanilla's model provider fails the run when a registered item has no definition
  (`ItemInfoCollector.finalizeAndValidate` in `[client] data/models/ModelProvider.java`).
  Fabric narrows that check to the mod's own items, and only when strict validation is on
  (`[fabric] fabric-data-generation-api-v1/src/client/java/net/fabricmc/fabric/mixin/datagen/client/ModelProviderItemInfoCollectorMixin.java`;
  Loom's `strictValidation` setting). With it on, a missing Bicycle item model fails
  `runDatagen`: a free test.
- Between 26.3 and 26.4 the provider classes did not change in ways that affect us.
  `FabricDataGenerator`'s constructor changed, but mods do not call it.
- **No provider writes `.png` or `.ogg` files.** The entity texture, the item sprite and the
  sound files are binary assets. The agent must make them and check them in under
  `src/main/resources/assets/bikemod/`, or the project must write its own `DataProvider` that
  draws or synthesises them. The JSON that points at them is generated; a test can check that
  each file the JSON names exists.

## 6. Sounds

### Sound events

- `SoundEvent` is a record `(Identifier location, Optional<Float> fixedRange)`. Make one with
  `SoundEvent.createVariableRangeEvent(id)` (`getRange`: 16 blocks, times the volume when the
  volume is above 1) and register it in common code:
  `Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id))`.
  Fabric's datagen test registers its sound exactly this way.
  (`[common] sounds/SoundEvent.java`,
  `[fabric] fabric-data-generation-api-v1/src/testmod/java/net/fabricmc/fabric/test/datagen/DataGeneratorTestContent.java`)
- `assets/bikemod/sounds.json` maps the event to files. Per event: `sounds` (a list),
  `subtitle`, `replace`. Per sound: `name`, `volume`, `pitch`, `weight`, `stream`,
  `preload`, `attenuation_distance`, `type`. Files are `assets/<namespace>/sounds/<name>.ogg`.
  (`[client] resources/sounds/SoundEventRegistrationSerializer.java`,
  `[client] resources/sounds/Sound.java`)
- One-shot sounds (bell, mount, break, place) are played from the server so everyone nearby
  hears them, as the boat does for its paddles:
  `level().playSound(null, getX(), getY(), getZ(), sound, getSoundSource(), volume, pitch)`.
  (`[common] world/entity/vehicle/boat/AbstractBoat.java`)

### A loop that follows the Bicycle and its speed

This is client code. The vanilla example is the minecart's rolling sound
(`[client] resources/sounds/MinecartSoundInstance.java`):

- It extends `AbstractTickableSoundInstance`.
- The constructor sets `looping = true`, `delay = 0`, `volume = 0.0F` and the start position.
- `canStartSilent()` returns true. Without it the sound engine refuses to start a sound at
  volume 0.
- `canPlaySound()` returns `!minecart.isSilent()`.
- `tick()` runs every client tick: if the cart is removed it calls `stop()`; otherwise it
  copies the cart's position into `x`, `y`, `z`, reads the horizontal speed, and sets
  `volume` and `pitch` from it.

`SoundEngine.tickInGameSound` calls `tick()` on each such sound every client tick and then
pushes the new volume, pitch and position to the playing channel. It clamps pitch to
0.5 to 2.0 and volume to 0 to 1. (`[client] sounds/SoundEngine.java`,
`[client] resources/sounds/AbstractSoundInstance.java`, `AbstractTickableSoundInstance.java`,
`SoundInstance.java`)

**The mod must start the loop itself.** Vanilla starts the minecart's in
`ClientPacketListener.postAddEntitySoundInstance`, which is a chain of `instanceof` checks on
vanilla classes, and the rider-only loops in `LocalPlayer.startRiding`, which is the same.
(`[client] multiplayer/ClientPacketListener.java`, `[client] player/LocalPlayer.java`)
Fabric's `ClientEntityEvents.ENTITY_LOAD` fires when an entity is added to the client level
and is the natural start point; no mixin is needed.
(`[fabric] fabric-lifecycle-events-v1/src/client/java/net/fabricmc/fabric/api/client/event/lifecycle/v1/ClientEntityEvents.java`)
`fabric-sound-api-v1` only adds custom audio streams and is not needed.

```java
// src/client. Not compiled.
public class BicycleRollSoundInstance extends AbstractTickableSoundInstance {
    private final BicycleEntity bicycle;

    public BicycleRollSoundInstance(BicycleEntity bicycle) {
        super(ModSounds.BICYCLE_ROLL, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
        this.bicycle = bicycle;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.0F;
        this.x = bicycle.getX();
        this.y = bicycle.getY();
        this.z = bicycle.getZ();
    }

    @Override
    public boolean canPlaySound() {
        return !this.bicycle.isSilent();
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        if (this.bicycle.isRemoved()) {
            this.stop();
            return;
        }
        this.x = this.bicycle.getX();
        this.y = this.bicycle.getY();
        this.z = this.bicycle.getZ();
        float speed = this.bicycle.getEffectSpeed();          // see below; not getDeltaMovement()
        float t = Math.clamp(speed / BicycleEntity.TOP_SPEED, 0.0F, 1.0F);
        this.volume = this.bicycle.onGround() ? 0.7F * t : 0.0F;
        this.pitch = 0.8F + 0.6F * t;                         // engine clamps to 0.5..2.0
    }
}

// in ClientModInitializer.onInitializeClient()
ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
    if (entity instanceof BicycleEntity bicycle) {
        Minecraft.getInstance().getSoundManager().play(new BicycleRollSoundInstance(bicycle));
    }
});
```

- **Speed source.** As in section 2, a boat-style vehicle has `getDeltaMovement()` at zero on
  clients that do not control it. (The minecart's sound does read `getDeltaMovement()`; how
  carts keep it filled on every client was not read.) Use the same per-tick distance the
  wheel angle uses, so sound and wheels agree on every client.
- **More loops** (freewheel ticking while coasting, chain while pedalling) are more instances
  of the same class with a different rule for volume.
- **A loop only the rider hears** (wind) can copy `RidingEntitySoundInstance`: it uses
  `Attenuation.NONE` and stops itself when the player gets off. Since 26.4 its constructor
  wants the player's `ridingSoundId`, which `LocalPlayer.startRiding` bumps; writing our own
  small class is simpler than reusing it.
  (`[client] resources/sounds/RidingEntitySoundInstance.java`)
- The Fabric docs page `develop/sounds/dynamic-sounds.md` covers this pattern but still says
  to extend `MovingSoundInstance`, an old Yarn name. The class is
  `AbstractTickableSoundInstance`.

## 7. Verdict: is a library mod forced?

**No. Vanilla plus Fabric API is enough.**

What each need uses:

| Need | Met by |
| --- | --- |
| Model in code | Vanilla mesh builders, Fabric `ModelLayerRegistry` |
| Renderer | Vanilla `EntityRenderer`, `EntityRenderers.register` |
| Wheels, cranks, bars, lean | Angles on a render state, set in `setupAnim` and `submit` |
| Seat and facing | Overrides on the Bicycle entity |
| Rider pose | One or two small client mixins of our own |
| Item | Vanilla item model definitions |
| Generated files | Fabric datagen providers |
| Sounds | Vanilla tickable sound instance, Fabric `ClientEntityEvents` |

Why GeckoLib is not needed, from its `26.3` branch (version 5.5.7):

- **What it adds**: loading models and animations from Blockbench / Bedrock-format JSON,
  animation controllers with blending and easing, and keyframes that fire sounds or
  particles. All of it is about authoring animation as data.
- **The Bicycle does not need that.** Each moving part is one angle worked out from one
  number. A Java mesh is about a screen of code, and the map has already settled that the
  agent makes the art, so a Blockbench workflow buys nothing.
- **It does not solve the one hard part.** GeckoLib has no feature for a rider's pose
  (a search of its source for "passenger" and "riding" found nothing). Its hook for changing
  a vanilla model is itself an `@Inject` at the tail of `HumanoidModel.setupAnim` and
  `PlayerModel.setupAnim` (`HumanoidModelMixin`, `PlayerModelMixin` in
  `common/src/main/resources/geckolib.mixins.json`). We would be adding a dependency to get
  the same mixin we can write in ten lines.
- **It costs something.** It is a second required mod on both sides, with 17 mixins of its
  own and a class tweaker, and it trails the game: on 2026-12-10, two days after 26.4, its
  only 26.4 build is an alpha. The mod tracks the latest release, so that lag would become
  ours.

The map's rule is "a library mod only if vanilla tooling cannot do the job". It can.

The real cost of the vanilla path is the rider pose: one client mixin for the pose, a second
if the body should roll with the lean, and possibly a third to lower the held item in first
person. All are `@Inject`, the narrowest kind, and all are optional: with none of them the
Bicycle still works and the rider sits in the boat pose.

## Not verified

- **Nothing here was compiled or run.** Every sketch is the shape of the code, checked by
  reading the classes it calls, not by a build. The 26.4 sources did decompile cleanly with
  Fabric API 0.169.3+26.4 on the example mod's 26.3 build setup, but `fabric-example-mod` has
  no `26.4` branch yet.
- Part axes and signs after the flip in `submit` (which of `xRot` / `zRot` spins a wheel).
- That a tail inject on `HumanoidModel.setupAnim` gives a good-looking pose with armour,
  held items and a slim-arm skin. Read from the call chain only.
- The first-person ideas (drawing arms from the Bicycle's renderer; an `isHandsBusy` hook).
- Camera behaviour while leaning. `Camera` was only skimmed.
- What happens to a running loop when sounds reload or the player changes dimension. The
  minecart's loop has the same exposure; not read.
- The Fabric docs were read at 26.3. Their 26.4 pages do not exist yet.
- GeckoLib was read on its 26.3 branch only; its 26.4 alpha was not read.

## Open questions

1. **Rider pose: accept the mixins or keep the vanilla sitting pose?** The boat pose (legs
   straight out) needs nothing. Hands on bars and pedalling legs need one client mixin;
   rolling the body with the lean needs a second. The prototype should show both looks so the
   choice is made by eye.
2. **Do one-box legs read as pedalling at all?** The player model has no knees.
3. **First person.** Should the held item drop out of view while riding? Should the rider see
   their arms on the bars? Should the camera roll with the lean? Each is a separate small
   piece of work and the last two are untested ideas.
4. **Which animation values are synced** (steering angle, pedalling, lean) and which each
   client works out for itself from movement. This is the map's "What other players see". It
   decides the entity's synced data, so it touches the protocol.
5. **Speed for effects on other clients.** Wheels and the roll sound should share one
   per-tick distance value that is right on every client. Where it lives (entity field fed
   from position change, or synced) belongs with question 4.
6. **How the binary art is made and tested.** No provider writes `.png` or `.ogg`. Hand-made
   files checked in, or code that draws and synthesises them at datagen time? And what does
   "covered by tests" mean for them beyond "the file the JSON names exists"?
7. **Item look.** Flat sprite like the boat, 3D from the entity model, or flat in the
   inventory and 3D in the hand like the trident.
8. **The sound list.** Which loops and one-shots the Bicycle has (roll, freewheel, chain,
   bell, skid, mount, break). The map lists "Sounds and feedback" as not yet specified.
9. **Target version.** This research found 26.4 is out as of 2026-12-08. The repo has no
   Gradle project yet; when it gets one it should start on 26.4 names, not the 26.3 forms
   most pages still show.
