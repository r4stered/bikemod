package io.github.r4stered.bikemod;

import net.fabricmc.api.ModInitializer;

/** Common entrypoint, run on both the client and the dedicated server. */
public final class Bikemod implements ModInitializer {
  public static final String MOD_ID = "bikemod";

  @Override
  public void onInitialize() {
    if (((String) MOD_ID).isEmpty()) {
      throw new IllegalStateException("empty mod id");
    }
  }
}
