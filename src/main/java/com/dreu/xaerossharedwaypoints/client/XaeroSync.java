package com.dreu.xaerossharedwaypoints.client;

import com.dreu.xaerossharedwaypoints.PacketHandler.DeletePacket;
import com.dreu.xaerossharedwaypoints.PacketHandler.HelloS2CPacket;
import com.dreu.xaerossharedwaypoints.PacketHandler.UpsertPacket;
import com.dreu.xaerossharedwaypoints.SharedWp;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaero.hud.minimap.world.MinimapWorld;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.dreu.xaerossharedwaypoints.PacketHandler.sendToServer;
import static com.dreu.xaerossharedwaypoints.SharedWaypoints.LogLevel.WARN;

final class XaeroSync {
  private static final int POLL_TICKS = 10;
  private static final Gson GSON = new Gson();
  private static final Type FILE_TYPE = new TypeToken<Map<String, KnownWorld>>() {}.getType();
  private static final Map<String, Map<String, SharedWp>> serverCopy = new HashMap<>();
  private static final List<Object> inbox = new ArrayList<>();
  private static final Map<String, Tracked> tracked = new LinkedHashMap<>();
  private static String store;
  private static int ticks;
  private static MinimapWorld bound;
  private static String boundDim;
  private static Map<String, KnownWorld> known;
  private static boolean knownDirty;

  private XaeroSync() {}

  private record Tracked(Waypoint waypoint, SharedWp last) {}

  record Known(String set, String key) {}

  record KnownWorld(String store, Map<String, Known> shared) {}

  static void receive(Object packet) {
    if (packet instanceof HelloS2CPacket hello) {
      store = hello.store();
      return;
    }
    if (packet instanceof UpsertPacket upsert) {
      serverCopy.computeIfAbsent(upsert.dim(), key -> new LinkedHashMap<>()).put(upsert.sharedWp().id(), upsert.sharedWp());
    } else if (packet instanceof DeletePacket delete) {
      Map<String, SharedWp> map = serverCopy.get(delete.dim());
      if (map != null) map.remove(delete.id());
    }
    if (store != null) inbox.add(packet);
  }

  static void clear() {
    knownDirty = true;
    saveKnown();
    store = null;
    serverCopy.clear();
    inbox.clear();
    unbind();
  }

  static void recover() {
    inbox.clear();
    unbind();
  }

  static void tick() {
    if (store == null || ++ticks < POLL_TICKS) return;
    Screen screen = Minecraft.getInstance().screen;
    if (screen != null && screen.getClass().getName().startsWith("xaero.")) return;
    MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
    if (session == null) return;
    ticks = 0;

    diff();
    boolean changed = !inbox.isEmpty();
    MinimapWorld world = session.getWorldManager().getAutoWorld();
    if (world != bound) {
      saveKnown();
      bind(world);
      inbox.clear();
      changed = true;
    }
    for (Object packet : inbox) apply(packet);
    inbox.clear();
    if (changed && bound != null) {
      try {
        session.getWorldManagerIO().saveWorld(bound);
      } catch (IOException e) {
        WARN.log("Cannot save Xaero waypoints for world [{}] | Exception: {} | Retrying on next change...", worldKey(bound), e.getMessage());
      }
    }
    saveKnown();
  }

  static boolean canShare(MinimapWorld world) {
    return store != null && world != null && world == bound;
  }

  static boolean isShared(Waypoint waypoint) {
    return idOf(waypoint) != null;
  }

  static void setShared(MinimapWorld world, List<Waypoint> waypoints, boolean share) {
    if (!canShare(world)) return;
    Map<Waypoint, String> where = locate();
    for (Waypoint waypoint : waypoints) {
      String id = idOf(waypoint);
      String set = where.get(waypoint);
      if (share && id == null && set != null && shareable(waypoint)) {
        SharedWp now = read(UUID.randomUUID().toString(), set, waypoint);
        tracked.put(now.id(), new Tracked(waypoint, now));
        sendToServer(new UpsertPacket(boundDim, now));
      } else if (!share && id != null) {
        tracked.remove(id);
        knownDirty = true;
        sendToServer(new DeletePacket(boundDim, id));
      }
    }
  }

