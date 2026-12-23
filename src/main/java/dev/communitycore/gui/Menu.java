package dev.communitycore.gui;

import dev.communitycore.CommunityCore;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ein Kisten-Menü (6 Reihen) mit Knöpfen. Items lassen sich nicht herausnehmen,
 * Klicks lösen nur die hinterlegten Aktionen aus.
 */
public class Menu {
	public static final int SIZE = 54;

	/** Klick-Infos: rechts = Rechtsklick, shift = Shift gedrückt */
	public record Click(ServerPlayerEntity player, boolean right, boolean shift) {
	}

	public interface Action {
		void run(Click click);
	}

	private final Text title;
	private final SimpleInventory items = new SimpleInventory(SIZE);
	private final Map<Integer, Action> actions = new HashMap<>();

	public Menu(Text title) {
		this.title = title;
	}

	public Menu set(int slot, ItemStack stack, Action action) {
		items.setStack(slot, stack);
		if (action != null) actions.put(slot, action);
		return this;
	}

	/** Füllt eine Reihe (0-5) mit grauen Scheiben, wo noch nichts liegt. */
	public Menu fillRow(int row) {
		for (int i = row * 9; i < row * 9 + 9; i++) {
			if (items.getStack(i).isEmpty()) items.setStack(i, icon(Items.GRAY_STAINED_GLASS_PANE, Text.literal(" ")));
		}
		return this;
	}

	public void open(ServerPlayerEntity player) {
		player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
				(syncId, inv, p) -> new Handler(syncId, inv, items, actions), title));
	}

	// --------------------------------------------------------------- Items bauen

	public static ItemStack icon(Item item, Text name, Text... lore) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponentTypes.CUSTOM_NAME, noItalic(name));
		if (lore.length > 0) {
			List<Text> lines = new ArrayList<>();
			for (Text t : lore) lines.add(noItalic(t));
			stack.set(DataComponentTypes.LORE, new LoreComponent(lines));
		}
		return stack;
	}

	private static MutableText noItalic(Text t) {
		return t.copy().styled(s -> s.withItalic(false));
	}

	// --------------------------------------------------------------- Handler

	private static final class Handler extends GenericContainerScreenHandler {
		private final Map<Integer, Action> actions;

		Handler(int syncId, PlayerInventory inv, SimpleInventory items, Map<Integer, Action> actions) {
			super(ScreenHandlerType.GENERIC_9X6, syncId, inv, items, 6);
			this.actions = actions;
		}

		@Override
		public void onSlotClick(int slot, int button, SlotActionType type, PlayerEntity player) {
			// Nichts bewegen lassen, nur Aktionen auslösen
			if (player instanceof ServerPlayerEntity sp && slot >= 0 && slot < SIZE
					&& (type == SlotActionType.PICKUP || type == SlotActionType.QUICK_MOVE)) {
				Action a = actions.get(slot);
				if (a != null) {
					Click click = new Click(sp, button == 1, type == SlotActionType.QUICK_MOVE);
					// Erst nach dem Klick ausführen (z. B. um ein neues Menü zu öffnen)
					CommunityCore.server().execute(() -> a.run(click));
				}
			}
			syncState();
		}

		@Override
		public ItemStack quickMove(PlayerEntity player, int slot) {
			return ItemStack.EMPTY;
		}

		@Override
		public boolean canUse(PlayerEntity player) {
			return true;
		}
	}
}
