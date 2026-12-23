package dev.marcos.bot;

import net.minecraft.nbt.CompoundTag;

interface Trabalho {
    enum Estado { TRABALHANDO, TERMINOU, SEM_ARVORE, LOTADO, PAUSADO }
    Estado tick();
    String descricao();
    String bloqueio();
    void salvar(CompoundTag n);
    void cancelar();
    void retomar();
}