  private static void bind(MinimapWorld world) {
    unbind();
    if (world == null || world.getDimId() == null) return;
    bound = world;
    boundDim = world.getDimId().location().toString();

    Map<Waypoint, String> where = locate();
    Map<String, List<Waypoint>> local = new HashMap<>();
    where.forEach((waypoint, set) -> {
      if (shareable(waypoint)) local.computeIfAbsent(set + '\u0000' + read("", set, waypoint).key(), key -> new ArrayList<>()).add(waypoint);
    });
    KnownWorld knownWorld = known().get(worldKey(world));
    Map<String, Known> mine = knownWorld == null || knownWorld.shared() == null ? Map.of() : knownWorld.shared();
    Map<String, SharedWp> server = serverCopy.getOrDefault(boundDim, Map.of());

    if (Objects.equals(knownWorld == null ? null : knownWorld.store(), store)) {
      mine.forEach((id, entry) -> {
        if (server.containsKey(id)) return;
        Waypoint waypoint = take(local, entry.set(), entry.key());
        if (waypoint != null) removeEverywhere(waypoint);
      });
    }
    for (SharedWp sharedWp : server.values()) {
      Known entry = mine.get(sharedWp.id());
      Waypoint waypoint = entry == null ? null : take(local, entry.set(), entry.key());
      if (waypoint == null) waypoint = take(local, sharedWp.set(), sharedWp.key());
      place(sharedWp, waypoint, where);
    }
    knownDirty = true;
  }

  private static void unbind() {
    bound = null;
    boundDim = null;
    tracked.clear();
  }

  private static void diff() {
    if (bound == null) return;
    Map<Waypoint, String> where = locate();
    for (Map.Entry<String, Tracked> entry : new ArrayList<>(tracked.entrySet())) {
      String id = entry.getKey();
      Waypoint waypoint = entry.getValue().waypoint();
      String set = where.get(waypoint);
      if (set == null || waypoint.isTemporary()) {
        tracked.remove(id);
        knownDirty = true;
        sendToServer(new DeletePacket(boundDim, id));
        continue;
      }
      SharedWp now = read(id, set, waypoint);
      if (!now.equals(entry.getValue().last())) {
        tracked.put(id, new Tracked(waypoint, now));
        knownDirty = true;
        sendToServer(new UpsertPacket(boundDim, now));
      }
    }
  }

  private static void apply(Object packet) {
    if (packet instanceof UpsertPacket upsert) {
      if (!upsert.dim().equals(boundDim)) return;
      Tracked existing = tracked.get(upsert.sharedWp().id());
      place(upsert.sharedWp(), existing == null ? null : existing.waypoint(), locate());
    } else if (packet instanceof DeletePacket delete) {
      if (!delete.dim().equals(boundDim)) return;
      Tracked existing = tracked.remove(delete.id());
      if (existing != null) removeEverywhere(existing.waypoint());
    }
    knownDirty = true;
  }

  private static void place(SharedWp sharedWp, Waypoint waypoint, Map<Waypoint, String> where) {
    if (waypoint == null) {
      waypoint = new Waypoint(sharedWp.x(), sharedWp.y(), sharedWp.z(), sharedWp.name(), sharedWp.symbol(), sharedWp.color());
      setNamed(sharedWp.set()).add(waypoint);
    } else if (!sharedWp.set().equals(where.get(waypoint))) {
      removeEverywhere(waypoint);
      setNamed(sharedWp.set()).add(waypoint);
    }
    applyTo(waypoint, sharedWp);
    tracked.put(sharedWp.id(), new Tracked(waypoint, sharedWp));
  }

