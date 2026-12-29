package com.dreu.xaerossharedwaypoints.mixin;

import net.minecraft.client.gui.components.Button;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import xaero.common.gui.GuiAddWaypoint;
import xaero.common.gui.GuiWaypointWorlds;
import xaero.common.gui.WaypointEditForm;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.world.MinimapWorldManager;

import java.util.ArrayList;

@Mixin(value = GuiAddWaypoint.class, remap = false)
public interface GuiAddWaypointAccessor {
  @Accessor("waypointsEdited")
  ArrayList<Waypoint> getWaypointsEdited();

  @Accessor("editForms")
  ArrayList<WaypointEditForm> getEditForms();

  @Accessor("worlds")
  GuiWaypointWorlds getWorlds();

  @Accessor("manager")
  MinimapWorldManager getManager();

  @Accessor("adding")
  boolean isAdding();

  @Accessor("confirmButton")
  Button getConfirmButton();

  @Accessor("confirmButton")
  void setConfirmButton(Button button);
}
