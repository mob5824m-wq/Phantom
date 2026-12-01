package com.phantom.client.module.modules.player;

import com.phantom.client.module.Category;
import com.phantom.client.module.Module;
import com.phantom.client.module.settings.ModeSetting;
import com.phantom.client.module.settings.NumberSetting;
import com.phantom.client.util.Mc;
import com.phantom.client.util.TickTimer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Eats a suitable hotbar food when hunger drops below the configured threshold. */
public final class AutoEat extends Module {
    private final NumberSetting threshold = wholeNumber("Threshold", 12, 1, 20,
            "Food level at or below which eating starts.");
    private final ModeSetting foodMode = mode("Food", "Any", new String[]{"Any", "High Nutrition", "Golden"},
            "Which food items may be selected.");
    private final TickTimer timer = new TickTimer();

    public AutoEat() {
        super("AutoEat", "Automatically eats when hungry.", Category.PLAYER);
    }

    @Override
    public void onTick() {
        if (!Mc.inGame() || Mc.mc().screen != null) return;
        LocalPlayer player = Mc.player();
        if (player.getFoodData().getFoodLevel() > threshold.getValue() || player.isUsingItem()) return;
        if (!timer.tryUse(250L)) return;

        int foodSlot = findFood(player);
        if (foodSlot < 0) return;
        if (foodSlot != player.getInventory().selected) Mc.swapSlot(foodSlot);
        Mc.gameMode().useItem(player, InteractionHand.MAIN_HAND);
    }

    private int findFood(LocalPlayer player) {
        int best = -1;
        int bestNutrition = 0;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.isEmpty() || !allowed(stack)) continue;
            FoodProperties food = stack.get(DataComponents.FOOD);
            if (food == null || !player.canEat(food.canAlwaysEat()) || food.nutrition() <= 0) continue;
            if (food.nutrition() > bestNutrition) {
                bestNutrition = food.nutrition();
                best = slot;
            }
        }
        return best;
    }

    private boolean allowed(ItemStack stack) {
        return switch (foodMode.getValue()) {
            case "High Nutrition" -> stack.get(DataComponents.FOOD) != null
                    && stack.get(DataComponents.FOOD).nutrition() >= 6;
            case "Golden" -> stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)
                    || stack.is(Items.GOLDEN_CARROT);
            default -> true;
        };
    }
}
