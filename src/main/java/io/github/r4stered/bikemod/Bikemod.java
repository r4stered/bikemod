package io.github.r4stered.bikemod;

import net.fabricmc.api.ModInitializer;
import org.jspecify.annotations.Nullable;

/** Common entrypoint, run on both the client and the dedicated server. */
public final class Bikemod implements ModInitializer {
  public static final String MOD_ID = "bikemod";

  private static @Nullable String nickname() {
    return null;
  }

  @Override
  public void onInitialize() {
    if (nickname().isEmpty()) {
      throw new IllegalStateException("empty nickname");
    }
  }
}
