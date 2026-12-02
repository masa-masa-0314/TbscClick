package tbsc.clickmod.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import tbsc.clickmod.Compat;

import java.util.Random;

/**
 * Target selection and randomized hitbox aiming with human-like trajectory.
 */
public final class AutoAimHelper {

    private int currentTargetId = -1;
    private double offsetFracX = 0.0D;
    private double offsetFracY = 0.65D;
    private double offsetFracZ = 0.0D;
    private int resampleCooldown = 0;

    private boolean trajectoryActive = false;
    private float startYaw = 0.0F;
    private float startPitch = 0.0F;
    private int step = 0;
    private int totalSteps = 8;
    private float arcAmp = 0.0F;
    private long noTargetSinceMs = 0L;
    private long nextSearchAllowedAtMs = 0L;

    public void reset() {
        currentTargetId = -1;
        resampleCooldown = 0;
        trajectoryActive = false;
        noTargetSinceMs = 0L;
        nextSearchAllowedAtMs = 0L;
    }

    public boolean isTrajectoryActive() {
        return trajectoryActive;
    }

    /**
     * Steps camera smoothly toward a valid mob target only after no valid mob has been
     * under the crosshair for {@code searchDelayMs} (+/-25%).
     *
     * @return {@code float[]{newYaw, newPitch}} when camera was updated, or {@code null} if no update needed.
     */
    public float[] tickAutoAim(
            Minecraft mc,
            float curYaw,
            float curPitch,
            double range,
            double fovDeg,
            double offsetFactor,
            int durationTicks,
            int searchDelayMs,
            double minPitchDeg,
            double maxPitchDeg,
            boolean hostileOnly,
            boolean ignoreWalls,
            Random rnd) {
        if (mc == null || mc.player == null || mc.world == null) {
            reset();
            return null;
        }

        // If crosshair is already on a valid alive target, reset idle timer and do not search/move.
        if (isValidTarget(mc, mc.pointedEntity, range, hostileOnly, ignoreWalls)) {
            currentTargetId = mc.pointedEntity.getEntityId();
            noTargetSinceMs = 0L;
            nextSearchAllowedAtMs = 0L;
            trajectoryActive = false;
            return null;
        }

        long now = System.currentTimeMillis();
        EntityLivingBase target = null;

        // Keep tracking the current living target without waiting searchDelayMs again
        // if the crosshair slipped off slightly or the mob moved.
        if (currentTargetId >= 0) {
            Entity existing = mc.world.getEntityByID(currentTargetId);
            if (isValidTarget(mc, existing, range, hostileOnly, ignoreWalls)) {
                target = (EntityLivingBase) existing;
            } else {
                trajectoryActive = false;
                currentTargetId = -1;
            }
        }

        if (target == null) {
            if (noTargetSinceMs == 0L) {
                noTargetSinceMs = now;
                long delay = Math.max(0L, Math.round(Math.max(0, searchDelayMs) * (0.75D + rnd.nextDouble() * 0.50D)));
                nextSearchAllowedAtMs = now + delay;
                return null;
            }
            if (now < nextSearchAllowedAtMs) {
                return null;
            }
            target = findBestTarget(mc, curYaw, curPitch, range, fovDeg, hostileOnly, ignoreWalls);
            if (target == null) {
                // Re-check periodically without scanning every single tick.
                nextSearchAllowedAtMs = now + 200L;
                return null;
            }
            noTargetSinceMs = 0L;
            nextSearchAllowedAtMs = 0L;
        }

        boolean newTarget = target.getEntityId() != currentTargetId;
        if (newTarget || resampleCooldown <= 0) {
            double[] frac = sampleOffsetFractions(offsetFactor, rnd);
            offsetFracX = frac[0];
            offsetFracY = frac[1];
            offsetFracZ = frac[2];
            currentTargetId = target.getEntityId();
            resampleCooldown = 25 + rnd.nextInt(36);
            if (newTarget) {
                trajectoryActive = false;
            }
        } else {
            resampleCooldown--;
        }

        AxisAlignedBB bb = target.getEntityBoundingBox();
        double[] point = pointFromFractions(bb, offsetFracX, offsetFracY, offsetFracZ);
        double eyeX = mc.player.posX;
        double eyeY = mc.player.posY + mc.player.getEyeHeight();
        double eyeZ = mc.player.posZ;
        float[] aimAngles = computeLookAngles(eyeX, eyeY, eyeZ, point[0], point[1], point[2]);
        float targetYaw = aimAngles[0];
        float targetPitch = clampPitch(aimAngles[1], minPitchDeg, maxPitchDeg);

        double distDeg = Compat.angleDistanceDeg(curYaw, curPitch, targetYaw, targetPitch);
        if (!trajectoryActive) {
            if (distDeg < 1.2D) {
                return null;
            }
            trajectoryActive = true;
            startYaw = curYaw;
            startPitch = curPitch;
            step = 0;
            int base = Math.max(2, durationTicks);
            totalSteps = Math.max(2, base + rnd.nextInt(5) - 2);
            arcAmp = (rnd.nextFloat() * 2.0F - 1.0F) * (float) Math.min(2.2D, Math.max(0.4D, distDeg * 0.08D));
        }

        step++;
        float[] next = Compat.stepHumanRestore(
                startYaw, startPitch, targetYaw, targetPitch, step, totalSteps, arcAmp, rnd);
        next[1] = clampPitch(next[1], minPitchDeg, maxPitchDeg);
        if (step >= totalSteps) {
            trajectoryActive = false;
        }
        return next;
    }

