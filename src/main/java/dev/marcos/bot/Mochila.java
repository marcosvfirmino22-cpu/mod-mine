package dev.marcos.bot;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.level.block.state.BlockState;

/** 27 espaços, 9 atalhos e 5 equipamentos. O equipamento só existe no corpo. */
final class Mochila extends SimpleContainer {
    static final int MAO = 27;
    final Mob corpo;
    Bot bot;
    final Regioes regioes = new Regioes();
    // Não recolher o próprio piso como parte de um pedido de terra ou pedra.
    private final java.util.LinkedHashMap<Long,Block> pontes = new java.util.LinkedHashMap<>();
    void marcarPonte(BlockPos pos) {
        pontes.putLast(pos.asLong(),corpo.level().getBlockState(pos).getBlock());
        if (pontes.size()>4096) pontes.pollFirstEntry();
    }
    // Conserve o material colocado no registro, inclusive ao salvar em plena
    // transformação. Nunca aceite outro bloco apenas porque também é sólido.
    static boolean mesmoMaterial(ServerLevel mundo,BlockPos pos,Block original) {
        if (original==null || !Caminho.piso(mundo,pos)) return false;
        var atual=mundo.getBlockState(pos);
        if (atual.hasBlockEntity()) return false;
        return atual.is(original) || (original==Blocks.DIRT &&
            (atual.is(Blocks.GRASS_BLOCK) || atual.is(Blocks.MYCELIUM) || atual.is(Blocks.PODZOL)));
    }

    // Antes da 0.18.4 as pontes permanentes só guardavam coordenadas.
    // Nesse caso limite o desmonte aos materiais simples usados na obra.
    boolean trechoDePonte(BlockPos p) {
        if (!pontes.containsKey(p.asLong()) || barreiras.containsKey(p)) return false;
        var mundo=(ServerLevel)corpo.level();
        if (!mundo.isLoaded(p)) return false;
        var original=pontes.get(p.asLong());
        if (original==null) original=mundo.getBlockState(p).getBlock();
        return Ponte.MATERIAIS.contains(original.asItem()) && mesmoMaterial(mundo,p,original);
    }

    boolean apoioDoPilar(BlockPos p,Block original) {
        return pontes.containsKey(p.asLong()) && mesmoMaterial((ServerLevel)corpo.level(),p,original);
    }

    boolean ponte(BlockPos pos) {
        var bloco=barreiras.get(pos);
        if (bloco!=null && corpo.level().isLoaded(pos)) {
            if (mesmoMaterial((ServerLevel)corpo.level(),pos,bloco)) return true;
            barreiras.remove(pos);
        }
        return pontes.containsKey(pos.asLong());
    }
    int raio=Busca.PADRAO;
    ServerPlayer dono;

    boolean podeQuebrar(ServerLevel mundo, BlockPos pos) {
        return mundo.isLoaded(pos) && mundo.getWorldBorder().isWithinBounds(pos)
            && (dono == null || (dono.level() == mundo && dono.mayBuild() && !dono.isSpectator() && mundo.mayInteract(dono, pos)));
    }

    // Só o saldo da escavação pode complementar as provisões. O restante da carga
    // pertence aos pedidos. A conta acompanha a espécie, mesmo após mover uma pilha.
    private final Map<Item,Integer> escavados=new HashMap<>();
    boolean construirAoSeguir = true;
    /** Cavar, fazer degraus e pilar para chegar ao destino. */
    boolean cavar = true;
    boolean conterLiquidos = true;
    /** Barreiras colocadas contra líquidos, para recolher quando sobrarem. */
    final java.util.LinkedHashMap<BlockPos,Block> barreiras = new java.util.LinkedHashMap<>();

    int escavado(Item tipo) {
        int limite=escavados.getOrDefault(tipo,0);
        if (limite==0) return 0;
        int disponivel=0;
        for (int i=0;i<36;i++) if (getItem(i).is(tipo)) disponivel+=normalizar(i);
        if (limite>disponivel) escavados.put(tipo,disponivel);
        return Math.min(disponivel,limite);
    }

    private void descontar(Item tipo,int n) {
        escavados.computeIfPresent(tipo,(k,v)->v<=n ? null : v-n);
    }

    void consumirBloco(int slot) {
        var s=getItem(slot);
        if (normalizar(slot)==s.getCount()) descontar(s.getItem(),1);
        removeItem(slot,1);
    }

