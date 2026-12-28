package dev.marcos.bot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Constrói somente depois de esgotar o caminho a pé. Coordenadas do tabuleiro são blocos, não pés. */
final class Ponte {
    private static final int MAXIMO = 16;
    static final List<Item> MATERIAIS = List.of(
        Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.STONE,
        Items.ANDESITE, Items.GRANITE, Items.DIORITE, Items.TUFF, Items.NETHERRACK, Items.BLACKSTONE,
        Items.DEEPSLATE, Items.DRIPSTONE_BLOCK, Items.CALCITE, Items.END_STONE,
        Items.STONE_BRICKS, Items.BRICKS, Items.MOSSY_COBBLESTONE, Items.SANDSTONE,
        Items.RED_SANDSTONE, Items.POLISHED_ANDESITE, Items.POLISHED_GRANITE, Items.POLISHED_DIORITE);
    private final Mochila bolsa;
    private final ServerLevel mundo;
    private Trecho plano;
    private Abertura abertura;
    private int feitos, espera, tempo;
    private String erro;

    Ponte(Mochila bolsa) {
        this.bolsa=bolsa;
        mundo=(ServerLevel)bolsa.corpo.level();
    }
    // Um degrau levantado sobre um vão exige primeiro uma extensão horizontal
    // e depois o bloco de cima. O bot permanece no mesmo apoio para os dois.
    private record Passo(BlockPos pos, BlockPos apoio, BlockPos base) {}
    private record Trecho(BlockPos inicio, List<Passo> passos, BlockPos margem, boolean escada) {
        String nome() { return escada ? "Escada" : "Ponte"; }
        int tamanho() { return passos.size(); }
    }
    private Trecho planoReto(BlockPos inicio,Direction dir,BlockPos primeiro,int tamanho,BlockPos margem) {
        var passos=new ArrayList<Passo>();
        var apoio=inicio;
        for (int i=0;i<tamanho;i++) {
            var p=primeiro.relative(dir,i);
            passos.add(new Passo(p,apoio,p.getY()==apoio.getY() ? p.below() : apoio.below()));
            apoio=p.above();
        }
        return new Trecho(inicio,passos,margem,false);
    }

    boolean ativa() { return plano!=null || abertura!=null; }
    String erro() { return erro; }
    String status() {
        if (abertura!=null) return abertura.status();
        return plano!=null ? " • "+plano.nome()+" "+feitos+"/"+plano.tamanho() : "";
    }
    void limpar() {
        if (abertura!=null) abertura.cancelar();
        abertura=null;
        plano=null;
        redeObra=null;
        alvoObra=null;
        margemLiquida=false;
        erro=null;
        feitos=espera=tempo=0;
        if (bolsa.bot!=null) bolsa.bot.encerrarObra();
    }
    private boolean falha(String causa) {
        bolsa.corpo.getNavigation().stop();
        limpar();
        erro=causa;
        return false;
    }

    static boolean material(ItemStack pilha) {
        return !pilha.isEmpty() && pilha.getItem() instanceof BlockItem
            && (MATERIAIS.contains(pilha.getItem()) || pilha.is(ItemTags.PLANKS))
            && ItemStack.isSameItemSameComponents(pilha,new ItemStack(pilha.getItem()));
    }
    private record Estoque(int total,int slot) {}

    // Prioridade para blocos soltos, depois para a sobra já escavada.
    private static Estoque estoque(Mochila bolsa,boolean madeira) {
        int total=0,slot=-1,prioridade=5;
        var saldos=new HashMap<Item,Integer>();
        for(int i=0;i<36;i++) {
            var s=bolsa.getItem(i);
            if (!material(s)) continue;
            boolean tabua=s.is(ItemTags.PLANKS);
            if (!madeira && tabua) continue;
            int lote=bolsa.coletado(i), soltos=s.getCount()-lote;
            int extra=saldos.computeIfAbsent(s.getItem(),bolsa::escavado);
            int usar=Math.min(lote,extra);
            saldos.put(s.getItem(),extra-usar);
            total+=soltos+usar;
            int ordem=(tabua ? 2 : 0)+(soltos>0 ? 0 : 1);
            if (soltos+usar>0 && ordem<prioridade) { slot=i; prioridade=ordem; }
        }
        return new Estoque(total,slot);
    }
    static int slotMaterial(Mochila bolsa,boolean madeira) { return estoque(bolsa,madeira).slot; }
    static int blocos(Mochila bolsa) { return blocos(bolsa,true); }
    static int blocos(Mochila bolsa,boolean madeira) { return estoque(bolsa,madeira).total; }

