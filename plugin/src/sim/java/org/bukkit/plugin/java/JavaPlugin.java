package org.bukkit.plugin.java;

import org.bukkit.plugin.Plugin;

/** 시뮬레이션용 대역. 예약 작업에 넘길 뿐이라 플러그인은 없어도 된다. */
public abstract class JavaPlugin implements Plugin {
    public static JavaPlugin getProvidingPlugin(Class<?> c) { return null; }
}
