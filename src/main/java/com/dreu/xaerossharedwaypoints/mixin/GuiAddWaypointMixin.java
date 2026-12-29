package com.dreu.xaerossharedwaypoints.mixin;

import com.dreu.xaerossharedwaypoints.client.ClientEntry;
import com.dreu.xaerossharedwaypoints.client.ShareCheckbox;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.gui.GuiAddWaypoint;
import xaero.common.gui.GuiWaypointWorlds;
import xaero.common.gui.WaypointEditForm;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.world.MinimapWorld;
import xaero.hud.minimap.world.MinimapWorldManager;
import xaero.lib.client.gui.ScreenBase;

import java.util.ArrayList;

@SuppressWarnings("unused")
@Mixin(GuiAddWaypoint.class)
public abstract class GuiAddWaypointMixin extends Screen {
  @Shadow(remap = false)
  private ArrayList<Waypoint> waypointsEdited;
  @Shadow(remap = false)
  private ArrayList<WaypointEditForm> editForms;
  @Shadow(remap = false)
  private GuiWaypointWorlds worlds;
  @Shadow(remap = false)
  private MinimapWorldManager manager;
  @Shadow(remap = false)
  private boolean adding;
  @Shadow(remap = false)
  protected Button confirmButton;

  @Unique
  private boolean xsw$initial;
  @Unique
  private ShareCheckbox xsw$box;

  protected GuiAddWaypointMixin() {
    super(null);
  }

  @Inject(method = "init", at = @At("TAIL"))
  private void onInit(CallbackInfo ci) {
    if (xsw$box == null) xsw$initial = !adding && ClientEntry.allShared(waypointsEdited);
    boolean selected = xsw$box != null ? xsw$box.selected() : adding || xsw$initial;
    boolean several = editForms.size() > 1;
    xsw$box = new ShareCheckbox(width / 2 + (several ? 104 : 106), several ? 104 : 56, several ? 76 : 99, selected, () -> ClientEntry.canShare(xsw$world()));
    addRenderableWidget(xsw$box);

    Button original = confirmButton;
    Button wrapped = Button.builder(original.getMessage(), button -> {
          original.onPress();
          boolean share = xsw$box.selected();
          if (share != xsw$initial) ClientEntry.setShared(xsw$world(), new ArrayList<>(waypointsEdited), share);
        })
        .bounds(original.getX(), original.getY(), original.getWidth(), original.getHeight())
        .build();
    wrapped.active = original.active;
    ((ScreenBase) (Object) this).replaceRenderableWidget(original, wrapped);
    confirmButton = wrapped;
  }

  @Unique
  private MinimapWorld xsw$world() {
    return manager.getWorld(worlds.getCurrentKey());
  }
}
