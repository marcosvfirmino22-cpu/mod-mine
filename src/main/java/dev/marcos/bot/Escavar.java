package dev.marcos.bot;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Lavra por camadas com escada permanente na periferia interna. */
final class Escavar implements Trabalho {
    private static final int ABAIXO_DOS_PES=3;
    final BlockPos canto;
    final int fundo;
    private final Mochila bolsa;
    private final ServerLevel mundo;
    private final Mob corpo;
    private final Quebra quebra;
    private int y, quebrados, passos;
    private final EscadaLavra escada;
    private final MemoriaLavra memoria;
    private boolean migrarEntrada;
    private final Set<BlockPos> tentativasReparo=new HashSet<>();
    private int acertosDePosicao;
    private int esperaDegrau;
    private BlockPos degrauNovo, aproximandoDegrau, rumoEscada;
    private BlockPos alvo, tetoPonte;
    private final BitSet fechadas = new BitSet(256);
    // A zona isolada vale só para a passagem atual. Ao recarregar, faça
    // nova leitura desde a camada mais alta que ficou incompleta.
    private final BitSet isoladas=new BitSet(256);
    private int topoIsolado=Integer.MIN_VALUE, tentativasDique, estoqueAoAdiar;
    private String motivoLiquido, faltaDique;
    private String motivo;
    private Estado voltando;
    private Caminho rota;
    private boolean entrou;
    private int navegando, semApoio, esperaChunk;
    private int melhorAltura = Integer.MIN_VALUE;
    private final Vedacao vedacao;
    private final Ponte obra;
    private final Margem margem;
    private BlockPos abrindoPara,passarelaPara,focoMargem;
    private int aberturas;
    private final Set<BlockPos> margensVistas=new HashSet<>();
    private final Set<BlockPos> pontesTentadas=new HashSet<>();
    private boolean reverBarreiras;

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
        escada = new EscadaLavra(canto);
        memoria = new MemoriaLavra(canto,escada);
        this.fundo = fundo;
        corpo = bolsa.corpo;
        mundo = (ServerLevel) corpo.level();
        quebra = new Quebra(bolsa);
        vedacao = new Vedacao(bolsa);
        obra = new Ponte(bolsa);
        margem = new Margem(bolsa);
        recuperacao = new Recuperacao(bolsa);
        y = mundo.getMaxY();
    }

    private String alturaAtual() {
        if (y>=fundo && y<corpo.getBlockY()-ABAIXO_DOS_PES && voltando==null)
            return " • Descida a partir de Y "+corpo.getBlockY();
        return " • Y "+Math.max(y,fundo);
    }

    public String descricao() { return limites(canto) + alturaAtual() + " até " + fundo + " • " + quebrados + " blocos" + (pendentes.isEmpty()?"":" • Pendentes "+pendentes.size()) + (abrindoPara==null?"":" • Abrindo margem em "+abrindoPara.toShortString()) + (motivoLiquido==null || motivo!=null?"":" • Área adiada. "+motivoLiquido) + (adiados.isEmpty() || motivo!=null?"":" • Adiado. "+adiados.values().iterator().next())
        + memoria.status()+(rota==null?"":" • Saída "+rota.saida.toShortString())
        + (rumoEscada!=null?" • Indo à escada em "+rumoEscada.toShortString():"")
        + (esperaDegrau>0?" • Degrau em "+degrauNovo.toShortString():"")
        + recuperacao.status()+vedacao.status()+obra.status()+bolsa.pilar.status(); }
    public String bloqueio() { return motivo; }
    public void salvar(CompoundTag n) {
        n.putLong("chunk", canto.asLong());
        n.putInt("fundo", fundo);
        n.putInt("camada", Math.max(y,topoIsolado));
        n.putBoolean("lavraLocal",true);
        n.putInt("blocos", quebrados);
        n.putLongArray("pendentes",pendentes.stream().mapToLong(BlockPos::asLong).toArray());
        n.putLongArray("fechadas", isoladas.isEmpty()?fechadas.toLongArray():new long[0]);
        if (rota != null) {
            n.putLong("saidaPe", rota.saida.asLong());
            escada.salvar(n);
            memoria.salvar(n);
        }
    }

    static Escavar restaurar(Mochila b, CompoundTag n) {
        var t = new Escavar(b, BlockPos.of(n.getLongOr("chunk", 0)), n.getIntOr("fundo", 0));
        t.y = n.getIntOr("camada", t.y);
        t.reverBarreiras=true;
        t.quebrados = n.getIntOr("blocos", 0);
        n.getLongArray("fechadas").ifPresent(dados -> t.fechadas.or(BitSet.valueOf(dados)));
        for (long valor:n.getLongArray("pendentes").orElse(new long[0])) {
            var pos=BlockPos.of(valor);
            if (contem(t.canto,pos) && pos.getY()>=t.fundo && pos.getY()<=t.mundo.getMaxY()) t.pendentes.add(pos);
        }
        // Uma tarefa antiga pode ter salvo, por exemplo, Y 12 ainda na superfície.
        // Refaça a leitura de cima sem perder a escada, a carga ou os contadores.
        if (!n.getBooleanOr("lavraLocal",false) && t.y>=t.fundo && t.y<t.corpo.getBlockY()-ABAIXO_DOS_PES) {
            t.y=t.mundo.getMaxY();
            t.fechadas.clear();
        }
        if (n.contains("saidaPe")) {
            t.rota = new Caminho(t.mundo, t.canto, BlockPos.of(n.getLongOr("saidaPe", 0)));
            t.escada.restaurar(n,t.rota.saida,t.mundo.getMinY(),t.mundo.getMaxY());
            t.memoria.restaurar(n,t.mundo.getMinY(),t.mundo.getMaxY());
            t.migrarEntrada=t.memoria.entrada()==null && n.contains("lancesEscada");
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
    void depoisDaEntrega() {
        memoria.depoisDaEntrega();
    }

    public void retomar() {
        cancelar();
        reverBarreiras=true;
        reabrirIsoladas();
        motivo=null;
        abrindoPara=passarelaPara=focoMargem=null;
        pontesTentadas.clear();
        margensVistas.clear();
        novasRotas();
        revisando=avancou=false;
        recuperacao.limpar();
        voosTentados.clear();
        passos = semApoio = esperaChunk = 0;
        alvo = null;
        voltando = null;
        entrou = false;
        aproximandoDegrau=rumoEscada=null;
        tentativasReparo.clear();
        acertosDePosicao=0;
        if (memoria.retornando() || (memoria.entrada()!=null && !contem(canto,corpo.blockPosition()) && escada.indice(corpo.blockPosition())<0))
            memoria.depoisDaEntrega();
        melhorAltura=Integer.MAX_VALUE;
    }
    private Estado pausa(String texto) {
        motivo = texto;
        cancelar();
        return Estado.PAUSADO;
    }

    boolean degrau(BlockPos p) { return escada.reservado(p); }

    boolean naParede(BlockPos p) {
        int x=p.getX()-canto.getX(), z=p.getZ()-canto.getZ();
        return x==0 || x==15 || z==0 || z==15;
    }

    void protegerReparo(BlockPos p,boolean base) {
        escada.proteger(p,base);
        pendentes.remove(p);
    }

    boolean saidaValida(BlockPos p) {
        return escada.indice(p)>=0 && !p.equals(Caminho.evitar(corpo))
            && Caminho.seguro(mundo,p) && !mundo.getBlockState(p.below()).hasBlockEntity();
    }

    private void adotar(BlockPos p) {
        if (memoria.entrada()==null) {
            memoria.fixar(p);
            escada.iniciar(p,y);
        }
        usarSaida(p);
    }

    private void usarSaida(BlockPos p) {
        if (rota!=null && p.equals(rota.saida)) return;
        rota=new Caminho(mundo,canto,p);
        novasRotas();
        margensVistas.clear();
        pontesTentadas.clear();
        recuperacao.limpar();
    }

    // O mapa contém apenas destinos ligados por passos reversíveis. Mantenha
    // uma saída útil em vez de alternar entre vizinhas a cada bloco quebrado.
    private BlockPos escolherSaida(Map<BlockPos,BlockPos> mapa) {
        var de=corpo.blockPosition();
        int nivel=de.getY();
        var principal=memoria.entrada();
        if (principal!=null && mapa.containsKey(principal) && saidaValida(principal)) return principal;
        var antiga=rota==null?null:rota.saida;
        boolean valida=antiga!=null && mapa.containsKey(antiga) && saidaValida(antiga);
        if (valida && Math.abs(antiga.getY()-nivel)<=1) return antiga;
        BlockPos melhor=valida?antiga:null;
        double custo=valida ? antiga.distSqr(de)+3.0*Math.pow(antiga.getY()-nivel,2) : Double.MAX_VALUE;
        for (var p:mapa.keySet()) {
            if (!saidaValida(p)) continue;
            int dy=p.getY()-nivel;
            if (valida && Math.abs(dy)>=Math.abs(antiga.getY()-nivel)) continue;
            double valor=p.distSqr(de)+(dy>0?5.0:3.0)*dy*dy;
            if (valor<custo) { melhor=p; custo=valor; }
        }
        return melhor;
    }

    // Quando as duas margens estão separadas, use um destino próximo para
    // planejar o reparo. Ele não autoriza minerar antes de existir retorno.
    private boolean reserva() {
        var de=corpo.blockPosition();
        double custo=Double.MAX_VALUE;
        BlockPos destino=null;
        for (int i=0;i<60;i++) {
            var b=escada.borda(i,de.getY());
            for (var d:Direction.Plane.HORIZONTAL) {
                var fora=b.relative(d);
                if (contem(canto,fora)) continue;
                for (int h=-6;h<=24;h++) {
                    var p=fora.above(h);
                    double valor=p.distSqr(de)+3*h*h;
                    if (valor>=custo || !saidaValida(p)) continue;
                    custo=valor;
                    destino=p;
                }
            }
        }
        if (destino==null) return false;
        // A reserva é só um destino para a obra. Ainda não há acesso comprovado.
        usarSaida(destino);
        if (memoria.entrada()==null) escada.iniciar(destino,y);
        return true;
    }

    private Estado aproximarEntrada(BlockPos de) {
        // Fora da área após depósito ou /bot continuar, procure no chão do
        // próprio bot antes de tentar subir até a coordenada salva.
        var livre=new Caminho(mundo,null,null);
        var mapa=livre.buscar(de,null,Caminho.apoioPerigoso(corpo));
        var pe=escolherSaida(mapa);
        if (pe!=null) {
            adotar(pe);
            if (Caminho.andar(corpo,mapa,pe)) {
                navegando=45;
                passos++;
                return Estado.TRABALHANDO;
            }
        }
        if (rota==null || !saidaValida(rota.saida) || Math.abs(rota.saida.getY()-de.getY())>6) {
            if (!reserva() && (rota==null || !saidaValida(rota.saida)))
                return pausa("Não encontrei entrada seca na borda da chunk. Prepare um apoio.");
        }
        if (!Caminho.viajar(corpo,rota.saida,0))
            return pausa("Sem acesso à borda da chunk. Confira a passagem perto de "+rota.saida.toShortString()+".");
        navegando=45;
        passos++;
        return Estado.TRABALHANDO;
    }

    private void localizarEntradaAntiga() {
        migrarEntrada=false;
        var inicio=escada.inicioOriginal();
        if (inicio==null || inicio.getY()<fundo || !Caminho.seguro(mundo,inicio.above())
                || !Caminho.livre(mundo,inicio.above(3))) return;
        // Numa quina há duas faces externas. Prefira a que consta no salvamento.
        for (var d:Direction.Plane.HORIZONTAL) {
            var p=inicio.above(2).relative(d);
            if (p.equals(rota.saida) && saidaValida(p)) memoria.fixar(p);
        }
        for (var d:Direction.Plane.HORIZONTAL) {
            var p=inicio.above(2).relative(d);
            if (saidaValida(p)) memoria.fixar(p);
        }
        if (memoria.entrada()!=null) {
            protegerReparo(inicio,false);
            if (!contem(canto,corpo.blockPosition())) memoria.depoisDaEntrega();
        }
    }

    private void confirmarEscada(Map<BlockPos,BlockPos> mapa,BlockPos de) {
        // Não confunda uma reserva da espiral no subsolo com um degrau já usado.
        for (int h=de.getY()-1;h>=Math.max(fundo,de.getY()-ABAIXO_DOS_PES);h--) {
            var p=escada.piso(h);
            if (p!=null && mapa.containsKey(p.above()) && !mundo.getBlockState(p).hasBlockEntity())
                protegerReparo(p,false);
        }
    }

    private Estado manterRota(BlockPos de) {
        var principal=memoria.entrada();
        if (memoria.retornando() && !de.equals(principal) && !memoria.naTrilha(de)) {
            if (saidaValida(principal) && memoria.insistir(de) && Caminho.viajar(corpo,principal,0)) {
                navegando=45;
                passos++;
                return Estado.TRABALHANDO;
            }
            // Entrada ocupada ou sem ligação com o baú. Mantenha o endereço
            // para a próxima tentativa e permita a busca de outra borda agora.
            memoria.concluirVolta();
        }
        if (de.equals(principal)) {
            entrou=true;
            if (saidaValida(principal)) usarSaida(principal);
        }
        if (contem(canto,de) || escada.indice(de)>=0) {
            var reparo=repararEscada(de);
            if (reparo!=null) return reparo;
        }
        if (memoria.retornando()) {
            if (memoria.insistir(de) && memoria.refazer(corpo)) {
                navegando=45;
                passos++;
                return Estado.TRABALHANDO;
            }
            memoria.concluirVolta();
        }
        return null;
    }

    // Tente restaurar o apoio na própria posição antes de projetar uma
    // passagem nova. A simulação não autoriza colocar um bloco de longe.
    private Estado repararEscada(BlockPos de) {
        if (escada.confirmados().isEmpty()) return null;
        Map<BlockPos,BlockPos> mapa=null;
        for (var p:escada.confirmados()) {
            if (p.getY()<fundo || p.getY()<de.getY()-ABAIXO_DOS_PES || p.getY()>de.getY()+2
                    || !mundo.isLoaded(p) || !mundo.getBlockState(p).isAir()
                    || isoladas.get(indice(p)) || contencao(p) || !obra.degrauLivre(p)
                    || !Caminho.livre(mundo,p.above(3)) || !Vedacao.vizinhos(mundo,p).isEmpty()
                    || !mundo.getEntities(corpo,new net.minecraft.world.phys.AABB(p).expandTowards(0,2,0)).isEmpty()) continue;
            if (mapa==null) {
                if (Ponte.blocos(bolsa,false)==0) return null;
                mapa=rota.buscar(de,null,Caminho.apoioPerigoso(corpo));
            }
            if (mapa.containsKey(p.below())) continue;
            // O reparo não pode fechar uma ligação existente, inclusive um
            // corredor por baixo da escada ou o espaço para saltar na volta.
            if (mapa.containsKey(rota.saida)
                    && !rota.retornoComDique(Caminho.apoioPerigoso(corpo),Set.of(p)).contains(de)) continue;
            if (obra.descerDegrau(p)) {
                acertosDePosicao=0;
                tentativasReparo.remove(p);
                degrauNovo=p;
                esperaDegrau=6;
                novasRotas();
                recuperacao.limpar();
                return Estado.TRABALHANDO;
            }
            if (centralizarParaDegrau(de,p)) return Estado.TRABALHANDO;
            if (tentativasReparo.contains(p)) continue;
            for (var apoio:mapa.keySet()) {
                if (apoio.equals(de) || apoio.distSqr(p)>25 || apoio.equals(Caminho.evitar(corpo))) continue;
                var olho=Vec3.atBottomCenterOf(apoio).add(0,corpo.getEyeHeight(),0);
                if (Vedacao.mirar(bolsa,p,olho)==null || !Caminho.andar(corpo,mapa,apoio)) continue;
                tentativasReparo.add(p);
                navegando=45;
                passos++;
                return Estado.TRABALHANDO;
            }
        }
        return null;
    }

    // Na chegada à quina o raio calculado no centro pode não coincidir com o
    // dos olhos. Mova o corpo antes de tentar a colocação de novo.
    private boolean centralizarParaDegrau(BlockPos de,BlockPos p) {
        var centro=Vec3.atBottomCenterOf(de);
        if (acertosDePosicao>=10 || corpo.position().distanceToSqr(centro)<0.005
                || Vedacao.mirar(bolsa,p,centro.add(0,corpo.getEyeHeight(),0))==null) return false;
        corpo.getMoveControl().setWantedPosition(centro.x,centro.y,centro.z,Bot.PASSO*0.5);
        acertosDePosicao++;
        passos++;
        return true;
    }

    private boolean completarDegrau(int h,Map<BlockPos,BlockPos> mapa) {
        if (h<=fundo || revisando || voltando!=null || corpo.getBlockY()<h+1) return false;
        var p=escada.piso(h);
        if (p==null || fechadas.get(indice(p)) || isoladas.get(indice(p))
                || !mundo.getBlockState(p).isAir() || !Caminho.livre(mundo,p.above(3))
                || contencao(p) || !Vedacao.vizinhos(mundo,p).isEmpty()
                || !mapa.containsKey(rota.saida) || Ponte.blocos(bolsa,false)==0) return false;
        // Só estenda um trecho conectado. Nunca suba para completar
        // uma escada antiga, nem coloque blocos soltos no fundo de uma caverna.
        for (var d:Direction.Plane.HORIZONTAL) {
            var acima=p.relative(d).above(2);
            if (!mapa.containsKey(acima) || (!acima.equals(rota.saida) && !degrau(acima.below()))) continue;
            if (!rota.retornoComDique(null,Set.of(p)).contains(corpo.blockPosition())) return false;
            if (!obra.descerDegrau(p)) {
                // Um único deslocamento curto, apenas para baixo ou no mesmo piso.
                if (p.equals(aproximandoDegrau) || corpo.getBlockY()<acima.getY()
                        || corpo.blockPosition().equals(acima) || corpo.blockPosition().distSqr(acima)>36) continue;
                var olho=Vec3.atBottomCenterOf(acima).add(0,corpo.getEyeHeight(),0);
                if (Vedacao.mirar(bolsa,p,olho)==null || !Caminho.andar(corpo,mapa,acima)) continue;
                aproximandoDegrau=p;
                navegando=45;
                passos++;
                return true;
            }
            protegerReparo(p,false);
            degrauNovo=p;
            esperaDegrau=6;
            novasRotas();
            return true;
        }
        return false;
    }

    private Estado voltar(Estado estado) {
        if (voltando==null) melhorAltura=Integer.MIN_VALUE;
        voltando = estado;
        if (corpo.getBlockY()>melhorAltura) {
            melhorAltura=corpo.getBlockY();
            passos=0;
        }
        var de = corpo.blockPosition();
        var mapa=rota.buscar(de,null,Caminho.apoioPerigoso(corpo));
        var saida=escolherSaida(mapa);
        if (saida==null) return semRetorno(mapa);
        adotar(saida);
        recuperacao.limpar();
        mapa=memoria.preferirSubida(corpo,mapa,saida);
        if (estado==Estado.LOTADO) memoria.guardarSaida(de,saida,mapa);
        if (de.equals(rota.saida) && corpo.onGround()) {
            cancelar();
            return estado;
        }
        if (!Caminho.andar(corpo,mapa,rota.saida)) {
            // A navegação recusou o primeiro passo. Procure outra ligação
            // que dispense esse apoio, mesmo com um mapa ainda conectado.
            var passo=rota.saida;
            while (!mapa.get(passo).equals(de)) passo=mapa.get(passo);
            var desvio=rota.buscar(de,null,passo.below());
            if (!desvio.containsKey(rota.saida)) return semRetorno(desvio);
            if (!Caminho.andar(corpo,desvio,rota.saida)) {
                if (bolsa.bot!=null && voosTentados.add(rota.saida)
                        && bolsa.bot.recuperar(this,rota.saida,Set.of(rota.saida))) return Estado.TRABALHANDO;
                return pausa("Saída bloqueada. Confira a passagem até "+rota.saida.toShortString()+".");
            }
        }
        navegando = 45;
        return Estado.TRABALHANDO;
    }

    // Teste a face realmente visível. Só depois de esgotar posições normais
    // experimente pontos laterais dentro da mesma casa de apoio.
    private static final double[][] ANGULOS={{0,0},{.24,0},{-.24,0},{0,.24},{0,-.24},
            {.23,.23},{-.23,.23},{.23,-.23},{-.23,-.23}};
    private record Tentativa(BlockPos bloco,BlockPos pes,int angulo) {}
    private final Set<Tentativa> falharam=new HashSet<>();
    private Tentativa aproximacao;
    private int ajustes;
    private final Set<BlockPos> obrasFalhas=new HashSet<>();
    private final Set<BlockPos> examinados=new HashSet<>();
    private final Set<BlockPos> pendentes=new LinkedHashSet<>();
    private boolean revisando, avancou;
    private String falta;
    private final Recuperacao recuperacao;
    private final Set<BlockPos> voosTentados=new HashSet<>();
    private final Map<BlockPos,String> adiados=new LinkedHashMap<>();

    private void novasRotas() {
        falharam.clear();
        examinados.clear();
        obrasFalhas.clear();
        aproximacao=null;
        ajustes=0;
        falta=null;
    }
    private void desistirDaPosicao() {
        if (aproximacao!=null) falharam.add(aproximacao);
        aproximacao=null;
        ajustes=0;
        corpo.getNavigation().stop();
        navegando=0;
    }
    private Vec3 ponto(BlockPos pes,int i) {
        return Vec3.atBottomCenterOf(pes).add(ANGULOS[i][0],0,ANGULOS[i][1]);
    }
    private Vec3 mirar(BlockPos bloco,Vec3 olho) {
        return Quebra.miraDeEscavacao(mundo,corpo,bloco,olho);
    }
    private boolean ajustar() {
        var t=aproximacao;
        var de=corpo.blockPosition();
        if (!mundo.isLoaded(t.bloco) || mundo.getBlockState(t.bloco).isAir() || ++ajustes>60) {
            desistirDaPosicao();
            return false;
        }
        if (!de.equals(t.pes) && ajustes<6) {
            // Caminho.andar percorre até oito casas por trecho. Recalcule o
            // próximo trecho sem marcar o destino distante como inalcançável.
            var mapa=rota.buscar(de,null,null);
            if (mapa.containsKey(rota.saida) && Caminho.andar(corpo,mapa,t.pes)) {
                navegando=45;
                passos++;
                return true;
            }
        }
        if (de.equals(t.pes)) {
            if (!Caminho.apoia(corpo,t.bloco) && mirar(t.bloco,corpo.getEyePosition())!=null
                    && retornoAposCorte(de,t.bloco,false)) {
                alvo=t.bloco;
                aproximacao=null;
                ajustes=0;
                return true;
            }
            var fim=ponto(t.pes,t.angulo);
            if (ajustes<14 && corpo.position().distanceToSqr(fim)>0.0025) {
                corpo.getMoveControl().setWantedPosition(fim.x,fim.y,fim.z,Bot.PASSO);
                passos++;
                return true;
            }
        }
        desistirDaPosicao();
        return false;
    }

    // Se o alvo for o próprio apoio que liga à saída antiga, simule a
    // retirada e procure uma segunda saída antes de desistir da quebra.
    private boolean retornoAposCorte(BlockPos pes,BlockPos bloco,boolean confirmar) {
        var mapa=rota.buscar(pes,rota.saida,bloco);
        if (mapa.containsKey(rota.saida) && saidaValida(rota.saida)) return true;
        var outra=escolherSaida(mapa);
        if (outra==null) return false;
        if (confirmar) adotar(outra);
        return !degrau(bloco);
    }

    private Estado escolher(List<BlockPos> opcoes,Map<BlockPos,BlockPos> mapa) {
        var de=corpo.blockPosition();
        opcoes.sort(Comparator.comparingDouble(p -> p.distSqr(de)));
        for (var p:opcoes) {
            if (!Caminho.apoia(corpo,p) && mirar(p,corpo.getEyePosition())!=null && retornoAposCorte(de,p,false)) {
                alvo=p;
                return Estado.TRABALHANDO;
            }
        }
        // Fora da faixa vertical nem uma mudança lateral cria alcance.
        int minimo=opcoes.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        int maximo=opcoes.stream().mapToInt(BlockPos::getY).max().orElseThrow();
        for (int i=0;i<ANGULOS.length;i++) {
            for (var destino:mapa.keySet()) {
                if (destino.getY()+7<minimo || destino.getY()-4>maximo || destino.equals(Caminho.evitar(corpo))) continue;
                var fim=ponto(destino,i);
                if (destino.equals(de) && corpo.position().distanceToSqr(fim)<0.0025) continue;
                var olho=fim.add(0,corpo.getEyeHeight(),0);
                for (var p:opcoes) {
                    if (destino.distSqr(p)>58 || p.equals(destino.below())
                            || olho.distanceToSqr(Vec3.atCenterOf(p))>31) continue;
                    var tentativa=new Tentativa(p,destino,i);
                    if (falharam.contains(tentativa) || mirar(p,olho)==null || !retornoAposCorte(destino,p,false)) continue;
                    if (destino.equals(de)) {
                        aproximacao=tentativa;
                        if (ajustar()) return Estado.TRABALHANDO;
                    } else if (Caminho.andar(corpo,mapa,destino)) {
                        aproximacao=tentativa;
                        navegando=45;
                        return Estado.TRABALHANDO;
                    }
                }
            }
        }
        return null;
    }

    // Um alvo temporariamente indisponível protege sua coluna até a revisão.
    private Estado adiar(String causa) {
        if (abrindoPara!=null) return isolar(List.of(abrindoPara),causa);
        if (bolsa.pilar.ativo()) return pausa(causa);
        pendentes.add(alvo);
        adiados.put(alvo,causa);
        isoladas.set(indice(alvo));
        topoIsolado=Math.max(topoIsolado,Math.max(y,alvo.getY()));
        cancelar();
        alvo=null;
        novasRotas();
        return Estado.TRABALHANDO;
    }

    private Estado isolar(List<BlockPos> liquidos,String causa) {
        cancelar();
        alvo=abrindoPara=passarelaPara=focoMargem=null;
        novasRotas();
        motivoLiquido=causa;
        estoqueAoAdiar=Ponte.blocos(bolsa,false);
        for (var p:liquidos) {
            pendentes.add(p);
            topoIsolado=Math.max(topoIsolado,Math.max(y,p.getY()));
            // Preserve a janela, o dique e o terreno debaixo deles.
            for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) {
                var v=p.offset(dx,0,dz);
                if (contem(canto,v)) isoladas.set(indice(v));
            }
        }
        return Estado.TRABALHANDO;
    }

    private int indice(BlockPos p) {
        return (p.getX()-canto.getX())+16*(p.getZ()-canto.getZ());
    }

    private void reabrirIsoladas() {
        if (!isoladas.isEmpty()) {
            y=Math.max(y,topoIsolado);
            fechadas.clear();
            isoladas.clear();
            topoIsolado=Integer.MIN_VALUE;
        }
        adiados.clear();
        motivoLiquido=faltaDique=null;
        tentativasDique=0;
        focoMargem=null;
    }

    private Estado revisar(int limite) {
        pendentes.removeIf(p->p.getY()>=limite && (mundo.getBlockState(p).isAir()
            || (mundo.getFluidState(p).isEmpty() && (contencao(p) || degrau(p)))));
        var primeiro=pendentes.stream().filter(p->p.getY()>=limite)
            .max(Comparator.comparingInt(BlockPos::getY)).orElse(null);
        if (primeiro==null && isoladas.isEmpty()) {
            revisando=false;
            return Estado.TRABALHANDO;
        }
        if (primeiro!=null) y=primeiro.getY();
        // As colunas fechadas por rocha matriz abaixo não ocultam blocos acima.
        fechadas.clear();
        if (revisando && !avancou && primeiro!=null) {
            if (motivoLiquido!=null) return pausa(motivoLiquido);
            if (!adiados.isEmpty()) return pausa(adiados.values().iterator().next());
            String causa=falta!=null ? falta : "Sem visão ou apoio com caminho de volta. Prepare uma rampa.";
            String total=pendentes.size()==1?"1 bloco pendente":pendentes.size()+" blocos pendentes";
            return pausa(total+". Confira "+primeiro.toShortString()+". "+causa);
        }
        reabrirIsoladas();
        novasRotas();
        revisando=true;
        avancou=false;
        passos=0;
        return Estado.TRABALHANDO;
    }

    private Estado semRetorno(Map<BlockPos,BlockPos> mapa) {
        var perto=escolherSaida(mapa);
        if (perto!=null && !perto.equals(rota.saida)) {
            adotar(perto);
            return Estado.TRABALHANDO;
        }
        // Não troque o destino da obra a cada degrau quando já existe um
        // plano válido. Uma alteração real da saída ainda exige nova leitura.
        if ((!saidaValida(rota.saida) || (!rota.saida.equals(memoria.entrada()) && !recuperacao.reconstruindo()
                && Math.abs(rota.saida.getY()-corpo.getBlockY())>6))
                && !reserva() && !saidaValida(rota.saida))
            return pausa("Entrada obstruída. Prepare uma saída seca na borda da chunk.");
        var outra=rota.buscar(rota.saida,null,Caminho.apoioPerigoso(corpo));
        var acao=recuperacao.resolver(this,rota,mapa,outra.keySet(),
            p->contem(canto,p) && p.getY()>=fundo && !isoladas.get(indice(p)) && !contencao(p)
                && !(escada.pisavel(p.below()) && Caminho.piso(mundo,p.below()))
                && !(escada.pisavel(p.below(2)) && Caminho.piso(mundo,p.below(2))),obra);
        if (acao!=Recuperacao.Acao.FALHOU) {
            if (acao==Recuperacao.Acao.ANDANDO) { navegando=45; passos++; }
            novasRotas();
            return Estado.TRABALHANDO;
        }
        String detalhe=recuperacao.motivo();
        if (detalhe==null) detalhe=bolsa.bot!=null && !bolsa.bot.vooHabilitado()
            ? "Voo automático desligado. Confira a escada." : "Sem passagem ou pouso seguro. Confira a escada.";
        return pausa("Sem caminho seguro de volta à borda em "+rota.saida.toShortString()+". "+detalhe);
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

    private boolean autorizada(BlockPos p) {
        return contem(canto,p) && p.getY()>=fundo && p.getY()<=mundo.getMaxY()
            && !degrau(p) && !contencao(p)
            && !fechadas.get(indice(p)) && !isoladas.get(indice(p));
    }

    // Uma tarefa salva pode já ter passado pela altura de uma tampa.
    // Releia a faixa de trabalho uma vez. Não persiga diques de outras obras.
    private void reverBarreiras() {
        reverBarreiras=false;
        if (!bolsa.conterLiquidos) return;
        int topo=y;
        for (var e:bolsa.barreiras.entrySet()) {
            var p=e.getKey();
            if (!contem(canto,p) || p.getY()<Math.max(fundo,y) || p.getY()>y+ABAIXO_DOS_PES
                    || degrau(p) || !Mochila.mesmoMaterial(mundo,p,e.getValue()) || contencao(p)) continue;
            topo=Math.max(topo,p.getY());
            fechadas.clear(indice(p));
        }
        if (topo>y) {
            y=topo;
            fechadas.clear();
        }
    }

    private void registrarVedacao(BlockPos p) {
        // A malha de apoios e as faces visíveis podem ter mudado.
        passos=0;
        avancou=true;
        margensVistas.clear();
        pontesTentadas.clear();
        novasRotas();
        if (p.getY()>y && !degrau(p) && !contencao(p)) pendentes.add(p);
    }

    // Coloque uma peça por vez e recalcule o conjunto após cada movimento.
    // A rota prevista precisa existir sem a janela e com o dique inteiro.
    private boolean construirDique(BlockPos liquido,Map<BlockPos,BlockPos> mapa) {
        var de=corpo.blockPosition();
        for (var dir:Direction.Plane.HORIZONTAL) {
            var janela=liquido.relative(dir);
            var faltam=margem.lacunas(janela,liquido,this::autorizada);
            if (faltam.isEmpty()) continue;
            if (Ponte.blocos(bolsa,false)<=faltam.size()) {
                faltaDique="Preciso de "+(faltam.size()+1)+" blocos para a barreira e a vedação em "
                    +liquido.toShortString()+". Reponha pedra ou terra.";
                continue;
            }
            var seguros=rota.retornoComDique(janela,faltam);
            if (seguros.contains(de)) for (var p:faltam) {
                if (!vedacao.erguer(p)) continue;
                tentativasDique=0;
                faltaDique=null;
                // O dique ainda está em construção. Só a vedação da fonte
                // conta como avanço para a revisão das áreas adiadas.
                passos=0;
                margensVistas.clear();
                pontesTentadas.clear();
                novasRotas();
                return true;
            }
            if (tentativasDique>=12) continue;
            for (var pes:mapa.keySet()) {
                if (pes.equals(de) || !seguros.contains(pes) || pes.distSqr(janela)>81) continue;
                var olho=Vec3.atBottomCenterOf(pes).add(0,corpo.getEyeHeight(),0);
                for (var p:faltam) {
                    if (Vedacao.mirar(bolsa,p,olho)==null || !Caminho.andar(corpo,mapa,pes)) continue;
                    tentativasDique++;
                    navegando=45;
                    return true;
                }
            }
        }
        return false;
    }

    private Estado abrirMargem(List<BlockPos> liquidos) {
        var de=corpo.blockPosition();
        var mapa=rota.buscar(de,null,Caminho.apoioPerigoso(corpo));
        if (!mapa.containsKey(rota.saida)) return semRetorno(mapa);
        // Trabalhe primeiro nas fontes próximas. Reavalie o nível após cada corte.
        var fila=new ArrayList<>(liquidos);
        fila.removeIf(p->!contem(canto,p) || p.getY()<fundo || !Vedacao.tapavel(bolsa,mundo,p)
            || !mundo.getEntities(corpo,new net.minecraft.world.phys.AABB(p)).isEmpty());
        fila.sort(Comparator.<BlockPos>comparingInt(p->mundo.getFluidState(p).isSource()?0:1)
            .thenComparingDouble(p->p.distSqr(de)));
        if (fila.isEmpty()) return isolar(liquidos,vedacao.erro());
        if (!fila.contains(focoMargem)) {
            focoMargem=fila.getFirst();
            aberturas=tentativasDique=0;
            faltaDique=null;
            pontesTentadas.clear();
            margensVistas.clear();
        }
        if (aberturas>=16) return isolar(liquidos,"Não consegui expor "+focoMargem.toShortString()+" sem abrir outra passagem.");
        // Limite o custo por tick quando a camada contém muitas fontes.
        int consultas=0;
        for (var liquido:fila) {
            if (margensVistas.contains(liquido)) continue;
            if (++consultas>4) return Estado.TRABALHANDO;
            var secos=new ArrayList<BlockPos>();
            var laterais=new ArrayList<BlockPos>();
            for (var p:margem.obstrucoes(liquido,mapa.keySet())) {
                if (!autorizada(p) || !margem.podeAbrir(p,liquido)) continue;
                if (p.getY()==liquido.getY() && p.distManhattan(liquido)==1) laterais.add(p);
                else secos.add(p);
            }
            for (var grupo:List.of(secos,laterais)) {
                if (grupo.isEmpty()) continue;
                var decisao=escolher(grupo,mapa);
                if (decisao!=null) {
                    abrindoPara=liquido;
                    return decisao;
                }
            }
            if (construirDique(liquido,mapa)) return Estado.TRABALHANDO;
            margensVistas.add(liquido);
        }
        // A margem pode estar do outro lado de um vão. Reserve o bloco da
        // vedação e construa apenas no ar, sem usar o líquido como piso.
        if (Ponte.blocos(bolsa,false)>1) {
            int lote=0;
            for (var p:fila) {
                if (pontesTentadas.contains(p)) continue;
                if (++lote>3) return Estado.TRABALHANDO;
                pontesTentadas.add(p);
                if (obra.paraConter(p,rota,v->autorizada(v) && !espacoDaEscada(v))) {
                    passarelaPara=p;
                    return Estado.TRABALHANDO;
                }
                obra.limpar();
            }
        }
        return isolar(liquidos,faltaDique!=null?faltaDique:"Não há abertura segura para o líquido em "+fila.getFirst().toShortString()
            +". Confira o apoio acima e as paredes que seguram o fluxo.");
    }

    // Última tentativa de aproximação. O pouso precisa servir para a ação
    // e continuar ligado à saída a pé, mesmo depois de retirar o alvo.
    private boolean aproximarPorVoo(List<BlockPos> alvos,Map<BlockPos,BlockPos> mapa,boolean liquido) {
        var bot=bolsa.bot;
        if (bot==null || !bot.podeRecuperar(this) || bot.aguardandoVoo()) return false;
        var de=corpo.blockPosition();
        var pousos=new HashSet<BlockPos>();
        var candidatos=new HashSet<BlockPos>();
        for (var p:alvos) {
            if (voosTentados.contains(p) || !bolsa.podeQuebrar(mundo,p)) continue;
            if (liquido && (!Vedacao.tapavel(bolsa,mundo,p) || !Vedacao.temBlocos(bolsa)
                    || !mundo.getEntities(corpo,new net.minecraft.world.phys.AABB(p)).isEmpty())) continue;
            candidatos.add(p);
            if (candidatos.size()==8) break;
        }
        if (candidatos.isEmpty()) return false;
        for (var pes:mapa.keySet()) {
            if (pes.equals(de) || !contem(canto,pes)) continue;
            var olho=Vec3.atBottomCenterOf(pes).add(0,corpo.getEyeHeight(),0);
            for (var p:candidatos) {
                if (pes.distSqr(p)>58 || pes.below().equals(p)) continue;
                if (liquido ? Vedacao.mirar(bolsa,p,olho)==null : mirar(p,olho)==null) continue;
                if (!rota.voltarPossivel(pes,p)) continue;
                pousos.add(pes);
                break;
            }
            if (pousos.size()==16) break;
        }
        if (pousos.isEmpty() || !bot.recuperar(this,rota.saida,pousos)) return false;
        voosTentados.addAll(candidatos);
        novasRotas();
        margensVistas.clear();
        return true;
    }

    private Estado conter(List<BlockPos> liquidos) {
        quebra.limpar();
        var retirar=alvo;
        alvo=null;
        abrindoPara=null;
        if (!vedacao.conter(liquidos,rota,retirar)) {
            if (vedacao.semAcesso()) return abrirMargem(liquidos);
            var mapa=rota.buscar(corpo.blockPosition(),null,Caminho.apoioPerigoso(corpo));
            if (!mapa.containsKey(rota.saida)) return semRetorno(mapa);
            if (aproximarPorVoo(liquidos,mapa,true)) return Estado.TRABALHANDO;
            return isolar(liquidos,vedacao.erro());
        }
        if (vedacao.vedado()!=null) registrarVedacao(vedacao.vedado());
        if (focoMargem!=null && mundo.getFluidState(focoMargem).isEmpty()) focoMargem=null;
        return Estado.TRABALHANDO;
    }

    private static boolean planta(BlockState b) {
        return b.is(Blocks.BIG_DRIPLEAF) || b.is(Blocks.BIG_DRIPLEAF_STEM) || b.is(Blocks.SMALL_DRIPLEAF);
    }

    private String protegido(BlockPos p,BlockState b) {
        String qual=b.getBlock().getName().getString()+" ("+BuiltInRegistries.BLOCK.getKey(b.getBlock())+") em "+p.toShortString()+".";
        if (b.hasBlockEntity() || b.getFluidState().isEmpty()) return "Bloco protegido • "+qual;
        if (!bolsa.conterLiquidos) return "Contenção desligada • "+qual+" Ative Conter líquidos.";
        return "Líquido ou bloco encharcado protegido • "+qual;
    }

    // Não consulte o conteúdo de outra camada até alcançar um piso mais baixo.
    // A altura da superfície permite descartar colunas vazias sem ler o subsolo.
    private Estado descerFrente(BlockPos de,int limite) {
        if (pendentes.stream().anyMatch(p->p.getY()>=limite) || !isoladas.isEmpty()) return revisar(limite);
        revisando=false;
        if (!corpo.onGround()) { passos++; return Estado.TRABALHANDO; }
        if (!entrou && !contem(canto,de) && escada.indice(de)<0) return aproximarEntrada(de);
        boolean resta=!pendentes.isEmpty();
        for (int i=0;i<256 && !resta;i++) {
            if (fechadas.get(i)) continue;
            int topo=mundo.getHeight(Heightmap.Types.WORLD_SURFACE,canto.getX()+(i&15),canto.getZ()+(i>>4))-1;
            if (topo<fundo) continue;
            // O ponto mais alto pode ser uma construção suspensa. Para decidir se
            // ainda precisamos descer, confira apenas o piso sob os pés do último
            // passo possível. Nunca escolha esse piso como alvo daqui de cima.
            if (topo>=limite-1) {
                var piso=mundo.getBlockState(canto.offset(i&15,limite-1,i>>4));
                if (piso.is(Blocks.BEDROCK) || (fundo==limite-1 && piso.isAir())) continue;
            }
            resta=true;
        }
        if (!resta) return rota==null ? Estado.TERMINOU : voltar(Estado.TERMINOU);
        var rede=rota!=null ? rota : new Caminho(mundo,canto,null);
        var mapa=rede.buscar(de,null,Caminho.apoioPerigoso(corpo));
        var saida=escolherSaida(mapa);
        if (saida==null) {
            if (rota==null && !reserva()) return pausa("Sem caminho seguro até a borda. Confira a entrada.");
            return semRetorno(mapa);
        }
        adotar(saida);
        entrou=true;
        confirmarEscada(mapa,de);
        var descida=descerUmNivel(de,mapa,true);
        if (descida!=null) return descida;
        return pausa("Sem descida segura a partir de "+de.toShortString()+". Preciso de uma face de apoio seca e espaço para voltar.");
    }

    private boolean irParaEscada(BlockPos pes,Map<BlockPos,BlockPos> mapa) {
        if (pes==null || !Caminho.andar(corpo,mapa,pes)) return false;
        rumoEscada=pes;
        navegando=45;
        passos++;
        return true;
    }

    // Também consulte a escada antes de projetar uma ponte para um alvo abaixo.
    // Quando ainda há alvos na camada, um vão real pode exigir uma ponte depois.
    private Estado descerUmNivel(BlockPos de,Map<BlockPos,BlockPos> mapa,boolean obrigatorio) {
        // O primeiro nível inferior da malha sempre está a um degrau.
        // A faixa de entrada também serve para caminhar, nunca para construir.
        var preferido=memoria.degrauPrincipal(corpo,mapa,de.getY()-1);
        if (irParaEscada(preferido,mapa)) return Estado.TRABALHANDO;
        var proximo=mapa.keySet().stream().filter(p->p.getY()==de.getY()-1
                && (contem(canto,p) || saidaValida(p)) && !p.equals(Caminho.evitar(corpo)))
            .min(Comparator.comparingInt((BlockPos p)->escada.pisavel(p.below())?0:contem(canto,p)?1:2)
                .thenComparingDouble(de::distSqr)).orElse(null);
        if (irParaEscada(proximo,mapa)) return Estado.TRABALHANDO;
        if (completarDegrau(de.getY()-2,mapa)) return Estado.TRABALHANDO;
        return estenderDescida(de,mapa,obrigatorio);
    }

    // A espiral pode terminar numa quina ou atravessar uma caverna.
    // Procure um degrau lateral conectado, com espaço para subir de volta.
    private Estado estenderDescida(BlockPos de,Map<BlockPos,BlockPos> mapa,boolean obrigatorio) {
        // A navegação percorre até oito casas por vez. Essa distância não é
        // o raio da busca. O último degrau pode ficar na parede oposta.
        var principal=memoria.degrauPrincipal(corpo,mapa,de.getY());
        var apoios=mapa.keySet().stream().filter(p->p.getY()==de.getY()
            && !mundo.getBlockState(p.below()).hasBlockEntity())
            .sorted(Comparator.comparingInt((BlockPos p)->p.equals(principal)?0:escada.pisavel(p.below())?1:naParede(p)?2:3)
                .thenComparingDouble(de::distSqr)).toList();
        boolean material=Ponte.blocos(bolsa,false)>0;
        for (var acima:apoios) {
            for (var d:Direction.Plane.HORIZONTAL) {
                var p=acima.relative(d).below(2);
                if (!contem(canto,p) || p.getY()<fundo || isoladas.get(indice(p)) || contencao(p)
                        || !obra.degrauLivre(p) || !Caminho.livre(mundo,p.above(3))
                        || !Vedacao.vizinhos(mundo,p).isEmpty()) continue;
                boolean aqui=Vedacao.mirar(bolsa,p,corpo.getEyePosition())!=null;
                if (!aqui && material && centralizarParaDegrau(de,p)) return Estado.TRABALHANDO;
                var posicao=aqui?de:posicaoParaDegrau(p,acima,mapa);
                if (posicao==null || (!aqui && p.equals(aproximandoDegrau))) continue;
                var volta=rota.retornoComDique(Caminho.apoioPerigoso(corpo),Set.of(p));
                if (!volta.contains(de) || !volta.contains(acima) || !volta.contains(posicao)) continue;
                if (!material && !obrigatorio) return null;
                if (!material) return pausa("Falta um bloco para continuar a escada em "+p.toShortString()+". Reponha pedregulho ou terra.");
                if (!aqui) {
                    if (!irParaEscada(posicao,mapa)) continue;
                    aproximandoDegrau=p;
                    return Estado.TRABALHANDO;
                }
                if (!obra.descerDegrau(p)) continue;
                protegerReparo(p,false);
                aproximandoDegrau=null;
                acertosDePosicao=0;
                degrauNovo=p;
                esperaDegrau=6;
                novasRotas();
                // Aguarde o mundo atualizar. Só ande se o piso entrar na malha real.
                return Estado.TRABALHANDO;
            }
        }
        return null;
    }

    // Uma parede abaixo do próprio apoio pode ocultar a face. Olhe também
    // de outro piso conectado. A colocação sempre usa a mira real na chegada.
    private BlockPos posicaoParaDegrau(BlockPos p,BlockPos acima,Map<BlockPos,BlockPos> mapa) {
        if (!acima.equals(corpo.blockPosition()) && Vedacao.mirar(bolsa,p,
                Vec3.atBottomCenterOf(acima).add(0,corpo.getEyeHeight(),0))!=null) return acima;
        for (var v:BlockPos.betweenClosed(p.offset(-3,2,-3),p.offset(3,2,3))) {
            if (v.equals(acima) || v.equals(corpo.blockPosition()) || !mapa.containsKey(v)) continue;
            var olho=Vec3.atBottomCenterOf(v).add(0,corpo.getEyeHeight(),0);
            if (Vedacao.mirar(bolsa,p,olho)!=null) return v.immutable();
        }
        return null;
    }

    boolean passagemProtegida(BlockPos p) {
        var entrada=memoria.entrada();
        return degrau(p) || espacoDaEscada(p) || (entrada!=null && entrada.getX()==p.getX()
            && entrada.getZ()==p.getZ() && p.getY()>=entrada.getY()-1 && p.getY()<=entrada.getY()+2);
    }

    private boolean espacoDaEscada(BlockPos p) {
        for (int h=1;h<=3;h++) if (escada.pisavel(p.below(h)) && Caminho.piso(mundo,p.below(h))) return true;
        return false;
    }

    private boolean podeAbrirPonte(BlockPos p) {
        return contem(canto,p) && p.getY()>=fundo && !degrau(p) && !isoladas.get(indice(p))
            && bolsa.trechoDePonte(p) && bolsa.podeQuebrar(mundo,p) && !Caminho.apoia(corpo,p)
            && !Caminho.pisoDeJogador(mundo,p) && Vedacao.podeDesmontar(bolsa,p)
            && rota.voltarPossivel(corpo.blockPosition(),p);
    }

    // Uma ponte de uma camada anterior pode formar um teto baixo sobre o
    // último degrau. Só abra a peça que impede o próximo passo em piso firme.
    private boolean liberarAltura(Map<BlockPos,BlockPos> mapa,List<BlockPos> opcoes) {
        for (var pes:mapa.keySet()) {
            if (pes.getY()<=y || pes.getY()>y+3) continue;
            for (var d:Direction.Plane.HORIZONTAL) {
                var lado=pes.relative(d);
                var teto=lado.above();
                if (!contem(canto,teto) || !bolsa.trechoDePonte(teto) || !Caminho.livre(mundo,lado)) continue;
                var destino=Caminho.piso(mundo,lado.below())?lado:lado.below();
                if (!Caminho.piso(mundo,destino.below()) || !Caminho.livre(mundo,destino)
                        || destino.equals(Caminho.evitar(corpo)) || mapa.containsKey(destino)
                        || opcoes.stream().noneMatch(p->destino.distSqr(p)<pes.distSqr(p))
                        || !podeAbrirPonte(teto) || !rota.voltarPossivel(pes,teto)) continue;
                if (!pes.equals(corpo.blockPosition())) {
                    if (irParaEscada(pes,mapa)) return true;
                    continue;
                }
                if (mirar(teto,corpo.getEyePosition())==null) continue;
                tetoPonte=alvo=teto;
                return true;
            }
        }
        return false;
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
            if (!bolsa.pilar.ativo() && alvo!=null) {
                // Recalcule a partir do chão, inclusive se o alvo mudou na subida.
                alvo=null;
                quebra.limpar();
                examinados.clear();
                passos++;
            }
        }
        if (obra.ativa() && passarelaPara!=null) {
            if (!Vedacao.tapavel(bolsa,mundo,passarelaPara)) obra.limpar();
            else if (!obra.viajar(passarelaPara)) {
                faltaDique=obra.erro();
                obra.limpar();
            }
            if (!obra.ativa()) {
                passarelaPara=null;
                margensVistas.clear();
            }
            return Estado.TRABALHANDO;
        }
        if (obra.ativa()) {
            if (!obra.viajar(alvo)) {
                // Perder a mira ou encontrar um obstáculo cancela só este plano.
                // A próxima escolha verifica novamente o piso e a saída antes de minerar.
                falta=obra.erro();
                examinados.clear();
                obrasFalhas.add(alvo);
                alvo=null;
                cancelar();
                passos++;
            }
            return Estado.TRABALHANDO;
        }
        var de = corpo.blockPosition();
        if (passos > (entrou?800:3600)) return pausa("Caminho bloqueado. Confira os degraus e a entrada.");
        if (esperaDegrau>0) { esperaDegrau--; return Estado.TRABALHANDO; }
        if (recuperacao.esperar() || quebra.esperar()) return Estado.TRABALHANDO;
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
        if (migrarEntrada) localizarEntradaAntiga();
        if (reverBarreiras) reverBarreiras();
        if (alvo==null && corpo.onGround() && memoria.entrada()!=null && rumoEscada==null) {
            var acao=manterRota(de);
            if (acao!=null) return acao;
        }
        if (rumoEscada!=null) {
            var destino=rumoEscada;
            rumoEscada=null;
            if (!de.equals(destino) && rota!=null && corpo.onGround()) {
                var trecho=rota.buscar(de,null,Caminho.apoioPerigoso(corpo));
                if (trecho.containsKey(rota.saida) && trecho.containsKey(destino)
                        && irParaEscada(destino,trecho)) return Estado.TRABALHANDO;
            }
        }
        if (aproximacao!=null && ajustar()) return Estado.TRABALHANDO;
        if (alvo==null) abrindoPara=tetoPonte=null;
        int limite=de.getY()-ABAIXO_DOS_PES;
        if (alvo==null && voltando==null && y<fundo && !pendentes.isEmpty()) {
            if (pendentes.stream().anyMatch(p->p.getY()>=limite)) return revisar(limite);
            y=pendentes.stream().mapToInt(BlockPos::getY).max().orElseThrow();
        }
        if (alvo == null && voltando == null && y >= fundo) {
            var opcoes = new ArrayList<BlockPos>();
            var liquidos = new ArrayList<BlockPos>();
            for (int camada=0; camada<4 && y>=fundo; camada++) {
                if (y<limite) return descerFrente(de,limite);
                for (int i=0; i<256; i++) {
                    if (fechadas.get(i) || isoladas.get(i)) continue;
                    var p = canto.offset(i&15,y,i>>4);
                    var b = mundo.getBlockState(p);
                    if (b.isAir()) continue;
                    if (bolsa.conterLiquidos && Vedacao.tapavel(bolsa,mundo,p)) { liquidos.add(p); continue; }
                    if (b.hasBlockEntity() || (!b.getFluidState().isEmpty() && !planta(b)))
                        return pausa(protegido(p,b));
                    if (b.getDestroySpeed(mundo,p)<0) { fechadas.set(i); continue; }
                    if (!contencao(p) && (rota == null || !degrau(p))) opcoes.add(p);
                }
                if (!opcoes.isEmpty() || !liquidos.isEmpty()) break;
                // Com material novo, aproveite a altura atual antes de descer.
                // Só tente novamente se o saldo cresceu desde o último adiamento.
                if (motivoLiquido!=null && Ponte.blocos(bolsa,false)>estoqueAoAdiar) {
                    reabrirIsoladas();
                    novasRotas();
                    return Estado.TRABALHANDO;
                }
                y--;
            }
            if (opcoes.isEmpty() && liquidos.isEmpty()) return Estado.TRABALHANDO;
            if (!liquidos.isEmpty() && !Vedacao.temBlocos(bolsa) && rota==null && opcoes.isEmpty())
                return pausa("Faltam blocos para conter água ou lava. Reponha pedra ou terra e continue.");
            if (!corpo.onGround()) { passos++; return Estado.TRABALHANDO; }
            if (!entrou && !contem(canto,de) && escada.indice(de)<0) return aproximarEntrada(de);
            var rede=rota!=null?rota:new Caminho(mundo,canto,null);
            var mapa=rede.buscar(de,null,Caminho.apoioPerigoso(corpo));
            var melhor=escolherSaida(mapa);
            if (melhor!=null) adotar(melhor);
            else if (rota==null && !reserva()) return pausa("Sem caminho seguro. Prepare um piso firme na borda da chunk.");
            entrou=true;
            if (!mapa.containsKey(rota.saida) || !saidaValida(rota.saida)) return semRetorno(mapa);
            confirmarEscada(mapa,de);
            opcoes.removeIf(this::degrau);
            recuperacao.limpar();
            if (!liquidos.isEmpty()) {
                // O último bloco da mochila pode estar no início do trecho
                // já seco. Reaproveite-o sem desmontar a frente ainda molhada.
                if (!Vedacao.temBlocos(bolsa) && !bolsa.barreiras.isEmpty()) {
                    opcoes.removeIf(p->!Mochila.mesmoMaterial(mundo,p,bolsa.barreiras.get(p))
                        || !Vedacao.podeDesmontar(bolsa,p) || !bolsa.podeQuebrar(mundo,p));
                    if (!opcoes.isEmpty()) {
                        var decisao=escolher(opcoes,mapa);
                        if (decisao!=null) return decisao;
                    }
                }
                return conter(liquidos);
            }
            // Inclua lacunas recém-atravessadas quando uma camada veio vazia.
            for (int h=Math.min(y+2,de.getY()-1);h>=y;h--)
                if (completarDegrau(h,mapa)) return Estado.TRABALHANDO;
            if (opcoes.isEmpty()) { y--; return Estado.TRABALHANDO; }
            if (de.getY()<melhorAltura) {
                melhorAltura=de.getY();
                passos=0;
            }
            if (examinados.isEmpty()) {
                var decisao = escolher(opcoes,mapa);
                if (decisao != null) return decisao;
                // Copas ou paredes acima do alcance: desobstrua de baixo para cima,
                // sem avançar para a camada inferior do piso nem tocar fora da seleção.
                var baixos = new ArrayList<BlockPos>();
                for (int h=Math.min(y-1,de.getY()+5); h>=Math.max(fundo,de.getY()); h--) {
                    for (int i=0;i<256;i++) {
                        var p=canto.offset(i&15,h,i>>4);
                        var b=mundo.getBlockState(p);
                        if (!fechadas.get(i) && !isoladas.get(i) && !degrau(p) && !contencao(p) && !b.isAir() && !b.hasBlockEntity()
                                && b.getFluidState().isEmpty() && b.getDestroySpeed(mundo,p)>=0) baixos.add(p);
                    }
                }
                if (!baixos.isEmpty()) {
                    decisao = escolher(baixos,mapa);
                    if (decisao != null) return decisao;
                }
            } else opcoes.sort(Comparator.comparingDouble(p->p.distSqr(de)));
            if (examinados.isEmpty() && liberarAltura(mapa,opcoes)) return Estado.TRABALHANDO;
            // Mesmo dentro da janela de três camadas, desça por terra firme
            // antes de prolongar uma plataforma alta sobre a área de trabalho.
            if (y<=de.getY()-2 && examinados.isEmpty()) {
                var descida=descerUmNivel(de,mapa,false);
                if (descida!=null) return descida;
            }
            // Só construa quando nem um apoio existente nem o corte por baixo resolverem.
            // Evite ocupar a escada permanente, a borda externa e o fundo protegido.
            int lote=0;
            for (var p:opcoes) {
                if (examinados.contains(p) || obrasFalhas.contains(p)) continue;
                if (++lote>3) return Estado.TRABALHANDO;
                examinados.add(p);
                if (!bolsa.podeQuebrar(mundo,p) || !rota.voltarPossivel(de,p)) continue;
                if (obra.paraQuebrar(p,rota,v->contem(canto,v) && v.getY()>=fundo && !degrau(v) && !espacoDaEscada(v)
                        && !contencao(v) && !isoladas.get(indice(v)) && !v.equals(p))) {
                    if (obra.ativa() || bolsa.pilar.ativo()) alvo=p;
                    else {
                        examinados.remove(p);
                        navegando=45;
                    }
                    passos++;
                    return Estado.TRABALHANDO;
                }
                if (obra.erro()!=null) { falta=obra.erro(); obra.limpar(); }
            }
            if (!falharam.isEmpty() && aproximarPorVoo(opcoes,mapa,false)) return Estado.TRABALHANDO;
            // Guarde os alvos exatos. Nunca declare a escavação completa com
            // uma camada pendente, mesmo após salvar ou descarregar a mochila.
            pendentes.addAll(opcoes);
            y--;
            examinados.clear();
            falharam.clear();
            return Estado.TRABALHANDO;
        }
        if (!corpo.onGround()) { quebra.limpar(); passos++; return Estado.TRABALHANDO; }
        if (voltando != null || y < fundo) return rota == null ? Estado.TERMINOU : voltar(voltando == null ? Estado.TERMINOU : voltando);

        if (tetoPonte!=null && (!tetoPonte.equals(alvo) || !podeAbrirPonte(alvo))) {
            quebra.limpar();
            alvo=tetoPonte=null;
            return Estado.TRABALHANDO;
        }
        var atual = mundo.getBlockState(alvo);
        if (atual.isAir()) { alvo = null; quebra.limpar(); return Estado.TRABALHANDO; }
        if (!contem(canto, alvo) || degrau(alvo) || alvo.getY() < fundo || !bolsa.podeQuebrar(mundo, alvo)
                || atual.hasBlockEntity() || (!atual.getFluidState().isEmpty() && !planta(atual)))
            return pausa(protegido(alvo,atual));
        boolean encharcada=planta(atual) && !atual.getFluidState().isEmpty();
        if (encharcada && !bolsa.conterLiquidos) return adiar(protegido(alvo,atual));
        if (encharcada && !Vedacao.temBlocos(bolsa))
            return adiar("Faltam blocos para conter a água da Dripleaf em "+alvo.toShortString()+". Reponha pedra ou terra.");
        if (abrindoPara!=null && (!autorizada(alvo) || !margem.podeAbrir(alvo,abrindoPara))) {
            quebra.limpar();
            alvo=abrindoPara=null;
            return Estado.TRABALHANDO;
        }
        if (contencao(alvo)) { alvo=null; quebra.limpar(); return Estado.TRABALHANDO; }
        if (Caminho.apoia(corpo,alvo)) {
            cancelar();
            alvo=null;
            passos++;
            return Estado.TRABALHANDO;
        }
        if (bolsa.pilar.ativo() && !rota.voltarDoPilar(bolsa.pilar,alvo))
            return pausa("A saída do pilar foi bloqueada. Restaure o caminho até a borda.");
        if (!bolsa.pilar.ativo() && !retornoAposCorte(de,alvo,true)) {
            cancelar();
            alvo=null;
            passos++;
            return Estado.TRABALHANDO;
        }
        if (Caminho.pisoDeJogador(mundo,alvo))
            return adiar("Piso ocupado em " + alvo.toShortString() + ". Libere esse bloco.");
        boolean barreira=Mochila.mesmoMaterial(mundo,alvo,bolsa.barreiras.get(alvo));
        BlockPos fonteAbaixo=null;
        var riscos=new ArrayList<BlockPos>();
        for (Direction dir : Direction.values()) {
            var lado=alvo.relative(dir);
            if (!mundo.isLoaded(lado)) return pausa("Carregue a área ao redor de " + alvo.toShortString() + ".");
            if (mundo.getFluidState(lado).isEmpty()) continue;
            if (lado.equals(abrindoPara) && margem.fechado(alvo,lado)) continue;
            // Líquido abaixo não sobe. A próxima camada será contida antes de pisar nela.
            if (dir==Direction.DOWN && bolsa.conterLiquidos && lado.getY()>=fundo) {
                if (!barreira) continue;
                if (Vedacao.tapavel(bolsa,mundo,lado)) {
                    fonteAbaixo=lado;
                    continue;
                }
            }
            if (contem(canto,lado) && lado.getY()>=fundo && planta(mundo.getBlockState(lado))) {
                // Uma folha encharcada deve ser cortada antes da parede que segura a água.
                if (encharcada && bolsa.conterLiquidos) continue;
                return adiar("Dripleaf com água em "+lado.toShortString()+". Confira a contenção antes de abrir a lateral.");
            }
            if (!contem(canto,lado) || lado.getY()<fundo || !Vedacao.tapavel(bolsa,mundo,lado))
                return pausa("Há líquido protegido junto de " + alvo.toShortString() + " • "+protegido(lado,mundo.getBlockState(lado)));
            riscos.add(lado);
        }
        if (!riscos.isEmpty()) return conter(riscos);
        // Uma janela lateral já passou por margem.podeAbrir neste golpe.
        // Para as demais peças, não exija tapar a fonte através da própria tampa.
        if (barreira && abrindoPara==null && !Vedacao.podeDesmontar(bolsa,alvo,fonteAbaixo))
            return adiar("Barreira ainda necessária em "+alvo.toShortString()+". Confira o apoio e os blocos vizinhos.");
        var mira = mirar(alvo,corpo.getEyePosition());
        if (mira == null) { cancelar(); alvo=null; passos++; return Estado.TRABALHANDO; }
        switch (quebra.cortar(alvo, mira, true)) {
            case QUEBROU -> {
                if (!bolsa.ponte(alvo)) avancou=true;
                if (abrindoPara!=null) {
                    aberturas++;
                    pontesTentadas.clear();
                    margensVistas.clear();
                    // Agora a face pode estar visível. A colocação ainda exige
                    // alcance real, apoio, permissão, espaço e bloco na mochila.
                    if (Vedacao.tapar(bolsa,abrindoPara)) registrarVedacao(abrindoPara);
                    abrindoPara=null;
                } else if (fonteAbaixo!=null && fonteAbaixo.getY()>=limite && Vedacao.tapar(bolsa,fonteAbaixo)) {
                    registrarVedacao(fonteAbaixo);
                }
                voosTentados.remove(alvo);
                pendentes.remove(alvo);
                tetoPonte=null;
                bolsa.desmarcarPonte(alvo);
                bolsa.barreiras.remove(alvo);
                // A planta é quebrada normalmente. Só vede a água que realmente ficou.
                if (encharcada && mundo.getBlockState(alvo).is(Blocks.WATER) && Vedacao.tapar(bolsa,alvo))
                    registrarVedacao(alvo);
                novasRotas();
                quebrados++;
                // Aproveite a altura sem avançar o cursor da camada ou retirar o piso de volta.
                alvo=bolsa.pilar.proximo(p->p.getY()<=y && autorizada(p) && !adiados.containsKey(p),
                    v->autorizada(v) && !espacoDaEscada(v),p->rota.voltarDoPilar(bolsa.pilar,p));
                passos=0;
            }
            case LOTADO -> { return bolsa.pilar.ativo()?pausa("Libere espaço na mochila para descer do pilar."):voltar(Estado.LOTADO); }
            case BLOQUEADO -> { return pausa("Proteção em " + alvo.toShortString() + "."); }
            case FERRAMENTA -> { return adiar("Preciso de uma ferramenta adequada para " + atual.getBlock().getName().getString()
                + " em " + alvo.toShortString() + ". Confira a mochila e os materiais."); }
            default -> {}
        }
        return Estado.TRABALHANDO;
    }
}
