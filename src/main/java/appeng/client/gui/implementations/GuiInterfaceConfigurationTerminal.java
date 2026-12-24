/*
 * This file is part of Applied Energistics 2.
 * Copyright (c) 2013 - 2014, AlgorithmX2, All rights reserved.
 *
 * Applied Energistics 2 is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Applied Energistics 2 is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Applied Energistics 2.  If not, see <http://www.gnu.org/licenses/lgpl>.
 */

package appeng.client.gui.implementations;

import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.integrations.hei.IngredientConverters;
import appeng.api.config.ActionItems;
import appeng.api.config.Settings;
import appeng.api.config.TerminalStyle;
import appeng.core.AELog;
import appeng.core.AEClientConfig;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.AEBaseGui;
import appeng.client.gui.KeySearchTarget;
import appeng.client.gui.widgets.GuiImgButton;
import appeng.client.gui.widgets.GuiScrollbar;
import appeng.client.gui.widgets.GuiSettingsDrawer;
import appeng.client.gui.widgets.GuiWirelessToggleButton;
import appeng.client.gui.widgets.MEGuiTextField;
import appeng.client.gui.widgets.GuiPatternMultiplierPanel;
import appeng.client.me.ClientDCInternalInv;
import appeng.client.me.SlotDisconnected;
import javax.annotation.Nullable;
import appeng.container.implementations.ContainerInterfaceConfigurationTerminal;
import appeng.container.interfaces.IJEIGhostIngredients;
import appeng.core.localization.ButtonToolTips;
import appeng.client.me.search.RepoSearch;
import appeng.api.stacks.AEKey;
import appeng.core.localization.GuiText;
import appeng.core.localization.PlayerMessages;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.PacketInventoryAction;
import appeng.helpers.DualityInterface;
import appeng.helpers.InventoryAction;
import appeng.parts.reporting.PartInterfaceConfigurationTerminal;
import appeng.util.BlockPosUtils;
import appeng.util.Platform;
import appeng.helpers.patternmultiplier.PatternMultiplierPanel;
import com.google.common.collect.HashMultimap;
import mezz.jei.api.gui.IGhostIngredientHandler;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.DimensionManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.awt.*;
import java.io.IOException;
import java.util.List;
import java.util.*;

import static appeng.client.render.BlockPosHighlighter.hilightBlock;
import static appeng.client.render.BlockPosHighlighter.turnPlayerTowards;
import static appeng.helpers.ItemStackHelper.stackFromNBT;

public class GuiInterfaceConfigurationTerminal extends AEBaseGui implements IJEIGhostIngredients {

    @Nullable
    private GuiPatternMultiplierPanel multiplierPanel;

    private static final int MIN_ROWS = 6;
    private static final int ROW_HEIGHT = 18;
    private static final int FIXED_HEIGHT = 127;

    // TODO: copied from GuiMEMonitorable. It looks not changed, maybe unneeded?
    private final int offsetX = 21;

    /** The items field sits over the well drawn into the texture; the names field beside it in the clear. */
    private static final int SEARCH_TOP = 17;
    private static final int SEARCH_HEIGHT = 12;
    private static final int ITEMS_LEFT = 32;
    private static final int ITEMS_WIDTH = 65;
    private static final int NAMES_LEFT = 111;
    private static final int NAMES_WIDTH = 75;

    /** The magnifier drawn beside a search box, and where the texture keeps the one it came with. */
    private static final int ICON_SIZE = 10;
    private static final int ICON_TOP = 18;
    private static final int ICON_SOURCE_LEFT = 21;

    private final HashMap<Long, ClientDCInternalInv> byId = new HashMap<>();
    private final HashMultimap<String, ClientDCInternalInv> byName = HashMultimap.create();
    private final HashMap<ClientDCInternalInv, BlockPos> blockPosHashMap = new HashMap<>();
    private final GuiSettingsDrawer settings = new GuiSettingsDrawer();
    private final HashMap<GuiButton, ClientDCInternalInv> guiButtonHashMap = new HashMap<>();
    private final Map<ClientDCInternalInv, Integer> numUpgradesMap = new HashMap<>();
    private final ArrayList<String> names = new ArrayList<>();
    private final ArrayList<Object> lines = new ArrayList<>();
    /** The config slots the item search marks, by interface and slot: a slot's stack is replaced on every edit. */
    private final Map<ClientDCInternalInv, Set<Integer>> matchedSlots = new HashMap<>();
    private final Set<ClientDCInternalInv> matchedInterfaces = new HashSet<>();


