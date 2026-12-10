package io.github.r4stered.bikemod.datagen;

import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricLanguageProvider;
import net.minecraft.core.HolderLookup;

/** Generates assets/bikemod/lang/en_us.json. Empty until bikemod has something to name. */
final class BikemodEnglishLanguageProvider extends FabricLanguageProvider {
  BikemodEnglishLanguageProvider(
      FabricPackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
    super(output, "en_us", registries);
  }

  @Override
  public void generateTranslations(HolderLookup.Provider registries, TranslationBuilder builder) {}
}
