package com.dreu.xaerossharedwaypoints;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import java.util.function.BiConsumer;

@Mod(SharedWaypoints.MODID)
public class SharedWaypoints {
  public static final String MODID = "xaeros_shared_waypoints";
  public static final Logger LOGGER = LogUtils.getLogger();

  public SharedWaypoints() {
    PacketHandler.register();
  }

  public enum LogLevel {
    WARN(LOGGER::warn),
    ERROR(LOGGER::error);

    private final BiConsumer<String, Object[]> func;

    LogLevel(BiConsumer<String, Object[]> func) {
      this.func = func;
    }

    public void log(String message, Object... args) {
      func.accept("[" + MODID + "] " + message, args);
    }
  }
}
