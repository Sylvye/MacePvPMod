package dev.sylvyespvphud;

import java.io.IOException;
import java.util.function.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Complete settings workspace; module pages edit one shared draft directly. */
public final class SettingsScreen extends Screen {
    private static final String[] PAGES={"Overview","Pitch Bar","Damage","Attribute Swaps","Survival","Reach Outlines","Vectors","Player Tracker","HUD Studio","Player Outlines","Item Highlight"};
    private static final int TRACKER_PAGE = 7;
    private static final int OUTLINES_SECTION = 9;
    private static final int[] SIDEBAR_ORDER={0,1,2,3,4,5,6,TRACKER_PAGE,10,8};
    private static final String[] HUD={"Pitch bar","Fall distance","Hit damage","Retotem","Healing","Attribute swap","Velocity","Damage total","Repot warning","Shield total"};
    private final Screen parent;private SettingsSession draft;private final boolean[] expanded=new boolean[28];private int page,tab,hudElement,sidebar,contentX,contentW;private String error="";private Button apply;
    private String itemQuery=""; private double itemScroll; private ItemHighlightList itemList;
    private java.util.UUID previewList;
    private UpdateChecker.Update overviewUpdate;
    public SettingsScreen(Screen parent){this(parent,0);}
    SettingsScreen(Screen parent,int page){super(Component.translatable("sylvyespvphud.settings.title"));this.parent=parent;this.page=page;draft=new SettingsSession();}

    protected void init(){sidebar=Math.min(168,Math.max(118,width/3));contentX=sidebar+14;contentW=Math.max(170,width-contentX-14);buildSidebar();var rows=LinearLayout.vertical().spacing(6);
        switch(page){case 0->overview(rows);case 1->pitch(rows);case 2->damage(rows);case 3->swaps(rows);case 4->survival(rows);case 5->reach(rows);case 6->vectors(rows);case TRACKER_PAGE->playerTracker(rows);case 8->hud(rows);case 10->itemHighlight(rows);}
        if(page==10&&tab==0){
            // The item list owns scrolling; an outer scroll area would consume its wheel events.
            rows.arrangeElements();rows.setX(contentX);rows.setY(44);rows.visitWidgets(this::addRenderableWidget);
        } else {
            var scroll=new ScrollableLayout(minecraft,rows,Math.max(42,height-94));scroll.setMinWidth(contentW);scroll.arrangeElements();scroll.setX(contentX);scroll.setY(44);scroll.visitWidgets(this::addRenderableWidget);
        }
        int w=84,x=width-14;apply=addRenderableWidget(Button.builder(Component.translatable("sylvyespvphud.settings.apply"),b->apply()).bounds(x-w*2-6,height-27,w,20).build());apply.active=draft.dirty()&&draft.validation().isEmpty();addRenderableWidget(Button.builder(Component.translatable("sylvyespvphud.settings.cancel"),b->closeRequested()).bounds(x-w,height-27,w,20).build());}

    private void buildSidebar(){
        var rows=LinearLayout.vertical().spacing(1);
        for(int i:SIDEBAR_ORDER){
            int n=i;boolean module=i>0&&i!=8;var line=LinearLayout.horizontal().spacing(2);
            line.addChild(button((page==i?"› ":"")+PAGES[i],sidebar-20-(module?38:0),b->{page=n;tab=0;rebuildWidgets();}));
            if(module){
                var toggle=button(draft.enabled(i)?"✓":"—",36,b->{draft.toggle(n);rebuildWidgets();});
                if(i==TRACKER_PAGE) toggle.setTooltip(Tooltip.create(Component.literal("Toggle Tracker HUD")));
                line.addChild(toggle);
            }
            rows.addChild(line);
        }
        var scroll=new ScrollableLayout(minecraft,rows,Math.max(42,height-78));scroll.setMinWidth(sidebar-16);
        scroll.arrangeElements();scroll.setX(8);scroll.setY(40);scroll.visitWidgets(this::addRenderableWidget);
    }
    private void overview(LinearLayout r){
        title(r,"Settings overview","Choose a module on the left. Every edit remains a draft until Apply.");
        overviewUpdate = UpdateChecker.available();
        if (overviewUpdate != null) {
            r.addChild(Button.builder(Component.translatable("sylvyespvphud.settings.update_available", overviewUpdate.version()),
                    ConfirmLinkScreen.confirmLink(this, overviewUpdate.url(), false))
                    .width(Math.min(190, contentW)).build());
        }
        card(r,"ACTIVE PROFILE");
        row(r,SylvyesPvPHud.PROFILES.active().name(),draft.dirty()?"Apply or discard changes before managing profiles.":SylvyesPvPHud.PROFILES.selectionDescription(),button("Manage",68,b->minecraft.gui.setScreen(new ProfileScreen(this))),!draft.dirty());
        card(r,"MODULE STATUS");
        for(int i:SIDEBAR_ORDER){
            if(i==0||i==8)continue;
            if(i==TRACKER_PAGE){
                String status=(draft.tracker.enabled()?"Tracker on":"Tracker off")+" · "
                        +(draft.playerOutlines.enabled()?"Outlines on":"Outlines off");
                row(r,PAGES[i],status,button("Open",54,b->{page=TRACKER_PAGE;tab=0;rebuildWidgets();}),true);
                continue;
            }
            int section=i;
            row(r,PAGES[i],draft.enabled(i)?"Enabled":"Disabled",button(draft.enabled(i)?"On":"Off",54,b->{draft.toggle(section);rebuildWidgets();}),true);
        }
        card(r,"WORKSPACE");
        note(r,"Complex color, sound, playlist, and item editors return their result to this same draft.");
        action(r,"Reset everything",()->confirm("Reset all settings?",()->{draft.resetAll();rebuildWidgets();}));
    }