    public static float clampPitch(float pitch, double minPitchDeg, double maxPitchDeg) {
        float lo = (float) Math.max(-90.0D, Math.min(minPitchDeg, maxPitchDeg));
        float hi = (float) Math.min(90.0D, Math.max(minPitchDeg, maxPitchDeg));
        return pitch < lo ? lo : (pitch > hi ? hi : pitch);
    }

    private static boolean isValidTarget(
            Minecraft mc,
            Entity e,
            double range,
            boolean hostileOnly,
            boolean ignoreWalls) {
        if (!(e instanceof EntityLivingBase)) {
            return false;
        }
        EntityLivingBase living = (EntityLivingBase) e;
        if (living == mc.player || !living.isEntityAlive() || living.isInvisible()) {
            return false;
        }
        if (living instanceof EntityPlayer || living instanceof EntityArmorStand) {
            return false;
        }
        if (living instanceof EntityTameable && ((EntityTameable) living).isTamed()) {
            return false;
        }
        if (hostileOnly && !(living instanceof IMob)) {
            return false;
        }
        double distSq = mc.player.getDistanceSq(living);
        if (distSq > range * range) {
            return false;
        }
        return ignoreWalls || hasLineOfSight(mc, living);
    }

    private static boolean hasLineOfSight(Minecraft mc, EntityLivingBase living) {
        if (mc.player.canEntityBeSeen(living)) {
            return true;
        }
        Vec3d eye = new Vec3d(mc.player.posX, mc.player.posY + mc.player.getEyeHeight(), mc.player.posZ);
        AxisAlignedBB bb = living.getEntityBoundingBox();
        double cx = (bb.minX + bb.maxX) * 0.5D;
        double cz = (bb.minZ + bb.maxZ) * 0.5D;
        double h = bb.maxY - bb.minY;
        // Check lower-body (0.28h) and torso (0.50h) so mob-farm slab/trapdoor gaps still count as visible.
        Vec3d lower = new Vec3d(cx, bb.minY + h * 0.28D, cz);
        if (mc.world.rayTraceBlocks(eye, lower, false, true, false) == null) {
            return true;
        }
        Vec3d mid = new Vec3d(cx, bb.minY + h * 0.50D, cz);
        return mc.world.rayTraceBlocks(eye, mid, false, true, false) == null;
    }

    private static EntityLivingBase findBestTarget(
            Minecraft mc,
            float curYaw,
            float curPitch,
            double range,
            double fovDeg,
            boolean hostileOnly,
            boolean ignoreWalls) {
        double maxDistSq = range * range;
        double halfFov = Math.max(5.0D, fovDeg * 0.5D);
        double eyeX = mc.player.posX;
        double eyeY = mc.player.posY + mc.player.getEyeHeight();
        double eyeZ = mc.player.posZ;

        EntityLivingBase best = null;
        double bestScore = Double.MAX_VALUE;

        for (Entity e : mc.world.loadedEntityList) {
            if (!isValidTarget(mc, e, range, hostileOnly, ignoreWalls)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) e;
            double distSq = mc.player.getDistanceSq(living);
            AxisAlignedBB bb = living.getEntityBoundingBox();
            double cx = (bb.minX + bb.maxX) * 0.5D;
            double cy = bb.minY + (bb.maxY - bb.minY) * 0.30D;
            double cz = (bb.minZ + bb.maxZ) * 0.5D;
            float[] ang = computeLookAngles(eyeX, eyeY, eyeZ, cx, cy, cz);
            double angDist = Compat.angleDistanceDeg(curYaw, curPitch, ang[0], ang[1]);
            if (angDist > halfFov) {
                continue;
            }
            double score = angDist + Math.sqrt(distSq) * 4.0D;
            if (score < bestScore) {
                bestScore = score;
                best = living;
            }
        }
        return best;
    }

    public static double[] sampleOffsetFractions(double offsetFactor, Random rnd) {
        double f = Math.max(0.0D, Math.min(0.40D, offsetFactor));
        if (f <= 0.0D) {
            return new double[] { 0.0D, 0.30D, 0.0D };
        }
        // Sample an annulus [0.35*f, 0.80*f] so the aim point is neither dead-center nor on the outer edge.
        double angle = rnd.nextDouble() * Math.PI * 2.0D;
        double radius = (0.35D + rnd.nextDouble() * 0.45D) * f;
        double fx = Math.cos(angle) * radius;
        double fz = Math.sin(angle) * radius;
        // Lower-body region [0.18, 0.42] away from ground/feet edge.
        double fy = 0.18D + rnd.nextDouble() * 0.24D;
        return new double[] { fx, fy, fz };
    }

    public static double[] pointFromFractions(AxisAlignedBB bb, double fx, double fy, double fz) {
        double w = bb.maxX - bb.minX;
        double h = bb.maxY - bb.minY;
        double d = bb.maxZ - bb.minZ;
        double cx = (bb.minX + bb.maxX) * 0.5D;
        double cz = (bb.minZ + bb.maxZ) * 0.5D;
        return new double[] {
                cx + fx * w,
                bb.minY + fy * h,
                cz + fz * d
        };
    }

    public static float[] computeLookAngles(
            double eyeX, double eyeY, double eyeZ,
            double targetX, double targetY, double targetZ) {
        double dx = targetX - eyeX;
        double dy = targetY - eyeY;
        double dz = targetZ - eyeZ;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.atan2(dz, dx) * 180.0D / Math.PI) - 90.0F;
        float pitch = (float) -(Math.atan2(dy, horiz) * 180.0D / Math.PI);
        if (pitch > 90.0F) {
            pitch = 90.0F;
        } else if (pitch < -90.0F) {
            pitch = -90.0F;
        }
        return new float[] { yaw, pitch };
    }
}
