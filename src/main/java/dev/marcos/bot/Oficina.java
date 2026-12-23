package dev.marcos.bot;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.BlockState;

/** Testa a receita inteira em uma cópia. Só consome os materiais se tudo der certo. */
final class Oficina {
    enum Tipo {
        PICARETA("picareta", "mmm s  s ", 3, s -> s.is(ItemTags.PICKAXES)),
        MACHADO("machado", "mmms s", 2, s -> s.is(ItemTags.AXES)),
        PA("pa", "mss", 1, s -> s.is(ItemTags.SHOVELS)),
        ENXADA("enxada", "mm s s", 2, s -> s.is(ItemTags.HOES));

        final String nome, desenho;
        final int largura;
        final Predicate<ItemStack> aceita;
        Tipo(String nome, String desenho, int largura, Predicate<ItemStack> aceita) {
            this.nome = nome;
            this.desenho = desenho;
            this.largura = largura;
            this.aceita = aceita;
        }
        static Tipo para(BlockState b) {
            if (b.is(BlockTags.MINEABLE_WITH_AXE)) return MACHADO;
            if (b.is(BlockTags.MINEABLE_WITH_SHOVEL)) return PA;
            if (b.is(BlockTags.MINEABLE_WITH_HOE)) return ENXADA;
            if (b.is(BlockTags.MINEABLE_WITH_PICKAXE) || b.requiresCorrectToolForDrops()) return PICARETA;
            return null;
        }
    }

    enum Material {
        PEDRA("pedra", s -> s.is(Items.COBBLESTONE) || s.is(Items.COBBLED_DEEPSLATE) || s.is(Items.BLACKSTONE)),
        MADEIRA("madeira", s -> s.is(ItemTags.PLANKS)),
        COBRE("cobre", s -> s.is(Items.COPPER_INGOT)),
        FERRO("ferro", s -> s.is(Items.IRON_INGOT)),
        DIAMANTE("diamante", s -> s.is(Items.DIAMOND));

        final String nome;
        final Predicate<ItemStack> aceita;
        Material(String nome, Predicate<ItemStack> aceita) { this.nome = nome; this.aceita = aceita; }
    }

    private final ServerLevel mundo;
    private final Mochila bolsa;
    private final SimpleContainer sim;
    private final int[] reserva = new int[36];

    private Oficina(Mochila bolsa, boolean protegerCarga) {
        this.bolsa = bolsa;
        mundo = (ServerLevel) bolsa.corpo.level();
        sim = bolsa.copia();
        if (protegerCarga) for (int i = 0; i < 36; i++) reserva[i] = bolsa.coletado(i);
    }

    static boolean preparar(Mochila bolsa, BlockState b, boolean minerando) {
        Tipo tipo = Tipo.para(b);
        if (tipo != null) {
            if (bolsa.equipar(tipo.aceita, b)) return true;
            for (Material m : Material.values()) {
                if (m == Material.DIAMANTE) continue; // só a pedido do dono
                if (new Oficina(bolsa, !minerando).montar(tipo, m, b)) return bolsa.equipar(tipo.aceita, b);
            }
        }
        if (b.requiresCorrectToolForDrops()) return false;
        bolsa.maoLivre();
        return true;
    }

    static boolean fabricar(Mochila bolsa, Tipo tipo, Material material) {
        return new Oficina(bolsa, false).montar(tipo, material, null);
    }

    private ItemStack pegar(Predicate<ItemStack> aceita) {
        for (int i = 0; i < 36; i++) {
            var s = sim.getItem(i);
            if (s.getCount() > reserva[i] && aceita.test(s)) return sim.removeItem(i, 1);
        }
        return ItemStack.EMPTY;
    }

    private ItemStack receita(int largura, List<ItemStack> itens) {
        var grade = CraftingInput.of(largura, itens.size() / largura, itens);
        var receita = mundo.recipeAccess().getRecipeFor(RecipeType.CRAFTING, grade, mundo);
        return receita.isEmpty() ? ItemStack.EMPTY : receita.get().value().assemble(grade);
    }

    private boolean guardar(ItemStack feito) {
        return !feito.isEmpty() && sim.addItem(feito).isEmpty();
    }

    private ItemStack tabua() {
        var p = pegar(s -> s.is(ItemTags.PLANKS));
        if (!p.isEmpty()) return p;
        var tronco = pegar(s -> s.is(ItemTags.LOGS));
        if (tronco.isEmpty()) return ItemStack.EMPTY;
        var saida = receita(1, List.of(tronco));
        if (!saida.is(ItemTags.PLANKS) || !guardar(saida)) return ItemStack.EMPTY;
        return pegar(s -> s.is(ItemTags.PLANKS));
    }

    private ItemStack graveto() {
        var g = pegar(s -> s.is(Items.STICK));
        if (!g.isEmpty()) return g;
        var a = tabua();
        var b = tabua();
        if (a.isEmpty() || b.isEmpty()) return ItemStack.EMPTY;
        var saida = receita(1, List.of(a, b));
        if (!saida.is(Items.STICK) || !guardar(saida)) return ItemStack.EMPTY;
        return pegar(s -> s.is(Items.STICK));
    }

    private boolean bancada() {
        for (int i = 0; i < 36; i++) if (sim.getItem(i).is(Items.CRAFTING_TABLE)) return true;
        var itens = List.of(tabua(), tabua(), tabua(), tabua());
        if (itens.stream().anyMatch(ItemStack::isEmpty)) return false;
        var feita = receita(2, itens);
        return feita.is(Items.CRAFTING_TABLE) && guardar(feita);
    }

    private boolean montar(Tipo tipo, Material material, BlockState alvo) {
        if (!bancada()) return false;
        var itens = new ArrayList<ItemStack>();
        for (char p : tipo.desenho.toCharArray()) {
            var ingrediente = switch (p) {
                case 'm' -> material == Material.MADEIRA ? tabua() : pegar(material.aceita);
                case 's' -> graveto();
                default -> ItemStack.EMPTY;
            };
            if (p != ' ' && ingrediente.isEmpty()) return false;
            itens.add(ingrediente);
        }
        var ferramenta = receita(tipo.largura, itens);
        if (!tipo.aceita.test(ferramenta) || (alvo != null && alvo.requiresCorrectToolForDrops()
                && !ferramenta.isCorrectToolForDrops(alvo)) || !guardar(ferramenta)) return false;
        for (int i = 0; i < 36; i++) bolsa.setItem(i, sim.getItem(i));
        return true;
    }
}