    private boolean refreshList = false;
    private int rows = MIN_ROWS;
    private MEGuiTextField searchFieldInputs;
    private MEGuiTextField searchFieldNames;

    /** The items box reads the terminals' grammar; the names box beside it is a plain substring. */
    private final RepoSearch itemSearch = new RepoSearch();
    private GuiImgButton terminalStyleBox;
    private GuiImgButton searchKeepBtn;
    private final PartInterfaceConfigurationTerminal partInterfaceTerminal;
    private final HashMap<ClientDCInternalInv, Integer> dimHashMap = new HashMap<>();
    /** The highlight buttons and slots of the rows shown, rebuilt only when what is shown moves. */
    private final List<GuiButton> rowButtons = new ArrayList<>();
    private final List<SlotDisconnected> rowSlots = new ArrayList<>();
    private boolean rowsDirty = true;
    private int rowsScroll;
    private int rowsLeft;
    private int rowsTop;

    public GuiInterfaceConfigurationTerminal(final InventoryPlayer inventoryPlayer, final PartInterfaceConfigurationTerminal te) {
        this(new ContainerInterfaceConfigurationTerminal(inventoryPlayer, te), te);
    }

    /**
     * The panel is where this screen remembers its search between openings, and a wireless terminal has no
     * panel - so it is allowed to be absent, and a subclass says where to keep the text instead.
     */
    protected GuiInterfaceConfigurationTerminal(final ContainerInterfaceConfigurationTerminal container,
            final PartInterfaceConfigurationTerminal te) {
        super(container);

        this.partInterfaceTerminal = te;
        final GuiScrollbar scrollbar = new GuiScrollbar();
        this.setScrollBar(scrollbar);
        this.xSize = 208;
        this.ySize = 235;
    }

    @Override
    public void initGui() {
        this.rowsDirty = true;
        final TerminalStyle style = (TerminalStyle) AEClientConfig.instance().getConfigManager().getSetting(Settings.TERMINAL_STYLE);
        this.rows = Math.max(MIN_ROWS, style.getRows((this.height - FIXED_HEIGHT) / ROW_HEIGHT));
        this.ySize = FIXED_HEIGHT + this.rows * ROW_HEIGHT;
        super.initGui();
        this.multiplierPanel = GuiPatternMultiplierPanel.of(this.inventorySlots);

        this.getScrollBar().setLeft(189);
        this.getScrollBar().setHeight(this.rows * ROW_HEIGHT - 2);
        this.getScrollBar().setTop(31);

        this.settings.attach(this.buttonList, this.guiLeft - 18, this.guiTop + 8);
        this.settings.take(this.terminalStyleBox = new GuiImgButton(0, 0, Settings.TERMINAL_STYLE, style));
        this.settings.take(this.searchKeepBtn = new GuiImgButton(0, 0, Settings.SEARCH_KEEP,
                AEClientConfig.instance().getConfigManager().getSetting(Settings.SEARCH_KEEP)));
        GuiWirelessToggleButton.forScreen(this.inventorySlots).forEach(this.settings::take);

        for (final Object obj : this.inventorySlots.inventorySlots) {
            if (obj instanceof appeng.container.slot.AppEngSlot slot
                    && !(slot instanceof PatternMultiplierPanel.PanelSlot)) {
                slot.yPos = slot.getY() + this.ySize - 235;
            }
        }

        final boolean keep = AEClientConfig.instance().keepsSearch();
        final MEGuiTextField previousInputs = this.searchFieldInputs;
        final MEGuiTextField previousNames = this.searchFieldNames;
        this.searchFieldInputs = this.createSearchField(ITEMS_LEFT, ITEMS_WIDTH,
                keep ? this.loadSearchItems() : "");
        this.searchFieldNames = this.createSearchField(NAMES_LEFT, NAMES_WIDTH,
                keep ? this.loadSearchNames() : "");

        if (previousInputs != null) {
            carryOver(previousInputs, this.searchFieldInputs);
            carryOver(previousNames, this.searchFieldNames);
        } else {
            this.searchFieldInputs.setFocused(AEClientConfig.instance().focusesSearchOnOpen());
        }
    }

