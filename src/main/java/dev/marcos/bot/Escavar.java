package dev.marcos.bot;

import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Lavra por camadas. A seleção é sempre o canto mínimo de uma única chunk. */
final class Escavar implements Trabalho {
    final BlockPos canto;
    final int fundo;
    private final Mochila bolsa;
    private final ServerLevel mundo;
    private final Mob corpo;
    private final Quebra quebra;
    private int y, quebrados, passos;
    private BlockPos alvo;
    private final BitSet fechadas = new BitSet(256);
    private int alturaLivre = Integer.MIN_VALUE;
    private double alturaCamada;
    private String motivo;
    private Estado voltando;
    private Vec3 saida;
    private boolean sobreArea, descendo;
    private Vec3 entrada;

    static BlockPos canto(int cx, int cz) { return new BlockPos(cx * 16, 0, cz * 16); }

    static boolean contem(BlockPos canto, BlockPos pos) {
        return pos.getX() >= canto.getX() && pos.getX() <= canto.getX() + 15
            && pos.getZ() >= canto.getZ() && pos.getZ() <= canto.getZ() + 15;
    }

    static String limites(BlockPos p) {
        return "Chunk " + (p.getX() >> 4) + " " + (p.getZ() >> 4)
            + " • X " + p.getX() + " a " + (p.getX()+15) + " • Z " + p.getZ() + " a " + (p.getZ()+15);
    }

    Escavar(Mochila bolsa, BlockPos canto, int fundo) {
        this.bolsa = bolsa;
        this.canto = canto;
        this.fundo = fundo;
        corpo = bolsa.corpo;
        mundo = (ServerLevel) corpo.level();
        quebra = new Quebra(bolsa);
        y = mundo.getMaxY();
    }

    public String descricao() { return limites(canto) + " • Y " + y + " até " + fundo + " • " + quebrados + " blocos"; }
    public String bloqueio() { return motivo; }
    public void salvar(CompoundTag n) {
        n.putLong("chunk", canto.asLong());
        n.putInt("fundo", fundo);
        n.putInt("camada", y);
        n.putInt("blocos", quebrados);
        n.putLongArray("fechadas", fechadas.toLongArray());
        n.putInt("alturaLivre", alturaLivre);
    }
    static Escavar restaurar(Mochila b, CompoundTag n) {
        var t = new Escavar(b, BlockPos.of(n.getLongOr("chunk", 0)), n.getIntOr("fundo", 0));
        t.y = n.getIntOr("camada", t.y);
        t.quebrados = n.getIntOr("blocos", 0);
        n.getLongArray("fechadas").ifPresent(dados -> t.fechadas.or(BitSet.valueOf(dados)));
        t.alturaLivre = n.getIntOr("alturaLivre", Integer.MIN_VALUE);
        return t;
    }

    public void cancelar() {
        quebra.limpar();
        corpo.getNavigation().stop();
        if (corpo.isNoGravity()) corpo.setDeltaMovement(Vec3.ZERO);
    }
    public void retomar() {
        passos = 0;
        alvo = null;
        voltando = null;
        sobreArea = descendo = false;
        entrada = null;
        saida = null;
    }
    private Estado pausa(String texto) {
        motivo = texto;
        cancelar();
        return Estado.PAUSADO;
    }

    private int altura(int x, int z) { return mundo.getHeight(Heightmap.Types.WORLD_SURFACE, x, z); }

    // O invocador pode se suspender no poço. Usa velocidade limitada e colisões normais.
    private boolean mover(Vec3 destino) {
        corpo.getNavigation().stop();
        corpo.setNoGravity(true);
        corpo.fallDistance = 0;
        Vec3 delta = destino.subtract(corpo.position());
        double distancia = delta.length();
        if (distancia <= 0.12) {
            corpo.setDeltaMovement(Vec3.ZERO);
            return true;
        }
        corpo.setDeltaMovement(delta.scale(Math.min(0.20, distancia) / distancia));
        passos++;
        return false;
    }

