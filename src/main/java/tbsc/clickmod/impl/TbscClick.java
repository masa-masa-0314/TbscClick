package tbsc.clickmod.impl;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.item.ItemAppleGold;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import org.lwjgl.input.Keyboard;
import tbsc.clickmod.Compat;
import tbsc.clickmod.IClick;
import tbsc.clickmod.IKeyBind;
import tbsc.clickmod.IRayTrace;

@Mod(modid = TbscClick.MODID, clientSideOnly = true, useMetadata = true,
        guiFactory = "tbsc.clickmod.impl.TbscGuiFactory")
public class TbscClick implements IClick {

    public static final String MODID = "tbscclick";
    public static TbscClick INSTANCE;

    public static KeyBinding keyToggleRight;
    public static KeyBinding keyToggleLeft;
    public static KeyBinding keyToggleSmartAttack;
    public static KeyBinding keyToggleHoldRight;
    public static KeyBinding keySpeed;
    private IKeyBind myKeyUse;
    private IKeyBind myKeyToggleRight;
    private IKeyBind myKeyToggleLeft;
    private IKeyBind myKeyToggleSmartAttack;
    private IKeyBind myKeyToggleHoldRight;
    private IKeyBind myKeySpeed;

    private static final String KEY_TICKS_STEP = "ticksStep";
    private static final int DEF_TICKS_STEP = 1;
    private int ticksStepBetweenClicks = DEF_TICKS_STEP;

    private static final String KEY_MAX_TICKS = "maxTicksBetweenClicks";
    private static final int DEF_MAX_TICKS = 10;
    private int maxTicksBetweenClicks = DEF_MAX_TICKS;

    private static final String KEY_MIN_TICKS = "minTicksBetweenClicks";
    private static final int DEF_MIN_TICKS = 1;
    private int minTicksBetweenClicks = DEF_MIN_TICKS;

    private int clickJitterMaxTicks = 2;
    private int smartAttackJitterTicks = 4;
    private boolean enableViewJitter = true;
    private double viewJitterMaxYawDeg = 0.6D;
    private double viewJitterMaxPitchDeg = 0.4D;
    private double viewJitterStepDeg = 0.18D;
    private int viewJitterIntervalTicks = 40;
    private double viewJitterChance = 0.35D;
    private boolean smartAttackRequireLivingEntity = true;
    private boolean pauseAttackWhileEating = true;
    private boolean autoEatLowHealth = true;
    private double autoEatHealthThreshold = 12.0D;
    private boolean autoEatLowHunger = true;
    private int autoEatHungerThreshold = 14;
    private int eatResumeMinDelayMs = 500;
    private int eatResumeMaxDelayMs = 1000;
    private boolean pauseAutoAttackInGui = true;
    private int guiResumeMinDelayMs = 800;
    private int guiResumeMaxDelayMs = 1500;
    private boolean restoreServerView = true;
    private int serverViewRestoreMinDelayMs = 1000;
    private int serverViewRestoreMaxDelayMs = 3000;
    private double serverViewRestoreThresholdDeg = 1.5D;
    private int serverViewRestoreDurationTicks = 10;
    private double serverViewRestoreOffsetDeg = 1.5D;
    private boolean enableAutoAim = true;
    private double autoAimRange = 4.5D;
    private double autoAimFovDeg = 90.0D;
    private int autoAimDurationTicks = 8;
    private int autoAimSearchDelayMs = 1200;
    private double autoAimOffsetFactor = 0.28D;
    private double autoAimMinPitchDeg = -35.0D;
    private double autoAimMaxPitchDeg = 45.0D;
    private boolean autoAimHostileOnly = true;
    private boolean autoAimIgnoreWalls = false;

    private Minecraft minecraft = null;
    public static Configuration config;

    private Compat compat;

