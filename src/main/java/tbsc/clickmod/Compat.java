package tbsc.clickmod;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import tbsc.clickmod.impl.AutoAimHelper;
import tbsc.clickmod.impl.TbscClick;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Because this mod supports multiple versions of Minecraft at the same time, this support class will contain as much
 * general code as possible, and the main class will have all version-dependent code.
 * @author tbsc on 02/09/2021
 */
public class Compat {

    private final TbscClick mod;

    public static boolean shouldLeftClick = false;
    public static boolean shouldSmartAttack = false;
    public static boolean shouldRightClick = false;
    public static boolean holdingRightButton = false;
    public static int clickTickInterval = 1;
    boolean holdRightWasPressed = false;
    private int leftCooldown = 0;
    private int rightCooldown = 0;
    private int smartCooldown = -1;
    private int viewJitterCooldown = 0;
    private float anchorYaw = 0.0F;
    private float anchorPitch = 0.0F;
    private float lastAppliedYaw = 0.0F;
    private float lastAppliedPitch = 0.0F;
    private boolean wasAnyClickingActive = false;
    private boolean wasInGui = false;
    private long guiResumeAtMs = 0L;
    private volatile boolean serverViewAdjusted = false;
    private boolean pendingServerRestore = false;
    private boolean restoreActive = false;
    private long restoreDelayDoneAtMs = 0L;
    private float restoreStartYaw = 0.0F;
    private float restoreStartPitch = 0.0F;
    private float restoreTargetYaw = 0.0F;
    private float restoreTargetPitch = 0.0F;
    private int restoreStep = 0;
    private int restoreTotalSteps = 10;
    private float restoreArcAmp = 0.0F;
    private boolean autoEating = false;
    private boolean wasUsingItemPaused = false;
    private long eatResumeAtMs = 0L;
    private long lastAttackAtMs = 0L;
    private final AutoAimHelper autoAim = new AutoAimHelper();

    public Compat(TbscClick mod) {
        this.mod = mod;
    }

    public void onServerPosLook() {
        if ((shouldLeftClick || shouldSmartAttack || shouldRightClick) && mod.isRestoreServerViewEnabled()) {
            serverViewAdjusted = true;
        }
    }

    public void resetServerViewState() {
        serverViewAdjusted = false;
        pendingServerRestore = false;
        restoreActive = false;
        autoAim.reset();
    }