    private boolean pertoDeLava() {
        for (var passo:plano.passos) {
            var p=passo.pos;
            for (var v:BlockPos.betweenClosed(p.offset(-2,-4,-2),p.offset(2,1,2))) {
                if (!mundo.isLoaded(v) || mundo.getFluidState(v).is(FluidTags.LAVA)) return true;
            }
        }
        return false;
    }

    private Estoque estoqueParaObra() {
        var estoque=estoque(bolsa,false);
        boolean lava=false;
        if (margemLiquida && estoque.total<=plano.tamanho()-feitos) {
            falha("Faltam blocos para chegar à margem e reservar um para a contenção.");
            return null;
        }
        if (estoque.total<plano.tamanho()-feitos) {
            lava=pertoDeLava();
            if (!lava) estoque=estoque(bolsa,true);
        }
        int falta=plano.tamanho()-feitos-estoque.total;
        if (falta>0) {
            falha(plano.nome()+" • "+(falta==1 ? "falta 1 bloco" : "faltam "+falta+" blocos")
                + (lava ? ". Perto de lava use pedra ou terra." : ". Coloque pedregulho ou terra na mochila."));
            return null;
        }
        return estoque;
    }

    private boolean livre(BlockPos p) {
        if (bolsa.bot!=null && bolsa.bot.preservarNaEntrega(p)) return false;
        if (p.above().equals(Caminho.evitar(bolsa.corpo)) || !bolsa.podeQuebrar(mundo,p) || !mundo.getBlockState(p).isAir()
                || !Caminho.livre(mundo,p.above()) || !Caminho.livre(mundo,p.above(2))) return false;
        for (var d : Direction.values()) {
            var v=p.relative(d);
            if (!mundo.isLoaded(v) || mundo.getBlockState(v).hasBlockEntity()) return false;
        }
        return true;
    }

    private Trecho testar(BlockPos borda,Direction dir,BlockPos alvo,Map<BlockPos,BlockPos> rede) {
        var seguinte=borda.relative(dir);
        if (seguinte.distSqr(alvo)>=borda.distSqr(alvo) || !Caminho.livre(mundo,seguinte)
                || !mundo.isLoaded(seguinte.below()) || Caminho.seguro(mundo,seguinte)) return null;
        // Na água ou lava rente à margem, suba um degrau em terra antes de atravessar.
        boolean subir=!mundo.getFluidState(seguinte.below()).isEmpty();
        var inicio=subir ? borda.relative(dir.getOpposite()) : borda;
        var primeiro=subir ? borda : seguinte.below();
        if (!rede.containsKey(inicio) || (subir && (!Caminho.livre(mundo,inicio.above(2))
                || mundo.getBlockState(borda.below()).hasBlockEntity()))) return null;
        for (int i=0;i<=MAXIMO;i++) {
            var p=primeiro.relative(dir,i);
            if (i>0 && (Caminho.seguro(mundo,p.above()) ||
                    (Caminho.seguro(mundo,p) && Caminho.livre(mundo,p.above(2))))) {
                var chegada=Caminho.seguro(mundo,p.above()) ? p.above() : p;
                // Nunca use o próprio minério como sustentação da margem de volta.
                if (mundo.getBlockState(chegada.below()).is(net.minecraft.tags.BlockTags.LEAVES)
                        || chegada.equals(Caminho.evitar(bolsa.corpo)) || chegada.below().equals(alvo) || chegada.distSqr(alvo)>=borda.distSqr(alvo)
                        || rede.containsKey(chegada)) return null;
                return planoReto(inicio,dir,primeiro,i,chegada);
            }
            if (i==MAXIMO || !livre(p)) return null;
        }
        return null;
    }

