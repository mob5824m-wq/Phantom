package com.phantom.client.module.modules.combat;

import com.phantom.client.PhantomClient;
import com.phantom.client.event.events.AttackEvent;
import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.BooleanSetting;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.Targeting;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Automatically selects and attacks nearby entities. */
public final class KillAura extends Module {
    /** Read by TargetHud and other combat visuals. */
    public static Entity currentTarget;

    private final NumberSetting range;
    private final NumberSetting fov;
    private final NumberSetting attacksPerSecond;
    private final NumberSetting rotationSpeed;
    private final BooleanSetting players;
    private final BooleanSetting mobs;
    private final BooleanSetting animals;
    private final BooleanSetting throughWalls;
    private final BooleanSetting smoothRotation;
    private final BooleanSetting swing;
    private final ModeSetting priority;
    private final TickTimer attackTimer = new TickTimer();

    public KillAura() {
        super("KillAura", "Automatically attacks nearby entities", Category.COMBAT);
        range = number("Range", 3.2, 1.0, 6.0, 0.1, "Attack distance in blocks");
        fov = number("FOV", 120.0, 30.0, 360.0, 5.0, "Search angle in degrees");
        attacksPerSecond = number("APS", 10.0, 1.0, 20.0, 1.0, "Maximum attacks per second");
        rotationSpeed = number("RotationSpeed", 30.0, 5.0, 180.0, 5.0, "Degrees per tick when smoothing aim");
        players = bool("Players", true, "Target other players");
        mobs = bool("Mobs", true, "Target hostile and neutral mobs");
        animals = bool("Animals", false, "Target passive animals");
        throughWalls = bool("ThroughWalls", false, "Ignore line of sight checks");
        smoothRotation = bool("SmoothRotation", true, "Gradually rotate towards the target");
        swing = bool("Swing", true, "Swing the main hand when attacking");
        priority = mode("Priority", "Distance", new String[]{"Distance", "Health", "Angle", "HurtTime"},
                "Which target is preferred");
    }

    public Entity getTarget() { return currentTarget; }

    @Override
    protected void onDisable() {
        currentTarget = null;
    }

    @Override
    public void onTick() {
        LocalPlayer player = Mc.player();
        ClientLevel level = Mc.level();
        if (player == null || level == null || Mc.gameMode() == null || player.isDeadOrDying() || player.isSpectator()) {
            currentTarget = null;
            return;
        }
        // Do not fight (or spin the camera) while a GUI screen is open.
        if (Mc.screen() != null) {
            currentTarget = null;
            return;
        }

        Entity target = findTarget(player, level);
        currentTarget = target;
        if (target == null) return;

        float[] rotations = Mc.rotationsTo(target);
        if (smoothRotation.getValue()) {
            Mc.smoothRotate(rotations[0], rotations[1], rotationSpeed.getValue().floatValue());
        } else {
            Mc.rotate(rotations[0], rotations[1]);
        }

        // Vanilla only allows a new full-strength swing once the attack cooldown has
        // elapsed; check that before consuming a rate-limit slot so the cooldown does
        // not silently eat the configured attacks-per-second.
        if (player.getAttackStrengthScale(1.0F) < 1.0F) return;
        if (!attackTimer.tryUse((long) (1000.0 / Math.max(1.0, attacksPerSecond.getValue())))) return;

        AttackEvent event = new AttackEvent(target);
        PhantomClient.EVENTS.post(event);
        if (event.isCancelled()) return;

        Criticals.beforeAttack();
        Mc.gameMode().attack(player, target);
        if (swing.getValue()) Mc.swingHand(player, InteractionHand.MAIN_HAND);
    }

    private Entity findTarget(LocalPlayer player, ClientLevel level) {
        return Targeting.findTarget(player, level, range.getValue(), fov.getValue().floatValue(),
                players.getValue(), mobs.getValue(), animals.getValue(), throughWalls.getValue(),
                (entity, distance, angle) -> switch (priority.getValue()) {
                    case "Health" -> entity instanceof LivingEntity living ? living.getHealth() : distance;
                    case "Angle" -> angle;
                    // Lower is better: prefer targets whose invulnerability frames expired.
                    case "HurtTime" -> entity instanceof LivingEntity living ? living.hurtTime : 0;
                    default -> distance;
                });
    }
}