    @Mod.EventHandler
    public void onPreInit(FMLPreInitializationEvent event) {
        INSTANCE = this;
        compat = new Compat(this);

        MinecraftForge.EVENT_BUS.register(this);

        keyToggleRight = new KeyBinding("key.tbscclick.toggleright", Keyboard.KEY_G, "key.categories.tbscclick");
        keyToggleLeft = new KeyBinding("key.tbscclick.toggleleft", Keyboard.KEY_H, "key.categories.tbscclick");
        keyToggleSmartAttack = new KeyBinding("key.tbscclick.togglesmartattack", Keyboard.KEY_V, "key.categories.tbscclick");
        keyToggleHoldRight = new KeyBinding("key.tbscclick.toggleholdright", Keyboard.KEY_B, "key.categories.tbscclick");
        keySpeed = new KeyBinding("key.tbscclick.speed", Keyboard.KEY_N, "key.categories.tbscclick");

        ClientRegistry.registerKeyBinding(keyToggleRight);
        ClientRegistry.registerKeyBinding(keyToggleLeft);
        ClientRegistry.registerKeyBinding(keyToggleSmartAttack);
        ClientRegistry.registerKeyBinding(keyToggleHoldRight);
        ClientRegistry.registerKeyBinding(keySpeed);

        minecraft = Minecraft.getMinecraft();

        myKeyUse = new KeyBind(minecraft.gameSettings.keyBindUseItem);
        myKeyToggleRight = new KeyBind(keyToggleRight);
        myKeyToggleLeft = new KeyBind(keyToggleLeft);
        myKeyToggleSmartAttack = new KeyBind(keyToggleSmartAttack);
        myKeyToggleHoldRight = new KeyBind(keyToggleHoldRight);
        myKeySpeed = new KeyBind(keySpeed);

        config = new Configuration(event.getSuggestedConfigurationFile());
        try {
            processConfig();
        } catch (Exception e) {
            event.getModLog().error("Failed loading config");
        } finally {
            if (config.hasChanged()) {
                config.save();
            }
        }
    }