    // Para construir abaixo da borda, mire também no lado oposto da face
    // superior. O bloco sob os pés pode esconder o centro da face.
    private Vec3 mirar(BlockPos base,Vec3 olho) {
        var centro=Quebra.pontoDeCorte(mundo,bolsa.corpo,base,olho);
        if (centro!=null) return centro;
        for (double x:new double[]{0.04,0.96}) for (double z:new double[]{0.04,0.96}) {
            var canto=new Vec3(base.getX()+x,base.getY()+0.999,base.getZ()+z);
            var ponto=Quebra.atingir(mundo,bolsa.corpo,base,olho,canto);
            if (ponto!=null) return ponto;
        }
        return null;
    }

    private Trecho escada(BlockPos inicio, Direction dir, BlockPos alvo,
                          Map<BlockPos,BlockPos> rede, int distancia, int altura,boolean trabalho) {
        var fim=inicio.relative(dir,distancia).above(altura);
        if (fim.distSqr(alvo)>=inicio.distSqr(alvo) || rede.containsKey(fim)
                || fim.below().equals(alvo) || fim.equals(Caminho.evitar(bolsa.corpo))
                || (!trabalho && !Caminho.seguro(mundo,fim)) || mundo.getBlockState(fim.below()).is(net.minecraft.tags.BlockTags.LEAVES)
                || mundo.getBlockState(fim.below()).hasBlockEntity()) return null;
        var passos=new ArrayList<Passo>();
        var apoio=inicio;
        for (int i=1;i<=distancia;i++) {
            // Na subida os degraus vão junto da encosta. Na descida, logo depois da borda.
            int y=altura>0 ? Math.max(0,altura-distancia+i) : -Math.min(i,-altura);
            var pes=inicio.relative(dir,i).above(y);
            var piso=pes.below();
            int salto=pes.getY()-apoio.getY();
            if (!Caminho.livre(mundo,pes) || !Caminho.livre(mundo,pes.above())
                    || (salto!=0 && !Caminho.livre(mundo,(salto>0 ? apoio : pes).above(2)))
                    || pes.equals(Caminho.evitar(bolsa.corpo)) || piso.equals(alvo)) return null;
            if (!Caminho.piso(mundo,piso)) {
                if (!livre(piso)) return null;
                var base=apoio.below();
                if (salto>0) {
                    base=piso.below();
                    if (!Caminho.piso(mundo,base)) {
                        if (!livre(base)) return null;
                        passos.add(new Passo(base,apoio,apoio.below()));
                    }
                } else if (salto<0) {
                    // Na descida deve haver uma face real visível no piso ou na lateral.
                    base=null;
                    var olho=Vec3.atBottomCenterOf(apoio).add(0,bolsa.corpo.getEyeHeight(),0);
                    for (var d:Direction.values()) {
                        var v=piso.relative(d);
                        if (!v.equals(alvo) && Caminho.piso(mundo,v) && !mundo.getBlockState(v).hasBlockEntity()
                                && mirar(v,olho)!=null) { base=v; break; }
                    }
                    if (base==null) return null;
                }
                if (base.equals(alvo) || !bolsa.podeQuebrar(mundo,base)) return null;
                passos.add(new Passo(piso,apoio,base));
            } else if (i==1 || mundo.getBlockState(piso).hasBlockEntity()) return null;
            apoio=pes;
        }
        return passos.isEmpty() ? null : new Trecho(inicio,passos,fim,altura!=0);
    }

    boolean reporDegrau(BlockPos pes,BlockPos p) {
        var mob=bolsa.corpo;
        var base=p.getY()==pes.getY()?p.below():pes.below();
        if (!Caminho.piso(mundo,base) || base.distManhattan(p)!=1 || !bolsa.podeQuebrar(mundo,base)) return false;
        return colocarDegrau(pes,p,mirar(base,mob.getEyePosition()));
    }

