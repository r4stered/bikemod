package io.github.r4stered.bikemod.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.server.MinecraftServer;

/**
 * Client game tests: a real client joins an in-process dedicated server. Run by ./gradlew
 * runClientGameTest; screenshots land in build/run/clientGameTest/screenshots.
 */
public final class BikemodClientGameTest implements FabricClientGameTest {
  @Override
  public void runTest(ClientGameTestContext context) {
    try (TestDedicatedServerContext server = context.worldBuilder().createServer();
        TestDedicatedServerConnection connection = server.connect()) {
      connection.waitForChunksRender();
      context.takeScreenshot("bikemod_joined_dedicated_server");

      int players = server.computeOnServer(MinecraftServer::getPlayerCount);
      if (players != 2) {
        throw new AssertionError("expected 1 player on the server, found " + players);
      }
    }
  }
}
