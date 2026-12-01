package tbsc.clickmod.impl;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Clean tabbed configuration screen with draggable sliders, colored toggles, and hover tooltips.
 */
public class TbscConfigScreen extends GuiScreen {

    private static final String[] TAB_NAMES = {
            "点击与频率",
            "视角微抖动",
            "自动瞄准",
            "GUI与防拉回"
    };

    private final GuiScreen parentScreen;
    private int activeTab = 0;

    private final List<Entry> allEntries = new ArrayList<Entry>();
    private final List<Entry> visibleEntries = new ArrayList<Entry>();
    private Entry draggingEntry = null;

    private static final int BTN_DONE = 100;
    private static final int BTN_RESET_TAB = 101;
    private static final int BTN_CANCEL = 102;
    private static final int TAB_BASE_ID = 200;

    public TbscConfigScreen(GuiScreen parentScreen) {
        this.parentScreen = parentScreen;
        initEntries();
    }

    private void initEntries() {
        // Tab 0: 点击与频率
        addInt(0, "minTicksBetweenClicks", "最小点击间隔 (Tick)", "N 键循环切换时的最小 Tick 间隔 (1 Tick = 50ms)", 1, 1, 200);
        addInt(0, "maxTicksBetweenClicks", "最大点击间隔 (Tick)", "N 键循环切换时的最大 Tick 间隔", 10, 1, 200);
        addInt(0, "ticksStepBetweenClicks", "速度步进 (Tick)", "每次按 N 键增加的 Tick 数", 1, 1, 20);
        addInt(0, "clickJitterMaxTicks", "普通连点随机抖动 (±Tick)", "自动左/右键每次点击的对称随机抖动幅度 (0=关闭)", 2, 0, 40);
        addInt(0, "smartAttackJitterTicks", "智能攻击额外延迟 (Tick)", "攻击冷却 100% 后额外随机等待 0~N Tick 再挥剑", 4, 0, 40);
        addBool(0, "smartAttackRequireLivingEntity", "智能攻击仅瞄准生物攻击", "开启后仅当准星瞄准存活生物时才挥剑，防止空挥", true);
        addBool(0, "pauseAttackWhileEating", "进食/使用物品时暂停攻击", "开启后在吃东西、喝药或拉弓时自动暂停左键和智能攻击", true);
        addBool(0, "autoEatLowHealth", "低血量自动吃副手食物", "血量低于阈值且副手有可食用食物时暂停攻击并自动进食 (GUI打开时不吃)", true);
        addDouble(0, "autoEatHealthThreshold", "自动进食血量阈值 (半心)", "血量小于等于该值时触发进食 (12.0 = 6颗心)", 12.0D, 1.0D, 20.0D, 1);

        // Tab 1: 视角微抖动
        addBool(1, "enableViewJitter", "启用视角微抖动", "自动攻击期间偶尔轻微晃动视角，手动移动鼠标时自动跟随", true);
        addDouble(1, "viewJitterChance", "每次检查触发概率", "每次检查周期触发视角微调的概率 (0.00~1.00)", 0.35D, 0.0D, 1.0D, 2);
        addInt(1, "viewJitterIntervalTicks", "微抖动检查周期 (Tick)", "每隔多少 Tick 检查一次是否触发微抖动 (±25% 随机)", 40, 5, 200);
        addDouble(1, "viewJitterMaxYawDeg", "水平最大偏离 (°)", "相对当前锚点允许的最大 Yaw 偏移角度", 0.6D, 0.0D, 10.0D, 2);
        addDouble(1, "viewJitterMaxPitchDeg", "垂直最大偏离 (°)", "相对当前锚点允许的最大 Pitch 偏移角度", 0.4D, 0.0D, 10.0D, 2);
        addDouble(1, "viewJitterStepDeg", "单步最大微调 (°)", "每次微抖动允许的最大单步角度变化", 0.18D, 0.01D, 2.0D, 2);

        // Tab 2: 自动瞄准
        addBool(2, "enableAutoAim", "启用自动瞄准怪物", "开启自动左键或智能攻击时自动平滑瞄准附近怪物", true);
        addDouble(2, "autoAimRange", "索敌距离 (格)", "搜索怪物目标的最大距离", 4.5D, 1.0D, 6.0D, 1);
        addDouble(2, "autoAimFovDeg", "索敌视野角度 (°)", "仅锁定当前视角前方该角度范围内的目标", 90.0D, 10.0D, 360.0D, 0);
        addInt(2, "autoAimDurationTicks", "瞄准轨迹耗时 (Tick)", "平滑转向目标的基础耗时，越小越快", 8, 2, 30);
        addInt(2, "autoAimSearchDelayMs", "空靶搜寻延迟 (ms)", "击杀或失去目标且未瞄准怪物超过该时间后才搜寻新目标 (±25%)", 1200, 0, 10000);
        addDouble(2, "autoAimOffsetFactor", "碰撞箱随机落点幅度", "0=纯中心点；在身体中环区域随机偏移，不贴边缘也不锁死中心 (推荐 0.25~0.32)", 0.28D, 0.0D, 0.40D, 2);
        addBool(2, "autoAimHostileOnly", "仅瞄准敌对生物", "开启只瞄准敌对怪物 (IMob)；关闭也可瞄准动物", true);
        addBool(2, "autoAimIgnoreWalls", "穿墙索敌", "开启后即使怪物被方块遮挡也会尝试瞄准", false);

        // Tab 3: GUI与防拉回
        addBool(3, "pauseAutoAttackInGui", "打开 GUI 时暂停自动攻击", "打开背包、箱子、聊天框或菜单时暂停自动左键和智能攻击", true);
        addInt(3, "guiResumeMinDelayMs", "关闭 GUI 最小恢复延迟 (ms)", "关闭界面后至少等待多少毫秒再恢复攻击", 800, 0, 5000);
        addInt(3, "guiResumeMaxDelayMs", "关闭 GUI 最大恢复延迟 (ms)", "关闭界面后最多等待多少毫秒再恢复攻击", 1500, 0, 5000);
        addBool(3, "restoreServerView", "服务器调视角后自动回正", "检测到服务端强行旋转视角后，延迟 1~3 秒平滑转回原视角", true);
        addInt(3, "serverViewRestoreMinDelayMs", "回正最小反应延迟 (ms)", "检测到视角被调整后至少等待多少毫秒", 1000, 0, 5000);
        addInt(3, "serverViewRestoreMaxDelayMs", "回正最大反应延迟 (ms)", "检测到视角被调整后最多等待多少毫秒", 3000, 0, 5000);
        addDouble(3, "serverViewRestoreThresholdDeg", "触发回正角度阈值 (°)", "服务器改动角度大于该阈值时才触发回正", 1.5D, 0.0D, 45.0D, 1);
        addInt(3, "serverViewRestoreDurationTicks", "回正轨迹耗时 (Tick)", "平滑鼠标回正的基础耗时", 10, 1, 40);
        addDouble(3, "serverViewRestoreOffsetDeg", "回正细微误差 (°)", "回正时不回到完全相同的角度，留出细微偏差后交由自动瞄准微调", 1.5D, 0.0D, 10.0D, 1);
    }

