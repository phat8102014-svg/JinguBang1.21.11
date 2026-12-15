package com.jingubang;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Toàn bộ hiệu ứng chạy theo tick: sóng xung kích, điện giật, ngựa, gậy khổng lồ. */
public final class Fx {
	public interface Effect {
		/** @return true nếu hiệu ứng đã kết thúc và cần gỡ bỏ. */
		boolean tick(MinecraftServer server);
	}

	private static final List<Effect> ACTIVE = new ArrayList<>();
	private static final List<Effect> PENDING = new ArrayList<>();
	private static int staffCounter = 0;

	public static void add(Effect e) { PENDING.add(e); }
	public static void addRide(Ride r) { PENDING.add(r); }
	public static void clear() { ACTIVE.clear(); PENDING.clear(); }

	public static void tick(MinecraftServer server) {
		ACTIVE.addAll(PENDING);
		PENDING.clear();
		ACTIVE.removeIf(e -> e.tick(server));
	}

	public static void later(int delay, Runnable r) {
		add(new Effect() {
			int left = delay;
			@Override public boolean tick(MinecraftServer s) {
				if (--left <= 0) { r.run(); return true; }
				return false;
			}
		});
	}

	// ------------------------------------------------------------------ helpers

	public static void cmd(ServerLevel level, String command) {
		MinecraftServer s = level.getServer();
		s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(level).withSuppressedOutput(), command);
	}

	public static void sound(ServerLevel level, String id, Vec3 p, float vol, float pitch) {
		cmd(level, String.format(Locale.ROOT, "playsound %s master @a %.2f %.2f %.2f %.2f %.2f", id, p.x, p.y, p.z, vol, pitch));
	}

	public static boolean friendly(LivingEntity e, Entity owner) {
		if (e == owner || e.getType() == EntityType.ARMOR_STAND) return true;
		return e instanceof TamableAnimal t && owner instanceof LivingEntity o && t.isOwnedBy(o);
	}

	/** Gây sát thương phép (bỏ qua giáp). knock = 0 → tuyệt đối không bật lùi. */
	public static void hurt(ServerLevel level, LivingEntity target, Entity owner, float dmg, Vec3 from, double knock) {
		Vec3 vel = target.getDeltaMovement();
		DamageSource src = level.damageSources().indirectMagic(owner, owner);
		target.invulnerableTime = 0;
		target.hurtServer(level, src, dmg);
		if (knock <= 0) {
			target.setDeltaMovement(vel);
		} else {
			Vec3 d = new Vec3(target.getX() - from.x, 0, target.getZ() - from.z);
			d = d.lengthSqr() > 1.0E-4 ? d.normalize() : new Vec3(0, 0, 0);
			target.setDeltaMovement(vel.add(d.x * knock, 0.25 * knock + 0.1, d.z * knock));
		}
		target.hurtMarked = true;
	}

	public static void lightning(ServerLevel level, Vec3 p) {
		LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
		if (bolt == null) return;
		bolt.setPos(p.x, p.y, p.z);
		bolt.setVisualOnly(true); // không đốt cháy, không tự gây sát thương
		level.addFreshEntity(bolt);
	}

	private static void particle(ServerLevel l, ParticleOptions o, double x, double y, double z, int n, double sp) {
		l.sendParticles(o, x, y, z, n, 0, 0, 0, sp);
	}

	// ------------------------------------------------------------------ explosion (không phá block)

	public static void blast(ServerLevel level, Entity owner, Vec3 pos, double radius, float dmg, double knock) {
		particle(level, ParticleTypes.EXPLOSION_EMITTER, pos.x, pos.y + 0.5, pos.z, 1, 0);
		level.sendParticles(ParticleTypes.CLOUD, pos.x, pos.y + 0.5, pos.z, 40, radius * 0.4, 0.4, radius * 0.4, 0.15);
		sound(level, "minecraft:entity.generic.explode", pos, 4.0f, 0.8f);
		AABB box = new AABB(pos.x - radius, pos.y - 2, pos.z - radius, pos.x + radius, pos.y + radius, pos.z + radius);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !friendly(e, owner))) {
			if (e.position().distanceTo(pos) <= radius) hurt(level, e, owner, dmg, pos, knock);
		}
	}

	// ------------------------------------------------------------------ sóng xung kích

	public static void wave(ServerLevel level, Entity owner, Vec3 center, double maxR, double speed,
							float dmg, double knock, boolean electric) {
		add(new Wave(level, owner == null ? null : owner.getUUID(), center, maxR, speed, dmg, knock, electric));
		sound(level, electric ? "minecraft:entity.lightning_bolt.impact" : "minecraft:entity.player.attack.sweep",
				center, electric ? 1.5f : 1.2f, electric ? 1.4f : 0.7f);
		if (electric) lightning(level, center);
	}

	static final class Wave implements Effect {
		final ServerLevel level; final UUID owner; final Vec3 c; final double max, speed; final float dmg;
		final double knock; final boolean electric; final Set<UUID> hit = new HashSet<>();
		double r = 0.5;

		Wave(ServerLevel level, UUID owner, Vec3 c, double max, double speed, float dmg, double knock, boolean electric) {
			this.level = level; this.owner = owner; this.c = c; this.max = max; this.speed = speed;
			this.dmg = dmg; this.knock = knock; this.electric = electric;
		}

		@Override public boolean tick(MinecraftServer server) {
			r += speed;
			int n = Math.max(16, (int) (r * 12));
			for (int i = 0; i < n; i++) {
				double a = i * 2 * Math.PI / n;
				double x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
				particle(level, electric ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.CLOUD, x, c.y + 0.2, z, 1, 0.02);
				if (i % 3 == 0) particle(level, ParticleTypes.CRIT, x, c.y + 0.4, z, 1, 0.1);
			}
			Entity ownerEntity = owner == null ? null : level.getEntity(owner);
			AABB box = new AABB(c.x - r, c.y - 1.5, c.z - r, c.x + r, c.y + 3, c.z + r);
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
					e -> e.isAlive() && !friendly(e, ownerEntity) && !hit.contains(e.getUUID()))) {
				double dx = e.getX() - c.x, dz = e.getZ() - c.z;
				if (dx * dx + dz * dz > r * r) continue;
				hit.add(e.getUUID());
				hurt(level, e, ownerEntity, dmg, c, knock);
				if (electric) {
					lightning(level, e.position());
					e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
					add(new Shock(level, e, owner, 4, 2.5f));
				}
			}
			return r >= max;
		}
	}

	/** Điện giật: sát thương theo nhịp + hạt tia điện. */
	static final class Shock implements Effect {
		final ServerLevel level; final LivingEntity target; final UUID owner; final float dmg;
		int pulses; int cd = 8;

		Shock(ServerLevel level, LivingEntity target, UUID owner, int pulses, float dmg) {
			this.level = level; this.target = target; this.owner = owner; this.pulses = pulses; this.dmg = dmg;
		}

		@Override public boolean tick(MinecraftServer server) {
			if (!target.isAlive() || target.isRemoved()) return true;
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + target.getBbHeight() / 2,
					target.getZ(), 6, 0.3, 0.5, 0.3, 0.3);
			if (--cd > 0) return false;
			cd = 8;
			Entity o = owner == null ? null : level.getEntity(owner);
			hurt(level, target, o, dmg, target.position(), 0);
			return --pulses <= 0;
		}
	}

	// ------------------------------------------------------------------ gậy khổng lồ (item_display)

	/** Gậy rơi từ trên cao xuống đất rồi gọi onLand. Dùng item_display nên không cần renderer riêng. */
	public static void staff(ServerLevel level, Vec3 ground, double scale, int fallTicks, int lingerTicks, Runnable onLand) {
		String tag = "jb_staff_" + (staffCounter++);
		double half = 1.394 * scale;                    // nửa chiều dài model (44.6/2/16) * scale
		double endY = half * 0.88;                      // mũi gậy cắm sâu xuống đất một chút
		double startY = endY + 14 + scale * 2;
		String item = "{id:\"jingubang:jingu_bang\",count:1}";
		cmd(level, String.format(Locale.ROOT,
				"summon minecraft:item_display %.3f %.3f %.3f {Tags:[\"%s\"],item:%s,item_display:\"none\",view_range:4.0f,transformation:%s}",
				ground.x, ground.y, ground.z, tag, item, transform(startY, scale)));
		later(2, () -> cmd(level, String.format(Locale.ROOT,
				"data merge entity @e[tag=%s,limit=1] {start_interpolation:0,interpolation_duration:%d,transformation:%s}",
				tag, fallTicks, transform(endY, scale))));
		later(2 + fallTicks, onLand);
		later(2 + fallTicks + lingerTicks, () -> cmd(level, "kill @e[type=minecraft:item_display,tag=" + tag + "]"));
	}

	private static String transform(double y, double s) {
		return String.format(Locale.ROOT,
				"{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,%.3ff,0f],scale:[%.3ff,%.3ff,%.3ff]}",
				y, s, s, s);
	}

	/** Gậy vừa đập xuống: xung kích cực mạnh, KHÔNG bật lùi. */
	public static void mediumSlam(ServerLevel level, Entity owner, Vec3 at) {
		staff(level, at, 3.0, 4, 14, () -> {
			particle(level, ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.3, at.z, 1, 0);
			sound(level, "minecraft:entity.generic.explode", at, 3.0f, 1.0f);
			sound(level, "minecraft:entity.iron_golem.damage", at, 2.0f, 0.5f);
			wave(level, owner, at, 7.0, 1.1, 18.0f, 0, false);
		});
	}

	/** Gậy khổng lồ ghim xuống đất sau khi ngựa đâm trúng. */
	public static void giantSlam(ServerLevel level, Entity owner, Vec3 at) {
		staff(level, at, 8.0, 7, 30, () -> {
			blast(level, owner, at, 9.0, 30.0f, 1.6);
			lightning(level, at);
			wave(level, owner, at, 14.0, 1.2, 15.0f, 1.0, true);
		});
	}

	// ------------------------------------------------------------------ ngựa Cân Đẩu Vân

	public static final class Ride implements Effect {
		final ServerLevel level; final Horse horse; final ServerPlayer player; int left; int age = 0;

		public Ride(ServerLevel level, Horse horse, ServerPlayer player, int lifetime) {
			this.level = level; this.horse = horse; this.player = player; this.left = lifetime;
		}

		@Override public boolean tick(MinecraftServer server) {
			if (horse.isRemoved()) return true;
			age++;
			if (--left <= 0 || (age > 5 && !horse.hasPassenger(player))) {
				Vec3 p = horse.position();
				level.sendParticles(ParticleTypes.CLOUD, p.x, p.y + 1, p.z, 25, 0.5, 0.6, 0.5, 0.05);
				horse.discard();
				return true;
			}
			level.sendParticles(ParticleTypes.CLOUD, horse.getX(), horse.getY() + 0.1, horse.getZ(), 3, 0.3, 0.05, 0.3, 0.01);
			if (age < 4) return false;
			boolean crash = !level.getEntitiesOfClass(LivingEntity.class, horse.getBoundingBox().inflate(0.5, 0.2, 0.5),
					e -> e != horse && e.isAlive() && !friendly(e, player) && !horse.hasPassenger(e)).isEmpty();
			if (!crash) return false;

			Vec3 pos = horse.position();
			horse.discard();
			blast(level, player, pos, 4.0, 12.0f, 1.0);
			giantSlam(level, player, pos);
			return true;
		}
	}

	private Fx() {}
}
