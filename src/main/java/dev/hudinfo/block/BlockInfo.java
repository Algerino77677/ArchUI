package dev.hudinfo.block;

import dev.hudinfo.config.BlockInfoOptions;
import dev.hudinfo.config.HudConfig;
import dev.hudinfo.crop.CropTargetReader;
import dev.hudinfo.hud.HudGeometry.Size;
import dev.hudinfo.module.HudElement;
import dev.hudinfo.theme.HudPainter;
import dev.hudinfo.theme.ThemeStyle;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Read-only inspection of the native crosshair target in the loaded client world. */
public final class BlockInfo implements HudElement {
    private record Card(Font font, Language language, ThemeStyle style, BlockInfoOptions mode,
                        int width, int height, double guiScale, double scale, boolean preview, List<FormattedCharSequence> lines,
                        int titleLines, int lineHeight, Size size) {}

    private final LongPredicate cropOwnsTarget;
    private WeakReference<ClientLevel> world = new WeakReference<>(null);
    private BlockState state;
    private long position;
    private boolean waxed;
    private long changes;
    private net.minecraft.world.item.ItemStack observedTool=net.minecraft.world.item.ItemStack.EMPTY;private net.minecraft.world.level.GameType observedGameType;private boolean toolDirty=true,observedRestricted,observedCorrect;private List<Component> toolRows=List.of();
    private Card card;
    private BlockInfoOptions mode = BlockInfoOptions.CONTEXTUAL;
    private Object settingsIdentity;private int sectionsSignature;
    private double scale = 1;
    private dev.hudinfo.config.InformationSections sections=new dev.hudinfo.config.InformationSections(null);
    private boolean editorFrozen,explicitContextDemo;private long timingRevision=-1;
    private dev.hudinfo.config.ContainerInfoOptions knowledge=dev.hudinfo.config.ContainerInfoOptions.read(null);
    private int knowledgeSettings;private long knowledgeVersion=-1,knowledgeSecond=-1;private dev.hudinfo.inventory.preview.PreviewSnapshot contentsPreview;private dev.hudinfo.interaction.ContainerKnowledge.View demoKnowledge;private String demoChoice="";
    private dev.hudinfo.interaction.ContainerKnowledge.Snapshot storageSnapshot;private int snapshotCell;private double snapshotScale=1,snapshotOpacity=.9,snapshotDelay=.2;private boolean worldSnapshot=true,snapshotLastSeen=true;private long targetSince;
    private boolean storageCard;private double storageZoom=1;private Size rawStorageSize=new Size(1,1);
    private boolean honeyBar;private double honeyFraction;
    public Integer observedHoney(){return state!=null&&state.getBlock() instanceof BeehiveBlock?state.getValue(BeehiveBlock.HONEY_LEVEL):null;}
    public Integer observedBeeCount(){return null;}

    public BlockInfo(LongPredicate cropOwnsTarget) {
        this.cropOwnsTarget = cropOwnsTarget;
    }

    @Override public String id() { return "block_info"; }
    public long changes() { return changes; }

    public dev.hudinfo.module.InformationField observedBlock(long epoch) {
        return observedBlock == null || observedBlock.worldEpoch() != epoch ? null : observedBlock;
    }

    private dev.hudinfo.module.InformationField observedBlock;

    @Override public void configure(HudConfig.Module settings, boolean preview) {
        scale = settings.layout.scale;explicitContextDemo=settings.settings.has("contextDemo");snapshotScale=dev.hudinfo.config.ContainerInfoOptions.number(settings.settings,"snapshotScale");snapshotOpacity=dev.hudinfo.config.ContainerInfoOptions.number(settings.settings,"snapshotOpacity");snapshotDelay=dev.hudinfo.config.ContainerInfoOptions.number(settings.settings,"snapshotDelay");worldSnapshot=dev.hudinfo.config.ContainerInfoOptions.flag(settings.settings,"worldSnapshot");snapshotLastSeen=dev.hudinfo.config.ContainerInfoOptions.flag(settings.settings,"snapshotLastSeen");
        int signature=dev.hudinfo.config.ContainerInfoOptions.fingerprint(settings.settings);if(signature!=knowledgeSettings){knowledgeSettings=signature;knowledge=dev.hudinfo.config.ContainerInfoOptions.read(settings.settings);card=null;}
        long version=dev.hudinfo.interaction.ContainerKnowledge.revision(),second=System.nanoTime()/1_000_000_000L;if(version!=knowledgeVersion||second!=knowledgeSecond){knowledgeVersion=version;knowledgeSecond=second;card=null;}
        if (settingsIdentity != settings.settings || sectionsSignature!=dev.hudinfo.config.InformationSections.fingerprint(settings.settings)) {
            settingsIdentity = settings.settings;sectionsSignature=dev.hudinfo.config.InformationSections.fingerprint(settings.settings);sections=new dev.hudinfo.config.InformationSections(settings.settings);card=null;
            mode = BlockInfoOptions.read(settings.settings);
        }
    }

