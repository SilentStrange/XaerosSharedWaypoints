package com.dreu.xaerossharedwaypoints;

import com.dreu.xaerossharedwaypoints.PacketHandler.DeletePacket;
import com.dreu.xaerossharedwaypoints.PacketHandler.HelloS2CPacket;
import com.dreu.xaerossharedwaypoints.PacketHandler.UpsertPacket;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.dreu.xaerossharedwaypoints.PacketHandler.sendTo;
import static com.dreu.xaerossharedwaypoints.SharedWaypoints.LogLevel.ERROR;
import static com.dreu.xaerossharedwaypoints.SharedWaypoints.MODID;
import static net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.FORGE;

@SuppressWarnings("unused")
@Mod.EventBusSubscriber(modid = MODID, bus = FORGE)
public final class ServerStore {
  private static final String FILE = "xaeros_shared_waypoints.json";
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  private static final Map<String, Map<String, SharedWp>> DATA = new LinkedHashMap<>();
  private static String store;

  private ServerStore() {}

  record Saved(String store, Map<String, List<SharedWp>> waypoints) {}

  @SubscribeEvent
  public static void onServerStarted(ServerStartedEvent event) {
    MinecraftServer server = event.getServer();
    DATA.clear();
    store = null;
    Path file = file(server);
    if (Files.exists(file)) {
      try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
        Saved saved = GSON.fromJson(reader, Saved.class);
        saved.waypoints().forEach((dim, list) -> {
          for (SharedWp sharedWp : list)
            if (sharedWp.id() != null && sharedWp.set() != null && sharedWp.name() != null && sharedWp.symbol() != null)
              waypoints(dim).put(sharedWp.id(), sharedWp);
        });
        store = saved.store();
      } catch (Exception e) {
        DATA.clear();
        Path copy = file.resolveSibling(FILE + ".broken-" + System.currentTimeMillis());
        try {
          Files.move(file, copy);
        } catch (IOException ignored) {
        }
        ERROR.log("Cannot parse shared waypoints [{}] | Exception: {} | Moving to [{}] and starting with no shared waypoints...", file, e.getMessage(), copy);
      }
    }
    if (store == null) {
      store = UUID.randomUUID().toString();
      save(server);
    }
  }

  @SubscribeEvent
  public static void onPlayerJoin(PlayerEvent.PlayerLoggedInEvent event) {
    if (event.getEntity() instanceof ServerPlayer serverPlayer) {
      DATA.forEach((dim, map) -> map.values().forEach(sharedWp -> sendTo(serverPlayer, new UpsertPacket(dim, sharedWp))));
      sendTo(serverPlayer, new HelloS2CPacket(store));
    }
  }

  static void receive(ServerPlayer sender, Object packet) {
    if (packet instanceof UpsertPacket upsert) {
      waypoints(upsert.dim()).put(upsert.sharedWp().id(), upsert.sharedWp());
    } else if (packet instanceof DeletePacket delete) {
      if (waypoints(delete.dim()).remove(delete.id()) == null) return;
    } else {
      return;
    }
    save(sender.server);
    for (ServerPlayer player : sender.server.getPlayerList().getPlayers()) sendTo(player, packet);
  }

  private static void save(MinecraftServer server) {
    Map<String, List<SharedWp>> out = new LinkedHashMap<>();
    DATA.forEach((dim, map) -> out.put(dim, new ArrayList<>(map.values())));
    Path file = file(server);
    Path temporary = file.resolveSibling(FILE + ".tmp");
    try {
      try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
        GSON.toJson(new Saved(store, out), writer);
      }
      Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      ERROR.log("Cannot save shared waypoints [{}] | Exception: {} | Keeping previous file...", file, e.getMessage());
    }
  }

  private static Map<String, SharedWp> waypoints(String dim) {
    return DATA.computeIfAbsent(dim, key -> new LinkedHashMap<>());
  }

  private static Path file(MinecraftServer server) {
    return server.getWorldPath(LevelResource.ROOT).resolve(FILE);
  }
}
