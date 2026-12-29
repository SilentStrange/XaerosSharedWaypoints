package com.dreu.xaerossharedwaypoints;

import com.dreu.xaerossharedwaypoints.client.ClientEntry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

import static com.dreu.xaerossharedwaypoints.SharedWaypoints.MODID;

public final class PacketHandler {
  private static final String PROTOCOL_VERSION = "3";
  public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
      new ResourceLocation(MODID, "main"),
      () -> PROTOCOL_VERSION,
      NetworkRegistry.acceptMissingOr(PROTOCOL_VERSION),
      NetworkRegistry.acceptMissingOr(PROTOCOL_VERSION)
  );

  private PacketHandler() {}

  public static void register() {
    CHANNEL.registerMessage(0, HelloS2CPacket.class, HelloS2CPacket::toBytes, HelloS2CPacket::new, PacketHandler::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    CHANNEL.registerMessage(1, UpsertPacket.class, UpsertPacket::toBytes, UpsertPacket::new, PacketHandler::handle);
    CHANNEL.registerMessage(2, DeletePacket.class, DeletePacket::toBytes, DeletePacket::new, PacketHandler::handle);
  }

  public record HelloS2CPacket(String store) {
    HelloS2CPacket(FriendlyByteBuf buf) {
      this(buf.readUtf());
    }

    void toBytes(FriendlyByteBuf buf) {
      buf.writeUtf(store);
    }
  }

  public record UpsertPacket(String dim, SharedWp sharedWp) {
    UpsertPacket(FriendlyByteBuf buf) {
      this(buf.readUtf(), new SharedWp(buf));
    }

    void toBytes(FriendlyByteBuf buf) {
      buf.writeUtf(dim);
      sharedWp.toBytes(buf);
    }
  }

  public record DeletePacket(String dim, String id) {
    DeletePacket(FriendlyByteBuf buf) {
      this(buf.readUtf(), buf.readUtf());
    }

    void toBytes(FriendlyByteBuf buf) {
      buf.writeUtf(dim);
      buf.writeUtf(id);
    }
  }

  private static void handle(Object packet, Supplier<NetworkEvent.Context> context) {
    ServerPlayer sender = context.get().getSender();
    context.get().enqueueWork(() -> {
      if (sender != null) ServerStore.receive(sender, packet);
      else ClientEntry.receive(packet);
    });
    context.get().setPacketHandled(true);
  }

  static void sendTo(ServerPlayer player, Object packet) {
    if (CHANNEL.isRemotePresent(player.connection.connection))
      CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
  }

  public static void sendToServer(Object packet) {
    CHANNEL.sendToServer(packet);
  }
}
