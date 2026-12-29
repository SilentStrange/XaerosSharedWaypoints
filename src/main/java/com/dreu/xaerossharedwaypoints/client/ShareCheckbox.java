package com.dreu.xaerossharedwaypoints.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

public class ShareCheckbox extends Checkbox {
  private final BooleanSupplier enabled;

  public ShareCheckbox(int x, int y, int width, boolean selected, BooleanSupplier enabled) {
    super(x, y, width, 20, Component.literal("Share"), selected);
    this.enabled = enabled;
  }

  @Override
  public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    active = enabled.getAsBoolean();
    setAlpha(active ? 1F : 0.4F);
    super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);
  }
}
