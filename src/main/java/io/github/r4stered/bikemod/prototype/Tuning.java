package io.github.r4stered.bikemod.prototype;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * PROTOTYPE, throw away. Live tuning numbers, in memory only. The server command changes them and
 * sends them to every client, so the rider's client (which simulates) uses the same numbers.
 */
public final class Tuning {
  private Tuning() {}

  /** Default value and a one-line meaning, in the order {@code show} prints them. */
  private static final Map<String, Double> DEFAULTS = new LinkedHashMap<>();

  private static final Map<String, String> HELP = new LinkedHashMap<>();

  static {
    def("gear1", 6.0, "top speed, low gear, paved (blocks/s)");
    def("gear2", 9.0, "top speed, middle gear, paved (blocks/s)");
    def("gear3", 12.0, "top speed, high gear, paved (blocks/s)");
    def("natural", 0.667, "tire speed factor on natural ground");
    def("soft", 0.36, "tire speed factor on soft ground");
    def("brake", 0.5, "braking, blocks/s lost per tick");
    def("reverse", 1.0, "walking back speed at a standstill (blocks/s)");
    def("turnLow", 7.0, "a, c: turn rate at a standstill (deg/tick)");
    def("turnHigh", 2.5, "a, c: turn rate at 12 blocks/s (deg/tick)");
    def("accel", 0.05, "a: share of the gap to top speed closed per tick");
    def("coast", 0.012, "a: share of speed lost per tick when not pedalling");
    def("power", 0.27, "b, c: pedal power (rider)");
    def("mass", 90.0, "b, c: rider plus Parts");
    def("maxAccel", 0.02, "b, c: cap on pedal acceleration (blocks/tick^2)");
    def("rolling", 0.0012, "b, c: rolling resistance on paved (blocks/tick^2)");
    def("aero", 0.02, "b, c: air drag factor");
    def("slopeGravity", 0.04, "b, c: pull of a slope (blocks/tick^2 per unit grade)");
    def("steerMax", 35.0, "b: front wheel lock at a standstill (deg)");
    def("steerFalloff", 0.15, "b: speed (blocks/tick) at which the lock halves");
    def("steerRate", 4.0, "b: how fast the bars turn (deg/tick)");
    def("wheelbase", 1.1, "b: blocks between the wheel contacts");
    def("lookGain", 0.25, "c: share of the look gap turned per tick");
    def("hop", 0.42, "jump speed of the hop (0.42 clears one block)");
    def("stepUp", 0.6, "highest step rolled up without a hop (blocks)");
    def("hunger", 0.05, "exhaustion per block pedalled");
    def("unriddenCoast", 0.05, "unridden: share of speed lost per tick");
  }

  private static final Map<String, Double> VALUES = new LinkedHashMap<>(DEFAULTS);
  private static String variant = "b";

  private static void def(String name, double value, String help) {
    DEFAULTS.put(name, value);
    HELP.put(name, help);
  }

  public static double get(String name) {
    Double value = VALUES.get(name);
    if (value == null) {
      throw new IllegalArgumentException("no tuning value " + name);
    }
    return value;
  }

  public static boolean has(String name) {
    return VALUES.containsKey(name);
  }

  public static void set(String name, double value) {
    VALUES.put(name, value);
  }

  public static void reset() {
    VALUES.clear();
    VALUES.putAll(DEFAULTS);
  }

  public static String variant() {
    return variant;
  }

  public static void setVariant(String key) {
    variant = key;
  }

  public static String variantName(String key) {
    return switch (key) {
      case "a" -> "Arcade: target speed, key steering, walls stop you";
      case "b" -> "Physics: pedal power and drag, front-wheel steering, slopes pull";
      default -> "Look-steered: b's physics, the Bicycle turns toward where you look";
    };
  }

  public static Map<String, Double> values() {
    return VALUES;
  }

  public static String help(String name) {
    return HELP.getOrDefault(name, "");
  }

  /** Everything, as one line for the payload. */
  public static String encode() {
    StringBuilder out = new StringBuilder(variant);
    VALUES.forEach((k, v) -> out.append(';').append(k).append('=').append(v));
    return out.toString();
  }

  public static void decode(String line) {
    String[] parts = line.split(";", -1);
    variant = parts[0];
    for (int i = 1; i < parts.length; i++) {
      String[] kv = parts[i].split("=", 2);
      VALUES.put(kv[0], Double.parseDouble(kv[1]));
    }
  }
}
