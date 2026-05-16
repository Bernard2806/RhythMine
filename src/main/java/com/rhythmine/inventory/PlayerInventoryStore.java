package com.rhythmine.inventory;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PlayerInventoryStore {
    private final Map<UUID, ItemStack[]> contents = new HashMap<>();
    private final Map<UUID, ItemStack[]> armor = new HashMap<>();
    private final Map<UUID, ItemStack[]> extra = new HashMap<>();

    public boolean hasSaved(Player p) {
        return contents.containsKey(p.getUniqueId());
    }

    public void save(Player p) {
        UUID id = p.getUniqueId();
        contents.put(id, p.getInventory().getContents());
        armor.put(id, p.getInventory().getArmorContents());
        extra.put(id, p.getInventory().getExtraContents());
    }

    public void restore(Player p) {
        UUID id = p.getUniqueId();
        ItemStack[] c = contents.remove(id);
        ItemStack[] a = armor.remove(id);
        ItemStack[] e = extra.remove(id);

        if (c == null) return;
        p.getInventory().setContents(c);
        if (a != null) p.getInventory().setArmorContents(a);
        if (e != null) p.getInventory().setExtraContents(e);
        p.updateInventory();
    }
}
