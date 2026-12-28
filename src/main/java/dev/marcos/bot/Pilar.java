package dev.marcos.bot;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pilar temporário para trabalhar de pé. Na volta desmonte um nível por vez. */
final class Pilar {
    private final Mochila bolsa;
    private final Mob mob;
    private final Quebra quebra;
    private final PassarelaPilar passarela;
    private final List<Block> postos=new ArrayList<>();
    private BlockPos base, alvo;
    private int altura, espera, semMira;
    private record Tentativa(BlockPos base,BlockPos alvo) {}
    private final java.util.Map<Tentativa,Integer> semVisao=new java.util.HashMap<>();

    boolean podeTentar(BlockPos inicio,BlockPos destino) {
        return semVisao.getOrDefault(new Tentativa(inicio,destino),Integer.MIN_VALUE)<=mob.tickCount;
    }

    private Trabalho.Estado recuperarMira(ServerLevel n,BlockPos pes) {
        if (++semMira>16) {
            // Desça antes de replanejar. Outra base continua disponível.
            semVisao.values().removeIf(fim->fim<=mob.tickCount);
            semVisao.put(new Tentativa(base,alvo),mob.tickCount+1200);
            interromper();
            return Trabalho.Estado.TRABALHANDO;
        }
        var centro=Vec3.atBottomCenterOf(pes);
        // A previsão serve só para guiar os pés. O corte exige o raio real.
        for (int i=0;i<=4;i++) {
            var pos=centro.add(i==1?0.13:i==2?-0.13:0,0,i==3?0.13:i==4?-0.13:0);
            if (Quebra.miraDeEscavacao(n,mob,alvo,pos.add(0,mob.getEyeHeight(),0))==null) continue;
            mob.getMoveControl().setWantedPosition(pos.x,pos.y,pos.z,Bot.PASSO*0.4);
            break;
        }
        return Trabalho.Estado.TRABALHANDO;
    }

    private boolean descendo;
    private String erro;

    Pilar(Mochila bolsa) {
        this.bolsa=bolsa;
        mob=bolsa.corpo;
        quebra=new Quebra(bolsa);
        passarela=new PassarelaPilar(bolsa);
    }
    boolean ativo() { return base!=null; }
    BlockPos base() { return base; }
    boolean ocupa(BlockPos p) {
        if (!ativo()) return false;
        if (p.getX()==base.getX() && p.getZ()==base.getZ())
            return p.getY()>=base.getY() && p.getY()<base.getY()+postos.size();
        return passarela.ocupa(topo(),p);
    }
    boolean integro() {
        var n=(ServerLevel)mob.level();
        if (!ativo() || !Caminho.piso(n,base.below()) || !Caminho.seguro(n,base.above(postos.size()))) return false;
        for (int i=0;i<postos.size();i++) {
            var p=base.above(i);
            if (!bolsa.apoioDoPilar(p,postos.get(i)) || !laterais(n,p) || !bolsa.podeQuebrar(n,p)) return false;
        }
        return passarela.integra(topo());
    }
    private BlockPos topo() { return base.above(postos.size()); }

    /**
     * Só após uma quebra confirmada. Procure primeiro sem mover os pés e
     * depois por custo em blocos. Nenhum plano substitui a mira real no tick.
     */
    BlockPos proximo(Predicate<BlockPos> serve,Predicate<BlockPos> construir,Predicate<BlockPos> retorno) {
        if (!ativo() || descendo || !mob.onGround() || postos.size()!=altura || !integro()) return null;
        var n=(ServerLevel)mob.level();
        var pes=passarela.ponta(topo());
        if (!mob.blockPosition().equals(pes)) return null;
        int disponiveis=Ponte.blocos(bolsa,false);
        int subir=0;
        while (passarela.tamanho()==0 && subir<disponiveis && altura+subir<12) {
            var p=pes.above(subir);
            if (!construir.test(p) || !livre(bolsa,p)) break;
            subir++;
        }
        int alcance=Math.min(PassarelaPilar.LIMITE-passarela.tamanho(),disponiveis);
        int raio=5+alcance;
        var opcoes=new ArrayList<BlockPos>();
        for (var v:BlockPos.betweenClosed(pes.offset(-raio,0,-raio),pes.offset(raio,subir+6,raio))) {
            if (!n.isLoaded(v)) continue;
            var b=n.getBlockState(v);
            if (b.isAir() || b.hasBlockEntity() || !b.getFluidState().isEmpty() || b.getDestroySpeed(n,v)<0) continue;
            var p=v.immutable();
            if (!bolsa.podeQuebrar(n,p) || bolsa.ponte(p) || !Vedacao.vizinhos(n,p).isEmpty()
                    || !serve.test(p) || Caminho.pisoDeJogador(n,p) || !n.isLoaded(p.above())
                    || n.getBlockState(p.above()).getBlock() instanceof net.minecraft.world.level.block.FallingBlock) continue;
            opcoes.add(p);
        }
        if (opcoes.isEmpty()) return null;
        opcoes.sort(Comparator.comparingInt((BlockPos p)->p.getY()).reversed().thenComparingDouble(p->p.distSqr(pes)));
        for (int custo=0;custo<=Math.min(disponiveis,subir+alcance);custo++) {
            for (int h=Math.min(custo,subir);h>=Math.max(0,custo-alcance);h--) {
                int lateral=custo-h;
                for (var d:Direction.Plane.HORIZONTAL) {
                    if (lateral>0 && !passarela.aceita(d)) continue;
                    var pos=pes.above(h).relative(d,lateral);
                    var olho=custo==0 ? mob.getEyePosition() : Vec3.atBottomCenterOf(pos).add(0,mob.getEyeHeight(),0);
                    for (var p:opcoes) {
                        if (p.getY()<pos.getY() || p.distSqr(pos)>58 || Quebra.pontoDeCorte(n,mob,p,olho)==null) continue;
                        if (!livreAte(n,pes.above(h),d,lateral,construir) || !retorno.test(p)) continue;
                        altura+=h;
                        passarela.planejar(d,lateral);
                        alvo=p;
                        espera=0;
                        return p;
                    }
                    if (lateral==0) break;
                }
            }
        }
        return null;
    }

