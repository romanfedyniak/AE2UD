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

import appeng.api.upgrades.CardTraits;


import appeng.api.config.*;
import appeng.api.implementations.IUpgradeableHost;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.AEBaseGui;
import appeng.client.gui.widgets.GuiCustomSlot;
import appeng.client.gui.widgets.GuiImgButton;
import appeng.container.implementations.ContainerUpgradeable;
import appeng.container.interfaces.IJEIGhostIngredients;
import appeng.container.slot.SlotFake;
import appeng.tile.inventory.AppEngInternalAEInventory;
import appeng.core.localization.GuiText;
import appeng.core.sync.network.NetworkHandler;
import appeng.core.sync.packets.PacketConfigButton;
import mezz.jei.api.gui.IGhostIngredientHandler.Target;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import org.lwjgl.input.Mouse;

import javax.annotation.Nullable;
import java.awt.*;
import java.io.IOException;
import java.util.List;
import java.util.*;


public abstract class GuiUpgradeable extends AEBaseGui implements IJEIGhostIngredients {
    protected final Map<Target<?>, Object> mapTargetSlot = new HashMap<>();
    protected final ContainerUpgradeable cvb;
    protected final IUpgradeableHost bc;

    protected GuiImgButton redstoneMode;
    protected GuiImgButton fuzzyMode;

    public GuiUpgradeable(final ContainerUpgradeable te) {
        super(te);
        this.cvb = te;

        this.bc = (IUpgradeableHost) te.getTarget();
        this.xSize = this.hasToolbox() ? 246 : 211;
        this.ySize = 184;
    }

    protected boolean hasToolbox() {
        return ((ContainerUpgradeable) this.inventorySlots).hasToolbox();
    }

    @Override
    public void initGui() {
        super.initGui();
        this.addButtons();
    }

    /** Where the column of setting buttons runs down the left edge of every screen of this kind. */
    protected static final int SIDE_BUTTON_LEFT = -18;

    @Override
    public List<Rectangle> getJEIExclusionArea() {
        final List<Rectangle> exclusionArea = new ArrayList<>();

        // Measured from where the buttons actually are rather than counted. Counting asked for enabled
        // ones, and a button that is greyed out is still drawn - a level emitter with a crafting card greys
        // its level and redstone buttons, so the column reported to HEI came up two short and HEI drew its
        // item list over them. Reading the geometry also stops a screen with a gap or an odd spacing in the
        // column from having to say so twice.
        int top = Integer.MAX_VALUE;
        int bottom = Integer.MIN_VALUE;

        for (final GuiButton button : this.buttonList) {
            if (button.visible && button.x == this.guiLeft + SIDE_BUTTON_LEFT) {
                top = Math.min(top, button.y);
                bottom = Math.max(bottom, button.y + button.height);
            }
        }

        if (top <= bottom) {
            exclusionArea.add(new Rectangle(this.guiLeft + SIDE_BUTTON_LEFT, top, 18, bottom - top));
        }

        return exclusionArea;
    }

    protected abstract void addButtons();

    private static final int COLUMN_TOP = 8;
    private static final int COLUMN_SPACING = 20;

    /** The left-hand buttons in the order they appear; filling it packs them, so a hidden one leaves no gap. */
    protected final List<GuiButton> column = new ArrayList<>();

    protected final void layoutColumn() {
        int y = this.guiTop + COLUMN_TOP;
        for (final GuiButton button : this.column) {
            if (!button.visible) {
                continue;
            }
            button.y = y;
            y += COLUMN_SPACING;
        }
    }

    /**
     * The key type a filter names while the machine is set to ignore that type, or null when the slot is one
     * the machine acts on - which is every slot of a machine that has no say in its types.
     */
    @Nullable
    protected AEKeyType ignoredType(final Slot slot) {
        if (!(slot instanceof SlotFake)) {
            return null;
        }

        // Asked for every filter slot drawn: read the key the inventory holds, or the one the slot already
        // resolved to draw itself, rather than building one more every frame.
        final SlotFake fake = (SlotFake) slot;
        final GenericStack filter = fake.getItemHandler() instanceof AppEngInternalAEInventory keys
                ? (fake.isSlotEnabled() ? keys.getAEStackInSlot(fake.getSlotIndex()) : null)
                : fake.resolveForDisplay(slot.getStack());
        if (filter == null) {
            return null;
        }

        final AEKeyType type = filter.what().getType();
        return Boolean.FALSE.equals(this.cvb.getKeyTypes().get(type)) ? type : null;
    }

    @Override
    protected boolean isSlotIgnored(final Slot slot) {
        return this.ignoredType(slot) != null;
    }