    @Override public void tick() {
        super.tick();
        if (page == 0 && overviewUpdate != UpdateChecker.available()) rebuildWidgets();
    }

    private void itemHighlight(LinearLayout r) {
        var c=draft.itemHighlight;
        if(tab!=0)row(r,"Item Highlight",null,button(c.enabled()?"On":"Off",58,b->{draft.toggle(10);rebuildWidgets();}),true);
        var navigation=LinearLayout.horizontal().spacing(3);
        String[] names={"Items","Dropped","Inventory"};
        for(int i=0;i<names.length;i++){int n=i;var b=button(names[i],(contentW-6)/3,x->{tab=n;rebuildWidgets();});b.active=i!=tab;navigation.addChild(b);}
        r.addChild(navigation);
        if(tab==0) {
            var tools=LinearLayout.horizontal().spacing(4);
            var search=new EditBox(font,0,0,Math.max(40,contentW-130),20,Component.literal("Search highlighted items"));
            search.setHint(Component.literal("Search items…"));search.setValue(itemQuery);tools.addChild(search);
            tools.addChild(button("Add items",80,b->minecraft.gui.setScreen(new ItemSelectorScreen(this,"Choose highlighted items",
                    draft.itemHighlight.entries().stream().map(ItemHighlightEntry::rule).toList(),
                    ItemHighlightConfig.defaultEntries().stream().map(ItemHighlightEntry::rule).toList(),selected->{
                        var previous=new java.util.HashMap<SurvivalItemRule,ItemHighlightEntry>();
                        for(var entry:draft.itemHighlight.entries())previous.put(entry.rule(),entry);
                        draft.itemHighlight("entries",selected.stream().map(rule->previous.getOrDefault(rule,
                                new ItemHighlightEntry(rule,ItemHighlightConfig.BLUE,true,true))).toList());
                    }))));
            tools.addChild(button("Reset",42,b->confirm("Reset Item Highlight?",()->{draft.reset(10);rebuildWidgets();})));
            r.addChild(tools);r.arrangeElements();
            itemList=new ItemHighlightList(minecraft,contentW,Math.max(40,height-94-r.getHeight()-6),
                    ()->draft.itemHighlight.entries(),entries->{draft.itemHighlight("entries",entries);if(apply!=null)apply.active=draft.dirty()&&draft.validation().isEmpty();},
                    entry->minecraft.gui.setScreen(new ColorPickerScreen(this,entry.color(),
                            draft.itemHighlight.entries().stream().map(ItemHighlightEntry::color).distinct().toList(),color->{
                        draft.itemHighlight("entries",draft.itemHighlight.entries().stream().map(e->e.rule().equals(entry.rule())?e.withColor(color):e).toList());
                    })));
            itemList.filter(itemQuery);itemList.scrollAmount(itemScroll);r.addChild(itemList);
            search.setResponder(value->{itemQuery=value;itemList.filter(value);});
            return;
        } else if(tab==1) {
            card(r,"DROPPED ITEMS");
            toggle(r,"Dropped items",null,c.droppedEnabled(),v->draft.itemHighlight("droppedEnabled",v),c.enabled());
            slider(r,"Visual scale","Applies to items with Dropped on.",c.droppedScale(),.5,4,.1,v->draft.itemHighlight("droppedScale",v),c.enabled()&&c.droppedEnabled());
            toggle(r,"Shader outline","Uses each item's color; respects walls.",c.droppedOutline(),v->draft.itemHighlight("droppedOutline",v),c.enabled()&&c.droppedEnabled());
        } else {
            card(r,"INVENTORY ITEMS");
            toggle(r,"Slot backgrounds",null,c.inventoryEnabled(),v->draft.itemHighlight("inventoryEnabled",v),c.enabled());
            slider(r,"Intensity","Background opacity in inventory screens.",c.intensity()*100,0,100,1,v->draft.itemHighlight("intensity",v/100),c.enabled()&&c.inventoryEnabled());
        }
        reset(r);
    }
    @Override protected void rebuildWidgets(){rememberItemScroll();itemList=null;super.rebuildWidgets();}
    @Override public void removed(){rememberItemScroll();super.removed();}
    private void rememberItemScroll(){if(itemList!=null)itemScroll=itemList.scrollAmount();}

    private void playerTracker(LinearLayout r){
        tabs(r,"Tracker","Outlines");
        if(tab==0)tracker(r);
        else playerOutlines(r);
    }