    private double topo(BlockPos p) {
        var forma = mundo.getBlockState(p).getCollisionShape(mundo, p);
        return p.getY() + (forma.isEmpty() ? 1.0 : Math.max(1.0, forma.max(Direction.Axis.Y)));
    }

    private boolean aproximar() {
        // Cercas e muros têm colisão acima do cubo. Cruze a camada acima do obstáculo.
        double destino = topo(alvo);
        double transito = Math.max(alturaLivre, Math.max(alturaCamada, destino));
        if (!sobreArea) {
            int x = Math.clamp(corpo.getBlockX(), canto.getX(), canto.getX()+15);
            int z = Math.clamp(corpo.getBlockZ(), canto.getZ(), canto.getZ()+15);
            if (entrada == null) {
                if (!contem(canto, corpo.blockPosition()) && (Math.abs(corpo.getX()-x-0.5) > 4 || Math.abs(corpo.getZ()-z-0.5) > 4)) {
                    // A borda é alcançável mesmo depois que o fundo ficou muito abaixo da superfície.
                    if (passos++ % 20 == 0) {
                        Vec3 borda = bordaSegura();
                        if (borda != null) corpo.getNavigation().moveTo(borda.x, borda.y, borda.z, Bot.PASSO);
                    }
                    return false;
                }
                entrada = new Vec3(x+0.5, Math.max(corpo.getY(), Math.max(transito, altura(x, z))), z+0.5);
            }
            if (corpo.getY() < entrada.y - 0.12) {
                mover(new Vec3(corpo.getX(), entrada.y, corpo.getZ()));
                return false;
            }
            // Centraliza o corpo antes de descer para não ficar preso na parede externa.
            if (!mover(entrada)) return false;
            sobreArea = true;
        }
        // No fundo irregular, passe por cima da rocha matriz antes de descer na próxima coluna.
        boolean alinhado = Math.abs(corpo.getX()-alvo.getX()-0.5) <= 0.12 && Math.abs(corpo.getZ()-alvo.getZ()-0.5) <= 0.12;
        double h = alinhado ? destino : transito;
        if (Math.abs(corpo.getY() - h) > 0.12) {
            mover(new Vec3(corpo.getX(), h, corpo.getZ()));
            return false;
        }
        return mover(new Vec3(alvo.getX()+0.5, h, alvo.getZ()+0.5)) && h == destino;
    }

    private Vec3 bordaSegura() {
        double melhor = Double.MAX_VALUE;
        Vec3 destino = null;
        for (int i = 0; i < 16; i++) for (int lado = 0; lado < 4; lado++) {
            int x = canto.getX() + (lado < 2 ? i : lado == 2 ? -1 : 16);
            int z = canto.getZ() + (lado >= 2 ? i : lado == 0 ? -1 : 16);
            if (!mundo.isLoaded(new BlockPos(x, y, z))) continue;
            int h = altura(x, z);
            var piso = new BlockPos(x, h-1, z);
            if (!mundo.getWorldBorder().isWithinBounds(piso) || !mundo.getBlockState(piso).isSolidRender()
                    || !mundo.getFluidState(piso).isEmpty()) continue;
            Vec3 opcao = new Vec3(x+0.5, h, z+0.5);
            double custo = corpo.position().distanceToSqr(opcao);
            if (custo < melhor) { melhor = custo; destino = opcao; }
        }
        return destino;
    }

    // Volta pela boca do poço, antes de usar a navegação normal até o depósito.
    private Estado voltar(Estado estado) {
        voltando = estado;
        if (!corpo.isNoGravity()) return estado;
        if (saida == null) {
            saida = bordaSegura();
            if (saida == null) return pausa("Não encontrei uma borda segura para sair.");
            passos = 0;
        }
        double rota = Math.max(alturaLivre, Math.max(y + 2.0, saida.y + 0.5));
        if (descendo) {
            if (mover(saida)) {
                corpo.setNoGravity(false);
                return estado;
            }
        } else if (corpo.getY() < rota - 0.12) mover(new Vec3(corpo.getX(), rota, corpo.getZ()));
        else if (mover(new Vec3(saida.x, rota, saida.z))) descendo = true;
        return Estado.TRABALHANDO;
    }

