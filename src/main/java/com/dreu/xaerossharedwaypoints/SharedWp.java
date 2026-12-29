package com.dreu.xaerossharedwaypoints;

import net.minecraft.network.FriendlyByteBuf;

public record SharedWp(String id, String set, String name, String symbol, int x, int y, int z, int color, boolean yIncluded, boolean rotation, int yaw) {
  SharedWp(FriendlyByteBuf buf) {
    this(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readBoolean(), buf.readBoolean(), buf.readInt());
  }

  public String key() {
    return name + '\u0000' + x + ',' + y + ',' + z;
  }

  void toBytes(FriendlyByteBuf buf) {
    buf.writeUtf(id);
    buf.writeUtf(set);
    buf.writeUtf(name);
    buf.writeUtf(symbol);
    buf.writeInt(x);
    buf.writeInt(y);
    buf.writeInt(z);
    buf.writeInt(color);
    buf.writeBoolean(yIncluded);
    buf.writeBoolean(rotation);
    buf.writeInt(yaw);
  }
}
