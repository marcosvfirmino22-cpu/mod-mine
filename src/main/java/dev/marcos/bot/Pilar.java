package dev.marcos.bot;

import java.util.ArrayList;
import java.util.List;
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
    private final List<Block> postos=new ArrayList<>();
    private BlockPos base, alvo;
    private int altura, espera;
    private boolean descendo;
    private String erro;

    Pilar(Mochila bolsa) {
        this.bolsa=bolsa;
        mob=bolsa.corpo;
        quebra=new Quebra(bolsa);
    }
    boolean ativo() { return base!=null; }
    BlockPos base() { return base; }
    boolean ocupa(BlockPos p) {
        return ativo() && p.getX()==base.getX() && p.getZ()==base.getZ()
            && p.getY()>=base.getY() && p.getY()<base.getY()+postos.size();
    }
    boolean integro() {
        var n=(ServerLevel)mob.level();
        if (!ativo() || !Caminho.piso(n,base.below()) || !Caminho.seguro(n,base.above(postos.size()))) return false;
        for (int i=0;i<postos.size();i++) {
            var p=base.above(i);
            if (!n.getBlockState(p).is(postos.get(i)) || !laterais(n,p) || !bolsa.podeQuebrar(n,p)) return false;
        }
        return true;
    }
    String erro() { return erro; }
    String status() {
        return ativo() ? (descendo ? " • Desmontando pilar " : " • Pilar ")+postos.size()+"/"+altura : "";
    }
    void iniciar(BlockPos inicio,BlockPos destino,int h) {
        base=inicio.immutable();
        alvo=destino.immutable();
        altura=h;
        descendo=false;
        espera=0;
    }
    void interromper() {
        quebra.limpar();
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
        var pes=base.above(postos.size());
        // Um resgate pode levar o ajudante a outro chão. Nunca remova blocos de longe.
        if (descendo && mob.onGround() && !mob.blockPosition().equals(pes)
                && Caminho.seguro(n,mob.blockPosition()) && !ocupa(mob.blockPosition().below())) {
            postos.clear();
            interromper();
            return null;
        }
        var piso=pes.below();
        if (!Caminho.piso(n,piso) || !Caminho.piso(n,base.below())
                || (!postos.isEmpty() && !n.getBlockState(piso).is(postos.getLast())))
            return falha("O apoio do pilar mudou. Confira a coluna.");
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
                if (!Caminho.piso(n,piso.below()) || !laterais(n,piso) || !bolsa.podeQuebrar(n,piso)
                        || !n.getEntities(mob,new AABB(pes)).isEmpty()
                        || (postos.size()>1 && !n.getBlockState(piso.below()).is(postos.get(postos.size()-2))))
                    return falha("Descida insegura. Confira os blocos e entidades no pilar.");
                var mira=Quebra.pontoDeCorte(n,mob,piso);
                if (mira==null) return falha("Sem visão para desmontar o pilar.");
                switch (quebra.cortar(piso,mira,true)) {
                    case QUEBROU -> { postos.removeLast(); bolsa.desmarcarPonte(piso); espera=0; }
                    case LOTADO -> { return falha("Libere espaço para recolher o pilar."); }
                    case FERRAMENTA -> { return falha("Preciso de ferramenta para desmontar o pilar."); }
                    case BLOQUEADO -> { return falha("Pilar protegido. Confira a área."); }
                    default -> {}
                }
            } else if (postos.size()==altura) {
                if (!integro()) return falha("Pilar alterado. Verifique se a descida está livre.");
                if (!Vedacao.vizinhos(n,alvo).isEmpty()) return falha("Surgiu líquido junto ao alvo do pilar.");
                if (Quebra.pontoDeCorte(n,mob,alvo)==null) return falha("Perdi a visão do alvo no pilar.");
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
        for (int i=0;i<postos.size();i++) n.putString("pilar"+i,BuiltInRegistries.BLOCK.getKey(postos.get(i)).toString());
    }
    void carregar(CompoundTag n) {
        postos.clear();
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
        if (!postos.isEmpty()) { base=origem; altura=postos.size(); }
    }
}