    int coletado(int i) { return normalizar(i); }
    void maoLivre() {
        if (!getItem(MAO).isDamageableItem()) return;
        for (int i = 0; i < 36; i++) if (!getItem(i).isDamageableItem()) {
            trocar(i, MAO);
            return;
        }
    }
    private final int[] carga = new int[36];
    private final ItemStack[] marca = new ItemStack[36];

    final Pilar pilar;
    void desmarcarPonte(BlockPos p) { pontes.remove(p.asLong()); }
    Mochila(Mob corpo) { super(41); this.corpo = corpo; pilar=new Pilar(this); }

    static EquipmentSlot equipamento(int i) {
        return switch (i) {
            case MAO -> EquipmentSlot.MAINHAND;
            case 36 -> EquipmentSlot.HEAD;
            case 37 -> EquipmentSlot.CHEST;
            case 38 -> EquipmentSlot.LEGS;
            case 39 -> EquipmentSlot.FEET;
            case 40 -> EquipmentSlot.OFFHAND;
            default -> null;
        };
    }

    @Override public ItemStack getItem(int i) {
        var e = equipamento(i);
        return e == null ? super.getItem(i) : corpo.getItemBySlot(e);
    }

    @Override public void setItem(int i, ItemStack item) {
        var e = equipamento(i);
        if (e == null) super.setItem(i, item);
        else {
            corpo.setItemSlot(e, item);
            corpo.setGuaranteedDrop(e);
            setChanged();
        }
        if (i < 36) normalizar(i);
    }

    @Override public ItemStack removeItem(int i, int n) {
        var s = getItem(i);
        var retirado = s.split(n);
        setItem(i, s.isEmpty() ? ItemStack.EMPTY : s);
        return retirado;
    }

    @Override public ItemStack removeItemNoUpdate(int i) {
        ItemStack s = getItem(i);
        setItem(i, ItemStack.EMPTY);
        return s;
    }

    private int normalizar(int i) {
        var s = getItem(i);
        if (s.isEmpty() || marca[i] == null || !ItemStack.isSameItemSameComponents(marca[i], s)) carga[i] = 0;
        return carga[i] = Math.min(carga[i], s.getCount());
    }

    private void marcar(int i, int n) {
        carga[i] = n;
        marca[i] = n > 0 ? getItem(i).copyWithCount(1) : null;
    }

    private void trocar(int a, int b) {
        if (a == b) return;
        var x = getItem(a);
        var y = getItem(b);
        int cx = normalizar(a), cy = normalizar(b);
        setItem(a, y);
        setItem(b, x);
        marcar(a, cy);
        marcar(b, cx);
    }

    boolean equipar(Predicate<ItemStack> aceita, BlockState bloco) {
        int melhor = -1;
        double velocidade = -1;
        for (int i = 0; i < 36; i++) {
            var s = getItem(i);
            if (s.isEmpty() || !aceita.test(s) || (bloco.requiresCorrectToolForDrops() && !s.isCorrectToolForDrops(bloco))) continue;
            double valor = Quebra.velocidade((ServerLevel) corpo.level(), s, bloco);
            if (valor > velocidade || (valor == velocidade && i == MAO)) {
                melhor = i;
                velocidade = valor;
            }
        }
        if (melhor >= 0) trocar(melhor, MAO);
        return melhor >= 0;
    }

    record Lote(ItemStack tipo, int coleta, int provisao) {}

    /** Fotografa somente os tipos da coleta antes de abrir o inventário. */
    List<Lote> lotes() {
        var lotes = new ArrayList<Lote>();
        for (int i = 0; i < 36; i++) {
            if (normalizar(i) == 0) continue;
            var item = getItem(i);
            if (lotes.stream().anyMatch(l -> ItemStack.isSameItemSameComponents(l.tipo(), item))) continue;
            int coleta = 0, total = 0;
            for (int j = 0; j < 36; j++) {
                if (!ItemStack.isSameItemSameComponents(getItem(j), item)) continue;
                coleta += normalizar(j);
                total += getItem(j).getCount();
            }
            lotes.add(new Lote(item.copyWithCount(1), coleta, total - coleta));
        }
        return lotes;
    }