    @Override public void tick(Minecraft client, HudConfig.Module settings) {
        observe(client, settings, -1, 0);
    }

    public void observe(Minecraft client, HudConfig.Module settings, long epoch, long tick) {
        configure(settings, false);
        boolean frozen=dev.hudinfo.ui.ConfigScreen.retainsTarget(client.gui.screen())&&world.get()==client.level;if(frozen!=editorFrozen){editorFrozen=frozen;card=null;}if(frozen&&state!=null)return;
        if (mode == BlockInfoOptions.HIDDEN || client.level == null || client.player == null || !client.player.isAlive()
                || client.gui.screen() != null || client.gui.hud.isHidden()
                || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !CropTargetReader.loaded(client.level, hit.getBlockPos())) {
            clearTarget();
            return;
        }
        var pos = hit.getBlockPos();
        var next = client.level.getBlockState(pos);
        var hand=client.player.getMainHandItem();var gameType=client.gameMode.getPlayerMode();boolean restricted=client.player.blockActionRestricted(client.level,pos,gameType),correct=client.player.hasCorrectToolForDrops(next);
        if(toolDirty||state!=next||!net.minecraft.world.item.ItemStack.matches(observedTool,hand)||observedGameType!=gameType||observedRestricted!=restricted||observedCorrect!=correct){observedTool=hand.copy();observedGameType=gameType;observedRestricted=restricted;observedCorrect=correct;toolRows=ToolRequirements.rows(next,hand,gameType,correct,restricted);toolDirty=false;card=null;changes++;}
        if(showProcess()&&dev.hudinfo.interaction.FurnaceTiming.supports(next)){dev.hudinfo.interaction.FurnaceTiming.observe(client,pos,next,epoch);long version=dev.hudinfo.interaction.FurnaceTiming.revision(client);if(version!=timingRevision){timingRevision=version;card=null;}}else if(timingRevision!=-1){dev.hudinfo.interaction.FurnaceTiming.clear();timingRevision=-1;}
        if (next.isAir()) {
            clearTarget();
            return;
        }
        // Signs sync their wax flag with the ordinary block-entity tag/update. A missing
        // client entity is unknown, so the card only displays a positive observed flag.
        boolean nextWaxed = next.hasBlockEntity()
            && client.level.getBlockEntity(pos) instanceof SignBlockEntity sign && sign.isWaxed();
        if (world.get() != client.level || position != pos.asLong() || state != next || waxed != nextWaxed) {
            if(state==null||position!=pos.asLong()||world.get()!=client.level||state.getBlock()!=next.getBlock())targetSince=System.nanoTime();
            if (world.get() != client.level) world = new WeakReference<>(client.level);
            position = pos.asLong();
            state = next;
            waxed = nextWaxed;
            observedBlock = new dev.hudinfo.module.InformationField("block.type",
                new dev.hudinfo.module.InformationField.Subject(client.level.dimension().identifier(), "block", Long.toString(position)),
                epoch, -1, tick, "", dev.hudinfo.module.InformationField.Source.CLIENT_OBSERVATION,
                dev.hudinfo.module.InformationField.Availability.AVAILABLE,
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(next.getBlock()).toString());
            changes++;
            card = null;
        }
    }

    @Override public boolean visible(Minecraft client) {
        boolean storage=state!=null&&(state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock||state.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock||state.is(Blocks.BARREL));return client.gui.screen() == null && (!worldSnapshot||!storage||System.nanoTime()-targetSince>=(long)(snapshotDelay*1e9)) && visibleInStudio(client);
    }

    @Override public boolean visibleInStudio(Minecraft client) {
        return mode != BlockInfoOptions.HIDDEN && (state != null || client.gui.screen() instanceof dev.hudinfo.ui.StudioScreen&&dev.hudinfo.interaction.ContainerKnowledge.current().snapshot()!=null) && client.level == world.get()
            && client.player != null && client.player.isAlive()
            && (editorFrozen || client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            && hit.getBlockPos().asLong() == position);
    }

