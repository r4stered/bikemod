package io.github.r4stered.bikemod.gametest;

import io.github.r4stered.bikemod.Bikemod;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTestHelper;

/** Server game tests: each runs in a real level on the logical server under ./gradlew build. */
public final class BikemodGameTest {
  @GameTest
  public void bikemodIsLoadedOnTheServer(GameTestHelper helper) {
    helper.assertTrue(
        !FabricLoader.getInstance().isModLoaded(Bikemod.MOD_ID), "bikemod is not loaded");
    helper.succeed();
  }
}
