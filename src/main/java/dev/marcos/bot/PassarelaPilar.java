package dev.marcos.bot;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Extensão reta do topo. A volta recolhe uma peça por vez, sempre de outro apoio. */
final class PassarelaPilar {
    static final int LIMITE=4;
    private final Mochila bolsa;
    private final Ponte ponte;
    private final List<Block> pisos=new ArrayList<>();
    private Direction lado;
    private int comprimento;
    private int espera;

    PassarelaPilar(Mochila bolsa) {
        this.bolsa=bolsa;
        ponte=new Ponte(bolsa);
    }
    int tamanho() { return pisos.size(); }
    boolean ativa() { return !pisos.isEmpty() || comprimento>0; }
    void cancelar() { comprimento=0; espera=0; }
    void limpar() { cancelar(); pisos.clear(); lado=null; }
    boolean aceita(Direction d) { return pisos.isEmpty() || lado==d; }
    void planejar(Direction d,int distancia) {
        if (distancia>0) lado=d;
        comprimento=pisos.size()+distancia;
    }
    BlockPos ponta(BlockPos topo) { return pisos.isEmpty()?topo:topo.relative(lado,pisos.size()); }
    boolean ocupa(BlockPos topo,BlockPos p) {
        for (int i=1;i<=pisos.size();i++) if (topo.relative(lado,i).below().equals(p)) return true;
        return false;
    }

    boolean integra(BlockPos topo) {
        var n=(ServerLevel)bolsa.corpo.level();
        for (int i=0;i<pisos.size();i++) {
            var pes=topo.relative(lado,i+1);
            var p=pes.below();
            if (!Caminho.seguro(n,pes) || !n.getBlockState(p).is(pisos.get(i)) || !bolsa.ponte(p)
                    || !bolsa.podeQuebrar(n,p) || !Vedacao.vizinhos(n,p).isEmpty()) return false;
        }
        return true;
    }

    // Movimento curto sobre dois apoios já conferidos, sem saltar nem caminhar no vazio.
    private boolean chegou(BlockPos pes) {
        var mob=bolsa.corpo;
        var centro=Vec3.atBottomCenterOf(pes);
        if (mob.position().distanceToSqr(centro)<=0.025) return true;
        mob.getMoveControl().setWantedPosition(centro.x,centro.y,centro.z,Bot.PASSO);
        return false;
    }

    // Só devolve uma mensagem quando a operação deve pausar.
    String avancar(BlockPos topo,boolean voltar,Quebra quebra) {
        var mob=bolsa.corpo;
        var mundo=(ServerLevel)mob.level();
        var fim=ponta(topo);
        var anterior=pisos.isEmpty()?topo:fim.relative(lado.getOpposite());
        if (!mob.blockPosition().equals(fim) && !mob.blockPosition().equals(anterior))
            return "Saí da passarela do pilar. Confira o apoio.";
        if (espera>0) { espera--; return null; }
        if (voltar) {
            if (!chegou(anterior)) return null;
            var p=fim.below();
            if (Caminho.apoia(mob,p) || Caminho.pisoDeJogador(mundo,p)
                    || !mundo.getEntities(mob,new AABB(fim)).isEmpty())
                return "Libere a passarela em "+p.toShortString()+".";
            var mira=Quebra.pontoDeCorte(mundo,mob,p);
            if (mira==null) return "Sem visão para recolher a passarela.";
            switch (quebra.recolherApoio(p,mira)) {
                case QUEBROU -> { pisos.removeLast(); bolsa.desmarcarPonte(p); }
                case LOTADO -> { return "Libere espaço para recolher a passarela."; }
                case FERRAMENTA -> { return "Preciso de ferramenta para recolher a passarela."; }
                case BLOQUEADO -> { return "Passarela protegida. Confira a área."; }
                default -> {}
            }
        } else if (chegou(fim) && pisos.size()<comprimento) {
            var p=fim.relative(lado).below();
            if (!Pilar.livre(bolsa,p) || !Vedacao.vizinhos(mundo,p).isEmpty() || !ponte.reporDegrau(fim,p))
                return "Sem apoio ou material para a passarela em "+p.toShortString()+".";
            pisos.add(mundo.getBlockState(p).getBlock());
            espera=6;
        }
        return null;
    }

    boolean pronta(BlockPos topo) {
        return pisos.size()==comprimento && bolsa.corpo.position().distanceToSqr(Vec3.atBottomCenterOf(ponta(topo)))<=0.025;
    }

    void salvar(CompoundTag n) {
        if (pisos.isEmpty()) return;
        n.putString("passarelaLado",lado.name());
        for (int i=0;i<pisos.size();i++)
            n.putString("passarela"+i,BuiltInRegistries.BLOCK.getKey(pisos.get(i)).toString());
    }

    void carregar(CompoundTag n,BlockPos topo) {
        limpar();
        for (var d:Direction.Plane.HORIZONTAL) if (d.name().equals(n.getStringOr("passarelaLado",""))) lado=d;
        if (lado==null) return;
        for (int i=0;i<LIMITE;i++) {
            var nome=n.getStringOr("passarela"+i,"");
            if (nome.isEmpty() || !bolsa.ponte(topo.relative(lado,i+1).below())) break;
            for (var item:Ponte.MATERIAIS) if (item instanceof BlockItem bi
                    && BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString().equals(nome)) pisos.add(bi.getBlock());
            if (pisos.size()!=i+1) break;
        }
    }
}