    public void onTick() {
        if (!mod.isGamePaused()) {
            Random rnd = ThreadLocalRandom.current();
            boolean anyClickingActive = shouldLeftClick || shouldSmartAttack || shouldRightClick;
            if (anyClickingActive && !wasAnyClickingActive) {
                anchorYaw = mod.getPlayerYaw();
                anchorPitch = mod.getPlayerPitch();
                lastAppliedYaw = anchorYaw;
                lastAppliedPitch = anchorPitch;
                viewJitterCooldown = nextViewIntervalTicks(mod.getViewJitterIntervalTicks(), rnd);
            }
            wasAnyClickingActive = anyClickingActive;

            boolean inGame = mod.isInGame();
            if (!inGame) {
                wasInGui = true;
            } else if (wasInGui) {
                wasInGui = false;
                int delayMs = randomBetween(mod.getGuiResumeMinDelayMs(), mod.getGuiResumeMaxDelayMs(), rnd);
                guiResumeAtMs = delayMs > 0 ? System.currentTimeMillis() + delayMs : 0L;
            }
            boolean guiCooldownPassed = !mod.isPauseAutoAttackInGui() || System.currentTimeMillis() >= guiResumeAtMs;
            long nowMs = System.currentTimeMillis();
            boolean lowHealthNeedEat = (shouldLeftClick || shouldSmartAttack)
                    && mod.isAutoEatLowHealthEnabled()
                    && mod.getPlayerHealth() <= (float) mod.getAutoEatHealthThreshold();
            boolean lowHungerNeedEat = mod.isAutoEatLowHungerEnabled()
                    && mod.getPlayerFoodLevel() <= mod.getAutoEatHungerThreshold();
            boolean attackGuard = mod.isPlayerAttacking() || (!autoEating && (nowMs - lastAttackAtMs) < 250L);
            boolean shouldAutoEat = inGame
                    && !holdingRightButton
                    && !attackGuard
                    && (lowHealthNeedEat || lowHungerNeedEat)
                    && mod.canEatOffhand();
            if (shouldAutoEat) {
                mod.setHoldButton(mod.getUseKey(), true);
                autoEating = true;
            } else if (autoEating) {
                if (!holdingRightButton) {
                    mod.setHoldButton(mod.getUseKey(), false);
                }
                autoEating = false;
            }
            boolean usingItemPaused = autoEating || (mod.isPauseAttackWhileEating() && mod.isPlayerUsingItem());
            if (usingItemPaused) {
                wasUsingItemPaused = true;
            } else if (wasUsingItemPaused) {
                wasUsingItemPaused = false;
                int delayMs = randomBetween(mod.getEatResumeMinDelayMs(), mod.getEatResumeMaxDelayMs(), rnd);
                eatResumeAtMs = delayMs > 0 ? nowMs + delayMs : 0L;
            }
            boolean eatCooldownPassed = nowMs >= eatResumeAtMs;
            boolean allowAttackInCurrentScreen = (!mod.isPauseAutoAttackInGui() || inGame)
                    && guiCooldownPassed
                    && !usingItemPaused
                    && eatCooldownPassed;

            /* AUTO LEFT CLICK */

            if (shouldLeftClick && allowAttackInCurrentScreen) {
                if (leftCooldown <= 0) {
                    leftClick(false);
                    leftCooldown = nextCooldownTicks(clickTickInterval, mod.getClickJitterMaxTicks(), rnd) - 1;
                } else {
                    leftCooldown--;
                }
            }

            /* SMART ATTACK */

            if (shouldSmartAttack && allowAttackInCurrentScreen) {
                boolean targetReady = !mod.isSmartAttackRequireLivingEntity() || isAimingAtLivingEntity();
                if (targetReady && mod.getSmartAttackCooldown() == 1.0F) {
                    if (smartCooldown < 0) {
                        smartCooldown = nextSmartDelayTicks(mod.getSmartAttackJitterTicks(), rnd);
                    }
                    if (smartCooldown <= 0) {
                        leftClick(true);
                        smartCooldown = -1;
                    } else {
                        smartCooldown--;
                    }
                } else {
                    smartCooldown = -1;
                }
            }

            /* AUTO RIGHT CLICK */

            if (shouldRightClick) {
                if (!mod.isInGame() && !mod.isInPauseMenu()) {
                    // Right clicking has probably caused a GUI to open, stop auto clicking
                    mod.sendMessage("Auto right clicking has stopped because a GUI opened");
                    shouldRightClick = false;
                } else if (rightCooldown <= 0) {
                    mcReflRightClick();
                    rightCooldown = nextCooldownTicks(clickTickInterval, mod.getClickJitterMaxTicks(), rnd) - 1;
                } else {
                    rightCooldown--;
                }
            }

            /* SERVER VIEW RESTORE & BOUNDED VIEW JITTER */

            if (anyClickingActive && inGame) {
                float curYaw = mod.getPlayerYaw();
                float curPitch = mod.getPlayerPitch();

                if (serverViewAdjusted) {
                    serverViewAdjusted = false;
                    if (mod.isRestoreServerViewEnabled()
                            && angleDistanceDeg(curYaw, curPitch, anchorYaw, anchorPitch) >= mod.getServerViewRestoreThresholdDeg()) {
                        pendingServerRestore = true;
                        restoreActive = false;
                        int waitMs = randomBetween(
                                mod.getServerViewRestoreMinDelayMs(),
                                mod.getServerViewRestoreMaxDelayMs(),
                                rnd);
                        restoreDelayDoneAtMs = System.currentTimeMillis() + waitMs;
                        lastAppliedYaw = curYaw;
                        lastAppliedPitch = curPitch;
                    }
                }

                if (pendingServerRestore) {
                    if (hasManualLookChange(curYaw, curPitch, lastAppliedYaw, lastAppliedPitch)) {
                        // Player moved the camera manually during the reaction window: follow player.
                        pendingServerRestore = false;
                        restoreActive = false;
                        anchorYaw = curYaw;
                        anchorPitch = curPitch;
                        lastAppliedYaw = curYaw;
                        lastAppliedPitch = curPitch;
                        viewJitterCooldown = nextViewIntervalTicks(mod.getViewJitterIntervalTicks(), rnd);
                    } else if (System.currentTimeMillis() >= restoreDelayDoneAtMs) {
                        if (!restoreActive) {
                            restoreActive = true;
                            restoreStartYaw = curYaw;
                            restoreStartPitch = curPitch;
                            float[] target = sampleImpreciseTarget(
                                    anchorYaw,
                                    anchorPitch,
                                    mod.getServerViewRestoreOffsetDeg(),
                                    rnd);
                            restoreTargetYaw = target[0];
                            restoreTargetPitch = target[1];
                            restoreStep = 0;
                            int baseDur = Math.max(2, mod.getServerViewRestoreDurationTicks());
                            restoreTotalSteps = Math.max(2, baseDur + rnd.nextInt(5) - 2);
                            restoreArcAmp = (rnd.nextFloat() * 2.0F - 1.0F) * 1.8F;
                        }
                        restoreStep++;
                        float[] next = stepHumanRestore(
                                restoreStartYaw,
                                restoreStartPitch,
                                restoreTargetYaw,
                                restoreTargetPitch,
                                restoreStep,
                                restoreTotalSteps,
                                restoreArcAmp,
                                rnd);
                        mod.setPlayerLook(next[0], next[1]);
                        lastAppliedYaw = next[0];
                        lastAppliedPitch = next[1];
                        if (restoreStep >= restoreTotalSteps) {
                            pendingServerRestore = false;
                            restoreActive = false;
                            anchorYaw = next[0];
                            anchorPitch = next[1];
                            viewJitterCooldown = nextViewIntervalTicks(mod.getViewJitterIntervalTicks(), rnd);
                        }
                    }
                } else if (guiCooldownPassed) {
                    boolean manualMoved = hasManualLookChange(curYaw, curPitch, lastAppliedYaw, lastAppliedPitch);
                    if (manualMoved) {
                        // Player moved the camera manually: follow them instead of snapping back.
                        anchorYaw = curYaw;
                        anchorPitch = curPitch;
                        lastAppliedYaw = curYaw;
                        lastAppliedPitch = curPitch;
                        autoAim.reset();
                        viewJitterCooldown = nextViewIntervalTicks(mod.getViewJitterIntervalTicks(), rnd);
                    } else {
                        boolean aimMoved = false;
                        if (mod.isAutoAimEnabled() && !usingItemPaused && (shouldLeftClick || shouldSmartAttack)) {
                            float[] aimNext = autoAim.tickAutoAim(
                                    mod.getMinecraft(),
                                    curYaw,
                                    curPitch,
                                    mod.getAutoAimRange(),
                                    mod.getAutoAimFovDeg(),
                                    mod.getAutoAimOffsetFactor(),
                                    mod.getAutoAimDurationTicks(),
                                    mod.getAutoAimSearchDelayMs(),
                                    mod.getAutoAimMinPitchDeg(),
                                    mod.getAutoAimMaxPitchDeg(),
                                    mod.isAutoAimHostileOnly(),
                                    mod.isAutoAimIgnoreWalls(),
                                    rnd);
                            if (aimNext != null) {
                                mod.setPlayerLook(aimNext[0], aimNext[1]);
                                anchorYaw = aimNext[0];
                                anchorPitch = aimNext[1];
                                lastAppliedYaw = aimNext[0];
                                lastAppliedPitch = aimNext[1];
                                aimMoved = true;
                            }
                        } else {
                            autoAim.reset();
                        }

                        if (!aimMoved && mod.isViewJitterEnabled()) {
                            if (viewJitterCooldown <= 0) {
                                if (rnd.nextDouble() < mod.getViewJitterChance()) {
                                    float[] next = stepView(
                                            curYaw,
                                            curPitch,
                                            anchorYaw,
                                            anchorPitch,
                                            mod.getViewJitterMaxYawDeg(),
                                            mod.getViewJitterMaxPitchDeg(),
                                            mod.getViewJitterStepDeg(),
                                            rnd);
                                    mod.setPlayerLook(next[0], next[1]);
                                    lastAppliedYaw = next[0];
                                    lastAppliedPitch = next[1];
                                }
                                viewJitterCooldown = nextViewIntervalTicks(mod.getViewJitterIntervalTicks(), rnd) - 1;
                            } else {
                                viewJitterCooldown--;
                            }
                        }
                    }
                }
        } else if (!anyClickingActive) {
                if (autoEating && !shouldAutoEat) {
                    if (!holdingRightButton) {
                        mod.setHoldButton(mod.getUseKey(), false);
                    }
                    autoEating = false;
                }
                resetServerViewState();
            }

            /* HOLD RIGHT CLICK */

            // When in another screen, key should be held and right click cooldown is over, right click
            if (holdingRightButton && !mod.isInGame() && mcReflRightClickDelayTimer() == 0 && !mod.isPlayerHandBusy()) {
                mcReflRightClick();
            }

            if (holdRightWasPressed && !mod.getToggleHoldRightKey().isDown()) {
                holdingRightButton = !holdingRightButton;
                mod.setHoldButton(mod.getUseKey(), holdingRightButton);
                holdRightWasPressed = false;
            }
        }
    }

