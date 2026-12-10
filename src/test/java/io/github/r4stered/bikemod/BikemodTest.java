package io.github.r4stered.bikemod;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.junit.jupiter.api.Test;

class BikemodTest {
  @Test
  void loaderFindsBikemodUnderItsDisplayName() {
    ModContainer mod = FabricLoader.getInstance().getModContainer(Bikemod.MOD_ID).orElseThrow();

    assertEquals("bikemod", mod.getMetadata().getId());
    assertEquals("Bikemod", mod.getMetadata().getName());
  }
}
