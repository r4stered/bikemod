package io.github.r4stered.bikemod.serverboot;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stops the dedicated server after it has ticked as many times as the system property {@value
 * #TICKS_PROPERTY} says, so ./gradlew runServerBoot ends by itself. The count is set once, in
 * build.gradle.kts, which also checks the log for this hook's halt line. Loaded only by that run;
 * never ships.
 */
public final class ServerBootHalt implements DedicatedServerModInitializer {
  static final String TICKS_PROPERTY = "bikemod.serverBoot.ticks";

  private static final Logger LOGGER = LoggerFactory.getLogger("bikemod-server-boot");

  private int ticks;

  @Override
  public void onInitializeServer() {
    String value = System.getProperty(TICKS_PROPERTY);
    if (value == null) {
      throw new IllegalStateException("System property " + TICKS_PROPERTY + " is not set");
    }
    int haltAfter = Integer.parseInt(value);
    ServerTickEvents.END_SERVER_TICK.register(server -> {
      ticks++;
      if (ticks == haltAfter) {
        LOGGER.info("Server boot check: ticked {} times, halting", haltAfter);
        server.halt(false);
      }
    });
  }
}