    private void playerOutlines(LinearLayout r){
        var c=draft.playerOutlines;
        toggle(r,"Enable Outlines","Highlight players in your lists.",c.enabled(),v->draft.playerOutlines("enabled",v),true);
        toggle(r,"Outline",null,c.outlineEnabled(),v->draft.playerOutlines("outlineEnabled",v),c.enabled());
        slider(r,"Outline weight (%)","Scales with the player's size on screen.",c.outlineThickness(),1,PlayerOutlineConfig.MAX_THICKNESS,1,v->draft.playerOutlines("outlineThickness",(int)v),c.enabled()&&c.outlineEnabled());
        toggle(r,"Shader",null,c.shaderEnabled(),v->draft.playerOutlines("shaderEnabled",v),c.enabled());
        slider(r,"Glow intensity (%)","Brighten visible skin and armor.",c.glowIntensity(),0,100,1,v->draft.playerOutlines("glowIntensity",(int)v),c.enabled()&&c.shaderEnabled());
        slider(r,"Color intensity (%)","Apply the player's list color.",c.colorIntensity(),0,100,1,v->draft.playerOutlines("colorIntensity",(int)v),c.enabled()&&c.shaderEnabled());
        var lists=PlayerOutlines.WHITELIST.lists();
        if(lists.isEmpty()){
            previewList=null;
            note(r,"Create a list to preview highlights.");
        }else{
            var selected=PlayerOutlines.WHITELIST.list(previewList);
            if(selected==null)selected=lists.getFirst();
            previewList=selected.id();
            var preview=r.addChild(new PlayerOutlinePreview(contentW,draft,previewList));
            if(lists.size()>1) r.addChild(button("Preview list: "+selected.name(),Math.min(190,contentW),b->{
                int index=lists.indexOf(PlayerOutlines.WHITELIST.list(previewList));
                var next=lists.get((index+1)%lists.size());
                previewList=next.id();preview.previewList(previewList);
                b.setMessage(Component.literal("Preview list: "+next.name()));
            }));
        }
        action(r,"Manage lists",()->minecraft.gui.setScreen(new PlayerOutlineListsScreen(this)));
        reset(r,OUTLINES_SECTION);
    }

    private void pitch(LinearLayout r){title(r,"Elytra Pitch Bar","Keep the common flight guide controls visible; technical tuning is grouped below.");card(r,"GENERAL");toggle(r,"Enabled","Show the pitch guide while gliding.",draft.pitch.enabled(),v->draft.pitch("enabled",v),true);toggle(r,"Third-person view","Also show the guide outside first person.",draft.pitch.thirdPerson(),v->draft.pitch("thirdPerson",v),draft.pitch.enabled());card(r,"FLIGHT GUIDE");slider(r,"Target pitch","The approach angle the center line represents.",draft.pitch.targetPitch(),-90,90,.5,v->draft.pitch("targetPitch",v),draft.pitch.enabled());slider(r,"Response","Pixels moved for each degree away from target.",draft.pitch.sensitivity(),.1,10,.1,v->draft.pitch("sensitivity",v),draft.pitch.enabled());slider(r,"Maximum travel","Limits vertical movement on screen.",draft.pitch.maxDisplacement(),0,200,1,v->draft.pitch("maxDisplacement",(int)v),draft.pitch.enabled());advanced(r,()->{slider(r,"Bar width","Exact width is normally edited in HUD Studio.",draft.pitch.width(),10,400,1,v->{draft.pitch("width",(int)v);hudCopyPitch();},true);slider(r,"Thickness","Bar thickness in GUI pixels.",draft.pitch.thickness(),1,8,1,v->{draft.pitch("thickness",(int)v);hudCopyPitch();},true);});appearance(r,0);reset(r);}