    /** O menu pode dividir ou juntar pilhas. Repor as marcas nunca cria itens. */
    void reconciliar(List<Lote> lotes) {
        for (Lote lote : lotes) {
            int total = 0, marcada = 0;
            for (int i = 0; i < 36; i++) {
                if (!ItemStack.isSameItemSameComponents(lote.tipo(), getItem(i))) continue;
                total += getItem(i).getCount();
                marcada += normalizar(i);
            }
            int falta = Math.min(lote.coleta(), Math.max(0, total - lote.provisao())) - marcada;
            for (int i = 0; falta < 0 && i < 36; i++) {
                if (!ItemStack.isSameItemSameComponents(lote.tipo(), getItem(i))) continue;
                int n = Math.min(-falta, carga[i]);
                marcar(i, carga[i] - n);
                falta += n;
            }
            for (int i = 0; falta > 0 && i < 36; i++) {
                if (!ItemStack.isSameItemSameComponents(lote.tipo(), getItem(i))) continue;
                int n = Math.min(falta, getItem(i).getCount() - carga[i]);
                marcar(i, carga[i] + n);
                falta -= n;
            }
        }
    }

    boolean temCarga() {
        for (int i = 0; i < 36; i++) if (normalizar(i) > 0) return true;
        return false;
    }

    int ocupados() {
        int n = 0;
        for (int i = 0; i < 36; i++) if (!getItem(i).isEmpty()) n++;
        return n;
    }

    SimpleContainer copia() {
        var sim = new SimpleContainer(36);
        for (int i = 0; i < 36; i++) sim.setItem(i, getItem(i).copy());
        return sim;
    }

    boolean cabe(List<ItemStack> itens) {
        var sim = copia();
        for (var item : itens) if (!sim.addItem(item.copy()).isEmpty()) return false;
        return true;
    }

    void guardar(ItemStack novo) { guardar(novo,false); }
    void guardar(ItemStack novo,boolean escavacao) {
        Item tipo=novo.getItem();
        escavado(tipo); // encerra saldos retirados antes desta coleta
        int falta = novo.getCount();
        for (int fase = 0; fase < 2; fase++) {
            for (int i = 0; i < 36 && falta > 0; i++) {
                var s = getItem(i);
                if (fase == 0 ? !ItemStack.isSameItemSameComponents(s, novo) : !s.isEmpty()) continue;
                int n = Math.min(falta, novo.getMaxStackSize() - s.getCount());
                if (n <= 0) continue;
                int anterior = normalizar(i);
                setItem(i, novo.copyWithCount(s.getCount() + n));
                marcar(i, anterior + n);
                falta -= n;
            }
        }
        if (falta != 0) throw new IllegalStateException("Faltou reservar espaço para a coleta");
        if (escavacao && Ponte.material(novo)) escavados.merge(tipo,novo.getCount(),Integer::sum);
    }

    void entregar(Consumer<ItemStack> destino) {
        for (int i = 0; i < 36; i++) {
            int n = normalizar(i);
            if (n == 0) continue;
            descontar(getItem(i).getItem(),n);
            marcar(i, 0);
            destino.accept(removeItem(i, n));
        }
    }

    /** Retira da mochila somente a quantidade que entrou de fato no baú. */
    boolean depositar(Container bau) {
        for (int i = 0; i < 36; i++) {
            int n = normalizar(i);
            if (n == 0) continue;
            var item = getItem(i);
            for (int fase = 0; fase < 2; fase++) {
                for (int j = 0; j < bau.getContainerSize() && n > 0; j++) {
                    var s = bau.getItem(j);
                    if (!bau.canPlaceItem(j, item)) continue;
                    if (fase == 0 ? !ItemStack.isSameItemSameComponents(item, s) : !s.isEmpty()) continue;
                    int inserir = Math.min(n, Math.min(item.getMaxStackSize(), bau.getMaxStackSize()) - s.getCount());
                    if (inserir <= 0) continue;
                    bau.setItem(j, item.copyWithCount(s.getCount() + inserir));
                    descontar(item.getItem(),inserir);
                    n -= inserir;
                    marcar(i, n);
                    removeItem(i, inserir);
                    bau.setChanged();
                }
            }
        }
        return !temCarga();
    }

    void devolver(Consumer<ItemStack> destino) {
        for (int i = 0; i < 41; i++) {
            // Na morte, o jogo já solta os equipamentos garantidos.
            if (!corpo.isAlive() && equipamento(i) != null) continue;
            if (!getItem(i).isEmpty()) destino.accept(removeItemNoUpdate(i));
        }
    }

