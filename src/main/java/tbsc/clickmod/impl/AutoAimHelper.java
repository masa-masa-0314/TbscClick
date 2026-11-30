package tbsc.clickmod.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.AxisAlignedBB;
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

    public void reset() {
        currentTargetId = -1;
        resampleCooldown = 0;
        trajectoryActive = false;
    }

    public boolean isTrajectoryActive() {
        return trajectoryActive;
    }

    /**
     * Steps camera smoothly toward a valid mob target if needed.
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
            boolean hostileOnly,
            boolean ignoreWalls,
            Random rnd) {
        if (mc == null || mc.player == null || mc.world == null) {
            reset();
            return null;
        }

        EntityLivingBase target = findBestTarget(mc, curYaw, curPitch, range, fovDeg, hostileOnly, ignoreWalls);
        if (target == null) {
            reset();
            return null;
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

        // If crosshair is already on this target, avoid robotic pixel-locking.
        if (mc.pointedEntity == target && !trajectoryActive) {
            return null;
        }

        AxisAlignedBB bb = target.getEntityBoundingBox();
        double[] point = pointFromFractions(bb, offsetFracX, offsetFracY, offsetFracZ);
        double eyeX = mc.player.posX;
        double eyeY = mc.player.posY + mc.player.getEyeHeight();
        double eyeZ = mc.player.posZ;
        float[] aimAngles = computeLookAngles(eyeX, eyeY, eyeZ, point[0], point[1], point[2]);
        float targetYaw = aimAngles[0];
        float targetPitch = aimAngles[1];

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
        if (step >= totalSteps) {
            trajectoryActive = false;
        }
        return next;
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
            if (!(e instanceof EntityLivingBase)) {
                continue;
            }
            EntityLivingBase living = (EntityLivingBase) e;
            if (living == mc.player || !living.isEntityAlive() || living.isInvisible()) {
                continue;
            }
            if (living instanceof EntityPlayer || living instanceof EntityArmorStand) {
                continue;
            }
            if (living instanceof EntityTameable && ((EntityTameable) living).isTamed()) {
                continue;
            }
            if (hostileOnly && !(living instanceof IMob)) {
                continue;
            }
            double distSq = mc.player.getDistanceSq(living);
            if (distSq > maxDistSq) {
                continue;
            }
            if (!ignoreWalls && !mc.player.canEntityBeSeen(living)) {
                continue;
            }
            AxisAlignedBB bb = living.getEntityBoundingBox();
            double cx = (bb.minX + bb.maxX) * 0.5D;
            double cy = bb.minY + (bb.maxY - bb.minY) * 0.65D;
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
        double f = Math.max(0.0D, Math.min(0.45D, offsetFactor));
        double fx = (rnd.nextDouble() * 2.0D - 1.0D) * f;
        double fz = (rnd.nextDouble() * 2.0D - 1.0D) * f;
        // Upper-torso to head region [0.42, 0.86] instead of exact 0.50 center.
        double fy = 0.42D + rnd.nextDouble() * 0.44D;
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
