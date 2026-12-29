package com.cosmiclogic.deathbreakdown;

import com.cosmiclogic.deathbreakdown.core.Gear;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
//#if MC < 1.21
import net.minecraft.world.item.enchantment.EnchantmentHelper;
//#endif
//#if MC >= 1.19.3
import net.minecraft.core.registries.BuiltInRegistries;
//#else
import net.minecraft.core.Registry;
//#endif

import java.util.ArrayList;
import java.util.List;

/** Reads what someone wears and holds into plain {@link Gear}, and finds the item again for its icon (1.3.0). */
public final class GearReader {
    private GearReader() {}

    /** Called on death, before anything drops. */
    public static List<Gear> read(LivingEntity e) {
        List<Gear> out = new ArrayList<>();
        try {
            add(out, Gear.Slot.HEAD, e.getItemBySlot(EquipmentSlot.HEAD));
            add(out, Gear.Slot.CHEST, e.getItemBySlot(EquipmentSlot.CHEST));
            add(out, Gear.Slot.LEGS, e.getItemBySlot(EquipmentSlot.LEGS));
            add(out, Gear.Slot.FEET, e.getItemBySlot(EquipmentSlot.FEET));
            add(out, Gear.Slot.MAINHAND, e.getItemBySlot(EquipmentSlot.MAINHAND));
            add(out, Gear.Slot.OFFHAND, e.getItemBySlot(EquipmentSlot.OFFHAND));
        } catch (RuntimeException ex) {
            // A modded item that can't say what it is must not cost the player their recap.
            DeathBreakdown.LOG.warn("Couldn't read all of the gear: {}", ex.toString());
        }
        return out;
    }

    private static void add(List<Gear> out, Gear.Slot slot, ItemStack stack) {
        if (stack.isEmpty()) return;
        out.add(new Gear(slot, id(stack.getItem()), stack.getHoverName().getString(), stack.getDamageValue(), stack.getMaxDamage(), enchants(stack)));
    }

    private static List<String> enchants(ItemStack stack) {
        List<String> out = new ArrayList<>();
        //#if MC >= 1.21
        for (it.unimi.dsi.fastutil.objects.Object2IntMap.Entry<net.minecraft.core.Holder<Enchantment>> e : stack.getEnchantments().entrySet()) {
            out.add(Enchantment.getFullname(e.getKey(), e.getIntValue()).getString());
        }
        //#else
        for (java.util.Map.Entry<Enchantment, Integer> e : EnchantmentHelper.getEnchantments(stack).entrySet()) {
            out.add(e.getKey().getFullname(e.getValue()).getString());
        }
        //#endif
        return out;
    }

    static String id(Item item) {
        //#if MC >= 1.19.3
        return BuiltInRegistries.ITEM.getKey(item).toString();
        //#else
        return Registry.ITEM.getKey(item).toString();
        //#endif
    }

    private static final java.util.Map<String, ItemStack> ICONS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The item for an icon, or an empty stack if this game doesn't have it (a mod only the server has). */
    public static ItemStack icon(Gear g) {
        return ICONS.computeIfAbsent(g.id, GearReader::find);
    }

    private static ItemStack find(String id) {
        //#if MC >= 1.19.3
        for (Item item : BuiltInRegistries.ITEM) {
        //#else
        for (Item item : Registry.ITEM) {
        //#endif
            if (id(item).equals(id)) return new ItemStack(item);
        }
        return ItemStack.EMPTY;
    }
}
