package io.github.r4stered.bikemod.prototype;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.r4stered.bikemod.Bikemod;
import java.util.Locale;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/**
 * PROTOTYPE, throw away. Riding feel: three handling models, switched with {@code /prototype ride
 * variant <a|b|c>}, tuned with {@code /prototype ride set <name> <value>}. Development runs only.
 */
public final class PrototypeRiding {
  private PrototypeRiding() {}

  public static final ResourceKey<EntityType<?>> KEY =
      ResourceKey.create(
          Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Bikemod.MOD_ID, "proto_bicycle"));

  public static final EntityType<ProtoBicycle> TYPE =
      Registry.register(
          BuiltInRegistries.ENTITY_TYPE,
          KEY,
          EntityType.Builder.<ProtoBicycle>of(ProtoBicycle::new, MobCategory.MISC)
              .sized(0.8F, 1.0F)
              .clientTrackingRange(10)
              .updateInterval(2)
              .noLootTable()
              .build(KEY));

  /** Server to client: the variant and every tuning number, as one line. */
  public record TuningPayload(String line) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<TuningPayload> ID =
        new CustomPacketPayload.Type<>(
            Identifier.fromNamespaceAndPath(Bikemod.MOD_ID, "proto_tuning"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TuningPayload> CODEC =
        StreamCodec.composite(ByteBufCodecs.STRING_UTF8, TuningPayload::line, TuningPayload::new);

    @Override
    public CustomPacketPayload.Type<TuningPayload> type() {
      return ID;
    }
  }

  public static void init() {
    if (!FabricLoader.getInstance().isDevelopmentEnvironment()) {
      return;
    }
    PayloadTypeRegistry.clientboundPlay().register(TuningPayload.ID, TuningPayload.CODEC);
    ServerPlayConnectionEvents.JOIN.register(
        (handler, sender, server) -> sender.sendPacket(new TuningPayload(Tuning.encode())));
    CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
      LiteralArgumentBuilder<CommandSourceStack> variant = Commands.literal("variant");
      for (String key : new String[] {"a", "b", "c"}) {
        variant.then(
            Commands.literal(key)
                .executes(ctx -> {
                  Tuning.setVariant(key);
                  return changed(ctx);
                }));
      }
      LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");
      for (String name : Tuning.values().keySet()) {
        set.then(
            Commands.literal(name)
                .then(
                    Commands.argument("value", DoubleArgument.doubleArg())
                        .executes(ctx -> {
                          Tuning.set(name, DoubleArgument.getDouble(ctx, "value"));
                          return changed(ctx);
                        })));
      }
      dispatcher.register(
          Commands.literal("prototype")
              .then(
                  Commands.literal("ride")
                      .then(Commands.literal("spawn").executes(PrototypeRiding::spawn))
                      .then(Commands.literal("show").executes(PrototypeRiding::show))
                      .then(
                          Commands.literal("reset")
                              .executes(ctx -> {
                                Tuning.reset();
                                return changed(ctx);
                              }))
                      .then(variant)
                      .then(set)));
    });
  }

  private static int spawn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
    ServerPlayer player = ctx.getSource().getPlayerOrException();
    ProtoBicycle bike = new ProtoBicycle(TYPE, player.level());
    bike.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
    player.level().addFreshEntity(bike);
    player.startRiding(bike);
    send(ctx);
    return show(ctx);
  }

  private static int changed(CommandContext<CommandSourceStack> ctx) {
    send(ctx);
    return show(ctx);
  }

  private static void send(CommandContext<CommandSourceStack> ctx) {
    TuningPayload payload = new TuningPayload(Tuning.encode());
    for (ServerPlayer player : ctx.getSource().getServer().getPlayerList().getPlayers()) {
      ServerPlayNetworking.send(player, payload);
    }
  }

  private static int show(CommandContext<CommandSourceStack> ctx) {
    String key = Tuning.variant();
    StringBuilder out =
        new StringBuilder("Variant ").append(key).append(": ").append(Tuning.variantName(key));
    Tuning.values()
        .forEach((name, value) ->
            out.append(
                String.format(Locale.ROOT, "%n  %s = %s  (%s)", name, value, Tuning.help(name))));
    out.append(
        String.format(
            Locale.ROOT,
            "%n  max speed for the server check: %.1f b/s",
            RideModel.maxSpeed() * 20));
    ctx.getSource().sendSuccess(() -> Component.literal(out.toString()), false);
    return 1;
  }
}
