package com.jingubang;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

public class JinguBangMod implements ModInitializer {
	public static final String MOD_ID = "jingubang";

	@Override
	public void onInitialize() {
		ModItems.register();
		JinguBangEvents.register();
		ServerTickEvents.END_SERVER_TICK.register(Fx::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			Fx.clear();
			JinguBangEvents.clear();
		});
	}
}
