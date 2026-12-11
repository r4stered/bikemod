package io.github.r4stered.bikemod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import org.junit.jupiter.api.Test;

class BikemodTest {
  @Test
  void modIdNamesTheModThatFabricModJsonDeclares() {
    Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(Bikemod.MOD_ID);

    // Fails if MOD_ID drifts from the "id" in src/main/resources/fabric.mod.json.
    assertTrue(mod.isPresent(), "no loaded mod has the id " + Bikemod.MOD_ID);
    // The expected name is the literal "name" written in fabric.mod.json.
    assertEquals("Bikemod", mod.orElseThrow().getMetadata().getName());
  }

  @Test
  void plantedFailure() {
    assertEquals("bike", Bikemod.MOD_ID, "planted failing unit test");
  }
}
