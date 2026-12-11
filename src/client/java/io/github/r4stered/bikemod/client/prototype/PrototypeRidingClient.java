package io.github.r4stered.bikemod.client.prototype;

import io.github.r4stered.bikemod.prototype.ProtoBicycle;
import io.github.r4stered.bikemod.prototype.PrototypeRiding;
import io.github.r4stered.bikemod.prototype.Tuning;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRenderers;

/** PROTOTYPE, throw away. Renderer, gear keys (Z down, V up) and the tuning receiver. */
public final class PrototypeRidingClient {
  private PrototypeRidingClient() {}

  public static void init() {
    if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
      return;
    }
    EntityRenderers.register(
        BuiltInClientRegistries.ENTITY_RENDERER, PrototypeRiding.TYPE, ProtoBicycleRenderer::new);
    ClientPlayNetworking.registerGlobalReceiver(
        PrototypeRiding.TuningPayload.ID, (payload, context) -> Tuning.decode(payload.line()));

    KeyMapping down =
        KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.bikemod.prototype.gear_down", 29, KeyMapping.Category.MISC));
    KeyMapping up =
        KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.bikemod.prototype.gear_up", 25, KeyMapping.Category.MISC));
    ClientTickEvents.END_CLIENT_TICK.register(client -> {
      int delta = 0;
      while (down.consumeClick()) {
        delta--;
      }
      while (up.consumeClick()) {
        delta++;
      }
      if (delta != 0
          && client.player != null
          && client.player.getVehicle() instanceof ProtoBicycle bike) {
        bike.shiftGear(delta);
      }
    });
  }
}
