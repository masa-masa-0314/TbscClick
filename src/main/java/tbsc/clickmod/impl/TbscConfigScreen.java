package tbsc.clickmod.impl;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Responsive, scrollable tabbed configuration screen with sliders, direct numeric
 * text inputs, colored toggles, and hover tooltips.
 */
public class TbscConfigScreen extends GuiScreen {

    private static final String[] TAB_NAMES = {
            "点击与频率",
            "视角微抖动",
            "自动瞄准",
            "GUI与防拉回"
    };

    private static final int ROW_H = 22;
    private static final int HEADER_H = 56;
    private static final int PANEL_TOP = 60;
    private static final int FOOTER_H = 38;

    private final GuiScreen parentScreen;
    private int activeTab = 0;

    private final List<Entry> allEntries = new ArrayList<Entry>();
    private final List<Entry> visibleEntries = new ArrayList<Entry>();
    private Entry draggingEntry = null;
    private boolean draggingScrollbar = false;

    private int scrollY = 0;
    private int maxScroll = 0;
    private int panelX;
    private int panelW;
    private int panelBottom;
    private int viewportH;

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
        addBool(0, "autoEatLowHunger", "低饥饿值自动吃副手食物", "饥饿值低于阈值时自动吃副手食物 (GUI打开或攻击时不进食)", true);
        addInt(0, "autoEatHungerThreshold", "自动进食饥饿值阈值", "饥饿值小于等于该值时触发进食 (默认 14 = 7格鸡腿)", 14, 1, 20);
        addInt(0, "eatResumeMinDelayMs", "进食后最小恢复延迟 (ms)", "进食或使用物品结束后至少等待多少毫秒再恢复攻击", 500, 0, 5000);
        addInt(0, "eatResumeMaxDelayMs", "进食后最大恢复延迟 (ms)", "进食或使用物品结束后最多等待多少毫秒再恢复攻击", 1000, 0, 5000);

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
        addDouble(2, "autoAimMinPitchDeg", "最小俯仰角 (抬头上限°)", "负值为抬头(-90=正上方)，限制到 -35° 可防止越瞄越高", -35.0D, -90.0D, 90.0D, 1);
        addDouble(2, "autoAimMaxPitchDeg", "最大俯仰角 (低头上限°)", "正值为低头(90=正下方)，限制垂直向下最大角度", 45.0D, -90.0D, 90.0D, 1);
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

    @Override
    public void updateScreen() {
        super.updateScreen();
        for (Entry e : visibleEntries) {
            if (e.textField != null) {
                e.textField.updateCursorCounter();
            }
        }
    }

