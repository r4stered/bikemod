package io.github.r4stered.bikemod.gametest;

import io.github.r4stered.bikemod.prototype.ProtoBicycle;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/** PROTOTYPE, throw away. Smoke test: spawn, ride forward, steer, look at it from outside. */
public final class PrototypeRidingClientGameTest implements FabricClientGameTest {
  @Override
  public void runTest(ClientGameTestContext context) {
    try (TestDedicatedServerContext server = context.worldBuilder().createServer();
        TestDedicatedServerConnection connection = server.connect()) {
      connection.waitForChunksRender();
      for (String variant : new String[] {"a", "b", "c"}) {
        server.runCommand("prototype ride variant " + variant);
        server.runCommand("kill @e[type=bikemod:proto_bicycle]");
        server.runCommand("execute as @p at @p run prototype ride spawn");
        context.waitTicks(10);
        context.getInput().holdKey(options -> options.keyUp);
        context.waitTicks(60);
        String straight = context.computeOnClient(PrototypeRidingClientGameTest::report);
        context.getInput().holdKey(options -> options.keyRight);
        context.waitTicks(20);
        String turning = context.computeOnClient(PrototypeRidingClientGameTest::report);
        context.takeScreenshot("prototype_riding_" + variant + "_turning");
        context.getInput().releaseKey(options -> options.keyRight);
        context.getInput().releaseKey(options -> options.keyUp);
        context.getInput().holdKey(options -> options.keyDown);
        context.waitTicks(30);
        String braked = context.computeOnClient(PrototypeRidingClientGameTest::report);
        context.getInput().releaseKey(options -> options.keyDown);
        System.out.println(
            "PROTOTYPE "
                + variant
                + ": straight "
                + straight
                + " | turning "
                + turning
                + " | braked "
                + braked);
        if (!straight.startsWith("riding")) {
          throw new AssertionError("not riding in variant " + variant + ": " + straight);
        }
      }
    }
  }

  private static String report(net.minecraft.client.Minecraft client) {
    if (client.player == null || !(client.player.getVehicle() instanceof ProtoBicycle bike)) {
      return "not riding";
    }
    return String.format(
        java.util.Locale.ROOT,
        "riding %.2f b/s yaw %.0f lean %.0f",
        bike.state().speed * 20.0,
        bike.getYRot(),
        bike.renderLean);
  }
}