    private boolean livreAte(ServerLevel n,BlockPos inicio,Direction d,int distancia,Predicate<BlockPos> construir) {
        for (int i=1;i<=distancia;i++) {
            var p=inicio.relative(d,i).below();
            if (!construir.test(p) || !livre(bolsa,p) || !Vedacao.vizinhos(n,p).isEmpty()
                    || p.above().equals(Caminho.evitar(mob))) return false;
        }
        return true;
    }

    String erro() { return erro; }
    String status() {
        return ativo() ? (descendo ? " • Desmontando pilar " : " • Pilar ")+postos.size()+"/"+altura
            +(passarela.ativa()?" • Passarela "+passarela.tamanho():"") : "";
    }
    void iniciar(BlockPos inicio,BlockPos destino,int h) {
        base=inicio.immutable();
        alvo=destino.immutable();
        altura=h;
        semMira=0;
        descendo=false;
        espera=0;
    }
    void interromper() {
        quebra.limpar();
        passarela.cancelar();
        descendo=true;
        espera=0;
        if (postos.isEmpty()) base=null;
    }
    private Trabalho.Estado falha(String texto) {
        erro=texto;
        interromper();
        return Trabalho.Estado.PAUSADO;
    }

    static boolean livre(Mochila bolsa,BlockPos p) {
        var n=(ServerLevel)bolsa.corpo.level();
        if (!bolsa.podeQuebrar(n,p) || !n.getBlockState(p).isAir()
                || !Caminho.livre(n,p.above()) || !Caminho.livre(n,p.above(2))
                || !n.getEntities(bolsa.corpo,new AABB(p)).isEmpty()) return false;
        return laterais(n,p);
    }
    private static boolean laterais(ServerLevel n,BlockPos p) {
        for (var d:Direction.Plane.HORIZONTAL) {
            var v=p.relative(d);
            if (!n.isLoaded(v) || !n.getFluidState(v).isEmpty() || n.getBlockState(v).hasBlockEntity()) return false;
        }
        return true;
    }

