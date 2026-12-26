package dev.marcos.bot;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Lavra por camadas com escada permanente na periferia interna. */
final class Escavar implements Trabalho {
    final BlockPos canto;
    final int fundo;
    private final Mochila bolsa;
    private final ServerLevel mundo;
    private final Mob corpo;
    private final Quebra quebra;
    private int y, quebrados, passos, inicioEscada;
    private BlockPos alvo;
    private final BitSet fechadas = new BitSet(256);
    private String motivo;
    private Estado voltando;
    private Caminho rota;
    private boolean entrou;
    private int navegando, semApoio, esperaChunk;
    private int melhorAltura = Integer.MIN_VALUE;
    private final Vedacao vedacao;
    private final Ponte obra;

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
        vedacao = new Vedacao(bolsa);
        obra = new Ponte(bolsa);
        y = mundo.getMaxY();
    }

    public String descricao() { return limites(canto) + " • Y " + y + " até " + fundo + " • " + quebrados + " blocos" + vedacao.status()+obra.status()+bolsa.pilar.status(); }
    public String bloqueio() { return motivo; }
    public void salvar(CompoundTag n) {
        n.putLong("chunk", canto.asLong());
        n.putInt("fundo", fundo);
        n.putInt("camada", y);
        n.putInt("blocos", quebrados);
        n.putLongArray("fechadas", fechadas.toLongArray());
        if (rota != null) {
            n.putLong("saidaPe", rota.saida.asLong());
            n.putInt("escada", inicioEscada);
        }
    }

    static Escavar restaurar(Mochila b, CompoundTag n) {
        var t = new Escavar(b, BlockPos.of(n.getLongOr("chunk", 0)), n.getIntOr("fundo", 0));
        t.y = n.getIntOr("camada", t.y);
        t.quebrados = n.getIntOr("blocos", 0);
        n.getLongArray("fechadas").ifPresent(dados -> t.fechadas.or(BitSet.valueOf(dados)));
        if (n.contains("saidaPe")) {
            t.rota = new Caminho(t.mundo, t.canto, BlockPos.of(n.getLongOr("saidaPe", 0)));
            t.inicioEscada = n.getIntOr("escada", 0);
        }
        return t;
    }

    public void cancelar() {
        obra.limpar();
        bolsa.pilar.interromper();
        vedacao.limpar();
        quebra.limpar();
        corpo.getNavigation().stop();
        navegando = 0;
    }
    public void retomar() {
        cancelar();
        passos = semApoio = esperaChunk = 0;
        alvo = null;
        voltando = null;
        entrou = false;
        melhorAltura=Integer.MAX_VALUE;
    }
    private Estado pausa(String texto) {
        motivo = texto;
        cancelar();
        return Estado.PAUSADO;
    }

    // 60 posições em espiral. Uma volta completa desce 60 blocos.
    private BlockPos borda(int numero, int h) {
        int i = Math.floorMod(numero, 60);
        return switch (i / 15) {
            case 0 -> canto.offset(i, h, 0);
            case 1 -> canto.offset(15, h, i-15);
            case 2 -> canto.offset(45-i, h, 15);
            default -> canto.offset(0, h, 60-i);
        };
    }

    private boolean degrau(BlockPos p) {
        int d = rota.saida.getY()-2-p.getY();
        return d >= 0 && p.equals(borda(inicioEscada+d, p.getY()));
    }

    private boolean entrada() {
        double melhor = Double.MAX_VALUE;
        var onde = corpo.blockPosition();
        for (int i=0; i<60; i++) {
            var b = borda(i, onde.getY());
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                var fora = b.relative(dir);
                if (contem(canto, fora)) continue;
                for (int dh=-6; dh<=6; dh++) {
                    var p = fora.offset(0, dh, 0);
                    double custo = p.distSqr(onde) + 3*dh*dh;
                    if (custo >= melhor || !Caminho.seguro(mundo,p)) continue;
                    if (contem(canto, onde) && !new Caminho(mundo,canto,p).voltarPossivel(onde,null)) continue;
                    melhor = custo;
                    rota = new Caminho(mundo,canto,p);
                    inicioEscada = i;
                }
            }
        }
        return rota != null;
    }

    private Estado voltar(Estado estado) {
        if (voltando==null) melhorAltura=Integer.MIN_VALUE;
        voltando = estado;
        if (corpo.getBlockY()>melhorAltura) {
            melhorAltura=corpo.getBlockY();
            passos=0;
        }
        var de = corpo.blockPosition();
        if (de.equals(rota.saida) && corpo.onGround()) {
            cancelar();
            return estado;
        }
        if (!Caminho.andar(corpo, rota.buscar(de, rota.saida, null), rota.saida))
            return pausa("Saída bloqueada. Restaure os degraus até " + rota.saida.toShortString() + ".");
        navegando = 45;
        return Estado.TRABALHANDO;
    }

    private boolean visivel(BlockPos p, BlockPos de, boolean aqui) {
        if (p.equals(de.below()) || (aqui && Caminho.apoia(corpo, p))) return false;
        var olho = aqui ? corpo.getEyePosition() : Vec3.atBottomCenterOf(de).add(0,corpo.getEyeHeight(),0);
        return Quebra.pontoDeCorte(mundo,corpo,p,olho) != null;
    }

    private Estado escolher(List<BlockPos> opcoes) {
        var de = corpo.blockPosition();
        opcoes.sort(Comparator.comparingDouble(p -> p.distSqr(de)));
        var mapa = rota.buscar(de,null,null);
        if (!mapa.containsKey(rota.saida)) return pausa("Sem caminho seguro de volta à borda. Confira a escada.");
        for (var p : opcoes) {
            if (visivel(p,de,true) && rota.voltarPossivel(de,p)) {
                alvo = p;
                return Estado.TRABALHANDO;
            }
        }
        // Planeja a caminhada até o primeiro ponto com visão e apoio. Nunca anda
        // na direção do bloco se o ponto de trabalho não estiver conectado à saída.
        for (var destino : mapa.keySet()) {
            if (destino.equals(de)) {
                var centro=Vec3.atBottomCenterOf(de);
                if (corpo.position().distanceToSqr(centro)>0.035) {
                    corpo.getMoveControl().setWantedPosition(centro.x,centro.y,centro.z,Bot.PASSO);
                    passos++;
                    return Estado.TRABALHANDO;
                }
                continue;
            }
            for (var p : opcoes) {
                if (destino.distSqr(p)>58 || !visivel(p,destino,false) || !rota.voltarPossivel(destino,p)) continue;
                if (Caminho.andar(corpo, mapa, destino)) {
                    navegando = 45;
                    return Estado.TRABALHANDO;
                }
            }
        }
        return null;
    }

    // Se houver um rio fora da seleção, use a própria parede da borda como dique.
    // O mesmo vale para o fundo. Nunca substitua o líquido de outra chunk.
    private boolean contencao(BlockPos p) {
        if (!bolsa.conterLiquidos) return false;
        for (var d:Direction.values()) {
            var v=p.relative(d);
            if ((!contem(canto,v) || v.getY()<fundo) && mundo.isLoaded(v) && !mundo.getFluidState(v).isEmpty())
                return true;
        }
        return false;
    }

    private Estado conter(List<BlockPos> liquidos) {
        quebra.limpar();
        if (!vedacao.conter(liquidos,rota,alvo)) return pausa(vedacao.erro());
        alvo=null;
        return Estado.TRABALHANDO;
    }

    public Estado tick() {
        // Após descarregar longe, a área pode ter saído da janela do corpo.
        // Leia só depois que a chunk e as bordas estiverem prontas.
        if (!bolsa.regioes.consultar(mundo,new net.minecraft.world.level.ChunkPos(canto.getX()>>4,canto.getZ()>>4))) {
            if (++esperaChunk>400) return pausa("Não consegui carregar a área da escavação.");
            return Estado.TRABALHANDO;
        }
        esperaChunk=0;
        if (bolsa.pilar.ativo()) {
            var estado=bolsa.pilar.tick(alvo);
            if (estado==Estado.PAUSADO) return pausa(bolsa.pilar.erro());
            if (estado!=null) return estado;
        }
        if (obra.ativa()) {
            if (!obra.viajar(alvo)) return pausa(obra.erro());
            return Estado.TRABALHANDO;
        }
        var de = corpo.blockPosition();
        if (passos > (entrou?800:3600)) return pausa("Caminho bloqueado. Confira os degraus e a entrada.");
        if (quebra.esperar()) return Estado.TRABALHANDO;
        if (vedacao.esperar()) return Estado.TRABALHANDO;
        if (navegando > 0 && !corpo.getNavigation().isDone() && --navegando > 0) {
            passos++;
            return Estado.TRABALHANDO;
        }
        if (navegando != 0 || !corpo.getNavigation().isDone()) cancelar();
        // No fim de um passo, o centro pode ultrapassar a quina com um pé
        // ainda apoiado. Recue para o centro do apoio antes de recalcular a rota.
        // Na primeira fração da descida o sinal de chão do tick anterior pode
        // ainda estar ativo. Espere a física assentar, sem quebrar no ar.
        if (entrou && (!corpo.onGround() || Math.abs(corpo.getY()-de.getY())>0.001 || !Caminho.seguro(mundo,de))) {
            quebra.limpar();
            if (++semApoio > 40) return pausa("Sem apoio firme em " + de.toShortString() + ".");
            if (!corpo.onGround() || Math.abs(corpo.getY()-de.getY())>0.001) return Estado.TRABALHANDO;
            cancelar();
            alvo=null;
            for (var vizinho:BlockPos.betweenClosed(de.offset(-1,0,-1),de.offset(1,0,1))) {
                if (!Caminho.apoia(corpo,vizinho.below()) || !Caminho.seguro(mundo,vizinho)) continue;
                corpo.getMoveControl().setWantedPosition(vizinho.getX()+0.5,de.getY(),vizinho.getZ()+0.5,Bot.PASSO);
                passos++;
                return Estado.TRABALHANDO;
            }
            return Estado.TRABALHANDO;
        }
        semApoio=0;
        if (alvo == null && voltando == null && y >= fundo) {
            var opcoes = new ArrayList<BlockPos>();
            var liquidos = new ArrayList<BlockPos>();
            for (int camada=0; camada<4 && y>=fundo; camada++) {
                for (int i=0; i<256; i++) {
                    if (fechadas.get(i)) continue;
                    var p = canto.offset(i&15,y,i>>4);
                    var b = mundo.getBlockState(p);
                    if (b.isAir()) continue;
                    if (bolsa.conterLiquidos && Vedacao.tapavel(bolsa,mundo,p)) { liquidos.add(p); continue; }
                    if (!b.getFluidState().isEmpty() || b.hasBlockEntity())
                        return pausa("Remova o líquido ou bloco especial em " + p.toShortString() + ".");
                    if (b.getDestroySpeed(mundo,p)<0) { fechadas.set(i); continue; }
                    if (!contencao(p) && (rota == null || !degrau(p))) opcoes.add(p);
                }
                if (!opcoes.isEmpty() || !liquidos.isEmpty()) break;
                y--;
            }
            if (opcoes.isEmpty() && liquidos.isEmpty()) return Estado.TRABALHANDO;
            if (!liquidos.isEmpty() && !Vedacao.temBlocos(bolsa))
                return pausa("Faltam blocos para conter água ou lava. Reponha pedra ou terra e continue.");
            if (!corpo.onGround()) { passos++; return Estado.TRABALHANDO; }
            if (rota == null && !entrada()) return pausa("Sem caminho seguro. Prepare um piso firme na borda da chunk.");
            if (!Caminho.seguro(mundo,rota.saida)) return pausa("Entrada obstruída em " + rota.saida.toShortString() + ".");
            opcoes.removeIf(this::degrau);

            if (!entrou && !contem(canto,de) && !de.equals(rota.saida)) {
                if (!Caminho.viajar(corpo,rota.saida,0)) return pausa("Sem caminho seguro até " + rota.saida.toShortString() + ".");
                navegando = 45;
                passos++;
                return Estado.TRABALHANDO;
            }
            entrou = true;
            if (!liquidos.isEmpty()) return conter(liquidos);
            if (opcoes.isEmpty()) { y--; return Estado.TRABALHANDO; }
            if (de.getY()<melhorAltura) {
                melhorAltura=de.getY();
                passos=0;
            }
            var decisao = escolher(opcoes);
            if (decisao != null) return decisao;
            // Copas ou paredes acima do alcance: desobstrua de baixo para cima,
            // sem avançar para a camada inferior do piso nem tocar fora da seleção.
            var baixos = new ArrayList<BlockPos>();
            for (int h=Math.min(y-1,de.getY()+5); h>=Math.max(fundo,de.getY()); h--) {
                for (int i=0;i<256;i++) {
                    var p=canto.offset(i&15,h,i>>4);
                    var b=mundo.getBlockState(p);
                    if (!fechadas.get(i) && !degrau(p) && !contencao(p) && !b.isAir() && !b.hasBlockEntity()
                            && b.getFluidState().isEmpty() && b.getDestroySpeed(mundo,p)>=0) baixos.add(p);
                }
            }
            if (!baixos.isEmpty()) {
                decisao = escolher(baixos);
                if (decisao != null) return decisao;
            }
            // Só construa quando nem um apoio existente nem o corte por baixo resolverem.
            // Evite ocupar a escada permanente, a borda externa e o fundo protegido.
            for (var p:opcoes.subList(0,Math.min(8,opcoes.size()))) {
                if (!bolsa.podeQuebrar(mundo,p) || !rota.voltarPossivel(de,p)) continue;
                if (obra.paraQuebrar(p,rota,v->contem(canto,v) && v.getY()>=fundo && !degrau(v)
                        && !contencao(v) && !v.equals(p))) {
                    if (obra.ativa() || bolsa.pilar.ativo()) alvo=p;
                    else navegando=45;
                    passos++;
                    return Estado.TRABALHANDO;
                }
                if (obra.erro()!=null) return pausa(obra.erro());
            }
            return pausa("Sem alcance ou caminho seguro até " + opcoes.getFirst().toShortString() + ". Prepare uma rampa.");
        }
        if (!corpo.onGround()) { quebra.limpar(); passos++; return Estado.TRABALHANDO; }
        if (voltando != null || y < fundo) return rota == null ? Estado.TERMINOU : voltar(voltando == null ? Estado.TERMINOU : voltando);

        var atual = mundo.getBlockState(alvo);
        if (atual.isAir()) { alvo = null; quebra.limpar(); return Estado.TRABALHANDO; }
        if (!contem(canto, alvo) || degrau(alvo) || alvo.getY() < fundo || !bolsa.podeQuebrar(mundo, alvo)
                || atual.hasBlockEntity() || !atual.getFluidState().isEmpty()) return pausa("Bloco protegido em " + alvo.toShortString());
        if (contencao(alvo)) { alvo=null; quebra.limpar(); return Estado.TRABALHANDO; }
        if (Caminho.apoia(corpo,alvo)) {
            cancelar();
            alvo=null;
            passos++;
            return Estado.TRABALHANDO;
        }
        if (bolsa.pilar.ativo() && !rota.voltarDoPilar(bolsa.pilar,alvo))
            return pausa("A saída do pilar foi bloqueada. Restaure o caminho até a borda.");
        if (!bolsa.pilar.ativo() && !rota.voltarPossivel(de,alvo)) {
            cancelar();
            alvo=null;
            passos++;
            return Estado.TRABALHANDO;
        }
        for (var jogador : mundo.players()) {
            if (!jogador.isSpectator() && jogador.blockPosition().below().equals(alvo))
                return pausa("Há um jogador em cima de " + alvo.toShortString() + ". Saia da área.");
        }
        var riscos=new ArrayList<BlockPos>();
        for (Direction dir : Direction.values()) {
            var lado=alvo.relative(dir);
            if (!mundo.isLoaded(lado)) return pausa("Carregue a área ao redor de " + alvo.toShortString() + ".");
            if (mundo.getFluidState(lado).isEmpty()) continue;
            // Líquido abaixo não sobe. A próxima camada será contida antes de pisar nela.
            if (dir==Direction.DOWN && bolsa.conterLiquidos && lado.getY()>=fundo) continue;
            if (!contem(canto,lado) || lado.getY()<fundo || !Vedacao.tapavel(bolsa,mundo,lado))
                return pausa("Há líquido protegido junto de " + alvo.toShortString() + ". Drene ou isole a área.");
            riscos.add(lado);
        }
        if (!riscos.isEmpty()) return conter(riscos);
        var mira = Quebra.pontoDeCorte(mundo, corpo, alvo);
        if (mira == null) { cancelar(); alvo=null; passos++; return Estado.TRABALHANDO; }
        switch (quebra.cortar(alvo, mira, true)) {
            case QUEBROU -> { bolsa.desmarcarPonte(alvo); bolsa.barreiras.remove(alvo); quebrados++; alvo = null; passos = 0; }
            case LOTADO -> { return bolsa.pilar.ativo()?pausa("Libere espaço na mochila para descer do pilar."):voltar(Estado.LOTADO); }
            case BLOQUEADO -> { return pausa("Proteção em " + alvo.toShortString() + "."); }
            case FERRAMENTA -> { return pausa("Preciso de uma ferramenta adequada para " + atual.getBlock().getName().getString()
                + " em " + alvo.toShortString() + ". Confira a mochila e os materiais."); }
            default -> {}
        }
        return Estado.TRABALHANDO;
    }
}