    // World cards convey player-facing observations; menu IDs, epochs and receipt clocks belong in diagnostics.
    private static boolean worldKnowledgeRow(Component row) {
        if (!(row.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text)) return true;
        return !java.util.Set.of("hudinfo.knowledge.menu_source", "hudinfo.knowledge.block_source",
            "hudinfo.knowledge.location", "hudinfo.knowledge.received", "hudinfo.knowledge.capacity", "hudinfo.knowledge.counts", "hudinfo.knowledge.recipe_counts", "hudinfo.knowledge.process_unavailable", "hudinfo.storage.bind_hint", "hudinfo.storage.key_hint").contains(text.getKey());
    }

    @Override public Size measure(Minecraft client, ThemeStyle style, boolean preview) {
        var font = dev.hudinfo.theme.NativeTypography.font();
        var language = Language.getInstance();
        int width = client.getWindow().getGuiScaledWidth();
        if (card != null && card.font() == font && card.language() == language && card.style() == style
                && card.mode() == mode && card.width() == width && card.height()==client.getWindow().getGuiScaledHeight() && card.guiScale()==client.getWindow().getGuiScale() && card.scale() == scale && card.preview() == preview) {
            return card.size();
        }
        String sampleCase=explicitContextDemo?sections.demo(true):!knowledge.demo().equals("OFF")?knowledge.demo():"BLOCK";
        boolean containerDemo=preview&&java.util.Set.of("FURNACE","LIVE_CHEST","LAST_KNOWN","UNKNOWN","NO_DATA").contains(sampleCase);
        if(containerDemo&&!demoChoice.equals(sampleCase)){demoChoice=sampleCase;demoKnowledge=dev.hudinfo.interaction.ContainerKnowledge.demo(demoChoice);}
        var studioKnowledge=!preview&&state==null&&client.gui.screen() instanceof dev.hudinfo.ui.StudioScreen?dev.hudinfo.interaction.ContainerKnowledge.current():null;
        var shown = containerDemo? (sampleCase.equals("FURNACE")?Blocks.FURNACE:Blocks.CHEST).defaultBlockState():preview ? sampleCase.startsWith("HIVE_")?Blocks.BEE_NEST.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,sampleCase.equals("HIVE_EMPTY")?0:sampleCase.equals("HIVE_FULL")?5:3):sampleCase.startsWith("ORE_")?Blocks.DIAMOND_ORE.defaultBlockState():Blocks.OAK_LOG.defaultBlockState() : studioKnowledge!=null&&studioKnowledge.snapshot()!=null?Blocks.AIR.defaultBlockState():state;
        if (shown == null) return new Size(1, 1);