    // null libera a tarefa para quebrar o alvo ou procurar o seguinte.
    Trabalho.Estado tick(BlockPos atual) {
        if (!ativo()) return null;
        var n=(ServerLevel)mob.level();
        mob.getNavigation().stop();
        if (!descendo && (!alvo.equals(atual) || !n.isLoaded(alvo) || n.getBlockState(alvo).isAir())) interromper();
        if (!ativo()) return null;
        if (quebra.esperar()) return Trabalho.Estado.TRABALHANDO;
        if (++espera>160) return falha("Pilar bloqueado. Confira a base em "+base.toShortString()+".");
        var pes=topo();
        // Um resgate pode levar o ajudante a outro chão. Nunca remova blocos de longe.
        if (descendo && mob.onGround() && !mob.blockPosition().equals(pes)
                && Caminho.seguro(n,mob.blockPosition()) && !ocupa(mob.blockPosition().below())) {
            passarela.limpar();
            postos.clear();
            interromper();
            return null;
        }
        if (passarela.ativa() && postos.size()==altura) {
            if (!integro() || mob.isNoGravity() || mob.isInWater() || mob.isInLava())
                return falha("Confira o pilar e a passarela antes de continuar.");
            if (!mob.onGround()) return Trabalho.Estado.TRABALHANDO;
            if (descendo || !passarela.pronta(pes)) {
                int antes=passarela.tamanho();
                String causa=passarela.avancar(pes,descendo,quebra);
                if (causa!=null) return falha(causa);
                if (antes!=passarela.tamanho()) espera=0;
                return Trabalho.Estado.TRABALHANDO;
            }
            pes=passarela.ponta(pes);
        }
        var piso=pes.below();
        if (!Caminho.piso(n,piso) || !Caminho.piso(n,base.below())
                || (passarela.tamanho()==0 && !postos.isEmpty() && !bolsa.apoioDoPilar(piso,postos.getLast())))
            return falha("O apoio do pilar mudou. Confira a coluna em "+piso.toShortString()+".");
        if (mob.isNoGravity() || mob.isInWater() || mob.isInLava())
            return falha("Preciso de apoio seco para o pilar.");
        if (mob.onGround()) {
            if (!mob.blockPosition().equals(pes)) {
                if (!postos.isEmpty()) return falha("Saí do pilar. Confira o apoio antes de continuar.");
                if (descendo) { base=null; return null; }
                return falha("Não cheguei à base do pilar.");
            }
            if (descendo && postos.isEmpty()) { base=null; return null; }
            if (mob.position().distanceToSqr(Vec3.atBottomCenterOf(pes))>0.025) {
                mob.getMoveControl().setWantedPosition(pes.getX()+0.5,pes.getY(),pes.getZ()+0.5,Bot.PASSO);
                return Trabalho.Estado.TRABALHANDO;
            }
            if (descendo) {
                // A única quebra sob os pés é do próprio pilar, com piso firme um bloco abaixo.
                if (Caminho.pisoDeJogador(n,piso) || !Caminho.piso(n,piso.below()) || !laterais(n,piso) || !bolsa.podeQuebrar(n,piso)
                        || !n.getEntities(mob,new AABB(pes)).isEmpty()
                        || (postos.size()>1 && !bolsa.apoioDoPilar(piso.below(),postos.get(postos.size()-2))))
                    return falha("Descida insegura. Confira os blocos e entidades no pilar.");
                var mira=Quebra.pontoDeCorte(n,mob,piso);
                if (mira==null) return falha("Sem visão para desmontar o pilar.");
                switch (quebra.recolherApoio(piso,mira)) {
                    case QUEBROU -> { postos.removeLast(); bolsa.desmarcarPonte(piso); espera=0; }
                    case LOTADO -> { return falha("Libere espaço para recolher o pilar."); }
                    case FERRAMENTA -> { return falha("Preciso de ferramenta para desmontar o pilar."); }
                    case BLOQUEADO -> { return falha("Pilar protegido. Confira a área."); }
                    default -> {}
                }
            } else if (postos.size()==altura) {
                if (!integro()) return falha("Pilar alterado. Verifique se a descida está livre.");
                if (!Vedacao.vizinhos(n,alvo).isEmpty()) return falha("Surgiu líquido junto ao alvo do pilar.");
                if (Quebra.miraDeEscavacao(n,mob,alvo,mob.getEyePosition())==null) return recuperarMira(n,pes);
                semMira=0;
                espera=0;
                return null;
            } else {
                if (!livre(bolsa,pes) || Ponte.blocos(bolsa,false)<altura-postos.size())
                    return falha("Pilar obstruído ou sem blocos. Reponha pedra ou terra.");
                mob.getJumpControl().jump();
            }
        } else if (!descendo && postos.size()<altura && mob.getY()>=pes.getY()+1.0) {
            int slot=Ponte.slotMaterial(bolsa,false);
            var mira=Quebra.pontoDeColocacao(n,mob,piso,pes,mob.getEyePosition());
            if (slot<0 || !livre(bolsa,pes) || mira==null || !bolsa.podeQuebrar(n,piso)
                    || mob.getBoundingBox().intersects(new AABB(pes)) || !mob.blockPosition().equals(pes.above()))
                return falha("Não consegui colocar o próximo bloco do pilar com segurança.");
            var bloco=((BlockItem)bolsa.getItem(slot).getItem()).getBlock();
            mob.getLookControl().setLookAt(mira.x,mira.y,mira.z);
            if (!n.setBlockAndUpdate(pes,bloco.defaultBlockState())) return falha("Não consegui subir o pilar.");
            bolsa.consumirBloco(slot);
            bolsa.marcarPonte(pes);
            postos.add(bloco);
            mob.swing(InteractionHand.MAIN_HAND,SwingAnimation.DEFAULT,true);
            espera=0;
        }
        return Trabalho.Estado.TRABALHANDO;
    }

    void salvar(CompoundTag n) {
        if (postos.isEmpty()) return;
        n.putLong("pilarBase",base.asLong());
        passarela.salvar(n);
        for (int i=0;i<postos.size();i++) n.putString("pilar"+i,BuiltInRegistries.BLOCK.getKey(postos.get(i)).toString());
    }
    void carregar(CompoundTag n) {
        postos.clear();
        semVisao.clear();
        passarela.limpar();
        interromper();
        if (!n.contains("pilarBase")) return;
        var origem=BlockPos.of(n.getLongOr("pilarBase",0));
        for (int i=0;i<12;i++) {
            String nome=n.getStringOr("pilar"+i,"");
            if (nome.isEmpty() || !bolsa.ponte(origem.above(i))) break;
            for (var item:Ponte.MATERIAIS) if (item instanceof BlockItem bi
                    && BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString().equals(nome)) postos.add(bi.getBlock());
            if (postos.size()!=i+1) break;
        }
        if (!postos.isEmpty()) { base=origem; altura=postos.size(); passarela.carregar(n,topo()); }
    }
}
