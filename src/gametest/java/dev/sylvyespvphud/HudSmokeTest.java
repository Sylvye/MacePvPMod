package dev.sylvyespvphud;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class HudSmokeTest implements FabricClientGameTest {
    private static void check(boolean valid, String message) { if (!valid) throw new AssertionError(message); }
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getConnection().waitForChunksRender();
            context.runOnClient(mc -> {
              try(var clock=new CombatTestClock()) {
                var p = mc.player;
                var defaults = PitchConfig.defaults();
                var vectorDefaults = VectorsConfig.defaults();
                var trackerDefaults = TrackerConfig.defaults();
                check(!PlayerTrackerHud.shouldRender(mc,trackerDefaults), "Tracker should require the List Players key by default");
                var trackerVisible=new TrackerConfig(4,true,trackerDefaults.radius(),trackerDefaults.opacity(),trackerDefaults.iconSize(),false,trackerDefaults.displayMode(),false,trackerDefaults.distanceScalingStrength(),trackerDefaults.showDistance(),trackerDefaults.hideDistantPlayers(),trackerDefaults.hideStartDistance(),trackerDefaults.maxVisiblePlayers(),trackerDefaults.placement(),trackerDefaults.nearFadeDistance());
                check(PlayerTrackerHud.shouldRender(mc,trackerVisible), "Tracker should render during normal play when the key restriction is off");
                mc.gui.hud.toggle();check(!PlayerTrackerHud.shouldRender(mc,trackerVisible), "F1 must hide tracker");mc.gui.hud.toggle();
                mc.gui.setScreen(new SettingsScreen(null));check(!PlayerTrackerHud.shouldRender(mc,trackerVisible), "Menus must hide tracker");mc.gui.setScreen(null);
                check(!VectorsHud.shouldRender(mc, vectorDefaults), "Vectors should be disabled by default");
                var vectorsEnabled=new VectorsConfig(2,true,vectorDefaults.reticleEnabled(),vectorDefaults.velocityEnabled(),
                        vectorDefaults.elytraOnly(),vectorDefaults.spearOnly(),vectorDefaults.icon(),vectorDefaults.size(),
                        vectorDefaults.color(),vectorDefaults.opacity(),vectorDefaults.stationaryThreshold(),
                        vectorDefaults.velocityThreshold(),vectorDefaults.velocityTemplate(),vectorDefaults.velocityColors());
                check(VectorsHud.shouldRender(mc, vectorsEnabled), "Enabled Vectors should render during normal play");
                check(!VectorsHud.activityAllowed(p,vectorsEnabled), "Filtered reticle should require gliding or spear charging");
                p.startFallFlying();
                check(VectorsHud.activityAllowed(p,vectorsEnabled), "Active gliding should allow the reticle");
                p.stopFallFlying();p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.IRON_SPEAR));p.startUsingItem(InteractionHand.OFF_HAND);
                check(VectorsHud.activityAllowed(p,vectorsEnabled), "Charging an offhand spear should allow the reticle");
                p.stopUsingItem();
                p.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
                mc.gui.hud.toggle(); check(!VectorsHud.shouldRender(mc, vectorsEnabled), "F1 must hide Vectors"); mc.gui.hud.toggle();
                mc.gui.setScreen(new SettingsScreen(null)); check(!VectorsHud.shouldRender(mc, vectorsEnabled), "Menus must hide Vectors"); mc.gui.setScreen(null);
                int swapSlot = (p.getInventory().getSelectedSlot() + 1) % 9;
                p.getInventory().setItem(swapSlot, new ItemStack(Items.NETHERITE_SWORD));
                AttributeSwaps.click();
                AttributeSwaps.successfulHit();
                AttributeSwaps.selected(p.getInventory(), swapSlot);
                check(AttributeSwaps.shouldRender(mc), "Swap should show HUD text");
                mc.gui.hud.toggle(); check(!AttributeSwaps.shouldRender(mc), "F1 must hide swap HUD"); mc.gui.hud.toggle();
                mc.gui.setScreen(new SettingsScreen(null)); check(!AttributeSwaps.shouldRender(mc), "Menus must hide swap HUD"); mc.gui.setScreen(null);
                for (int i = 0; i < 60; i++) AttributeSwaps.endTick();
                check(!AttributeSwaps.shouldRender(mc), "Swap HUD should expire after three seconds");
                check(!DamageHud.showFall(1.5), "Threshold must be strictly above 1.5");
                check(DamageHud.showFall(1.51), "Fall distance should appear above threshold");
                check(!DamageHud.showFall(0), "Reset fall distance should hide");
                clock.tick(mc);
                var zombie = new net.minecraft.world.entity.monster.zombie.Zombie(mc.level);
                zombie.setId(2000000); zombie.setHealth(20); zombie.setPos(p.getX(),p.getY(),p.getZ()+2); mc.level.addEntity(zombie);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.MACE));
                DamageHud.attacked(zombie);
                zombie.setHealth(12);
                clock.tick(mc);
                check(DamageHud.visibleHit().isEmpty(), "Unconfirmed health loss must not display");
                mc.getConnection().handleDamageEvent(new net.minecraft.network.protocol.game.ClientboundDamageEventPacket(zombie, p.getMainHandItem().getDamageSource(p)));
                clock.settle(mc);
                clock.tick(mc);
                check(DamageHud.visibleHit().equals("8.0 damage"), "Confirmed health delta must display");
                for (int tick = 0; tick < 60; tick++) clock.tick(mc);
                check(DamageHud.visibleHit().isEmpty(), "Hit display should expire");
                DamageHud.attacked(zombie);
                mc.getConnection().handleDamageEvent(new net.minecraft.network.protocol.game.ClientboundDamageEventPacket(zombie, p.getMainHandItem().getDamageSource(p)));
                clock.settle(mc);
                for (int tick = 0; tick < 20; tick++) clock.tick(mc);
                check(!DamageHud.visibleHit().isEmpty() && !DamageHud.visibleHit().equals("Damage unavailable"),
                        "Confirmed hits without a health update must use the calculated fallback");
                for (int tick = 0; tick < 60; tick++) clock.tick(mc);
                p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STICK));
                DamageHud.attacked(zombie); zombie.setHealth(10);
                mc.getConnection().handleDamageEvent(new net.minecraft.network.protocol.game.ClientboundDamageEventPacket(zombie, p.getMainHandItem().getDamageSource(p)));
                clock.settle(mc);
                clock.tick(mc);
                check(DamageHud.visibleHit().isEmpty(), "Non-mace attacks must not display");
                try { SylvyesPvPHud.DAMAGE_CONFIG.save(new DamageConfig(1, true, 0xffffff, 1, 0, 14, true, 0xff6666, 1, 0, 28, 3, true, "{blocks} blocks", "{damage} damage / {blocks} blocks")); }
                catch (java.io.IOException e) { throw new RuntimeException(e); }
                p.setSprinting(true); p.fallDistance = 8;
                var plain = new ItemStack(Items.MACE);
                p.setItemSlot(EquipmentSlot.MAINHAND, plain);
                check(Math.abs(MaceDamageCalculator.effectiveAttackDamage(p) - 6) < .001,
                        "Mace attack damage should include its +5 modifier");
                var sword = new ItemStack(Items.NETHERITE_SWORD);
                p.setItemSlot(EquipmentSlot.MAINHAND, sword);
                check(Math.abs(MaceDamageCalculator.effectiveAttackDamage(p) - 8) < .001,
                        "Netherite sword attack damage should include its +7 modifier");
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.STRENGTH,200,0));
                check(Math.abs(MaceDamageCalculator.effectiveAttackDamage(p) - 11) < .001,
                        "Strength must be included in effective attack damage");
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS,200,0));
                check(Math.abs(MaceDamageCalculator.effectiveAttackDamage(p) - 7) < .001,
                        "Weakness must be included in effective attack damage");
                p.removeEffect(net.minecraft.world.effect.MobEffects.STRENGTH);p.removeEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
                AttributeSwaps.click();
                p.setItemSlot(EquipmentSlot.MAINHAND, plain);
                check(Math.abs(AttributeSwaps.attackDamage(mc) - 8) < .001,
                        "Attack snapshot should preserve the pre-swap weapon damage");
                double base = MaceDamageCalculator.atAttack(p);
                var enchantments = mc.level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
                var dense = new ItemStack(Items.MACE);
                dense.enchant(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.DENSITY), 5);
                p.setItemSlot(EquipmentSlot.MAINHAND, dense);
                double expected = MaceDamageCalculator.atAttack(p);
                check(Math.abs(expected - base - 20) < .001, "Density V must add 20 raw damage at 8 blocks");
                var breach = new ItemStack(Items.MACE);
                breach.enchant(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.BREACH), 4);
                p.setItemSlot(EquipmentSlot.MAINHAND, breach);
                check(Math.abs(MaceDamageCalculator.atAttack(p) - base) < .001, "Breach must not change raw damage");
                p.setItemSlot(EquipmentSlot.MAINHAND, dense);
                DamageHud.attacked(zombie);
                clock.tick(mc);
                check(DamageHud.visibleHit().isEmpty(), "Calculated attacks must still be confirmed");
                mc.getConnection().handleDamageEvent(new net.minecraft.network.protocol.game.ClientboundDamageEventPacket(zombie, p.getMainHandItem().getDamageSource(p)));
                clock.settle(mc);
                check(p.fallDistance == 0, "A confirmed mace smash must reset client fall distance");
                p.setItemSlot(EquipmentSlot.MAINHAND, plain);
                clock.tick(mc);
                check(DamageHud.visibleHit().equals(String.format(java.util.Locale.ROOT, "~%.1f damage / 8.0 blocks", expected)),
                        "Calculated damage must use attack-time fall/enchantment snapshot without health loss");
                check(!DamageHud.visibleHitCritical(),"A falling sprint attack must not be marked critical");
                for(int tick=0;tick<60;tick++)clock.tick(mc);
                p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SPEAR));
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.STRENGTH,200,0));
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS,200,0));
                p.setDeltaMovement(0,0,3);p.setXRot(0);p.setYRot(0);clock.tick(mc);
                var piercing=p.getMainHandItem().get(net.minecraft.core.component.DataComponents.PIERCING_WEAPON);
                double jabDamage=MaceDamageCalculator.effectiveAttackDamage(p)
                        +MaceDamageCalculator.enchantmentBonus(p.getMainHandItem(),zombie);
                DamageHud.spearJab(piercing);
                DamageHud.damageEvent(new net.minecraft.network.protocol.game.ClientboundDamageEventPacket(zombie,p.getMainHandItem().getDamageSource(p)));
                DamageHud.spearJab(piercing);
                clock.settle(mc);
                check(!DamageHud.visibleHit().isEmpty(),"A newer prediction must not replace a confirmed spear hit");
                check(Math.abs(DamageHud.visibleHitAmount()-jabDamage)<.001,"A spear jab must not inherit velocity damage");
                check(!DamageHud.visibleHitCritical(),"Spear damage must never be marked critical");
                p.removeEffect(net.minecraft.world.effect.MobEffects.STRENGTH);p.removeEffect(net.minecraft.world.effect.MobEffects.WEAKNESS);
                for(int tick=0;tick<60;tick++)clock.tick(mc);
                AttributeSwaps.endTick();p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.MACE));
                CombatTestClock.charge(mc);p.setSprinting(false);p.setOnGround(false);p.fallDistance=1;
                DamageHud.attacked(zombie);
                DamageHud.damageEvent(new net.minecraft.network.protocol.game.ClientboundDamageEventPacket(zombie,p.getMainHandItem().getDamageSource(p)));
                clock.settle(mc);
                check(DamageHud.visibleHitCritical(),"A confirmed full-cooldown vanilla critical hit must be marked critical: hit="+DamageHud.visibleHit()+", pending="+DamageHud.HISTORY.entries().stream().map(e->e.value.type+":"+e.value.critical+":"+e.value.raw).toList());
                p.setSprinting(false);
                try { SylvyesPvPHud.DAMAGE_CONFIG.save(DamageConfig.defaults()); }
                catch (java.io.IOException e) { throw new RuntimeException(e); }
                mc.level.removeEntity(zombie.getId(), net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                check(!PitchHud.shouldRender(mc, defaults), "Grounded guide should be hidden");
                p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
                p.setPos(p.getX(), p.getY() + 40, p.getZ());
                p.setOnGround(false); p.startFallFlying(); p.setXRot(40); p.xRotO = 40;
                check(PitchHud.shouldRender(mc, defaults), "Gliding guide should be visible");
                p.resetFallDistance();
                p.getAbilities().flying = false;
                for (int i = 0; i < 20; i++) {
                    p.setDeltaMovement(0, -.1, 0);
                    p.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, -.1, 0));
                    p.checkFallDistanceAccumulation();
                }
                check(p.fallDistance <= 1, "Shallow elytra descent must be capped at one block");
                check(!DamageHud.showFall(p.fallDistance), "Shallow elytra descent must stay hidden");
                p.resetFallDistance();
                check(p.fallDistance == 0, "Vanilla fall-distance resets must reset the HUD counter");
                p.stopFallFlying();
                // Movement accumulation and teleport resets are unit-tested. Synthetic client
                // movement here is rejected by the integrated server and can abort unrelated GUI tests.
                p.setOnGround(false); p.startFallFlying();
                mc.gui.hud.toggle(); check(!PitchHud.shouldRender(mc, defaults), "F1 should hide guide"); mc.gui.hud.toggle();
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                check(!PitchHud.shouldRender(mc, defaults), "Third person should be hidden by default");
                var third = new PitchConfig(1, true, 100, 1, 0x999999, .4, 40, 2, 60, true);
                check(PitchHud.shouldRender(mc, third), "Third-person option ignored");
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                p.stopFallFlying(); check(!PitchHud.shouldRender(mc, defaults), "Stopping glide should hide guide"); p.startFallFlying();
                p.setOnGround(true); check(!PitchHud.shouldRender(mc, defaults), "Landing should hide guide"); p.setOnGround(false);
                mc.gui.setScreen(new SettingsScreen(null)); check(!PitchHud.shouldRender(mc, defaults), "Menus should hide guide"); mc.gui.setScreen(null);
                p.setHealth(0); check(!PitchHud.shouldRender(mc, defaults), "Dead players should not see guide"); p.setHealth(20);
              }
            });
            context.takeScreenshot("gliding-pitch-40");
            for (int scale : new int[]{1, 2, 3}) {
                context.runOnClient(mc -> { mc.options.guiScale().set(scale); mc.resizeGui(); mc.gui.setScreen(new SettingsScreen(null)); });
                context.waitTick(); context.takeScreenshot("settings-scale-" + scale);
            }
            context.setScreen(() -> null);
        }
        context.runOnClient(mc -> check(!PitchHud.shouldRender(mc, PitchConfig.defaults()), "Disconnected guide should be hidden"));
    }
}