        int padding = style.padding;
        int textWidth = Math.max(24, (int) ((Math.min(210, width * .65) / Math.max(1, scale)
            - padding * 2) / style.textScale));
        var title=studioKnowledge!=null&&studioKnowledge.snapshot()!=null?studioKnowledge.snapshot().title():containerDemo&&sampleCase.equals("NO_DATA")?dev.hudinfo.interaction.ContainerKnowledge.text("station_no_data"):shown.getBlock().getName();
        var lines = new ArrayList<>(font.split(title, textWidth));
        int titleLines = lines.size();
        if(!preview&&editorFrozen)lines.addAll(font.split(Component.translatable("hudinfo.entity.last_target"),textWidth));
        boolean hive=shown.getBlock() instanceof BeehiveBlock;
        java.util.List<Component> detailRows;
        if(studioKnowledge!=null)detailRows=List.of();else if(hive){var list=new java.util.ArrayList<Component>();if(sections.flag("hiveInfo")){int honey=shown.getValue(BeehiveBlock.HONEY_LEVEL);for(String section:sections.order(true).split("_")){if(section.equals("STATS")&&sections.flag("sectionStats")){list.add(Component.translatable(honey==5?"hudinfo.block_info.honey_ready":"hudinfo.block_info.honey",honey,5));if(sections.flag("showUnavailable"))list.add(Component.translatable("hudinfo.context.bees_unknown"));}if(section.equals("STATE")&&sections.flag("sectionState")&&honey==5)list.add(Component.translatable("hudinfo.context.harvest_hint"));}}detailRows=list;}else detailRows=details(shown,!preview&&waxed,preview&&mode==BlockInfoOptions.HIDDEN?BlockInfoOptions.CONTEXTUAL:mode);
        honeyBar=hive&&sections.flag("hiveInfo")&&sections.flag("sectionStats");honeyFraction=honeyBar?shown.getValue(BeehiveBlock.HONEY_LEVEL)/5.:0;
        if(sections.flag("sectionStats")){var requirements=preview&&sampleCase.startsWith("ORE_")?ToolRequirements.rows(shown,new net.minecraft.world.item.ItemStack(sampleCase.equals("ORE_CORRECT_TOOL")?net.minecraft.world.item.Items.IRON_PICKAXE:net.minecraft.world.item.Items.STONE_PICKAXE),net.minecraft.world.level.GameType.SURVIVAL,sampleCase.equals("ORE_CORRECT_TOOL"),false):preview?List.<Component>of():toolRows;for(var row:requirements)lines.addAll(font.split(row,textWidth));}
        for (Component detail : detailRows) {
            lines.addAll(font.split(detail, textWidth));
        }
        if(!preview&&showProcess()&&dev.hudinfo.interaction.FurnaceTiming.supports(shown))for(var row:dev.hudinfo.interaction.FurnaceTiming.rows(client))lines.addAll(font.split(row,textWidth));
        contentsPreview=null;storageSnapshot=null;storageCard=false;storageZoom=1;
        if(containerDemo||studioKnowledge!=null||!preview&&dev.hudinfo.interaction.ContainerKnowledge.supportsBlock(net.minecraft.core.BlockPos.of(position))){
            var view=containerDemo?demoKnowledge:studioKnowledge!=null?studioKnowledge:dev.hudinfo.interaction.ContainerKnowledge.at(net.minecraft.core.BlockPos.of(position));
            boolean storage=containerDemo&&!sampleCase.equals("FURNACE")||shown.getBlock() instanceof net.minecraft.world.level.block.ChestBlock||shown.getBlock() instanceof net.minecraft.world.level.block.ShulkerBoxBlock||shown.is(Blocks.BARREL);
            storageCard=storage&&worldSnapshot&&knowledge.containers()&&knowledge.history();
            if(storage&&worldSnapshot&&knowledge.containers()&&knowledge.history()&&(preview||editorFrozen||System.nanoTime()-targetSince>=(long)(snapshotDelay*1e9))){var snap=view.snapshot();if(snap!=null&&(snap.capacity()==27||snap.capacity()==54)){storageSnapshot=snap;if(snapshotLastSeen)lines.addAll(font.split(dev.hudinfo.interaction.ContainerKnowledge.text("last_seen"),textWidth));}else lines.addAll(font.split(dev.hudinfo.interaction.ContainerKnowledge.text("not_viewed"),textWidth));}else if(!storage&&!BlockDetails.craftingStation(shown)){var presentation=dev.hudinfo.interaction.ContainerKnowledge.present(view,knowledge);for(var row:presentation.rows())if(worldKnowledgeRow(row))lines.addAll(font.split(row,textWidth));contentsPreview=presentation.preview();}
        }
        snapshotCell=18;
        if(storageCard){var snap=storageSnapshot;lines.clear();var header=snap==null?title:snap.title();boolean compact=knowledge.mode().equals("COMPACT");int headerWidth=(int)(9*snapshotCell/style.textScale);if(compact)lines.add(dev.hudinfo.hud.HudText.fit(font,header,headerWidth).getVisualOrderText());else lines.addAll(font.split(header,headerWidth));titleLines=lines.size();if(snap==null)lines.add(dev.hudinfo.interaction.ContainerKnowledge.text("not_viewed").getVisualOrderText());else{if(snapshotLastSeen)lines.add(dev.hudinfo.interaction.ContainerKnowledge.text("last_seen").getVisualOrderText());if(!compact&&knowledge.counts())lines.add(Component.translatable("hudinfo.storage.occupied_short",snap.occupied(),snap.capacity()).getVisualOrderText());}}