    public Estado tick() {
        if (!mundo.isLoaded(canto)) return pausa("A chunk saiu da área carregada. Aproxime-se.");
        if (passos > 3200) return pausa("Caminho bloqueado. Confira a entrada ou a borda da escavação.");
        if (voltando != null) return voltar(voltando);
        if (quebra.esperar()) return Estado.TRABALHANDO;
        if (alvo == null) {
            // No máximo quatro camadas vazias por tick, mesmo em mundos com grandes vãos.
            for (int camada = 0; camada < 4 && y >= fundo; camada++) {
                alturaCamada = y + 1.0;
                double melhor = Double.MAX_VALUE;
                for (int i = 0; i < 256; i++) {
                    if (fechadas.get(i)) continue;
                    BlockPos p = canto.offset(i & 15, y, i >> 4);
                    var b = mundo.getBlockState(p);
                    if (b.isAir()) continue;
                    if (!b.getFluidState().isEmpty() || b.hasBlockEntity())
                        return pausa("Remova o líquido ou bloco especial em " + p.toShortString() + ".");
                    if (b.getDestroySpeed(mundo, p) < 0) {
                        fechadas.set(i);
                        alturaLivre = Math.max(alturaLivre, y+1);
                        continue;
                    }
                    alturaCamada = Math.max(alturaCamada, topo(p));
                    double d = corpo.position().distanceToSqr(Vec3.atCenterOf(p));
                    if (d < melhor) { melhor = d; alvo = p; }
                }
                if (alvo != null) break;
                y--;
            }
            if (y < fundo) return voltar(Estado.TERMINOU);
            if (alvo == null) return Estado.TRABALHANDO;
        }

        var atual = mundo.getBlockState(alvo);
        if (atual.isAir()) { alvo = null; quebra.limpar(); return Estado.TRABALHANDO; }
        if (!contem(canto, alvo) || alvo.getY() < fundo || !bolsa.podeQuebrar(mundo, alvo)
                || atual.hasBlockEntity() || !atual.getFluidState().isEmpty()) return pausa("Bloco protegido em " + alvo.toShortString());
        if (!aproximar()) return Estado.TRABALHANDO;
        // Mantém o contato dos pés com uma superfície inteira durante a quebra.
        if (atual.isSolidRender()) corpo.setDeltaMovement(0, -0.08, 0);
        for (var jogador : mundo.players()) {
            if (!jogador.isSpectator() && jogador.blockPosition().below().equals(alvo))
                return pausa("Há um jogador em cima de " + alvo.toShortString() + ". Saia da área.");
        }
        for (Direction dir : Direction.values()) {
            if (!mundo.isLoaded(alvo.relative(dir))) return pausa("Carregue a área ao redor de " + alvo.toShortString() + ".");
            if (!mundo.getFluidState(alvo.relative(dir)).isEmpty())
                return pausa("Há líquido junto de " + alvo.toShortString() + ". Drene ou isole a área.");
        }
        var mira = Quebra.pontoDeCorte(mundo, corpo, alvo);
        if (mira == null) return pausa("Não vejo o bloco em " + alvo.toShortString() + ".");
        switch (quebra.cortar(alvo, mira, true)) {
            case QUEBROU -> { corpo.setDeltaMovement(Vec3.ZERO); alvo = null; passos = 0; }
            case LOTADO -> { return voltar(Estado.LOTADO); }
            case BLOQUEADO -> { return pausa("Proteção em " + alvo.toShortString() + "."); }
            case FERRAMENTA -> { return pausa("Preciso de uma ferramenta adequada para " + atual.getBlock().getName().getString()
                + " em " + alvo.toShortString() + ". Confira a mochila e os materiais."); }
            default -> {}
        }
        return Estado.TRABALHANDO;
    }
}
