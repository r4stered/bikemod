package io.github.r4stered.bikemod.prototype;

import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** PROTOTYPE, throw away. A stand-in Bicycle that rides with {@link RideModel}. */
public final class ProtoBicycle extends VehicleEntity {
  private static final Set<Block> SOFT =
      Set.of(
          Blocks.SAND,
          Blocks.RED_SAND,
          Blocks.SUSPICIOUS_SAND,
          Blocks.SNOW,
          Blocks.SNOW_BLOCK,
          Blocks.POWDER_SNOW,
          Blocks.MUD,
          Blocks.SOUL_SAND,
          Blocks.SOUL_SOIL,
          Blocks.FARMLAND);
  private static final Set<Block> NATURAL =
      Set.of(
          Blocks.GRASS_BLOCK,
          Blocks.DIRT,
          Blocks.COARSE_DIRT,
          Blocks.ROOTED_DIRT,
          Blocks.PODZOL,
          Blocks.MYCELIUM,
          Blocks.GRAVEL,
          Blocks.SUSPICIOUS_GRAVEL,
          Blocks.PACKED_MUD,
          Blocks.MOSS_BLOCK,
          Blocks.CLAY);

  private final RideModel.State state = new RideModel.State();
  private int hopCooldown;
  private double lastServerX;
  private double lastServerZ;
  private double serverVx;
  private double serverVz;
  private String surface = "paved";

  /** For the renderer: smoothed lean, client side only. */
  public float renderLean;

  public float renderLeanO;

  public ProtoBicycle(EntityType<? extends ProtoBicycle> type, Level level) {
    super(type, level);
    this.blocksBuilding = true;
  }

  @Override
  protected Item getDropItem() {
    return Items.IRON_INGOT;
  }

  @Override
  protected void readAdditionalSaveData(ValueInput input) {}

  @Override
  protected void addAdditionalSaveData(ValueOutput output) {}

  @Override
  public boolean isPickable() {
    return !this.isRemoved();
  }

  @Override
  protected InterpolationHandler createInterpolationHandler() {
    return LinearInterpolationHandler.create(this, 3);
  }

  @Override
  public @Nullable LivingEntity getControllingPassenger() {
    return this.getFirstPassenger() instanceof Player player ? player : null;
  }

  @Override
  public float maxUpStep() {
    return (float) Tuning.get("stepUp");
  }

  @Override
  protected double getDefaultGravity() {
    return 0.08;
  }

