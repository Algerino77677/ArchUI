package dev.hudinfo.crop;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Explicit mechanisms; a mod merely having an AGE property does not opt it into vanilla predictions. */
public interface CropGrowthAdapter {
    default int age(BlockState state){return -1;}
    default int maximum(){return 0;}
    default CropSnapshot.Conditions conditions(ClientLevel level,BlockPos position,BlockState state){
        return new CropSnapshot.Conditions(null,false,null,null,null,null,null,false);
    }
    default CropObservation observe(ClientLevel level,BlockPos position,BlockState state){
        var c=conditions(level,position,state);int age=age(state),max=maximum();
        if(max<=0)return new CropObservation(new CropDevelopment.Unknown(),c,null);
        boolean ready=state.is(Blocks.SWEET_BERRY_BUSH)?age>=2:age==max;
        return new CropObservation(new CropDevelopment.Stages(age,max,ready),c,
            new CropObservation.Forecast(max-age,c.chance(),c.localGrowthAllowed(),CropObservation.Goal.MATURITY));
    }

    static CropGrowthAdapter forState(BlockState state) {
        return CropAdapterRegistry.global().resolve(state.getBlock());
    }
    enum Native implements CropGrowthAdapter {
        FARMLAND(CropBlock.AGE,7), BEETROOT(BeetrootBlock.AGE,3), WART(NetherWartBlock.AGE,3),
        COCOA(CocoaBlock.AGE,2), BERRY(SweetBerryBushBlock.AGE,3);
        private final IntegerProperty age;
        private final int maximum;
        Native(IntegerProperty age,int maximum) { this.age=age;this.maximum=maximum; }
        public int age(BlockState state) { return state.getValue(age); }
        public int maximum() { return maximum; }
        public CropSnapshot.Conditions conditions(ClientLevel level,BlockPos pos,BlockState state) {
            boolean farmland = this == FARMLAND || this == BEETROOT;
            boolean needsLight = farmland || this == BERRY;
            BlockPos lightPos = this == BERRY ? pos.above() : pos;
            Integer light = !needsLight || !CropTargetReader.loaded(level,lightPos)
                || !level.getChunkSource().getLightEngine().lightOnInColumn(SectionPos.getZeroNode(SectionPos.asLong(lightPos)))
                ? null : level.getRawBrightness(lightPos,0);
            BlockPos support = this == COCOA ? pos.relative(state.getValue(CocoaBlock.FACING)) : pos.below();
            if (!CropTargetReader.loaded(level,support)) return new CropSnapshot.Conditions(light,needsLight,null,null,null,null,null,false);
            var soil = level.getBlockState(support);
            boolean valid = soil.is(farmland ? BlockTags.SUPPORTS_CROPS : this == WART ? BlockTags.SUPPORTS_NETHER_WART
                : this == COCOA ? BlockTags.SUPPORTS_COCOA : BlockTags.SUPPORTS_VEGETATION);
            String soilName = soil.getBlock().getName().getString();
            Integer moisture = farmland && soil.hasProperty(FarmlandBlock.MOISTURE) ? soil.getValue(FarmlandBlock.MOISTURE) : null;
            if (!farmland) return new CropSnapshot.Conditions(light,needsLight,soilName,valid,null,null,this == WART ? .1 : .2,true);
            // Only the native 3x3 support and crop neighborhood is read; never enumerate chunks or a farm.
            float speed = 1;
            boolean acrossX=false,acrossZ=false,diagonal=false;
            for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
                var adjacent = pos.offset(x,0,z);
                if (!CropTargetReader.loaded(level,adjacent) || !CropTargetReader.loaded(level,adjacent.below()))
                    return new CropSnapshot.Conditions(light,true,soilName,valid,moisture,null,null,false);
                var ground = level.getBlockState(adjacent.below());
                float contribution = ground.is(BlockTags.GROWS_CROPS) ? ground.getValueOrElse(FarmlandBlock.MOISTURE,0)>0 ? 3 : 1 : 0;
                speed += x==0 && z==0 ? contribution : contribution/4;
                if ((x!=0 || z!=0) && level.getBlockState(adjacent).is(state.getBlock())) {
                    if (x!=0 && z!=0) diagonal=true;
                    else if(x!=0) acrossX=true; else acrossZ=true;
                }
            }
            boolean crowded = acrossX && acrossZ || diagonal;
            if(crowded) speed/=2;
            return new CropSnapshot.Conditions(light,true,soilName,valid,moisture,crowded,GrowthEstimator.farmlandChance(speed,this==BEETROOT),true);
        }
    }
}
