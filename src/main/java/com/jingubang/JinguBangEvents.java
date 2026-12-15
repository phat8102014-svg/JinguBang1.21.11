package com.jingubang;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/** Kĩ năng khi đánh: crit → sóng xung kích; đủ 20 đòn → nội tại 15 giây. */
public final class JinguBangEvents {
	public static final int HITS_NEEDED = 20;
	public static final int PASSIVE_TICKS = 15 * 20;

	private static final double CHANCE_WAVE = 0.30;     // 30%: sóng xung kích
	private static final double CHANCE_BIG = 0.35;      // 35%: sóng to hơn, nhiễm điện (cộng dồn: 0.30..0.65)

	private static final class State { int hits; long activeUntil; }
	private static final Map<UUID, State> STATES = new HashMap<>();

	public static void clear() { STATES.clear(); }

	public static void register() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (blocked) return;
			if (!(source.getEntity() instanceof ServerPlayer p) || source.getDirectEntity() != p) return;
			if (!source.is(DamageTypes.PLAYER_ATTACK)) return;
			if (!p.getMainHandItem().is(ModItems.JINGU_BANG)) return;
			if (!(entity.level() instanceof ServerLevel level)) return;

			State st = STATES.computeIfAbsent(p.getUUID(), k -> new State());
			long now = level.getServer().getTickCount();
			Vec3 at = entity.position();

			if (now < st.activeUntil) {
				// Nội tại: 100% xung kích mỗi đòn, trong đó 50% là gậy vừa đập xuống (không bật lùi)
				if (level.getRandom().nextDouble() < 0.5) {
					Fx.mediumSlam(level, p, at);
				} else {
					Fx.wave(level, p, at, 4.5, 0.7, 7.0f, 0.4, false);
				}
				long left = (st.activeUntil - now) / 20;
				p.displayClientMessage(Component.literal("§6Nội tại xung kích: §e" + left + "s"), true);
				return;
			}

			if (++st.hits >= HITS_NEEDED) {
				st.hits = 0;
				st.activeUntil = now + PASSIVE_TICKS;
				p.displayClientMessage(Component.literal("§6§lNỘI TẠI XUNG KÍCH! §e(15s)"), true);
				Fx.sound(level, "minecraft:block.beacon.activate", p.position(), 1.5f, 1.5f);
				Fx.sound(level, "minecraft:entity.lightning_bolt.thunder", p.position(), 1.0f, 1.2f);
			} else {
				p.displayClientMessage(Component.literal("§7Kim Cô Bổng: §f" + st.hits + "/" + HITS_NEEDED), true);
			}

			if (!isCrit(p)) return;
			double roll = level.getRandom().nextDouble();
			if (roll < CHANCE_WAVE) {
				Fx.wave(level, p, at, 4.0, 0.6, 6.0f, 0.4, false);
			} else if (roll < CHANCE_WAVE + CHANCE_BIG) {
				Fx.wave(level, p, at, 6.5, 0.7, 10.0f, 0.6, true);
			}
		});
	}

	/** Mô phỏng điều kiện đòn chí mạng của vanilla (Fabric không có sự kiện crit). */
	private static boolean isCrit(ServerPlayer p) {
		return p.fallDistance > 0 && !p.onGround() && !p.onClimbable() && !p.isInWater()
				&& !p.hasEffect(MobEffects.BLINDNESS) && !p.isPassenger() && !p.isSprinting()
				&& p.getAttackStrengthScale(0.5F) > 0.9F;
	}

	private JinguBangEvents() {}
}
