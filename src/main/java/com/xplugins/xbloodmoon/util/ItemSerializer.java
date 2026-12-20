package com.xplugins.xbloodmoon.util;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.bukkit.inventory.ItemStack;

/** Guarda items completos (nombre, lore, encantamientos, componentes...) como Base64. */
public final class ItemSerializer {

    private ItemSerializer() {
    }

    public static String encode(ItemStack item) {
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    public static ItemStack decode(String base64) {
        try {
            return ItemStack.deserializeBytes(Base64.getDecoder().decode(base64));
        } catch (Exception e) {
            return null;
        }
    }

    public static List<ItemStack> decodeList(List<String> encoded) {
        List<ItemStack> out = new ArrayList<>();
        for (String s : encoded) {
            ItemStack it = decode(s);
            if (it != null && !it.getType().isAir()) {
                out.add(it);
            }
        }
        return out;
    }
}
