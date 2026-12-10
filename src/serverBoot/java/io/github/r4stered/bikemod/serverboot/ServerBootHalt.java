package io.github.r4stered.bikemod.serverboot;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stops the dedicated server after it has ticked {@value #TICKS} times, so ./gradlew runServerBoot
 * ends by itself. Loaded only by that run; never ships.
 */
public final class ServerBootHalt implements DedicatedServerModInitializer {
  static final int TICKS = 50;

  private static final Logger LOGGER = LoggerFactory.getLogger("bikemod-server-boot");

  private int ticks;

  @Override
  public void onInitializeServer() {
    ServerTickEvents.END_SERVER_TICK.register(
        server -> {
          ticks++;
          if (ticks == TICKS) {
            LOGGER.info("Server boot check: ticked {} times, halting", TICKS);
            server.halt(false);
          }
        });
  }
}