  private static Map<String, KnownWorld> known() {
    if (known != null) return known;
    known = new HashMap<>();
    Path file = knownFile();
    if (!Files.exists(file)) return known;
    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      Map<String, KnownWorld> saved = GSON.fromJson(reader, FILE_TYPE);
      if (saved != null) known.putAll(saved);
    } catch (Exception e) {
      WARN.log("Cannot parse client file [{}] | Exception: {} | Ignoring file and matching shared waypoints by name and position...", file, e.getMessage());
    }
    return known;
  }

  private static void saveKnown() {
    if (!knownDirty || bound == null) return;
    knownDirty = false;
    Map<String, SharedWp> server = serverCopy.getOrDefault(boundDim, Map.of());
    Map<Waypoint, String> where = locate();
    Map<String, Known> mine = new LinkedHashMap<>();
    tracked.forEach((id, entry) -> {
      if (!server.containsKey(id)) return;
      String set = where.get(entry.waypoint());
      SharedWp now = set == null ? entry.last() : read(id, set, entry.waypoint());
      mine.put(id, new Known(now.set(), now.key()));
    });
    known().put(worldKey(bound), new KnownWorld(store, mine));
    Path file = knownFile();
    Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
    try {
      Files.createDirectories(file.getParent());
      try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
        GSON.toJson(known, FILE_TYPE, writer);
      }
      Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      WARN.log("Cannot save client file [{}] | Exception: {} | Keeping previous file...", file, e.getMessage());
    }
  }

  private static Path knownFile() {
    return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("xaeros_shared_waypoints-client.json");
  }

  private static String worldKey(MinimapWorld world) {
    return world.getFullPath().toString().toLowerCase(Locale.ROOT);
  }

  private static Map<Waypoint, String> locate() {
    Map<Waypoint, String> where = new HashMap<>();
    for (WaypointSet set : bound.getIterableWaypointSets())
      for (Waypoint waypoint : set.getWaypoints()) where.put(waypoint, set.getName());
    return where;
  }

  private static String idOf(Waypoint waypoint) {
    for (Map.Entry<String, Tracked> entry : tracked.entrySet())
      if (entry.getValue().waypoint() == waypoint) return entry.getKey();
    return null;
  }

  private static Waypoint take(Map<String, List<Waypoint>> local, String set, String key) {
    List<Waypoint> list = local.get(set + '\u0000' + key);
    return list == null || list.isEmpty() ? null : list.remove(0);
  }

  private static WaypointSet setNamed(String name) {
    if (bound.getWaypointSet(name) == null) bound.addWaypointSet(name);
    return bound.getWaypointSet(name);
  }

  private static void removeEverywhere(Waypoint waypoint) {
    for (WaypointSet set : bound.getIterableWaypointSets()) set.remove(waypoint);
  }

  private static boolean shareable(Waypoint waypoint) {
    return !waypoint.isTemporary() && !waypoint.isServerWaypoint() && !waypoint.isThirdParty() && waypoint.getPurpose() == WaypointPurpose.NORMAL;
  }

  private static void applyTo(Waypoint waypoint, SharedWp sharedWp) {
    waypoint.setX(sharedWp.x());
    waypoint.setY(sharedWp.y());
    waypoint.setZ(sharedWp.z());
    waypoint.setName(sharedWp.name());
    waypoint.setSymbol(sharedWp.symbol());
    waypoint.setColor(sharedWp.color());
    waypoint.setYIncluded(sharedWp.yIncluded());
    waypoint.setRotation(sharedWp.rotation());
    waypoint.setYaw(sharedWp.yaw());
  }

  private static SharedWp read(String id, String set, Waypoint waypoint) {
    return new SharedWp(id, set, Objects.toString(waypoint.getName(), ""), Objects.toString(waypoint.getSymbol(), ""), waypoint.getX(), waypoint.getY(), waypoint.getZ(), waypoint.getColor(), waypoint.isYIncluded(), waypoint.isRotation(), waypoint.getYaw());
  }
}
