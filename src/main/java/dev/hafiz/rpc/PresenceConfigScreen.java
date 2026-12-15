package dev.hafiz.rpc;

import dev.hafiz.rpc.core.Presence;
import dev.hafiz.rpc.core.PresenceTemplates;
import dev.hafiz.rpc.core.PresenceTemplates.Profile;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import java.util.Map;
import java.util.function.BiPredicate;

/** Vanilla widgets only: no extra GUI libraries, no network I/O while editing. */
final class PresenceConfigScreen extends Screen {
    private static final String[] MODES = {"Menu", "Singleplayer", "Multiplayer"};
    private final Screen parent;
    private final Profile[] draft;
    private final BiPredicate<Profile[],Boolean> apply;
    private boolean timer;
    private int selected, left, panel, top;
    private TextFieldWidget details, state;
    private ButtonWidget[] tabs;
    private String error = "";

    PresenceConfigScreen(Screen parent, Settings settings, int initialProfile, BiPredicate<Profile[],Boolean> apply) {
        super(Text.literal("Rich Presence Editor"));
        this.parent=parent;
        this.draft = new Profile[]{settings.menu.copy(), settings.singleplayer.copy(), settings.multiplayer.copy()};
        this.selected = initialProfile;
        this.timer = settings.showTimer;
        this.apply = apply;
    }
    @Override protected void init() {
        panel = Math.min(340, width - 16);
        left = (width-panel)/2;
        top = Math.max(3,(height-174)/2);
        int tabWidth = (panel-4)/3;
        tabs = new ButtonWidget[3];
        for(int i=0;i<3;i++){
            final int index=i;
            tabs[i]=addDrawableChild(new ButtonWidget(left+i*(tabWidth+2), top+13, tabWidth, 20,
                Text.literal(MODES[i]), b->switchTo(index)));
        }
        details=addDrawableChild(new TextFieldWidget(textRenderer,left,top+47,panel,18,Text.literal("Details")));
        state=addDrawableChild(new TextFieldWidget(textRenderer,left,top+79,panel,18,Text.literal("State")));
        details.setMaxLength(PresenceTemplates.MAX_TEMPLATE);
        state.setMaxLength(PresenceTemplates.MAX_TEMPLATE);
        details.setChangedListener(s->draft[selected].details=s);
        state.setChangedListener(s->draft[selected].state=s);
        switchTo(selected);
        int half=(panel-4)/2;
        addDrawableChild(new ButtonWidget(left,top+130,half,20,Text.literal(timer?"Timer: ON":"Timer: OFF"),b->{
            timer=!timer;b.setMessage(Text.literal(timer?"Timer: ON":"Timer: OFF"));
        }));
        addDrawableChild(new ButtonWidget(left+half+4,top+130,half,20,Text.literal("Reset profile"),b->{
            draft[selected]=new Profile();switchTo(selected);
        }));
        addDrawableChild(new ButtonWidget(left,top+153,half,20,Text.literal("Save & Apply"),b->{
            if(apply.test(draft,timer))close();else error="Save failed; changes not applied";
        }));
        addDrawableChild(new ButtonWidget(left+half+4,top+153,half,20,Text.literal("Cancel"),b->close()));
    }
    private void switchTo(int index){
        selected=index;
        // Copy both before changing fields, since their listeners update the draft.
        String d=draft[index].details,s=draft[index].state;
        details.setText(d);state.setText(s);
        for(int i=0;i<tabs.length;i++)tabs[i].active=i!=selected;
    }
    @Override public void tick(){details.tick();state.tick();}
    @Override public void close(){if(client!=null)client.setScreen(parent);}
    @Override public boolean shouldPause(){return false;}
    @Override public void render(MatrixStack matrices,int mouseX,int mouseY,float delta){
        renderBackground(matrices);
        drawCenteredText(matrices,textRenderer,title,width/2,top,0xffffff);
        String placeholders="{activity} {context} {version} {dimension} {mode} {loader}";
        drawStringWithShadow(matrices,textRenderer,textRenderer.trimToWidth("Details: "+placeholders,panel),left,top+36,0xbcc9e5);
        drawStringWithShadow(matrices,textRenderer,"State: {player} {server} (optional, public)",left,top+68,0xbcc9e5);
        String activity=selected==0?"In Main Menu":selected==1?"Playing Singleplayer":"Playing Multiplayer";
        String context=selected==0?"Minecraft 1.19.2 | Quilt":"1.19.2 | Overworld";
        Presence preview=PresenceTemplates.create(draft[selected],Map.of(
            "activity",activity,"context",context,"version","1.19.2","loader","Quilt",
            "dimension",selected==0?"Menu":"Overworld","mode",MODES[selected],
            "player","Player","server",selected==2?"Example SMP":""),timer,1);
        drawStringWithShadow(matrices,textRenderer,textRenderer.trimToWidth("Preview: "+preview.details(),panel),left,top+102,0xffffff);
        drawStringWithShadow(matrices,textRenderer,textRenderer.trimToWidth(preview.state()+(timer?"  |  0:00":""),panel),left,top+113,0x9fc5a5);
        if(!error.isEmpty())drawCenteredText(matrices,textRenderer,Text.literal(error),width/2,top+121,0xff6666);
        super.render(matrices,mouseX,mouseY,delta);
    }
}