    public void onKeyPressed() {
        if (mod.getToggleLeftKey().isDown()) {
            disableSmartAttackByConflict();
            shouldLeftClick = !shouldLeftClick;
        }
        if (mod.getToggleSmartAttackKey().isDown()) {
            disableAutoLeftByConflict();
            shouldSmartAttack = !shouldSmartAttack;
        }
        if (mod.getToggleRightKey().isDown()) {
            disableHoldRightByConflict();
            shouldRightClick = !shouldRightClick;
        }
        if (mod.getToggleHoldRightKey().isDown()) {
            disableAutoRightByConflict();
            holdRightWasPressed = true;
        }

        if (mod.getSpeedKey().isDown()) {
            int chatId = 8327; // magic number
            String plural = "s";
            if ((clickTickInterval += mod.getTicksStepBetweenClicks()) > mod.getMaxTicksBetweenClicks()) {
                plural = "";
                clickTickInterval = mod.getMinTicksBetweenClicks();
            }
            mod.sendMessageWithId("New auto click interval: every " + clickTickInterval + " tick" + plural, chatId);
        }
    }

    private boolean isAimingAtLivingEntity() {
        IRayTrace rayTrace = mod.getRayTrace();
        return rayTrace.isEntityTrace() && rayTrace.isLookingAtLivingEntity(mod.getMinecraft());
    }

