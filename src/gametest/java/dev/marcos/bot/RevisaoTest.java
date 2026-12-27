package dev.marcos.bot;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;

public class RevisaoTest {
    private Bot bot(GameTestHelper t) {
        t.setBlock(2, 0, 3, Blocks.STONE);
        var corpo = t.spawn(EntityTypes.EVOKER, 2, 1, 3);
        Bot.prepararCorpo(corpo);
        return new Bot(corpo);
    }

    @GameTest
    public void reorganizarAMochila(GameTestHelper t) {
        var a = bot(t);
        var p = t.makeMockPlayer(GameType.SURVIVAL);
        p.snapTo(a.corpo().getX(), a.corpo().getY(), a.corpo().getZ(), 0, 0);
        a.bolsa.setItem(12, new ItemStack(Items.OAK_LOG, 7));
        a.bolsa.guardar(new ItemStack(Items.BIRCH_LOG, 11));
        var menu = new MenuBot(1, p.getInventory(), p, a.bolsa, () -> {});
        menu.clicked(0, 0, ContainerInput.PICKUP, p);
        menu.clicked(15, 0, ContainerInput.PICKUP, p);
        menu.removed(p);
        t.assertTrue(a.bolsa.getItem(15).getCount() == 11, "Os cliques não deslocaram a pilha");
        var bau = new SimpleContainer(3);
        a.bolsa.depositar(bau);
        t.assertTrue(bau.countItem(Items.BIRCH_LOG) == 11 && bau.countItem(Items.OAK_LOG) == 0,
            "Ao mudar o espaço da carga, chegaram " + bau.countItem(Items.BIRCH_LOG) + " de 11 troncos ao baú");
        t.succeed();
    }