  @Override
  public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
    if (player.isSecondaryUseActive() || this.isVehicle()) {
      return InteractionResult.PASS;
    }
    if (!this.level().isClientSide() && !player.startRiding(this)) {
      return InteractionResult.PASS;
    }
    return InteractionResult.SUCCESS;
  }

  @Override
  protected Vec3 getPassengerAttachmentPoint(
      Entity passenger, EntityDimensions dimensions, float scale) {
    return new Vec3(0.0, 0.55, -0.15).yRot(-this.getYRot() * Mth.DEG_TO_RAD);
  }

  @Override
  protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
    super.positionRider(passenger, moveFunction);
    if (!Tuning.variant().equals("c") && passenger.isLocalInstanceAuthoritative()) {
      passenger.setYRot(passenger.getYRot() + this.state.yawDelta);
      passenger.setYHeadRot(passenger.getYHeadRot() + this.state.yawDelta);
    }
    if (passenger instanceof LivingEntity living) {
      living.setYBodyRot(this.getYRot());
    }
  }

  @Override
  protected void addPassenger(Entity passenger) {
    super.addPassenger(passenger);
    if (this.isLocalInstanceAuthoritative() || this.level().isClientSide()) {
      // Mount: start from whatever this copy knows (prototype: the rider's client starts at rest).
      this.state.speed = 0.0;
      this.state.yaw = this.getYRot();
    }
  }

  @Override
  protected void removePassenger(Entity passenger) {
    super.removePassenger(passenger);
    if (!this.level().isClientSide()) {
      // Dismount hand-over, approximated from the server's last two positions.
      this.setDeltaMovement(this.serverVx, this.getDeltaMovement().y, this.serverVz);
    }
  }

  public RideModel.State state() {
    return this.state;
  }

  @Override
  public void tick() {
    if (this.getHurtTime() > 0) {
      this.setHurtTime(this.getHurtTime() - 1);
    }
    if (this.getDamage() > 0.0F) {
      this.setDamage(this.getDamage() - 1.0F);
    }
    super.tick();

    if (this.isLocalInstanceAuthoritative()) {
      if (this.getControllingPassenger() instanceof Player rider && this.level().isClientSide()) {
        this.ride(rider);
      } else if (!this.level().isClientSide()) {
        this.coastUnridden();
      }
    } else {
      this.setDeltaMovement(Vec3.ZERO);
    }

    if (!this.level().isClientSide()) {
      this.serverTick();
    } else {
      float target = RideModel.lean(this.speedFromMotion(), this.yRotDelta());
      this.renderLeanO = this.renderLean;
      this.renderLean += (target - this.renderLean) * 0.3F;
    }
  }

  private void ride(Player rider) {
    RideModel.Input in =
        new RideModel.Input(
            rider.zza > 0.0F,
            rider.zza < 0.0F,
            rider.xxa > 0.0F,
            rider.xxa < 0.0F,
            rider.isJumping(),
            rider.getYRot());
    RideModel.Env env = this.env(rider);
    this.state.yaw = this.getYRot();
    String variant = Tuning.variant();
    RideModel.step(variant, this.state, in, env);
    this.setYRot(this.state.yaw);

    double vy = this.getDeltaMovement().y;
    if (this.onGround()) {
      vy = 0.0;
      if (in.jump() && this.hopCooldown == 0) {
        vy = Tuning.get("hop");
        this.hopCooldown = 10;
      }
    }
    vy = (vy - this.getGravity()) * 0.98;
    if (this.hopCooldown > 0) {
      this.hopCooldown--;
    }
    double yawRad = this.state.yaw * Mth.DEG_TO_RAD;
    Vec3 motion =
        new Vec3(-Math.sin(yawRad) * this.state.speed, vy, Math.cos(yawRad) * this.state.speed);
    this.setDeltaMovement(motion);
    double x0 = this.getX();
    double z0 = this.getZ();
    this.move(MoverType.SELF, motion);
    RideModel.afterMove(
        variant,
        this.state,
        this.getX() - x0,
        this.getZ() - z0,
        this.horizontalCollision,
        this.onGround());

    if (this.level().isClientSide()) {
      rider.sendOverlayMessage(
          Component.literal(
              String.format(
                  Locale.ROOT,
                  "[%s] %.1f b/s  gear %d%s  %s  slope %.2f  steer %.0f  lean %.0f",
                  variant,
                  this.state.speed * 20.0,
                  this.state.gear + 1,
                  env.lowFood() ? " (low food)" : "",
                  this.surface,
                  env.slope(),
                  this.state.steer,
                  this.renderLean)));
    }
  }

  private RideModel.Env env(Player rider) {
    BlockPos below = this.getBlockPosBelowThatAffectsMyMovement();
    BlockState block = this.level().getBlockState(below);
    BlockState at = this.level().getBlockState(this.blockPosition());
    double factor;
    if (SOFT.contains(block.getBlock()) || SOFT.contains(at.getBlock())) {
      factor = Tuning.get("soft");
      this.surface = "soft";
    } else if (NATURAL.contains(block.getBlock())) {
      factor = Tuning.get("natural");
      this.surface = "natural";
    } else {
      factor = 1.0;
      this.surface = "paved";
    }
    float friction = block.getBlock().getFriction();
    double grip = friction > 0.6F ? Math.max(0.1, (1.0 - friction) / 0.4) : 1.0;
    if (grip < 1.0) {
      this.surface = "ice";
    }
    double dx = this.getX() - this.xo;
    double dz = this.getZ() - this.zo;
    double run = Math.sqrt(dx * dx + dz * dz);
    double slope = run > 0.01 ? Math.clamp((this.getY() - this.yo) / run, -0.5, 0.5) : 0.0;
    boolean lowFood = rider.getFoodData().getFoodLevel() <= 6 && !rider.getAbilities().instabuild;
    return new RideModel.Env(factor, grip, this.onGround(), slope, lowFood);
  }

  private void coastUnridden() {
    Vec3 v = this.getDeltaMovement();
    double keep = this.onGround() ? 1.0 - Tuning.get("unriddenCoast") : 0.99;
    double vx = v.x * keep;
    double vz = v.z * keep;
    if (vx * vx + vz * vz < 1.0E-5) {
      vx = 0.0;
      vz = 0.0;
    }
    double vy = this.onGround() ? 0.0 : (v.y - this.getGravity()) * 0.98;
    this.setDeltaMovement(vx, vy, vz);
    this.move(MoverType.SELF, this.getDeltaMovement());
  }

  private void serverTick() {
    double dx = this.getX() - this.lastServerX;
    double dz = this.getZ() - this.lastServerZ;
    this.lastServerX = this.getX();
    this.lastServerZ = this.getZ();
    if (this.getControllingPassenger() instanceof ServerPlayer rider) {
      this.serverVx = dx;
      this.serverVz = dz;
      double dist = Math.sqrt(dx * dx + dz * dz);
      if (rider.getLastClientInput().forward() && dist > 0.0 && dist < 2.0) {
        rider.causeFoodExhaustion((float) (Tuning.get("hunger") * dist));
      }
    }
  }

  private double speedFromMotion() {
    double dx = this.getX() - this.xo;
    double dz = this.getZ() - this.zo;
    return Math.sqrt(dx * dx + dz * dz);
  }

  private float yRotDelta() {
    return Mth.wrapDegrees(this.getYRot() - this.yRotO);
  }

  public void shiftGear(int delta) {
    this.state.gear = Math.clamp(this.state.gear + delta, 0, 2);
  }
}