    /**
     * @param smart If true, waits until the attack cooldown is over before clicking again, despite being called.
     */
    public void leftClick(boolean smart) {
        Minecraft minecraft = mod.getMinecraft();
        IRayTrace rayTrace = mod.getRayTrace();
        if (smart && mod.isSmartAttackRequireLivingEntity()
                && !(rayTrace.isEntityTrace() && rayTrace.isLookingAtLivingEntity(minecraft))) {
            return;
        }
        mod.postClickInputEvent();
        if (!smart || mod.getSmartAttackCooldown() == 1.0F) {
            lastAttackAtMs = System.currentTimeMillis();
            if (rayTrace.isBlockTrace() && !rayTrace.isMissType() && !rayTrace.isEmptyBlock(minecraft)) {
                rayTrace.leftClickBlock(minecraft);
            } else if (rayTrace.isEntityTrace() && rayTrace.isLookingAtEntity(minecraft)) {
                rayTrace.leftClickEntity(minecraft);
            }
            mod.swingHandIfShould();
        }
    }

    /**
     * Calls Minecraft.startUseItem using reflection.
     */
    public void mcReflRightClick() {
        mcReflInvokeMethod(mod.getRightClickMouseMethodMapping());
    }

    private Field leftClickCounterField = null;

    private void mcReflSetLeftClickCounter(int leftClickCounter) {
        try {
            if (leftClickCounterField == null) {
                leftClickCounterField = ObfuscationReflectionHelper.findField(Minecraft.class, mod.getLeftClickCounterFieldMapping());
            }
            leftClickCounterField.setAccessible(true);
            leftClickCounterField.set(mod.getMinecraft(), leftClickCounter);
        } catch (IllegalAccessException e) {
            e.printStackTrace();
        }
    }


    private void mcReflLeftClick(int leftClickCounter) {
        mcReflSetLeftClickCounter(leftClickCounter);
        mcReflInvokeMethod(mod.getLeftClickMouseMethodMapping());
    }

    private Field rightClickDelayTimerField = null;

    private int mcReflRightClickDelayTimer() {
        try {
            if (rightClickDelayTimerField == null) {
                rightClickDelayTimerField = ObfuscationReflectionHelper.findField(Minecraft.class, mod.getRightClickDelayTimerFieldMapping());
            }
            rightClickDelayTimerField.setAccessible(true);
            return (int) rightClickDelayTimerField.get(mod.getMinecraft());
        } catch (IllegalAccessException e) {
            e.printStackTrace();
            return 0;
        }
    }