    private void damage(LinearLayout r){title(r,"Damage Counter","Fall, hit, and weapon behavior are separated into focused tabs.");tabs(r,"Fall Distance","Hit Damage","Tracker","Weapons","Appearance");var d=draft.damage;
        if(tab==0){card(r,"FALL DISTANCE");toggle(r,"Show fall distance","Display damage-relevant fall distance.",d.fallEnabled(),v->draft.damage("fallEnabled",v),d.enabled());slider(r,"Visibility threshold","Show only above this many blocks.",d.fallThreshold(),0,20,.1,v->draft.damage("fallThreshold",v),d.enabled()&&d.fallEnabled());template(r,"Fall message",d.fallTemplate(),false);appearance(r,1);}
        if(tab==1){card(r,"HIT DAMAGE");toggle(r,"Show hit damage","Display confirmed outgoing damage.",d.hitEnabled(),v->draft.damage("hitEnabled",v),d.enabled());slider(r,"Display duration","How long the result remains visible.",d.hitSeconds(),1,10,1,v->draft.damage("hitSeconds",(int)v),d.enabled()&&d.hitEnabled());choice(r,"Damage source",d.calculatedDamage()?"Calculated":"Reported",()->draft.damage("calculatedDamage",!d.calculatedDamage()),d.enabled()&&(d.hitEnabled()||d.shieldTrackerEnabled()));toggle(r,"Use enemy gear","Estimate visible armor and enchantments; temporarily uses a 0–20 color scale.",d.useEnemyGear(),v->draft.damage("useEnemyGear",v),d.enabled()&&(d.hitEnabled()||d.shieldTrackerEnabled())&&d.calculatedDamage());toggle(r,"Bold critical hits","Emphasize confirmed vanilla critical hits.",d.boldCriticalDamage(),v->draft.damage("boldCriticalDamage",v),d.enabled()&&d.hitEnabled());toggle(r,"Include shield damage","Reported: actual durability loss, with a calculated fallback after 2 seconds. Calculated: estimate; Use enemy gear averages visible Unbreaking.",d.hitShieldEnabled(),v->draft.damage("hitShieldEnabled",v),d.enabled()&&d.hitEnabled());text(r,"Shield hit message","Supports {damage} and {blocks}.",d.hitShieldTemplate(),v->draft.damage("hitShieldTemplate",v),d.enabled()&&d.hitEnabled()&&d.hitShieldEnabled());template(r,"Hit message",d.hitTemplate(),true);appearance(r,2);}
        if(tab==2){card(r,"CUMULATIVE TRACKER");toggle(r,"Show damage total","Accumulate confirmed damage separately for each player.",d.trackerEnabled(),v->draft.damage("trackerEnabled",v),d.enabled());slider(r,"Reset timeout","Seconds since the last confirmed hit before that player's total resets.",d.trackerSeconds(),1,300,1,v->draft.damage("trackerSeconds",(int)v),d.enabled()&&(d.trackerEnabled()||d.shieldTrackerEnabled()));card(r,"HUD VISIBILITY");toggle(r,"Always visible","Keep the HUD shown until the stored total resets or the player dies.",d.trackerHudAlwaysVisible(),v->draft.damage("trackerHudAlwaysVisible",v),d.enabled()&&(d.trackerEnabled()||d.shieldTrackerEnabled()));slider(r,"HUD lifetime","Seconds after each hit before the HUD fades out.",d.trackerHudSeconds(),1,300,1,v->draft.damage("trackerHudSeconds",(int)v),d.enabled()&&(d.trackerEnabled()||d.shieldTrackerEnabled())&&!d.trackerHudAlwaysVisible());text(r,"Tracker message","Supports {player} and {damage}. Preview: "+CumulativeDamageText.format(d.trackerTemplate(),"Opponent",42.5),d.trackerTemplate(),v->draft.damage("trackerTemplate",v),d.enabled()&&d.trackerEnabled());appearance(r,7);card(r,"SHIELD TRACKER");toggle(r,"Show shield total","Separate mace/spear shield durability total per player. Shares tracker timers. Reported uses actual loss, falling back to an estimate after 2 seconds.",d.shieldTrackerEnabled(),v->draft.damage("shieldTrackerEnabled",v),d.enabled());text(r,"Shield tracker message","Supports {player} and {damage}.",d.shieldTrackerTemplate(),v->draft.damage("shieldTrackerTemplate",v),d.enabled()&&d.shieldTrackerEnabled());appearance(r,9);}
        if(tab==3){card(r,"WEAPON FILTER");boolean tracking=d.hitEnabled()||d.trackerEnabled()||d.shieldTrackerEnabled();toggle(r,"Mace","Track mace attacks.",d.maceEnabled(),v->draft.damage("maceEnabled",v),d.enabled()&&tracking);toggle(r,"Spear","Track spear jabs and charges.",d.spearEnabled(),v->draft.damage("spearEnabled",v),d.enabled()&&tracking);toggle(r,"Sword and axe","Track conventional melee weapons.",d.swordAxeEnabled(),v->draft.damage("swordAxeEnabled",v),d.enabled()&&tracking);}
        if(tab==4){card(r,"HUD STUDIO");note(r,"Fall, Hit, and cumulative tracker placement and styling are configured with their HUD elements.");appearance(r,1);appearance(r,2);appearance(r,7);appearance(r,9);}reset(r);}

    private void swaps(LinearLayout r){title(r,"Attribute Swaps","Feedback and detection rules are intentionally separate.");card(r,"FEEDBACK");toggle(r,"HUD notification","Show a short overlay message.",draft.swap.visualEnabled(),v->draft.swap("visualEnabled",v),draft.swap.enabled());toggle(r,"Sound","Play feedback when a swap is detected.",draft.swap.soundEnabled(),v->draft.swap("soundEnabled",v),draft.swap.enabled());text(r,"Sound ID","Registered Minecraft sound identifier.",draft.swap.soundId(),v->draft.swap("soundId",v),draft.swap.enabled()&&draft.swap.soundEnabled());action(r,"Test sound",()->AttributeSwaps.playSound(draft.swap.soundId()));card(r,"DETECTION");toggle(r,"Weapons only","Ignore swaps to items without weapon attributes.",draft.swap.weaponOnly(),v->draft.swap("weaponOnly",v),draft.swap.enabled());toggle(r,"Successful hits only","Require combat confirmation before detecting the swap.",draft.swap.successfulHitOnly(),v->draft.swap("successfulHitOnly",v),draft.swap.enabled());appearance(r,5);reset(r);}

