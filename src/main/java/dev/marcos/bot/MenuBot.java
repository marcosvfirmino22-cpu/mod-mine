package dev.marcos.bot;

import java.util.List;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Usa a tela nativa de cinco linhas. Os quatro espaços finais ficam bloqueados. */
final class MenuBot extends AbstractContainerMenu {
    private final Player dono;
    private final Mochila bolsa;
    private final Runnable aoFechar;
    private final List<Mochila.Lote> lotes;
    MenuBot(int id, Inventory inv, Player dono, Mochila bolsa, Runnable aoFechar) {
        super(MenuType.GENERIC_9x5, id);
        this.dono = dono;
        this.bolsa = bolsa;
        this.aoFechar = aoFechar;
        this.lotes = bolsa.lotes();
        var espacos = new SimpleContainer(4);
        for (int i = 0; i < 45; i++) {
            int n = i;
            if (i >= 41) espacos.setItem(i - 41, new ItemStack(Items.BARRIER));
            addSlot(new Slot(i < 41 ? bolsa : espacos, i < 41 ? i : i - 41,
                    8 + 18 * (i % 9), 18 + 18 * (i / 9), Slot.Section.CONTAINER) {
                @Override public boolean mayPickup(Player p) { return n < 41 && p == dono; }
                @Override public boolean mayPlace(ItemStack item) {
                    return switch(n) {
                        case 36 -> item.is(ItemTags.HEAD_ARMOR);
                        case 37 -> item.is(ItemTags.CHEST_ARMOR) || item.is(Items.ELYTRA);
                        case 38 -> item.is(ItemTags.LEG_ARMOR);
                        case 39 -> item.is(ItemTags.FOOT_ARMOR);
                        default -> n < 36 || n == 40;
                    };
                }
            });
        }
        addStandardInventorySlots(inv, 8, 121);
    }

    @Override public boolean stillValid(Player p) {
        return p == dono && bolsa.corpo.isAlive() && p.level() == bolsa.corpo.level()
            && p.distanceToSqr(bolsa.corpo) <= 64;
    }

    @Override public ItemStack quickMoveStack(Player p, int indice) {
        if (!stillValid(p) || indice < 0 || indice >= slots.size()) return ItemStack.EMPTY;
        var origem = getSlot(indice);
        if (!origem.hasItem() || !origem.mayPickup(p)) return ItemStack.EMPTY;
        var item = origem.getItem();
        var antes = item.copy();
        if (indice < 41) {
            if (!moveItemStackTo(item, 45, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(item, 0, 36, false)) return ItemStack.EMPTY;
        if (item.isEmpty()) origem.setByPlayer(ItemStack.EMPTY); else origem.setChanged();
        origem.onTake(p, item);
        return antes;
    }

    @Override public void removed(Player p) {
        super.removed(p);
        bolsa.reconciliar(lotes);
        aoFechar.run();
    }
}
