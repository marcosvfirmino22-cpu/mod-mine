package dev.marcos.bot;

import java.util.Locale;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;

enum Madeira {
    QUALQUER("qualquer", ""), CARVALHO("carvalho", "oak_log"),
    BETULA("betula", "birch_log"), PINHEIRO("pinheiro", "spruce_log"),
    SELVA("selva", "jungle_log"), ACACIA("acacia", "acacia_log"),
    ESCURO("carvalho_escuro", "dark_oak_log"), MANGUE("mangue", "mangrove_log"),
    CEREJEIRA("cerejeira", "cherry_log"), PALIDO("carvalho_palido", "pale_oak_log");

    final String nome;
    private final String bloco;
    Madeira(String nome, String bloco) { this.nome = nome; this.bloco = bloco; }

    net.minecraft.world.item.Item item() {
        return BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(bloco));
    }

    boolean aceita(BlockState estado) {
        if (!estado.is(BlockTags.LOGS)) return false;
        if (this == QUALQUER) return true;
        return BuiltInRegistries.BLOCK.getKey(estado.getBlock()).getPath().equals(bloco);
    }

    static Madeira ler(String palavra) {
        String s = java.text.Normalizer.normalize(palavra.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "");
        if (List.of("abeto", "pinus").contains(s)) return PINHEIRO;
        if (List.of("tropical", "madeira_da_selva").contains(s)) return SELVA;
        if (s.equals("manguezal")) return MANGUE;
        if (s.equals("carvalho_claro")) return PALIDO;
        for (Madeira m : values()) {
            if (m.nome.equals(s) || m.bloco.equals(s) || m.bloco.equals(s + "_log")) return m;
        }
        return null;
    }
}