    private MEGuiTextField createSearchField(final int left, final int width, final String text) {
        final MEGuiTextField field = new MEGuiTextField(this.fontRenderer, this.guiLeft + left,
                this.guiTop + SEARCH_TOP, width, SEARCH_HEIGHT);
        field.setEnableBackgroundDrawing(false);
        field.setMaxStringLength(100);
        field.setTextColor(MEGuiTextField.TEXT_COLOR);
        field.setVisible(true);
        field.setFocused(false);
        field.setText(text);
        return field;
    }

    /**
     * The items box only. The one beside it asks about an interface's name, which is not a key.
     */
    @Override
    public List<KeySearchTarget> getKeySearchTargets() {
        if (this.searchFieldInputs == null) {
            return Collections.emptyList();
        }

        return Collections.singletonList(new KeySearchTarget(this.searchFieldInputs.getArea(), what -> {
            this.searchFieldInputs.setText(RepoSearch.termFor(what));
            this.refreshList();
        }));
    }

    @Override
    public List<Rectangle> getJEIExclusionArea() {
        if (this.terminalStyleBox == null) {
            return Collections.emptyList();
        }

        final List<Rectangle> area = new ArrayList<>(2);
        addButtonArea(area, this.terminalStyleBox);
        addButtonArea(area, this.searchKeepBtn);
        this.settings.addExclusionAreas(area);
        if (this.multiplierPanel != null) {
            this.multiplierPanel.addExclusionArea(area);
        }
        return area;
    }

    protected String loadSearchItems() {
        return this.partInterfaceTerminal.searchItems;
    }

    protected String loadSearchNames() {
        return this.partInterfaceTerminal.searchNames;
    }

    protected void saveSearchText(final String items, final String names) {
        this.partInterfaceTerminal.saveSearchStrings(items, names);
    }

    /**
     * Anything a subclass draws beside this window. The button list is emptied and refilled while the screen
     * is drawn, so whatever is added here has to be added again on every frame.
     */
    protected void addExtraButtons() {
    }

    @Override
    public void onGuiClosed() {
        final boolean keep = AEClientConfig.instance().keepsSearch();
        this.saveSearchText(keep ? this.searchFieldInputs.getText() : "",
                keep ? this.searchFieldNames.getText() : "");
        super.onGuiClosed();
    }

    @Override
    public void drawFG(final int offsetX, final int offsetY, final int mouseX, final int mouseY) {
        this.fontRenderer.drawString(this.getGuiDisplayName(GuiText.InterfaceConfigurationTerminal.getLocal()), 8, 6, 4210752);
        this.fontRenderer.drawString(GuiText.inventory.getLocal(), this.offsetX + 2, this.ySize - 96 + 3, 4210752);

        final int currentScroll = this.getScrollBar().getCurrentScroll();

        int offset = 30;
        int linesDraw = 0;
        for (int x = 0; x < this.rows && linesDraw < this.rows && currentScroll + x < this.lines.size(); x++) {
            final Object lineObj = this.lines.get(currentScroll + x);
            if (lineObj instanceof ClientDCInternalInv) {
                final ClientDCInternalInv inv = (ClientDCInternalInv) lineObj;

                int extraLines = numUpgradesMap.get(inv);

                for (int row = 0; row < 1 + extraLines && linesDraw < this.rows; ++row) {
                    for (int z = 0; z < 9; z++) {
                        if (this.matchedSlots.getOrDefault(inv, Collections.emptySet()).contains(z + (row * 9))) {
                            drawRect(z * 18 + 22, offset, z * 18 + 22 + 16, offset + 16, 0x8A00FF00);
                        } else if (!matchedInterfaces.contains(inv)) {
                            drawRect(z * 18 + 22, offset, z * 18 + 22 + 16, offset + 16, 0x6A000000);
                        }
                    }
                    linesDraw++;
                    offset += 18;
                }
            } else if (lineObj instanceof String) {
                String name = (String) lineObj;
                final int rows = this.byName.get(name).size();
                final ItemStack icon = this.byName.get(name).stream()
                        .map(ClientDCInternalInv::getIcon)
                        .filter(stack -> !stack.isEmpty())
                        .findFirst()
                        .orElse(ItemStack.EMPTY);
                if (rows > 1) {
                    name = name + " (" + rows + ')';
                }

                final int nameOffset = icon.isEmpty() ? 0 : 18;

                while (name.length() > 2 && this.fontRenderer.getStringWidth(name) > 155 - nameOffset) {
                    name = name.substring(0, name.length() - 1);
                }

                if (!icon.isEmpty()) {
                    // Centred on the name beside it: the text sits five pixels into the row and is
                    // eight tall, so a sixteen-tall icon starts one pixel in.
                    this.drawItem(this.offsetX + 2, offset + 1, icon);
                }
                this.fontRenderer.drawString(name, this.offsetX + 2 + nameOffset, 5 + offset, 4210752);
                linesDraw++;
                offset += 18;
            }
        }

        final int tooltipX = Mouse.getEventX() * this.width / this.mc.displayWidth - offsetX;
        if (this.searchFieldInputs.isMouseIn(mouseX, mouseY)) {
            drawTooltip(tooltipX, mouseY - this.guiTop,
                    RepoSearch.syntaxTooltip(ButtonToolTips.SearchFieldConfigured.getLocal()));
        } else if (this.searchFieldNames.isMouseIn(mouseX, mouseY)) {
            drawTooltip(tooltipX, mouseY - this.guiTop, ButtonToolTips.SearchFieldNames.getLocal());
        }
    }