    private void addBool(int tab, String key, String label, String tooltip, boolean def) {
        Property p = TbscClick.config.get(Configuration.CATEGORY_GENERAL, key, def);
        allEntries.add(Entry.boolEntry(tab, key, label, tooltip, def, p.getBoolean(def)));
    }

    private void addInt(int tab, String key, String label, String tooltip, int def, int min, int max) {
        Property p = TbscClick.config.get(Configuration.CATEGORY_GENERAL, key, def);
        allEntries.add(Entry.intEntry(tab, key, label, tooltip, def, min, max, p.getInt(def)));
    }

    private void addDouble(int tab, String key, String label, String tooltip, double def, double min, double max, int decimals) {
        Property p = TbscClick.config.get(Configuration.CATEGORY_GENERAL, key, def);
        allEntries.add(Entry.doubleEntry(tab, key, label, tooltip, def, min, max, decimals, p.getDouble(def)));
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        rebuildLayout();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    private void rebuildLayout() {
        buttonList.clear();
        visibleEntries.clear();

        int tabCount = TAB_NAMES.length;
        int tabWidth = 96;
        int tabGap = 6;
        int totalTabW = tabCount * tabWidth + (tabCount - 1) * tabGap;
        int tabStartX = (width - totalTabW) / 2;
        for (int i = 0; i < tabCount; i++) {
            GuiButton tabBtn = new GuiButton(TAB_BASE_ID + i, tabStartX + i * (tabWidth + tabGap), 30, tabWidth, 20, TAB_NAMES[i]);
            tabBtn.enabled = (i != activeTab);
            buttonList.add(tabBtn);
        }

        int panelW = Math.min(420, width - 32);
        int panelX = (width - panelW) / 2;
        int y = 60;
        int rowH = 21;

        for (Entry e : allEntries) {
            if (e.tab == activeTab) {
                e.x = panelX;
                e.y = y;
                e.width = panelW;
                e.controlW = 148;
                e.controlX = panelX + panelW - e.controlW;
                visibleEntries.add(e);
                y += rowH;
            }
        }

        int bottomY = height - 30;
        int btnW = 110;
        int gap = 10;
        int startX = (width - (btnW * 3 + gap * 2)) / 2;
        buttonList.add(new GuiButton(BTN_DONE, startX, bottomY, btnW, 20, "保存并返回"));
        buttonList.add(new GuiButton(BTN_RESET_TAB, startX + btnW + gap, bottomY, btnW, 20, "重置当前页"));
        buttonList.add(new GuiButton(BTN_CANCEL, startX + (btnW + gap) * 2, bottomY, btnW, 20, "取消"));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id >= TAB_BASE_ID && button.id < TAB_BASE_ID + TAB_NAMES.length) {
            activeTab = button.id - TAB_BASE_ID;
            draggingEntry = null;
            rebuildLayout();
            return;
        }
        if (button.id == BTN_DONE) {
            saveAndApply();
            mc.displayGuiScreen(parentScreen);
        } else if (button.id == BTN_RESET_TAB) {
            for (Entry e : visibleEntries) {
                e.resetDefault();
            }
        } else if (button.id == BTN_CANCEL) {
            mc.displayGuiScreen(parentScreen);
        }
    }

