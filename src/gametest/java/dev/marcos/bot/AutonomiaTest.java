package dev.marcos.bot;

import java.util.ArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

public class AutonomiaTest {
    private Bot bot(GameTestHelper t) {
        var corpo = t.spawn(EntityTypes.EVOKER, 2, 1, 3);
        Bot.prepararCorpo(corpo);
        return new Bot(corpo);
    }
    private static void piso(GameTestHelper t) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) t.setBlock(x, 0, z, Blocks.STONE);
    }

    @GameTest
    public void fabricarSemPerderMateriais(GameTestHelper t) {
        var b = bot(t).bolsa;
        b.setItem(8, new ItemStack(Items.OAK_LOG, 2));
        b.setItem(18, new ItemStack(Items.COBBLESTONE, 2));
        t.assertTrue(!Oficina.fabricar(b, Oficina.Tipo.PICARETA, Oficina.Material.PEDRA), "Fabricou sem pedra");
        t.assertTrue(b.getItem(8).getCount() == 2 && b.ocupados() == 2, "Perdeu insumos na tentativa");
        b.setItem(18, new ItemStack(Items.COBBLESTONE, 3));
        t.assertTrue(Oficina.preparar(b, Blocks.STONE.defaultBlockState(), true), "Não fez a picareta");
        t.assertTrue(b.corpo.getMainHandItem().is(Items.STONE_PICKAXE), "Não equipou picareta de pedra");
        var itens = b.copia();
        t.assertTrue(itens.countItem(Items.CRAFTING_TABLE) == 1 && itens.countItem(Items.STICK) == 2
            && itens.countItem(Items.OAK_PLANKS) == 2 && itens.countItem(Items.COBBLESTONE) == 0, "Saldo incorreto");
        b.setItem(18, new ItemStack(Items.DIAMOND, 3));
        t.assertTrue(!Oficina.preparar(b, Blocks.OBSIDIAN.defaultBlockState(), true), "Gastou diamantes sem ordem");
        t.assertTrue(Oficina.fabricar(b, Oficina.Tipo.PICARETA, Oficina.Material.DIAMANTE), "Não fez a ferramenta pedida");
        t.assertTrue(Oficina.preparar(b, Blocks.OBSIDIAN.defaultBlockState(), true)
            && b.corpo.getMainHandItem().is(Items.DIAMOND_PICKAXE), "Escolheu o nível errado");
        t.succeed();
    }

    @GameTest
    public void receitasDeApoio(GameTestHelper t) {
        var b = bot(t).bolsa;
        b.setItem(0, new ItemStack(Items.OAK_LOG, 10));
        b.setItem(1, new ItemStack(Items.IRON_INGOT, 6));
        for (var tipo : new Oficina.Tipo[]{Oficina.Tipo.MACHADO, Oficina.Tipo.PA, Oficina.Tipo.ENXADA})
            t.assertTrue(Oficina.fabricar(b, tipo, Oficina.Material.FERRO), "Erro na receita de " + tipo.nome);
        t.assertTrue(b.copia().countItem(Items.IRON_INGOT) == 0 && b.copia().countItem(Items.CRAFTING_TABLE) == 1,
            "Saldo incorreto após receitas");
        t.succeed();
    }

    @GameTest
    public void mochilaEPersistencia(GameTestHelper t) {
        var a = bot(t);
        var p = t.makeMockPlayer(GameType.SURVIVAL);
        p.snapTo(a.corpo().getX(), a.corpo().getY(), a.corpo().getZ(), 0, 0);
        var menu = new MenuBot(1, p.getInventory(), p, a.bolsa, () -> {});
        t.assertTrue(menu.stillValid(p) && menu.slots.size() == 81, "Menu incompatível");
        t.assertTrue(menu.getSlot(36).mayPlace(new ItemStack(Items.IRON_HELMET))
            && !menu.getSlot(36).mayPlace(new ItemStack(Items.STICK)) && !menu.getSlot(44).mayPickup(p), "Equipamento inválido");
        a.bolsa.setItem(0, new ItemStack(Items.IRON_AXE));
        t.assertTrue(!menu.quickMoveStack(p, 0).isEmpty() && a.bolsa.getItem(0).isEmpty(), "Shift-clique não retirou item");
        t.assertTrue(p.getInventory().countItem(Items.IRON_AXE) == 1, "Não recebeu o machado");
        a.bolsa.setItem(32, new ItemStack(Items.OAK_LOG, 7));
        a.bolsa.setItem(36, new ItemStack(Items.IRON_HELMET));
        a.bolsa.setItem(40, new ItemStack(Items.SHIELD));
        a.bolsa.guardar(new ItemStack(Items.OAK_LOG, 5));
        a.marcarBau(new BlockPos(10, 64, -77));
        a.iniciar(new CortarMadeira(a.bolsa, 32, Madeira.BETULA));
        var dados = a.salvar();
        a.remover();
        var b = bot(t);
        b.carregar(dados);
        t.assertTrue(b.status().contains("betula") && b.status().contains("-77") && b.continuar(), "Perdeu tarefa ou base");
        var caixa = new SimpleContainer(1);
        caixa.setItem(0, new ItemStack(Items.OAK_LOG, 62));
        t.assertTrue(!b.bolsa.depositar(caixa) && caixa.getItem(0).getCount() == 64, "Depósito parcial incorreto");
        caixa.removeItemNoUpdate(0);
        t.assertTrue(b.bolsa.depositar(caixa) && caixa.getItem(0).getCount() == 3, "Perdeu ou duplicou sobra");
        t.assertTrue(b.bolsa.getItem(32).getCount() == 7 && b.bolsa.getItem(36).is(Items.IRON_HELMET)
            && b.bolsa.getItem(40).is(Items.SHIELD), "Perdeu itens do dono");
        t.succeed();
    }

    @GameTest(maxTicks = 150)
    public void especieFerramentaEBau(GameTestHelper t) {
        piso(t);
        t.setBlock(3, 1, 2, Blocks.OAK_LOG);
        t.setBlock(3, 2, 2, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        t.setBlock(5, 1, 3, Blocks.BIRCH_LOG);
        t.setBlock(5, 2, 3, Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        t.setBlock(1, 1, 3, Blocks.CHEST);
        var a = bot(t);
        var dono = t.spawn(EntityTypes.ARMOR_STAND, 7, 1, 7);
        a.bolsa.setItem(34, new ItemStack(Items.IRON_AXE));
        a.bolsa.setItem(3, new ItemStack(Items.STICK, 4));
        var pos = t.absolutePos(new BlockPos(1, 1, 3));
        a.marcarBau(pos);
        a.iniciar(new CortarMadeira(a.bolsa, 1, Madeira.BETULA));
        var entrega = new ArrayList<ItemStack>();
        t.onEachTick(() -> {
            a.tick(dono, entrega::add, texto -> {});
            if (!a.ocupado()) {
                t.assertTrue(entrega.isEmpty() && a.status().contains("Aguardando"), "Foi ao dono");
                t.assertTrue(Deposito.abrir(a.bolsa, pos).getItem(0).is(Items.BIRCH_LOG), "Não depositou bétula");
                t.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(3, 1, 2));
                t.assertTrue(a.corpo().getMainHandItem().getDamageValue() == 1
                    && a.bolsa.getItem(3).getCount() == 4, "Não usou o machado da mochila ou entregou insumos");
                t.succeed();
            }
        });
    }

    @GameTest(maxTicks = 700)
    public void escavacaoComLimites(GameTestHelper t) {
        var mundo = t.getLevel();
        var b = bot(t);
        var mob = b.corpo();
        var canto = Escavar.canto(mob.getBlockX() >> 4, mob.getBlockZ() >> 4);
        int altura = mundo.getMaxY()-15;
        var p = canto.offset(0, altura, 7);
        var fora = p.west();
        var fundo = p.below();
        mundo.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        mundo.setBlockAndUpdate(p.east(), Blocks.STONE.defaultBlockState());
        mundo.setBlockAndUpdate(fora, Blocks.STONE.defaultBlockState());
        mundo.setBlockAndUpdate(fundo, Blocks.STONE.defaultBlockState());
        mob.snapTo(p.getX()+0.5, altura+1, p.getZ()+0.5, 0, 0);
        var picareta = new ItemStack(Items.STONE_PICKAXE);
        picareta.setDamageValue(picareta.getMaxDamage()-1);
        b.bolsa.setItem(4, picareta);
        b.bolsa.setItem(5, new ItemStack(Items.OAK_LOG, 2));
        b.bolsa.setItem(6, new ItemStack(Items.COBBLESTONE, 3));
        var tarefa = new Escavar(b.bolsa, canto, altura);
        var salvo = new net.minecraft.nbt.CompoundTag();
        tarefa.salvar(salvo);
        var escavacao = Escavar.restaurar(b.bolsa, salvo);
        t.onEachTick(() -> {
            var estado = escavacao.tick();
            t.assertTrue(!mob.isNoGravity(), "Desligou a gravidade durante o serviço");
            t.assertTrue(estado != Trabalho.Estado.PAUSADO, "Interrompeu a escavação " + escavacao.bloqueio());
            if (estado == Trabalho.Estado.TERMINOU) {
                t.assertTrue(mundo.getBlockState(p).isAir() && mundo.getBlockState(p.east()).isAir(), "Não limpou a camada");
                t.assertTrue(mundo.getBlockState(fora).is(Blocks.STONE) && mundo.getBlockState(fundo).is(Blocks.STONE),
                    "Saiu da chunk ou ultrapassou a profundidade");
                t.assertTrue(b.bolsa.copia().countItem(Items.COBBLESTONE) == 2 && mob.getMainHandItem().getDamageValue() == 1,
                    "Não repôs a ferramenta quebrada ou errou os drops");
                t.assertTrue(!mob.isNoGravity(), "Ficou suspenso depois de sair");
                mundo.removeBlock(fora, false);
                mundo.removeBlock(fundo, false);
                mob.discard();
                t.succeed();
            }
        });
    }

    @GameTest
    public void protegeBauEAssinaturaDaChunk(GameTestHelper t) {
        var a = bot(t);
        var canto = Escavar.canto(-2, -1);
        t.assertTrue(Escavar.contem(canto, new BlockPos(-32, 0, -16)) && Escavar.contem(canto, new BlockPos(-17, 10, -1))
            && !Escavar.contem(canto, new BlockPos(-16, 0, -1)), "Limites negativos incorretos");
        var mundo = t.getLevel();
        var pos = a.corpo().blockPosition().atY(mundo.getMaxY()-5);
        mundo.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        var tarefa = new Escavar(a.bolsa, Escavar.canto(pos.getX()>>4, pos.getZ()>>4), pos.getY());
        tarefa.tick();
        t.assertTrue(tarefa.tick() == Trabalho.Estado.PAUSADO && mundo.getBlockState(pos).is(Blocks.CHEST),
            "Não protegeu o baú");
        mundo.removeBlock(pos, false);
        t.succeed();
    }
    @GameTest(maxTicks = 900)
    public void voltarAoPocoDepoisDeDepositar(GameTestHelper t) {
        var mundo = t.getLevel();
        var b = bot(t);
        var mob = b.corpo();
        var canto = Escavar.canto(mob.getBlockX() >> 4, mob.getBlockZ() >> 4);
        var p = canto.offset(15, mundo.getMaxY()-35, 7);
        var borda = p.east().north();
        var bau = borda.east().above();
        mundo.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        mundo.setBlockAndUpdate(p.below(), Blocks.DIRT.defaultBlockState());
        mundo.setBlockAndUpdate(borda, Blocks.STONE.defaultBlockState());
        mundo.setBlockAndUpdate(bau, Blocks.CHEST.defaultBlockState());
        mob.snapTo(borda.getX()+0.5, borda.getY()+1, borda.getZ()+0.5, 0, 0);
        for (int i = 0; i < 35; i++) b.bolsa.setItem(i, new ItemStack(Items.GLASS, 64));
        b.bolsa.setItem(Mochila.MAO, new ItemStack(Items.IRON_PICKAXE));
        b.marcarBau(bau);
        b.iniciar(new Escavar(b.bolsa, canto, p.getY()-1));
        var dono = t.spawn(EntityTypes.ARMOR_STAND, 1, 1, 1);
        boolean[] descarregou = {false};
        t.onEachTick(() -> {
            b.tick(dono, item -> t.assertTrue(false, "Entregou ao dono"), s -> {});
            var caixa = Deposito.abrir(b.bolsa, bau);
            t.assertTrue(!b.status().contains("Pausa"), b.status());
            if (caixa.countItem(Items.COBBLESTONE) == 1 && mundo.getBlockState(p.below()).is(Blocks.DIRT))
                descarregou[0] = true;
            if (!b.ocupado()) {
                t.assertTrue(descarregou[0] && caixa.countItem(Items.DIRT) == 1 && caixa.countItem(Items.COBBLESTONE) == 1,
                    "Faltou uma viagem ou perdeu a carga");
                t.assertTrue(caixa.countItem(Items.GLASS) == 0 && b.bolsa.copia().countItem(Items.IRON_PICKAXE) == 1,
                    "Depositou material do dono");
                t.assertTrue(b.status().contains("Aguardando"), "Não esperou junto ao baú");
                caixa.clearContent();
                mundo.removeBlock(bau, false);
                mundo.removeBlock(borda, false);
                mob.discard();
                t.succeed();
            }
        });
    }

    @GameTest
    public void comandosDoDono(GameTestHelper t) {
        piso(t);
        var p = (net.minecraft.server.level.ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        var pos = t.absolutePos(new BlockPos(2, 1, 4));
        p.snapTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, 0, 0);
        var fonte = p.createCommandSourceStack().withSuppressedOutput();
        var comandos = t.getLevel().getServer().getCommands();
        comandos.performPrefixedCommand(fonte, "bot chamar");
        var a = BotMod.atual(p);
        t.assertTrue(a != null && a.perto(p), "Não apareceu para o dono");
        comandos.performPrefixedCommand(fonte, "bot chunk selecionar");
        t.assertTrue(a.selecao != null && !a.ocupado(), "Seleção já começou a escavar ou falhou");
        comandos.performPrefixedCommand(fonte, "bot chunk iniciar");
        t.assertTrue(a.ocupado() && a.selecao == null && a.status().contains(" até "+p.level().getMinY()+" •"),
            "O comando sem Y deve iniciar de dentro da chunk até o limite inferior");
        comandos.performPrefixedCommand(fonte, "bot cancelar");
        t.assertTrue(!a.ocupado(), "Não cancelou a escavação");
        a.bolsa.setItem(3, new ItemStack(Items.OAK_LOG, 2));
        a.bolsa.setItem(8, new ItemStack(Items.COBBLESTONE, 3));
        comandos.performPrefixedCommand(fonte, "bot fabricar machado pedra");
        comandos.performPrefixedCommand(fonte, "bot madeira 32 carvalho");
        t.assertTrue(a.status().contains("carvalho") && a.bolsa.copia().countItem(Items.STONE_AXE) == 1,
            "Comando de coleta ou fabricação falhou");
        comandos.performPrefixedCommand(fonte, "bot chamar");
        var b = BotMod.atual(p);
        t.assertTrue(!a.vivo() && b.status().contains("Pausa") && b.bolsa.copia().countItem(Items.STONE_AXE) == 1,
            "Chamou duas vezes e perdeu o estado");
        comandos.performPrefixedCommand(fonte, "bot continuar");
        t.assertTrue(b.ocupado() && !b.status().contains("Pausa"), "Não retomou o serviço");
        comandos.performPrefixedCommand(fonte, "bot remover");
        t.assertTrue(BotMod.atual(p) == null && p.getInventory().countItem(Items.STONE_AXE) == 1, "Erro de devolução");
        t.succeed();
    }
    @GameTest(maxTicks = 10000)
    public void camadaCompletaEFundoIrregular(GameTestHelper t) {
        // As outras ilhas artificiais do lote já foram removidas quando esta camada é montada.
        piso(t);
        var mundo = t.getLevel();
        var b = bot(t);
        var mob = b.corpo();
        int y = mundo.getMaxY()-24;
        var canto = Escavar.canto(mob.getBlockX() >> 4, mob.getBlockZ() >> 4);
        var inicio = canto.offset(0, y, 0);
        var borda = inicio.west();
        var rocha = inicio.below();
        var protegido = rocha.below();
        var profundo = protegido.east(2);
        var tarefa = new Escavar(b.bolsa, canto, y-2);
        t.onEachTick(() -> {
            if (t.getTick() < 300) return;
            if (t.getTick() == 300) {
                mundo.setBlockAndUpdate(borda, Blocks.STONE.defaultBlockState());
                // Piso real de apoio. Duas aberturas na rocha dão vista para o fundo.
                for (int i=0; i<256; i++) if (i!=2 && i!=4)
                    mundo.setBlockAndUpdate(rocha.offset(i&15,0,i>>4), Blocks.BEDROCK.defaultBlockState());
                mundo.setBlockAndUpdate(protegido, Blocks.STONE.defaultBlockState());
                mundo.setBlockAndUpdate(profundo, Blocks.DIRT.defaultBlockState());
                mundo.setBlockAndUpdate(profundo.east(2), Blocks.DIRT.defaultBlockState());
                for (int i = 0; i < 256; i++) mundo.setBlockAndUpdate(inicio.offset(i&15, 0, i>>4), Blocks.DIRT.defaultBlockState());
                mob.snapTo(borda.getX()+0.5, y+1, borda.getZ()+0.5, 0, 0);
                b.bolsa.setItem(14, new ItemStack(Items.DIAMOND_SHOVEL));
            }
            var estado = tarefa.tick();
            t.assertTrue(!mob.isNoGravity(), "Voo durante a mineração");
            t.assertTrue(estado != Trabalho.Estado.PAUSADO, tarefa.descricao() + " " + tarefa.bloqueio() + " " + mob.position());
            if (estado == Trabalho.Estado.TERMINOU) {
                for (int i = 0; i < 256; i++) t.assertTrue(mundo.getBlockState(inicio.offset(i&15,0,i>>4)).isAir(), "Sobrou bloco " + i);
                t.assertTrue(mundo.getBlockState(borda).is(Blocks.STONE) && mundo.getBlockState(rocha).is(Blocks.BEDROCK)
                    && mundo.getBlockState(protegido).is(Blocks.STONE), "Saiu da área ou atravessou rocha matriz");
                t.assertTrue(b.bolsa.copia().countItem(Items.DIRT) == 258 && mob.getMainHandItem().getDamageValue() == 258,
                    "Contagem ou desgaste incorreto: " + b.bolsa.copia().countItem(Items.DIRT) + "/" + mob.getMainHandItem().getDamageValue());
                System.out.println("CAMADA_OK 256 blocos + 2 abaixo, 258 drops, borda e rocha matriz preservadas, tick " + t.getTick());
                mob.discard();
                mundo.removeBlock(borda, false);
                for (int i=0; i<256; i++) mundo.removeBlock(rocha.offset(i&15,0,i>>4), false);
                mundo.removeBlock(protegido, false);
                t.succeed();
            }
        });
    }

    @GameTest
    public void liquidoInterrompeSemQuebrar(GameTestHelper t) {
        var b = bot(t);
        var mundo = t.getLevel();
        var p = b.corpo().blockPosition().atY(mundo.getMaxY()-1);
        mundo.setBlockAndUpdate(p, Blocks.WATER.defaultBlockState());
        var tarefa = new Escavar(b.bolsa, Escavar.canto(p.getX()>>4,p.getZ()>>4), p.getY());
        t.assertTrue(tarefa.tick() == Trabalho.Estado.PAUSADO && mundo.getBlockState(p).is(Blocks.WATER), "Não parou diante da água");
        mundo.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
        t.succeed();
    }
    @GameTest(maxTicks = 120)
    public void semEspecieEscolheAMaisProxima(GameTestHelper t) {
        piso(t);
        var a = bot(t);
        t.setBlock(3, 1, 3, Blocks.OAK_LOG);
        t.setBlock(3, 2, 3, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        t.setBlock(5, 1, 4, Blocks.BIRCH_LOG);
        t.setBlock(5, 2, 4, Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        a.bolsa.setItem(1, new ItemStack(Items.STONE_AXE));
        var dono = t.spawn(EntityTypes.ARMOR_STAND, 1, 1, 1);
        var carga = new ArrayList<ItemStack>();
        a.pegarMadeira(1);
        t.onEachTick(() -> {
            a.tick(dono, carga::add, s -> {});
            if (!carga.isEmpty()) {
                t.assertTrue(carga.getFirst().is(Items.OAK_LOG), "Ignorou a mais próxima");
                t.assertBlockPresent(Blocks.BIRCH_LOG, new BlockPos(5, 1, 4));
                t.succeed();
            }
        });
    }

    @GameTest
    public void miraNaNeveFina(GameTestHelper t) {
        piso(t);
        var mob = bot(t).corpo();
        t.setBlock(2, 1, 3, Blocks.SNOW);
        var p = t.absolutePos(new BlockPos(2, 1, 3));
        mob.snapTo(p.getX()+0.5, p.getY()+1, p.getZ()+0.5, 0, 0);
        t.assertTrue(Quebra.pontoDeCorte(t.getLevel(), mob, p) != null, "Não enxergou a camada de neve");
        t.succeed();
    }
}