    private void rebuildLayout() {
        buttonList.clear();
        visibleEntries.clear();

        int tabCount = TAB_NAMES.length;
        int tabGap = 4;
        int tabWidth = Math.min(96, Math.max(54, (width - 20 - tabGap * (tabCount - 1)) / tabCount));
        int totalTabW = tabCount * tabWidth + (tabCount - 1) * tabGap;
        int tabStartX = (width - totalTabW) / 2;
        for (int i = 0; i < tabCount; i++) {
            GuiButton tabBtn = new GuiButton(TAB_BASE_ID + i, tabStartX + i * (tabWidth + tabGap), 30, tabWidth, 20, TAB_NAMES[i]);
            tabBtn.enabled = (i != activeTab);
            buttonList.add(tabBtn);
        }

        panelW = Math.min(448, width - 16);
        panelX = (width - panelW) / 2;
        panelBottom = Math.max(PANEL_TOP + 40, height - FOOTER_H);
        viewportH = panelBottom - PANEL_TOP;

        int rowW = panelW - 18;
        int rowX = panelX + 6;
        int idx = 0;
        for (Entry e : allEntries) {
            if (e.tab == activeTab) {
                e.x = rowX;
                e.width = rowW;
                e.controlW = Math.min(160, Math.max(118, rowW / 2));
                e.controlX = rowX + rowW - e.controlW;
                if (e.type != EntryType.BOOLEAN) {
                    int boxW = 46;
                    int sliderW = e.controlW - boxW - 4;
                    e.sliderX = e.controlX;
                    e.sliderW = sliderW;
                    e.textField = new GuiTextField(1000 + idx, fontRenderer, e.controlX + sliderW + 4, 0, boxW, 14);
                    e.textField.setMaxStringLength(12);
                    e.textField.setText(e.formattedValue());
                } else {
                    e.textField = null;
                }
                visibleEntries.add(e);
                idx++;
            }
        }

        int totalContentH = visibleEntries.size() * ROW_H + 8;
        maxScroll = Math.max(0, totalContentH - viewportH);
        scrollY = Math.max(0, Math.min(scrollY, maxScroll));
        updateRowPositions();

        int bottomY = height - 29;
        int gap = 8;
        int btnW = Math.min(110, Math.max(66, (width - 24 - gap * 2) / 3));
        int startX = (width - (btnW * 3 + gap * 2)) / 2;
        buttonList.add(new GuiButton(BTN_DONE, startX, bottomY, btnW, 20, "保存并返回"));
        buttonList.add(new GuiButton(BTN_RESET_TAB, startX + btnW + gap, bottomY, btnW, 20, "重置当前页"));
        buttonList.add(new GuiButton(BTN_CANCEL, startX + (btnW + gap) * 2, bottomY, btnW, 20, "取消"));
    }