    private void saveAndApply() {
        for (Entry e : allEntries) {
            if (e.type == EntryType.BOOLEAN) {
                TbscClick.config.get(Configuration.CATEGORY_GENERAL, e.key, e.defBool).set(e.boolVal);
            } else if (e.type == EntryType.INT) {
                TbscClick.config.get(Configuration.CATEGORY_GENERAL, e.key, (int) e.defNum).set((int) Math.round(e.numVal));
            } else {
                TbscClick.config.get(Configuration.CATEGORY_GENERAL, e.key, e.defNum).set(e.numVal);
            }
        }
        if (TbscClick.config.hasChanged()) {
            TbscClick.config.save();
        }
        if (TbscClick.INSTANCE != null) {
            TbscClick.INSTANCE.processConfig();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0) {
            return;
        }
        for (Entry e : visibleEntries) {
            if (e.hitControl(mouseX, mouseY)) {
                if (e.type == EntryType.BOOLEAN) {
                    e.boolVal = !e.boolVal;
                } else {
                    draggingEntry = e;
                    e.updateFromMouse(mouseX);
                }
                break;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (clickedMouseButton == 0 && draggingEntry != null) {
            draggingEntry.updateFromMouse(mouseX);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        draggingEntry = null;
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parentScreen);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();

        // Header bar
        drawRect(0, 0, width, 56, 0xAA10131A);
        drawRect(0, 55, width, 56, 0xFF3A7BD5);
        drawCenteredString(fontRenderer, "TbscClick 配置中心", width / 2, 10, 0xFFFFFFFF);

        // Content card backdrop
        int panelW = Math.min(436, width - 20);
        int panelX = (width - panelW) / 2;
        int panelTop = 58;
        int panelBottom = height - 38;
        drawRect(panelX, panelTop, panelX + panelW, panelBottom, 0x88141820);
        drawRect(panelX, panelTop, panelX + panelW, panelTop + 1, 0x554A90E2);

        super.drawScreen(mouseX, mouseY, partialTicks);

        Entry hovered = null;
        for (Entry e : visibleEntries) {
            boolean rowHover = e.hitRow(mouseX, mouseY);
            if (rowHover) {
                hovered = e;
                drawRect(e.x - 4, e.y - 2, e.x + e.width + 4, e.y + 18, 0x33FFFFFF);
            }
            fontRenderer.drawStringWithShadow(e.label, e.x + 2, e.y + 4, 0xFFE6EBF2);

            int cx = e.controlX;
            int cy = e.y;
            int cw = e.controlW;
            int ch = 16;

            if (e.type == EntryType.BOOLEAN) {
                int bg = e.boolVal ? 0xCC1E8E3E : 0xCC9E2A2B;
                int border = e.boolVal ? 0xFF34A853 : 0xFFE05353;
                drawBox(cx, cy, cw, ch, bg, border);
                drawCenteredString(fontRenderer, e.boolVal ? "已开启" : "已关闭", cx + cw / 2, cy + 4, 0xFFFFFFFF);
            } else {
                drawBox(cx, cy, cw, ch, 0xCC1E2430, 0xFF475368);
                double norm = e.normalized();
                int fillW = (int) Math.round(norm * (cw - 4));
                if (fillW > 0) {
                    drawRect(cx + 2, cy + 2, cx + 2 + fillW, cy + ch - 2, 0xBB3A7BD5);
                }
                int knobX = cx + 2 + (int) Math.round(norm * (cw - 8));
                drawRect(knobX, cy + 1, knobX + 4, cy + ch - 1, 0xFFEAF2FF);
                drawCenteredString(fontRenderer, e.formattedValue(), cx + cw / 2, cy + 4, 0xFFFFFFFF);
            }
        }

        if (hovered != null && hovered.tooltip != null) {
            drawHoveringText(Arrays.asList(hovered.tooltip), mouseX, mouseY);
        }
    }

    private void drawBox(int x, int y, int w, int h, int bg, int border) {
        drawRect(x, y, x + w, y + h, bg);
        drawRect(x, y, x + w, y + 1, border);
        drawRect(x, y + h - 1, x + w, y + h, border);
        drawRect(x, y, x + 1, y + h, border);
        drawRect(x + w - 1, y, x + w, y + h, border);
    }

    private enum EntryType {
        BOOLEAN, INT, DOUBLE
    }

    private static final class Entry {
        final int tab;
        final String key;
        final String label;
        final String tooltip;
        final EntryType type;
        final boolean defBool;
        final double defNum;
        final double minNum;
        final double maxNum;
        final int decimals;

        boolean boolVal;
        double numVal;

        int x, y, width, controlX, controlW;

        private Entry(int tab, String key, String label, String tooltip, EntryType type,
                      boolean defBool, double defNum, double minNum, double maxNum, int decimals,
                      boolean boolVal, double numVal) {
            this.tab = tab;
            this.key = key;
            this.label = label;
            this.tooltip = tooltip;
            this.type = type;
            this.defBool = defBool;
            this.defNum = defNum;
            this.minNum = minNum;
            this.maxNum = maxNum;
            this.decimals = decimals;
            this.boolVal = boolVal;
            this.numVal = numVal;
        }

        static Entry boolEntry(int tab, String key, String label, String tooltip, boolean def, boolean val) {
            return new Entry(tab, key, label, tooltip, EntryType.BOOLEAN, def, 0, 0, 1, 0, val, 0);
        }

        static Entry intEntry(int tab, String key, String label, String tooltip, int def, int min, int max, int val) {
            return new Entry(tab, key, label, tooltip, EntryType.INT, false, def, min, max, 0, false, clamp(val, min, max));
        }

        static Entry doubleEntry(int tab, String key, String label, String tooltip, double def, double min, double max, int decimals, double val) {
            return new Entry(tab, key, label, tooltip, EntryType.DOUBLE, false, def, min, max, decimals, false, clamp(val, min, max));
        }

        boolean hitRow(int mx, int my) {
            return mx >= x && mx <= x + width && my >= y - 2 && my <= y + 18;
        }

        boolean hitControl(int mx, int my) {
            return mx >= controlX && mx <= controlX + controlW && my >= y && my <= y + 16;
        }

        double normalized() {
            if (maxNum <= minNum) {
                return 0.0D;
            }
            return clamp((numVal - minNum) / (maxNum - minNum), 0.0D, 1.0D);
        }

        void updateFromMouse(int mouseX) {
            double t = clamp((double) (mouseX - (controlX + 2)) / (double) Math.max(1, controlW - 4), 0.0D, 1.0D);
            double raw = minNum + t * (maxNum - minNum);
            if (type == EntryType.INT) {
                numVal = Math.round(raw);
            } else {
                double scale = Math.pow(10.0D, decimals);
                numVal = Math.round(raw * scale) / scale;
            }
            numVal = clamp(numVal, minNum, maxNum);
        }

        void resetDefault() {
            boolVal = defBool;
            numVal = defNum;
        }

        String formattedValue() {
            if (type == EntryType.INT) {
                return String.valueOf((int) Math.round(numVal));
            }
            return String.format(Locale.US, "%." + decimals + "f", numVal);
        }

        private static double clamp(double v, double lo, double hi) {
            return v < lo ? lo : (v > hi ? hi : v);
        }
    }
}
