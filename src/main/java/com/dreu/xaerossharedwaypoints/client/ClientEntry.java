package com.dreu.xaerossharedwaypoints.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.world.MinimapWorld;

import java.util.List;
import java.util.function.BooleanSupplier;

import static com.dreu.xaerossharedwaypoints.SharedWaypoints.LogLevel.ERROR;
import static com.dreu.xaerossharedwaypoints.SharedWaypoints.LogLevel.WARN;
import static com.dreu.xaerossharedwaypoints.SharedWaypoints.MODID;
import static net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.FORGE;

@SuppressWarnings("unused")
@Mod.EventBusSubscriber(modid = MODID, bus = FORGE, value = Dist.CLIENT)
public final class ClientEntry {
  private static final int RETRIES = 2;
  private static int failures;
  private static boolean stopped;

  private ClientEntry() {}

  @SubscribeEvent
  public static void onClientTick(TickEvent.ClientTickEvent event) {
    if (event.phase == TickEvent.Phase.END) run(XaeroSync::tick);
  }

  @SubscribeEvent
  public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
    failures = 0;
    stopped = false;
    run(XaeroSync::clear);
  }

  public static void receive(Object packet) {
    run(() -> XaeroSync.receive(packet));
  }

  public static boolean canShare(MinimapWorld world) {
    return test(() -> XaeroSync.canShare(world));
  }

  public static boolean allShared(List<Waypoint> waypoints) {
    return test(() -> !waypoints.isEmpty() && waypoints.stream().allMatch(XaeroSync::isShared));
  }

  public static void setShared(MinimapWorld world, List<Waypoint> waypoints, boolean share) {
    run(() -> XaeroSync.setShared(world, waypoints, share));
  }

  private static boolean test(BooleanSupplier supplier) {
    boolean[] result = {false};
    run(() -> result[0] = supplier.getAsBoolean());
    return result[0];
  }

  private static void run(Runnable runnable) {
    if (stopped) return;
    try {
      runnable.run();
    } catch (LinkageError e) {
      stop("This version does not support Xaero's Minimap " + minimapVersion() + ". Use Minimap 26.6.0 or update Xaeros Shared Waypoints.", e);
    } catch (RuntimeException e) {
      if (++failures > RETRIES) {
        stop("Xaeros Waypoint sharing disabled due to unresolved error", e);
        return;
      }
      WARN.log("Unexpected Exception during waypoint sync | Exception: {} | Resyncing... ({}/{})", e.getMessage(), failures, RETRIES);
      try {
        XaeroSync.recover();
      } catch (RuntimeException | LinkageError recoverException) {
        stop("Could not resync after error", recoverException);
      }
    }
  }

  private static void stop(String message, Throwable e) {
    stopped = true;
    ERROR.log("{} | Exception: {} | Disabling waypoint sharing until next join...", message, e.getMessage(), e);
    Minecraft minecraft = Minecraft.getInstance();
    if (minecraft.player != null)
      minecraft.player.displayClientMessage(Component.literal("[Xaeros Shared Waypoints] ").withStyle(ChatFormatting.GOLD)
          .append(Component.literal(message)), false);
  }

  private static String minimapVersion() {
    return ModList.get().getModContainerById("xaerominimap").map(container -> container.getModInfo().getVersion().toString()).orElse("?");
  }
}
