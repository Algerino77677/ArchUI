package dev.hudinfo.crop;

import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import static dev.hudinfo.crop.CropObservation.Goal.*;

/** Explicit 26.3 mechanisms, with bounded reads and no prediction of tree generation or spreading. */
public enum ExpandedCropAdapters implements CropGrowthAdapter {
    CANE,CACTUS,BAMBOO,STEM,SAPLING,MUSHROOM,CHORUS,VINES,KELP;
    public static final int VERTICAL_LIMIT=32;
    static void register(CropAdapterRegistry r){
        add(r,CANE,Blocks.SUGAR_CANE);add(r,CACTUS,Blocks.CACTUS);add(r,BAMBOO,Blocks.BAMBOO,Blocks.BAMBOO_SAPLING);
        add(r,STEM,Blocks.MELON_STEM,Blocks.PUMPKIN_STEM,Blocks.ATTACHED_MELON_STEM,Blocks.ATTACHED_PUMPKIN_STEM);
        add(r,SAPLING,Blocks.OAK_SAPLING,Blocks.SPRUCE_SAPLING,Blocks.BIRCH_SAPLING,Blocks.JUNGLE_SAPLING,
            Blocks.ACACIA_SAPLING,Blocks.DARK_OAK_SAPLING,Blocks.CHERRY_SAPLING,Blocks.PALE_OAK_SAPLING);
        add(r,MUSHROOM,Blocks.RED_MUSHROOM,Blocks.BROWN_MUSHROOM);add(r,CHORUS,Blocks.CHORUS_FLOWER);
        add(r,VINES,Blocks.CAVE_VINES,Blocks.CAVE_VINES_PLANT);add(r,KELP,Blocks.KELP,Blocks.KELP_PLANT);
    }
    private static void add(CropAdapterRegistry r,ExpandedCropAdapters adapter,Block... blocks){
        r.register(Identifier.fromNamespaceAndPath("hudinfo",adapter.name().toLowerCase(java.util.Locale.ROOT)),0,List.of(blocks),adapter);
    }
    private static BlockState at(ClientLevel level,BlockPos p){return CropTargetReader.loaded(level,p)?level.getBlockState(p):null;}
    private static Integer light(ClientLevel level,BlockPos p){
        return CropTargetReader.loaded(level,p) && level.getChunkSource().getLightEngine().lightOnInColumn(SectionPos.getZeroNode(SectionPos.asLong(p)))?level.getRawBrightness(p,0):null;
    }
    private static CropSnapshot.Conditions conditions(Integer light,boolean needsLight,BlockState soil,Boolean valid,Double chance,boolean complete){
        return new CropSnapshot.Conditions(light,needsLight,soil==null?null:soil.getBlock().getName().getString(),valid,null,null,chance,complete);
    }
    private static Boolean and(Boolean... values){boolean unknown=false;for(var value:values){if(Boolean.FALSE.equals(value))return false;unknown|=value==null;}return unknown?null:true;}
    private static Boolean empty(BlockState state){return state==null?null:state.isAir();}
    @Override public CropObservation observe(ClientLevel level,BlockPos pos,BlockState state){
        if(this==STEM)return stem(level,pos,state);
        if(this==SAPLING || this==MUSHROOM || this==CHORUS)return conditional(level,pos,state);
        return column(level,pos,state);
    }
    private boolean matches(BlockState s){
        if(s==null)return false;
        return switch(this){case CANE->s.is(Blocks.SUGAR_CANE);case CACTUS->s.is(Blocks.CACTUS);
            case BAMBOO->s.is(Blocks.BAMBOO)||s.is(Blocks.BAMBOO_SAPLING);
            case VINES->s.is(Blocks.CAVE_VINES)||s.is(Blocks.CAVE_VINES_PLANT);
            case KELP->s.is(Blocks.KELP)||s.is(Blocks.KELP_PLANT);default->false;};
    }
    private record Column(BlockPos bottom,BlockPos top,int height,boolean complete) {}
    private Column scan(ClientLevel level,BlockPos pos){
        BlockPos bottom=pos,top=pos;boolean complete=true;int height=1;
        for(var direction:List.of(Direction.DOWN,Direction.UP)){
            BlockPos cursor=pos;
            for(int i=0;i<=VERTICAL_LIMIT;i++){
                var next=cursor.relative(direction);
                if(level.isOutsideBuildHeight(next))break;
                var s=at(level,next);
                if(s==null){complete=false;break;}if(!matches(s))break;
                if(i==VERTICAL_LIMIT){complete=false;break;}
                cursor=next;height++;if(direction==Direction.DOWN)bottom=cursor;else top=cursor;
            }
        }
        return new Column(bottom,top,height,complete);
    }
    private CropObservation column(ClientLevel level,BlockPos pos,BlockState state){
        var scan=scan(level,pos);boolean down=this==VINES;var tip=down?scan.bottom():scan.top();
        var base=down?scan.top():scan.bottom();var support=base.relative(down?Direction.UP:Direction.DOWN);
        var soil=at(level,support);var tipState=at(level,tip);var nextPos=tip.relative(down?Direction.DOWN:Direction.UP);var next=at(level,nextPos);
        Boolean space=level.isOutsideBuildHeight(nextPos)?Boolean.FALSE
            :this==KELP?(next==null?null:next.is(Blocks.WATER)):empty(next);
        Boolean valid=null;
        Boolean cactusSupport=this==CACTUS?null:Boolean.TRUE;
        if(scan.complete() && soil!=null){
            boolean known=true;
            if(this==CANE)for(var dir:Direction.Plane.HORIZONTAL)known&=at(level,support.relative(dir))!=null;
            if(this==CACTUS)for(var p:List.of(base,tip,nextPos)){
                known&=at(level,p.above())!=null;
                for(var dir:Direction.Plane.HORIZONTAL)known&=at(level,p.relative(dir))!=null;
            }
            if(known){
                valid=level.getBlockState(base).canSurvive(level,base);
                if(this==CACTUS && Boolean.TRUE.equals(space))
                    cactusSupport=Blocks.CACTUS.defaultBlockState().canSurvive(level,nextPos);
            }
        }
        boolean needsLight=this==BAMBOO;Integer brightness=needsLight?light(level,nextPos):null;
        Integer naturalLimit=this==CANE || this==CACTUS?Integer.valueOf(3):this==BAMBOO?Integer.valueOf(16):null;
        Integer age=null;Boolean potential=null;Double chance=null;int steps=1;String status="growth_unknown";
        if(scan.complete() && tipState!=null){
            if(this==CANE){age=tipState.getValue(SugarCaneBlock.AGE);potential=scan.height()<3;chance=1.0;steps=16-age;}
            else if(this==CACTUS){
                age=tipState.getValue(CactusBlock.AGE);
                potential=scan.height()<3;
                // At age 8 a flower may occupy the next block and prevent a segment from growing.
                if(age>8){chance=1.0;steps=16-age;}
            }
            else if(this==BAMBOO){potential=scan.height()<16 && (!tipState.hasProperty(BambooStalkBlock.STAGE)||tipState.getValue(BambooStalkBlock.STAGE)==0);chance=1.0/3;}
            else if(tipState.hasProperty(GrowingPlantHeadBlock.AGE)){age=tipState.getValue(GrowingPlantHeadBlock.AGE);potential=age<25;chance=this==KELP?.14:.1;}
        }
        var c=conditions(brightness,needsLight,soil,valid,chance,scan.complete());
        Boolean canGrow=and(potential,space,c.localGrowthAllowed(),cactusSupport);
        boolean possibleFlower=this==CACTUS && age!=null && age<=8
            && Boolean.TRUE.equals(and(space,c.localGrowthAllowed(),cactusSupport));
        if(this==CACTUS && next!=null && next.is(Blocks.CACTUS_FLOWER))status="cactus_flower";
        else if(possibleFlower)status=Boolean.TRUE.equals(canGrow)?"cactus_branch":"cactus_flower_possible";
        else if(Boolean.FALSE.equals(potential))status="growth_limit";
        else if(Boolean.FALSE.equals(space) || Boolean.FALSE.equals(cactusSupport))status=this==KELP?"water_blocked":"space_blocked";
        else if(Boolean.TRUE.equals(canGrow))status="next_possible";
        else if(Boolean.FALSE.equals(valid))status="bad_soil";
        else if(needsLight && brightness!=null && brightness<9)status="dark";
        CropDevelopment development=new CropDevelopment.Column(scan.height(),naturalLimit,scan.complete(),space,canGrow,status,age);
        // Berries belong to the targeted vine segment, not to every segment in the column.
        if(this==VINES)development=new CropDevelopment.Conditional(status,age,canGrow,state.getValue(CaveVines.BERRIES),space);
        var forecast=chance!=null && Boolean.TRUE.equals(potential)?new CropObservation.Forecast(steps,chance,canGrow,NEXT_SEGMENT):null;
        return new CropObservation(development,c,forecast);
    }
    private CropObservation stem(ClientLevel level,BlockPos pos,BlockState state){
        boolean melon=state.is(Blocks.MELON_STEM)||state.is(Blocks.ATTACHED_MELON_STEM);
        boolean attached=state.getBlock() instanceof AttachedStemBlock;
        var soil=at(level,pos.below());var fruit=melon?Blocks.MELON:Blocks.PUMPKIN;
        int stage=attached?7:state.getValue(StemBlock.AGE);
        Boolean present=false;boolean known=true,available=false;
        for(var direction:Direction.Plane.HORIZONTAL){
            if(attached && direction!=state.getValue(AttachedStemBlock.FACING))continue;
            var adjacent=at(level,pos.relative(direction));var ground=at(level,pos.relative(direction).below());
            if(adjacent==null || ground==null){known=false;continue;}
            if(adjacent.is(fruit))present=true;
            if(adjacent.isAir() && ground.is(melon?BlockTags.SUPPORTS_MELON_STEM_FRUIT:BlockTags.SUPPORTS_PUMPKIN_STEM_FRUIT))available=true;
        }
        if(!Boolean.TRUE.equals(present) && !known)present=null;
        var original=CropGrowthAdapter.Native.FARMLAND.conditions(level,pos,state);
        Boolean valid=soil==null?null:soil.is(melon?BlockTags.SUPPORTS_MELON_STEM:BlockTags.SUPPORTS_PUMPKIN_STEM);
        var c=new CropSnapshot.Conditions(original.light(),true,original.soil(),valid,original.moisture(),original.crowded(),original.chance(),original.complete());
        Boolean canProduce=attached?Boolean.FALSE:and(c.localGrowthAllowed(),available?Boolean.TRUE:known?Boolean.FALSE:null);
        var d=new CropDevelopment.Stem(stage,present,stage<7?c.localGrowthAllowed():canProduce,attached);
        // No time to a fruit: future free directions and soil are not promised.
        return new CropObservation(d,c,stage<7?new CropObservation.Forecast(7-stage,c.chance(),c.localGrowthAllowed(),STEM_MATURITY):null);
    }
    private CropObservation conditional(ClientLevel level,BlockPos pos,BlockState state){
        var soil=at(level,pos.below());var above=at(level,pos.above());Boolean space=empty(above),valid=null;
        Integer phase=null;String status;Boolean canGrow=null,harvest=null;
        if(this==SAPLING){
            phase=state.getValue(SaplingBlock.STAGE);status=phase==0?"sapling_preparing":"sapling_ready";
            if(soil!=null)valid=state.canSurvive(level,pos);
            // Tree feature, shape, light's server sky-darkening and space requirements are not fully observed here.
        }else if(this==MUSHROOM){
            status="mushroom_spread";space=null;Integer brightness=light(level,pos);
            if(soil!=null)valid=soil.is(BlockTags.OVERRIDES_MUSHROOM_LIGHT_REQUIREMENT)?Boolean.TRUE:
                brightness==null?null:brightness<13 && soil.isSolidRender();
        }else{
            phase=state.getValue(ChorusFlowerBlock.AGE);status=phase==5?"chorus_dead":"chorus_branching";
            boolean known=soil!=null;
            for(var direction:Direction.Plane.HORIZONTAL)known&=at(level,pos.relative(direction))!=null;
            if(known)valid=state.canSurvive(level,pos);
            if(phase==5)canGrow=false;else if(Boolean.FALSE.equals(space))canGrow=false;
            // A clear block above does not prove branching/vertical continuation succeeds.
        }
        if(Boolean.FALSE.equals(valid))status=this==MUSHROOM?"mushroom_conditions":"bad_soil";
        return new CropObservation(new CropDevelopment.Conditional(status,phase,canGrow,harvest,space),conditions(null,false,soil,valid,null,false),null);
    }
}