    private void mcReflInvokeMethod(String name) {
        mcReflInvokeMethod(name, new Class[0], new Object[0]);
    }

    private void mcReflInvokeMethod(String name, Class<?>[] types, Object[] args) {
        reflInvokeMethod(Minecraft.class, mod.getMinecraft(), name, types, args);
    }

    private <T> void reflInvokeMethod(Class<T> clazz, T instance, String name) {
        reflInvokeMethod(clazz, instance, name, new Class[0], new Object[0]);
    }

    private final Map<String, Method> methods = new HashMap<>();

    public <T> void reflInvokeMethod(Class<T> clazz, T instance, String name, Class<?>[] types, Object[] args) {
        try {
            if (methods.get(clazz.getName() + name) == null) {
                methods.put(clazz.getName() + name, ObfuscationReflectionHelper.findMethod(clazz, name, Void.TYPE, types));
            }
            Method method = methods.get(clazz.getName() + name);
            method.setAccessible(true);
            method.invoke(instance, args);
        } catch (IllegalAccessException | InvocationTargetException e) {
            e.printStackTrace();
        }
    }

    private void disableAutoLeftByConflict() {
        if (shouldLeftClick) {
            shouldLeftClick = false;
            mod.sendMessage("Conflict: Disabled auto click left button.");
        }
    }

    private void disableSmartAttackByConflict() {
        if (shouldSmartAttack) {
            shouldSmartAttack = false;
            mod.sendMessage("Conflict: Disabled auto smart attack.");
        }
    }

    private void disableHoldRightByConflict() {
        if (holdingRightButton) {
            holdRightWasPressed = true;
            mod.sendMessage("Conflict: Disabled holding right button.");
        }
    }

    private void disableAutoRightByConflict() {
        if (shouldRightClick) {
            shouldRightClick = false;
            mod.sendMessage("Conflict: Disabled auto clicking right button.");
        }
    }

    public void onRenderGameOverlay() {
        List<String> renderList = new ArrayList<>();

        if (shouldLeftClick) {
            renderList.add("Auto Left Clicking");
        }
        if (shouldRightClick) {
            renderList.add("Auto Right Clicking");
        }
        if (shouldSmartAttack) {
            renderList.add("Auto Smart Attacking");
        }
        if (holdingRightButton) {
            renderList.add("Holding Right Button");
        }

        for (int i = 0; i < renderList.size(); ++i) {
            String renderString = renderList.get(i);
            mod.renderTextOnScreen(renderString, 6, 6 + 10 * i, 0xFF0000);
        }
    }

    public void onInitGuiPre() {
        // Triggered when opening any screen that isn't the game
        // Opening a screen clears all pressed keybinds, so make it pressed again
        // This will persist when exiting the screen
        if (holdingRightButton) {
            mod.setHoldButton(mod.getUseKey(), true);
        }
    }

    public static boolean hasManualLookChange(float curYaw, float curPitch, float lastYaw, float lastPitch) {
        return Math.abs(wrapDegrees(curYaw - lastYaw)) > 0.05F || Math.abs(curPitch - lastPitch) > 0.05F;
    }

    public static int randomBetween(int minMs, int maxMs, Random rnd) {
        int lo = Math.max(0, minMs);
        int hi = Math.max(lo, maxMs);
        return lo == hi ? lo : lo + rnd.nextInt(hi - lo + 1);
    }

    public static double angleDistanceDeg(float yawA, float pitchA, float yawB, float pitchB) {
        double dy = wrapDegrees(yawA - yawB);
        double dp = pitchA - pitchB;
        return Math.sqrt(dy * dy + dp * dp);
    }

    public static float wrapDegrees(float deg) {
        float v = deg % 360.0F;
        if (v >= 180.0F) {
            v -= 360.0F;
        }
        if (v < -180.0F) {
            v += 360.0F;
        }
        return v;
    }

