package dev.hafiz.cpvp;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Vanilla 9x3 screen: the server owns every action, never transfers GUI items. */
final class TrainingMenu extends GenericContainerScreenHandler {
    private final ServerPlayerEntity owner;
    private final SimpleInventory icons;
    private final boolean roster;
    static void open(ServerPlayerEntity p,boolean roster){
        p.openHandledScreen(new SimpleNamedScreenHandlerFactory(
            (sync,inv,player)->new TrainingMenu(sync,inv,p,new SimpleInventory(27),roster),
            Text.literal(roster?"CPvP - Select Teammates":"CPvP Training Menu | Alpha 4.1")));
    }
    private TrainingMenu(int sync,PlayerInventory inv,ServerPlayerEntity p,SimpleInventory icons,boolean roster){
        super(ScreenHandlerType.GENERIC_9X3,sync,inv,icons,3);
        this.owner=p;this.icons=icons;this.roster=roster;refresh();
    }
    private ItemStack icon(Item item,String title,String... lines){
        ItemStack s=new ItemStack(item);
        s.setCustomName(Text.literal(title).formatted(Formatting.AQUA));
        NbtCompound display=s.getOrCreateNbt().getCompound("display");
        NbtList lore=new NbtList();
        for(String line:lines)lore.add(NbtString.of(Text.Serializer.toJson(Text.literal(line).formatted(Formatting.GRAY))));
        display.put("Lore",lore);s.getOrCreateNbt().put("display",display);
        return s;
    }
    private void put(int slot,Item item,String title,String... lines){icons.setStack(slot,icon(item,title,lines));}
    private void refresh(){
        icons.clear();
        var sel=Training.selection(owner);
        var activeNames=new java.util.HashSet<String>();
        if(!roster)for(var bot:Training.bots(owner.getServer()))activeNames.add(bot.getGameProfile().getName());
        for(int i=0;i<Training.IDS.length;i++){
            String id=Training.IDS[i],name=Training.NAMES[i];
            ItemStack head=icon(Items.PLAYER_HEAD,name,Training.ROLES[i],
                roster?(id.equals("diansu")?"Opposing boss":sel.allies.contains(id)?"Selected teammate":"Click to select"):
                    (activeNames.contains(name)?"Active":"Offline"),
                roster?"Click to toggle":"Left: spawn solo | Right: despawn");
            if(sel.namedSkins)head.getOrCreateNbt().putString("SkullOwner",name);
            icons.setStack(i,head);
        }
        if(roster){
            put(18,Items.ARROW,"Back to main menu");
            put(22,Items.LIME_WOOL,"Start "+sel.mode,sel.allies.size()+" teammate(s) selected","Stand in a flat arena in Survival.");
            return;
        }
        put(9,Items.IRON_SWORD,"Solo Duel","Select a bot head");
        put(10,Items.SHIELD,"Team Battle","You + one bot vs Diansu");
        put(11,Items.GOLDEN_HELMET,"Boss Raid","You + selected bots vs Diansu");
        put(12,Items.WITHER_SKELETON_SKULL,"All Bots vs Player","All eight enemies");
        put(13,Items.DIAMOND_SWORD,"Free For All","Experimental bot-vs-bot targeting");
        put(14,Items.LIME_WOOL,"Start "+sel.mode,"Use Survival on clear, flat ground");
        put(15,Items.REDSTONE_BLOCK,"Stop / Despawn All");
        put(16,Items.COMPASS,"Locator: "+(sel.locator?"ON":"OFF"),"Named skins: "+(sel.namedSkins?"ON":"OFF"),"/cpvp skins on/off");
        put(17,Items.ENDER_PEARL,"Recall Bots","Safe nearby ground");
        put(18,Items.GREEN_WOOL,"Easy");
        put(19,Items.YELLOW_WOOL,"Normal");
        put(20,Items.RED_WOOL,"Hard");
        put(21,Items.BOOK,"Status");
        put(22,Items.CLOCK,"Auto-respawn","Left: enable | Right: disable");
        put(23,Items.REPEATER,"Pause / Resume","Left: pause | Right: resume");
        put(24,Items.PAPER,"Invictus Debug");
        put(25,Items.ENCHANTING_TABLE,"Arena Enchanting","Requires arena world pack");
        put(26,Items.OAK_DOOR,"Close");
    }
    @Override public boolean canUse(PlayerEntity p){return p==owner&&Training.allowed(owner.getCommandSource());}
    @Override public ItemStack transferSlot(PlayerEntity player,int slot){return ItemStack.EMPTY;}
    @Override public void onSlotClick(int slot,int button,SlotActionType action,PlayerEntity p){
        if(p!=owner||!canUse(p))return;
        // Ignore shift-clicks, swaps, dragging, clone, throw and inventory movement.
        if(action!=SlotActionType.PICKUP||button<0||button>1||slot<0||slot>=27){syncState();return;}
        if(slot<8){
            String id=Training.IDS[slot];
            if(roster)Training.toggleAlly(owner,id);
            else if(button==0){owner.closeHandledScreen();Training.spawn(owner,id);return;}
            else Training.f(owner,"despawn/"+id);
        }else if(roster){
            if(slot==18){syncState();open(owner,false);return;}
            if(slot==22){owner.closeHandledScreen();Training.start(owner);return;}
        }else switch(slot){
            case 9 -> Training.chooseMode(owner,"solo");
            case 10,11 -> {Training.chooseMode(owner,slot==10?"team":"raid");syncState();open(owner,true);return;}
            case 12 -> Training.chooseMode(owner,"allvsplayer");
            case 13 -> Training.chooseMode(owner,"ffa");
            case 14 -> {owner.closeHandledScreen();Training.start(owner);return;}
            case 15 -> Training.stop(owner);
            case 16 -> Training.locator(owner,!Training.selection(owner).locator);
            case 17 -> Training.recall(owner);
            case 18 -> Training.f(owner,"easy");
            case 19 -> Training.f(owner,"normal");
            case 20 -> Training.f(owner,"hard");
            case 21 -> Training.f(owner,"status");
            case 22 -> Training.f(owner,button==0?"respawn_on":"respawn_off");
            case 23 -> Training.f(owner,button==0?"pause":"resume");
            case 24 -> Training.f(owner,"invictus_debug");
            case 25 -> {owner.closeHandledScreen();Training.function(owner,"cpvp_arena:enchant");return;}
            case 26 -> {owner.closeHandledScreen();return;}
            default -> {}
        }
        refresh();syncState();
    }
}
