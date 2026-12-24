package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class VooTest {
    @GameTest
    public void sonsPorAparencia(GameTestHelper t) {
        var ambiente=Aparencia.evento("entity.evoker.ambient");
        var dano=Aparencia.evento("entity.evoker.hurt");
        var morte=Aparencia.evento("entity.evoker.death");
        var aparencias=new Aparencia[]{Aparencia.PORCO,Aparencia.VACA,Aparencia.OVELHA,Aparencia.GALINHA,
            Aparencia.COELHO,Aparencia.ALDEAO,Aparencia.PAPAGAIO};
        String[] entidades={"pig","cow","sheep","chicken","rabbit","villager","parrot"};
        for (int i=0;i<aparencias.length;i++) {
            var somAmbiente=Aparencia.evento("entity."+entidades[i]+".ambient");
            var somDano=Aparencia.evento("entity."+entidades[i]+".hurt");
            var somMorte=Aparencia.evento("entity."+entidades[i]+".death");
            t.assertTrue(ambiente!=null && dano!=null && morte!=null
                && somAmbiente!=null && somDano!=null && somMorte!=null
                && Aparencia.somDoInvocador(aparencias[i],ambiente)==somAmbiente
                && Aparencia.somDoInvocador(aparencias[i],dano)==somDano
                && Aparencia.somDoInvocador(aparencias[i],morte)==somMorte,"Sons incorretos para "+aparencias[i]);
        }
        t.assertTrue(Aparencia.somDoInvocador(Aparencia.STEVE,ambiente)==null
            && Aparencia.somDoInvocador(Aparencia.STEVE,dano)==Aparencia.evento("entity.player.hurt")
            && Aparencia.somDoInvocador(Aparencia.STEVE,morte)==Aparencia.evento("entity.player.death")
            && Aparencia.somDoInvocador(Aparencia.PAPAGAIO,Aparencia.evento("entity.evoker.cast_spell"))==null,
            "Sobrou som de invocador ou som ambiente de Steve");
        var passoPorco=Aparencia.evento("entity.pig.step");
        var passoVaca=Aparencia.evento("entity.cow.step");
        var passoOvelha=Aparencia.evento("entity.sheep.step");
        var passoGalinha=Aparencia.evento("entity.chicken.step");
        var passoCoelho=Aparencia.evento("entity.rabbit.jump");
        var passoPapagaio=Aparencia.evento("entity.parrot.step");
        t.assertTrue(passoPorco!=null && passoVaca!=null && passoOvelha!=null && passoGalinha!=null
            && passoCoelho!=null && passoPapagaio!=null
            && Aparencia.somDePasso(Aparencia.PORCO)==passoPorco
            && Aparencia.somDePasso(Aparencia.VACA)==passoVaca
            && Aparencia.somDePasso(Aparencia.OVELHA)==passoOvelha
            && Aparencia.somDePasso(Aparencia.GALINHA)==passoGalinha
            && Aparencia.somDePasso(Aparencia.COELHO)==passoCoelho
            && Aparencia.somDePasso(Aparencia.PAPAGAIO)==passoPapagaio
            && Aparencia.somDePasso(Aparencia.ALDEAO)==null,"Passos incompatíveis com os eventos da versão");
        t.succeed();
    }

    @GameTest(maxTicks=300)
    public void quedaAltaSemDano(GameTestHelper t) {
        for (int x=0;x<8;x++) for (int z=0;z<8;z++) t.setBlock(x,10,z,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,3,24,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,6,11,6);
        float vida=mob.getHealth();
        t.onEachTick(()->{
            bot.tick(dono,s->{},s->{});
            if (mob.onGround() && bot.aparencia()==Aparencia.STEVE) {
                t.assertTrue(mob.getHealth()==vida && !mob.isNoGravity() && mob.fallDistance==0,
                    "A queda causou dano ou não restaurou a aparência: "+mob.getHealth()+" "+bot.aparencia());
                bot.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=300)
    public void quedasDuranteObraEIntervalo(GameTestHelper t) {
        for (int x=0;x<8;x++) for (int z=0;z<8;z++) t.setBlock(x,10,z,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,3,19,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.aparencia(Aparencia.VACA);
        bot.iniciarObra();
        t.assertTrue(bot.aparencia()==Aparencia.PAPAGAIO,"Não iniciou o modo de obra");
        var dono=t.spawn(EntityTypes.ARMOR_STAND,6,11,6);
        float vida=mob.getHealth();
        int[] etapa={0};
        long[] primeiroResgate={-1};
        t.onEachTick(()->{
            bot.tick(dono,s->{},s->{});
            t.assertTrue(mob.getHealth()==vida,"A queda causou dano");
            if (etapa[0]==0 && bot.vooAtivo()) {
                primeiroResgate[0]=t.getTick();
                etapa[0]=1;
            } else if (etapa[0]==1 && mob.onGround() && bot.aparencia()==Aparencia.VACA) {
                var inicio=t.absolutePos(new BlockPos(3,19,3));
                mob.teleportTo(inicio.getX()+0.5,inicio.getY(),inicio.getZ()+0.5);
                mob.setDeltaMovement(Vec3.ZERO);
                etapa[0]=2;
            } else if (etapa[0]==2 && bot.vooAtivo()) {
                t.assertTrue(t.getTick()-primeiroResgate[0]<60,"A segunda queda ocorreu fora do intervalo");
                etapa[0]=3;
            } else if (etapa[0]==3 && mob.onGround() && bot.aparencia()==Aparencia.VACA) {
                t.assertTrue(mob.getHealth()==vida,"A segunda queda causou dano");
                bot.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=300)
    public void voltaAparenciaOriginal(GameTestHelper t) {
        for (int x=1;x<=2;x++) t.setBlock(x,10,3,Blocks.STONE);
        for (int x=6;x<=7;x++) t.setBlock(x,10,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,2,11,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.aparencia(Aparencia.VACA);
        var destino=t.absolutePos(new BlockPos(6,11,3));
        t.assertTrue(bot.iniciarVooAutomatico(destino) && bot.aparencia()==Aparencia.PAPAGAIO,
            "Não transformou antes de voar ao outro lado do vão");
        var dono=t.spawn(EntityTypes.ARMOR_STAND,6,11,3);
        t.onEachTick(()->{
            bot.tick(dono,s->{},s->{});
            if (bot.aparencia()==Aparencia.VACA && mob.onGround()) {
                t.assertTrue(mob.getHealth()==mob.getMaxHealth() && !mob.isNoGravity(),
                    "Não pousou em segurança");
                bot.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=300)
    public void vooDesviaDeParedeFogoELava(GameTestHelper t) {
        for (int x=1;x<=2;x++) t.setBlock(x,10,3,Blocks.STONE);
        for (int x=6;x<=7;x++) t.setBlock(x,10,3,Blocks.STONE);
        for (int y=11;y<=14;y++) for (int z=2;z<=4;z++) t.setBlock(4,y,z,Blocks.STONE);
        t.setBlock(4,11,3,Blocks.LAVA);
        t.setBlock(4,11,4,Blocks.FIRE);
        var mob=t.spawn(EntityTypes.EVOKER,2,11,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.aparencia(Aparencia.GALINHA);
        var destino=t.absolutePos(new BlockPos(6,11,3));
        t.assertTrue(bot.iniciarVooAutomatico(destino),"Não iniciou o voo de desvio");
        var dono=t.spawn(EntityTypes.ARMOR_STAND,6,11,3);
        t.onEachTick(()->{
            bot.tick(dono,s->{},s->{});
            t.assertTrue(!mob.isInLava() && !mob.isOnFire()
                && t.getLevel().noCollision(mob,mob.getBoundingBox()),"O voo entrou em perigo ou atravessou um bloco");
            if (bot.aparencia()==Aparencia.GALINHA && mob.onGround()) {
                t.assertTrue(mob.getBlockX()>=t.absolutePos(new BlockPos(5,11,3)).getX(),
                    "Não alcançou o outro lado da parede: "+mob.blockPosition());
                bot.remover();
                t.succeed();
            }
        });
    }

    @GameTest
    public void vooNaoPeloComando(GameTestHelper t) {
        var p=(ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        Painel.responder(p,"chamar");
        var bot=BotMod.atual(p);
        t.assertTrue(bot!=null && bot.vooHabilitado(),"O voo automático não veio ligado");
        BotMod.executar(p,"voo nao");
        var estado=com.google.gson.JsonParser.parseString(Painel.responder(p,"estado")).getAsJsonObject();
        t.assertTrue(!bot.vooHabilitado() && !estado.get("voo").getAsBoolean(),
            "O comando não desativou o voo automático");
        BotMod.executar(p,"voo sim");
        t.assertTrue(bot.vooHabilitado(),"Não reativou o voo automático");
        BotMod.executar(p,"remover");
        t.succeed();
    }

    @GameTest(maxTicks=300)
    public void salvarCarregarDuranteVoo(GameTestHelper t) {
        for (int x=1;x<=2;x++) t.setBlock(x,10,3,Blocks.STONE);
        for (int x=6;x<=7;x++) t.setBlock(x,10,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,2,11,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.aparencia(Aparencia.OVELHA);
        var destino=t.absolutePos(new BlockPos(6,11,3));
        t.assertTrue(bot.iniciarVooAutomatico(destino),"Não iniciou o voo de salvamento");
        CompoundTag salvo=bot.salvar();
        bot.carregar(salvo);
        t.assertTrue(bot.aparencia()==Aparencia.PAPAGAIO && mob.isNoGravity(),
            "O carregamento perdeu o voo ou deixou o bot cair");
        var dono=t.spawn(EntityTypes.ARMOR_STAND,6,11,3);
        t.onEachTick(()->{
            bot.tick(dono,s->{},s->{});
            if (bot.aparencia()==Aparencia.OVELHA && mob.onGround()) {
                bot.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=300)
    public void trocarVisualDuranteVoo(GameTestHelper t) {
        for (int x=1;x<=2;x++) t.setBlock(x,10,3,Blocks.STONE);
        for (int x=6;x<=7;x++) t.setBlock(x,10,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,2,11,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.aparencia(Aparencia.PAPAGAIO);
        var destino=t.absolutePos(new BlockPos(6,11,3));
        t.assertTrue(bot.iniciarVooManual(destino),"Não iniciou o voo manual");
        bot.vooHabilitado(false);
        bot.aparencia(Aparencia.VACA);
        t.assertTrue(bot.vooAtivo() && mob.isNoGravity() && bot.aparencia()==Aparencia.PAPAGAIO,
            "A troca interrompeu o voo antes do pouso");
        var dono=t.spawn(EntityTypes.ARMOR_STAND,6,11,3);
        t.onEachTick(()->{
            bot.tick(dono,s->{},s->{});
            if (bot.aparencia()==Aparencia.VACA) {
                t.assertTrue(mob.onGround() && !mob.isNoGravity(),"Mudou o visual antes do pouso");
                bot.remover();
                t.succeed();
            }
        });
    }

    @GameTest
    public void salvarVooManual(GameTestHelper t) {
        for (int x=1;x<=2;x++) t.setBlock(x,10,3,Blocks.STONE);
        for (int x=6;x<=7;x++) t.setBlock(x,10,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,2,11,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.aparencia(Aparencia.PAPAGAIO);
        t.assertTrue(bot.iniciarVooManual(t.absolutePos(new BlockPos(6,11,3))),"Não iniciou voo manual");
        var salvo=bot.salvar();
        bot.carregar(salvo);
        t.assertTrue(bot.vooAtivo() && mob.isNoGravity() && bot.aparencia()==Aparencia.PAPAGAIO,
            "O voo manual não foi restaurado");
        bot.remover();
        t.succeed();
    }

    @GameTest(maxTicks=300)
    public void pararEmVooLiberaRegiaoAoPousar(GameTestHelper t) {
        for (int x=1;x<=2;x++) t.setBlock(x,10,3,Blocks.STONE);
        for (int x=6;x<=7;x++) t.setBlock(x,10,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,2,11,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        t.assertTrue(bot.iniciarVooAutomatico(t.absolutePos(new BlockPos(6,11,3))),"Não iniciou voo");
        bot.setSeguindo(false);
        var dono=t.spawn(EntityTypes.ARMOR_STAND,6,11,3);
        t.onEachTick(()->{
            bot.tick(dono,s->{},s->{});
            if (!bot.vooAtivo() && mob.onGround()) {
                t.assertTrue(bot.bolsa.regioes.ativas()==0,"Reserva não liberada depois de parar");
                bot.remover();
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks=500)
    public void entregaVoandoSemBlocosParaPonte(GameTestHelper t) {
        for (int x=0;x<=1;x++) t.setBlock(x,10,3,Blocks.STONE);
        for (int x=6;x<=7;x++) t.setBlock(x,10,3,Blocks.STONE);
        var mob=t.spawn(EntityTypes.EVOKER,1,11,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.bolsa.guardar(new ItemStack(Items.RAW_IRON,1));
        bot.iniciar(new Trabalho() {
            public Estado tick() { return Estado.TERMINOU; }
            public String descricao() { return "Coleta"; }
            public String bloqueio() { return ""; }
            public void salvar(CompoundTag n) {}
            public void cancelar() {}
            public void retomar() {}
        });
        var dono=t.spawn(EntityTypes.ARMOR_STAND,7,11,3);
        boolean[] voou={false};
        int[] entregue={0};
        t.onEachTick(()->{
            bot.tick(dono,item->{ if (item.is(Items.RAW_IRON)) entregue[0]+=item.getCount(); },s->{});
            voou[0]|=bot.vooAtivo();
            t.assertTrue(!bot.pausado(),"Pausou a entrega apesar da rota aérea: "+bot.status());
            if (entregue[0]>0) {
                t.assertTrue(entregue[0]==1 && voou[0] && !bot.bolsa.temCarga(),
                    "Não entregou a carga pelo voo");
                bot.remover();
                t.succeed();
            }
        });
    }

    @GameTest
    public void visualPapagaioManualPermanece(GameTestHelper t) {
        var mob=t.spawn(EntityTypes.EVOKER,2,1,3);
        Bot.prepararCorpo(mob);
        var bot=new Bot(mob);
        bot.aparencia(Aparencia.PAPAGAIO);
        var salvo=bot.salvar();
        bot.carregar(salvo);
        t.assertTrue(bot.aparencia()==Aparencia.PAPAGAIO && bot.vooHabilitado(),
            "A aparência de papagaio escolhida manualmente não foi preservada");
        bot.remover();
        t.succeed();
    }
}
