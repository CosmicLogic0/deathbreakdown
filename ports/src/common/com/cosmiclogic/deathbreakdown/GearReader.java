package com.cosmiclogic.deathbreakdown;

import com.cosmiclogic.deathbreakdown.core.Drop;
import com.cosmiclogic.deathbreakdown.core.Gear;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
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
        if (!stack.isEmpty()) out.add(gear(slot, stack));
    }

    private static Gear gear(Gear.Slot slot, ItemStack stack) {
        return new Gear(slot, id(stack.getItem()), stack.getHoverName().getString(), stack.getDamageValue(), stack.getMaxDamage(), enchants(stack));
    }

    /** Everything the player is about to drop (1.7.0), read before it drops; nothing with the keepInventory rule on. */
    public static List<Drop> drops(ServerPlayer p) {
        List<Drop> out = new ArrayList<>();
        try {
            if (keepsInventory(p)) return out;
            Inventory inv = inventory(p);
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                if (!stack.isEmpty()) out.add(drop(stack));
            }
        } catch (RuntimeException ex) {
            DeathBreakdown.LOG.warn("Couldn't read all of the items: {}", ex.toString());
        }
        return Drop.merge(out);
    }

    static Drop drop(ItemStack stack) {
        return new Drop(gear(Gear.Slot.MAINHAND, stack), stack.getCount(), vanishes(stack), inside(stack));
    }

    public static Inventory inventory(Player p) {
        //#if MC >= 1.17
        return p.getInventory();
        //#else
        return p.inventory;
        //#endif
    }

    static boolean keepsInventory(ServerPlayer p) {
        //#if MC >= 1.20
        ServerLevel level = (ServerLevel) p.level();
        //#else
        ServerLevel level = p.getLevel();
        //#endif
        //#if MC >= 1.21.11
        return level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY);
        //#else
        return level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_KEEPINVENTORY);
        //#endif
    }

    /** "64x Diamond, 3x Torch" for a shulker box or bundle, "" for anything else. */
    private static String inside(ItemStack stack) {
        List<ItemStack> in = new ArrayList<>();
        //#if MC >= 26.1
        net.minecraft.world.item.component.ItemContainerContents box = stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (box != null) box.nonEmptyItemCopyStream().forEach(in::add);
        net.minecraft.world.item.component.BundleContents bundle = stack.get(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS);
        //#if MC >= 26.3
        if (bundle != null) bundle.itemCopies().forEach(in::add);
        //#else
        if (bundle != null) bundle.itemCopyStream().forEach(in::add);
        //#endif
        //#elif MC >= 1.20.5
        net.minecraft.world.item.component.ItemContainerContents box = stack.get(net.minecraft.core.component.DataComponents.CONTAINER);
        if (box != null) for (ItemStack s : box.nonEmptyItems()) in.add(s);
        net.minecraft.world.item.component.BundleContents bundle = stack.get(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) for (ItemStack s : bundle.items()) in.add(s);
        //#else
        addInside(stack.getTagElement("BlockEntityTag"), in); // shulker boxes
        addInside(stack.getTag(), in);                        // bundles
        //#endif
        List<String> names = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        for (ItemStack s : in) {
            names.add(s.getHoverName().getString());
            counts.add(s.getCount());
        }
        return Drop.list(names, counts);
    }

    //#if MC < 1.20.5
    private static void addInside(net.minecraft.nbt.CompoundTag tag, List<ItemStack> out) {
        if (tag == null || !tag.contains("Items", 9)) return;
        net.minecraft.nbt.ListTag list = tag.getList("Items", 10);
        for (int i = 0; i < list.size(); i++) {
            ItemStack s = ItemStack.of(list.getCompound(i));
            if (!s.isEmpty()) out.add(s);
        }
    }
    //#endif

    private static boolean vanishes(ItemStack stack) {
        //#if MC >= 1.21
        return net.minecraft.world.item.enchantment.EnchantmentHelper.has(stack, net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP);
        //#else
        return EnchantmentHelper.hasVanishingCurse(stack);
        //#endif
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