    @Override
    protected void mouseClicked(final int xCoord, final int yCoord, final int btn) throws IOException {
        this.searchFieldInputs.mouseClicked(xCoord, yCoord, btn);
        this.searchFieldNames.mouseClicked(xCoord, yCoord, btn);

        if (btn == 1) {
            if (this.searchFieldInputs.isMouseIn(xCoord, yCoord)) {
                this.searchFieldInputs.setText("");
                this.refreshList();
            } else if (this.searchFieldNames.isMouseIn(xCoord, yCoord)) {
                this.searchFieldNames.setText("");
                this.refreshList();
            }
        }

        super.mouseClicked(xCoord, yCoord, btn);
    }

    @Override
    protected void actionPerformed(final GuiButton btn) throws IOException {
        if (this.multiplierPanel != null && this.multiplierPanel.actionPerformed(btn)) {
            return;
        }
        if (this.settings.actionPerformed(btn)) {
            return;
        }

        if (btn instanceof GuiWirelessToggleButton toggle) {
            toggle.press();
            return;
        }

        if (this.toggleSearchKeep(btn, this.searchKeepBtn)) {
            return;
        }

        if (btn == this.terminalStyleBox) {
            final TerminalStyle current = (TerminalStyle) AEClientConfig.instance().getConfigManager().getSetting(Settings.TERMINAL_STYLE);
            final TerminalStyle next = (TerminalStyle) Platform.rotateEnum(current, Mouse.isButtonDown(1),
                    Settings.TERMINAL_STYLE.getPossibleValues());
            AEClientConfig.instance().getConfigManager().putSetting(Settings.TERMINAL_STYLE, next);
            this.refreshLayout();
        } else if (guiButtonHashMap.containsKey(btn)) {
            BlockPos blockPos = blockPosHashMap.get(guiButtonHashMap.get(this.selectedButton));
            BlockPos blockPos2 = mc.player.getPosition();
            int playerDim = mc.world.provider.getDimension();
            int interfaceDim = dimHashMap.get(guiButtonHashMap.get(this.selectedButton));
            if (playerDim != interfaceDim) {
                try {
                    mc.player.sendStatusMessage(PlayerMessages.InterfaceInOtherDimParam.get(interfaceDim, DimensionManager.getWorld(interfaceDim).provider.getDimensionType().getName()), false);
                } catch (Exception e) {
                    mc.player.sendStatusMessage(PlayerMessages.InterfaceInOtherDim.get(), false);
                }
            } else {
                hilightBlock(blockPos, System.currentTimeMillis() + 500 * BlockPosUtils.getDistance(blockPos, blockPos2), playerDim);
                turnPlayerTowards(blockPos);
                mc.player.sendStatusMessage(PlayerMessages.InterfaceHighlighted.get(blockPos.getX(), blockPos.getY(), blockPos.getZ()), false);
            }
            mc.player.closeScreen();
        }
    }

