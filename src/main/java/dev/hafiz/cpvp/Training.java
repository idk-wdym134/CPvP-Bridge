package dev.hafiz.cpvp;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import java.util.*;

final class Training {
    static final String[] IDS={"doctor4t","luxintrus","eightsidedsquare","clownpierce","winsweep","moriyashiine","syuspikee","diansu"};
    static final String[] NAMES={"doctor4t","Luxintrus","EightSidedSquare","ClownPierce","WinSweep","MoriyaShiine","SyuSpikee","Diansu"};
    static final String[] ROLES={"Assassin / Amarite","Guardian","Swordsman","Boss / melee","Berserker / Amarite","Brimstone Sniper","Invictus Engine","Invictus Boss"};
    static final String[] MODES={"solo","team","raid","allvsplayer","ffa"};
    static final Identifier CHANNEL=new Identifier("cpvp_bridge","locator");
    private static final Map<MinecraftServer,Map<UUID,Selection>> selections=new WeakHashMap<>();
    static final class Selection {
        String mode="solo", solo="diansu";
        final Set<String> allies=new LinkedHashSet<>();
        boolean locator=true, namedSkins=true, locatorHadMarkers=false;
    }
    static Selection selection(ServerPlayerEntity p) {
        return selections.computeIfAbsent(p.getServer(),s->new HashMap<>()).computeIfAbsent(p.getUuid(),u->new Selection());
    }
    static boolean allowed(ServerCommandSource s) {
        return s.hasPermissionLevel(2) && s.getEntity() instanceof ServerPlayerEntity p && !owned(p);
    }
    static boolean owned(ServerPlayerEntity p) { return p.getScoreboardTags().contains("cp4_bot"); }
    static List<ServerPlayerEntity> bots(MinecraftServer server) {
        return server.getPlayerManager().getPlayerList().stream().filter(Training::owned).toList();
    }
    static ServerPlayerEntity player(ServerCommandSource s) { return (ServerPlayerEntity)s.getEntity(); }
    static void message(ServerPlayerEntity p,String s) { p.sendMessage(Text.literal("[CPvP] "+s),false); }
    static int function(ServerPlayerEntity p,String name) {
        ServerCommandSource s=p.getCommandSource().withSilent();
        return p.getServer().getCommandManager().executeWithPrefix(s,"function "+name);
    }
    static int f(ServerPlayerEntity p,String name) { return function(p,"cpvp:"+name); }
    static boolean empty(ServerPlayerEntity p) {
        if (bots(p.getServer()).isEmpty()) return true;
        message(p,"Stop/despawn all existing bots first. Wait for Invictus cleanup.");
        return false;
    }
    static void chooseMode(ServerPlayerEntity p,String mode) {
        Selection c=selection(p); c.mode=mode; c.allies.clear();
        if(mode.equals("team")) c.allies.add("doctor4t");
        if(mode.equals("raid")) c.allies.addAll(List.of("doctor4t","luxintrus","winsweep"));
        message(p,"Selected "+mode+". Choose your roster, then Start.");
    }
    static void toggleAlly(ServerPlayerEntity p,String id) {
        Selection c=selection(p);
        if(id.equals("diansu")) {message(p,"Diansu is the opposing boss.");return;}
        if(c.allies.contains(id)) c.allies.remove(id);
        else if(c.mode.equals("team")) {c.allies.clear();c.allies.add(id);}
        else c.allies.add(id);
    }
    static int start(ServerPlayerEntity p) {
        if(!empty(p))return 0;
        Selection c=selection(p);
        if((c.mode.equals("team")||c.mode.equals("raid")) && c.allies.isEmpty()){
            message(p,"Select at least one teammate.");return 0;
        }
        if(p.isCreative()||p.isSpectator()){message(p,"Switch to Survival on clear, flat arena ground before starting.");return 0;}
        f(p,"mode/"+c.mode);
        f(p,"target");
        f(p,"resume");
        if(c.mode.equals("solo")) f(p,"spawn/"+c.solo);
        else if(c.mode.equals("allvsplayer")||c.mode.equals("ffa")) f(p,"spawn_all");
        else {
            f(p,"spawn/diansu");
            for(String ally:c.allies) f(p,"spawn/"+ally);
        }
        message(p,"Started "+c.mode+". Check /cpvp status for successful spawns.");
        return 1;
    }
    static int spawn(ServerPlayerEntity p,String id) {
        if(!empty(p))return 0;
        Selection c=selection(p);c.mode="solo";c.solo=id;
        return start(p);
    }
    static int stop(ServerPlayerEntity p){f(p,"despawn");message(p,"Despawn requested. Native cleanup can take a few ticks.");return 1;}
    static int menu(ServerPlayerEntity p){TrainingMenu.open(p,false);return 1;}
    private static LiteralArgumentBuilder<ServerCommandSource> literal(String s){return CommandManager.literal(s);}
    static void init(){
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment)->{
            var root=literal("cpvp").requires(Training::allowed).executes(c->menu(player(c.getSource())));
            root.then(literal("menu").executes(c->menu(player(c.getSource()))));
            root.then(literal("start").executes(c->start(player(c.getSource()))));
            root.then(literal("stop").executes(c->stop(player(c.getSource()))));
            var spawn=literal("spawn"); var despawn=literal("despawn");
            despawn.then(literal("all").executes(c->stop(player(c.getSource()))));
            var select=literal("select"); var ally=literal("ally"); var locate=literal("locate");
            for(int i=0;i<IDS.length;i++){
                final String id=IDS[i]; final String name=NAMES[i];
                spawn.then(literal(id).executes(c->spawn(player(c.getSource()),id)));
                despawn.then(literal(id).executes(c->f(player(c.getSource()),"despawn/"+id)));
                select.then(literal(id).executes(c->{selection(player(c.getSource())).solo=id;return 1;}));
                ally.then(literal(id).executes(c->{toggleAlly(player(c.getSource()),id);return 1;}));
                locate.then(literal(id).executes(c->locate(player(c.getSource()),name)));
            }
            root.then(spawn).then(despawn).then(select).then(ally).then(locate);
            var mode=literal("mode");
            for(String m:MODES)mode.then(literal(m).executes(c->{chooseMode(player(c.getSource()),m);return 1;}));
            root.then(mode);
            var diff=literal("difficulty");
            for(String d:List.of("easy","normal","hard"))diff.then(literal(d).executes(c->f(player(c.getSource()),d)));
            root.then(diff);
            for(String n:List.of("status","pause","resume","target","help"))root.then(literal(n).executes(c->f(player(c.getSource()),n)));
            var debug=literal("debug").executes(c->f(player(c.getSource()),"debug"));
            debug.then(literal("invictus").executes(c->f(player(c.getSource()),"invictus_debug")));
            debug.then(literal("amarite").executes(c->f(player(c.getSource()),"amarite_debug")));
            root.then(debug);
            root.then(literal("respawn").then(literal("on").executes(c->f(player(c.getSource()),"respawn_on"))).then(literal("off").executes(c->f(player(c.getSource()),"respawn_off"))));
            root.then(literal("locator").then(literal("on").executes(c->locator(player(c.getSource()),true))).then(literal("off").executes(c->locator(player(c.getSource()),false))));
            root.then(literal("skins").then(literal("on").executes(c->skins(player(c.getSource()),true))).then(literal("off").executes(c->skins(player(c.getSource()),false))));
            root.then(literal("recall").then(literal("all").executes(c->recall(player(c.getSource())))));
            var arena=literal("arena");
            for(String n:List.of("hub","center","enchant","enchant_supplies","spectator","return","repair"))
                arena.then(literal(n).executes(c->function(player(c.getSource()),"cpvp_arena:"+n)));
            root.then(arena);
            dispatcher.register(root);
            dispatcher.register(literal("cpvp:menu").requires(Training::allowed).executes(c->menu(player(c.getSource()))));
        });
        ServerTickEvents.END_SERVER_TICK.register(Training::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(selections::remove);
    }
    static int locator(ServerPlayerEntity p,boolean on){
        Selection sel=selection(p);
        sel.locator=on;
        message(p,"Locator "+(on?"ON":"OFF"));
        if(!on){send(p,List.of());sel.locatorHadMarkers=false;}
        return 1;
    }
    static int skins(ServerPlayerEntity p,boolean on){
        selection(p).namedSkins=on;
        message(p,"Named skins "+(on?"ON":"OFF (default heads; no CPvP skin lookup)")+". Reopen the menu to refresh.");
        return 1;
    }
    static int locate(ServerPlayerEntity p,String name){
        for(var b:bots(p.getServer()))if(b.getGameProfile().getName().equals(name)){
            if(b.getWorld()!=p.getWorld()){message(p,name+" is in another dimension.");return 0;}
            message(p,String.format(Locale.ROOT,"%s: %.0f blocks, X %.0f Y %.0f Z %.0f",name,Math.sqrt(p.squaredDistanceTo(b)),b.getX(),b.getY(),b.getZ()));
            return 1;
        }
        message(p,name+" is not active.");return 0;
    }
    static int recall(ServerPlayerEntity p){
        ServerWorld world=(ServerWorld)p.getWorld(); int count=0; Set<BlockPos> used=new HashSet<>();
        for(var b:bots(p.getServer())){
            if(b.getWorld()!=world)continue;
            for(int radius=3;radius<=6;radius++){
                boolean done=false;
                for(int dx=-radius;dx<=radius&&!done;dx++)for(int dz=-radius;dz<=radius&&!done;dz++){
                    if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
                    BlockPos pos=p.getBlockPos().add(dx,0,dz);
                    if(used.contains(pos)||!world.getWorldBorder().contains(pos)||!world.getBlockState(pos).isAir()||!world.getBlockState(pos.up()).isAir()||!world.getBlockState(pos.down()).isSolidBlock(world,pos.down()))continue;
                    if(!world.getOtherEntities(b,new net.minecraft.util.math.Box(pos)).isEmpty())continue;
                    b.teleport(world,pos.getX()+0.5,pos.getY(),pos.getZ()+0.5,p.getYaw(),0);
                    used.add(pos); count++;done=true;
                }
                if(done)break;
            }
        }
        message(p,"Recalled "+count+" bots to safe nearby ground.");return count;
    }
    private static void tick(MinecraftServer server){
        if(server.getTicks()%10!=0)return;
        // Build one dimension-indexed snapshot only when a locator actually needs it.
        Map<UUID,Selection> known=selections.get(server);
        Map<net.minecraft.world.World,List<ServerPlayerEntity>> byWorld=null;
        List<ServerPlayerEntity> players=server.getPlayerManager().getPlayerList();
        for(ServerPlayerEntity p:players){
            if(owned(p))continue;
            Selection sel=known==null?null:known.get(p.getUuid());
            if(!p.getScoreboardTags().contains("cp4_target")){
                if(sel!=null&&sel.locatorHadMarkers){send(p,List.of());sel.locatorHadMarkers=false;}
                continue;
            }
            if(sel==null)sel=selection(p);
            if(!sel.locator||!ServerPlayNetworking.canSend(p,CHANNEL))continue;
            if(byWorld==null){
                byWorld=new IdentityHashMap<>();
                for(ServerPlayerEntity b:players){
                    if(!owned(b)||!b.isAlive()||b.getScoreboardTags().contains("cp6_remove"))continue;
                    List<ServerPlayerEntity> active=byWorld.computeIfAbsent(b.getWorld(),w->new ArrayList<>());
                    if(active.size()<8)active.add(b);
                }
            }
            List<ServerPlayerEntity> active=byWorld.getOrDefault(p.getWorld(),List.of());
            if(!active.isEmpty()||sel.locatorHadMarkers)send(p,active);
            sel.locatorHadMarkers=!active.isEmpty();
        }
    }
    private static void send(ServerPlayerEntity p,List<ServerPlayerEntity> bots){
        if(!ServerPlayNetworking.canSend(p,CHANNEL))return;
        PacketByteBuf buf=PacketByteBufs.create(); buf.writeVarInt(bots.size());
        for(var b:bots){
            buf.writeUuid(b.getUuid());
            buf.writeString(b.getGameProfile().getName(),32);
            buf.writeDouble(b.getX());buf.writeDouble(b.getZ());
            buf.writeBoolean(b.getScoreboardTeam()!=null&&b.getScoreboardTeam().getName().equals("cp7_allies"));
        }
        // Optional trailing flag: older senders omit it, older receivers ignore it.
        buf.writeBoolean(selection(p).namedSkins);
        ServerPlayNetworking.send(p,CHANNEL,buf);
    }
}