    private void updateRowPositions() {
        int y = PANEL_TOP + 6 - scrollY;
        for (Entry e : visibleEntries) {
            e.y = y;
            if (e.textField != null) {
                e.textField.y = y + 1;
            }
            y += ROW_H;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (button.id >= TAB_BASE_ID && button.id < TAB_BASE_ID + TAB_NAMES.length) {
            commitAllTextFields();
            activeTab = button.id - TAB_BASE_ID;
            scrollY = 0;
            draggingEntry = null;
            draggingScrollbar = false;
            rebuildLayout();
            return;
        }
        if (button.id == BTN_DONE) {
            commitAllTextFields();
            saveAndApply();
            mc.displayGuiScreen(parentScreen);
        } else if (button.id == BTN_RESET_TAB) {
            for (Entry e : visibleEntries) {
                e.resetDefault();
                if (e.textField != null) {
                    e.textField.setText(e.formattedValue());
                }
            }
        } else if (button.id == BTN_CANCEL) {
            mc.displayGuiScreen(parentScreen);
        }
    }

    private void commitAllTextFields() {
        for (Entry e : visibleEntries) {
            if (e.textField != null) {
                e.commitText();
                e.textField.setFocused(false);
            }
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
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && maxScroll > 0) {
            int dir = wheel > 0 ? -1 : 1;
            scrollY = Math.max(0, Math.min(maxScroll, scrollY + dir * ROW_H));
            updateRowPositions();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (mouseButton != 0) {
            return;
        }

        // Scrollbar click/drag
        if (maxScroll > 0 && mouseX >= panelX + panelW - 9 && mouseX <= panelX + panelW - 1
                && mouseY >= PANEL_TOP && mouseY <= panelBottom) {
            draggingScrollbar = true;
            updateScrollFromMouse(mouseY);
            return;
        }

        boolean inViewport = mouseY >= PANEL_TOP && mouseY <= panelBottom;
        for (Entry e : visibleEntries) {
            if (e.textField != null) {
                if (inViewport) {
                    boolean wasFocused = e.textField.isFocused();
                    e.textField.mouseClicked(mouseX, mouseY, mouseButton);
                    if (wasFocused && !e.textField.isFocused()) {
                        e.commitText();
                    }
                } else if (e.textField.isFocused()) {
                    e.commitText();
                    e.textField.setFocused(false);
                }
            }
        }

        if (!inViewport) {
            return;
        }

        for (Entry e : visibleEntries) {
            if (e.type == EntryType.BOOLEAN && e.hitControl(mouseX, mouseY)) {
                e.boolVal = !e.boolVal;
                break;
            } else if (e.type != EntryType.BOOLEAN && e.hitSlider(mouseX, mouseY)) {
                draggingEntry = e;
                e.updateFromMouse(mouseX);
                break;
            }
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (clickedMouseButton == 0) {
            if (draggingScrollbar) {
                updateScrollFromMouse(mouseY);
            } else if (draggingEntry != null) {
                draggingEntry.updateFromMouse(mouseX);
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        super.mouseReleased(mouseX, mouseY, state);
        draggingEntry = null;
        draggingScrollbar = false;
    }

    private void updateScrollFromMouse(int mouseY) {
        if (maxScroll <= 0 || viewportH <= 0) {
            return;
        }
        double t = Math.max(0.0D, Math.min(1.0D, (double) (mouseY - PANEL_TOP) / (double) viewportH));
        scrollY = (int) Math.round(t * maxScroll);
        updateRowPositions();
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        for (Entry e : visibleEntries) {
            if (e.textField != null && e.textField.isFocused()) {
                if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                    e.commitText();
                    e.textField.setFocused(false);
                    return;
                }
                if (keyCode == Keyboard.KEY_ESCAPE) {
                    e.textField.setText(e.formattedValue());
                    e.textField.setFocused(false);
                    return;
                }
                if (isAllowedNumericChar(typedChar, keyCode, e.type == EntryType.DOUBLE)) {
                    e.textField.textboxKeyTyped(typedChar, keyCode);
                    e.tryParseTextLive();
                }
                return;
            }
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parentScreen);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private static boolean isAllowedNumericChar(char c, int keyCode, boolean allowDot) {
        if (keyCode == Keyboard.KEY_BACK || keyCode == Keyboard.KEY_DELETE
                || keyCode == Keyboard.KEY_LEFT || keyCode == Keyboard.KEY_RIGHT
                || keyCode == Keyboard.KEY_HOME || keyCode == Keyboard.KEY_END) {
            return true;
        }
        if (c >= '0' && c <= '9') {
            return true;
        }
        return allowDot && (c == '.' || c == '-');
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();

        // Header bar
        drawRect(0, 0, width, HEADER_H, 0xAA10131A);
        drawRect(0, HEADER_H - 1, width, HEADER_H, 0xFF3A7BD5);
        drawCenteredString(fontRenderer, "TbscClick 配置中心", width / 2, 10, 0xFFFFFFFF);

        // Content card backdrop
        drawRect(panelX, PANEL_TOP - 2, panelX + panelW, panelBottom + 2, 0x88141820);
        drawRect(panelX, PANEL_TOP - 2, panelX + panelW, PANEL_TOP - 1, 0x554A90E2);

        super.drawScreen(mouseX, mouseY, partialTicks);

        // Scissor-clipped scrollable list
        ScaledResolution sr = new ScaledResolution(mc);
        int scale = sr.getScaleFactor();
        int scissorX = panelX * scale;
        int scissorY = mc.displayHeight - panelBottom * scale;
        int scissorW = panelW * scale;
        int scissorH = viewportH * scale;

        Entry hovered = null;
        boolean mouseInViewport = mouseY >= PANEL_TOP && mouseY <= panelBottom;

        if (scissorW > 0 && scissorH > 0) {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(scissorX, scissorY, scissorW, scissorH);

            for (Entry e : visibleEntries) {
                if (e.y + 18 < PANEL_TOP || e.y > panelBottom) {
                    continue;
                }
                boolean rowHover = mouseInViewport && e.hitRow(mouseX, mouseY);
                if (rowHover) {
                    hovered = e;
                    drawRect(e.x - 3, e.y - 2, e.x + e.width + 3, e.y + 18, 0x33FFFFFF);
                }

                String label = fontRenderer.trimStringToWidth(e.label, Math.max(40, e.controlX - e.x - 8));
                fontRenderer.drawStringWithShadow(label, e.x + 2, e.y + 4, 0xFFE6EBF2);

                if (e.type == EntryType.BOOLEAN) {
                    int bg = e.boolVal ? 0xCC1E8E3E : 0xCC9E2A2B;
                    int border = e.boolVal ? 0xFF34A853 : 0xFFE05353;
                    drawBox(e.controlX, e.y, e.controlW, 16, bg, border);
                    drawCenteredString(fontRenderer, e.boolVal ? "已开启" : "已关闭",
                            e.controlX + e.controlW / 2, e.y + 4, 0xFFFFFFFF);
                } else {
                    drawBox(e.sliderX, e.y + 1, e.sliderW, 14, 0xCC1E2430, 0xFF475368);
                    double norm = e.normalized();
                    int fillW = (int) Math.round(norm * (e.sliderW - 4));
                    if (fillW > 0) {
                        drawRect(e.sliderX + 2, e.y + 3, e.sliderX + 2 + fillW, e.y + 13, 0xBB3A7BD5);
                    }
                    int knobX = e.sliderX + 2 + (int) Math.round(norm * (e.sliderW - 8));
                    drawRect(knobX, e.y + 2, knobX + 4, e.y + 14, 0xFFEAF2FF);

                    if (e.textField != null) {
                        e.textField.drawTextBox();
                    }
                }
            }

            GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }

        // Scrollbar
        if (maxScroll > 0) {
            int barX = panelX + panelW - 7;
            drawRect(barX, PANEL_TOP + 2, barX + 4, panelBottom - 2, 0x44000000);
            int totalH = visibleEntries.size() * ROW_H + 8;
            int thumbH = Math.max(18, (int) ((double) viewportH * viewportH / Math.max(1, totalH)));
            int trackH = Math.max(1, viewportH - 4 - thumbH);
            int thumbY = PANEL_TOP + 2 + (int) ((double) scrollY / maxScroll * trackH);
            drawRect(barX, thumbY, barX + 4, thumbY + thumbH, 0xCC5A9BFF);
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

        int x, y, width, controlX, controlW, sliderX, sliderW;
        GuiTextField textField;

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

        boolean hitSlider(int mx, int my) {
            return mx >= sliderX && mx <= sliderX + sliderW && my >= y && my <= y + 16;
        }

        double normalized() {
            if (maxNum <= minNum) {
                return 0.0D;
            }
            return clamp((numVal - minNum) / (maxNum - minNum), 0.0D, 1.0D);
        }

        void updateFromMouse(int mouseX) {
            double t = clamp((double) (mouseX - (sliderX + 2)) / (double) Math.max(1, sliderW - 4), 0.0D, 1.0D);
            double raw = minNum + t * (maxNum - minNum);
            if (type == EntryType.INT) {
                numVal = Math.round(raw);
            } else {
                double scale = Math.pow(10.0D, decimals);
                numVal = Math.round(raw * scale) / scale;
            }
            numVal = clamp(numVal, minNum, maxNum);
            if (textField != null) {
                textField.setText(formattedValue());
            }
        }

        void tryParseTextLive() {
            if (textField == null) {
                return;
            }
            String s = textField.getText().trim();
            if (s.isEmpty() || ".".equals(s) || s.endsWith(".")) {
                return;
            }
            try {
                double v = Double.parseDouble(s);
                if (type == EntryType.INT) {
                    v = Math.round(v);
                }
                numVal = clamp(v, minNum, maxNum);
            } catch (NumberFormatException ignored) {
            }
        }

        void commitText() {
            if (textField == null) {
                return;
            }
            String s = textField.getText().trim();
            try {
                if (!s.isEmpty()) {
                    double v = Double.parseDouble(s);
                    if (type == EntryType.INT) {
                        v = Math.round(v);
                    } else {
                        double scale = Math.pow(10.0D, decimals);
                        v = Math.round(v * scale) / scale;
                    }
                    numVal = clamp(v, minNum, maxNum);
                }
            } catch (NumberFormatException ignored) {
            }
            textField.setText(formattedValue());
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