    private void survival(LinearLayout r){title(r,"Survival Instincts","Warnings, item rules, audio, and damage feedback are separated into focused tabs.");tabs(r,"Totem","Health & Hunger","Audio","Damage Indicator","Repot Warning");var s=draft.survival;
        if(tab==0){card(r,"TOTEM WARNING");toggle(r,"Retotem warning","Warn when a carried totem can fill an empty offhand.",s.retotemEnabled(),v->draft.survival("retotemEnabled",v),s.enabled());text(r,"Message","Text displayed by the warning.",s.retotemText(),v->draft.survival("retotemText",v),s.enabled()&&s.retotemEnabled());appearance(r,3);}
        if(tab==1){card(r,"TRIGGERS");toggle(r,"Health and hunger warnings","Enable actionable survival alerts.",s.healingEnabled(),v->draft.survival("healingEnabled",v),s.enabled());slider(r,"Low health","Trigger below this percentage.",s.healthPercent(),0,100,1,v->draft.survival("healthPercent",v),s.enabled()&&s.healingEnabled());slider(r,"Low saturation","Trigger below this saturation value.",s.saturationThreshold(),0,20,.5,v->draft.survival("saturationThreshold",v),s.enabled()&&s.healingEnabled());card(r,"MESSAGES");text(r,"Low health",null,s.healthText(),v->draft.survival("healthText",v),true);text(r,"Low saturation",null,s.saturationText(),v->draft.survival("saturationText",v),true);text(r,"Combined",null,s.combinedText(),v->draft.survival("combinedText",v),true);card(r,"ACTIONABLE ITEMS");itemList(r,"Healing items",s.healingItems(),SurvivalItemRule.healingDefaults(),"healingItems");itemList(r,"Saturation items",s.saturationItems(),SurvivalItemRule.saturationDefaults(),"saturationItems");appearance(r,4);}
        if(tab==2){card(r,"PLAYLIST");row(r,"Warning sounds","One entry plays on each warning beat.",button("Edit "+s.sounds().size(),72,b->minecraft.gui.setScreen(new SoundPlaylistScreen(this,s.sounds(),v->{draft.survival("sounds",v);rebuildWidgets();}))),true);advanced(r,()->{slider(r,"Threshold interval","Seconds between notes at the warning threshold.",s.audioStartInterval(),.05,3,.05,v->draft.survival("audioStartInterval",v),true);slider(r,"Critical interval","Seconds between notes near zero health.",s.audioEndInterval(),.05,3,.05,v->draft.survival("audioEndInterval",v),true);});}
        if(tab==3){card(r,"DAMAGE FEEDBACK");toggle(r,"Damage indicator","Flash a fading border when health or absorption is lost.",s.damageIndicatorEnabled(),v->draft.survival("damageIndicatorEnabled",v),s.enabled());slider(r,"Thickness","Border width in GUI pixels.",s.damageIndicatorThickness(),1,80,1,v->draft.survival("damageIndicatorThickness",(int)v),s.enabled()&&s.damageIndicatorEnabled());slider(r,"Transparency","Higher values make the border more visible.",s.damageIndicatorOpacity()*100,1,100,1,v->draft.survival("damageIndicatorOpacity",v/100),s.enabled()&&s.damageIndicatorEnabled());color(r,"Border color",s.damageIndicatorColor(),v->draft.survival("damageIndicatorColor",v));}if(tab==4)repot(r);reset(r);}

    private void repot(LinearLayout r) {
        var s=draft.survival; var c=s.repot(); boolean active=s.enabled()&&c.enabled();
        card(r,"REPOT WARNING");
        toggle(r,"Repot warning","Warn only for carried potions; ambient effects are ignored.",c.enabled(),v->draft.repot("enabled",v),s.enabled());
        row(r,"Effects","Selection order controls the compact warning row.",button("Edit "+c.effects().size(),72,b->minecraft.gui.setScreen(new RepotEffectScreen(this,c.effects(),v->{draft.repot("effects",v);rebuildWidgets();}))),active);
        slider(r,"Duration threshold","Seconds remaining; 0 disables pre-expiry warnings.",c.thresholdSeconds(),0,600,1,v->draft.repot("thresholdSeconds",(int)v),active);
        slider(r,"After expiry","Seconds after expiry or a totem clear; 0 disables persistence.",c.graceSeconds(),0,600,1,v->draft.repot("graceSeconds",(int)v),active);
        choice(r,"Display",c.icons()?"Effect icons":"Text",()->draft.repot("icons",!c.icons()),active);
        slider(r,"Icon spacing","Gap in GUI pixels.",c.iconSpacing(),0,20,1,v->draft.repot("iconSpacing",(int)v),active&&c.icons());
        text(r,"Message","{effect} inserts the effect list.",c.template(),v->draft.repot("template",v),active&&!c.icons());
        card(r,"ATTENTION");
        var a=c.attention();
        toggle(r,"Pulsing","Speeds up as effects approach zero.",a.pulsing(),v->draft.repotAttention("pulsing",v),active);
        slider(r,"Slow pulse interval","Seconds per pulse at the warning threshold.",a.slowInterval(),.1,5,.05,v->draft.repotAttention("slowInterval",v),active&&a.pulsing());
        slider(r,"Fast pulse interval","Seconds per pulse at zero; must not exceed slow interval.",a.fastInterval(),.1,5,.05,v->draft.repotAttention("fastInterval",v),active&&a.pulsing());
        toggle(r,"Change color when ended","Color effect names or outline icons after expiry.",a.endedColorEnabled(),v->draft.repotAttention("endedColorEnabled",v),active);
        color(r,"Ended effect color",a.endedColor(),v->draft.repotAttention("endedColor",v));
        appearance(r,8);
    }