        int widest = lines.stream().mapToInt(font::width).max().orElse(1);
        if(contentsPreview!=null)widest=Math.max(widest,(int)Math.ceil(Math.min(8,contentsPreview.entries().size())*18/style.textScale));
        if(storageSnapshot!=null)widest=Math.max(widest,(int)Math.ceil(snapshotCell*9/style.textScale));
        int lineHeight = (int) Math.ceil((dev.hudinfo.theme.NativeTypography.lineHeight(font) + 2) * style.textScale);
        var size = new Size((int) Math.ceil(widest * style.textScale) + 2 * padding,
            lines.size() * lineHeight + 2 * padding+(honeyBar?7:0)+(storageSnapshot==null?0:(storageSnapshot.capacity()/9)*snapshotCell+2)+dev.hudinfo.interaction.InteractionInfo.Card.iconHeight(contentsPreview));
        rawStorageSize=size;if(storageCard){storageZoom=dev.hudinfo.hud.HudGeometry.contextScale(client.getWindow().getGuiScale(),scale,width,client.getWindow().getGuiScaledHeight(),size.width(),size.height(),knowledge.mode().equals("COMPACT"),snapshotScale);size=new Size(Math.ceil(size.width()*storageZoom),Math.ceil(size.height()*storageZoom));}
        card = new Card(font, language, style, mode, width,client.getWindow().getGuiScaledHeight(),client.getWindow().getGuiScale(), scale, preview, List.copyOf(lines), titleLines, lineHeight, size);
        return size;
    }

    public static List<Component> details(BlockState state, boolean waxed, BlockInfoOptions mode) {
        return BlockDetails.describe(state, waxed, mode);
    }

    public boolean cropOwnsTarget() {
        return state != null && cropOwnsTarget.test(position);
    }

    public double presentationScale(){return storageZoom;}
    public void renderContents(HudPainter painter,boolean preview){render(painter,preview,false);}
    @Override public void render(HudPainter painter,boolean preview){render(painter,preview,true);}
    private void render(HudPainter painter,boolean preview,boolean frame) {
        // Runtime observation and editor planning share this presenter. Rebuild a card
        // invalidated since the cached plan before drawing, using the same measurement path.
        if (card == null || card.preview() != preview) measure(Minecraft.getInstance(),painter.style(),preview);
        if (card == null || card.preview() != preview) return;
        painter.graphics().pose().pushMatrix();try{painter.graphics().pose().scale((float)storageZoom);
        if(storageSnapshot!=null)painter=new HudPainter(painter.graphics(),painter.font(),painter.style(),painter.opacity()*snapshotOpacity);if(frame)painter.card((int) rawStorageSize.width(), (int) rawStorageSize.height(),false);
        int pad = painter.style().padding;
        for (int row = 0; row < card.lines().size(); row++) {
            painter.text(card.lines().get(row), pad, pad + row * card.lineHeight(), row < card.titleLines());
        }
        dev.hudinfo.interaction.InteractionInfo.Card.icons(painter,contentsPreview,pad,pad+card.lines().size()*card.lineHeight());
        if(storageSnapshot!=null){var g=painter.graphics();int top=pad+card.lines().size()*card.lineHeight()+2;for(int slot=0;slot<storageSnapshot.capacity();slot++){int x=pad+slot%9*snapshotCell,y=top+slot/9*snapshotCell;g.fill(x,y,x+snapshotCell-1,y+snapshotCell-1,dev.hudinfo.theme.ThemeStyle.argb(painter.style().border,painter.opacity()*.25));final int index=slot;var e=storageSnapshot.items().stream().filter(v->v.slot()==index).findFirst().orElse(null);if(e!=null&&painter.opacity()>0){var stack=new net.minecraft.world.item.ItemStack(e.stack().item(),e.stack().count(),e.stack().components());g.pose().pushMatrix();try{g.pose().translate(x+1,y+1).scale((snapshotCell-2)/16f);g.item(stack,0,0);g.itemDecorations(painter.font(),stack,0,0);}finally{g.pose().popMatrix();}}}}
        if(honeyBar)painter.progress(pad,pad+card.lines().size()*card.lineHeight()+2,(int)rawStorageSize.width()-pad*2,honeyFraction,painter.style().accent);
        }finally{painter.graphics().pose().popMatrix();}
    }

    private boolean showProcess(){return knowledge.stations()&&knowledge.live()&&knowledge.process();}

    private void clearTarget() {
        observedBlock = null;dev.hudinfo.interaction.FurnaceTiming.clear();timingRevision=-1;toolRows=List.of();observedTool=net.minecraft.world.item.ItemStack.EMPTY;observedGameType=null;toolDirty=true;
        if (state != null) {
            state = null;honeyBar=false;storageSnapshot=null;targetSince=0;
            waxed = false;
            card = null;
        }
    }

    @Override public void onWorldLeave() { clearTarget(); world.clear(); }
    @Override public void onDisable(Minecraft client) { onWorldLeave(); }
    @Override public void onResourcesReloaded() { card = null;toolDirty=true; }
}