    void salvar(CompoundTag nbt) {
        nbt.putBoolean("construirAoSeguir",construirAoSeguir);
        nbt.putBoolean("preferenciaObrasMigrada",true);
        nbt.putBoolean("cavar",cavar);
        pilar.salvar(nbt);
        nbt.putBoolean("conterLiquidos",conterLiquidos);
        var saldo=new HashMap<Item,Integer>();
        if (!pontes.isEmpty() || !barreiras.isEmpty()) {
            nbt.putString("mundoPontes",corpo.level().dimension().identifier().toString());
            nbt.putLongArray("pontes",pontes.keySet().stream().mapToLong(Long::longValue).toArray());
            var pisos=new HashMap<Block,List<Long>>();
            pontes.forEach((pos,tipo)->{
                if (tipo!=null && Ponte.MATERIAIS.contains(tipo.asItem()))
                    pisos.computeIfAbsent(tipo,k->new ArrayList<>()).add(pos);
            });
            pisos.forEach((b,ps)->nbt.putLongArray("piso/"+BuiltInRegistries.BLOCK.getKey(b),
                ps.stream().mapToLong(Long::longValue).toArray()));
            // O tipo impede que a limpeza remova outro bloco na mesma posição.
            var grupos=new HashMap<Block,List<BlockPos>>();
            barreiras.forEach((p,b)->grupos.computeIfAbsent(b,k->new ArrayList<>()).add(p));
            grupos.forEach((b,ps)->nbt.putLongArray("barragem/"+BuiltInRegistries.BLOCK.getKey(b),
                ps.stream().mapToLong(BlockPos::asLong).toArray()));
        }
        var ops = corpo.level().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (int i = 0; i < 41; i++) {
            if (!getItem(i).isEmpty()) {
                nbt.put("item" + i, ItemStack.CODEC.encodeStart(ops, getItem(i)).getOrThrow());
                if (i < 36 && normalizar(i) > 0) {
                    nbt.putInt("lote" + i, carga[i]);
                    Item tipo=getItem(i).getItem();
                    int livre=saldo.computeIfAbsent(tipo,this::escavado);
                    int parte=Math.min(livre,carga[i]);
                    if (parte>0) nbt.putInt("obra"+i,parte);
                    saldo.put(tipo,livre-parte);
                }
            }
        }
    }

    void carregar(CompoundTag nbt) {
        construirAoSeguir=!nbt.getBooleanOr("preferenciaObrasMigrada",false)
            || nbt.getBooleanOr("construirAoSeguir",true);
        cavar=nbt.getBooleanOr("cavar",true);
        conterLiquidos=nbt.getBooleanOr("conterLiquidos",cavar);
        escavados.clear();
        barreiras.clear();
        pontes.clear();
        if (corpo.level().dimension().identifier().toString().equals(nbt.getStringOr("mundoPontes",""))) {
            for (long p:nbt.getLongArray("pontes").orElse(new long[0])) {
                pontes.put(p,null);
                if (pontes.size()>4096) pontes.pollFirstEntry();
            }
            pilar.carregar(nbt);
            for (var item:Ponte.MATERIAIS) if (item instanceof BlockItem bloco) {
                var tipo=bloco.getBlock();
                for (long pos:nbt.getLongArray("piso/"+BuiltInRegistries.BLOCK.getKey(tipo)).orElse(new long[0]))
                    if (pontes.containsKey(pos)) pontes.put(pos,tipo);
                for (long pos:nbt.getLongArray("barragem/"+BuiltInRegistries.BLOCK.getKey(tipo)).orElse(new long[0]))
                    if (barreiras.size()<4096) barreiras.put(BlockPos.of(pos),tipo);
            }
        }
        var ops = corpo.level().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (int i = 0; i < 41; i++) {
            var dado = nbt.get("item" + i);
            if (dado == null) continue;
            setItem(i, ItemStack.CODEC.parse(ops, dado).getOrThrow());
            if (i < 36) {
                marcar(i, Math.max(0, Math.min(getItem(i).getCount(), nbt.getIntOr("lote" + i, 0))));
                int livre=Math.min(carga[i],nbt.getIntOr("obra"+i,0));
                if (livre>0) escavados.merge(getItem(i).getItem(),livre,Integer::sum);
            }
        }
    }
}
