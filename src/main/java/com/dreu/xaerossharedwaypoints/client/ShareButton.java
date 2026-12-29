package com.dreu.xaerossharedwaypoints.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;

public class ShareButton extends Button {
  private static final Component LABEL = Component.literal("Share");
  private final BooleanSupplier enabled;
  private boolean shared;

  public ShareButton(int x, int y, int width, boolean shared, BooleanSupplier enabled) {
    super(x, y, width, 20, message(shared), button -> {}, DEFAULT_NARRATION);
    this.shared = shared;
    this.enabled = enabled;
  }

  public boolean shared() {
    return shared;
  }

  @Override
  public void onPress() {
    shared = !shared;
    setMessage(message(shared));
  }

  @Override
  public void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
    active = enabled.getAsBoolean();
    super.renderWidget(guiGraphics, mouseX, mouseY, partialTick);
  }

  private static Component message(boolean shared) {
    return CommonComponents.optionNameValue(LABEL, CommonComponents.optionStatus(shared));
  }
}
