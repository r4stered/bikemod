package io.github.r4stered.bikemod.client;

import net.fabricmc.api.ClientModInitializer;

/** Client entrypoint, run only on the physical client. */
public final class BikemodClient implements ClientModInitializer {
  @Override
  public void onInitializeClient() {
    io.github.r4stered.bikemod.client.prototype.PrototypeRidingClient.init();
  }
}