    boolean degrauLivre(BlockPos p) {
        return livre(p) && mundo.getEntities(bolsa.corpo,new AABB(p)).isEmpty();
    }

    boolean descerDegrau(BlockPos p) {
        var mob=bolsa.corpo;
        // O piso inferior não é adjacente ao bloco sob os pés. Exija
        // a face visível de uma base real ao lado ou embaixo do vão.
        return colocarDegrau(mob.blockPosition(),p,Vedacao.mirar(bolsa,p,mob.getEyePosition()));
    }

    private boolean colocarDegrau(BlockPos pes,BlockPos p,Vec3 mira) {
        var mob=bolsa.corpo;
        int slot=slotMaterial(bolsa,false);
        if (mira==null || slot<0 || !mob.onGround() || mob.isNoGravity() || !mob.blockPosition().equals(pes)
                || !Caminho.seguro(mundo,pes) || !Caminho.apoia(mob,pes.below()) || !livre(p)
                || mob.getBoundingBox().intersects(new AABB(p)) || !mundo.getEntities(mob,new AABB(p)).isEmpty()) return false;
        var bloco=((BlockItem)bolsa.getItem(slot).getItem()).getBlock();
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(mira.x,mira.y,mira.z);
        if (!mundo.setBlockAndUpdate(p,bloco.defaultBlockState())) return false;
        bolsa.consumirBloco(slot);
        bolsa.marcarPonte(p);
        mob.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT,true);
        return true;
    }

    private Caminho redeObra;
    private BlockPos alvoObra;
    private boolean margemLiquida;

    // Para vedar, a mira precisa atingir a face do apoio vizinho, não a água.
    private Vec3 miraDaObra(BlockPos alvo,Vec3 olho) {
        return margemLiquida ? Vedacao.mirar(bolsa,alvo,olho)
            : Quebra.pontoDeCorte(mundo,bolsa.corpo,alvo,olho);
    }
    private boolean visao(BlockPos pes,BlockPos alvo) {
        if (pes.distSqr(alvo)>58 || pes.below().equals(alvo)) return false;
        var olho=Vec3.atBottomCenterOf(pes).add(0,bolsa.corpo.getEyeHeight(),0);
        return miraDaObra(alvo,olho)!=null;
    }

    private boolean oculta(Trecho trecho,BlockPos alvo) {
        if (alvo.getY()>=trecho.margem.getY()) return false;
        var olho=Vec3.atBottomCenterOf(trecho.margem).add(0,bolsa.corpo.getEyeHeight(),0);
        var hit=miraDaObra(alvo,olho);
        return hit==null || trecho.passos.stream().anyMatch(s->new AABB(s.pos).clip(olho,hit).isPresent());
    }

    /** A segunda perna começa sobre o último bloco da primeira. Cada apoio
     * precisa estar livre, dentro da área e ligado à rota de volta. */
    private Trecho curva(BlockPos inicio,Direction eixo,int primeira,Direction outro,int segunda,
                         BlockPos alvo,java.util.function.Predicate<BlockPos> permitido) {
        var passos=new ArrayList<Passo>();
        var pes=inicio;
        for (int i=0;i<primeira+segunda;i++) {
            var piso=pes.relative(i<primeira?eixo:outro).below();
            if (piso.equals(alvo) || !permitido.test(piso) || !livre(piso)
                    || !bolsa.podeQuebrar(mundo,pes.below()) || !mundo.getEntities(bolsa.corpo,new AABB(piso)).isEmpty())
                return null;
            passos.add(new Passo(piso,pes,pes.below()));
            pes=piso.above();
        }
        return new Trecho(inicio,passos,pes,false);
    }

    // Fallback local para um minério na diagonal ou uma obra reta bloqueada.
    private Trecho alternativa(Map<BlockPos,BlockPos> mapa,BlockPos alvo,
                               java.util.function.Predicate<BlockPos> permitido) {
        Trecho melhor=null;
        int custo=Integer.MAX_VALUE;
        var origem=bolsa.corpo.blockPosition();
        for (var p:mapa.keySet()) {
            int dx=alvo.getX()-p.getX(), dz=alvo.getZ()-p.getZ();
            int andar=p.distManhattan(origem);
            if (andar>20 || andar>=custo || Math.abs(dx)+Math.abs(dz)>MAXIMO+7
                    || alvo.getY()<p.getY()-3 || alvo.getY()>p.getY()+6
                    || mundo.getBlockState(p.below()).hasBlockEntity()
                    || mundo.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.LEAVES)) continue;
            for (var d:Direction.Plane.HORIZONTAL) {
                if (!mundo.isLoaded(p.relative(d)) || !mundo.getBlockState(p.relative(d).below()).isAir()) continue;
                int a=dx*d.getStepX()+dz*d.getStepZ();
                if (a<0) continue;
                for (var lado:new Direction[]{d.getClockWise(),d.getCounterClockWise()}) {
                    int b=dx*lado.getStepX()+dz*lado.getStepZ();
                    if (b<1) continue;
                    for (int l1=Math.max(1,a-4);l1<=Math.min(15,Math.max(1,a));l1++) {
                        for (int l2=Math.max(1,b-4);l2<=Math.min(MAXIMO-l1,b);l2++) {
                            int c=andar+4*(l1+l2);
                            if (c>=custo) break;
                            var fim=p.relative(d,l1).relative(lado,l2);
                            if (!permitido.test(fim.below()) || !mundo.getBlockState(fim.below()).isAir()
                                    || !visao(fim,alvo)) continue;
                            var trecho=curva(p,d,l1,lado,l2,alvo,permitido);
                            if (trecho==null || oculta(trecho,alvo)) continue;
                            melhor=trecho;
                            custo=c;
                            break;
                        }
                    }
                }
            }
        }
        return melhor;
    }

    /** Uma passarela de trabalho pode terminar no ar, sem uma segunda margem.
     * A última casa é escolhida pelo raio até o bloco, e não pela distância ao centro. */
    boolean paraConter(BlockPos alvo,Caminho rota,java.util.function.Predicate<BlockPos> permitido) {
        if (ativa() || blocos(bolsa,false)<2) return false;
        margemLiquida=true;
        boolean iniciou=paraQuebrar(alvo,rota,permitido);
        if (!iniciou) margemLiquida=false;
        return iniciou;
    }

    boolean paraQuebrar(BlockPos alvo,Caminho rota,java.util.function.Predicate<BlockPos> permitido) {
        var mob=bolsa.corpo;
        var de=mob.blockPosition();
        if (ativa() || bolsa.pilar.ativo() || !mob.onGround() || mob.isNoGravity()
                || !mundo.isLoaded(alvo) || de.distSqr(alvo)>30*30 || !Caminho.seguro(mundo,de)) return false;
        var mapa=rota.buscar(de,null,alvo);
        if (rota.saida!=null && !mapa.containsKey(rota.saida)) return false;
        // Escavar já testou todos os apoios. Repetir o mesmo destino poderia
        // impedir indefinidamente a tentativa de construir uma nova passagem.
        if (rota.saida==null) for (var p:mapa.keySet()) {
            if (p.equals(Caminho.evitar(mob)) || !visao(p,alvo)) continue;
            if (!p.equals(de)) return Caminho.andar(mob,mapa,p);
            if (mob.position().distanceToSqr(Vec3.atBottomCenterOf(p))>0.005) {
                mob.getMoveControl().setWantedPosition(p.getX()+0.5,p.getY(),p.getZ()+0.5,Bot.PASSO);
                return true;
            }
        }
        int custo=Integer.MAX_VALUE, altura=0, faltam=Integer.MAX_VALUE;
        int estoque=blocos(bolsa), secos=blocos(bolsa,false);
        if (margemLiquida) estoque=secos-1;
        BlockPos coluna=null;
        Trecho melhor=null;
        for (var p:mapa.keySet()) {
            int andar=p.distManhattan(de);
            if (andar>20 || andar+4>=custo || p.equals(Caminho.evitar(mob))
                    || mundo.getBlockState(p.below()).hasBlockEntity()
                    || mundo.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.LEAVES)) continue;
            int dy=alvo.getY()-p.getY();
            // Coluna desmontável só em local seco, sem soltar uma corrente na descida.
            if (!margemLiquida && dy>5 && bolsa.pilar.podeTentar(p,alvo) && Math.abs(p.getX()-alvo.getX())<=4 && Math.abs(p.getZ()-alvo.getZ())<=4
                    && Vedacao.vizinhos(mundo,alvo).isEmpty()) {
                for (int h=1;h<=Math.min(12,dy-2);h++) {
                    var bloco=p.above(h-1);
                    if (!permitido.test(bloco) || !Pilar.livre(bolsa,bloco)) break;
                    if (!visao(p.above(h),alvo)) continue;
                    int c=andar+5*h+2;
                    if (secos<h) faltam=Math.min(faltam,h-secos);
                    else if (c<custo) { custo=c; coluna=p; altura=h; melhor=null; }
                    break;
                }
            }
            for (var d:Direction.Plane.HORIZONTAL) {
                int avance=(alvo.getX()-p.getX())*d.getStepX()+(alvo.getZ()-p.getZ())*d.getStepZ();
                int lateral=Math.abs((alvo.getX()-p.getX())*d.getStepZ()-(alvo.getZ()-p.getZ())*d.getStepX());
                if (avance<=0 || avance>MAXIMO+5 || lateral>5 || dy < -3 || dy>14) continue;
                for (int dist=Math.max(1,avance-5);dist<=Math.min(MAXIMO,avance);dist++) {
                    var fim=p.relative(d,dist);
                    for (int h=Math.max(0,dy-6);h<=Math.min(Math.min(8,dist),Math.max(0,dy));h++) {
                        var pes=fim.above(h);
                        if (andar+dist+3>=custo || mapa.containsKey(pes) || !permitido.test(pes.below()) || !livre(pes.below())
                                || !visao(pes,alvo)) continue;
                        var trecho=escada(p,d,alvo,mapa,dist,h,true);
                        if (trecho==null || trecho.passos.stream().anyMatch(s->!permitido.test(s.pos))) continue;
                        // Um tabuleiro acima do minério pode esconder a face que
                        // era visível antes de construir. Considere o piso futuro.
                        if (rota.saida!=null && oculta(trecho,alvo)) continue;
                        int c=andar+dist+3*trecho.tamanho();
                        if (trecho.tamanho()>estoque) faltam=Math.min(faltam,trecho.tamanho()-estoque);
                        else if (c<custo) { melhor=trecho; coluna=null; custo=c; }
                    }
                }
            }
        }
        if (coluna!=null) {
            if (!coluna.equals(de)) return Caminho.andar(mob,mapa,coluna);
            bolsa.pilar.iniciar(coluna,alvo,altura);
            return true;
        }
        if (melhor==null && rota.saida!=null && estoque>=2) melhor=alternativa(mapa,alvo,permitido);
        if (melhor==null) {
            if (faltam!=Integer.MAX_VALUE) erro=(faltam==1?"Falta 1 bloco":"Faltam "+faltam+" blocos")
                +" para alcançar o alvo. Reponha pedra ou terra.";
            return false;
        }
        plano=melhor;
        redeObra=rota;
        alvoObra=alvo.immutable();
        return estoqueParaObra()!=null;
    }

    private Trecho planejar(BlockPos de, BlockPos alvo) {
        if (!Caminho.seguro(mundo,de)) return null;
        var rede=new Caminho(mundo,null,null).buscar(de,null,Caminho.apoioPerigoso(bolsa.corpo));
        Trecho melhor=null;
        double custo=Double.MAX_VALUE;
        for (var p:rede.keySet()) {
            if (p.distManhattan(de)>7 || p.below().equals(alvo)) continue;
            for (var d:Direction.Plane.HORIZONTAL) {
                if (p.relative(d).distSqr(alvo)>=p.distSqr(alvo)) continue;
                var t=testar(p,d,alvo,rede);
                if (t!=null && t.margem.distSqr(alvo)<de.distSqr(alvo)) {
                    double c=t.tamanho()*2 + Math.sqrt(t.margem.distSqr(alvo)) + de.distManhattan(t.inicio);
                    if (c<custo) { melhor=t; custo=c; }
                }
                // Só examine escadas na direção do desnível. Mantenha um limite local
                // de oito colunas e seis níveis, mesmo com alcance de coleta maior.
                int sinal=Integer.signum(alvo.getY()-p.getY());
                if (sinal==0 || p.distManhattan(de)+2>=custo) continue;
                for (int dist=2;dist<=8;dist++) {
                    for (int h=sinal>0 ? 1 : 2;h<=Math.min(6,dist);h++) {
                        var destino=p.relative(d,dist).above(h*sinal);
                        if (destino.distSqr(alvo)>=de.distSqr(alvo) || !Caminho.seguro(mundo,destino)) continue;
                        var e=escada(p,d,alvo,rede,dist,h*sinal,false);
                        if (e==null) continue;
                        double c=e.tamanho()*2 + Math.sqrt(e.margem.distSqr(alvo)) + de.distManhattan(e.inicio);
                        if (c<custo) { melhor=e; custo=c; }
                    }
                }
            }
        }
        return melhor;
    }

    /** Quando andar, construir reto e voar não bastam: cavar, fazer degraus ou pilar. */
    boolean abrir(BlockPos alvo) {
        if (ativa()) return true;
        var nova=Abertura.planejar(bolsa,alvo);
        if (nova==null) return false;
        limpar();
        abertura=nova;
        return true;
    }

    private boolean continuarAbertura() {
        var atual=abertura;
        if (!atual.tick()) return falha(atual.erro());
        if (atual.terminou()) limpar();
        return true;
    }

    boolean viajar(BlockPos alvo) {
        var mob=bolsa.corpo;
        if (abertura!=null) return continuarAbertura();
        if (!ativa()) {
            if (Caminho.viajar(mob,alvo,1)) return true;
            plano=planejar(mob.blockPosition(),alvo);
            if (plano==null) return false;
            if (estoqueParaObra()==null) {
                // Sem blocos para a obra reta: tente uma passagem que só precise cavar.
                var causa=erro;
                if (abrir(alvo)) return true;
                erro=causa;
                return false;
            }
            if (bolsa.bot!=null) bolsa.bot.iniciarObra();
        }
        if (++tempo>800) return falha(plano.nome()+" interrompida. Não consegui avançar com segurança.");
        boolean trabalho=redeObra!=null;
        if (trabalho && (!alvoObra.equals(alvo) || !mundo.isLoaded(alvo) || mundo.getBlockState(alvo).isAir())) {
            limpar();
            return true;
        }
        if (!trabalho && bolsa.bot!=null) bolsa.bot.retomarObra();
        if (!trabalho && !Caminho.seguro(mundo,plano.margem)) return falha("A outra margem da "+plano.nome()+" mudou.");
        for (int i=0;i<feitos;i++) {
            var anterior=plano.passos.get(i);
            if (!Caminho.piso(mundo,anterior.pos) || !Caminho.seguro(mundo,anterior.apoio))
                return falha(plano.nome()+" sem apoio para a volta.");
        }
        if (feitos==plano.tamanho()) {
            if (trabalho) {
                if (!mob.onGround() || !mob.getNavigation().isDone()) return true;
                var mapa=redeObra.buscar(mob.blockPosition(),null,alvo);
                if (!mapa.containsKey(plano.margem) || (redeObra.saida!=null && !mapa.containsKey(redeObra.saida)))
                    return falha("A passagem de volta foi bloqueada.");
                if (!mob.blockPosition().equals(plano.margem)) {
                    if (!Caminho.andar(mob,mapa,plano.margem)) return falha("Sem acesso à ponta da obra.");
                    return true;
                }
                if (miraDaObra(alvo,mob.getEyePosition())==null) {
                    var fim=plano.margem;
                    if (!visao(fim,alvo)) return falha("A obra perdeu a visão do alvo.");
                    mob.getMoveControl().setWantedPosition(fim.getX()+0.5,fim.getY(),fim.getZ()+0.5,Bot.PASSO);
                    return true;
                }
            }
            limpar(); return true;
        }
        if (espera>0) { espera--; return true; }
        boolean aerea=!trabalho && bolsa.bot!=null && bolsa.bot.obraAerea();
        if (!aerea && (!mob.onGround() || !mob.getNavigation().isDone())) return true;
        var passo=plano.passos.get(feitos);
        var apoio=passo.apoio;
        if (!Caminho.seguro(mundo,apoio)) return falha("Sem apoio para a construção.");
        var estoque=estoqueParaObra();
        if (estoque==null) return false;
        int slot=estoque.slot;
        if (!aerea && !mob.blockPosition().equals(apoio)) {
            if (!(trabalho ? Caminho.andar(mob,redeObra.buscar(mob.blockPosition(),null,alvo),apoio) : Caminho.andarAte(mob,apoio,0))) return falha("Sem acesso ao próximo apoio.");
            return true;
        }
        for (int i=feitos;i<plano.tamanho();i++)
            if (!livre(plano.passos.get(i).pos)) return falha("Obstáculo ou proteção na construção.");
        var p=passo.pos;
        var base=passo.base;
        if ((!aerea && (!Caminho.apoia(mob,apoio.below()) || Math.abs(mob.getY()-apoio.getY())>0.05))
                || !Caminho.piso(mundo,base) || mundo.getBlockState(base).hasBlockEntity()
                || p.distManhattan(base)!=1 || !bolsa.podeQuebrar(mundo,base))
            return falha("O apoio da construção mudou.");
        if (aerea) {
            if (!bolsa.bot.pairarNaObra(base,p)) return falha("Sem rota aérea segura para construir.");
            if (!bolsa.bot.pairandoObra()) return true;
        }
        var mira=aerea ? Quebra.pontoDeColocacao(mundo,mob,base,p,mob.getEyePosition())
            : mirar(base,mob.getEyePosition());
        if (!aerea && mira==null && p.getY()<apoio.getY()-1) {
            mob.getMoveControl().setWantedPosition(apoio.getX()+0.5+0.28*(p.getX()-apoio.getX()),apoio.getY(),
                apoio.getZ()+0.5+0.28*(p.getZ()-apoio.getZ()),Bot.PASSO);
            return true;
        }
        if (mira==null) return falha("Sem visão da face de apoio para construir em "+p.toShortString()+".");
        if (!mundo.getEntities(mob,new AABB(p)).isEmpty())
            return falha("Há uma entidade no espaço da construção em "+p.toShortString()+".");
        if (mob.getBoundingBox().intersects(new AABB(p))) {
            if (aerea) return falha("Sem espaço seguro para colocar o bloco.");
            mob.getMoveControl().setWantedPosition(apoio.getX()+0.5,apoio.getY(),apoio.getZ()+0.5,Bot.PASSO);
            return true;
        }
        var material=(BlockItem)bolsa.getItem(slot).getItem();
        var estado=material.getBlock().defaultBlockState();
        mob.getLookControl().setLookAt(mira.x,mira.y,mira.z);
        if (!mundo.setBlockAndUpdate(p,estado)) return falha("Não consegui colocar o bloco.");
        bolsa.consumirBloco(slot);
        bolsa.marcarPonte(p);
        mob.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT,true);
        feitos++;
        espera=6;
        return true;
    }
}