    /**
     * What a stack in one of this screen's slots says, with a line about the slot being ignored where it is.
     */
    protected List<String> slotTooltip(final Slot slot, final ItemStack stack) {
        final ITooltipFlag.TooltipFlags flags = this.mc.gameSettings.advancedItemTooltips
                ? ITooltipFlag.TooltipFlags.ADVANCED
                : ITooltipFlag.TooltipFlags.NORMAL;
        final List<String> lines = stack.getTooltip(this.mc.player, flags);

        final AEKeyType ignored = this.ignoredType(slot);
        if (ignored != null) {
            lines.add(TextFormatting.GRAY + GuiText.KeyTypeIgnored
                    .getLocalizedWithArgs(ignored.getDescription().getFormattedText()).getFormattedText());
        }

        return lines;
    }

    /**
     * How much of the key in each filter slot the network holds, by slot index, for screens whose part
     * moves those keys out of the network. Empty where the number means nothing.
     */
    protected Map<Integer, Long> getStoredAmounts() {
        return Collections.emptyMap();
    }

    /**
     * A filter slot says what to move, not how much there is. The amount the network holds is the thing a
     * player actually wants while setting one up, so it goes on the tooltip.
     */
    @Override
    protected void renderToolTip(final ItemStack stack, final int x, final int y) {
        final Slot slot = this.getSlot(x, y);

        if (slot instanceof SlotFake && !stack.isEmpty()) {
            final GenericStack configured = GenericStack.resolveItemStack(slot.getStack());
            final Long amount = configured == null ? null : this.getStoredAmounts().get(slot.getSlotIndex());

            if (amount != null) {
                // Shift asks for the exact number in the base unit - 1,040mB where the normal reading
                // rounds to 1B. Same rule the terminal uses.
                final AmountFormat format = isShiftKeyDown() ? AmountFormat.FULL_BASE : AmountFormat.FULL;

                final List<String> lines = this.slotTooltip(slot, stack);
                lines.add(GuiText.Stored.getLocal() + ": " + configured.what().formatAmount(amount, format));

                this.drawTooltip(x, y, lines);
                return;
            }
        }

        if (slot != null && this.isSlotIgnored(slot)) {
            this.drawTooltip(x, y, this.slotTooltip(slot, stack));
            return;
        }

        super.renderToolTip(stack, x, y);
    }

    @Override
    public void drawFG(final int offsetX, final int offsetY, final int mouseX, final int mouseY) {
        final GuiText name = this.getName();
        if (name != null) {
            this.fontRenderer.drawString(this.getGuiDisplayName(name.getLocal()), 8, 6, 4210752);
        }
        this.fontRenderer.drawString(GuiText.inventory.getLocal(), 8, this.ySize - 96 + 3, 4210752);

        if (this.redstoneMode != null) {
            this.redstoneMode.set(this.cvb.getRedStoneMode());
        }

        if (this.fuzzyMode != null) {
            this.fuzzyMode.set(this.cvb.getFuzzyMode());
        }
    }

    @Override
    public void drawBG(final int offsetX, final int offsetY, final int mouseX, final int mouseY) {
        this.handleButtonVisibility();

        this.bindTexture(this.getBackground());
        this.drawTexturedModalRect(offsetX, offsetY, 0, 0, 211 - 34, this.ySize);
        if (this.drawUpgrades()) {
            this.drawTexturedModalRect(offsetX + 177, offsetY, 177, 0, 35, 14 + this.cvb.availableUpgrades() * 18);
        }
        if (this.hasToolbox()) {
            this.drawTexturedModalRect(offsetX + 178, offsetY + this.ySize - 90, 178, this.ySize - 90, 68, 68);
        }
    }

    protected void handleButtonVisibility() {
        this.layoutColumn();

        if (this.redstoneMode != null) {
            this.redstoneMode.setVisibility(this.bc.isInstalled(CardTraits.REDSTONE));
        }
        if (this.fuzzyMode != null) {
            this.fuzzyMode.setVisibility(this.bc.isInstalled(CardTraits.FUZZY));
        }
    }

    protected abstract String getBackground();

    protected boolean drawUpgrades() {
        return true;
    }

    /**
     * The title drawn at the top left, or null for a screen that draws its own header. There is no
     * name shared by every upgradeable screen, so this base has none.
     */
    @Nullable
    protected GuiText getName() {
        return null;
    }

    @Override
    protected void actionPerformed(final GuiButton btn) throws IOException {
        super.actionPerformed(btn);

        final boolean backwards = Mouse.isButtonDown(1);

        if (btn == this.redstoneMode) {
            NetworkHandler.instance().sendToServer(new PacketConfigButton(this.redstoneMode.getSetting(), backwards));
        }

        if (btn == this.fuzzyMode) {
            NetworkHandler.instance().sendToServer(new PacketConfigButton(this.fuzzyMode.getSetting(), backwards));
        }
    }

    @Override
    public List<Target<?>> getPhantomTargets(Object ingredient) {
        return this.fakeSlotTargets(ingredient, this.mapTargetSlot);
    }

    @Override
    public Map<Target<?>, Object> getFakeSlotTargetMap() {
        return mapTargetSlot;
    }
}
