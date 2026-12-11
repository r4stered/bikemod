package io.github.r4stered.bikemod.datagen;

import io.github.r4stered.bikemod.Bikemod;
import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;

/** Generates bikemod's resources into src/main/generated. Lives outside the shipped jar. */
public final class BikemodDataGenerator implements DataGeneratorEntrypoint {
  @Override
  public void onInitializeDataGenerator(FabricDataGenerator generator) {
    FabricDataGenerator.Pack pack = generator.createPack();
    pack.addProvider(BikemodEnglishLanguageProvider::new);
  }

  // This entrypoint belongs to the bikemod-datagen mod, but what it generates is bikemod's.
  @Override
  public String getEffectiveModId() {
    return Bikemod.MOD_ID;
  }
}