    private void reach(LinearLayout r) {
        title(r,"Reach Outlines","Highlight reachable placement faces and liquid sources.");
        tabs(r,"Regular","Liquid Sources");
        boolean liquids=tab==1;
        var c=draft.reach; var l=c.liquidSources();
        boolean active=c.enabled()&&(!liquids||l.enabled());
        BiConsumer<String,Object> set=liquids?draft::liquidSources:draft::reach;
        if(liquids) {
            card(r,"LIQUID SOURCES");
            toggle(r,"Liquid source outlines","Show sources you can target within reach.",l.enabled(),v->draft.liquidSources("enabled",v),c.enabled());
            toggle(r,"Water","Highlight water source blocks.",l.water(),v->draft.liquidSources("water",v),active);
            toggle(r,"Lava","Highlight lava source blocks.",l.lava(),v->draft.liquidSources("lava",v),active);
            slider(r,"Maximum sources","Nearest targetable sources first.",l.maximumSources(),1,LiquidSourceConfig.MAX_SOURCES,1,v->draft.liquidSources("maximumSources",(int)v),active);
        }
        card(r,"DETECTION");
        toggle(r,"Top faces only","Ignore side and bottom faces.",liquids?l.topFacesOnly():c.topFacesOnly(),v->set.accept("topFacesOnly",v),active);
        var hard=liquids?l.hardToReachMode():c.hardToReachMode();
        choice(r,"Hard-to-reach faces",hard.label(),()->set.accept("hardToReachMode",hard.next()),active);
        slider(r,"Minimum reachable area","Required reachable fraction of a face.",(liquids?l.minimumReachableArea():c.minimumReachableArea())*100,1,100,1,v->set.accept("minimumReachableArea",v/100),active);
        card(r,"RENDERING");
        var mode=liquids?l.renderMode():c.renderMode();
        choice(r,"Render mode",mode.label(),()->set.accept("renderMode",mode.next()),active);
        slider(r,"Intensity","Highlight opacity.",(liquids?l.intensity():c.intensity())*100,2,100,1,v->set.accept("intensity",v/100),active);
        slider(r,"Thickness","Wireframe width in pixels.",liquids?l.thickness():c.thickness(),1,ReachOutlineConfig.MAX_THICKNESS,1,v->set.accept("thickness",(int)v),active&&mode==OutlineRenderMode.WIREFRAME);
        color(r,"Highlight color",liquids?l.color():c.color(),v->set.accept("color",v),active);
        reset(r);
    }

    private void vectors(LinearLayout r){title(r,"Vectors","See motion direction and speed at a glance.");tabs(r,"Reticle","Velocity");var v=draft.vectors;
        if(tab==0){card(r,"MOTION RETICLE");toggle(r,"Show reticle","Shows where to look to align with current velocity.",v.reticleEnabled(),n->draft.vectors("reticleEnabled",n),v.enabled());card(r,"WHEN TO SHOW");toggle(r,"When gliding","Allow while actively gliding.",v.elytraOnly(),n->draft.vectors("elytraOnly",n),v.enabled()&&v.reticleEnabled());toggle(r,"When charging","Allow while charging a spear attack.",v.spearOnly(),n->draft.vectors("spearOnly",n),v.enabled()&&v.reticleEnabled());note(r,"With both filters off, the reticle is unrestricted.");card(r,"APPEARANCE");choice(r,"Icon",v.icon().label(),()->draft.vectors("icon",v.icon().next()),v.enabled()&&v.reticleEnabled());slider(r,"Size","Icon size in GUI pixels.",v.size(),3,31,2,n->draft.vectors("size",(int)n),v.enabled()&&v.reticleEnabled());slider(r,"Opacity",null,v.opacity()*100,5,100,1,n->draft.vectors("opacity",n/100),v.enabled()&&v.reticleEnabled());slider(r,"Stationary threshold","Hide below this speed in blocks/second.",v.stationaryThreshold(),0,20,.05,n->draft.vectors("stationaryThreshold",n),v.enabled()&&v.reticleEnabled());color(r,"Reticle color",v.color(),n->draft.vectors("color",n));}
        if(tab==1){card(r,"VELOCITY READOUT");toggle(r,"Show velocity","Display speed in blocks per second.",v.velocityEnabled(),n->draft.vectors("velocityEnabled",n),v.enabled());slider(r,"Display threshold","Hide at or below this speed in blocks/second.",v.velocityThreshold(),0,20,.05,n->draft.vectors("velocityThreshold",n),v.enabled()&&v.velocityEnabled());text(r,"Message","Supports {magnitude}. Preview: "+VectorsText.format(v.velocityTemplate(),12.5),v.velocityTemplate(),n->draft.vectors("velocityTemplate",n),v.enabled()&&v.velocityEnabled());colorScale(r,"Velocity colors",v.velocityColors(),n->draft.vectors("velocityColors",n));appearance(r,6);}reset(r);}

    private void hud(LinearLayout r){title(r,"HUD Studio","Select an element, preview its appearance, or open the screen layout editor.");card(r,"ELEMENTS");tabs(r,HUD);var s=draft.hud.get(hudElement=tab);card(r,"PREVIEW");if(hudElement==8)choice(r,"Sample state",new String[]{"Low duration","Ended","Mixed"}[draft.repotPreviewState],()->draft.repotPreviewState=(draft.repotPreviewState+1)%3,true);r.addChild(new HudSampleWidget(contentW,64,draft,hudElement));action(r,"Edit position & size",()->minecraft.gui.setScreen(new HudPlacementScreen(this,draft,hudElement)));card(r,"STYLE");if(hudElement==0||hudElement==7||hudElement==8||hudElement==9){slider(r,"Opacity",null,s.opacity()*100,5,100,1,v->hudChange(s.edit(s.x(),s.y(),s.scale(),s.color(),s.secondaryColor(),s.combinedColor(),s.width(),s.thickness(),v/100)),true);}if(hudElement==1)colorScale(r,"Fall colors",draft.damage.fallColors(),v->draft.damage("fallColors",v));else if(hudElement==2)colorScale(r,"Hit colors",draft.damage.hitColors(),v->draft.damage("hitColors",v));else color(r,"Primary color",s.color(),c->hudChange(s.edit(s.x(),s.y(),s.scale(),c,s.secondaryColor(),s.combinedColor(),s.width(),s.thickness(),s.opacity())));reset(r);}