    public void processConfig() {
        ticksStepBetweenClicks = config.get(Configuration.CATEGORY_GENERAL, KEY_TICKS_STEP, DEF_TICKS_STEP,
                "When changing auto click interval, by how much should it change", 1, 9999999).getInt();
        maxTicksBetweenClicks = config.get(Configuration.CATEGORY_GENERAL, KEY_MAX_TICKS, DEF_MAX_TICKS,
                "The maximal auto click interval possible before looping back to the minimum", 1, 9999999).getInt();
        minTicksBetweenClicks = config.get(Configuration.CATEGORY_GENERAL, KEY_MIN_TICKS, DEF_MIN_TICKS,
                "The minimal auto click interval", 1, 9999999).getInt();
        clickJitterMaxTicks = config.get(Configuration.CATEGORY_GENERAL, "clickJitterMaxTicks", 2,
                "Symmetric random jitter (+/- ticks) added to click interval (0 to disable)", 0, 100).getInt();
        smartAttackJitterTicks = config.get(Configuration.CATEGORY_GENERAL, "smartAttackJitterTicks", 4,
                "Random extra delay ticks (0..N) after smart attack cooldown reaches 100%", 0, 100).getInt();
        enableViewJitter = config.get(Configuration.CATEGORY_GENERAL, "enableViewJitter", true,
                "Enable bounded random camera yaw/pitch micro-jitter while auto-clicking").getBoolean();
        viewJitterMaxYawDeg = config.get(Configuration.CATEGORY_GENERAL, "viewJitterMaxYawDeg", 0.6D,
                "Maximum yaw drift in degrees from the anchor angle when toggled on", 0.0D, 15.0D).getDouble();
        viewJitterMaxPitchDeg = config.get(Configuration.CATEGORY_GENERAL, "viewJitterMaxPitchDeg", 0.4D,
                "Maximum pitch drift in degrees from the anchor angle when toggled on", 0.0D, 15.0D).getDouble();
        viewJitterStepDeg = config.get(Configuration.CATEGORY_GENERAL, "viewJitterStepDeg", 0.18D,
                "Maximum single-step yaw/pitch change in degrees", 0.0D, 5.0D).getDouble();
        viewJitterIntervalTicks = config.get(Configuration.CATEGORY_GENERAL, "viewJitterIntervalTicks", 40,
                "Base interval in ticks between camera micro-jitter checks", 1, 1200).getInt();
        viewJitterChance = config.get(Configuration.CATEGORY_GENERAL, "viewJitterChance", 0.35D,
                "Probability (0.0-1.0) to apply a camera micro-jitter on each check", 0.0D, 1.0D).getDouble();
        smartAttackRequireLivingEntity = config.get(Configuration.CATEGORY_GENERAL, "smartAttackRequireLivingEntity", true,
                "Only swing in Smart Attack mode when aiming at a living entity/mob").getBoolean();
        pauseAttackWhileEating = config.get(Configuration.CATEGORY_GENERAL, "pauseAttackWhileEating", true,
                "Pause auto left click and smart attack while eating or using an item").getBoolean();
        autoEatLowHealth = config.get(Configuration.CATEGORY_GENERAL, "autoEatLowHealth", true,
                "Automatically eat food from offhand and pause attacking when health is low").getBoolean();
        autoEatHealthThreshold = config.get(Configuration.CATEGORY_GENERAL, "autoEatHealthThreshold", 12.0D,
                "Health threshold (half-hearts, 12.0 = 6 hearts) to trigger offhand auto-eat", 1.0D, 20.0D).getDouble();
        autoEatLowHunger = config.get(Configuration.CATEGORY_GENERAL, "autoEatLowHunger", true,
                "Automatically eat food from offhand when hunger drops to threshold (pauses when GUI open or attacking)").getBoolean();
        autoEatHungerThreshold = config.get(Configuration.CATEGORY_GENERAL, "autoEatHungerThreshold", 14,
                "Hunger threshold (0-20, 14 = 7 drumsticks) to trigger offhand auto-eat", 1, 20).getInt();
        eatResumeMinDelayMs = config.get(Configuration.CATEGORY_GENERAL, "eatResumeMinDelayMs", 500,
                "Minimum delay in milliseconds after eating/using an item before auto-attack resumes", 0, 10000).getInt();
        eatResumeMaxDelayMs = config.get(Configuration.CATEGORY_GENERAL, "eatResumeMaxDelayMs", 1000,
                "Maximum delay in milliseconds after eating/using an item before auto-attack resumes", 0, 10000).getInt();
        pauseAutoAttackInGui = config.get(Configuration.CATEGORY_GENERAL, "pauseAutoAttackInGui", true,
                "Pause auto left click and smart attack when any GUI screen is open").getBoolean();
        guiResumeMinDelayMs = config.get(Configuration.CATEGORY_GENERAL, "guiResumeMinDelayMs", 800,
                "Minimum delay in milliseconds after closing a GUI before auto-attack resumes", 0, 10000).getInt();
        guiResumeMaxDelayMs = config.get(Configuration.CATEGORY_GENERAL, "guiResumeMaxDelayMs", 1500,
                "Maximum delay in milliseconds after closing a GUI before auto-attack resumes", 0, 10000).getInt();
        restoreServerView = config.get(Configuration.CATEGORY_GENERAL, "restoreServerView", true,
                "Automatically restore camera angle when rotated by the server").getBoolean();
        serverViewRestoreMinDelayMs = config.get(Configuration.CATEGORY_GENERAL, "serverViewRestoreMinDelayMs", 1000,
                "Minimum reaction delay (ms) before restoring camera after server rotation", 0, 10000).getInt();
        serverViewRestoreMaxDelayMs = config.get(Configuration.CATEGORY_GENERAL, "serverViewRestoreMaxDelayMs", 3000,
                "Maximum reaction delay (ms) before restoring camera after server rotation", 0, 10000).getInt();
        serverViewRestoreThresholdDeg = config.get(Configuration.CATEGORY_GENERAL, "serverViewRestoreThresholdDeg", 1.5D,
                "Minimum angle change (degrees) required to trigger server view restore", 0.0D, 90.0D).getDouble();
        serverViewRestoreDurationTicks = config.get(Configuration.CATEGORY_GENERAL, "serverViewRestoreDurationTicks", 10,
                "Base duration in ticks for smooth human-like mouse return trajectory", 1, 60).getInt();
        serverViewRestoreOffsetDeg = config.get(Configuration.CATEGORY_GENERAL, "serverViewRestoreOffsetDeg", 1.5D,
                "Subtle natural inaccuracy (degrees) around original angle when restoring after server rotation", 0.0D, 10.0D).getDouble();
        enableAutoAim = config.get(Configuration.CATEGORY_GENERAL, "enableAutoAim", true,
                "Automatically aim at nearby mobs with human-like trajectory while auto-attacking").getBoolean();
        autoAimRange = config.get(Configuration.CATEGORY_GENERAL, "autoAimRange", 4.5D,
                "Maximum reach distance (blocks) to search for mobs", 1.0D, 6.0D).getDouble();
        autoAimFovDeg = config.get(Configuration.CATEGORY_GENERAL, "autoAimFovDeg", 90.0D,
                "Field of view (degrees) around current view to acquire mob targets", 10.0D, 360.0D).getDouble();
        autoAimDurationTicks = config.get(Configuration.CATEGORY_GENERAL, "autoAimDurationTicks", 8,
                "Base duration in ticks for smooth human-like auto-aim mouse movement", 2, 40).getInt();
        autoAimSearchDelayMs = config.get(Configuration.CATEGORY_GENERAL, "autoAimSearchDelayMs", 1200,
                "Delay (ms) without aiming at any mob before searching for a new target", 0, 10000).getInt();
        autoAimOffsetFactor = config.get(Configuration.CATEGORY_GENERAL, "autoAimOffsetFactor", 0.28D,
                "Random ring offset factor inside mob hitbox (0.0 = center, 0.28 = balanced mid-ring)", 0.0D, 0.40D).getDouble();
        autoAimMinPitchDeg = config.get(Configuration.CATEGORY_GENERAL, "autoAimMinPitchDeg", -35.0D,
                "Minimum pitch angle in degrees for auto-aim (negative = looking up, -90 = straight up)", -90.0D, 90.0D).getDouble();
        autoAimMaxPitchDeg = config.get(Configuration.CATEGORY_GENERAL, "autoAimMaxPitchDeg", 45.0D,
                "Maximum pitch angle in degrees for auto-aim (positive = looking down, 90 = straight down)", -90.0D, 90.0D).getDouble();
        autoAimHostileOnly = config.get(Configuration.CATEGORY_GENERAL, "autoAimHostileOnly", true,
                "Only target hostile mobs (IMob); set false to also target animals").getBoolean();
        autoAimIgnoreWalls = config.get(Configuration.CATEGORY_GENERAL, "autoAimIgnoreWalls", false,
                "Allow aiming at mobs through walls").getBoolean();
        if (config.hasChanged()) {
            config.save();
        }
    }

    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (event.getModID().equals(MODID)) {
            processConfig();
        }
    }

    @SubscribeEvent
    public void onClientConnected(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        try {
            event.getManager().channel().pipeline().addBefore("packet_handler", "tbscclick_poslook",
                    new ChannelInboundHandlerAdapter() {
                        @Override
                        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
                            if (msg instanceof SPacketPlayerPosLook) {
                                compat.onServerPosLook();
                            }
                            super.channelRead(ctx, msg);
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    @SubscribeEvent
    public void onClientDisconnected(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        compat.resetServerViewState();
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        compat.onTick();
    }

    @SubscribeEvent
    public void onInitGuiPre(GuiScreenEvent.InitGuiEvent.Pre event) {
        compat.onInitGuiPre();
    }

    @SubscribeEvent
    public void onKeyPressed(InputEvent.KeyInputEvent event) {
        compat.onKeyPressed();
    }

    @SubscribeEvent
    public void onRenderGameOverlay(RenderGameOverlayEvent event) {
        if (event.getType() == RenderGameOverlayEvent.ElementType.TEXT) {
            compat.onRenderGameOverlay();
        }
    }

    @Override
    public Minecraft getMinecraft() {
        return minecraft;
    }

    @Override
    public boolean isGamePaused() {
        return minecraft.isGamePaused();
    }

    @Override
    public boolean isInGame() {
        return minecraft.currentScreen == null;
    }

    @Override
    public boolean isInPauseMenu() {
        return minecraft.currentScreen instanceof GuiIngameMenu;
    }

    @Override
    public IRayTrace getRayTrace() {
        return new RayTrace(minecraft.objectMouseOver);
    }

    @Override
    public float getSmartAttackCooldown() {
        return minecraft.player.getCooledAttackStrength(0);
    }

    @Override
    public void postClickInputEvent() {
        // No-op in this version
    }

    @Override
    public void swingHandIfShould() {
        if (minecraft.player != null) {
            minecraft.player.swingArm(EnumHand.MAIN_HAND);
        }
    }

    @Override
    public void setHoldButton(IKeyBind key, boolean held) {
        key.setHeld(held);
    }

    @Override
    public IKeyBind getUseKey() {
        return myKeyUse;
    }

    @Override
    public IKeyBind getToggleRightKey() {
        return myKeyToggleRight;
    }

    @Override
    public IKeyBind getToggleLeftKey() {
        return myKeyToggleLeft;
    }

    @Override
    public IKeyBind getToggleSmartAttackKey() {
        return myKeyToggleSmartAttack;
    }

    @Override
    public IKeyBind getToggleHoldRightKey() {
        return myKeyToggleHoldRight;
    }

    @Override
    public IKeyBind getSpeedKey() {
        return myKeySpeed;
    }

    @Override
    public int getTicksStepBetweenClicks() {
        return ticksStepBetweenClicks;
    }

    @Override
    public int getMaxTicksBetweenClicks() {
        return maxTicksBetweenClicks;
    }

    @Override
    public int getMinTicksBetweenClicks() {
        return minTicksBetweenClicks;
    }

    public int getClickJitterMaxTicks() {
        return clickJitterMaxTicks;
    }

    public int getSmartAttackJitterTicks() {
        return smartAttackJitterTicks;
    }

    public boolean isViewJitterEnabled() {
        return enableViewJitter;
    }

    public double getViewJitterMaxYawDeg() {
        return viewJitterMaxYawDeg;
    }

    public double getViewJitterMaxPitchDeg() {
        return viewJitterMaxPitchDeg;
    }

    public double getViewJitterStepDeg() {
        return viewJitterStepDeg;
    }

    public int getViewJitterIntervalTicks() {
        return viewJitterIntervalTicks;
    }

    public double getViewJitterChance() {
        return viewJitterChance;
    }

    public boolean isSmartAttackRequireLivingEntity() {
        return smartAttackRequireLivingEntity;
    }

    public boolean isPauseAttackWhileEating() {
        return pauseAttackWhileEating;
    }

    public boolean isPlayerUsingItem() {
        return minecraft.player != null && minecraft.player.isHandActive();
    }

    public boolean isAutoEatLowHealthEnabled() {
        return autoEatLowHealth;
    }

    public double getAutoEatHealthThreshold() {
        return autoEatHealthThreshold;
    }

    public boolean isAutoEatLowHungerEnabled() {
        return autoEatLowHunger;
    }

    public int getAutoEatHungerThreshold() {
        return autoEatHungerThreshold;
    }

    public int getEatResumeMinDelayMs() {
        return eatResumeMinDelayMs;
    }

    public int getEatResumeMaxDelayMs() {
        return eatResumeMaxDelayMs;
    }

    public float getPlayerHealth() {
        return minecraft.player != null ? minecraft.player.getHealth() : 20.0F;
    }

    public int getPlayerFoodLevel() {
        return minecraft.player != null ? minecraft.player.getFoodStats().getFoodLevel() : 20;
    }

    public boolean isPlayerAttacking() {
        return minecraft.player != null
                && (minecraft.player.isSwingInProgress || minecraft.gameSettings.keyBindAttack.isKeyDown());
    }

    public boolean canEatOffhand() {
        if (minecraft.player == null || minecraft.player.isDead) {
            return false;
        }
        ItemStack offhand = minecraft.player.getHeldItemOffhand();
        if (offhand.isEmpty() || !(offhand.getItem() instanceof ItemFood)) {
            return false;
        }
        return minecraft.player.canEat(offhand.getItem() instanceof ItemAppleGold);
    }

    public boolean isPauseAutoAttackInGui() {
        return pauseAutoAttackInGui;
    }

    public int getGuiResumeMinDelayMs() {
        return guiResumeMinDelayMs;
    }

    public int getGuiResumeMaxDelayMs() {
        return guiResumeMaxDelayMs;
    }

    public boolean isRestoreServerViewEnabled() {
        return restoreServerView;
    }

    public int getServerViewRestoreMinDelayMs() {
        return serverViewRestoreMinDelayMs;
    }

    public int getServerViewRestoreMaxDelayMs() {
        return serverViewRestoreMaxDelayMs;
    }

    public double getServerViewRestoreThresholdDeg() {
        return serverViewRestoreThresholdDeg;
    }

    public int getServerViewRestoreDurationTicks() {
        return serverViewRestoreDurationTicks;
    }

    public double getServerViewRestoreOffsetDeg() {
        return serverViewRestoreOffsetDeg;
    }

    public boolean isAutoAimEnabled() {
        return enableAutoAim;
    }

    public double getAutoAimRange() {
        return autoAimRange;
    }

    public double getAutoAimFovDeg() {
        return autoAimFovDeg;
    }

    public int getAutoAimDurationTicks() {
        return autoAimDurationTicks;
    }

    public int getAutoAimSearchDelayMs() {
        return autoAimSearchDelayMs;
    }

    public double getAutoAimOffsetFactor() {
        return autoAimOffsetFactor;
    }

    public double getAutoAimMinPitchDeg() {
        return autoAimMinPitchDeg;
    }

    public double getAutoAimMaxPitchDeg() {
        return autoAimMaxPitchDeg;
    }

    public boolean isAutoAimHostileOnly() {
        return autoAimHostileOnly;
    }

    public boolean isAutoAimIgnoreWalls() {
        return autoAimIgnoreWalls;
    }

    public float getPlayerYaw() {
        return minecraft.player != null ? minecraft.player.rotationYaw : 0.0F;
    }

    public float getPlayerPitch() {
        return minecraft.player != null ? minecraft.player.rotationPitch : 0.0F;
    }

    public void setPlayerLook(float yaw, float pitch) {
        if (minecraft.player != null) {
            minecraft.player.rotationYaw = yaw;
            minecraft.player.rotationPitch = pitch;
        }
    }

    @Override
    public String getRightClickMouseMethodMapping() {
        return "func_147121_ag";
    }

    @Override
    public String getLeftClickCounterFieldMapping() {
        return "field_71429_W";
    }

    @Override
    public String getLeftClickMouseMethodMapping() {
        return "func_147116_af";
    }

    @Override
    public String getRightClickDelayTimerFieldMapping() {
        return "field_71467_ac";
    }

    @Override
    public void renderTextOnScreen(String text, float x, float y, int color) {
        minecraft.fontRenderer.drawString(TextFormatting.BOLD + text, x, y, color, false);
    }

    @Override
    public boolean isPlayerHandBusy() {
        return minecraft.player != null && !minecraft.player.isHandActive();
    }

    @Override
    public void sendMessage(String message) {
        minecraft.ingameGUI.getChatGUI().printChatMessage(new TextComponentString(TextFormatting.RED + message));
    }

    @Override
    public void sendMessageWithId(String message, int id) {
        compat.reflInvokeMethod(GuiNewChat.class, minecraft.ingameGUI.getChatGUI(), "func_146234_a",
                new Class[] { ITextComponent.class, int.class },
                new Object[] { new TextComponentString(message), id });
    }

}