    @Override
    protected void mouseWheelEvent(final int x, final int y, final int wheel) {
        final Slot slot = this.getSlot(x, y);
        if (slot instanceof SlotDisconnected) {
            final ItemStack stack = slot.getStack();
            if (stack != ItemStack.EMPTY) {
                final PacketInventoryAction p;
                if (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)) {
                    InventoryAction direction = wheel > 0 ? InventoryAction.DOUBLE : InventoryAction.HALVE;
                    p = new PacketInventoryAction(direction, slot.getSlotIndex(), ((SlotDisconnected) slot).getSlot().getId());
                } else {
                    InventoryAction direction = wheel > 0 ? InventoryAction.PLACE_SINGLE : InventoryAction.PICKUP_SINGLE;
                    p = new PacketInventoryAction(direction, slot.getSlotIndex(), ((SlotDisconnected) slot).getSlot().getId());
                }
                NetworkHandler.instance().sendToServer(p);
            }
        } else {
            super.mouseWheelEvent(x, y, wheel);
        }
    }

    /**
     * The buttons and the slots the rows carry, settled before any layer is painted. They used to be
     * rebuilt while the foreground was drawn, which is after the buttons have already been painted - so
     * every list the search changed was a frame behind the rows underneath it, and the buttons jumped on
     * each keystroke. The Interface Terminal beside this one has always done it here.
     */
    @Override
    public void drawScreen(final int mouseX, final int mouseY, final float partialTicks) {
        this.buttonList.clear();
        this.inventorySlots.inventorySlots.removeIf(slot -> slot instanceof SlotDisconnected);

        this.terminalStyleBox.set(AEClientConfig.instance().getConfigManager().getSetting(Settings.TERMINAL_STYLE));
        this.settings.addTo(this.buttonList);
        this.addExtraButtons();
        if (this.multiplierPanel != null) {
            this.multiplierPanel.addTo(this.buttonList, this.guiLeft, this.guiTop);
        }

        final int currentScroll = this.getScrollBar().getCurrentScroll();
        if (this.rowsDirty || currentScroll != this.rowsScroll || this.guiLeft != this.rowsLeft || this.guiTop != this.rowsTop) {
            this.buildRows(currentScroll);
        }
        this.buttonList.addAll(this.rowButtons);
        this.inventorySlots.inventorySlots.addAll(this.rowSlots);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void buildRows(final int currentScroll) {
        this.rowsDirty = false;
        this.rowsScroll = currentScroll;
        this.rowsLeft = this.guiLeft;
        this.rowsTop = this.guiTop;
        this.rowButtons.clear();
        this.rowSlots.clear();
        this.guiButtonHashMap.clear();

        int offset = 30;
        int linesDraw = 0;
        for (int x = 0; x < this.rows && linesDraw < this.rows && currentScroll + x < this.lines.size(); x++) {
            final Object lineObj = this.lines.get(currentScroll + x);
            if (lineObj instanceof ClientDCInternalInv inv) {
                final GuiButton highlight = new GuiImgButton(this.guiLeft + 4, this.guiTop + offset,
                        Settings.ACTIONS, ActionItems.HIGHLIGHT_INTERFACE);
                this.guiButtonHashMap.put(highlight, inv);
                this.rowButtons.add(highlight);

                final int extraLines = numUpgradesMap.get(inv);
                for (int row = 0; row < 1 + extraLines && linesDraw < this.rows; ++row) {
                    for (int z = 0; z < 9; z++) {
                        this.rowSlots.add(new SlotDisconnected(inv, z + (row * 9), z * 18 + 22, offset));
                    }
                    linesDraw++;
                    offset += 18;
                }
            } else {
                linesDraw++;
                offset += 18;
            }
        }
    }

    @Override
    public void drawBG(final int offsetX, final int offsetY, final int mouseX, final int mouseY) {
        if (this.multiplierPanel != null) {
            this.multiplierPanel.setHidden(this.isSidePanelOpen());
            this.multiplierPanel.draw(this, offsetX, offsetY);
        }
        this.bindTexture("guis/interfaceconfigurationterminal.png");
        // The list's top border belongs to the header, not to the rows: a row strip taken from the
        // border itself repeats it every eighteen pixels and boxes in each empty row.
        this.drawTexturedModalRect(offsetX, offsetY, 0, 0, this.xSize, 31);
        for (int row = 0; row < this.rows; row++) {
            this.drawTexturedModalRect(offsetX, offsetY + 31 + row * ROW_HEIGHT, 0, 31,
                    188, ROW_HEIGHT);
            this.drawTexturedModalRect(offsetX + 188, offsetY + 31 + row * ROW_HEIGHT, 188, 31,
                    this.xSize - 188, ROW_HEIGHT);
        }
        this.drawTexturedModalRect(offsetX, offsetY + 29 + this.rows * ROW_HEIGHT, 0, 137,
                this.xSize, 98);

        // The names box is new, so it borrows the magnifier the texture already draws beside the other.
        this.drawTexturedModalRect(offsetX + NAMES_LEFT - ICON_SIZE - 1, offsetY + ICON_TOP,
                ICON_SOURCE_LEFT, ICON_TOP, ICON_SIZE, ICON_SIZE);

        int offset = 29;
        final int ex = this.getScrollBar().getCurrentScroll();
        int linesDraw = 0;
        for (int x = 0; x < this.rows && linesDraw < this.rows && ex + x < this.lines.size(); x++) {
            final Object lineObj = this.lines.get(ex + x);
            if (lineObj instanceof ClientDCInternalInv) {
                GlStateManager.color(1, 1, 1, 1);
                final int width = 9 * 18;

                int extraLines = numUpgradesMap.get(lineObj);

                for (int row = 0; row < 1 + extraLines && linesDraw < this.rows; ++row) {
                    this.drawTexturedModalRect(offsetX + 20, offsetY + offset, 20, 170, width, 18);
                    offset += 18;
                    linesDraw++;
                }
            } else {
                offset += 18;
                linesDraw++;
            }
        }

        if (this.searchFieldInputs != null) {
            // The items field wears the well drawn into the texture; the names field is new, so its own
            // is cut from the same shape the rest of the mod's wells are.
            drawWell(offsetX + NAMES_LEFT, offsetY + SEARCH_TOP, NAMES_WIDTH, SEARCH_HEIGHT);

            final boolean matched = !this.lines.isEmpty()
                    || (this.searchFieldInputs.getText().isEmpty()
                            && this.searchFieldNames.getText().isEmpty());
            this.searchFieldInputs.setMatched(matched);
            this.searchFieldNames.setMatched(matched);
            this.searchFieldInputs.drawTextBox();
            this.searchFieldNames.drawTextBox();
        }
    }

    @Override
    public boolean isTextFieldFocused() {
        return this.searchFieldInputs != null
                && (this.searchFieldInputs.isFocused() || this.searchFieldNames.isFocused());
    }

    @Override
    public boolean isTypingInSearch() {
        return this.searchFieldInputs != null
                && (this.searchFieldInputs.isTypedIn() || this.searchFieldNames.isTypedIn());
    }

    @Override
    protected void keyTyped(final char character, final int key) throws IOException {
        if (!this.checkHotbarKeys(key)) {
            if (character == ' '
                    && ((this.searchFieldInputs.getText().isEmpty() && this.searchFieldInputs.isFocused())
                            || (this.searchFieldNames.getText().isEmpty() && this.searchFieldNames.isFocused()))) {
                return;
            }

            if (key == Keyboard.KEY_TAB && this.isTextFieldFocused()) {
                final boolean onItems = this.searchFieldInputs.isFocused();
                this.searchFieldInputs.setFocused(!onItems);
                this.searchFieldNames.setFocused(onItems);
                return;
            }

            if (this.searchFieldInputs.textboxKeyTyped(character, key)
                    || this.searchFieldNames.textboxKeyTyped(character, key)) {
                this.refreshList();
            } else {
                super.keyTyped(character, key);
            }
        }
    }

    public void postUpdate(final NBTTagCompound in) {
        // An interface may have gained or lost rows of upgrades.
        this.rowsDirty = true;
        if (in.getBoolean("clear")) {
            this.byId.clear();
            this.refreshList = true;
        }

        for (final Object oKey : in.getKeySet()) {
            final String key = (String) oKey;
            if (key.startsWith("=")) {
                try {
                    final long id = Long.parseLong(key.substring(1), Character.MAX_RADIX);
                    final NBTTagCompound invData = in.getCompoundTag(key);
                    final ClientDCInternalInv current = this.getById(id, invData.getLong("sortBy"), invData.getString("un"));
                    current.setIcon(invData.hasKey("icon")
                            ? new ItemStack(invData.getCompoundTag("icon"))
                            : ItemStack.EMPTY);
                    blockPosHashMap.put(current, NBTUtil.getPosFromTag(invData.getCompoundTag("pos")));
                    dimHashMap.put(current, invData.getInteger("dim"));
                    numUpgradesMap.put(current, invData.getInteger("numUpgrades"));

                    for (int x = 0; x < current.getInventory().getSlots(); x++) {
                        final String which = Integer.toString(x);
                        if (invData.hasKey(which)) {
                            current.getInventory().setStackInSlot(x, stackFromNBT(invData.getCompoundTag(which)));
                            // What the search found was worked out from the old contents.
                            this.refreshList |= !this.searchFieldInputs.getText().isEmpty();
                        }
                    }
                } catch (final NumberFormatException ignored) {
                }
            }
        }

        if (this.refreshList) {
            this.refreshList = false;
            this.refreshList();
        }
    }

    /**
     * Rebuilds the list of interfaces.
     * <p>
     * Respects a search term if present (ignores case) and adding only matching patterns.
     */
    private void refreshList() {
        this.byName.clear();
        this.buttonList.clear();
        this.matchedSlots.clear();
        this.rowsDirty = true;
        this.matchedInterfaces.clear();

        final String itemQuery = this.searchFieldInputs.getText();
        final String nameQuery = this.searchFieldNames.getText().toLowerCase();

        this.itemSearch.setSearchString(itemQuery);
        this.itemSearch.refresh();

        for (final ClientDCInternalInv entry : this.byId.values()) {
            if (!nameQuery.isEmpty() && !entry.getName().toLowerCase().contains(nameQuery)) {
                continue;
            }

            boolean found = itemQuery.isEmpty();

            if (found) {
                // Nothing was asked of the slots, so none of them are dimmed as a miss.
                this.matchedInterfaces.add(entry);
            } else {
                found = this.matchConfigured(entry);
            }

            if (found) {
                this.byName.put(entry.getName(), entry);
            }
        }

        this.names.clear();
        this.names.addAll(this.byName.keySet());

        Collections.sort(this.names);

        this.lines.clear();
        this.lines.ensureCapacity(this.getMaxRows());

        for (final String n : this.names) {
            this.lines.add(n);

            final ArrayList<ClientDCInternalInv> clientInventories = new ArrayList<>();
            clientInventories.addAll(this.byName.get(n));

            Collections.sort(clientInventories);
            this.lines.addAll(clientInventories);
        }

        this.getScrollBar().setRange(0, this.lines.size() - 1, 1);
    }

    /**
     * Whether an interface's configured items answer the query, and which of them to mark. The query is
     * asked of the whole set at once: {@code -iron} means none of them is iron, which no single slot
     * can answer. What gets marked is what the query asked to find - a query that only says what to
     * leave out marks nothing, since everything left would qualify.
     */
    private boolean matchConfigured(final ClientDCInternalInv entry) {
        final List<Integer> configured = new ArrayList<>();
        final List<AEKey> keys = new ArrayList<>();
        final int last = 8 + this.numUpgradesMap.get(entry) * 9;

        int slot = 0;
        for (final ItemStack itemStack : entry.getInventory()) {
            if (slot > last) {
                break;
            }
            final GenericStack resolved = GenericStack.resolveItemStack(itemStack);
            if (resolved != null) {
                configured.add(slot);
                keys.add(resolved.what());
            }
            slot++;
        }

        if (!this.itemSearch.matchesAny(keys)) {
            return false;
        }

        if (this.itemSearch.hasPositiveTerms()) {
            for (int i = 0; i < keys.size(); i++) {
                if (this.itemSearch.matches(keys.get(i))) {
                    this.matchedSlots.computeIfAbsent(entry, e -> new HashSet<>()).add(configured.get(i));
                }
            }
        }

        return true;
    }

    /**
     * The max amount of unique names and each inv row. Not affected by the filtering.
     *
     * @return max amount of unique names and each inv row
     */
    private int getMaxRows() {
        return this.names.size() + this.byId.size();
    }

    /**
     * What HEI handed over, as a key: an ordinary item, what a dragged container holds, or a key of another
     * type - a fluid, or an addon's - dragged straight from the ingredient list.
     */
    @Nullable
    private static GenericStack asGenericStack(final Object ingredient) {
        if (!(ingredient instanceof ItemStack itemStack)) {
            // Dragged from the ingredient list: there is no container to fall back to, so the button does
            // not come into it.
            return IngredientConverters.toStack(ingredient);
        }
        if (!itemStack.isEmpty()) {
            if (!dropsContainerItself()) {
                final GenericStack contained = ContainerItemStrategies.getContainedStack(itemStack);
                if (contained != null && contained.amount() > 0) {
                    return contained;
                }
            }
            return GenericStack.resolveItemStack(itemStack);
        }
        return null;
    }

    private ClientDCInternalInv getById(final long id, final long sortBy, final String string) {
        ClientDCInternalInv o = this.byId.get(id);

        if (o == null) {
            this.byId.put(id, o = new ClientDCInternalInv(DualityInterface.NUMBER_OF_CONFIG_SLOTS, id, sortBy, string, 512));
            this.refreshList = true;
        }

        return o;
    }

    @Override
    public List<IGhostIngredientHandler.Target<?>> getPhantomTargets(Object ingredient) {
        // An interface's config holds any key type, so a fluid - or an addon's type - dragged out of HEI is
        // a valid target here; it just arrives as that type's own ingredient rather than an ItemStack.
        // Wrapped into a placeholder, the rest of the path is unchanged: the packet already carries a
        // GenericStack and the config unwraps it.
        //
        // Deliberately not resolved here. HEI asks for targets when the drag *starts* and calls accept when
        // it ends, and which of a container's two readings the player wants is decided by the button held at
        // the end - so resolving at this point pinned the answer before the question was asked, and a
        // right-drag still produced the contents.
        if (!(ingredient instanceof ItemStack) && IngredientConverters.toStack(ingredient) == null) {
            return Collections.emptyList();
        }
        if (ingredient instanceof ItemStack stack && stack.isEmpty()) {
            return Collections.emptyList();
        }
        List<IGhostIngredientHandler.Target<?>> targets = new ArrayList<>();
        for (Slot slot : this.inventorySlots.inventorySlots) {
            if (slot instanceof SlotDisconnected) {
                IGhostIngredientHandler.Target<Object> target = new IGhostIngredientHandler.Target<Object>() {
                    @Override
                    public Rectangle getArea() {
                        return new Rectangle(getGuiLeft() + slot.xPos, getGuiTop() + slot.yPos, 16, 16);
                    }

                    @Override
                    public void accept(Object ingredient) {
                        final GenericStack dragged = asGenericStack(ingredient);
                        if (dragged == null) {
                            return;
                        }
                        try {
                            NetworkHandler.instance().sendToServer(
                                    new PacketInventoryAction(InventoryAction.PLACE_JEI_GHOST_ITEM, (SlotDisconnected) slot, dragged));
                        } catch (IOException e) {
                            AELog.debug(e);
                        }
                    }
                };
                targets.add(target);
            }
        }
        return targets;
    }

    /** A click on the pattern multi-tool beside the window is not a click outside it. */
    @Override
    protected boolean hasClickedOutside(final int mouseX, final int mouseY, final int guiLeft, final int guiTop) {
        return (this.multiplierPanel == null || !this.multiplierPanel.contains(mouseX, mouseY))
                && super.hasClickedOutside(mouseX, mouseY, guiLeft, guiTop);
    }
    /**
     * Whether the settings drawer is open over the strip left of the window, where the pattern multi-tool stands.
     */
    protected boolean isSidePanelOpen() {
        return this.settings.isOpen();
    }
}
