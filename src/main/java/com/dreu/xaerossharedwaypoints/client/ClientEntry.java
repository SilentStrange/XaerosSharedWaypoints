package com.dreu.xaerossharedwaypoints.client;

import com.dreu.xaerossharedwaypoints.mixin.GuiAddWaypointAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.world.MinimapWorld;

import java.util.ArrayList;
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
  private static Screen shareScreen;
  private static ShareButton shareButton;
  private static boolean sharedInitially;

  private ClientEntry() {}

  @SubscribeEvent
  public static void onClientTick(TickEvent.ClientTickEvent event) {
    if (event.phase == TickEvent.Phase.END) run(XaeroSync::tick);
  }

  @SubscribeEvent
  public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
    failures = 0;
    stopped = false;
    shareScreen = null;
    shareButton = null;
    run(XaeroSync::clear);
  }

  @SubscribeEvent
  public static void onScreenInit(ScreenEvent.Init.Post event) {
    if (!(event.getScreen() instanceof GuiAddWaypointAccessor gui)) return;
    Screen screen = event.getScreen();
    boolean shared;
    if (screen != shareScreen) {
      shareScreen = screen;
      sharedInitially = !gui.isAdding() && allShared(gui.getWaypointsEdited());
      shared = gui.isAdding() || sharedInitially;
    } else {
      shared = shareButton.shared();
    }
    boolean several = gui.getEditForms().size() > 1;
    shareButton = new ShareButton(screen.width / 2 + (several ? 104 : 106), several ? 104 : 56, several ? 76 : 99, shared, () -> canShare(world(gui)));
    event.addListener(shareButton);

    Button original = gui.getConfirmButton();
    ShareButton button = shareButton;
    Button wrapped = Button.builder(original.getMessage(), pressed -> {
          original.onPress();
          if (button.shared() != sharedInitially) setShared(world(gui), new ArrayList<>(gui.getWaypointsEdited()), button.shared());
        })
        .bounds(original.getX(), original.getY(), original.getWidth(), original.getHeight())
        .build();
    wrapped.active = original.active;
    event.removeListener(original);
    event.addListener(wrapped);
    gui.setConfirmButton(wrapped);
  }

  public static void receive(Object packet) {
    run(() -> XaeroSync.receive(packet));
  }

  private static boolean canShare(MinimapWorld world) {
    return test(() -> XaeroSync.canShare(world));
  }

  private static boolean allShared(List<Waypoint> waypoints) {
    return test(() -> !waypoints.isEmpty() && waypoints.stream().allMatch(XaeroSync::isShared));
  }

  private static void setShared(MinimapWorld world, List<Waypoint> waypoints, boolean share) {
    run(() -> XaeroSync.setShared(world, waypoints, share));
  }

  private static MinimapWorld world(GuiAddWaypointAccessor gui) {
    return gui.getManager().getWorld(gui.getWorlds().getCurrentKey());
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
