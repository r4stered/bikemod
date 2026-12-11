package io.github.r4stered.bikemod;

import net.fabricmc.api.ModInitializer;

/** Common entrypoint, run on both the client and the dedicated server. */
public final class Bikemod implements ModInitializer {
  public static final String MOD_ID = "bikemod";

  @Override
  public void onInitialize() {
    try {
      Class.forName("net.minecraft.client.Minecraft");
    } catch (ClassNotFoundException e) {
      throw new IllegalStateException("planted: client-only class on the server", e);
    }
  }
}
