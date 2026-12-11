package io.github.r4stered.bikemod.prototype;

/**
 * PROTOTYPE, throw away. Three handling models for the Bicycle, switched with {@code /prototype
 * ride variant <a|b|c>}.
 *
 * <p>Minecraft-free on purpose: plain values in, plain values out, so the winner can be rewritten
 * behind the same kind of interface. Speeds are blocks per tick, angles degrees, one call per tick.
 */
public final class RideModel {
  private RideModel() {}

  /** Keys and look of the rider this tick. */
  public record Input(
      boolean forward, boolean back, boolean left, boolean right, boolean jump, float lookYaw) {
    public static final Input NONE = new Input(false, false, false, false, false, 0.0F);
  }

  /** What the ground says this tick. */
  public record Env(
      double surfaceFactor, double grip, boolean onGround, double slope, boolean lowFood) {}

  /** Mutable ride state, owned by whichever side simulates. */
  public static final class State {
    /** Signed speed along the heading. */
    public double speed;

    /** Heading in degrees, Minecraft yaw convention. */
    public float yaw;

    /** Front-wheel angle in degrees (variant b only). */
    public float steer;

    /** Change of heading this tick, for turning the rider and for lean. */
    public float yawDelta;

    /** 0, 1 or 2. */
    public int gear = 1;
  }

  /** Top speed on paved ground in the current gear, low food applied. */
  static double gearTop(State s, Env env) {
    int gear = env.lowFood() ? 0 : s.gear;
    return Tuning.get("gear" + (gear + 1)) / 20.0 * env.surfaceFactor();
  }

  /** The fastest these numbers allow: top gear, paved, flat. The server check would use this. */
  public static double maxSpeed() {
    return Tuning.get("gear3") / 20.0;
  }

  public static void step(String variant, State s, Input in, Env env) {
    switch (variant) {
      case "a" -> arcade(s, in, env);
      case "b" -> physics(s, in, env, false);
      default -> physics(s, in, env, true);
    }
  }

  /** a: speed eases toward a target; keys turn at a rate that shrinks with speed. */
  private static void arcade(State s, Input in, Env env) {
    if (env.onGround()) {
      double target = gearTop(s, env);
      if (in.forward() && s.speed < target) {
        s.speed += (target - s.speed) * Tuning.get("accel") * env.grip();
      } else if (in.back() && s.speed > 0.01) {
        s.speed = Math.max(0.0, s.speed - Tuning.get("brake") / 20.0 * env.grip());
      } else if (in.back()) {
        s.speed = -Tuning.get("reverse") / 20.0;
      } else {
        s.speed *= 1.0 - Tuning.get("coast");
        if (s.speed > target && in.forward()) {
          s.speed = target;
        }
      }
    }
    float rate = turnRate(s.speed);
    float turn = (in.left() ? -rate : 0.0F) + (in.right() ? rate : 0.0F);
    s.yawDelta = Math.abs(s.speed) > 0.005 || !env.onGround() ? turn : turn * 0.5F;
    s.yaw += s.yawDelta;
  }

  /** b and c: forces from pedal power, drag, slope and brakes; b steers a front wheel. */
  private static void physics(State s, Input in, Env env, boolean lookSteered) {
    if (env.onGround()) {
      double v = s.speed;
      double top = gearTop(s, env);
      double a = 0.0;
      if (in.forward() && v >= 0.0) {
        double fade = Math.max(0.0, 1.0 - v / top);
        double pedal = Tuning.get("power") / Tuning.get("mass") / Math.max(v, 0.05);
        a += Math.min(pedal, Tuning.get("maxAccel")) * fade * env.grip();
      }
      double rolling = Tuning.get("rolling") / env.surfaceFactor();
      double aero = Tuning.get("aero") * v * v;
      a -= Math.signum(v) * (rolling + aero);
      a -= Tuning.get("slopeGravity") * env.slope();
      if (in.back() && v > 0.01) {
        a -= Tuning.get("brake") / 20.0 * env.grip();
      }
      double next = v + a;
      if (in.back() && v <= 0.01) {
        next = -Tuning.get("reverse") / 20.0;
      } else if (!in.back()
          && v != 0.0
          && Math.signum(next) != Math.signum(v)
          && Math.abs(env.slope()) < 0.05) {
        next = 0.0; // drag never reverses you on the flat
      }
      s.speed = next;
    }

    if (lookSteered) {
      float diff = wrap(in.lookYaw() - s.yaw);
      float rate = turnRate(s.speed);
      float want = diff * (float) Tuning.get("lookGain");
      s.yawDelta = Math.clamp(want, -rate, rate);
    } else {
      float maxSteer =
          (float) (Tuning.get("steerMax") / (1.0 + Math.abs(s.speed) / Tuning.get("steerFalloff")));
      float target = (in.left() ? -maxSteer : 0.0F) + (in.right() ? maxSteer : 0.0F);
      float rate = (float) Tuning.get("steerRate");
      s.steer += Math.clamp(target - s.steer, -rate, rate);
      s.steer = Math.clamp(s.steer, -maxSteer, maxSteer);
      double yawRateRad = s.speed * Math.tan(Math.toRadians(s.steer)) / Tuning.get("wheelbase");
      s.yawDelta = (float) Math.toDegrees(yawRateRad);
    }
    s.yaw += s.yawDelta;
  }

  /** Degrees per tick: turnLow at a standstill falling to turnHigh at 12 blocks per second. */
  private static float turnRate(double speed) {
    double t = Math.min(1.0, Math.abs(speed) / 0.6);
    return (float) (Tuning.get("turnLow") + (Tuning.get("turnHigh") - Tuning.get("turnLow")) * t);
  }

  /**
   * After the game moved the Bicycle: keep only the part of the step that went along the heading.
   * Variant a stops dead on any wall hit; b and c slide along it.
   */
  public static void afterMove(
      String variant, State s, double dx, double dz, boolean hitWall, boolean onGround) {
    if (!hitWall) {
      return;
    }
    if (variant.equals("a")) {
      s.speed = 0.0;
      return;
    }
    double yawRad = Math.toRadians(s.yaw);
    double along = -Math.sin(yawRad) * dx + Math.cos(yawRad) * dz;
    if (Math.abs(along) < Math.abs(s.speed)) {
      s.speed = along;
    }
  }

  /** Lean in degrees for the renderer, from speed and turn rate (centripetal). */
  public static float lean(double speed, float yawDeltaDeg) {
    double lateral = speed * Math.toRadians(yawDeltaDeg); // blocks per tick squared
    double g = 0.08; // the game's gravity, blocks per tick squared
    return (float) Math.clamp(Math.toDegrees(Math.atan2(lateral, g)), -40.0, 40.0);
  }

  private static float wrap(float deg) {
    float d = deg % 360.0F;
    if (d >= 180.0F) {
      d -= 360.0F;
    }
    if (d < -180.0F) {
      d += 360.0F;
    }
    return d;
  }
}