    @GameTest
    public void considerarEficiencia(GameTestHelper t) {
        var a = bot(t);
        var rapida = new ItemStack(Items.IRON_PICKAXE);
        rapida.enchant(t.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.EFFICIENCY), 4);
        a.bolsa.setItem(0, rapida);
        a.bolsa.setItem(1, new ItemStack(Items.DIAMOND_PICKAXE));
        Oficina.preparar(a.bolsa, Blocks.STONE.defaultBlockState(), true);
        t.assertTrue(a.corpo().getMainHandItem().is(Items.IRON_PICKAXE),
            "Ignorou Eficiência IV e equipou a picareta mais lenta");
        t.succeed();
    }

    @GameTest
    public void protegerAsDuasMetadesDoBau(GameTestHelper t) {
        var a = bot(t);
        var mundo = t.getLevel();
        var canto = Escavar.canto(a.corpo().getBlockX() >> 4, a.corpo().getBlockZ() >> 4);
        var dentro = canto.offset(0, mundo.getMaxY()-8, 3);
        var fora = dentro.west();
        var estado = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        mundo.setBlock(fora, estado.setValue(ChestBlock.TYPE, ChestType.LEFT), 2);
        mundo.setBlock(dentro, estado.setValue(ChestBlock.TYPE, ChestType.RIGHT), 2);
        a.marcarBau(fora.west(3));
        a.marcarBau(fora);
        t.assertTrue(!a.marcarBau(dentro) && a.rede.total()==2,"Cadastrou duas vezes o mesmo baú duplo");
        var c = Deposito.abrir(a.bolsa, fora);
        boolean duplo = c != null && c.getContainerSize() == 54;
        boolean protegida = a.bauNaArea(canto);
        a.marcarBau(null);
        a.iniciar(new Escavar(a.bolsa, canto, dentro.getY()));
        boolean recusou = !a.marcarBau(fora);
        mundo.removeBlock(fora, false);
        mundo.removeBlock(dentro, false);
        t.assertTrue(duplo, "O cenário não formou um baú duplo");
        t.assertTrue(protegida, "A seleção aceitou uma chunk com a outra metade do baú vinculado");
        t.assertTrue(recusou, "Permitiu vincular o baú dentro da área já selecionada e em escavação");
        t.succeed();
    }

    @GameTest
    public void descarteSemMorte(GameTestHelper t) {
        var p = (ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        var pos = t.absolutePos(new BlockPos(3, 2, 3));
        p.snapTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, 0, 0);
        var fonte = p.createCommandSourceStack().withSuppressedOutput();
        var comandos = t.getLevel().getServer().getCommands();
        comandos.performPrefixedCommand(fonte, "bot chamar");
        var a = BotMod.atual(p);
        a.bolsa.setItem(1, new ItemStack(Items.IRON_INGOT, 4));
        a.bolsa.setItem(Mochila.MAO, new ItemStack(Items.DIAMOND_AXE));
        a.bolsa.setItem(40, new ItemStack(Items.SHIELD));
        a.corpo().discard();
        comandos.performPrefixedCommand(fonte, "bot chamar");
        var b = BotMod.atual(p);
        boolean salvo = b.bolsa.getItem(1).getCount() == 4 && b.bolsa.getItem(Mochila.MAO).is(Items.DIAMOND_AXE)
            && b.bolsa.getItem(40).is(Items.SHIELD);
        comandos.performPrefixedCommand(fonte, "bot remover");
        t.assertTrue(salvo, "O descarte sem morte apagou os equipamentos e a mochila");
        t.succeed();
    }

    @GameTest(maxTicks = 3500)
    public void passarPorCercaAlta(GameTestHelper t) {
        var a = bot(t);
        var corpo = a.corpo();
        var mundo = t.getLevel();
        var canto = Escavar.canto(corpo.getBlockX() >> 4, corpo.getBlockZ() >> 4);
        var p = canto.offset(7, mundo.getMaxY()-3, 7);
        mundo.setBlockAndUpdate(p, Blocks.OAK_FENCE.defaultBlockState());
        for (int i=1; i<=8; i++) mundo.setBlockAndUpdate(p.west(i).below(), Blocks.STONE.defaultBlockState());
        corpo.snapTo(p.getX()-0.5, p.getY(), p.getZ()+0.5, 0, 0);
        a.bolsa.setItem(7, new ItemStack(Items.IRON_AXE));
        var esc = new Escavar(a.bolsa, canto, p.getY());
        t.onEachTick(() -> {
            var estado = esc.tick();
            boolean quebrou = mundo.getBlockState(p).isAir();
            if (estado == Trabalho.Estado.PAUSADO || quebrou) {
                mundo.removeBlock(p, false);
                for (int i=1; i<=8; i++) mundo.removeBlock(p.west(i).below(), false);
                corpo.discard();
                t.assertTrue(quebrou && a.bolsa.copia().countItem(Items.OAK_FENCE) == 1,
                    "Não passou da cerca de 1,5 bloco. " + esc.bloqueio());
                t.succeed();
            }
        });
    }
    @GameTest
    public void retirarParteDaCarga(GameTestHelper t) {
        var a = bot(t);
        var p = t.makeMockPlayer(GameType.SURVIVAL);
        p.snapTo(a.corpo().getX(), a.corpo().getY(), a.corpo().getZ(), 0, 0);
        a.bolsa.setItem(7, new ItemStack(Items.OAK_LOG, 7));
        a.bolsa.guardar(new ItemStack(Items.OAK_LOG, 9));
        var menu = new MenuBot(1, p.getInventory(), p, a.bolsa, () -> {});
        menu.clicked(7, 0, ContainerInput.PICKUP, p);
        menu.clicked(11, 0, ContainerInput.PICKUP, p);
        menu.removed(p);
        var bau = new SimpleContainer(1);
        a.bolsa.depositar(bau);
        t.assertTrue(bau.countItem(Items.OAK_LOG) == 9 && a.bolsa.copia().countItem(Items.OAK_LOG) == 7,
            "O baú deve receber só os nove troncos da coleta, mesmo após mover uma pilha mista");
        a.bolsa.guardar(new ItemStack(Items.BIRCH_LOG, 4));
        var outro = new MenuBot(2, p.getInventory(), p, a.bolsa, () -> {});
        outro.quickMoveStack(p, 0);
        outro.removed(p);
        t.assertTrue(p.getInventory().countItem(Items.BIRCH_LOG) == 4 && !a.bolsa.temCarga(),
            "A retirada pelo dono deixou itens fantasmas para entrega");
        t.succeed();
    }

    @GameTest
    public void ferramentaRapidaNaoPodeIgnorarNivel(GameTestHelper t) {
        var a = bot(t);
        var rapida = new ItemStack(Items.IRON_PICKAXE);
        rapida.enchant(t.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
            .getOrThrow(Enchantments.EFFICIENCY), 5);
        a.bolsa.setItem(0, rapida);
        a.bolsa.setItem(1, new ItemStack(Items.DIAMOND_PICKAXE));
        Oficina.preparar(a.bolsa, Blocks.OBSIDIAN.defaultBlockState(), true);
        t.assertTrue(a.corpo().getMainHandItem().is(Items.DIAMOND_PICKAXE),
            "A picareta rápida não pode quebrar obsidiana");
        t.succeed();
    }
    @GameTest
    public void naoDuplicarNaMorte(GameTestHelper t) {
        var p = (ServerPlayer)t.makeMockServerPlayer(GameType.SURVIVAL);
        var pos = t.absolutePos(new BlockPos(3, 2, 3));
        p.snapTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, 0, 0);
        var fonte = p.createCommandSourceStack().withSuppressedOutput();
        var comandos = t.getLevel().getServer().getCommands();
        comandos.performPrefixedCommand(fonte, "bot chamar");
        var a = BotMod.atual(p);
        a.bolsa.setItem(1, new ItemStack(Items.IRON_INGOT, 4));
        a.bolsa.setItem(Mochila.MAO, new ItemStack(Items.DIAMOND_AXE));
        a.bolsa.setItem(40, new ItemStack(Items.SHIELD));
        // A segunda chamada grava os itens também no estado persistente.
        comandos.performPrefixedCommand(fonte, "bot chamar");
        var antigo = BotMod.atual(p);
        antigo.corpo().kill(t.getLevel());
        comandos.performPrefixedCommand(fonte, "bot chamar");
        var b = BotMod.atual(p);
        boolean vazio = b.bolsa.ocupados() == 0 && b.bolsa.getItem(40).isEmpty();
        comandos.performPrefixedCommand(fonte, "bot remover");
        t.assertTrue(vazio && p.getInventory().countItem(Items.DIAMOND_AXE) == 0,
            "Itens do corpo morto reapareceram ao chamar um novo ajudante");
        t.succeed();
    }
}