    private void tracker(LinearLayout r){var t=draft.tracker;toggle(r,"Enable Tracker","Show locator-bar players.",t.enabled(),v->draft.tracker("enabled",v),true);card(r,"APPEARANCE");choice(r,"Placement",t.placement().label(),()->draft.tracker("placement",t.placement().next()),t.enabled());slider(r,"Radius","Distance from the crosshair in GUI pixels.",t.radius(),16,160,1,v->draft.tracker("radius",(int)v),t.enabled()&&t.placement()==TrackerPlacement.RING);slider(r,"Transparency","Opacity of heads, markers, and vertical arrows.",t.opacity()*100,5,100,1,v->draft.tracker("opacity",v/100),t.enabled());slider(r,"Icon size","Player head or color-marker size.",t.iconSize(),6,24,1,v->draft.tracker("iconSize",(int)v),t.enabled());slider(r,"Maximum players","0 shows every available player.",t.maxVisiblePlayers(),0,100,1,v->draft.tracker("maxVisiblePlayers",(int)v),t.enabled());choice(r,"Markers",t.displayMode().label(),()->draft.tracker("displayMode",t.displayMode().next()),t.enabled());card(r,"DISTANCE");slider(r,"Distance scaling","How strongly distant markers shrink.",t.distanceScalingStrength()*100,0,100,1,v->draft.tracker("distanceScalingStrength",v/100),t.enabled());toggle(r,"Show distance","Show the client-visible range beside each marker.",t.showDistance(),v->draft.tracker("showDistance",v),t.enabled());toggle(r,"Hide distant players","Hide bearing-only players; fade then hide players beyond the chosen range.",t.hideDistantPlayers(),v->draft.tracker("hideDistantPlayers",v),t.enabled());slider(r,"Start hiding at","Distance in blocks where fading begins.",t.hideStartDistance(),50,10000,10,v->draft.tracker("hideStartDistance",v),t.enabled()&&t.hideDistantPlayers());slider(r,"Near fade distance","Horizon icons fade when a player is closer than this many blocks.",t.nearFadeDistance(),1,256,1,v->draft.tracker("nearFadeDistance",v),t.enabled()&&t.placement()==TrackerPlacement.HORIZON);card(r,"VISIBILITY");toggle(r,"Only when List Players held","Uses the key currently bound to List Players.",t.onlyWhenPlayerListHeld(),v->draft.tracker("onlyWhenPlayerListHeld",v),t.enabled());toggle(r,"Hide locator bar","Hide the vanilla locator bar whenever this module is enabled.",t.hideLocatorBar(),v->draft.tracker("hideLocatorBar",v),t.enabled());reset(r);}

