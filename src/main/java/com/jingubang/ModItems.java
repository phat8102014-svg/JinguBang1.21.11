package com.jingubang;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;

public final class ModItems {
	public static final ResourceKey<Item> JINGU_BANG_KEY =
			ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(JinguBangMod.MOD_ID, "jingu_bang"));

	// Cỡ netherite sword: +3 damage (tổng 8), tốc độ đánh 1.6 (-2.4)
	public static final Item JINGU_BANG = Registry.register(BuiltInRegistries.ITEM, JINGU_BANG_KEY,
			new JinguBangItem(new Item.Properties()
					.setId(JINGU_BANG_KEY)
					.sword(ToolMaterial.NETHERITE, 3.0F, -2.4F)
					.fireResistant()));

	public static void register() {
		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(e -> e.accept(JINGU_BANG));
	}

	private ModItems() {}
}