    public static float[] sampleImpreciseTarget(float anchorYaw, float anchorPitch, double maxOffsetDeg, Random rnd) {
        double maxOff = Math.max(0.0D, maxOffsetDeg);
        if (maxOff <= 0.0D) {
            return new float[] { anchorYaw, anchorPitch };
        }
        double angle = rnd.nextDouble() * Math.PI * 2.0D;
        double radius = (0.35D + rnd.nextDouble() * 0.65D) * maxOff;
        float yaw = anchorYaw + (float) (Math.cos(angle) * radius);
        float pitch = anchorPitch + (float) (Math.sin(angle) * radius * 0.7D);
        if (pitch > 90.0F) {
            pitch = 90.0F;
        } else if (pitch < -90.0F) {
            pitch = -90.0F;
        }
        return new float[] { yaw, pitch };
    }

    public static float[] stepHumanRestore(
            float startYaw,
            float startPitch,
            float targetYaw,
            float targetPitch,
            int step,
            int totalSteps,
            float arcAmp,
            Random rnd) {
        int n = Math.max(1, totalSteps);
        double t = Math.min(1.0D, Math.max(0.0D, (double) step / (double) n));
        // Smoothstep ease-in-out curve for natural acceleration/deceleration.
        double s = t * t * (3.0D - 2.0D * t);
        float dYaw = wrapDegrees(targetYaw - startYaw);
        float dPitch = targetPitch - startPitch;
        float arc = t < 1.0D ? (float) (Math.sin(Math.PI * t) * arcAmp) : 0.0F;
        float noiseYaw = t < 1.0D ? (rnd.nextFloat() - 0.5F) * 0.14F : 0.0F;
        float noisePitch = t < 1.0D ? (rnd.nextFloat() - 0.5F) * 0.10F : 0.0F;
        float nextYaw = startYaw + (float) (dYaw * s) + arc + noiseYaw;
        float nextPitch = startPitch + (float) (dPitch * s) + arc * 0.35F + noisePitch;
        if (nextPitch > 90.0F) {
            nextPitch = 90.0F;
        } else if (nextPitch < -90.0F) {
            nextPitch = -90.0F;
        }
        return new float[] { nextYaw, nextPitch };
    }

    public static int nextCooldownTicks(int baseTicks, int jitterMaxTicks, Random rnd) {
        int base = Math.max(1, baseTicks);
        if (jitterMaxTicks <= 0) {
            return base;
        }
        int delta = (int) Math.round((rnd.nextDouble() - rnd.nextDouble()) * jitterMaxTicks);
        return Math.max(1, base + delta);
    }

    public static int nextSmartDelayTicks(int smartJitterTicks, Random rnd) {
        if (smartJitterTicks <= 0) {
            return 0;
        }
        return rnd.nextInt(smartJitterTicks + 1);
    }

    public static int nextViewIntervalTicks(int baseTicks, Random rnd) {
        int base = Math.max(1, baseTicks);
        double factor = 0.75D + rnd.nextDouble() * 0.50D;
        return Math.max(1, (int) Math.round(base * factor));
    }

    public static float[] stepView(
            float currentYaw,
            float currentPitch,
            float anchorYaw,
            float anchorPitch,
            double maxYawDeg,
            double maxPitchDeg,
            double stepDeg,
            Random rnd) {
        float nextYaw = stepAxis(currentYaw, anchorYaw, (float) Math.max(0.0D, maxYawDeg),
                (float) Math.max(0.0D, stepDeg), rnd);
        float nextPitch = stepAxis(currentPitch, anchorPitch, (float) Math.max(0.0D, maxPitchDeg),
                (float) Math.max(0.0D, stepDeg), rnd);
        if (nextPitch > 90.0F) {
            nextPitch = 90.0F;
        } else if (nextPitch < -90.0F) {
            nextPitch = -90.0F;
        }
        return new float[] { nextYaw, nextPitch };
    }

    private static float stepAxis(float current, float anchor, float maxDrift, float maxStep, Random rnd) {
        if (maxDrift <= 0.0F || maxStep <= 0.0F) {
            return current;
        }
        float minBound = anchor - maxDrift;
        float maxBound = anchor + maxDrift;
        float offset = current - anchor;
        float bias = -0.25F * (offset / maxDrift);
        float delta = ((rnd.nextFloat() * 2.0F - 1.0F) + bias) * maxStep;
        float candidate = current + delta;
        if (candidate < minBound) {
            candidate = minBound + rnd.nextFloat() * Math.min(maxStep, maxDrift * 0.25F);
        } else if (candidate > maxBound) {
            candidate = maxBound - rnd.nextFloat() * Math.min(maxStep, maxDrift * 0.25F);
        }
        return candidate;
    }
}