    private void title(LinearLayout r,String name,String info){r.addChild(new StringWidget(Component.literal(name),font));note(r,info);}private void card(LinearLayout r,String name){r.addChild(new StringWidget(Component.literal(name).withColor(0xff62d8ff),font));}
    private void note(LinearLayout r,String value){r.addChild(new StringWidget(Component.literal(value).withColor(0xffaab6c2),font));}
    private void row(LinearLayout r,String label,String desc,AbstractWidget control,boolean active){var line=LinearLayout.horizontal().spacing(6);var text=LinearLayout.vertical().spacing(1);text.addChild(new StringWidget(Math.max(80,contentW-control.getWidth()-12),10,Component.literal(label).withColor(active?0xffffffff:0xff6f7780),font));if(desc!=null)text.addChild(new StringWidget(Math.max(80,contentW-control.getWidth()-12),10,Component.literal(desc).withColor(active?0xff9ba8b5:0xff59616a),font));control.active=active;line.addChild(text);line.addChild(control);r.addChild(line);}
    private Button button(String text,int width,Button.OnPress press){return Button.builder(Component.literal(text),press).bounds(0,0,width,20).build();}
    private void toggle(LinearLayout r,String label,String desc,boolean value,Consumer<Boolean> set,boolean active){row(r,label,desc,button(value?"On":"Off",58,b->{set.accept(!value);rebuildWidgets();}),active);}
    private void choice(LinearLayout r,String label,String value,Runnable next,boolean active){row(r,label,null,button(value,112,b->{next.run();rebuildWidgets();}),active);}
    private void slider(LinearLayout r,String label,String desc,double value,double min,double max,double step,DoubleConsumer set,boolean active){var s=SettingsControls.slider("",value,min,max,step,132,v->{set.accept(v);if(apply!=null){apply.active=draft.validation().isEmpty();}});row(r,label,desc,s,active);}
    private void text(LinearLayout r,String label,String desc,String value,Consumer<String> set,boolean active){var box=new EditBox(font,0,0,150,20,Component.literal(label));box.setMaxLength(160);box.setValue(value);box.setResponder(v->{set.accept(v);if(apply!=null)apply.active=draft.validation().isEmpty();});row(r,label,desc,box,active);}
    private void template(LinearLayout r,String label,String value,boolean hit){text(r,label,(hit?"Supports {damage} and {blocks}.":"Supports {blocks}.")+" Preview: "+DamageText.format(value,12.5,18),value,v->draft.damage(hit?"hitTemplate":"fallTemplate",v),true);}
    private void color(LinearLayout r,String label,int value,IntConsumer set){color(r,label,value,set,true);}
    private void color(LinearLayout r,String label,int value,IntConsumer set,boolean active){var edit=Button.builder(Component.literal("■ Edit").withColor(value),b->minecraft.gui.setScreen(new ColorPickerScreen(this,value,c->{set.accept(c);rebuildWidgets();}))).bounds(0,0,68,20).build();row(r,label,String.format("#%06X",value),edit,active);}
    private void colorScale(LinearLayout r,String label,ColorScale scale,Consumer<ColorScale> set){boolean gearDomain="Hit colors".equals(label)&&draft.damage.useEnemyGear();ColorScale effective=gearDomain?scale.withDomain(0,20):scale;int sample=effective.mode()==ColorMode.FLAT?effective.flatColor():effective.color((effective.minimum()+effective.maximum())/2);String mode=scale.mode()==ColorMode.FLAT?"Flat":"Gradient";var edit=Button.builder(Component.literal("■ "+mode).withColor(sample),b->minecraft.gui.setScreen(new ColorScaleEditorScreen(this,label,scale,gearDomain,v->{set.accept(v);rebuildWidgets();}))).bounds(0,0,92,20).build();row(r,label,mode+(gearDomain?" color rule · 0–20 while using gear":" color rule"),edit,true);}
    private void itemList(LinearLayout r,String label,java.util.List<SurvivalItemRule> items,java.util.List<SurvivalItemRule> defaults,String field){var controls=LinearLayout.horizontal().spacing(4);controls.addChild(new RotatingItemPreview(items));controls.addChild(button("Edit "+items.size(),70,b->minecraft.gui.setScreen(new SurvivalItemEditor(this,label,items,defaults,v->{draft.survival(field,v);rebuildWidgets();}))));var line=LinearLayout.horizontal().spacing(6);line.addChild(new StringWidget(Math.max(80,contentW-118),20,Component.literal(label),font));line.addChild(controls);r.addChild(line);}
    private void tabs(LinearLayout r,String... names){
        int columns=Math.max(1,Math.min(names.length,contentW/100));
        int w=(contentW-(columns-1)*3)/columns;
        LinearLayout line=null;
        for(int i=0;i<names.length;i++){
            if(i%columns==0){line=LinearLayout.horizontal().spacing(3);r.addChild(line);}
            int n=i;var b=button((tab==i?"• ":"")+names[i],w,x->{tab=n;rebuildWidgets();});b.active=tab!=i;line.addChild(b);
        }
    }
    private void appearance(LinearLayout r,int element){card(r,"APPEARANCE");row(r,HUD[element],"Placement and styling in HUD Studio.",button("Open",60,b->{page=8;tab=element;rebuildWidgets();}),true);}
    private void advanced(LinearLayout r,Runnable contents){int key=page*4+Math.min(tab,3);r.addChild(button((expanded[key]?"▾ ":"▸ ")+"Advanced",110,b->{expanded[key]=!expanded[key];rebuildWidgets();}));if(expanded[key])contents.run();}
    private void action(LinearLayout r,String label,Runnable action){r.addChild(button(label,Math.min(190,contentW),b->action.run()));}
    private void reset(LinearLayout r){reset(r,page);}
    private void reset(LinearLayout r,int section){action(r,"Reset this section",()->confirm("Reset "+PAGES[section]+"?",()->{draft.reset(section);minecraft.gui.setScreen(this);}));}
    private void confirm(String title,Runnable yes){minecraft.gui.setScreen(new SettingsConfirmScreen(this,title,"This changes only the current draft.",yes,()->minecraft.gui.setScreen(this)));}
    private void hudChange(HudStyle style){draft.hud=draft.hud.with(hudElement,style);}
    private void hudCopyPitch(){var s=draft.hud.pitch();draft.hud=draft.hud.with(0,s.edit(s.x(),s.y(),s.scale(),s.color(),s.secondaryColor(),s.combinedColor(),draft.pitch.width(),draft.pitch.thickness(),s.opacity()));}
    private void apply(){apply(false);}
    private void apply(boolean close){try{draft.apply();draft=new SettingsSession();error="";if(close)minecraft.gui.setScreen(parent);else rebuildWidgets();}catch(IOException e){error=e.getMessage();if(close)minecraft.gui.setScreen(this);else rebuildWidgets();}}
    Screen profileReturnParent(){return parent;}
    private void closeRequested(){if(!draft.dirty())minecraft.gui.setScreen(parent);else minecraft.gui.setScreen(new SettingsConfirmScreen(this,"Unsaved changes","Apply changes before closing?",()->apply(true),()->minecraft.gui.setScreen(parent)));}public void onClose(){closeRequested();}
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){g.fill(0,0,width,height,0xff0e141b);g.fill(0,0,sidebar,height,0xff171f29);g.fill(sidebar,0,sidebar+1,height,0xff334353);g.fill(sidebar,0,width,35,0xff131b24);super.extractRenderState(g,mx,my,dt);g.text(font,"SYLVYESPVP HUD",13,14,0xff62d8ff);g.text(font,PAGES[page],contentX,14,0xffffffff);String s=!draft.validation().isEmpty()?draft.validation():error;if(!s.isEmpty())g.text(font,s,contentX,height-40,0xffff7777);else if(draft.dirty())g.text(font,"Unapplied changes",contentX,height-40,0xffffc766);}
}
