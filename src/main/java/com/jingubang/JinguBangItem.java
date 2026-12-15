package com.jingubang;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Chuột phải: gọi ngựa Cân Đẩu Vân (đã cưỡi sẵn, Speed II). */
public class JinguBangItem extends Item {
	public static final int COOLDOWN_TICKS = 20 * 12;
	public static final int HORSE_LIFETIME = 20 * 15;

	public JinguBangItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.isPassenger() || player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.PASS;
		}
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			Horse horse = EntityType.HORSE.create(sl, EntitySpawnReason.MOB_SUMMONED);
			if (horse == null) return InteractionResult.FAIL;

			horse.setPos(sp.getX(), sp.getY(), sp.getZ());
			horse.setYRot(sp.getYRot());
			horse.setTamed(true);
			horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
			horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.3375);
			horse.addEffect(new MobEffectInstance(MobEffects.SPEED, HORSE_LIFETIME + 20, 1, false, false));
			horse.setInvulnerable(true);
			horse.setPersistenceRequired();
			horse.setCustomName(Component.literal("Cân Đẩu Vân"));
			sl.addFreshEntity(horse);
			sp.startRiding(horse);

			Fx.addRide(new Fx.Ride(sl, horse, sp, HORSE_LIFETIME));
			sp.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
			Fx.sound(sl, "minecraft:entity.horse.gallop", sp.position(), 1.0f, 1.2f);
		}
		return InteractionResult.SUCCESS;
	}
}
